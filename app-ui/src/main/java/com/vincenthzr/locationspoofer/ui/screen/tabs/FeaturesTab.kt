package com.vincenthzr.locationspoofer.ui.screen.tabs

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vincenthzr.locationspoofer.ui.BuildConfig
import com.vincenthzr.locationspoofer.ui.R
import com.vincenthzr.locationspoofer.data.model.AppState
import com.vincenthzr.locationspoofer.ui.screen.AppCoordinateConfigCard
import com.vincenthzr.locationspoofer.ui.screen.AtlasTabHeader
import com.vincenthzr.locationspoofer.ui.screen.ImportExportDataCard
import com.vincenthzr.locationspoofer.ui.screen.ManageDataCard
import com.vincenthzr.locationspoofer.ui.screen.ScannerMapCard
import com.vincenthzr.locationspoofer.ui.screen.SectionHeader
import com.vincenthzr.locationspoofer.ui.screen.SystemHookAppsConfigCard
import com.vincenthzr.locationspoofer.ui.components.ImportExportSelectionDialog
import com.vincenthzr.locationspoofer.data.model.ImportExportCounts
import com.vincenthzr.locationspoofer.data.model.ImportExportSelection
import com.vincenthzr.locationspoofer.ui.theme.AppColors
import com.vincenthzr.locationspoofer.viewmodel.MainViewModel
import com.vincenthzr.locationspoofer.ui.screen.atlaslibrary.AtlasCaptureIO
import com.vincenthzr.locationspoofer.ui.screen.atlaslibrary.AtlasCaptureImportResult
import com.vincenthzr.locationspoofer.ui.screen.atlaslibrary.AtlasImportDetection
import com.vincenthzr.locationspoofer.ui.screen.atlaslibrary.messageRes
import com.vincenthzr.locationspoofer.viewmodel.applyImportPackage
import com.vincenthzr.locationspoofer.viewmodel.collectExportCounts
import com.vincenthzr.locationspoofer.viewmodel.exportEnvironmentData
import com.vincenthzr.locationspoofer.viewmodel.parseImportPackage
import kotlinx.coroutines.launch

@Composable
fun FeaturesTab(
    viewModel: MainViewModel,
    uiState: AppState,
    tabBarHeight: Dp = 90.dp,
    onNavigateToCoordinate: () -> Unit,
    onNavigateToScanner: () -> Unit,
    onNavigateToManageData: () -> Unit,
    onNavigateToSystemHookApps: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.background(isDark))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AtlasTabHeader(
                icon = Icons.Rounded.Extension,
                eyebrow = stringResource(R.string.atlas_brand_eyebrow),
                title = stringResource(R.string.features_tab_title),
                subtitle = stringResource(R.string.features_tab_desc),
                isDark = isDark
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
}

/**
 * 环境数据工具的共享内容。资料页会把它嵌进自己的子页，普通 Features 页保持原布局；
 * 两处都复用同一套导入/导出状态机，避免出现两份解析逻辑。
 */
@Composable
internal fun FeaturesToolsContent(
    viewModel: MainViewModel,
    uiState: AppState,
    tabBarHeight: Dp,
    onNavigateToCoordinate: () -> Unit,
    onNavigateToScanner: () -> Unit,
    onNavigateToManageData: () -> Unit,
    onNavigateToSystemHookApps: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 导出：先让用户选内容，再拉起系统选择器（SAF 必须在拉起前就知道要写什么）
    var exportCounts by remember { mutableStateOf<ImportExportCounts?>(null) }
    var exportSelection by remember { mutableStateOf(ImportExportSelection()) }
    // 导入：先解析出文件里有什么，再让用户勾选要应用的部分
    var pendingImportPackage by remember {
        mutableStateOf<com.vincenthzr.locationspoofer.data.db.LocationSpooferDataPackage?>(null)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let {
            viewModel.exportEnvironmentData(it, exportSelection) { success ->
                Toast.makeText(
                    context,
                    context.getString(if (success) R.string.export_success else R.string.export_failed),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { selectedUri ->
            scope.launch {
                // 内容预判：新版采集 JSONL 走流式导入；其余仍交回原 JSON 解析器。
                // 已出现新版标记但内容损坏时只报错，绝不回退到旧解析器。
                when (val detection = AtlasCaptureIO.detectImport(context, selectedUri)) {
                    AtlasImportDetection.LegacyJson -> {
                        viewModel.parseImportPackage(selectedUri) { pkg ->
                            if (pkg == null) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.import_parse_failed),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                pendingImportPackage = pkg
                            }
                        }
                    }

                    is AtlasImportDetection.NewCapture -> {
                        when (val result =
                            AtlasCaptureIO.importCapture(context, selectedUri)) {
                            is AtlasCaptureImportResult.Success -> {
                                Toast.makeText(
                                    context,
                                    context.getString(
                                        R.string.atlas_library_import_capture_success,
                                        result.fileName,
                                        result.recordCount,
                                        result.header.sessionId
                                    ),
                                    Toast.LENGTH_LONG
                                ).show()
                            }

                            is AtlasCaptureImportResult.Failure -> {
                                Toast.makeText(
                                    context,
                                    context.getString(
                                        R.string.atlas_library_import_capture_failed,
                                        context.getString(result.error.messageRes())
                                    ),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }

                    is AtlasImportDetection.CorruptNew -> {
                        Toast.makeText(
                            context,
                            context.getString(
                                R.string.atlas_library_import_capture_corrupt,
                                context.getString(detection.error.messageRes())
                            ),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }

    exportCounts?.let { counts ->
        ImportExportSelectionDialog(
            isExport = true,
            counts = counts,
            onConfirm = { selection ->
                exportSelection = selection
                exportCounts = null
                val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                    .format(java.util.Date())
                exportLauncher.launch("environment_data_$stamp.json")
            },
            onDismiss = { exportCounts = null }
        )
    }

    pendingImportPackage?.let { pkg ->
        ImportExportSelectionDialog(
            isExport = false,
            counts = ImportExportCounts(
                locations = pkg.locations.size + pkg.collectionRoutes.size,
                savedLocations = pkg.savedLocations.size,
                savedRoutes = pkg.savedRoutes.size,
                appCoordinateSystems = pkg.appCoordinateSystems.size,
                settings = if (pkg.settings != null) 1 else 0,
                apiKeys = if (pkg.apiKeys != null) 1 else 0
            ),
            onConfirm = { selection ->
                pendingImportPackage = null
                viewModel.applyImportPackage(pkg, selection) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.import_merge_success),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDismiss = { pendingImportPackage = null }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = tabBarHeight + 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // A5 工具分层：环境扫描 → 跨类型数据管理 → 应用级高级配置。
        // 只保留原工具入口，不复制定位、路线与真实 GPS 的主操作。

        // 一、环境扫描
        item {
            SectionHeader(
                icon = Icons.Rounded.Radar,
                title = stringResource(R.string.workspace_tools_section_scan),
                isDark = isDark
            )
        }
        item {
            ScannerMapCard(
                uiState = uiState,
                isDark = isDark,
                onClick = onNavigateToScanner
            )
        }

        // 二、跨类型数据：统一管理、备份与恢复
        item {
            SectionHeader(
                icon = Icons.Rounded.FolderShared,
                title = stringResource(R.string.workspace_tools_section_data),
                isDark = isDark
            )
        }
        item {
            ManageDataCard(
                isDark = isDark,
                onClick = onNavigateToManageData
            )
        }
        item {
            ImportExportDataCard(
                isDark = isDark,
                onImportClick = {
                    // 同一个常规导入入口，同时接受旧 JSON 备份与新版采集 JSONL。
                    importLauncher.launch(arrayOf("application/json", "*/*"))
                },
                onExportClick = {
                    // 先查各分类数量，弹出选择对话框；实际拉起 SAF 在对话框确认之后。
                    // 文件名在那里再带上时间戳，保证每次导出都是新文件名：
                    // 固定用 environment_data.json 时第二次导出必然撞名，而部分 ROM 的
                    // DocumentsProvider 处理重名的方式是另建一个 xxx_1.json 空占位文件、
                    // 却把返回的 Uri 指向原来那个旧文件，导致"旧备份被覆盖 + 多出 0B 空文件"（issue #57）。
                    viewModel.collectExportCounts { counts -> exportCounts = counts }
                }
            )
        }

        // 三、应用级高级配置（保留原入口与全局方案版本门控）
        item {
            SectionHeader(
                icon = Icons.Rounded.Settings,
                title = stringResource(R.string.workspace_tools_section_advanced),
                isDark = isDark
            )
        }
        item {
            AppCoordinateConfigCard(
                isDark = isDark,
                onClick = onNavigateToCoordinate
            )
        }

        // 系统级模拟（全局 / 指定应用），仅全局方案
        if (BuildConfig.GLOBAL_SCHEME) {
            item {
                SystemHookAppsConfigCard(
                    uiState = uiState,
                    isDark = isDark,
                    onClick = onNavigateToSystemHookApps
                )
            }
        }
    }
}
