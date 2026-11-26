package com.vincenthzr.locationspoofer.ui.screen

import android.content.Context
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vincenthzr.locationspoofer.ui.BuildConfig
import com.vincenthzr.locationspoofer.ui.R
import com.vincenthzr.locationspoofer.data.model.AppState
import com.vincenthzr.locationspoofer.data.state.SpoofRuntimeStatus
import com.vincenthzr.locationspoofer.ui.components.AppMapController
import com.vincenthzr.locationspoofer.ui.components.AppMapView
import com.vincenthzr.locationspoofer.ui.screen.atlaslibrary.AtlasLibraryScreen
import com.vincenthzr.locationspoofer.ui.screen.atlasworkspace.AtlasMapWorkspace
import com.vincenthzr.locationspoofer.ui.screen.fieldcapture.AtlasCaptureDialogs
import com.vincenthzr.locationspoofer.ui.screen.fieldcapture.rememberAtlasCapture
import com.vincenthzr.locationspoofer.ui.screen.spoofing.SpoofingIntent
import com.vincenthzr.locationspoofer.ui.screen.tabs.InfoTab
import com.vincenthzr.locationspoofer.ui.theme.AppColors
import com.vincenthzr.locationspoofer.ui.theme.noRippleClickable
import com.vincenthzr.locationspoofer.viewmodel.MainViewModel
import com.vincenthzr.locationspoofer.viewmodel.UpdateViewModel
import com.vincenthzr.locationspoofer.viewmodel.getIgnoredVersion
import com.vincenthzr.locationspoofer.viewmodel.handleSpoofingIntent
import com.vincenthzr.locationspoofer.viewmodel.isDomesticEnvironment
import com.vincenthzr.locationspoofer.viewmodel.setIgnoredVersion
import org.koin.androidx.compose.koinViewModel

enum class BottomTab(val icon: ImageVector) {
    Location(Icons.Outlined.LocationOn),
    Route(Icons.Outlined.Route),
    Library(Icons.Outlined.FolderShared),
    Info(Icons.Outlined.Settings);

    @Composable
    fun getLabel(): String {
        return when (this) {
            Location -> stringResource(R.string.workspace_nav_location)
            Route -> stringResource(R.string.workspace_nav_route)
            Library -> stringResource(R.string.atlas_shell_nav_library)
            Info -> stringResource(R.string.workspace_nav_settings)
        }
    }
}

enum class MainSubScreen {
    None,
    CoordinateConfig,
    ScannerMap,
    ManageData,
    Update,
    LanguageSettings,
    MapEngineSettings,
    SignatureAuth,
    RootDiagnostics,
    VendorScheme,
    MotionRealism,
    BackgroundKeepAlive,
    EnvTokens,
    SystemHookApps
}

/**
 * 固定贴底的四栏工作区导航。
 *
 * 不悬浮、不圆角、不投影：底栏铺满宽度，顶部一条 Atlas 细线作为分隔，系统手势/三键区
 * 与横屏侧边导航（含屏幕开孔）由底栏自身的背景兜住，内容只在安全区内排布。
 * 选中项用强调色容器与图标/文字着色，并通过 selectable(Role.Tab) 暴露选中语义。
 */
@Composable
private fun WorkspaceBottomBar(
    selectedIndex: Int,
    isDark: Boolean,
    onTabSelected: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        HorizontalDivider(
            thickness = 1.dp,
            color = AppColors.line(isDark)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.systemBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                )
                .height(64.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomTab.values().forEachIndexed { index, tab ->
                val selected = selectedIndex == index
                val label = tab.getLabel()
                val contentColor = if (selected) {
                    AppColors.accent(isDark)
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(
                        alpha = if (isDark) 0.62f else 0.66f
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onTabSelected(index) }
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .height(26.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(
                                if (selected) AppColors.accentContainer(isDark)
                                else Color.Transparent
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = label,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = contentColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun MainScaffoldScreen(
    viewModel: MainViewModel,
    uiState: AppState
) {
    val pageCount = BottomTab.values().size
    val context = LocalContext.current
    // 主页偏好单独存放，避免依赖核心设置模块；只在启动/进程重建时读取一次。
    val shellPreferences = remember(context) {
        context.getSharedPreferences(ATLAS_SHELL_PREFERENCES, Context.MODE_PRIVATE)
    }
    val initialHomeTab = remember(shellPreferences) {
        BottomTab.values().getOrNull(
            shellPreferences.getInt(KEY_PREFERRED_HOME_TAB, BottomTab.Location.ordinal)
        ) ?: BottomTab.Location
    }
    var preferredHomeTab by rememberSaveable { mutableIntStateOf(initialHomeTab.ordinal) }
    var selectedTab by rememberSaveable { mutableIntStateOf(initialHomeTab.ordinal) }
    // 记录最近一次停留的地图主屏，供状态条“返回地图”使用。
    var lastMapTab by rememberSaveable {
        mutableIntStateOf(
            if (initialHomeTab == BottomTab.Route) BottomTab.Route.ordinal
            else BottomTab.Location.ordinal
        )
    }
    var currentSubScreen by remember { mutableStateOf(MainSubScreen.None) }
    var activeSubScreen by remember { mutableStateOf(MainSubScreen.None) }
    var mapController by remember { mutableStateOf<AppMapController?>(null) }
    val isDark = isSystemInDarkTheme()
    val updateViewModel: UpdateViewModel = koinViewModel()

    // 采集会话由 fieldcapture 统一持有；shell 只负责在全局合成一次入口与弹窗。
    val capture = rememberAtlasCapture(uiState.spoofRuntimeStatus)

    // 尊重系统“动画时长缩放”：关闭动画时不做过渡。
    val animationsEnabled = remember(context) {
        runCatching {
            android.provider.Settings.Global.getFloat(
                context.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) > 0f
        }.getOrDefault(true)
    }
    val shortDuration = if (animationsEnabled) 180 else 0

    val isMapTab = selectedTab == BottomTab.Location.ordinal ||
        selectedTab == BottomTab.Route.ordinal
    val primaryScreensVisible = currentSubScreen == MainSubScreen.None
    val mapVisible = isMapTab && primaryScreensVisible
    // 采集弹层/采集进行中时地图仍可见，但不再把镜头移动写回选点。
    val mapInteractive = mapVisible && !capture.isEngaged
    val currentMapInteractive by rememberUpdatedState(mapInteractive)
    val currentLocationMode by rememberUpdatedState(
        selectedTab == BottomTab.Location.ordinal
    )

    val updateUiState by updateViewModel.uiState.collectAsState()
    var hasAutoCheckedUpdates by remember { mutableStateOf(false) }
    var showStartupUpdateDialog by remember { mutableStateOf(false) }
    val targetReleases = remember(updateUiState.releases, uiState.checkBetaUpdates) {
        if (uiState.checkBetaUpdates) updateUiState.releases else updateUiState.releases.filter { !it.isPrerelease }
    }
    val latestRelease = targetReleases.firstOrNull()

    // 软件启动进入主界面时，立即在后台检索是否有新版本发布
    LaunchedEffect(Unit) {
        updateViewModel.fetchReleases()
    }

    // 检测到未被忽略的新版本时弹出启动更新提示框
    LaunchedEffect(targetReleases, updateUiState.isLoading) {
        if (!hasAutoCheckedUpdates && !updateUiState.isLoading && targetReleases.isNotEmpty()) {
            if (latestRelease != null) {
                val latestVersion = latestRelease.versionName
                val currentVersion = BuildConfig.VERSION_NAME
                val ignoredVersion = viewModel.getIgnoredVersion()
                if (isNewerVersion(
                        latestVersion,
                        currentVersion
                    ) && latestVersion != ignoredVersion
                ) {
                    showStartupUpdateDialog = true
                }
            }
            hasAutoCheckedUpdates = true
        }
    }

    LaunchedEffect(currentSubScreen) {
        if (currentSubScreen != MainSubScreen.None) {
            activeSubScreen = currentSubScreen
        }
    }

    // 一级页之间不再用系统返回互相切换：返回只处理弹层与详情，停留在当前工作区。
    // 地图实例由 shell 持有，跨 Tab 切换/子页覆盖时不重建，也不清空路线覆盖层（由工作区自管）。
    LaunchedEffect(mapController, uiState.mapType) {
        mapController?.setMapType(uiState.mapType)
    }

    val selectPage: (Int) -> Unit = { index ->
        val target = index.coerceIn(0, pageCount - 1)
        selectedTab = target
        if (target == BottomTab.Location.ordinal || target == BottomTab.Route.ordinal) {
            lastMapTab = target
        }
    }

    val showStatusRow = !isMapTab && primaryScreensVisible &&
        (capture.isEngaged || uiState.spoofRuntimeStatus == SpoofRuntimeStatus.ACTIVE)

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                AnimatedVisibility(
                    visible = primaryScreensVisible,
                    enter = fadeIn(tween(shortDuration)) + expandVertically(tween(shortDuration)),
                    exit = fadeOut(tween(shortDuration)) + shrinkVertically(tween(shortDuration))
                ) {
                    Column {
                        // 采集中/模拟运行中但不在图上的主屏：提供返回最近地图主屏的入口。
                        if (showStatusRow) {
                            AtlasReturnToMapRow(
                                isCapture = capture.isEngaged,
                                capturePoints = capture.points.size,
                                isDark = isDark,
                                onReturn = { selectPage(lastMapTab) }
                            )
                        }
                        WorkspaceBottomBar(
                            selectedIndex = selectedTab,
                            isDark = isDark,
                            onTabSelected = selectPage
                        )
                    }
                }
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
            ) {
                // 底层地图层（定位与路线 Tab 共享，仅在本区可见时联动）
                AppMapView(
                    modifier = Modifier.fillMaxSize(),
                    mapEngine = uiState.mapEngine,
                    isDomestic = viewModel.isDomesticEnvironment(),
                    onMapReady = { controller ->
                        mapController = controller
                        controller.disableUiControls()
                        controller.setMapType(uiState.mapType)
                        val initLat = uiState.latitudeInput.toDoubleOrNull() ?: 39.9042
                        val initLng = uiState.longitudeInput.toDoubleOrNull() ?: 116.4074
                        controller.moveCamera(initLat, initLng, 15f)

                        controller.setOnCameraChangeListener { lat, lng ->
                            if (currentMapInteractive && currentLocationMode) {
                                viewModel.handleSpoofingIntent(
                                    SpoofingIntent.ConfirmMapPoint(
                                        lat,
                                        lng
                                    )
                                )
                            }
                        }
                        controller.setOnCameraMoveListener { lat, lng ->
                            if (currentMapInteractive && currentLocationMode) {
                                viewModel.handleSpoofingIntent(
                                    SpoofingIntent.MapPointMoved(
                                        lat,
                                        lng
                                    )
                                )
                            }
                        }
                    }
                )

                // 定位/路线共用的工作区覆盖层；地图实例始终保持，不可见时自行收起交互。
                AtlasMapWorkspace(
                    viewModel = viewModel,
                    uiState = uiState,
                    mapController = mapController,
                    isRoute = selectedTab == BottomTab.Route.ordinal,
                    isVisible = mapVisible,
                    capture = capture,
                    modifier = Modifier.fillMaxSize()
                )

                // 非地图主屏：整屏拦截触摸，避免事件穿透到底层地图。
                if (!isMapTab) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .consumeAllPointerInput()
                    )
                }

                // 主屏之间的短淡入淡出；地图实例始终保留在底层，不随 Tab 重建。
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        if (animationsEnabled) {
                            fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                        } else {
                            EnterTransition.None togetherWith ExitTransition.None
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "primary_screen_transition"
                ) { targetTab ->
                    when (targetTab) {
                        BottomTab.Library.ordinal -> AtlasLibraryScreen(
                            viewModel = viewModel,
                            uiState = uiState,
                            tabBarHeight = paddingValues.calculateBottomPadding(),
                            onNavigateToCoordinate = {
                                currentSubScreen = MainSubScreen.CoordinateConfig
                            },
                            onNavigateToScanner = { currentSubScreen = MainSubScreen.ScannerMap },
                            onNavigateToManageData = { currentSubScreen = MainSubScreen.ManageData },
                            onNavigateToSystemHookApps = { currentSubScreen = MainSubScreen.SystemHookApps },
                            // 旧 GPS 历史由资料库承接；shell 不再另开第二个录制入口。
                            onOpenLegacyGps = {}
                        )

                        BottomTab.Info.ordinal -> InfoTab(
                            viewModel = viewModel,
                            uiState = uiState,
                            updateUiState = updateUiState,
                            tabBarHeight = paddingValues.calculateBottomPadding(),
                            homeTab = BottomTab.values()
                                .getOrElse(preferredHomeTab) { BottomTab.Location },
                            onSelectHomeTab = { tab ->
                                // 只写入偏好；本次运行不跳页，下次启动才生效。
                                preferredHomeTab = tab.ordinal
                                shellPreferences.edit()
                                    .putInt(KEY_PREFERRED_HOME_TAB, tab.ordinal)
                                    .apply()
                            },
                            onNavigateToUpdate = { currentSubScreen = MainSubScreen.Update },
                            onNavigateToLanguage = { currentSubScreen = MainSubScreen.LanguageSettings },
                            onNavigateToMapEngine = { currentSubScreen = MainSubScreen.MapEngineSettings },
                            onNavigateToSignatureAuth = { currentSubScreen = MainSubScreen.SignatureAuth },
                            onNavigateToRootDiagnostics = { currentSubScreen = MainSubScreen.RootDiagnostics },
                            onNavigateToVendorScheme = { currentSubScreen = MainSubScreen.VendorScheme },
                            onNavigateToMotionRealism = { currentSubScreen = MainSubScreen.MotionRealism },
                            onNavigateToBackgroundKeepAlive = { currentSubScreen = MainSubScreen.BackgroundKeepAlive },
                            onNavigateToEnvTokens = { currentSubScreen = MainSubScreen.EnvTokens }
                        )

                        // 定位/路线主屏由底层地图 + AtlasMapWorkspace 呈现，这里不再叠加旧页。
                        else -> Box(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }

        // 子页面为不透明覆盖层；地图即使保留在底层也不接收穿透触摸。
        if (currentSubScreen != MainSubScreen.None) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .consumeAllPointerInput()
            )
        }

        // 全屏子页面覆盖层（纯左右完整滑入与退出，无内部冲突动画）
        AnimatedVisibility(
            visible = currentSubScreen != MainSubScreen.None,
            enter = slideInHorizontally(
                tween(
                    300,
                    easing = FastOutSlowInEasing
                )
            ) { width -> width },
            exit = slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { width -> width }
        ) {
            val subScreenToRender =
                if (currentSubScreen != MainSubScreen.None) currentSubScreen else activeSubScreen
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                when (subScreenToRender) {
                    MainSubScreen.CoordinateConfig -> AppCoordinateScreen(
                        viewModel = viewModel,
                        uiState = uiState,
                        onBack = { currentSubScreen = MainSubScreen.None }
                    )

                    MainSubScreen.ScannerMap -> ScannerMapScreen(
                        viewModel = viewModel,
                        uiState = uiState,
                        isDark = isDark,
                        onClose = { currentSubScreen = MainSubScreen.None }
                    )

                    MainSubScreen.ManageData -> ManageDataScreen(
                        viewModel = viewModel,
                        uiState = uiState,
                        isDark = isDark,
                        onClose = { currentSubScreen = MainSubScreen.None }
                    )

                    MainSubScreen.Update -> UpdateScreen(
                        updateViewModel = updateViewModel,
                        viewModel = viewModel,
                        isDark = isDark,
                        onBack = { currentSubScreen = MainSubScreen.None }
                    )

                    MainSubScreen.LanguageSettings -> com.vincenthzr.locationspoofer.ui.screen.settings.LanguageSettingsScreen(
                        viewModel = viewModel,
                        uiState = uiState,
                        isDark = isDark,
                        onClose = { currentSubScreen = MainSubScreen.None }
                    )

                    MainSubScreen.MapEngineSettings -> com.vincenthzr.locationspoofer.ui.screen.settings.MapEngineSettingsScreen(
                        viewModel = viewModel,
                        uiState = uiState,
                        isDark = isDark,
                        onClose = { currentSubScreen = MainSubScreen.None }
                    )

                    MainSubScreen.SignatureAuth -> com.vincenthzr.locationspoofer.ui.screen.settings.SignatureAuthScreen(
                        viewModel = viewModel,
                        uiState = uiState,
                        isDark = isDark,
                        onClose = { currentSubScreen = MainSubScreen.None }
                    )

                    MainSubScreen.RootDiagnostics -> com.vincenthzr.locationspoofer.ui.screen.settings.RootDiagnosticsScreen(
                        viewModel = viewModel,
                        uiState = uiState,
                        isDark = isDark,
                        onClose = { currentSubScreen = MainSubScreen.None }
                    )

                    MainSubScreen.MotionRealism -> com.vincenthzr.locationspoofer.ui.screen.settings.MotionRealismScreen(
                        viewModel = viewModel,
                        uiState = uiState,
                        isDark = isDark,
                        onClose = { currentSubScreen = MainSubScreen.None }
                    )

                    MainSubScreen.VendorScheme -> com.vincenthzr.locationspoofer.ui.screen.settings.VendorSchemeScreen(
                        viewModel = viewModel,
                        uiState = uiState,
                        isDark = isDark,
                        onClose = { currentSubScreen = MainSubScreen.None }
                    )

                    MainSubScreen.BackgroundKeepAlive -> com.vincenthzr.locationspoofer.ui.screen.settings.BackgroundKeepAliveScreen(
                        viewModel = viewModel,
                        uiState = uiState,
                        isDark = isDark,
                        onClose = { currentSubScreen = MainSubScreen.None }
                    )

                    MainSubScreen.EnvTokens -> com.vincenthzr.locationspoofer.ui.screen.settings.EnvTokensScreen(
                        viewModel = viewModel,
                        uiState = uiState,
                        isDark = isDark,
                        onClose = { currentSubScreen = MainSubScreen.None }
                    )

                    MainSubScreen.SystemHookApps -> SystemHookAppsScreen(
                        viewModel = viewModel,
                        uiState = uiState,
                        onBack = { currentSubScreen = MainSubScreen.None }
                    )

                    MainSubScreen.None -> Unit
                }
            }
        }

        // 采集弹窗全局只合成一次：任意主屏或子页触发时都在顶层显示。
        AtlasCaptureDialogs(capture = capture)

        // 启动时若检测到新版本，弹出更新弹窗（支持忽略此版本、前往更新）
        if (showStartupUpdateDialog && latestRelease != null) {
            StartupUpdateDialog(
                latestRelease = latestRelease,
                onDismiss = { showStartupUpdateDialog = false },
                onNavigateToUpdate = {
                    showStartupUpdateDialog = false
                    currentSubScreen = MainSubScreen.Update
                },
                onIgnore = { version ->
                    viewModel.setIgnoredVersion(version)
                    showStartupUpdateDialog = false
                }
            )
        }
    }
}

private const val ATLAS_SHELL_PREFERENCES = "atlas_shell"
private const val KEY_PREFERRED_HOME_TAB = "preferred_home_tab"

/** 覆盖层下方的兜底拦截：消费所有触摸，避免事件落到地图等下层节点。 */
private fun Modifier.consumeAllPointerInput(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent().changes.forEach { it.consume() }
        }
    }
}

/** 采集中/模拟运行中时，非地图主屏底栏上方的状态与返回入口。 */
@Composable
private fun AtlasReturnToMapRow(
    isCapture: Boolean,
    capturePoints: Int,
    isDark: Boolean,
    onReturn: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(AppColors.elevated(isDark))
                .noRippleClickable(onClick = onReturn)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val accent = AppColors.accent(isDark)
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(accent)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (isCapture) {
                    stringResource(R.string.atlas_shell_capture_status, capturePoints)
                } else {
                    stringResource(R.string.atlas_shell_spoofing_status)
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.atlas_shell_return_to_map),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                maxLines = 1
            )
        }
    }
}
