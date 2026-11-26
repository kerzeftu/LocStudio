package com.vincenthzr.locationspoofer.ui.screen.atlasworkspace

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vincenthzr.locationspoofer.data.model.AppState
import com.vincenthzr.locationspoofer.data.model.RoutePlanStage
import com.vincenthzr.locationspoofer.data.state.SpoofRuntimeStatus
import com.vincenthzr.locationspoofer.ui.R
import com.vincenthzr.locationspoofer.ui.components.AppMapController
import com.vincenthzr.locationspoofer.ui.components.AppMapMarker
import com.vincenthzr.locationspoofer.ui.components.CollectionRouteMapHelper
import com.vincenthzr.locationspoofer.ui.components.MapCoverageHelper
import com.vincenthzr.locationspoofer.ui.components.MarkerType
import com.vincenthzr.locationspoofer.ui.screen.fieldcapture.AtlasCapture
import com.vincenthzr.locationspoofer.ui.screen.fieldcapture.AtlasCaptureControls
import com.vincenthzr.locationspoofer.ui.screen.tabs.AtlasStatusPill
import com.vincenthzr.locationspoofer.ui.screen.tabs.LocationTab
import com.vincenthzr.locationspoofer.ui.screen.tabs.RouteTab
import com.vincenthzr.locationspoofer.ui.theme.AccentGreen
import com.vincenthzr.locationspoofer.ui.theme.AppColors
import com.vincenthzr.locationspoofer.viewmodel.MainViewModel
import com.vincenthzr.locationspoofer.viewmodel.ManageDataViewModel
import org.koin.androidx.compose.koinViewModel

/**
 * 定位与路线共享的地图工作区。
 *
 * shell 只负责地图实例、相机监听和底栏；这里负责：
 * 1. 两种模式共用的地图图层（收藏路线、覆盖点、路线草稿/标记、当前模拟点）；
 * 2. 模式切换时的页面状态保存（草稿在 ViewModel，界面选择用 SaveableStateHolder 保留）；
 * 3. 顶部 Atlas 字标与运行状态胶囊；
 * 4. 真实采集会话进行时接管地图：停止旧图层，将 WGS84 轨迹画在同一张地图上，
 *    只跟随一次起点，不阻止用户手动拖动/缩放。
 *
 * 地图控制器始终复用：这里从不重新初始化地图，也不因切换模式清空草稿。
 */
@Composable
fun AtlasMapWorkspace(
    viewModel: MainViewModel,
    uiState: AppState,
    mapController: AppMapController?,
    isRoute: Boolean,
    isVisible: Boolean,
    capture: AtlasCapture,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val manageDataViewModel: ManageDataViewModel = koinViewModel()
    val manageDataList by manageDataViewModel.uiState.collectAsState()
    val collectionRoutes by viewModel.collectionRoutes.collectAsState()

    val bottomBarHeight = WindowInsets.navigationBars.asPaddingValues()
        .calculateBottomPadding() + 65.dp

    val startBadge = stringResource(R.string.route_start_badge)
    val endBadge = stringResource(R.string.route_end_badge)
    val currentLocationLabel = stringResource(R.string.current_location)
    val captureStartPoint = stringResource(R.string.atlas_map_capture_start_point)

    AtlasMapLayers(
        mapController = mapController,
        uiState = uiState,
        capture = capture,
        isVisible = isVisible,
        isRoute = isRoute,
        collectionRoutes = collectionRoutes,
        manageDataLocations = manageDataList.dataList.map { it.location },
        startBadge = startBadge,
        endBadge = endBadge,
        currentLocationLabel = currentLocationLabel,
        captureStartPoint = captureStartPoint
    )

    val stateHolder = rememberSaveableStateHolder()
    var searchActive by remember(isRoute) { mutableStateOf(false) }
    var locationDrawerSignal by remember { mutableIntStateOf(0) }

    // 离开地图或切换模式时收起顶栏；返回后由页面自己的搜索态重新同步。
    LaunchedEffect(isVisible, isRoute) {
        if (!isVisible) searchActive = false
    }

    Box(modifier = modifier) {
        if (!isVisible) return@Box

        // 顶栏先画，页面自身的搜索遮罩会自然盖住它；搜索展开时整条收起。
        AnimatedVisibility(
            visible = !searchActive,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(120)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            AtlasTopChrome(
                uiState = uiState,
                isDark = isDark,
                isRoute = isRoute,
                capture = capture,
                onStatusClick = if (isRoute) {
                    null
                } else {
                    { locationDrawerSignal++ }
                }
            )
        }

        stateHolder.SaveableStateProvider(if (isRoute) "atlas_route" else "atlas_location") {
            if (isRoute) {
                RouteTab(
                    viewModel = viewModel,
                    uiState = uiState,
                    mapController = mapController,
                    isActive = isVisible,
                    bottomBarHeight = bottomBarHeight,
                    capture = capture,
                    onSearchActiveChange = { searchActive = it }
                )
            } else {
                LocationTab(
                    viewModel = viewModel,
                    uiState = uiState,
                    mapController = mapController,
                    tabBarHeight = bottomBarHeight,
                    capture = capture,
                    expandDrawerSignal = locationDrawerSignal,
                    onSearchActiveChange = { searchActive = it }
                )
            }
        }

        // 采集进行时由 T03 的会话面板接管地图底部；页面自身的任务面板此时不合成。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = bottomBarHeight),
            contentAlignment = Alignment.BottomCenter
        ) {
            AnimatedVisibility(
                visible = capture.isEngaged,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(120))
            ) {
                AtlasCaptureControls(
                    capture = capture,
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
            }
        }
    }
}

/** 顶部：旧版 Atlas 字标（9sp / 1.8sp 字距）与状态胶囊；采集中改为采集状态。 */
@Composable
private fun AtlasTopChrome(
    uiState: AppState,
    isDark: Boolean,
    isRoute: Boolean,
    capture: AtlasCapture,
    onStatusClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .statusBarsPadding()
            .padding(start = 14.dp, end = 14.dp, top = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            border = androidx.compose.foundation.BorderStroke(1.dp, AppColors.line(isDark)),
            shadowElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(
                    text = stringResource(R.string.atlas_brand_eyebrow),
                    fontSize = 9.sp,
                    letterSpacing = 1.8.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.accent(isDark)
                )
            }
        }

        Spacer(Modifier.weight(1f))

        if (capture.isEngaged) {
            CaptureChip()
        } else {
            AtlasStatusPill(
                status = uiState.spoofRuntimeStatus,
                isDark = isDark,
                onClick = onStatusClick
            )
        }
    }
}

@Composable
private fun CaptureChip() {
    val shape = RoundedCornerShape(50)
    Surface(
        shape = shape,
        color = AppColors.overlay(isSystemInDarkTheme()),
        border = androidx.compose.foundation.BorderStroke(1.dp, AppColors.line(isSystemInDarkTheme())),
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(AccentGreen)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = stringResource(R.string.atlas_map_capture_active),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * 所有地图图层的唯一绘制点。
 *
 * 控制器只能整图 clear，无法删除单条线，因此采用“基础层重画 + 采集层增量追加”：
 * 采集开始时清一次并单独画轨迹，结束后由基础层整体恢复；采集期间不会因为新点
 * 反复清屏，也不会与基础图层互相覆盖。
 */
@Composable
private fun AtlasMapLayers(
    mapController: AppMapController?,
    uiState: AppState,
    capture: AtlasCapture,
    isVisible: Boolean,
    isRoute: Boolean,
    collectionRoutes: List<com.vincenthzr.locationspoofer.data.db.CompleteCollectionRoute>,
    manageDataLocations: List<com.vincenthzr.locationspoofer.data.db.LocationRecord>,
    startBadge: String,
    endBadge: String,
    currentLocationLabel: String,
    captureStartPoint: String
) {
    val map = mapController ?: return
    val routePoints = uiState.routePoints
    val stage = uiState.routePlanStage
    val simulationVisible = uiState.isSpoofingActive ||
        uiState.spoofRuntimeStatus == SpoofRuntimeStatus.ACTIVE ||
        stage == RoutePlanStage.RUNNING

    var liveMarker by remember(map) { mutableStateOf<AppMapMarker?>(null) }
    var captureDrawnCount by remember(map) { mutableIntStateOf(0) }
    var captureMarker by remember(map) { mutableStateOf<AppMapMarker?>(null) }
    var captureFollowed by remember(map) { mutableStateOf(false) }

    // 基础图层：收藏路线、覆盖点、路线草稿与模拟终点。
    LaunchedEffect(
        map,
        isVisible,
        isRoute,
        capture.isEngaged,
        routePoints,
        stage,
        uiState.selectedCollectionRouteId,
        collectionRoutes,
        manageDataLocations,
        uiState.useRealRoute,
        simulationVisible,
        uiState.isSpoofingActive,
        uiState.mapType
    ) {
        if (!isVisible || capture.isEngaged) return@LaunchedEffect
        map.clear()
        liveMarker = null

        // 路线专属图层：选中收藏路线、覆盖点、草稿与起终点标记。
        // 定位模式沿用旧页行为，不显示这些图层；草稿仍保存在 ViewModel，切回即恢复。
        if (isRoute) {
            collectionRoutes.firstOrNull { it.route.id == uiState.selectedCollectionRouteId }
                ?.let { CollectionRouteMapHelper.draw(map, it.route) }

            MapCoverageHelper.drawCoverage(map, manageDataLocations)

            if (routePoints.size >= 2) {
                map.addPolyline(routePoints.map { it.lat to it.lng }, 0xFF388BFD.toInt(), 8f)
            }
            routePoints.forEachIndexed { index, point ->
                val isFirst = index == 0
                val isLast = index == routePoints.lastIndex
                when {
                    isFirst -> map.addMarker(point.lat, point.lng, startBadge, MarkerType.GREEN)
                    isLast && routePoints.size > 1 ->
                        map.addMarker(point.lat, point.lng, endBadge, MarkerType.RED)
                    uiState.useRealRoute && stage == RoutePlanStage.RUNNING -> Unit
                    else -> map.addMarker(point.lat, point.lng, "${index + 1}", MarkerType.DEFAULT)
                }
            }
        }

        if (simulationVisible) {
            val lat = uiState.latitudeInput.toDoubleOrNull()
            val lng = uiState.longitudeInput.toDoubleOrNull()
            if (lat != null && lng != null) {
                liveMarker = map.addMarker(lat, lng, currentLocationLabel, MarkerType.ORANGE)
            }
        }
    }

    // 模拟中的实时点：只移动标记，不重画整层。
    LaunchedEffect(
        map,
        isVisible,
        capture.isEngaged,
        simulationVisible,
        uiState.isSpoofingActive,
        stage,
        uiState.latitudeInput,
        uiState.longitudeInput
    ) {
        if (!isVisible || capture.isEngaged || !simulationVisible) return@LaunchedEffect
        val lat = uiState.latitudeInput.toDoubleOrNull() ?: return@LaunchedEffect
        val lng = uiState.longitudeInput.toDoubleOrNull() ?: return@LaunchedEffect
        val marker = liveMarker
        if (marker != null) {
            marker.setPosition(lat, lng)
        } else {
            liveMarker = map.addMarker(lat, lng, currentLocationLabel, MarkerType.ORANGE)
        }
    }

    // 采集开始：清空基础图层，准备独立轨迹层。
    LaunchedEffect(map, isVisible, capture.isEngaged) {
        if (!isVisible || !capture.isEngaged) return@LaunchedEffect
        map.clear()
        liveMarker = null
        captureDrawnCount = 0
        captureMarker = null
        captureFollowed = false
        val first = capture.points.firstOrNull()
        if (first != null) {
            captureMarker = map.addMarker(
                first.first,
                first.second,
                captureStartPoint,
                MarkerType.GREEN
            )
        }
    }

    // 采集期间：逐段追加 WGS84 轨迹；只在首个点跟随一次相机。
    LaunchedEffect(map, isVisible, capture.isEngaged, capture.points.size) {
        if (!isVisible || !capture.isEngaged) return@LaunchedEffect
        val points = capture.points
        if (points.isEmpty()) return@LaunchedEffect

        if (!captureFollowed) {
            captureFollowed = true
            map.animateCamera(points.first().first, points.first().second, 16f)
        }

        while (captureDrawnCount < points.size) {
            val index = captureDrawnCount
            if (index > 0) {
                map.addPolyline(
                    listOf(points[index - 1], points[index]),
                    0xFF2ECC71.toInt(),
                    8f
                )
            }
            captureDrawnCount = index + 1
        }

        val last = points.last()
        val marker = captureMarker
        if (marker != null) {
            marker.setPosition(last.first, last.second)
        } else {
            // 采集在首个点到达前就已开始：轨迹首个点仍然要有起点标记。
            captureMarker = map.addMarker(
                last.first,
                last.second,
                captureStartPoint,
                MarkerType.GREEN
            )
        }
    }

    // 采集结束/收起：基础图层恢复由上面的 effect 完成，这里只重置采集记账。
    LaunchedEffect(capture.isEngaged) {
        if (!capture.isEngaged) {
            captureDrawnCount = 0
            captureMarker = null
            captureFollowed = false
        }
    }
}
