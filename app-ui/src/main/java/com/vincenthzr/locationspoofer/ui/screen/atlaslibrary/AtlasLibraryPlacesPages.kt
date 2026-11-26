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
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vincenthzr.locationspoofer.data.model.AppState
import com.vincenthzr.locationspoofer.data.model.RoutePoint
import com.vincenthzr.locationspoofer.data.model.SavedRoute
import com.vincenthzr.locationspoofer.ui.R
import com.vincenthzr.locationspoofer.ui.screen.AtlasCard
import com.vincenthzr.locationspoofer.ui.theme.AppColors
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
internal fun AtlasFavoritesPage(
    uiState: AppState,
    tabBarHeight: Dp,
    listState: LazyListState,
    onBack: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.background(isDark))
    ) {
        LibrarySubHeader(
            title = stringResource(R.string.atlas_library_favorites_title),
            subtitle = stringResource(
                R.string.atlas_library_favorites_count,
                uiState.savedLocations.size
            ),
            onBack = onBack
        )
        if (uiState.savedLocations.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                LibraryEmptyState(
                    icon = Icons.Rounded.Star,
                    title = stringResource(R.string.atlas_library_favorites_empty),
                    description = stringResource(R.string.atlas_library_favorites_empty_desc),
                    isDark = isDark
                )
            }
        } else {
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
                itemsIndexed(
                    items = uiState.savedLocations,
                    key = { index, _ -> "favorite-$index" }
                ) { _, location ->
                    AtlasCard(horizontalPadding = 14.dp, verticalPadding = 12.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(AppColors.accentContainer(isDark)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Star,
                                    contentDescription = null,
                                    tint = AppColors.accent(isDark),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = location.name.ifBlank {
                                        atlasFormatCoordinate(location.lat, location.lng)
                                    },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = atlasFormatCoordinate(location.lat, location.lng),
                                    fontSize = 12.sp,
                                    color = AppColors.textSecondary(isDark)
                                )
                                val environmentCount =
                                    countSavedEnvironmentSections(location.wifiJson) +
                                        countSavedEnvironmentSections(location.cellJson) +
                                        countSavedEnvironmentSections(location.bluetoothJson)
                                if (environmentCount > 0) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(
                                            R.string.atlas_library_favorite_environment,
                                            environmentCount
                                        ),
                                        fontSize = 11.sp,
                                        color = AppColors.accent(isDark)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AtlasSavedRoutesPage(
    uiState: AppState,
    tabBarHeight: Dp,
    listState: LazyListState,
    onBack: () -> Unit,
    onOpenRoute: (SavedRoute) -> Unit
) {
    val isDark = isSystemInDarkTheme()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.background(isDark))
    ) {
        LibrarySubHeader(
            title = stringResource(R.string.atlas_library_routes_title),
            subtitle = stringResource(
                R.string.atlas_library_routes_count,
                uiState.savedRoutes.size
            ),
            onBack = onBack
        )
        if (uiState.savedRoutes.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                LibraryEmptyState(
                    icon = Icons.Rounded.Route,
                    title = stringResource(R.string.atlas_library_routes_empty),
                    description = stringResource(R.string.atlas_library_routes_empty_desc),
                    isDark = isDark
                )
            }
        } else {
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
                itemsIndexed(
                    items = uiState.savedRoutes,
                    key = { index, _ -> "saved-route-$index" }
                ) { _, route ->
                    val distanceMeters = atlasRouteDistanceMeters(route.points)
                    AtlasCard(onClick = { onOpenRoute(route) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(AppColors.accentContainer(isDark)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Route,
                                    contentDescription = null,
                                    tint = AppColors.accent(isDark),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = route.name.ifBlank {
                                        stringResource(R.string.atlas_library_route_unnamed)
                                    },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = stringResource(
                                            R.string.atlas_library_route_points,
                                            route.points.size
                                        ),
                                        fontSize = 12.sp,
                                        color = AppColors.textSecondary(isDark)
                                    )
                                    if (distanceMeters > 0.0) {
                                        Text(
                                            text = " · " + AtlasDistanceText(distanceMeters),
                                            fontSize = 12.sp,
                                            color = AppColors.textSecondary(isDark)
                                        )
                                    }
                                }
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

@Composable
internal fun AtlasSavedRouteDetailPage(
    route: SavedRoute,
    tabBarHeight: Dp,
    onBack: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val distanceMeters = atlasRouteDistanceMeters(route.points)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.background(isDark))
    ) {
        LibrarySubHeader(
            title = route.name.ifBlank {
                stringResource(R.string.atlas_library_route_detail_title)
            },
            subtitle = stringResource(
                R.string.atlas_library_route_points,
                route.points.size
            ),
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
                        Text(
                            text = route.name.ifBlank {
                                stringResource(R.string.atlas_library_route_unnamed)
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(
                                    R.string.atlas_library_route_points,
                                    route.points.size
                                ),
                                fontSize = 12.sp,
                                color = AppColors.textSecondary(isDark)
                            )
                            if (distanceMeters > 0.0) {
                                Text(
                                    text = " · " + AtlasDistanceText(distanceMeters),
                                    fontSize = 12.sp,
                                    color = AppColors.textSecondary(isDark)
                                )
                            }
                        }
                    }
                }
            }
            if (route.points.isEmpty()) {
                item {
                    LibraryEmptyState(
                        icon = Icons.Rounded.Place,
                        title = stringResource(R.string.atlas_library_route_no_points),
                        description = stringResource(R.string.atlas_library_route_no_points_desc),
                        isDark = isDark
                    )
                }
            } else {
                itemsIndexed(
                    items = route.points,
                    key = { index, _ -> "route-point-$index" }
                ) { index, point ->
                    AtlasCard(horizontalPadding = 14.dp, verticalPadding = 10.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = String.format(Locale.US, "%02d", index + 1),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AppColors.accent(isDark),
                                modifier = Modifier.width(28.dp)
                            )
                            Text(
                                text = atlasFormatCoordinate(point.lat, point.lng),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (point.waitSec > 0.0) {
                                Text(
                                    text = stringResource(
                                        R.string.atlas_library_route_wait,
                                        point.waitSec
                                    ),
                                    fontSize = 11.sp,
                                    color = AppColors.textSecondary(isDark),
                                    textAlign = TextAlign.End
                                )
                            }
                        }
                    }
                }
                item {
                    LibraryNote(
                        icon = Icons.Rounded.Place,
                        text = stringResource(R.string.atlas_library_route_detail_note),
                        isDark = isDark
                    )
                }
            }
        }
    }
}

private fun countSavedEnvironmentSections(rawJson: String): Int {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty() || trimmed == "[]" || trimmed == "null") return 0
    return 1
}

internal fun atlasRouteDistanceMeters(points: List<RoutePoint>): Double {
    var total = 0.0
    for (index in 1 until points.size) {
        total += atlasDistanceMeters(
            points[index - 1].lat,
            points[index - 1].lng,
            points[index].lat,
            points[index].lng
        )
    }
    return total
}

internal fun atlasDistanceMeters(
    fromLat: Double,
    fromLng: Double,
    toLat: Double,
    toLng: Double
): Double {
    val earthRadius = 6_371_000.0
    val deltaLat = Math.toRadians(toLat - fromLat)
    val deltaLng = Math.toRadians(toLng - fromLng)
    val a = sin(deltaLat / 2) * sin(deltaLat / 2) +
        cos(Math.toRadians(fromLat)) * cos(Math.toRadians(toLat)) *
        sin(deltaLng / 2) * sin(deltaLng / 2)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    return earthRadius * c
}
