package com.vincenthzr.locationspoofer.ui.screen.gps

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vincenthzr.locationspoofer.ui.R

@Composable
internal fun GpsRoutesContent(
    routes: List<GpsTrackRecord>,
    isLoading: Boolean,
    loadError: Boolean,
    skippedFiles: Int,
    onRetry: () -> Unit,
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalGpsColors.current
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.gps_routes_only_real),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = stringResource(R.string.gps_routes_subtitle, routes.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
        }
        if (skippedFiles > 0) {
            item {
                GpsInfoBanner(
                    title = null,
                    body = stringResource(R.string.gps_routes_skipped, skippedFiles),
                    tone = GpsBannerTone.WARNING
                )
            }
        }
        when {
            isLoading && routes.isEmpty() -> {
                item { GpsRoutesLoading() }
            }
            loadError && routes.isEmpty() -> {
                item { GpsRoutesLoadError(onRetry = onRetry) }
            }
            routes.isEmpty() -> {
                item { GpsRoutesEmpty() }
            }
            else -> {
                items(routes, key = { it.id }) { route ->
                    GpsRouteCard(route = route, onClick = { onOpenRoute(route.id) })
                }
            }
        }
    }
}

@Composable
private fun GpsRoutesLoading() {
    val colors = LocalGpsColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(26.dp),
            color = colors.accent,
            strokeWidth = 2.dp
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.gps_routes_loading),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted
        )
    }
}

@Composable
private fun GpsRoutesLoadError(onRetry: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        GpsInfoBanner(
            title = null,
            body = stringResource(R.string.gps_routes_load_failed),
            tone = GpsBannerTone.ERROR
        )
        Spacer(modifier = Modifier.height(12.dp))
        GpsSecondaryButton(
            text = stringResource(R.string.gps_retry),
            onClick = onRetry
        )
    }
}

@Composable
private fun GpsRoutesEmpty() {
    val colors = LocalGpsColors.current
    GpsCard {
        GpsTrackPreview(
            points = emptyList(),
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp),
            showGrid = true
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.gps_routes_empty_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.gps_routes_empty_body),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted
        )
    }
}

@Composable
private fun GpsRouteCard(route: GpsTrackRecord, onClick: () -> Unit) {
    val colors = LocalGpsColors.current
    GpsCard(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        padding = 10.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GpsTrackPreview(
                points = route.points,
                modifier = Modifier
                    .width(92.dp)
                    .height(66.dp),
                showGrid = false,
                compact = true
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = route.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GpsStatusChip(
                        text = stringResource(R.string.gps_routes_badge_real),
                        tone = GpsChipTone.ACCENT
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatDateShort(route.savedAtMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = stringResource(
                        R.string.gps_routes_meta,
                        gpsDistanceText(GpsTrackPolicy.distanceMeters(route.points)),
                        formatElapsed(route.durationMs),
                        route.points.size
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun GpsRouteDetailContent(
    record: GpsTrackRecord?,
    deleteFailed: Boolean,
    onDismissError: () -> Unit,
    onDelete: (String) -> Unit,
    onViewRoutes: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalGpsColors.current
    if (record == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.Place,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(40.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.gps_detail_not_found),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(16.dp))
            GpsSecondaryButton(
                text = stringResource(R.string.gps_action_view_routes),
                onClick = onViewRoutes
            )
        }
        return
    }

    var showDeleteConfirm by remember(record.id) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (deleteFailed) {
            GpsInfoBanner(
                title = null,
                body = stringResource(R.string.gps_notice_delete_failed),
                tone = GpsBannerTone.ERROR,
                onDismiss = onDismissError
            )
        }

        Box {
            GpsTrackPreview(
                points = record.points,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp),
                showGrid = true
            )
            GpsOverlayPill(
                text = stringResource(R.string.gps_preview_not_map),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            )
            GpsOverlayPill(
                text = stringResource(R.string.gps_points_count, record.points.size),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
            )
        }

        Column {
            Text(
                text = record.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                GpsStatusChip(
                    text = stringResource(R.string.gps_routes_badge_real),
                    tone = GpsChipTone.ACCENT
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = formatDateTime(record.savedAtMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
        }

        GpsMetricRow(
            metrics = listOf(
                GpsMetric(
                    label = stringResource(R.string.gps_metric_distance),
                    value = gpsDistanceText(GpsTrackPolicy.distanceMeters(record.points))
                ),
                GpsMetric(
                    label = stringResource(R.string.gps_metric_duration),
                    value = formatElapsed(record.durationMs)
                ),
                GpsMetric(
                    label = stringResource(R.string.gps_metric_points),
                    value = record.points.size.toString()
                )
            )
        )

        GpsCard(padding = 16.dp) {
            Text(
                text = stringResource(R.string.gps_detail_info_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            GpsDivider()
            GpsInfoRow(
                label = stringResource(R.string.gps_detail_source),
                value = stringResource(R.string.gps_detail_source_value)
            )
            GpsInfoRow(
                label = stringResource(R.string.gps_detail_datum),
                value = stringResource(R.string.gps_detail_datum_value)
            )
            GpsInfoRow(
                label = stringResource(R.string.gps_detail_points),
                value = record.points.size.toString()
            )
            GpsInfoRow(
                label = stringResource(R.string.gps_detail_mock),
                value = stringResource(R.string.gps_detail_mock_value)
            )
            GpsInfoRow(
                label = stringResource(R.string.gps_detail_saved_at),
                value = formatDateTime(record.savedAtMs)
            )
        }

        Text(
            text = stringResource(R.string.gps_detail_disclaimer),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textMuted,
            modifier = Modifier.padding(horizontal = 2.dp)
        )

        GpsTextButton(
            text = stringResource(R.string.gps_detail_delete),
            onClick = { showDeleteConfirm = true },
            color = colors.danger
        )
    }

    if (showDeleteConfirm) {
        GpsConfirmDialog(
            title = stringResource(R.string.gps_detail_delete_title),
            body = stringResource(R.string.gps_detail_delete_body),
            confirmLabel = stringResource(R.string.gps_detail_delete_confirm),
            onConfirm = {
                showDeleteConfirm = false
                onDelete(record.id)
            },
            onDismiss = { showDeleteConfirm = false },
            destructive = true
        )
    }
}
