package com.vincenthzr.locationspoofer.ui.screen.gps

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vincenthzr.locationspoofer.data.state.SpoofRuntimeStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal enum class GpsRecordPhase {
    IDLE,
    RECORDING,
    STOPPED,
    SAVED
}

internal enum class GpsSignalState {
    ACQUIRING,
    ACTIVE,
    WEAK,
    NO_SIGNAL,
    GPS_OFF
}

internal enum class GpsNotice {
    AUTO_STOP_BACKGROUND,
    AUTO_STOP_LEFT_PAGE,
    AUTO_STOP_RUNTIME_STATUS,
    AUTO_STOP_GPS,
    MOCK_DISCARDED,
    NO_POINTS,
    ONE_POINT,
    DRAFT_RESTORED,
    DISCARDED,
    GPS_DISABLED,
    PERMISSION_MISSING,
    RECORDER_FAILED,
    RUNTIME_NOT_INACTIVE,
    DELETE_FAILED
}

internal enum class GpsSaveError {
    EMPTY_NAME,
    NAME_TOO_LONG,
    TOO_FEW_POINTS,
    INVALID_DATA,
    WRITE_FAILED,
    UNKNOWN
}

/**
 * 真实 GPS 录制页的状态机与持久化协调器。
 *
 * 采样只在 [GpsRecordPhase.RECORDING] 期间进行；任何离开页面、进入后台、GPS 关闭、
 * 模拟状态不再是 INACTIVE、或系统报告模拟位置的分支都会立刻停止监听。
 */
internal class GpsRecordingViewModel(application: Application) : AndroidViewModel(application) {

    private val store = GpsTrackStore(application)
    private val recorder = GpsLocationRecorder(application)
    private val draftMutex = Mutex()

    private var tickerJob: Job? = null
    private var draftJob: Job? = null
    private var recordingStartedAtMs = 0L
    private var draftRestoreStarted = false
    private var routesRefreshGeneration = 0

    var phase by mutableStateOf(GpsRecordPhase.IDLE)
        private set
    var points by mutableStateOf<List<GpsTrackPoint>>(emptyList())
        private set
    var elapsedMs by mutableStateOf(0L)
        private set
    var signal by mutableStateOf(GpsSignalState.ACQUIRING)
        private set
    var notice by mutableStateOf<GpsNotice?>(null)
        private set
    var saveError by mutableStateOf<GpsSaveError?>(null)
        private set
    var isSaving by mutableStateOf(false)
        private set
    var routes by mutableStateOf<List<GpsTrackRecord>>(emptyList())
        private set
    var isLoadingRoutes by mutableStateOf(false)
        private set
    var routesLoadError by mutableStateOf(false)
        private set
    var skippedFiles by mutableStateOf(0)
        private set
    var lastSavedRoute by mutableStateOf<GpsTrackRecord?>(null)
        private set
    var runtimeStatus by mutableStateOf(SpoofRuntimeStatus.UNKNOWN)
        private set

    init {
        refreshRoutes()
        restoreDraftIfAvailable()
    }

    fun onRuntimeStatusChanged(status: SpoofRuntimeStatus) {
        runtimeStatus = status
        if (status != SpoofRuntimeStatus.INACTIVE && phase == GpsRecordPhase.RECORDING) {
            stopInternal(GpsNotice.AUTO_STOP_RUNTIME_STATUS)
        }
    }

    fun reportRuntimeNotInactive() {
        if (runtimeStatus != SpoofRuntimeStatus.INACTIVE) {
            notice = GpsNotice.RUNTIME_NOT_INACTIVE
        }
    }

    fun isGpsProviderEnabled(): Boolean = recorder.isGpsProviderEnabled()

    fun startFreshRecording() {
        if (phase == GpsRecordPhase.RECORDING || isSaving) return
        if (runtimeStatus != SpoofRuntimeStatus.INACTIVE) {
            notice = GpsNotice.RUNTIME_NOT_INACTIVE
            return
        }
        recorder.stop()
        tickerJob?.cancel()
        tickerJob = null
        points = emptyList()
        phase = GpsRecordPhase.IDLE
        elapsedMs = 0L
        saveError = null
        lastSavedRoute = null
        notice = null
        signal = GpsSignalState.ACQUIRING
        discardDraft()
        beginRecording()
    }

    fun resumeRecording() {
        if (phase != GpsRecordPhase.STOPPED || isSaving) return
        if (runtimeStatus != SpoofRuntimeStatus.INACTIVE) {
            notice = GpsNotice.RUNTIME_NOT_INACTIVE
            return
        }
        saveError = null
        notice = null
        beginRecording()
    }

    fun stopRecording() {
        if (phase != GpsRecordPhase.RECORDING) return
        val stopNotice = if (points.isEmpty()) GpsNotice.NO_POINTS else null
        stopInternal(stopNotice)
    }

    fun discardPending() {
        if (isSaving) return
        val hadPending = points.isNotEmpty()
        recorder.stop()
        tickerJob?.cancel()
        tickerJob = null
        points = emptyList()
        phase = GpsRecordPhase.IDLE
        elapsedMs = 0L
        saveError = null
        signal = GpsSignalState.NO_SIGNAL
        notice = if (hadPending) GpsNotice.DISCARDED else null
        discardDraft()
    }

    fun saveRecording(rawName: String) {
        if (isSaving || phase != GpsRecordPhase.STOPPED) return
        val snapshot = points
        val name = rawName.trim()

        if (name.isEmpty()) {
            saveError = GpsSaveError.EMPTY_NAME
            return
        }
        when (GpsTrackPolicy.validateName(name)) {
            GpsValidationError.INVALID_NAME -> {
                saveError = GpsSaveError.EMPTY_NAME
                return
            }
            GpsValidationError.NAME_TOO_LONG -> {
                saveError = GpsSaveError.NAME_TOO_LONG
                return
            }
            else -> Unit
        }
        when (GpsTrackPolicy.validateForSave(name, snapshot, mockedDuringRecording = false)) {
            GpsValidationError.TOO_FEW_POINTS -> {
                saveError = GpsSaveError.TOO_FEW_POINTS
                return
            }
            GpsValidationError.INVALID_POINTS,
            GpsValidationError.INVALID_RECORD -> {
                saveError = GpsSaveError.INVALID_DATA
                return
            }
            else -> Unit
        }

        val record = GpsTrackRecord(
            id = GpsTrackStore.newId(),
            name = name,
            startedAtMs = snapshot.first().timestampMs,
            savedAtMs = System.currentTimeMillis(),
            durationMs = GpsTrackPolicy.durationMs(snapshot),
            points = snapshot,
            mockedDuringRecording = false
        )
        isSaving = true
        saveError = null
        viewModelScope.launch {
            try {
                var saved = false
                when (val result = store.save(record)) {
                    is GpsSaveResult.Success -> saved = true
                    is GpsSaveResult.Failure -> saveError = result.error.toSaveError()
                }
                if (saved) {
                    points = emptyList()
                    phase = GpsRecordPhase.SAVED
                    elapsedMs = record.durationMs
                    lastSavedRoute = record
                    notice = null
                    val pendingDraft = draftJob
                    pendingDraft?.cancelAndJoin()
                    draftMutex.withLock { store.deleteDraft() }
                    refreshRoutes()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (saveError == null) {
                    saveError = GpsSaveError.UNKNOWN
                }
            } finally {
                isSaving = false
            }
        }
    }

    fun dismissNotice() {
        notice = null
    }

    fun clearSaveError() {
        saveError = null
    }

    fun refreshRoutes() {
        val generation = ++routesRefreshGeneration
        isLoadingRoutes = true
        routesLoadError = false
        viewModelScope.launch {
            try {
                val result = store.loadAll()
                if (generation == routesRefreshGeneration) {
                    routes = result.routes
                    skippedFiles = result.skipped
                    routesLoadError = result.failed
                }
            } catch (e: Exception) {
                if (generation == routesRefreshGeneration) {
                    routesLoadError = true
                }
            } finally {
                if (generation == routesRefreshGeneration) {
                    isLoadingRoutes = false
                }
            }
        }
    }

    fun deleteRoute(id: String) {
        viewModelScope.launch {
            when (store.delete(id)) {
                is GpsDeleteResult.Success -> {
                    routes = routes.filterNot { it.id == id }
                    if (lastSavedRoute?.id == id) lastSavedRoute = null
                    refreshRoutes()
                }
                is GpsDeleteResult.Failure -> notice = GpsNotice.DELETE_FAILED
            }
        }
    }

    fun onRecorderPageLeft() {
        if (phase == GpsRecordPhase.RECORDING) {
            stopInternal(GpsNotice.AUTO_STOP_LEFT_PAGE)
        }
    }

    fun onAppBackgrounded() {
        if (phase == GpsRecordPhase.RECORDING) {
            stopInternal(GpsNotice.AUTO_STOP_BACKGROUND)
        }
    }

    fun onScreenLeaving() {
        if (phase == GpsRecordPhase.RECORDING) {
            stopInternal(GpsNotice.AUTO_STOP_LEFT_PAGE)
        }
    }

    fun restoreDraftIfAvailable() {
        if (draftRestoreStarted) return
        draftRestoreStarted = true
        viewModelScope.launch {
            val draft = store.loadDraft() ?: return@launch
            if (phase == GpsRecordPhase.IDLE && points.isEmpty()) {
                points = draft.points
                phase = GpsRecordPhase.STOPPED
                elapsedMs = GpsTrackPolicy.durationMs(draft.points)
                recordingStartedAtMs = draft.points.first().timestampMs
                signal = GpsSignalState.NO_SIGNAL
                saveError = null
                notice = GpsNotice.DRAFT_RESTORED
            } else {
                // The user already started something else; never delete the draft
                // that the active recording may be writing right now.
                return@launch
            }
        }
    }

    override fun onCleared() {
        recorder.stop()
        tickerJob?.cancel()
        tickerJob = null
        super.onCleared()
    }

    private fun beginRecording() {
        if (phase == GpsRecordPhase.RECORDING) return
        if (runtimeStatus != SpoofRuntimeStatus.INACTIVE) {
            notice = GpsNotice.RUNTIME_NOT_INACTIVE
            return
        }
        saveError = null
        notice = null
        val now = System.currentTimeMillis()
        recordingStartedAtMs = points.firstOrNull()?.timestampMs ?: now
        when (val result = recorder.start { reading -> onReading(reading) }) {
            GpsRecorderStartResult.STARTED -> {
                phase = GpsRecordPhase.RECORDING
                signal = GpsSignalState.ACQUIRING
                startTicker()
            }
            GpsRecorderStartResult.PERMISSION_MISSING -> failStart(GpsNotice.PERMISSION_MISSING)
            GpsRecorderStartResult.PROVIDER_DISABLED -> failStart(GpsNotice.GPS_DISABLED)
            GpsRecorderStartResult.FAILED -> failStart(GpsNotice.RECORDER_FAILED)
        }
    }

    private fun failStart(failure: GpsNotice) {
        recorder.stop()
        tickerJob?.cancel()
        tickerJob = null
        phase = if (points.isEmpty()) GpsRecordPhase.IDLE else GpsRecordPhase.STOPPED
        signal = if (recorder.isGpsProviderEnabled()) {
            GpsSignalState.NO_SIGNAL
        } else {
            GpsSignalState.GPS_OFF
        }
        notice = failure
    }

    private fun onReading(reading: GpsReading) {
        if (phase != GpsRecordPhase.RECORDING) return
        if (reading.isMock) {
            onMockDetected()
            return
        }
        val previous = points.lastOrNull()
        val now = System.currentTimeMillis()
        val acceptance = GpsTrackPolicy.evaluateCandidate(
            latitude = reading.latitude,
            longitude = reading.longitude,
            timestampMs = reading.timestampMs,
            accuracyMeters = reading.accuracyMeters,
            provider = reading.provider,
            isMock = reading.isMock,
            nowMs = now,
            lastAcceptedTimestampMs = previous?.timestampMs
        )
        if (!acceptance.accepted) return

        val point = GpsTrackPoint(
            latitude = reading.latitude,
            longitude = reading.longitude,
            timestampMs = reading.timestampMs,
            accuracyMeters = reading.accuracyMeters,
            provider = reading.provider
        )
        points = points + point
        signal = GpsSignalState.ACTIVE
        elapsedMs = (point.timestampMs - points.first().timestampMs).coerceAtLeast(0L)
        if (points.size % DRAFT_EVERY_N_POINTS == 0) {
            persistDraft()
        }
    }

    private fun onMockDetected() {
        recorder.stop()
        tickerJob?.cancel()
        tickerJob = null
        points = emptyList()
        phase = GpsRecordPhase.IDLE
        elapsedMs = 0L
        saveError = null
        signal = GpsSignalState.NO_SIGNAL
        notice = GpsNotice.MOCK_DISCARDED
        discardDraft()
    }

    private fun stopInternal(stopNotice: GpsNotice?) {
        if (phase != GpsRecordPhase.RECORDING) return
        recorder.stop()
        tickerJob?.cancel()
        tickerJob = null
        val current = points
        elapsedMs = if (current.isEmpty()) 0L else GpsTrackPolicy.durationMs(current)
        phase = if (current.isEmpty()) GpsRecordPhase.IDLE else GpsRecordPhase.STOPPED
        signal = if (recorder.isGpsProviderEnabled()) {
            GpsSignalState.NO_SIGNAL
        } else {
            GpsSignalState.GPS_OFF
        }
        if (stopNotice != null) {
            notice = stopNotice
        } else if (current.size == 1) {
            notice = GpsNotice.ONE_POINT
        }
        if (current.isNotEmpty()) {
            persistDraft()
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                updateLiveState()
                delay(TICK_INTERVAL_MS)
            }
        }
    }

    private fun updateLiveState() {
        if (phase != GpsRecordPhase.RECORDING) return
        val now = System.currentTimeMillis()
        val first = points.firstOrNull()
        elapsedMs = if (first != null) {
            (now - first.timestampMs).coerceAtLeast(0L)
        } else {
            (now - recordingStartedAtMs).coerceAtLeast(0L)
        }
        if (!recorder.isGpsProviderEnabled()) {
            stopInternal(GpsNotice.AUTO_STOP_GPS)
            return
        }
        val last = points.lastOrNull()
        signal = if (last == null) {
            val waited = (now - recordingStartedAtMs).coerceAtLeast(0L)
            when {
                waited < ACQUIRING_WINDOW_MS -> GpsSignalState.ACQUIRING
                waited < WEAK_WINDOW_MS -> GpsSignalState.WEAK
                else -> GpsSignalState.NO_SIGNAL
            }
        } else {
            val age = (now - last.timestampMs).coerceAtLeast(0L)
            when {
                age < ACQUIRING_WINDOW_MS -> GpsSignalState.ACTIVE
                age < WEAK_WINDOW_MS -> GpsSignalState.WEAK
                else -> GpsSignalState.NO_SIGNAL
            }
        }
    }

    private fun persistDraft() {
        val snapshot = points
        if (snapshot.isEmpty()) return
        val previous = draftJob
        draftJob = viewModelScope.launch {
            previous?.cancelAndJoin()
            draftMutex.withLock {
                store.saveDraft(
                    GpsTrackDraft(
                        createdAtMs = snapshot.first().timestampMs,
                        updatedAtMs = System.currentTimeMillis(),
                        points = snapshot
                    )
                )
            }
        }
    }

    private fun discardDraft() {
        val previous = draftJob
        draftJob = viewModelScope.launch {
            previous?.cancelAndJoin()
            draftMutex.withLock { store.deleteDraft() }
        }
    }

    private fun GpsStoreError.toSaveError(): GpsSaveError {
        return when (this) {
            GpsStoreError.INVALID_NAME -> GpsSaveError.EMPTY_NAME
            GpsStoreError.NAME_TOO_LONG -> GpsSaveError.NAME_TOO_LONG
            GpsStoreError.TOO_FEW_POINTS -> GpsSaveError.TOO_FEW_POINTS
            GpsStoreError.INVALID_DATA,
            GpsStoreError.INVALID_ID -> GpsSaveError.INVALID_DATA
            GpsStoreError.WRITE_FAILED,
            GpsStoreError.DELETE_FAILED -> GpsSaveError.WRITE_FAILED
        }
    }

    private companion object {
        const val TICK_INTERVAL_MS = 1_000L
        const val ACQUIRING_WINDOW_MS = 10_000L
        const val WEAK_WINDOW_MS = 30_000L
        const val DRAFT_EVERY_N_POINTS = 10
    }
}
