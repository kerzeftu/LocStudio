package com.vincenthzr.locationspoofer.ui.screen.fieldcapture

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vincenthzr.locationspoofer.ui.R
import com.vincenthzr.locationspoofer.ui.theme.AccentOrange
import com.vincenthzr.locationspoofer.ui.theme.AppColors
import com.vincenthzr.locationspoofer.ui.theme.ErrorRed
import com.vincenthzr.locationspoofer.ui.theme.ErrorRedLight
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale

/**
 * 地图内紧凑进度卡：四来源状态、真实 GPS 点数、已用时和暂停/结束。
 *
 * 只负责展示和转发用户意图；生命周期、权限、关联与落盘都在 [AtlasCapture] 内。
 * 由 T02 地图在 capture.isEngaged 时替换常规任务面板使用。
 */
@Composable
fun AtlasCaptureControls(
    capture: AtlasCapture,
    modifier: Modifier = Modifier
) {
    val phase = capture.phase
    if (phase != AtlasCapturePhase.WAITING &&
        phase != AtlasCapturePhase.RECORDING &&
        phase != AtlasCapturePhase.PAUSED
    ) {
        return
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accent = AppColors.accent(isDark)
    val secondary = AppColors.textSecondary(isDark)

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(phase) {
        while (isActive) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = AppColors.overlay(isDark),
        border = BorderStroke(1.dp, AppColors.line(isDark)),
        shadowElevation = 8.dp
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.atlas_capture_controls_title),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (capture.isPartialCapture) {
                    PartialBadge(isDark = isDark)
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.Bottom) {
                Metric(
                    label = stringResource(R.string.atlas_capture_points_label),
                    value = capture.points.size.toString(),
                    valueColor = accent
                )
                Spacer(Modifier.width(24.dp))
                Metric(
                    label = stringResource(R.string.atlas_capture_elapsed_label),
                    value = formatElapsed(capture.elapsedMs(nowMs)),
                    valueColor = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.weight(1f))
            }

            Spacer(Modifier.height(8.dp))

            capture.sourceStatuses.forEach { status ->
                SourceRow(
                    status = status,
                    nowMs = nowMs,
                    isDark = isDark
                )
            }

            when (phase) {
                AtlasCapturePhase.WAITING -> {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.atlas_capture_waiting_title),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.atlas_capture_waiting_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = secondary
                    )
                }

                AtlasCapturePhase.PAUSED -> {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.atlas_capture_paused_title),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(pauseReasonRes(capture.pauseReason)),
                        style = MaterialTheme.typography.bodySmall,
                        color = secondary
                    )
                    capture.resumeBlocked?.let { issue ->
                        Text(
                            text = stringResource(issueRes(issue)),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isDark) ErrorRed else ErrorRedLight
                        )
                        if (issue == AtlasCaptureIssue.GPS_OFF ||
                            issue == AtlasCaptureIssue.LOCATION_SERVICES_OFF
                        ) {
                            TextButton(
                                onClick = capture::openLocationSettings,
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                            ) {
                                Text(stringResource(R.string.atlas_capture_open_settings))
                            }
                        }
                    }
                }

                else -> Unit
            }

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (phase == AtlasCapturePhase.PAUSED) {
                    TextButton(
                        onClick = capture::resume,
                        enabled = capture.resumeBlocked == null
                    ) {
                        Text(stringResource(R.string.atlas_capture_action_resume))
                    }
                } else {
                    TextButton(onClick = capture::pause) {
                        Text(stringResource(R.string.atlas_capture_action_pause))
                    }
                }
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = capture::requestFinish,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    Text(stringResource(R.string.atlas_capture_action_finish))
                }
            }
        }
    }
}

@Composable
private fun PartialBadge(isDark: Boolean) {
    Surface(
        shape = RoundedCornerShape(50),
        color = AppColors.accentContainer(isDark)
    ) {
        Text(
            text = stringResource(R.string.atlas_capture_partial_badge),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
            color = AppColors.accent(isDark),
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun Metric(
    label: String,
    value: String,
    valueColor: Color
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp),
            color = AppColors.textSecondary(
                MaterialTheme.colorScheme.background.luminance() < 0.5f
            )
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = valueColor,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SourceRow(
    status: AtlasSourceStatus,
    nowMs: Long,
    isDark: Boolean
) {
    val dotColor = sourceStateColor(status.state, isDark)
    val stateColor = if (status.state == AtlasSourceState.PAUSED ||
        status.state == AtlasSourceState.EXCLUDED
    ) {
        AppColors.textSecondary(isDark)
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(6.dp),
            shape = CircleShape,
            color = dotColor
        ) {}
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(sourceLabelRes(status.source)),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(64.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stringResource(stateRes(status.state)),
            style = MaterialTheme.typography.labelMedium,
            color = stateColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (status.detail != AtlasSourceDetail.NONE) {
            Text(
                text = " · " + stringResource(detailRes(status.detail)),
                style = MaterialTheme.typography.labelSmall,
                color = AppColors.textSecondary(isDark),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (status.count > 0) {
            Text(
                text = stringResource(R.string.atlas_capture_source_count, status.count),
                style = MaterialTheme.typography.labelSmall,
                color = AppColors.textSecondary(isDark)
            )
            Spacer(Modifier.width(8.dp))
        }
        ageLabel(status, nowMs)?.let { age ->
            Text(
                text = age,
                style = MaterialTheme.typography.labelSmall,
                color = AppColors.textSecondary(isDark)
            )
        }
    }
}

@Composable
private fun ageLabel(status: AtlasSourceStatus, nowMs: Long): String? {
    val last = status.lastObservedAtMs ?: return null
    val seconds = ((nowMs - last).coerceAtLeast(0L) / 1_000L)
    return if (seconds < 60L) {
        stringResource(R.string.atlas_capture_age_seconds, seconds.toInt())
    } else {
        stringResource(R.string.atlas_capture_age_minutes, (seconds / 60L).toInt())
    }
}

private fun formatElapsed(elapsedMs: Long): String {
    val totalSeconds = (elapsedMs / 1_000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

internal fun sourceStateColor(state: AtlasSourceState, isDark: Boolean): Color = when (state) {
    AtlasSourceState.ACTIVE, AtlasSourceState.READY -> AppColors.accent(isDark)
    AtlasSourceState.WAITING, AtlasSourceState.PAUSED -> AppColors.textSecondary(isDark)
    AtlasSourceState.LIMITED, AtlasSourceState.THROTTLED -> AccentOrange
    AtlasSourceState.UNAVAILABLE -> if (isDark) ErrorRed else ErrorRedLight
    AtlasSourceState.EXCLUDED -> AppColors.textSecondary(isDark).copy(alpha = 0.5f)
}

internal fun sourceLabelRes(source: AtlasCaptureSource): Int = when (source) {
    AtlasCaptureSource.GPS -> R.string.atlas_capture_source_gps
    AtlasCaptureSource.WIFI -> R.string.atlas_capture_source_wifi
    AtlasCaptureSource.BLUETOOTH -> R.string.atlas_capture_source_bluetooth
    AtlasCaptureSource.CELL -> R.string.atlas_capture_source_cell
}

internal fun stateRes(state: AtlasSourceState): Int = when (state) {
    AtlasSourceState.READY -> R.string.atlas_capture_state_ready
    AtlasSourceState.WAITING -> R.string.atlas_capture_state_waiting
    AtlasSourceState.ACTIVE -> R.string.atlas_capture_state_active
    AtlasSourceState.PAUSED -> R.string.atlas_capture_state_paused
    AtlasSourceState.LIMITED -> R.string.atlas_capture_state_limited
    AtlasSourceState.THROTTLED -> R.string.atlas_capture_state_throttled
    AtlasSourceState.UNAVAILABLE -> R.string.atlas_capture_state_unavailable
    AtlasSourceState.EXCLUDED -> R.string.atlas_capture_state_excluded
}

internal fun detailRes(detail: AtlasSourceDetail): Int = when (detail) {
    AtlasSourceDetail.NONE -> 0
    AtlasSourceDetail.PERMISSION -> R.string.atlas_capture_detail_permission
    AtlasSourceDetail.HARDWARE_OFF -> R.string.atlas_capture_detail_hardware_off
    AtlasSourceDetail.GPS_OFF -> R.string.atlas_capture_detail_gps_off
    AtlasSourceDetail.LOCATION_SERVICES_OFF -> R.string.atlas_capture_detail_location_services_off
    AtlasSourceDetail.NO_TELEPHONY -> R.string.atlas_capture_detail_no_telephony
    AtlasSourceDetail.NO_SIM -> R.string.atlas_capture_detail_no_sim
    AtlasSourceDetail.NO_BLUETOOTH -> R.string.atlas_capture_detail_no_bluetooth
    AtlasSourceDetail.NO_DATA -> R.string.atlas_capture_detail_no_data
    AtlasSourceDetail.RATE_LIMITED -> R.string.atlas_capture_detail_rate_limited
    AtlasSourceDetail.STALE -> R.string.atlas_capture_detail_stale
    AtlasSourceDetail.WEAK_SIGNAL -> R.string.atlas_capture_detail_weak_signal
    AtlasSourceDetail.ERROR -> R.string.atlas_capture_detail_error
    AtlasSourceDetail.CONFIRMED_PARTIAL -> R.string.atlas_capture_detail_confirmed_partial
}

internal fun pauseReasonRes(reason: AtlasCapturePauseReason): Int = when (reason) {
    AtlasCapturePauseReason.BACKGROUND -> R.string.atlas_capture_paused_background
    AtlasCapturePauseReason.GPS_OFF -> R.string.atlas_capture_paused_gps_off
    else -> R.string.atlas_capture_paused_manual
}

internal fun issueRes(issue: AtlasCaptureIssue): Int = when (issue) {
    AtlasCaptureIssue.NONE -> 0
    AtlasCaptureIssue.RUNTIME_NOT_INACTIVE -> R.string.atlas_capture_issue_runtime_not_inactive
    AtlasCaptureIssue.RUNTIME_CHECKING -> R.string.atlas_capture_issue_runtime_checking
    AtlasCaptureIssue.RUNTIME_UNKNOWN -> R.string.atlas_capture_issue_runtime_unknown
    AtlasCaptureIssue.PERMISSION_DENIED -> R.string.atlas_capture_issue_permission
    AtlasCaptureIssue.GPS_OFF -> R.string.atlas_capture_issue_gps_off
    AtlasCaptureIssue.LOCATION_SERVICES_OFF -> R.string.atlas_capture_issue_location_services_off
    AtlasCaptureIssue.NAME_INVALID -> R.string.atlas_capture_issue_name_invalid
    AtlasCaptureIssue.NO_GPS_FIX -> R.string.atlas_capture_issue_no_gps
    AtlasCaptureIssue.NO_POINTS -> R.string.atlas_capture_issue_no_points
    AtlasCaptureIssue.SAVE_FAILED -> R.string.atlas_capture_issue_save_failed
    AtlasCaptureIssue.STORAGE_FAILED -> R.string.atlas_capture_issue_storage_failed
}
