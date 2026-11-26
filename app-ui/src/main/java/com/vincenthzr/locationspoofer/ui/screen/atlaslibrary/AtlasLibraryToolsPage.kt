package com.vincenthzr.locationspoofer.ui.screen.atlaslibrary

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.vincenthzr.locationspoofer.data.model.AppState
import com.vincenthzr.locationspoofer.ui.R
import com.vincenthzr.locationspoofer.ui.screen.tabs.FeaturesToolsContent
import com.vincenthzr.locationspoofer.ui.theme.AppColors
import com.vincenthzr.locationspoofer.viewmodel.MainViewModel

/**
 * 资料页里的旧数据工具入口：复用 Features 的数据管理/导入导出/高级配置内容，
 * 顶部换成资料页自己的返回头。不改变原 Features 页的行为。
 */
@Composable
internal fun AtlasLibraryToolsPage(
    viewModel: MainViewModel,
    uiState: AppState,
    tabBarHeight: Dp,
    onBack: () -> Unit,
    onNavigateToCoordinate: () -> Unit,
    onNavigateToScanner: () -> Unit,
    onNavigateToManageData: () -> Unit,
    onNavigateToSystemHookApps: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.background(isDark))
    ) {
        LibrarySubHeader(
            title = stringResource(R.string.atlas_library_tools_title),
            subtitle = stringResource(R.string.atlas_library_tools_page_desc),
            onBack = onBack
        )
        FeaturesToolsContent(
            viewModel = viewModel,
            uiState = uiState,
            tabBarHeight = tabBarHeight,
            onNavigateToCoordinate = onNavigateToCoordinate,
            onNavigateToScanner = onNavigateToScanner,
            onNavigateToManageData = onNavigateToManageData,
            onNavigateToSystemHookApps = onNavigateToSystemHookApps,
            modifier = Modifier.weight(1f)
        )
    }
}
