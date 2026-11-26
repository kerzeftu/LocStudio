package com.vincenthzr.locationspoofer.ui.screen.tabs.location

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vincenthzr.locationspoofer.data.model.AppState
import com.vincenthzr.locationspoofer.data.model.SavedLocation
import com.vincenthzr.locationspoofer.data.state.SpoofRuntimeStatus
import com.vincenthzr.locationspoofer.ui.R
import com.vincenthzr.locationspoofer.ui.screen.CoordinateInputCard
import com.vincenthzr.locationspoofer.ui.screen.tabs.AtlasStatusEvidencePanel
import com.vincenthzr.locationspoofer.ui.screen.tabs.AtlasStatusIndicator
import com.vincenthzr.locationspoofer.ui.screen.tabs.atlasStatusColor
import com.vincenthzr.locationspoofer.ui.screen.tabs.atlasStatusLabelRes
import com.vincenthzr.locationspoofer.ui.screen.tabs.atlasStatusSubtitleRes
import com.vincenthzr.locationspoofer.ui.theme.AppColors
import com.vincenthzr.locationspoofer.ui.theme.noRippleClickable
import com.vincenthzr.locationspoofer.viewmodel.MainViewModel
import java.util.Locale

/**
 * A1 地图工作台的底部可展开操作抽屉。
 *
 * 折叠时保留：搜索、运行状态（文字 + 形状 + 颜色）、目标坐标、主操作（停止/定点模拟）。
 * 展开后追加：状态依据面板、环境点采集、坐标编辑、收藏地点。
 * 停止动作在 ACTIVE / UNKNOWN / 本地正在模拟时始终可见，绝不因折叠或状态不明而被隐藏。
 */
@Composable
fun AtlasLocationDrawer(
    modifier: Modifier = Modifier,
    uiState: AppState,
    isDark: Boolean,
    panelState: LocationPanelState,
    onPanelStateChange: (LocationPanelState) -> Unit,
    viewModel: MainViewModel,
    tabBarHeight: Dp,
    runtimeStatus: SpoofRuntimeStatus,
    onSaveClick: () -> Unit,
    onCustomClick: () -> Unit,
    onStartFixedSpoofing: () -> Unit,
    onStopSpoofing: () -> Unit,
    onSelectSavedLocation: (SavedLocation) -> Unit,
    onDeleteSavedLocation: (SavedLocation) -> Unit,
    onToggleEnvironmentCollection: () -> Unit,
    searchBar: @Composable (Modifier) -> Unit
) {
    val expanded = panelState == LocationPanelState.EXPANDED
    val toggle: () -> Unit = {
        onPanelStateChange(if (expanded) LocationPanelState.DEFAULT else LocationPanelState.EXPANDED)
    }

    var dragAccumulator by remember { mutableFloatStateOf(0f) }
    val dragGestureModifier = Modifier.pointerInput(panelState) {
        detectVerticalDragGestures(
            onDragStart = { dragAccumulator = 0f },
            onVerticalDrag = { _, dragAmount -> dragAccumulator += dragAmount },
            onDragEnd = {
                if (dragAccumulator < -24f && !expanded) {
                    onPanelStateChange(LocationPanelState.EXPANDED)
                } else if (dragAccumulator > 24f && expanded) {
                    onPanelStateChange(LocationPanelState.DEFAULT)
                }
                dragAccumulator = 0f
            },
            onDragCancel = { dragAccumulator = 0f }
        )
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "atlas_drawer_chevron"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .padding(bottom = (tabBarHeight + 8.dp).coerceAtLeast(0.dp)),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        searchBar(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 12.dp,
                    shape = RoundedCornerShape(26.dp),
                    ambientColor = Color.Black.copy(alpha = 0.18f),
                    spotColor = Color.Black.copy(alpha = 0.22f)
                ),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, AppColors.line(isDark))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                // 顶部药丸：可点击、可上下拖拽展开/折叠
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 2.dp)
                        .then(dragGestureModifier)
                        .noRippleClickable(onClick = toggle),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(AppColors.textSecondary(isDark).copy(alpha = 0.35f))
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(dragGestureModifier)
                        .noRippleClickable(onClick = toggle)
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AtlasStatusIndicator(status = runtimeStatus, isDark = isDark, size = 22.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(atlasStatusLabelRes(runtimeStatus)),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(atlasStatusSubtitleRes(runtimeStatus)),
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            color = AppColors.textSecondary(isDark),
                            maxLines = 2
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = stringResource(
                            if (expanded) R.string.atlas_drawer_collapse
                            else R.string.atlas_drawer_expand
                        ),
                        tint = AppColors.accent(isDark),
                        modifier = Modifier
                            .size(22.dp)
                            .rotate(chevronRotation)
                    )
                }

                Spacer(Modifier.height(8.dp))

                // 目标坐标摘要：始终可见，点击“编辑”走既有自定义坐标弹窗
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isDark) Color.White.copy(alpha = 0.04f)
                            else Color.Black.copy(alpha = 0.03f)
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.atlas_coordinates_summary),
                            fontSize = 10.sp,
                            letterSpacing = 1.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AppColors.textSecondary(isDark)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${formatCoord(uiState.latitudeInput)}, ${formatCoord(uiState.longitudeInput)}",
                            fontSize = 12.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    TextButton(
                        onClick = onCustomClick,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 10.dp,
                            vertical = 2.dp
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.atlas_edit_coordinates),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AppColors.accent(isDark)
                        )
                    }
                }

                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically(tween(220)) + fadeIn(tween(160)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(120))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(10.dp))
                        AtlasStatusEvidencePanel(
                            status = runtimeStatus,
                            isDark = isDark,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (runtimeStatus == SpoofRuntimeStatus.UNKNOWN) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.atlas_status_unknown_warning),
                                fontSize = 10.5.sp,
                                lineHeight = 15.sp,
                                color = atlasStatusColor(SpoofRuntimeStatus.UNKNOWN, isDark)
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        EnvironmentCollectionRow(
                            uiState = uiState,
                            isDark = isDark,
                            onToggleCollection = onToggleEnvironmentCollection
                        )

                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = AppColors.line(isDark))
                        Spacer(Modifier.height(12.dp))

                        CoordinateInputCard(
                            viewModel = viewModel,
                            uiState = uiState,
                            isDark = isDark,
                            onSaveClick = onSaveClick,
                            onCustomClick = onCustomClick
                        )

                        Spacer(Modifier.height(12.dp))

                        SavedLocationsCard(
                            savedLocations = uiState.savedLocations,
                            panelState = panelState,
                            isDark = isDark,
                            onSelect = onSelectSavedLocation,
                            onDelete = onDeleteSavedLocation,
                            onToggleExpand = toggle,
                            dragGestureModifier = Modifier
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // 主操作：停止永远可达；UNKNOWN 时同时给出“停止”和手动“定点模拟”
                when {
                    uiState.isSpoofingActive || runtimeStatus == SpoofRuntimeStatus.ACTIVE -> {
                        Button(
                            onClick = onStopSpoofing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            )
                        ) {
                            Icon(
                                Icons.Rounded.StopCircle,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.stop_simulation),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    runtimeStatus == SpoofRuntimeStatus.CHECKING -> {
                        Button(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.atlas_status_checking),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    runtimeStatus == SpoofRuntimeStatus.UNKNOWN -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onStopSpoofing,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(
                                    1.dp,
                                    atlasStatusColor(SpoofRuntimeStatus.UNKNOWN, isDark)
                                )
                            ) {
                                Text(
                                    text = stringResource(R.string.stop_simulation),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Button(
                                onClick = onStartFixedSpoofing,
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(50.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.MyLocation,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.fixed_simulation),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    else -> {
                        Button(
                            onClick = onStartFixedSpoofing,
                            enabled = !uiState.isSavingConfig,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            if (uiState.isSavingConfig) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.MyLocation,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    if (uiState.isSavingConfig) R.string.starting_ellipsis
                                    else R.string.fixed_simulation
                                ),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 定位页的环境点采集入口：与收藏、浏览已存点位明确分开。
 * 复用现有的连续扫描动作与状态，不新增定位或采集接口。
 */
@Composable
private fun EnvironmentCollectionRow(
    uiState: AppState,
    isDark: Boolean,
    onToggleCollection: () -> Unit
) {
    val scanning = uiState.isContinuousScanning
    val stopping = uiState.isStoppingCollection
    val blocked = uiState.isSpoofingActive && !scanning
    val accent = if (scanning) MaterialTheme.colorScheme.error else AppColors.accent(isDark)
    val container = if (scanning) {
        MaterialTheme.colorScheme.error.copy(alpha = 0.08f)
    } else {
        AppColors.accentContainer(isDark)
    }
    val actionColor = when {
        blocked -> AppColors.textSecondary(isDark).copy(alpha = 0.6f)
        scanning -> MaterialTheme.colorScheme.error
        else -> AppColors.accent(isDark)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(container)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Rounded.Radar,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = stringResource(R.string.workspace_location_collect_title),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = when {
                    stopping -> stringResource(R.string.collection_stopping)
                    scanning -> stringResource(
                        R.string.workspace_location_collect_progress,
                        uiState.scannedWifiCount,
                        uiState.scannedCellCount,
                        uiState.scannedBluetoothCount
                    )

                    blocked -> stringResource(R.string.workspace_location_collect_spoofing_hint)
                    else -> stringResource(R.string.workspace_location_collect_desc)
                },
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                color = AppColors.textSecondary(isDark),
                maxLines = 2
            )
        }
        Spacer(Modifier.width(8.dp))
        if (stopping) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = AppColors.textSecondary(isDark)
            )
        } else {
            TextButton(
                onClick = onToggleCollection,
                enabled = !blocked,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 10.dp,
                    vertical = 2.dp
                )
            ) {
                Text(
                    text = stringResource(
                        if (scanning) R.string.stop_collection else R.string.start_collection
                    ),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = actionColor
                )
            }
        }
    }
}

private fun formatCoord(raw: String): String =
    raw.toDoubleOrNull()?.let { String.format(Locale.US, "%.6f", it) } ?: "—"
