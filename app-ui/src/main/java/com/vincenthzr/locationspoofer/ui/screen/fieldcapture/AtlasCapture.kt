@file:Suppress("DEPRECATION")

package com.vincenthzr.locationspoofer.ui.screen.fieldcapture

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.vincenthzr.locationspoofer.data.state.SpoofRuntimeStatus
import com.vincenthzr.locationspoofer.ui.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 前台现场采集的唯一状态持有者。
 *
 * 生命周期约定：
 * - PREVIEW 只展示设置/权限，不采集，因此不占用地图编辑能力（isEngaged=false）。
 * - 一旦开始等待真实 GPS，就进入 engaged：等待、录制、暂停、完成确认、保存和
 *   中断确认都不能被地图的其他操作掩盖。
 * - 活动进入后台只暂停，不删除已采集内容；回到前台也不自动恢复，避免用户在
 *   不知情时继续采集。
 * - 运行状态不是 INACTIVE、或收到 mock 定位时，立即停止并丢弃未发布文件。
 */
@Stable
class AtlasCapture internal constructor(
    context: Context,
    private val scope: CoroutineScope
) {
    private val appContext: Context = context.applicationContext
    private val store = AtlasCaptureStore(appContext)

    // sourceListener 在本类靠后声明；用 lazy 把它推迟到构造完成后再取，避免
    // Kotlin 属性初始化顺序导致把 null 监听器传给非空参数。
    private val sources by lazy(LazyThreadSafetyMode.NONE) {
        AtlasFieldSources(appContext, scope, sourceListener)
    }

    private var permissionRequester: ((Array<String>) -> Unit)? = null
    private var pendingStart = false
    private var permissionsRequested = false
    private var plannedSources: Set<AtlasCaptureSource> = emptySet()
    private var session: AtlasCaptureSession? = null
    private var sessionStarted = false
    private var publishClosed = false
    private var sourceLoopsStarted = false
    private var lastGpsPoint: AtlasGpsPoint? = null
    private var gpsPointCount = 0
    private var batchCounter = 0
    private var elapsedBaseMs = 0L
    private var activeSegmentStartedAtMs = 0L
    private var locationUpdatesActive = false
    private var disposed = false

    var phase by mutableStateOf(AtlasCapturePhase.CLOSED)
        private set

    var runtimeStatus by mutableStateOf(SpoofRuntimeStatus.UNKNOWN)
        private set

    var nameInput by mutableStateOf("")
        private set

    var name by mutableStateOf("")
        private set

    /** WGS84，和地图控制器使用的 Pair(latitude, longitude) 完全一致。 */
    var points by mutableStateOf<List<Pair<Double, Double>>>(emptyList())
        private set

    var sourceStatuses by mutableStateOf(defaultAtlasSourceStatuses())
        private set

    var isPartialCapture by mutableStateOf(false)
        private set

    var partialConfirmPending by mutableStateOf(false)
        private set

    var isRequestingPermission by mutableStateOf(false)
        private set

    var previewIssue by mutableStateOf<AtlasCaptureIssue?>(null)
        private set

    var pauseReason by mutableStateOf(AtlasCapturePauseReason.NONE)
        private set

    var interruptReason by mutableStateOf(AtlasCaptureInterruptReason.NONE)
        private set

    var resumeBlocked by mutableStateOf<AtlasCaptureIssue?>(null)
        private set

    var finishIssue by mutableStateOf<AtlasCaptureIssue?>(null)
        private set

    var saveErrorDetail by mutableStateOf<String?>(null)
        private set

    var isSaving by mutableStateOf(false)
        private set

    var savedFileName by mutableStateOf<String?>(null)
        private set

    /** 与冻结接口一致：等待定位、录制、暂停、完成确认/保存都算 engaged。 */
    val isEngaged: Boolean
        get() = phase != AtlasCapturePhase.CLOSED && phase != AtlasCapturePhase.PREVIEW

    fun elapsedMs(nowMs: Long = System.currentTimeMillis()): Long {
        val currentSegment = if (activeSegmentStartedAtMs > 0L) {
            (nowMs - activeSegmentStartedAtMs).coerceAtLeast(0L)
        } else {
            0L
        }
        return elapsedBaseMs + currentSegment
    }

    fun open() {
        if (disposed || phase != AtlasCapturePhase.CLOSED) return
        resetFields()
        store.cleanupStaleTemporaries()
        nameInput = defaultCaptureName()
        sourceStatuses = computePreviewStatuses()
        phase = AtlasCapturePhase.PREVIEW
    }

    fun onNameInputChanged(value: String) {
        if (phase == AtlasCapturePhase.PREVIEW) {
            nameInput = value.take(80)
        }
    }

    fun dismissPreview() {
        if (phase != AtlasCapturePhase.PREVIEW) return
        if (isRequestingPermission) return
        closeCapture()
    }

    fun requestPermissions() {
        if (isRequestingPermission || phase != AtlasCapturePhase.PREVIEW) return
        permissionsRequested = true
        val missing = AtlasCapturePermissions.requiredRuntimePermissions()
            .filterNot { AtlasCapturePermissions.isGranted(appContext, it) }
        if (missing.isEmpty()) {
            sourceStatuses = computePreviewStatuses()
            return
        }
        val requester = permissionRequester
        if (requester == null) {
            isRequestingPermission = false
            previewIssue = AtlasCaptureIssue.PERMISSION_DENIED
            return
        }
        isRequestingPermission = true
        requester(missing.toTypedArray())
    }

    fun requestStart() {
        if (phase != AtlasCapturePhase.PREVIEW) return
        previewIssue = null
        if (runtimeStatus != SpoofRuntimeStatus.INACTIVE) {
            previewIssue = runtimeIssue()
            return
        }
        if (normalizeAtlasCaptureName(nameInput) == null) {
            previewIssue = AtlasCaptureIssue.NAME_INVALID
            return
        }
        val missing = AtlasCapturePermissions.requiredRuntimePermissions()
            .filterNot { AtlasCapturePermissions.isGranted(appContext, it) }
        if (!permissionsRequested && missing.isNotEmpty()) {
            pendingStart = true
            requestPermissions()
            return
        }
        if (!AtlasCapturePermissions.hasFineLocation(appContext)) {
            previewIssue = AtlasCaptureIssue.PERMISSION_DENIED
            return
        }
        if (!isGpsProviderEnabled()) {
            previewIssue = AtlasCaptureIssue.GPS_OFF
            return
        }
        evaluateSourcesAndStart()
    }

    fun confirmPartialStart() {
        if (phase != AtlasCapturePhase.PREVIEW || !partialConfirmPending) return
        if (runtimeStatus != SpoofRuntimeStatus.INACTIVE) {
            previewIssue = runtimeIssue()
            return
        }
        if (!AtlasCapturePermissions.hasFineLocation(appContext)) {
            previewIssue = AtlasCaptureIssue.PERMISSION_DENIED
            return
        }
        if (!isGpsProviderEnabled()) {
            previewIssue = AtlasCaptureIssue.GPS_OFF
            return
        }
        partialConfirmPending = false
        beginWaiting(partial = true)
    }

    fun cancelPartialStart() {
        partialConfirmPending = false
    }

    fun pause() {
        if (phase != AtlasCapturePhase.WAITING && phase != AtlasCapturePhase.RECORDING) return
        pauseInternal(AtlasCapturePauseReason.MANUAL)
    }

    fun resume() {
        if (phase != AtlasCapturePhase.PAUSED) return
        val blocked = when {
            runtimeStatus != SpoofRuntimeStatus.INACTIVE -> runtimeIssue()
            !AtlasCapturePermissions.hasFineLocation(appContext) -> AtlasCaptureIssue.PERMISSION_DENIED
            !isGpsProviderEnabled() -> AtlasCaptureIssue.GPS_OFF
            else -> null
        }
        resumeBlocked = blocked
        if (blocked != null) return
        pauseReason = AtlasCapturePauseReason.NONE
        phase = AtlasCapturePhase.WAITING
        activeSegmentStartedAtMs = System.currentTimeMillis()
        sourceStatuses = sourceStatuses.map { status ->
            if (status.state == AtlasSourceState.EXCLUDED) {
                status
            } else {
                status.copy(state = AtlasSourceState.WAITING, detail = AtlasSourceDetail.NONE)
            }
        }
        startLocationUpdates()
    }

    fun requestFinish() {
        val current = phase
        if (current != AtlasCapturePhase.WAITING &&
            current != AtlasCapturePhase.RECORDING &&
            current != AtlasCapturePhase.PAUSED
        ) {
            return
        }
        if (current == AtlasCapturePhase.WAITING || current == AtlasCapturePhase.RECORDING) {
            freezeElapsed()
            stopLocationUpdates()
            sources.stop()
            sourceLoopsStarted = false
        }
        finishIssue = if (session == null || points.isEmpty()) {
            AtlasCaptureIssue.NO_GPS_FIX
        } else {
            null
        }
        saveErrorDetail = null
        isSaving = false
        phase = AtlasCapturePhase.FINISHING
    }

    fun cancelFinish() {
        if (phase != AtlasCapturePhase.FINISHING || isSaving) return
        // 正式文件一旦进入发布校验就不能再追加，避免“继续录制”写入已关闭的会话。
        if (publishClosed) return
        if (session == null || points.isEmpty()) {
            closeCapture()
            return
        }
        finishIssue = null
        saveErrorDetail = null
        phase = AtlasCapturePhase.PAUSED
    }

    fun save() {
        if (phase != AtlasCapturePhase.FINISHING || isSaving) return
        val staged = session
        if (staged == null || points.isEmpty()) {
            finishIssue = if (points.isEmpty()) AtlasCaptureIssue.NO_GPS_FIX else AtlasCaptureIssue.STORAGE_FAILED
            return
        }
        freezeElapsed()
        finishIssue = null
        saveErrorDetail = null
        isSaving = true
        publishClosed = true
        phase = AtlasCapturePhase.SAVING
        scope.launch {
            val result = withContext(Dispatchers.IO) { staged.finishAndPublish() }
            isSaving = false
            when (result) {
                is AtlasPublishResult.Success -> {
                    session = null
                    sessionStarted = false
                    savedFileName = result.file.name
                    phase = AtlasCapturePhase.SAVED
                }

                is AtlasPublishResult.Failure -> {
                    saveErrorDetail = result.reason
                    finishIssue = AtlasCaptureIssue.SAVE_FAILED
                    phase = AtlasCapturePhase.FINISHING
                }
            }
        }
    }

    fun discard() {
        when (phase) {
            AtlasCapturePhase.PREVIEW -> closeCapture()
            AtlasCapturePhase.WAITING,
            AtlasCapturePhase.RECORDING,
            AtlasCapturePhase.PAUSED,
            AtlasCapturePhase.FINISHING -> closeCapture()
            else -> Unit
        }
    }

    fun dismissSaved() {
        if (phase == AtlasCapturePhase.SAVED) closeCapture()
    }

    fun dismissInterrupted() {
        if (phase == AtlasCapturePhase.INTERRUPTED) closeCapture()
    }

    fun openLocationSettings() {
        runCatching {
            appContext.startActivity(
                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun openAppSettings() {
        runCatching {
            appContext.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", appContext.packageName, null)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    internal fun attachPermissionRequester(requester: ((Array<String>) -> Unit)?) {
        permissionRequester = requester
    }

    internal fun onPermissionsResult(result: Map<String, Boolean>) {
        isRequestingPermission = false
        if (phase != AtlasCapturePhase.PREVIEW) {
            pendingStart = false
            return
        }
        sourceStatuses = computePreviewStatuses()
        if (!pendingStart) return
        pendingStart = false
        if (!AtlasCapturePermissions.hasFineLocation(appContext)) {
            previewIssue = AtlasCaptureIssue.PERMISSION_DENIED
            return
        }
        if (runtimeStatus != SpoofRuntimeStatus.INACTIVE) {
            previewIssue = runtimeIssue()
            return
        }
        if (!isGpsProviderEnabled()) {
            previewIssue = AtlasCaptureIssue.GPS_OFF
            return
        }
        evaluateSourcesAndStart()
    }

    internal fun onRuntimeStatusChanged(status: SpoofRuntimeStatus) {
        runtimeStatus = status
        if (status == SpoofRuntimeStatus.INACTIVE) {
            if (resumeBlocked != null) resumeBlocked = null
            return
        }
        when (phase) {
            AtlasCapturePhase.WAITING,
            AtlasCapturePhase.RECORDING -> interrupt(AtlasCaptureInterruptReason.RUNTIME)

            AtlasCapturePhase.PAUSED -> resumeBlocked = runtimeIssue()
            else -> Unit
        }
    }

    internal fun onAppBackgrounded() {
        if (phase == AtlasCapturePhase.WAITING || phase == AtlasCapturePhase.RECORDING) {
            pauseInternal(AtlasCapturePauseReason.BACKGROUND)
        }
    }

    internal fun onAppResumed() {
        if (phase == AtlasCapturePhase.PREVIEW) {
            sourceStatuses = computePreviewStatuses()
        }
    }

    internal fun dispose() {
        if (disposed) return
        disposed = true
        stopLocationUpdates()
        sources.stop()
        sourceLoopsStarted = false
        val staged = session
        session = null
        sessionStarted = false
        if (!isSaving) {
            staged?.discardNow()
        }
    }

    // ---------------------------------------------------------------------
    // 启动 / 权限 / 状态机
    // ---------------------------------------------------------------------

    private fun evaluateSourcesAndStart() {
        sourceStatuses = computePreviewStatuses()
        val unavailable = sourceStatuses.filter {
            it.source != AtlasCaptureSource.GPS && it.state != AtlasSourceState.READY
        }
        if (unavailable.isNotEmpty()) {
            partialConfirmPending = true
            return
        }
        beginWaiting(partial = false)
    }

    private fun beginWaiting(partial: Boolean) {
        if (runtimeStatus != SpoofRuntimeStatus.INACTIVE) {
            previewIssue = runtimeIssue()
            return
        }
        val safeName = normalizeAtlasCaptureName(nameInput)
        if (safeName == null) {
            previewIssue = AtlasCaptureIssue.NAME_INVALID
            return
        }
        val statuses = computePreviewStatuses()
        val unavailable = statuses.filter {
            it.source != AtlasCaptureSource.GPS && it.state != AtlasSourceState.READY
        }
        if (unavailable.isNotEmpty() && !partial) {
            partialConfirmPending = true
            return
        }

        session?.discardNow()
        session = null
        sessionStarted = false
        sourceLoopsStarted = false
        plannedSources = emptySet()
        lastGpsPoint = null
        gpsPointCount = 0
        batchCounter = 0
        points = emptyList()
        name = safeName
        isPartialCapture = partial
        partialConfirmPending = false
        previewIssue = null
        finishIssue = null
        saveErrorDetail = null
        savedFileName = null
        interruptReason = AtlasCaptureInterruptReason.NONE
        pauseReason = AtlasCapturePauseReason.NONE
        resumeBlocked = null
        isSaving = false
        elapsedBaseMs = 0L
        activeSegmentStartedAtMs = System.currentTimeMillis()
        sourceStatuses = statuses.map { status ->
            when {
                status.source == AtlasCaptureSource.GPS ->
                    status.copy(
                        state = AtlasSourceState.WAITING,
                        detail = AtlasSourceDetail.NONE,
                        count = 0,
                        lastObservedAtMs = null,
                        staleCount = 0
                    )

                status.state != AtlasSourceState.READY ->
                    status.copy(
                        state = AtlasSourceState.EXCLUDED,
                        detail = AtlasSourceDetail.CONFIRMED_PARTIAL,
                        count = 0,
                        lastObservedAtMs = null,
                        staleCount = 0
                    )

                else -> status.copy(
                    state = AtlasSourceState.WAITING,
                    detail = AtlasSourceDetail.NONE,
                    count = 0,
                    lastObservedAtMs = null,
                    staleCount = 0
                )
            }
        }
        plannedSources = sourceStatuses
            .filter { it.source != AtlasCaptureSource.GPS && it.state != AtlasSourceState.EXCLUDED }
            .map { it.source }
            .toSet()
        if (sourceStatuses.any { it.state == AtlasSourceState.EXCLUDED }) {
            isPartialCapture = true
        }
        phase = AtlasCapturePhase.WAITING
        startLocationUpdates()
    }

    private fun startLocationUpdates() {
        if (locationUpdatesActive) return
        if (!AtlasCapturePermissions.hasFineLocation(appContext)) {
            interrupt(AtlasCaptureInterruptReason.PERMISSION)
            return
        }
        if (!isGpsProviderEnabled()) {
            pauseInternal(AtlasCapturePauseReason.GPS_OFF)
            return
        }
        val manager = locationManager()
        if (manager == null) {
            interrupt(AtlasCaptureInterruptReason.STORAGE)
            return
        }
        try {
            manager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                ATLAS_LOCATION_REQUEST_INTERVAL_MS,
                0f,
                locationListener,
                Looper.getMainLooper()
            )
            locationUpdatesActive = true
        } catch (t: SecurityException) {
            interrupt(AtlasCaptureInterruptReason.PERMISSION)
        } catch (t: Throwable) {
            interrupt(AtlasCaptureInterruptReason.STORAGE)
        }
    }

    private fun stopLocationUpdates() {
        if (!locationUpdatesActive) return
        runCatching { locationManager()?.removeUpdates(locationListener) }
        locationUpdatesActive = false
    }

    private fun isGpsProviderEnabled(): Boolean {
        val manager = locationManager() ?: return false
        return runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }
            .getOrDefault(false)
    }

    private fun locationManager(): LocationManager? =
        appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private fun pauseInternal(reason: AtlasCapturePauseReason) {
        if (phase != AtlasCapturePhase.WAITING && phase != AtlasCapturePhase.RECORDING) return
        freezeElapsed()
        stopLocationUpdates()
        sources.stop()
        sourceLoopsStarted = false
        pauseReason = reason
        phase = AtlasCapturePhase.PAUSED
        sourceStatuses = sourceStatuses.map { status ->
            if (status.state == AtlasSourceState.EXCLUDED) {
                status
            } else {
                status.copy(state = AtlasSourceState.PAUSED, detail = AtlasSourceDetail.NONE)
            }
        }
    }

    private fun freezeElapsed() {
        if (activeSegmentStartedAtMs > 0L) {
            elapsedBaseMs += (System.currentTimeMillis() - activeSegmentStartedAtMs)
                .coerceAtLeast(0L)
            activeSegmentStartedAtMs = 0L
        }
    }

    private fun interrupt(reason: AtlasCaptureInterruptReason) {
        if (phase != AtlasCapturePhase.WAITING && phase != AtlasCapturePhase.RECORDING) return
        freezeElapsed()
        stopLocationUpdates()
        sources.stop()
        sourceLoopsStarted = false
        val staged = session
        session = null
        sessionStarted = false
        isSaving = false
        finishIssue = null
        saveErrorDetail = null
        resumeBlocked = null
        pauseReason = AtlasCapturePauseReason.NONE
        interruptReason = reason
        phase = AtlasCapturePhase.INTERRUPTED
        if (staged != null) {
            scope.launch(Dispatchers.IO) { staged.discard() }
        }
    }

    private fun closeCapture() {
        val staged = session
        session = null
        sessionStarted = false
        stopLocationUpdates()
        sources.stop()
        sourceLoopsStarted = false
        phase = AtlasCapturePhase.CLOSED
        resetFields()
        if (staged != null) {
            scope.launch(Dispatchers.IO) { staged.discard() }
        }
    }

    private fun resetFields() {
        nameInput = ""
        name = ""
        points = emptyList()
        sourceStatuses = defaultAtlasSourceStatuses()
        isPartialCapture = false
        partialConfirmPending = false
        isRequestingPermission = false
        pendingStart = false
        permissionsRequested = false
        previewIssue = null
        pauseReason = AtlasCapturePauseReason.NONE
        interruptReason = AtlasCaptureInterruptReason.NONE
        resumeBlocked = null
        finishIssue = null
        saveErrorDetail = null
        isSaving = false
        savedFileName = null
        plannedSources = emptySet()
        lastGpsPoint = null
        gpsPointCount = 0
        batchCounter = 0
        elapsedBaseMs = 0L
        activeSegmentStartedAtMs = 0L
        locationUpdatesActive = false
        sourceLoopsStarted = false
        publishClosed = false
    }

    private fun runtimeIssue(): AtlasCaptureIssue = when (runtimeStatus) {
        SpoofRuntimeStatus.INACTIVE -> AtlasCaptureIssue.NONE
        SpoofRuntimeStatus.CHECKING -> AtlasCaptureIssue.RUNTIME_CHECKING
        SpoofRuntimeStatus.ACTIVE -> AtlasCaptureIssue.RUNTIME_NOT_INACTIVE
        SpoofRuntimeStatus.UNKNOWN -> AtlasCaptureIssue.RUNTIME_UNKNOWN
    }

    private fun defaultCaptureName(): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        return appContext.getString(R.string.atlas_capture_default_name, stamp)
    }

    // ---------------------------------------------------------------------
    // 真实 GPS
    // ---------------------------------------------------------------------

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            handleLocation(location)
        }

        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

        override fun onProviderEnabled(provider: String) = Unit

        override fun onProviderDisabled(provider: String) {
            if (provider == LocationManager.GPS_PROVIDER) {
                if (phase == AtlasCapturePhase.WAITING || phase == AtlasCapturePhase.RECORDING) {
                    pauseInternal(AtlasCapturePauseReason.GPS_OFF)
                }
            }
        }
    }

    private fun handleLocation(location: Location) {
        if (phase != AtlasCapturePhase.WAITING && phase != AtlasCapturePhase.RECORDING) return
        if (runtimeStatus != SpoofRuntimeStatus.INACTIVE) {
            interrupt(AtlasCaptureInterruptReason.RUNTIME)
            return
        }
        val mock = isMockLocation(location)
        val sample = AtlasGpsSample(
            provider = location.provider.orEmpty(),
            latitude = location.latitude,
            longitude = location.longitude,
            timestampMs = location.time,
            elapsedRealtimeNanos = location.elapsedRealtimeNanos,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
            isMock = mock
        )
        val rejection = evaluateAtlasGpsSample(
            sample = sample,
            nowWallMs = System.currentTimeMillis(),
            nowElapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos(),
            lastAcceptedTimestampMs = lastGpsPoint?.timestampMs
        )
        when (rejection) {
            AtlasGpsRejection.NONE -> acceptGps(location)
            AtlasGpsRejection.MOCK -> interrupt(AtlasCaptureInterruptReason.MOCK)
            AtlasGpsRejection.NOT_GPS -> Unit
            else -> markGpsWeak(rejection)
        }
    }

    @SuppressLint("NewApi")
    private fun isMockLocation(location: Location): Boolean {
        val legacy = location.isFromMockProvider
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            location.isMock || legacy
        } else {
            legacy
        }
    }

    private fun markGpsWeak(rejection: AtlasGpsRejection) {
        if (phase != AtlasCapturePhase.WAITING && phase != AtlasCapturePhase.RECORDING) return
        val detail = if (rejection == AtlasGpsRejection.STALE) {
            AtlasSourceDetail.STALE
        } else {
            AtlasSourceDetail.WEAK_SIGNAL
        }
        updateSourceStatus(AtlasCaptureSource.GPS) { status ->
            status.copy(
                state = if (phase == AtlasCapturePhase.WAITING) {
                    AtlasSourceState.WAITING
                } else {
                    AtlasSourceState.LIMITED
                },
                detail = detail
            )
        }
    }

    private fun acceptGps(location: Location) {
        val pointId = "p${gpsPointCount + 1}"
        val now = System.currentTimeMillis()
        var staged = session
        if (staged == null) {
            val created = store.createSession(name, now)
            if (created == null) {
                interrupt(AtlasCaptureInterruptReason.STORAGE)
                return
            }
            if (!created.start(scope)) {
                created.discardNow()
                interrupt(AtlasCaptureInterruptReason.STORAGE)
                return
            }
            session = created
            sessionStarted = true
            staged = created
        }
        val line = buildAtlasGpsRecord(
            sessionId = staged.sessionId,
            pointId = pointId,
            timestampMs = location.time,
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = location.accuracy,
            provider = location.provider.orEmpty(),
            speedMps = if (location.hasSpeed()) location.speed else null,
            altitudeMeters = if (location.hasAltitude()) location.altitude else null,
            bearingDegrees = if (location.hasBearing()) location.bearing else null
        )
        if (!staged.send(line)) {
            interrupt(AtlasCaptureInterruptReason.STORAGE)
            return
        }
        gpsPointCount += 1
        lastGpsPoint = AtlasGpsPoint(
            pointId = pointId,
            latitude = location.latitude,
            longitude = location.longitude,
            timestampMs = location.time,
            accuracyMeters = location.accuracy
        )
        points = points + (location.latitude to location.longitude)
        updateSourceStatus(AtlasCaptureSource.GPS) { status ->
            status.copy(
                state = AtlasSourceState.ACTIVE,
                detail = AtlasSourceDetail.NONE,
                count = gpsPointCount,
                lastObservedAtMs = location.time,
                staleCount = 0
            )
        }
        if (phase == AtlasCapturePhase.WAITING) {
            phase = AtlasCapturePhase.RECORDING
            pauseReason = AtlasCapturePauseReason.NONE
            startSourceLoopsIfNeeded()
        }
    }

    private fun startSourceLoopsIfNeeded() {
        if (sourceLoopsStarted) return
        sourceLoopsStarted = true
        plannedSources.forEach { source ->
            updateSourceStatus(source) { status ->
                if (status.state == AtlasSourceState.EXCLUDED) {
                    status
                } else {
                    status.copy(state = AtlasSourceState.WAITING, detail = AtlasSourceDetail.NONE)
                }
            }
        }
        sources.start(plannedSources)
    }

    // ---------------------------------------------------------------------
    // 四来源状态与写入
    // ---------------------------------------------------------------------

    private val sourceListener = object : AtlasFieldSourceListener {
        override fun onSourceState(
            source: AtlasCaptureSource,
            state: AtlasSourceState,
            detail: AtlasSourceDetail
        ) {
            if (phase != AtlasCapturePhase.RECORDING) return
            updateSourceStatus(source) { status ->
                status.copy(state = state, detail = detail)
            }
        }

        override fun onObservationBatch(
            source: AtlasCaptureSource,
            observations: List<AtlasObservation>
        ) {
            if (phase != AtlasCapturePhase.RECORDING || observations.isEmpty()) return
            val staged = session ?: return
            batchCounter += 1
            val batchId = "${source.name.lowercase(Locale.US)}-$batchCounter"
            var written = 0
            var staleCount = 0
            var newestObservedAt = 0L
            for (observation in observations) {
                val pointId = if (observation.stale) {
                    null
                } else {
                    associateAtlasPointId(
                        gpsPointId = lastGpsPoint?.pointId,
                        gpsTimestampMs = lastGpsPoint?.timestampMs,
                        observationTimestampMs = observation.timestampMs
                    )
                }
                val line = buildAtlasObservationRecord(
                    sessionId = staged.sessionId,
                    type = observation.type,
                    timestampMs = observation.timestampMs,
                    timestampSource = observation.timestampSource,
                    stale = observation.stale,
                    batchId = batchId,
                    pointId = pointId,
                    payload = observation.payload
                )
                if (!staged.send(line)) {
                    interrupt(AtlasCaptureInterruptReason.STORAGE)
                    return
                }
                written += 1
                if (observation.stale) staleCount += 1
                if (observation.timestampMs > newestObservedAt) {
                    newestObservedAt = observation.timestampMs
                }
            }
            if (written > 0) {
                updateSourceStatus(source) { status ->
                    status.copy(
                        state = AtlasSourceState.ACTIVE,
                        detail = if (staleCount > 0) {
                            AtlasSourceDetail.STALE
                        } else {
                            AtlasSourceDetail.NONE
                        },
                        count = status.count + written,
                        lastObservedAtMs = if (status.lastObservedAtMs != null) {
                            maxOf(status.lastObservedAtMs, newestObservedAt)
                        } else {
                            newestObservedAt
                        },
                        staleCount = status.staleCount + staleCount
                    )
                }
            }
        }
    }

    private fun updateSourceStatus(
        source: AtlasCaptureSource,
        transform: (AtlasSourceStatus) -> AtlasSourceStatus
    ) {
        sourceStatuses = sourceStatuses.map { status ->
            if (status.source == source) transform(status) else status
        }
    }

    // ---------------------------------------------------------------------
    // 权限与可用性（预览页使用）
    // ---------------------------------------------------------------------

    private fun computePreviewStatuses(): List<AtlasSourceStatus> = listOf(
        gpsPreviewStatus(),
        wifiPreviewStatus(),
        bluetoothPreviewStatus(),
        cellPreviewStatus()
    )

    private fun gpsPreviewStatus(): AtlasSourceStatus = when {
        !AtlasCapturePermissions.hasFineLocation(appContext) ->
            status(AtlasCaptureSource.GPS, AtlasSourceState.UNAVAILABLE, AtlasSourceDetail.PERMISSION)

        !isGpsProviderEnabled() ->
            status(AtlasCaptureSource.GPS, AtlasSourceState.UNAVAILABLE, AtlasSourceDetail.GPS_OFF)

        else -> status(AtlasCaptureSource.GPS, AtlasSourceState.READY)
    }

    private fun wifiPreviewStatus(): AtlasSourceStatus {
        if (!AtlasCapturePermissions.hasFineLocation(appContext)) {
            return status(AtlasCaptureSource.WIFI, AtlasSourceState.UNAVAILABLE, AtlasSourceDetail.PERMISSION)
        }
        if (!isLocationServicesEnabled()) {
            return status(
                AtlasCaptureSource.WIFI,
                AtlasSourceState.UNAVAILABLE,
                AtlasSourceDetail.LOCATION_SERVICES_OFF
            )
        }
        val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wifi == null) {
            return status(AtlasCaptureSource.WIFI, AtlasSourceState.UNAVAILABLE, AtlasSourceDetail.HARDWARE_OFF)
        }
        val enabled = runCatching { wifi.isWifiEnabled }.getOrElse { failure ->
            return status(
                AtlasCaptureSource.WIFI,
                AtlasSourceState.UNAVAILABLE,
                if (failure is SecurityException) AtlasSourceDetail.PERMISSION else AtlasSourceDetail.ERROR
            )
        }
        return if (enabled) {
            status(AtlasCaptureSource.WIFI, AtlasSourceState.READY)
        } else {
            status(AtlasCaptureSource.WIFI, AtlasSourceState.UNAVAILABLE, AtlasSourceDetail.HARDWARE_OFF)
        }
    }

    private fun bluetoothPreviewStatus(): AtlasSourceStatus {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (!AtlasCapturePermissions.hasBluetoothScan(appContext) ||
                !AtlasCapturePermissions.hasBluetoothConnect(appContext))
        ) {
            return status(AtlasCaptureSource.BLUETOOTH, AtlasSourceState.UNAVAILABLE, AtlasSourceDetail.PERMISSION)
        }
        val adapter = (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            ?: return status(
                AtlasCaptureSource.BLUETOOTH,
                AtlasSourceState.UNAVAILABLE,
                AtlasSourceDetail.NO_BLUETOOTH
            )
        val enabled = runCatching { adapter.isEnabled }.getOrElse { failure ->
            return status(
                AtlasCaptureSource.BLUETOOTH,
                AtlasSourceState.UNAVAILABLE,
                if (failure is SecurityException) AtlasSourceDetail.PERMISSION else AtlasSourceDetail.ERROR
            )
        }
        return if (enabled) {
            status(AtlasCaptureSource.BLUETOOTH, AtlasSourceState.READY)
        } else {
            status(AtlasCaptureSource.BLUETOOTH, AtlasSourceState.UNAVAILABLE, AtlasSourceDetail.HARDWARE_OFF)
        }
    }

    private fun cellPreviewStatus(): AtlasSourceStatus {
        if (!appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) {
            return status(AtlasCaptureSource.CELL, AtlasSourceState.UNAVAILABLE, AtlasSourceDetail.NO_TELEPHONY)
        }
        if (!AtlasCapturePermissions.hasFineLocation(appContext)) {
            return status(AtlasCaptureSource.CELL, AtlasSourceState.UNAVAILABLE, AtlasSourceDetail.PERMISSION)
        }
        val telephony = appContext.getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
            ?: return status(AtlasCaptureSource.CELL, AtlasSourceState.UNAVAILABLE, AtlasSourceDetail.NO_TELEPHONY)
        val simState = runCatching { telephony.simState }.getOrNull()
        if (simState == android.telephony.TelephonyManager.SIM_STATE_ABSENT) {
            return status(AtlasCaptureSource.CELL, AtlasSourceState.LIMITED, AtlasSourceDetail.NO_SIM)
        }
        if (!AtlasCapturePermissions.hasPhoneState(appContext)) {
            return status(AtlasCaptureSource.CELL, AtlasSourceState.LIMITED, AtlasSourceDetail.PERMISSION)
        }
        return status(AtlasCaptureSource.CELL, AtlasSourceState.READY)
    }

    private fun isLocationServicesEnabled(): Boolean {
        val manager = locationManager() ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { manager.isLocationEnabled }.getOrDefault(false)
        } else {
            runCatching {
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }.getOrDefault(false)
        }
    }

    private fun status(
        source: AtlasCaptureSource,
        state: AtlasSourceState,
        detail: AtlasSourceDetail = AtlasSourceDetail.NONE
    ): AtlasSourceStatus = AtlasSourceStatus(
        source = source,
        state = state,
        detail = detail
    )
}

@Composable
fun rememberAtlasCapture(runtimeStatus: SpoofRuntimeStatus): AtlasCapture {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val capture = remember(context.applicationContext) {
        AtlasCapture(context.applicationContext, scope)
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        capture.onPermissionsResult(result)
    }
    SideEffect {
        capture.attachPermissionRequester { permissions ->
            permissionLauncher.launch(permissions)
        }
    }
    LaunchedEffect(runtimeStatus) {
        capture.onRuntimeStatusChanged(runtimeStatus)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(capture, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> capture.onAppBackgrounded()
                Lifecycle.Event.ON_RESUME -> capture.onAppResumed()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            capture.attachPermissionRequester(null)
            capture.dispose()
        }
    }
    return capture
}
