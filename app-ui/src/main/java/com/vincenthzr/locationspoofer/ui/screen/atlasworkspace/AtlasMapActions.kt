package com.vincenthzr.locationspoofer.ui.screen.atlasworkspace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vincenthzr.locationspoofer.data.model.AppState
import com.vincenthzr.locationspoofer.data.model.RoutePlanStage
import com.vincenthzr.locationspoofer.data.state.SpoofRuntimeStatus
import com.vincenthzr.locationspoofer.ui.R
import com.vincenthzr.locationspoofer.ui.screen.fieldcapture.AtlasCapture
import com.vincenthzr.locationspoofer.ui.theme.AccentBlue

/**
 * 定位/路线主屏共享的两个任务按钮：
 * 左侧是真实采集，右侧是当前工作区的虚拟定位（或路线模拟）启动/停止。
 *
 * 只负责按钮行本身：调用方提供底板与位置，因而定位页可以把这行放进抽屉底部，
 * 路线页可以把它作为任务面板的第二行。采集入口在模拟运行中不会偷偷开始，
 * 而是先要求结束当前模拟（PRD §3/§5 的会话互斥）。
 */
@Composable
fun AtlasMapActions(
    uiState: AppState,
    isRoute: Boolean,
    capture: AtlasCapture,
    modifier: Modifier = Modifier,
    onStartLocationSpoofing: () -> Unit,
    onStopSpoofing: () -> Unit,
    onStartRouteSimulation: () -> Unit,
    onStopRoute: () -> Unit
) {
    var showCaptureConflict by remember { mutableStateOf(false) }

    val runtimeStatus = uiState.spoofRuntimeStatus
    val routeRunning = uiState.routePlanStage == RoutePlanStage.RUNNING
    val simulationActive =
        uiState.isSpoofingActive || runtimeStatus == SpoofRuntimeStatus.ACTIVE || routeRunning
    // 运行状态确认中或无法确认时，真实采集入口不可用（不假装空闲，也不假装已启动）。
    val captureEnabled = runtimeStatus != SpoofRuntimeStatus.CHECKING &&
        runtimeStatus != SpoofRuntimeStatus.UNKNOWN

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = {
                if (simulationActive) {
                    showCaptureConflict = true
                } else {
                    capture.open()
                }
            },
            enabled = captureEnabled,
            modifier = Modifier
                .weight(1f)
                .height(50.dp),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            Icon(
                Icons.Rounded.AddLocationAlt,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = stringResource(R.string.atlas_map_start_capture),
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                maxLines = 1
            )
        }

        Box(
            modifier = Modifier
                .weight(1.15f)
                .height(50.dp)
        ) {
            if (isRoute) {
                RouteMapActions(
                    stage = uiState.routePlanStage,
                    onStartRouteSimulation = onStartRouteSimulation,
                    onStopRoute = onStopRoute
                )
            } else if (routeRunning) {
                // 切到定位模式时，路线模拟仍是同一个运行会话：这里原位停止它。
                RouteMapActions(
                    stage = RoutePlanStage.RUNNING,
                    onStartRouteSimulation = onStartRouteSimulation,
                    onStopRoute = onStopRoute
                )
            } else {
                LocationMapActions(
                    runtimeStatus = runtimeStatus,
                    isSpoofingActive = uiState.isSpoofingActive,
                    onStartLocationSpoofing = onStartLocationSpoofing,
                    onStopSpoofing = onStopSpoofing
                )
            }
        }
    }

    if (showCaptureConflict) {
        AlertDialog(
            onDismissRequest = { showCaptureConflict = false },
            title = { Text(stringResource(R.string.atlas_map_capture_conflict_title)) },
            text = { Text(stringResource(R.string.atlas_map_capture_conflict_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCaptureConflict = false
                        onStopRoute()
                        onStopSpoofing()
                    }
                ) {
                    Text(stringResource(R.string.atlas_map_end_simulation))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCaptureConflict = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun LocationMapActions(
    runtimeStatus: SpoofRuntimeStatus,
    isSpoofingActive: Boolean,
    onStartLocationSpoofing: () -> Unit,
    onStopSpoofing: () -> Unit
) {
    val running = isSpoofingActive || runtimeStatus == SpoofRuntimeStatus.ACTIVE
    when {
        running -> Button(
            onClick = onStopSpoofing,
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.error
            ),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            Icon(Icons.Rounded.StopCircle, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                stringResource(R.string.atlas_map_stop_location),
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                maxLines = 1
            )
        }

        runtimeStatus == SpoofRuntimeStatus.CHECKING -> OutlinedButton(
            onClick = {},
            enabled = false,
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(5.dp))
            Text(
                stringResource(R.string.atlas_status_checking),
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                maxLines = 1
            )
        }

        runtimeStatus == SpoofRuntimeStatus.UNKNOWN -> OutlinedButton(
            onClick = onStopSpoofing,
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            Icon(Icons.Rounded.StopCircle, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                stringResource(R.string.stop_simulation),
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                maxLines = 1
            )
        }

        else -> Button(
            onClick = onStartLocationSpoofing,
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            Icon(Icons.Rounded.MyLocation, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                stringResource(R.string.atlas_map_start_location),
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RouteMapActions(
    stage: RoutePlanStage,
    onStartRouteSimulation: () -> Unit,
    onStopRoute: () -> Unit
) {
    when (stage) {
        RoutePlanStage.RUNNING -> Button(
            onClick = onStopRoute,
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.error
            ),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            Icon(Icons.Rounded.StopCircle, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                stringResource(R.string.atlas_map_stop_route),
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                maxLines = 1
            )
        }

        RoutePlanStage.READY -> Button(
            onClick = onStartRouteSimulation,
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                stringResource(R.string.atlas_map_start_route),
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                maxLines = 1
            )
        }

        else -> OutlinedButton(
            onClick = {},
            enabled = false,
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            Text(
                stringResource(R.string.atlas_map_route_not_ready),
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                maxLines = 1
            )
        }
    }
}
