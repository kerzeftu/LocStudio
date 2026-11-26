package com.vincenthzr.locationspoofer.ui.screen.tabs

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.vincenthzr.locationspoofer.ui.BuildConfig
import com.vincenthzr.locationspoofer.ui.R
import com.vincenthzr.locationspoofer.data.model.AppState
import com.vincenthzr.locationspoofer.data.model.MapEngine
import com.vincenthzr.locationspoofer.progress.AdaptationProgress
import com.vincenthzr.locationspoofer.progress.AdaptationProgressSource
import com.vincenthzr.locationspoofer.vendor.VendorProfile
import com.vincenthzr.locationspoofer.ui.screen.AtlasCard
import com.vincenthzr.locationspoofer.ui.screen.BottomTab
import com.vincenthzr.locationspoofer.ui.screen.LANGUAGES
import com.vincenthzr.locationspoofer.ui.screen.SectionHeader
import com.vincenthzr.locationspoofer.ui.screen.isNewerVersion
import com.vincenthzr.locationspoofer.ui.theme.AccentGreen
import com.vincenthzr.locationspoofer.ui.theme.AccentOrange
import com.vincenthzr.locationspoofer.ui.theme.AppColors
import com.vincenthzr.locationspoofer.ui.theme.noRippleClickable
import com.vincenthzr.locationspoofer.viewmodel.MainViewModel
import com.vincenthzr.locationspoofer.viewmodel.UpdateUiState
import com.vincenthzr.locationspoofer.viewmodel.getSavedLanguage

@Composable
fun InfoTab(
    viewModel: MainViewModel,
    uiState: AppState,
    updateUiState: UpdateUiState? = null,
    tabBarHeight: Dp = 90.dp,
    onNavigateToUpdate: () -> Unit = {},
    onNavigateToLanguage: () -> Unit = {},
    onNavigateToMapEngine: () -> Unit = {},
    onNavigateToSignatureAuth: () -> Unit = {},
    onNavigateToRootDiagnostics: () -> Unit = {},
    onNavigateToVendorScheme: () -> Unit = {},
    onNavigateToMotionRealism: () -> Unit = {},
    onNavigateToBackgroundKeepAlive: () -> Unit = {},
    onNavigateToEnvTokens: () -> Unit = {},
    // 主页偏好：由 shell 持久化，本次运行只更新显示，不跳页。
    homeTab: BottomTab = BottomTab.Location,
    onSelectHomeTab: (BottomTab) -> Unit = {}
) {
    val isDark = isSystemInDarkTheme()
    var showHomeTabDialog by remember { mutableStateOf(false) }

    val currentVersion = BuildConfig.VERSION_NAME
    val targetReleases = remember(updateUiState?.releases, uiState.checkBetaUpdates) {
        val list = updateUiState?.releases ?: emptyList()
        if (uiState.checkBetaUpdates) list else list.filter { !it.isPrerelease }
    }
    val latestRelease = targetReleases.firstOrNull()
    val hasNewVersion = remember(targetReleases) {
        latestRelease != null && isNewerVersion(latestRelease.versionName, currentVersion)
    }
    // 关于区更新行只展示简短的可用版本号，版本门控仍沿用上面的 Beta 过滤。
    val newVersionChip = if (hasNewVersion) {
        latestRelease?.versionName?.trim()?.removePrefix("v")?.removePrefix("V")?.let { "v$it" }
    } else {
        null
    }
    val uriHandler = LocalUriHandler.current

    // 获取当前生效的语言名称
    val defaultLangText = stringResource(R.string.default_language)
    val savedLangCode = viewModel.getSavedLanguage()
    val currentLangName = remember(savedLangCode, defaultLangText) {
        LANGUAGES.firstOrNull { it.code == savedLangCode }?.nativeName ?: defaultLangText
    }

    // 本机在适配进度表里的状态（只读本地缓存 / 内置文档，不联网），非全局方案不依赖系统适配，不显示
    val progressContext = LocalContext.current
    val statusVerified = stringResource(R.string.progress_status_verified)
    val statusPartial = stringResource(R.string.progress_status_partial)
    val statusBroken = stringResource(R.string.progress_status_broken)
    val statusUnverified = stringResource(R.string.progress_status_unverified)
    val adaptationStatusChip = remember {
        if (!BuildConfig.GLOBAL_SCHEME) return@remember null
        val markdown = AdaptationProgressSource(progressContext).local().markdown
        val family = VendorProfile.current.family
        when (AdaptationProgress.findGlobalSystem(markdown, family.progressKeywords)?.status) {
            AdaptationProgress.Status.VERIFIED -> statusVerified
            AdaptationProgress.Status.PARTIAL -> statusPartial
            AdaptationProgress.Status.BROKEN -> statusBroken
            else -> statusUnverified
        }
    }

    val realismLevelNames = listOf(
        stringResource(R.string.realism_level_off),
        stringResource(R.string.realism_level_low),
        stringResource(R.string.realism_level_medium),
        stringResource(R.string.realism_level_high)
    )
    val currentRealismLevelName = realismLevelNames.getOrNull(uiState.realismLevel) ?: realismLevelNames[2]

    // 获取当前地图引擎名称
    val autoText = stringResource(R.string.map_engine_auto)
    val amapText = stringResource(R.string.map_engine_amap)
    val baiduText = stringResource(R.string.map_engine_baidu)
    val googleText = stringResource(R.string.map_engine_google)
    val currentEngineName = remember(uiState.mapEngine, autoText, amapText, baiduText, googleText) {
        when (uiState.mapEngine) {
            MapEngine.AUTO -> autoText
            MapEngine.AMAP -> amapText
            MapEngine.BAIDU -> baiduText
            MapEngine.GOOGLE -> googleText
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.background(isDark))
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = tabBarHeight + 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 顶部软件品牌与简介 Hero 区域（替换原先单调的信息图标与标题）
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 20.dp, bottom = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.atlas_brand_eyebrow),
                        fontSize = 10.sp,
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.accent(isDark)
                    )

                    Spacer(Modifier.height(12.dp))

                    // 软件图标（原生平滑圆角与柔和阴影，无外层黑边缝隙）
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .shadow(
                                elevation = 6.dp,
                                shape = RoundedCornerShape(18.dp),
                                clip = false
                            )
                            .clip(RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                android.widget.ImageView(ctx).apply {
                                    scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                                    try {
                                        val icon =
                                            ctx.packageManager.getApplicationIcon(ctx.packageName)
                                        setImageDrawable(icon)
                                    } catch (e: Exception) {
                                        // fallback
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    // 软件名称
                    Text(
                        text = stringResource(R.string.app_name),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    Spacer(Modifier.height(6.dp))

                    // 软件简介介绍
                    Text(
                        text = stringResource(R.string.app_slogan),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
            }

            // A5 设置分层：常用偏好 → 诊断与高级 → 关于与更新。
            // 每个分组沿用 Atlas 卡片与设置条目，避免把业务二级页再铺回一级页。

            // 一、常用偏好
            item {
                SectionHeader(
                    icon = Icons.Rounded.Tune,
                    title = stringResource(R.string.workspace_settings_section_preferences),
                    isDark = isDark
                )
            }
            item {
                AtlasCard(horizontalPadding = 12.dp, verticalPadding = 4.dp) {
                    Column {
                        // 首个设置项：启动主屏选择，只影响下次冷启动。
                        SettingsEntryRow(
                            icon = Icons.Rounded.Home,
                            tint = AppColors.accent(isDark),
                            title = stringResource(R.string.atlas_shell_home_title),
                            previewChip = homeTab.getLabel(),
                            onClick = { showHomeTabDialog = true }
                        )
                        SettingsEntryDivider()
                        SettingsEntryRow(
                            icon = Icons.Rounded.Language,
                            tint = AppColors.accent(isDark),
                            title = stringResource(R.string.select_language),
                            previewChip = currentLangName,
                            onClick = onNavigateToLanguage
                        )
                        SettingsEntryDivider()
                        SettingsEntryRow(
                            icon = Icons.Rounded.Map,
                            tint = AccentGreen,
                            title = stringResource(R.string.map_config),
                            previewChip = currentEngineName,
                            onClick = onNavigateToMapEngine
                        )
                        SettingsEntryDivider()
                        SettingsEntryRow(
                            icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                            tint = AccentOrange,
                            title = stringResource(R.string.motion_realism_title),
                            previewChip = currentRealismLevelName,
                            onClick = onNavigateToMotionRealism
                        )
                    }
                }
            }

            // 二、诊断与高级配置
            item {
                SectionHeader(
                    icon = Icons.Rounded.Security,
                    title = stringResource(R.string.workspace_settings_section_diagnostics),
                    isDark = isDark
                )
            }
            item {
                AtlasCard(horizontalPadding = 12.dp, verticalPadding = 4.dp) {
                    Column {
                        SettingsEntryRow(
                            icon = Icons.Rounded.Security,
                            tint = AccentOrange,
                            title = stringResource(R.string.env_and_signature),
                            onClick = onNavigateToSignatureAuth
                        )
                        SettingsEntryDivider()
                        SettingsEntryRow(
                            icon = Icons.Rounded.Shield,
                            tint = AppColors.accent(isDark),
                            title = stringResource(R.string.root_solution_title),
                            onClick = onNavigateToRootDiagnostics
                        )
                        SettingsEntryDivider()
                        // 本机适配状态 + 厂商适配方案（仅全局方案有适配进度），完整进度在它的二级页面
                        SettingsEntryRow(
                            icon = Icons.Rounded.Devices,
                            tint = AccentGreen,
                            title = stringResource(R.string.system_adaptation_title),
                            previewChip = adaptationStatusChip,
                            onClick = onNavigateToVendorScheme
                        )
                        SettingsEntryDivider()
                        SettingsEntryRow(
                            icon = Icons.Rounded.BatteryChargingFull,
                            tint = AccentOrange,
                            title = stringResource(R.string.background_keep_alive_title),
                            onClick = onNavigateToBackgroundKeepAlive
                        )
                        SettingsEntryDivider()
                        SettingsEntryRow(
                            icon = Icons.Rounded.VpnKey,
                            tint = AppColors.accent(isDark),
                            title = stringResource(R.string.env_datasource_tokens_title),
                            onClick = onNavigateToEnvTokens
                        )
                    }
                }
            }

            // 三、关于与更新：更新入口与 GitHub 仓库同属一张关于卡片，
            // 不再使用旧的两枚社交胶囊或底部孤立按钮。
            item {
                SectionHeader(
                    icon = Icons.Rounded.Info,
                    title = stringResource(R.string.workspace_settings_section_about),
                    isDark = isDark
                )
            }
            item {
                AtlasCard(horizontalPadding = 12.dp, verticalPadding = 4.dp) {
                    Column {
                        SettingsEntryRow(
                            icon = Icons.Rounded.SystemUpdateAlt,
                            tint = if (hasNewVersion) MaterialTheme.colorScheme.error else AppColors.accent(isDark),
                            title = stringResource(R.string.check_updates),
                            previewChip = newVersionChip,
                            onClick = onNavigateToUpdate
                        )
                        SettingsEntryDivider()
                        SettingsEntryRow(
                            painter = painterResource(R.drawable.ic_github),
                            tint = AppColors.accent(isDark),
                            title = stringResource(R.string.workspace_github_repo),
                            // 唯一仓库地址；设备没有可用浏览器时静默忽略，不打断设置页。
                            onClick = {
                                runCatching { uriHandler.openUri("https://github.com/kerzeftu/LocStudio") }
                            },
                            external = true
                        )
                    }
                }
            }
        }
    }

    // 启动主屏选择：四栏各页均可作为冷启动落点；选择后仅更新偏好，不改变当前页面。
    if (showHomeTabDialog) {
        AlertDialog(
            onDismissRequest = { showHomeTabDialog = false },
            title = { Text(stringResource(R.string.atlas_shell_home_dialog_title)) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    BottomTab.values().forEach { tab ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .noRippleClickable {
                                    onSelectHomeTab(tab)
                                    showHomeTabDialog = false
                                }
                                .padding(vertical = 2.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = tab == homeTab,
                                onClick = {
                                    onSelectHomeTab(tab)
                                    showHomeTabDialog = false
                                }
                            )
                            Text(
                                text = tab.getLabel(),
                                fontSize = 14.5.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.atlas_shell_home_hint),
                        fontSize = 12.sp,
                        color = AppColors.textSecondary(isDark)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showHomeTabDialog = false }) {
                    Text(stringResource(android.R.string.ok))
                }
            }
        )
    }
}

/** 设置聚合卡片里的单行入口：图标 + 标题 + 可选状态预览 chip + 尾随指示（箭头/外链）。 */
@Composable
private fun SettingsEntryRow(
    icon: ImageVector? = null,
    painter: Painter? = null,
    tint: Color,
    title: String,
    onClick: () -> Unit,
    previewChip: String? = null,
    external: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .noRippleClickable(onClick = onClick)
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            if (painter != null) {
                Icon(
                    painter = painter,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (previewChip != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(tint.copy(alpha = 0.1f))
                    .padding(horizontal = 7.dp, vertical = 2.5.dp)
            ) {
                Text(text = previewChip, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = tint)
            }
            Spacer(Modifier.width(8.dp))
        }
        if (external) {
            Icon(
                imageVector = Icons.Rounded.OpenInNew,
                contentDescription = stringResource(R.string.workspace_opens_in_browser),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                modifier = Modifier.size(16.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SettingsEntryDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.6.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
    )
}
