package com.vincenthzr.locationspoofer.ui.screen.gps

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vincenthzr.locationspoofer.data.state.SpoofRuntimeStatus
import com.vincenthzr.locationspoofer.ui.R

private const val PAGE_RECORDER = 0
private const val PAGE_ROUTES = 1
private const val PAGE_DETAIL = 2

private const val PENDING_NONE = 0
private const val PENDING_FRESH = 1
private const val PENDING_RESUME = 2

@Composable
internal fun GpsRecordingScreen(
    runtimeStatus: SpoofRuntimeStatus,
    onBack: () -> Unit
) {
    GpsTheme {
        val viewModel: GpsRecordingViewModel = viewModel()
        val context = LocalContext.current
        val activity = remember(context) { context.findActivity() }
        val lifecycleOwner = LocalLifecycleOwner.current

        var page by rememberSaveable { mutableIntStateOf(PAGE_RECORDER) }
        var detailId by rememberSaveable { mutableStateOf("") }
        var permissionTick by remember { mutableIntStateOf(0) }
        var pendingAction by rememberSaveable { mutableIntStateOf(PENDING_NONE) }
        var showSaveDialog by rememberSaveable { mutableStateOf(false) }
        var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
        var gpsEnabled by remember { mutableStateOf(viewModel.isGpsProviderEnabled()) }

        val hasFineLocation = remember(permissionTick, context) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }

        val permissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions()
        ) { result ->
            permissionTick += 1
            val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true
            if (granted) {
                when (pendingAction) {
                    PENDING_FRESH -> viewModel.startFreshRecording()
                    PENDING_RESUME -> viewModel.resumeRecording()
                }
            }
            pendingAction = PENDING_NONE
        }

        val requestPermission: () -> Unit = {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }

        LaunchedEffect(runtimeStatus) {
            viewModel.onRuntimeStatusChanged(runtimeStatus)
        }

        DisposableEffect(lifecycleOwner, viewModel, activity) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_STOP -> {
                        if (activity?.isChangingConfigurations != true) {
                            viewModel.onAppBackgrounded()
                        }
                    }
                    Lifecycle.Event.ON_RESUME -> {
                        permissionTick += 1
                        gpsEnabled = viewModel.isGpsProviderEnabled()
                    }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        DisposableEffect(viewModel, activity) {
            onDispose {
                if (activity?.isChangingConfigurations != true) {
                    viewModel.onScreenLeaving()
                }
            }
        }

        LaunchedEffect(viewModel.phase) {
            if (viewModel.phase != GpsRecordPhase.STOPPED) {
                showSaveDialog = false
                showDiscardDialog = false
            }
        }

        val detailRecord = if (detailId.isEmpty()) {
            null
        } else {
            viewModel.routes.firstOrNull { it.id == detailId }
        }

        LaunchedEffect(page, detailRecord?.id) {
            if (page == PAGE_DETAIL && detailRecord == null && detailId.isNotEmpty()) {
                page = PAGE_ROUTES
                detailId = ""
            }
        }

        val requestStart: (Boolean) -> Unit = { resume ->
            viewModel.onRuntimeStatusChanged(runtimeStatus)
            if (runtimeStatus != SpoofRuntimeStatus.INACTIVE) {
                viewModel.reportRuntimeNotInactive()
            } else if (hasFineLocation) {
                if (resume) viewModel.resumeRecording() else viewModel.startFreshRecording()
            } else {
                pendingAction = if (resume) PENDING_RESUME else PENDING_FRESH
                requestPermission()
            }
        }

        val openRoutes: () -> Unit = {
            viewModel.onRecorderPageLeft()
            viewModel.refreshRoutes()
            page = PAGE_ROUTES
        }

        val navigateBack: () -> Unit = {
            when (page) {
                PAGE_DETAIL -> {
                    page = PAGE_ROUTES
                    detailId = ""
                }
                PAGE_ROUTES -> page = PAGE_RECORDER
                else -> {
                    if (viewModel.phase == GpsRecordPhase.RECORDING) {
                        viewModel.onScreenLeaving()
                    }
                    onBack()
                }
            }
        }

        BackHandler(onBack = navigateBack)

        val phase = viewModel.phase
        val statusBadge: Pair<Int, GpsChipTone> = when {
            runtimeStatus != SpoofRuntimeStatus.INACTIVE ->
                R.string.gps_status_paused to GpsChipTone.MUTED
            phase == GpsRecordPhase.RECORDING ->
                R.string.gps_status_recording to GpsChipTone.ACCENT
            phase == GpsRecordPhase.STOPPED ->
                R.string.gps_status_stopped to GpsChipTone.WARNING
            phase == GpsRecordPhase.SAVED ->
                R.string.gps_status_saved to GpsChipTone.SUCCESS
            else ->
                R.string.gps_status_ready to GpsChipTone.MUTED
        }

        val headerTitle = when (page) {
            PAGE_ROUTES -> stringResource(R.string.gps_routes_title)
            PAGE_DETAIL -> stringResource(R.string.gps_detail_title)
            else -> stringResource(R.string.gps_title)
        }
        val headerSubtitle = when (page) {
            PAGE_RECORDER -> stringResource(R.string.gps_subtitle)
            PAGE_ROUTES -> stringResource(R.string.gps_routes_subtitle, viewModel.routes.size)
            else -> detailRecord?.let { formatDateShort(it.savedAtMs) }
        }
        val headerTrailing: (@Composable () -> Unit)? = when (page) {
            PAGE_RECORDER -> {
                {
                    GpsStatusChip(
                        text = stringResource(statusBadge.first),
                        tone = statusBadge.second
                    )
                }
            }
            PAGE_DETAIL -> {
                if (detailRecord != null) {
                    {
                        GpsStatusChip(
                            text = stringResource(R.string.gps_routes_badge_real),
                            tone = GpsChipTone.ACCENT
                        )
                    }
                } else {
                    null
                }
            }
            else -> null
        }

        GpsBackground {
            Column(modifier = Modifier.fillMaxSize()) {
                GpsHeader(
                    title = headerTitle,
                    subtitle = headerSubtitle,
                    onBack = navigateBack,
                    trailing = headerTrailing
                )
                when (page) {
                    PAGE_RECORDER -> GpsRecorderPage(
                        viewModel = viewModel,
                        runtimeStatus = runtimeStatus,
                        hasFineLocation = hasFineLocation,
                        gpsEnabled = gpsEnabled,
                        onRequestStart = requestStart,
                        onRequestPermission = requestPermission,
                        onOpenAppSettings = { launchAppSettings(context) },
                        onOpenLocationSettings = { launchLocationSettings(context) },
                        onDismissNotice = viewModel::dismissNotice,
                        onSaveRequested = {
                            viewModel.clearSaveError()
                            showSaveDialog = true
                        },
                        onDiscardRequested = { showDiscardDialog = true },
                        onViewRoutes = openRoutes,
                        modifier = Modifier.weight(1f)
                    )
                    PAGE_ROUTES -> GpsRoutesContent(
                        routes = viewModel.routes,
                        isLoading = viewModel.isLoadingRoutes,
                        loadError = viewModel.routesLoadError,
                        skippedFiles = viewModel.skippedFiles,
                        onRetry = viewModel::refreshRoutes,
                        onOpenRoute = { id ->
                            detailId = id
                            page = PAGE_DETAIL
                        },
                        modifier = Modifier.weight(1f)
                    )
                    else -> GpsRouteDetailContent(
                        record = detailRecord,
                        deleteFailed = viewModel.notice == GpsNotice.DELETE_FAILED,
                        onDismissError = viewModel::dismissNotice,
                        onDelete = viewModel::deleteRoute,
                        onViewRoutes = {
                            page = PAGE_ROUTES
                            detailId = ""
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (showSaveDialog && phase == GpsRecordPhase.STOPPED) {
            GpsSaveDialog(
                points = viewModel.points,
                isSaving = viewModel.isSaving,
                saveError = viewModel.saveError,
                onDismiss = {
                    if (!viewModel.isSaving) {
                        showSaveDialog = false
                        viewModel.clearSaveError()
                    }
                },
                onConfirm = { name -> viewModel.saveRecording(name) },
                onClearError = viewModel::clearSaveError
            )
        }

        if (showDiscardDialog && phase == GpsRecordPhase.STOPPED) {
            GpsConfirmDialog(
                title = stringResource(R.string.gps_discard_title),
                body = stringResource(R.string.gps_discard_body),
                confirmLabel = stringResource(R.string.gps_discard_confirm),
                onConfirm = {
                    showDiscardDialog = false
                    viewModel.discardPending()
                },
                onDismiss = { showDiscardDialog = false },
                destructive = true
            )
        }
    }
}

@Composable
private fun GpsRecorderPage(
    viewModel: GpsRecordingViewModel,
    runtimeStatus: SpoofRuntimeStatus,
    hasFineLocation: Boolean,
    gpsEnabled: Boolean,
    onRequestStart: (Boolean) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onDismissNotice: () -> Unit,
    onSaveRequested: () -> Unit,
    onDiscardRequested: () -> Unit,
    onViewRoutes: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalGpsColors.current
    val phase = viewModel.phase
    val points = viewModel.points

    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (runtimeStatus != SpoofRuntimeStatus.INACTIVE) {
                val body = when (runtimeStatus) {
                    SpoofRuntimeStatus.CHECKING -> stringResource(R.string.gps_runtime_checking)
                    SpoofRuntimeStatus.ACTIVE -> stringResource(R.string.gps_runtime_active)
                    SpoofRuntimeStatus.UNKNOWN -> stringResource(R.string.gps_runtime_unknown)
                    SpoofRuntimeStatus.INACTIVE -> ""
                }
                val tone = when (runtimeStatus) {
                    SpoofRuntimeStatus.CHECKING -> GpsBannerTone.INFO
                    SpoofRuntimeStatus.ACTIVE -> GpsBannerTone.ERROR
                    SpoofRuntimeStatus.UNKNOWN -> GpsBannerTone.WARNING
                    SpoofRuntimeStatus.INACTIVE -> GpsBannerTone.INFO
                }
                GpsInfoBanner(
                    title = stringResource(R.string.gps_runtime_blocked_title),
                    body = body,
                    tone = tone
                )
            }

            if (!hasFineLocation) {
                GpsInfoBanner(
                    title = stringResource(R.string.gps_permission_title),
                    body = stringResource(R.string.gps_permission_body),
                    tone = GpsBannerTone.WARNING,
                    actionLabel = stringResource(R.string.gps_permission_action),
                    onAction = onRequestPermission
                )
                GpsTextButton(
                    text = stringResource(R.string.gps_permission_settings),
                    onClick = onOpenAppSettings
                )
            }

            if (hasFineLocation && !gpsEnabled) {
                GpsInfoBanner(
                    title = stringResource(R.string.gps_gps_off_title),
                    body = stringResource(R.string.gps_gps_off_body),
                    tone = GpsBannerTone.WARNING,
                    actionLabel = stringResource(R.string.gps_gps_off_action),
                    onAction = onOpenLocationSettings
                )
            }

            val notice = viewModel.notice
            if (notice != null) {
                GpsInfoBanner(
                    title = null,
                    body = noticeText(notice),
                    tone = noticeTone(notice),
                    onDismiss = onDismissNotice
                )
            }

            val saved = viewModel.lastSavedRoute
            if (phase == GpsRecordPhase.SAVED && saved != null) {
                GpsInfoBanner(
                    title = stringResource(R.string.gps_saved_title),
                    body = stringResource(R.string.gps_saved_body, saved.name),
                    tone = GpsBannerTone.SUCCESS
                )
            }

            val lastPoint = points.lastOrNull()
            val accuracyText = if (lastPoint != null) {
                stringResource(R.string.gps_accuracy, lastPoint.accuracyMeters)
            } else {
                stringResource(R.string.gps_accuracy_pending)
            }

            Box {
                GpsTrackPreview(
                    points = points,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(236.dp)
                )
                GpsOverlayPill(
                    text = stringResource(R.string.gps_preview_title),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                )
                GpsOverlayPill(
                    text = accuracyText,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                )
                GpsOverlayPill(
                    text = stringResource(R.string.gps_detail_datum_value),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                )
                GpsOverlayPill(
                    text = stringResource(R.string.gps_points_count, points.size),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                )
                if (points.isEmpty()) {
                    Text(
                        text = stringResource(R.string.gps_preview_waiting),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 48.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.gps_elapsed),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                Text(
                    text = formatElapsed(viewModel.elapsedMs),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Light,
                        fontSize = 42.sp
                    ),
                    color = colors.textPrimary
                )
            }

            GpsMetricRow(
                metrics = listOf(
                    GpsMetric(
                        label = stringResource(R.string.gps_metric_distance),
                        value = gpsDistanceText(GpsTrackPolicy.distanceMeters(points))
                    ),
                    GpsMetric(
                        label = stringResource(R.string.gps_metric_points),
                        value = points.size.toString()
                    ),
                    GpsMetric(
                        label = stringResource(R.string.gps_metric_pace),
                        value = gpsPaceText(points)
                    )
                )
            )

            if (phase == GpsRecordPhase.RECORDING) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.gps_signal_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    GpsStatusChip(
                        text = signalText(viewModel.signal),
                        tone = signalTone(viewModel.signal)
                    )
                }
            }

            Text(
                text = stringResource(
                    if (phase == GpsRecordPhase.RECORDING) {
                        R.string.gps_note_recording
                    } else {
                        R.string.gps_note_idle
                    }
                ),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )

            if (phase == GpsRecordPhase.STOPPED && points.size < 2) {
                Text(
                    text = stringResource(
                        if (points.size == 1) {
                            R.string.gps_hint_one_point
                        } else {
                            R.string.gps_hint_need_two
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.warning
                )
            }

            if (runtimeStatus != SpoofRuntimeStatus.INACTIVE) {
                Text(
                    text = stringResource(R.string.gps_hint_not_inactive),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.warning
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
        ) {
            GpsDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (phase) {
                    GpsRecordPhase.IDLE -> {
                        GpsPrimaryButton(
                            text = stringResource(R.string.gps_action_start),
                            onClick = { onRequestStart(false) },
                            enabled = runtimeStatus == SpoofRuntimeStatus.INACTIVE &&
                                !viewModel.isSaving
                        )
                        GpsSecondaryButton(
                            text = stringResource(R.string.gps_action_view_routes),
                            onClick = onViewRoutes
                        )
                    }
                    GpsRecordPhase.RECORDING -> {
                        GpsPrimaryButton(
                            text = stringResource(R.string.gps_action_stop),
                            onClick = viewModel::stopRecording,
                            destructive = true
                        )
                    }
                    GpsRecordPhase.STOPPED -> {
                        GpsPrimaryButton(
                            text = stringResource(R.string.gps_action_save),
                            onClick = onSaveRequested,
                            enabled = points.size >= GpsTrackPolicy.MIN_SAVE_POINTS &&
                                !viewModel.isSaving
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GpsSecondaryButton(
                                text = stringResource(R.string.gps_action_resume),
                                onClick = { onRequestStart(true) },
                                modifier = Modifier.weight(1f),
                                enabled = runtimeStatus == SpoofRuntimeStatus.INACTIVE &&
                                    !viewModel.isSaving
                            )
                            GpsSecondaryButton(
                                text = stringResource(R.string.gps_action_discard),
                                onClick = onDiscardRequested,
                                modifier = Modifier.weight(1f),
                                enabled = !viewModel.isSaving
                            )
                        }
                        GpsTextButton(
                            text = stringResource(R.string.gps_action_view_routes),
                            onClick = onViewRoutes,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                    GpsRecordPhase.SAVED -> {
                        GpsPrimaryButton(
                            text = stringResource(R.string.gps_action_new),
                            onClick = { onRequestStart(false) },
                            enabled = runtimeStatus == SpoofRuntimeStatus.INACTIVE
                        )
                        GpsSecondaryButton(
                            text = stringResource(R.string.gps_action_view_routes),
                            onClick = onViewRoutes
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun signalText(state: GpsSignalState): String {
    return when (state) {
        GpsSignalState.ACQUIRING -> stringResource(R.string.gps_signal_acquiring)
        GpsSignalState.ACTIVE -> stringResource(R.string.gps_signal_strong)
        GpsSignalState.WEAK -> stringResource(R.string.gps_signal_weak)
        GpsSignalState.NO_SIGNAL -> stringResource(R.string.gps_signal_none)
        GpsSignalState.GPS_OFF -> stringResource(R.string.gps_signal_gps_off)
    }
}

private fun signalTone(state: GpsSignalState): GpsChipTone {
    return when (state) {
        GpsSignalState.ACQUIRING -> GpsChipTone.MUTED
        GpsSignalState.ACTIVE -> GpsChipTone.SUCCESS
        GpsSignalState.WEAK -> GpsChipTone.WARNING
        GpsSignalState.NO_SIGNAL -> GpsChipTone.DANGER
        GpsSignalState.GPS_OFF -> GpsChipTone.DANGER
    }
}

@Composable
private fun noticeText(notice: GpsNotice): String {
    return when (notice) {
        GpsNotice.AUTO_STOP_BACKGROUND -> stringResource(R.string.gps_notice_auto_stop_background)
        GpsNotice.AUTO_STOP_LEFT_PAGE -> stringResource(R.string.gps_notice_auto_stop_left_page)
        GpsNotice.AUTO_STOP_RUNTIME_STATUS -> stringResource(R.string.gps_notice_auto_stop_status)
        GpsNotice.AUTO_STOP_GPS -> stringResource(R.string.gps_notice_auto_stop_gps)
        GpsNotice.MOCK_DISCARDED -> stringResource(R.string.gps_notice_mock)
        GpsNotice.NO_POINTS -> stringResource(R.string.gps_notice_no_points)
        GpsNotice.ONE_POINT -> stringResource(R.string.gps_notice_one_point)
        GpsNotice.DRAFT_RESTORED -> stringResource(R.string.gps_notice_draft_restored)
        GpsNotice.DISCARDED -> stringResource(R.string.gps_notice_discarded)
        GpsNotice.GPS_DISABLED -> stringResource(R.string.gps_notice_gps_disabled)
        GpsNotice.PERMISSION_MISSING -> stringResource(R.string.gps_notice_permission_missing)
        GpsNotice.RECORDER_FAILED -> stringResource(R.string.gps_notice_recorder_failed)
        GpsNotice.RUNTIME_NOT_INACTIVE -> stringResource(R.string.gps_notice_runtime_not_inactive)
        GpsNotice.DELETE_FAILED -> stringResource(R.string.gps_notice_delete_failed)
    }
}

private fun noticeTone(notice: GpsNotice): GpsBannerTone {
    return when (notice) {
        GpsNotice.MOCK_DISCARDED,
        GpsNotice.RECORDER_FAILED,
        GpsNotice.DELETE_FAILED -> GpsBannerTone.ERROR
        GpsNotice.NO_POINTS,
        GpsNotice.DISCARDED -> GpsBannerTone.INFO
        GpsNotice.DRAFT_RESTORED -> GpsBannerTone.SUCCESS
        else -> GpsBannerTone.WARNING
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}

private fun launchAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    )
    if (context !is Activity) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun launchLocationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
    if (context !is Activity) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
