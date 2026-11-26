package com.vincenthzr.locationspoofer.ui.screen.atlaslibrary

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vincenthzr.locationspoofer.data.model.AppState
import com.vincenthzr.locationspoofer.data.model.SavedRoute
import com.vincenthzr.locationspoofer.ui.R
import com.vincenthzr.locationspoofer.ui.screen.AtlasCard
import com.vincenthzr.locationspoofer.ui.screen.AtlasTabHeader
import com.vincenthzr.locationspoofer.ui.screen.SectionHeader
import com.vincenthzr.locationspoofer.ui.screen.gps.GpsTrackRecord
import com.vincenthzr.locationspoofer.ui.screen.settings.AtlasSecondaryHeader
import com.vincenthzr.locationspoofer.ui.theme.AppColors
import com.vincenthzr.locationspoofer.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 资料页内部导航。所有目的地都只做浏览，不启动定位注入或 GPS 录制；
 * 旧的 Features 工具通过环境数据页嵌入，导入/导出仍由原实现完成。
 */
private sealed interface AtlasLibraryPage {
    data object Root : AtlasLibraryPage
    data object Favorites : AtlasLibraryPage
    data object SavedRoutes : AtlasLibraryPage
    data object Captures : AtlasLibraryPage
    data object LegacyGps : AtlasLibraryPage
    data object Tools : AtlasLibraryPage
    data class SavedRouteDetail(val route: SavedRoute) : AtlasLibraryPage
    data class CaptureDetail(val file: AtlasCaptureFile) : AtlasLibraryPage
    data class LegacyGpsDetail(val record: GpsTrackRecord) : AtlasLibraryPage
}

/**
 * A4 资料页：收藏点、已存路线、新版采集记录、旧版 GPS 历史与旧数据工具的统一入口。
 *
 * 旧版 GPS 历史在本页内只读浏览，不调用旧版录制页；`onOpenLegacyGps` 仅为壳层
 * 兼容钩子，当前实现不触发它，从而避免从资料页重新开始一次新的 GPS 采集。
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun AtlasLibraryScreen(
    viewModel: MainViewModel,
    uiState: AppState,
    tabBarHeight: Dp,
    onNavigateToCoordinate: () -> Unit,
    onNavigateToScanner: () -> Unit,
    onNavigateToManageData: () -> Unit,
    onNavigateToSystemHookApps: () -> Unit,
    onOpenLegacyGps: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    var stack by remember {
        mutableStateOf(listOf<AtlasLibraryPage>(AtlasLibraryPage.Root))
    }
    var captureRefreshKey by remember { mutableIntStateOf(0) }
    val rootListState = rememberLazyListState()
    val favoritesListState = rememberLazyListState()
    val routesListState = rememberLazyListState()
    val capturesListState = rememberLazyListState()
    val legacyListState = rememberLazyListState()

    val pop: () -> Unit = {
        if (stack.size > 1) stack = stack.dropLast(1)
    }
    val push: (AtlasLibraryPage) -> Unit = { page -> stack = stack + page }

    BackHandler(enabled = stack.size > 1, onBack = pop)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.background(isDark))
    ) {
        when (val page = stack.last()) {
            AtlasLibraryPage.Root -> AtlasLibraryRoot(
                uiState = uiState,
                isDark = isDark,
                tabBarHeight = tabBarHeight,
                listState = rootListState,
                onOpenFavorites = { push(AtlasLibraryPage.Favorites) },
                onOpenSavedRoutes = { push(AtlasLibraryPage.SavedRoutes) },
                onOpenCaptures = { push(AtlasLibraryPage.Captures) },
                onOpenLegacyGps = { push(AtlasLibraryPage.LegacyGps) },
                onOpenTools = { push(AtlasLibraryPage.Tools) }
            )

            AtlasLibraryPage.Favorites -> AtlasFavoritesPage(
                uiState = uiState,
                tabBarHeight = tabBarHeight,
                listState = favoritesListState,
                onBack = pop
            )

            AtlasLibraryPage.SavedRoutes -> AtlasSavedRoutesPage(
                uiState = uiState,
                tabBarHeight = tabBarHeight,
                listState = routesListState,
                onBack = pop,
                onOpenRoute = { route -> push(AtlasLibraryPage.SavedRouteDetail(route)) }
            )

            AtlasLibraryPage.Captures -> AtlasCapturesPage(
                tabBarHeight = tabBarHeight,
                listState = capturesListState,
                refreshKey = captureRefreshKey,
                onBack = pop,
                onOpenCapture = { file -> push(AtlasLibraryPage.CaptureDetail(file)) }
            )

            AtlasLibraryPage.LegacyGps -> AtlasLegacyGpsPage(
                tabBarHeight = tabBarHeight,
                listState = legacyListState,
                onBack = pop,
                onOpenRecord = { record -> push(AtlasLibraryPage.LegacyGpsDetail(record)) }
            )

            AtlasLibraryPage.Tools -> AtlasLibraryToolsPage(
                viewModel = viewModel,
                uiState = uiState,
                tabBarHeight = tabBarHeight,
                onBack = pop,
                onNavigateToCoordinate = onNavigateToCoordinate,
                onNavigateToScanner = onNavigateToScanner,
                onNavigateToManageData = onNavigateToManageData,
                onNavigateToSystemHookApps = onNavigateToSystemHookApps
            )

            is AtlasLibraryPage.SavedRouteDetail -> AtlasSavedRouteDetailPage(
                route = page.route,
                tabBarHeight = tabBarHeight,
                onBack = pop
            )

            is AtlasLibraryPage.CaptureDetail -> AtlasCaptureDetailPage(
                file = page.file,
                tabBarHeight = tabBarHeight,
                onBack = pop,
                onDeleted = {
                    captureRefreshKey++
                    pop()
                }
            )

            is AtlasLibraryPage.LegacyGpsDetail -> AtlasLegacyGpsDetailPage(
                record = page.record,
                tabBarHeight = tabBarHeight,
                onBack = pop
            )
        }
    }
}

@Composable
private fun AtlasLibraryRoot(
    uiState: AppState,
    isDark: Boolean,
    tabBarHeight: Dp,
    listState: LazyListState,
    onOpenFavorites: () -> Unit,
    onOpenSavedRoutes: () -> Unit,
    onOpenCaptures: () -> Unit,
    onOpenLegacyGps: () -> Unit,
    onOpenTools: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AtlasTabHeader(
            icon = Icons.Rounded.FolderShared,
            eyebrow = stringResource(R.string.atlas_brand_eyebrow),
            title = stringResource(R.string.atlas_library_title),
            subtitle = stringResource(R.string.atlas_library_subtitle),
            isDark = isDark
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = tabBarHeight + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    icon = Icons.Rounded.Place,
                    title = stringResource(R.string.atlas_library_section_places),
                    isDark = isDark
                )
            }
            item {
                LibraryEntryCard(
                    icon = Icons.Rounded.Star,
                    title = stringResource(R.string.atlas_library_favorites_title),
                    subtitle = stringResource(R.string.atlas_library_favorites_desc),
                    meta = stringResource(
                        R.string.atlas_library_favorites_count,
                        uiState.savedLocations.size
                    ),
                    isDark = isDark,
                    onClick = onOpenFavorites
                )
            }
            item {
                LibraryEntryCard(
                    icon = Icons.Rounded.Route,
                    title = stringResource(R.string.atlas_library_routes_title),
                    subtitle = stringResource(R.string.atlas_library_routes_desc),
                    meta = stringResource(
                        R.string.atlas_library_routes_count,
                        uiState.savedRoutes.size
                    ),
                    isDark = isDark,
                    onClick = onOpenSavedRoutes
                )
            }

            item {
                SectionHeader(
                    icon = Icons.Rounded.Folder,
                    title = stringResource(R.string.atlas_library_section_capture),
                    isDark = isDark
                )
            }
            item {
                LibraryEntryCard(
                    icon = Icons.Rounded.Folder,
                    title = stringResource(R.string.atlas_library_captures_title),
                    subtitle = stringResource(R.string.atlas_library_captures_desc),
                    isDark = isDark,
                    onClick = onOpenCaptures
                )
            }
            item {
                LibraryEntryCard(
                    icon = Icons.Rounded.Settings,
                    title = stringResource(R.string.atlas_library_tools_title),
                    subtitle = stringResource(R.string.atlas_library_tools_desc),
                    isDark = isDark,
                    onClick = onOpenTools
                )
            }

            item {
                SectionHeader(
                    icon = Icons.Rounded.History,
                    title = stringResource(R.string.atlas_library_section_legacy),
                    isDark = isDark
                )
            }
            item {
                LibraryEntryCard(
                    icon = Icons.Rounded.History,
                    title = stringResource(R.string.atlas_library_legacy_title),
                    subtitle = stringResource(R.string.atlas_library_legacy_desc),
                    meta = stringResource(R.string.atlas_library_legacy_badge),
                    isDark = isDark,
                    onClick = onOpenLegacyGps
                )
            }

            item {
                LibraryNote(
                    icon = Icons.Rounded.Info,
                    text = stringResource(R.string.atlas_library_sensitive_note),
                    isDark = isDark
                )
            }
        }
    }
}

@Composable
internal fun LibrarySubHeader(
    title: String,
    subtitle: String?,
    onBack: () -> Unit
) {
    AtlasSecondaryHeader(
        title = title,
        subtitle = subtitle,
        onBack = onBack,
        modifier = Modifier.statusBarsPadding()
    )
}

@Composable
internal fun LibraryEntryCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isDark: Boolean,
    onClick: () -> Unit,
    meta: String? = null
) {
    AtlasCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppColors.accentContainer(isDark)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = AppColors.accent(isDark),
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (meta != null) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = meta,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = AppColors.accent(isDark),
                            maxLines = 1
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = AppColors.textSecondary(isDark)
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = AppColors.textSecondary(isDark),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun LibraryNote(
    icon: ImageVector,
    text: String,
    isDark: Boolean
) {
    AtlasCard(horizontalPadding = 14.dp, verticalPadding = 12.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                icon,
                contentDescription = null,
                tint = AppColors.accent(isDark),
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = text,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = AppColors.textSecondary(isDark)
            )
        }
    }
}

@Composable
internal fun LibraryEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(AppColors.accentContainer(isDark)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = AppColors.accent(isDark),
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = AppColors.textSecondary(isDark),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun LibraryLoadingState(isDark: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        androidx.compose.material3.CircularProgressIndicator(
            modifier = Modifier.size(24.dp),
            color = AppColors.accent(isDark),
            strokeWidth = 2.dp
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.atlas_library_loading),
            fontSize = 12.sp,
            color = AppColors.textSecondary(isDark)
        )
    }
}

@Composable
internal fun LibraryErrorState(
    message: String,
    isDark: Boolean,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = message,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = AppColors.textSecondary(isDark),
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        androidx.compose.material3.OutlinedButton(onClick = onRetry) {
            Text(stringResource(R.string.atlas_library_retry))
        }
    }
}

@Composable
internal fun LibraryKeyValueRow(
    label: String,
    value: String,
    isDark: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = AppColors.textSecondary(isDark),
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.5f)
        )
    }
}

internal fun atlasFormatDateTime(timestampMs: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(timestampMs))

internal fun atlasFormatCoordinate(lat: Double, lng: Double): String =
    String.format(Locale.US, "%.5f, %.5f", lat, lng)

internal fun atlasShortSession(sessionId: String): String =
    if (sessionId.length <= 12) sessionId else "${sessionId.take(8)}…"

@Composable
internal fun AtlasDistanceText(meters: Double): String {
    if (!meters.isFinite()) return "—"
    return if (meters >= 1_000.0) {
        stringResource(R.string.atlas_library_distance_km, meters / 1_000.0)
    } else {
        stringResource(R.string.atlas_library_distance_m, meters)
    }
}

@Composable
internal fun AtlasEmptyPage(
    icon: ImageVector,
    title: String,
    description: String,
    isDark: Boolean
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
    ) {
        item {
            LibraryEmptyState(
                icon = icon,
                title = title,
                description = description,
                isDark = isDark
            )
        }
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun AtlasLibraryPagePlaceholder(onBack: () -> Unit) {
    LibrarySubHeader(
        title = stringResource(R.string.atlas_library_title),
        subtitle = null,
        onBack = onBack
    )
}
