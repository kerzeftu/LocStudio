package com.vincenthzr.locationspoofer.ui.screen.atlaslibrary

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vincenthzr.locationspoofer.ui.R
import com.vincenthzr.locationspoofer.ui.screen.AtlasCard
import com.vincenthzr.locationspoofer.ui.screen.gps.GpsLoadResult
import com.vincenthzr.locationspoofer.ui.screen.gps.GpsTrackRecord
import com.vincenthzr.locationspoofer.ui.screen.gps.GpsTrackStore
import com.vincenthzr.locationspoofer.ui.theme.AppColors
import java.util.Locale

@Composable
internal fun AtlasLegacyGpsPage(
    tabBarHeight: Dp,
    listState: LazyListState,
    onBack: () -> Unit,
    onOpenRecord: (GpsTrackRecord) -> Unit
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val store = remember(context) { GpsTrackStore(context) }
    var result by remember { mutableStateOf<GpsLoadResult?>(null) }
    var loading by remember { mutableStateOf(true) }
    var retryKey by remember { mutableStateOf(0) }

    LaunchedEffect(retryKey) {
        loading = true
        result = try {
            store.loadAll()
        } catch (_: Exception) {
            null
        }
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.background(isDark))
    ) {
        LibrarySubHeader(
            title = stringResource(R.string.atlas_library_legacy_title),
            subtitle = stringResource(R.string.atlas_library_legacy_badge),
            onBack = onBack
        )
        val loaded = result
        when {
            loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                LibraryLoadingState(isDark)
            }

            loaded == null -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                LibraryErrorState(
                    message = stringResource(R.string.atlas_library_capture_error_io),
                    isDark = isDark,
                    onRetry = { retryKey++ }
                )
            }

            loaded.routes.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    LibraryEmptyState(
                        icon = Icons.Rounded.History,
                        title = stringResource(R.string.atlas_library_legacy_empty),
                        description = stringResource(R.string.atlas_library_legacy_empty_desc),
                        isDark = isDark
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    state = listState,
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = tabBarHeight + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "legacy-note") {
                        LibraryNote(
                            icon = Icons.Rounded.Info,
                            text = stringResource(R.string.atlas_library_legacy_note),
                            isDark = isDark
                        )
                    }
                    val unreadableCount = loaded.skipped + if (loaded.failed) 1 else 0
                    if (unreadableCount > 0) {
                        item(key = "legacy-skipped") {
                            LibraryNote(
                                icon = Icons.Rounded.Info,
                                text = stringResource(
                                    R.string.atlas_library_legacy_skipped,
                                    unreadableCount
                                ),
                                isDark = isDark
                            )
                        }
                    }
                    itemsIndexed(
                        items = loaded.routes,
                        key = { _, record -> record.id }
                    ) { _, record ->
                        AtlasCard(onClick = { onOpenRecord(record) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(AppColors.accentContainer(isDark)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = AppColors.accent(isDark),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = record.name.ifBlank {
                                            stringResource(R.string.atlas_library_legacy_detail_title)
                                        },
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = stringResource(
                                            R.string.atlas_library_legacy_badge
                                        ) + " · v" + record.formatVersion,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = AppColors.accent(isDark)
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = atlasFormatDateTime(record.savedAtMs) +
                                            " · " + stringResource(
                                                R.string.atlas_library_route_points,
                                                record.points.size
                                            ),
                                        fontSize = 11.sp,
                                        color = AppColors.textSecondary(isDark)
                                    )
                                }
                                Icon(
                                    Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = AppColors.textSecondary(isDark),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AtlasLegacyGpsDetailPage(
    record: GpsTrackRecord,
    tabBarHeight: Dp,
    onBack: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val distance = atlasGpsTrackDistanceMeters(record)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.background(isDark))
    ) {
        LibrarySubHeader(
            title = record.name.ifBlank {
                stringResource(R.string.atlas_library_legacy_detail_title)
            },
            subtitle = stringResource(R.string.atlas_library_legacy_badge),
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = tabBarHeight + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                AtlasCard(horizontalPadding = 14.dp, verticalPadding = 12.dp) {
                    Column {
                        LibraryKeyValueRow(
                            label = stringResource(R.string.atlas_library_legacy_version),
                            value = "v" + record.formatVersion,
                            isDark = isDark
                        )
                        LibraryKeyValueRow(
                            label = stringResource(R.string.atlas_library_legacy_saved_at),
                            value = atlasFormatDateTime(record.savedAtMs),
                            isDark = isDark
                        )
                        LibraryKeyValueRow(
                            label = stringResource(R.string.atlas_library_legacy_started_at),
                            value = atlasFormatDateTime(record.startedAtMs),
                            isDark = isDark
                        )
                        LibraryKeyValueRow(
                            label = stringResource(R.string.atlas_library_legacy_points),
                            value = record.points.size.toString(),
                            isDark = isDark
                        )
                        if (record.points.isNotEmpty()) {
                            LibraryKeyValueRow(
                                label = stringResource(R.string.atlas_library_legacy_distance),
                                value = AtlasDistanceText(distance),
                                isDark = isDark
                            )
                        }
                        LibraryKeyValueRow(
                            label = stringResource(R.string.atlas_library_legacy_source),
                            value = record.source,
                            isDark = isDark
                        )
                        LibraryKeyValueRow(
                            label = stringResource(R.string.atlas_library_legacy_datum),
                            value = record.coordinateSystem,
                            isDark = isDark
                        )
                        LibraryKeyValueRow(
                            label = stringResource(R.string.atlas_library_legacy_mocked),
                            value = if (record.mockedDuringRecording) {
                                stringResource(R.string.atlas_library_yes)
                            } else {
                                stringResource(R.string.atlas_library_no)
                            },
                            isDark = isDark
                        )
                    }
                }
            }
            item {
                LibraryNote(
                    icon = Icons.Rounded.Info,
                    text = stringResource(R.string.atlas_library_legacy_detail_note),
                    isDark = isDark
                )
            }
            if (record.points.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.atlas_library_legacy_track_points),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.textSecondary(isDark),
                        modifier = Modifier.padding(start = 2.dp, top = 2.dp)
                    )
                }
                itemsIndexed(
                    items = record.points,
                    key = { index, _ -> "legacy-point-$index" }
                ) { index, point ->
                    AtlasCard(horizontalPadding = 14.dp, verticalPadding = 10.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = String.format(Locale.US, "%03d", index + 1),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AppColors.accent(isDark),
                                modifier = Modifier.width(32.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = atlasFormatCoordinate(
                                        point.latitude,
                                        point.longitude
                                    ),
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = atlasFormatDateTime(point.timestampMs),
                                    fontSize = 10.sp,
                                    color = AppColors.textSecondary(isDark)
                                )
                            }
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "±%.0fm",
                                    point.accuracyMeters
                                ),
                                fontSize = 11.sp,
                                color = AppColors.textSecondary(isDark)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun atlasGpsTrackDistanceMeters(record: GpsTrackRecord): Double {
    var total = 0.0
    val points = record.points
    for (index in 1 until points.size) {
        total += atlasDistanceMeters(
            points[index - 1].latitude,
            points[index - 1].longitude,
            points[index].latitude,
            points[index].longitude
        )
    }
    return total
}
