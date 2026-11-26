package com.vincenthzr.locationspoofer.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vincenthzr.locationspoofer.data.model.AppState
import com.vincenthzr.locationspoofer.ui.R
import com.vincenthzr.locationspoofer.ui.theme.AccentGreen
import com.vincenthzr.locationspoofer.ui.theme.AccentOrange
import com.vincenthzr.locationspoofer.ui.theme.AppColors
import com.vincenthzr.locationspoofer.ui.theme.noRippleClickable

@Composable
fun SectionHeader(icon: ImageVector, title: String, isDark: Boolean) {
    val textSecondary = AppColors.textSecondary(isDark)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = textSecondary, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            title.uppercase(),
            color = textSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp
        )
    }
}

/**
 * Atlas 统一卡片：墨蓝底 + 1dp 细描边 + 18dp 圆角，替代 MiuixCard，
 * 让功能页、设置聚合卡与地图抽屉在深浅两套系统主题下保持同一材质语言。
 */
@Composable
fun AtlasCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    horizontalPadding: Dp = 16.dp,
    verticalPadding: Dp = 14.dp,
    content: @Composable () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(18.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(onClick?.let { Modifier.noRippleClickable(it) } ?: Modifier),
        shape = shape,
        color = AppColors.cardBackground(isDark),
        border = BorderStroke(1.dp, AppColors.line(isDark)),
        shadowElevation = if (isDark) 0.dp else 1.dp
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = horizontalPadding,
                vertical = verticalPadding
            )
        ) {
            content()
        }
    }
}

/** 功能 / 关于页统一头部：小号宽字距眉标 + 标题 + 说明，替代两页各自为政的标题行。 */
@Composable
fun AtlasTabHeader(
    icon: ImageVector,
    eyebrow: String,
    title: String,
    subtitle: String,
    isDark: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(AppColors.accentContainer(isDark)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = AppColors.accent(isDark),
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.width(13.dp))
        Column {
            Text(
                text = eyebrow.uppercase(),
                fontSize = 10.sp,
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.accent(isDark)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = title,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = AppColors.textSecondary(isDark)
            )
        }
    }
}

@Composable
fun AppCoordinateConfigCard(isDark: Boolean, onClick: () -> Unit) {
    AtlasCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(AppColors.accentContainer(isDark)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Extension,
                    null,
                    tint = AppColors.accent(isDark),
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.config_app_coordinate),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    stringResource(R.string.config_app_coordinate_desc),
                    color = AppColors.textSecondary(isDark),
                    fontSize = 12.sp
                )
            }
            Icon(
                Icons.Rounded.ChevronRight,
                null,
                tint = AppColors.textSecondary(isDark).copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun SystemHookAppsConfigCard(uiState: com.vincenthzr.locationspoofer.data.model.AppState, isDark: Boolean, onClick: () -> Unit) {
    AtlasCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(AccentOrange.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Shield,
                    null,
                    tint = AccentOrange,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.system_hook_apps_title),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(2.dp))
                val statusDesc = if (uiState.isSystemHookGlobalMode) {
                    stringResource(R.string.system_hook_global_mode_title) + "（所有应用生效）"
                } else if (uiState.systemHookPackages.isNotEmpty()) {
                    stringResource(R.string.selected_count_format, uiState.systemHookPackages.size)
                } else {
                    stringResource(R.string.system_hook_apps_card_desc)
                }
                Text(
                    statusDesc,
                    color = if (uiState.isSystemHookGlobalMode) AppColors.accent(isDark) else AppColors.textSecondary(isDark),
                    fontSize = 12.sp
                )
            }
            Icon(
                Icons.Rounded.ChevronRight,
                null,
                tint = AppColors.textSecondary(isDark).copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun ScannerMapCard(
    isDark: Boolean,
    uiState: AppState,
    onClick: () -> Unit
) {
    AtlasCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(AccentGreen.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Map, null, tint = AccentGreen, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.env_map_scan),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(2.dp))
                val statusText = if (uiState.isContinuousScanning) {
                    stringResource(
                        R.string.scanning_reference_points,
                        uiState.environmentRecordCount
                    )
                } else {
                    stringResource(R.string.view_heatmap_start_scan)
                }
                Text(statusText, color = AppColors.textSecondary(isDark), fontSize = 12.sp)
            }
            if (uiState.isContinuousScanning) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(AccentGreen)
                )
                Spacer(Modifier.width(8.dp))
            }
            Icon(
                Icons.Rounded.ChevronRight,
                null,
                tint = AppColors.textSecondary(isDark).copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun ManageDataCard(isDark: Boolean, onClick: () -> Unit) {
    AtlasCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(AccentOrange.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.FolderShared,
                    null,
                    tint = AccentOrange,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.title_manage_data),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    stringResource(R.string.manage_collected_data_desc),
                    color = AppColors.textSecondary(isDark),
                    fontSize = 12.sp
                )
            }
            Icon(
                Icons.Rounded.ChevronRight,
                null,
                tint = AppColors.textSecondary(isDark).copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun ImportExportDataCard(isDark: Boolean, onImportClick: () -> Unit, onExportClick: () -> Unit) {
    AtlasCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(AppColors.accentContainer(isDark)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.ImportExport,
                    null,
                    tint = AppColors.accent(isDark),
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.env_data_sharing),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    stringResource(R.string.env_data_sharing_desc),
                    color = AppColors.textSecondary(isDark),
                    fontSize = 12.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = onImportClick,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(stringResource(R.string.import_data), color = AppColors.accent(isDark), fontSize = 13.sp)
                }
                TextButton(
                    onClick = onExportClick,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(stringResource(R.string.export_data), color = AppColors.accent(isDark), fontSize = 13.sp)
                }
            }
        }
    }
}

// A5：关于区不再使用独立社交胶囊；GitHub 仓库入口已并入设置（InfoTab）的「关于与更新」卡片，
// 沿用设置行的高度、图标容器与配色，页面底部不再保留孤立链接。
