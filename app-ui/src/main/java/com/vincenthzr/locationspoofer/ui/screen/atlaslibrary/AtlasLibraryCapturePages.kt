package com.vincenthzr.locationspoofer.ui.screen.atlaslibrary

import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.vincenthzr.locationspoofer.ui.theme.AppColors
import kotlinx.coroutines.launch

@Composable
internal fun AtlasCapturesPage(
    tabBarHeight: Dp,
    listState: LazyListState,
    refreshKey: Int,
    onBack: () -> Unit,
    onOpenCapture: (AtlasCaptureFile) -> Unit
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    var library by remember { mutableStateOf<AtlasCaptureLibrary?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var retryKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshKey, retryKey) {
        loading = true
        failed = false
        library = try {
            AtlasCaptureIO.loadLibrary(context)
        } catch (_: Exception) {
            failed = true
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
            title = stringResource(R.string.atlas_library_captures_title),
            subtitle = stringResource(R.string.atlas_library_captures_desc),
            onBack = onBack
        )
        when {
            loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                LibraryLoadingState(isDark)
            }

            failed -> Box(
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

            library?.files?.isEmpty() != false -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    LibraryEmptyState(
                        icon = Icons.Rounded.Folder,
                        title = stringResource(R.string.atlas_library_captures_empty),
                        description = stringResource(R.string.atlas_library_captures_empty_desc),
                        isDark = isDark
                    )
                }
            }

            else -> {
                val captureLibrary = library ?: return@Column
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
                    if (captureLibrary.skipped > 0) {
                        item(key = "capture-skipped") {
                            LibraryNote(
                                icon = Icons.Rounded.Info,
                                text = stringResource(
                                    R.string.atlas_library_captures_skipped,
                                    captureLibrary.skipped
                                ),
                                isDark = isDark
                            )
                        }
                    }
                    items(
                        items = captureLibrary.files,
                        key = { it.fileName }
                    ) { file ->
                        AtlasCard(onClick = { onOpenCapture(file) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(AppColors.accentContainer(isDark)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = AppColors.accent(isDark),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = file.header.name?.takeIf { it.isNotBlank() }
                                            ?: stringResource(R.string.atlas_library_capture_unnamed),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = atlasFormatDateTime(file.header.timestampMs) +
                                            " · " + stringResource(
                                                R.string.atlas_library_capture_version,
                                                file.header.version
                                            ),
                                        fontSize = 12.sp,
                                        color = AppColors.textSecondary(isDark)
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = atlasShortSession(file.header.sessionId) +
                                            " · " + Formatter.formatShortFileSize(
                                                context,
                                                file.sizeBytes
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
internal fun AtlasCaptureDetailPage(
    file: AtlasCaptureFile,
    tabBarHeight: Dp,
    onBack: () -> Unit,
    onDeleted: () -> Unit
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val scope = rememberCoroutineScope()
    var detailResult by remember(file.fileName) {
        mutableStateOf<AtlasCaptureDetailResult?>(null)
    }
    var reloadKey by remember { mutableIntStateOf(0) }
    var exporting by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(file.fileName, reloadKey) {
        detailResult = null
        detailResult = try {
            AtlasCaptureIO.readDetail(context, file.fileName)
        } catch (_: Exception) {
            AtlasCaptureDetailResult.Failure(AtlasCaptureError.READ_FAILED)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            exporting = true
            val success = try {
                AtlasCaptureIO.exportTo(context, file.fileName, uri)
            } catch (_: Exception) {
                false
            }
            exporting = false
            Toast.makeText(
                context,
                if (success) {
                    context.getString(
                        R.string.atlas_library_capture_export_success,
                        file.fileName,
                        file.header.version,
                        file.header.sessionId
                    )
                } else {
                    context.getString(R.string.atlas_library_capture_export_failed)
                },
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val detail = (detailResult as? AtlasCaptureDetailResult.Success)?.detail
    val header = detail?.header ?: file.header
    val defaultExportName = "capture_${header.sessionId.take(8)}.jsonl"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.background(isDark))
    ) {
        LibrarySubHeader(
            title = header.name?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.atlas_library_capture_detail_title),
            subtitle = stringResource(
                R.string.atlas_library_capture_version,
                header.version
            ),
            onBack = onBack
        )
        when (detailResult) {
            null -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                LibraryLoadingState(isDark)
            }

            is AtlasCaptureDetailResult.Failure -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                LibraryErrorState(
                    message = stringResource(
                        (detailResult as AtlasCaptureDetailResult.Failure).error.messageRes()
                    ),
                    isDark = isDark,
                    onRetry = { reloadKey++ }
                )
            }

            is AtlasCaptureDetailResult.Success -> {
                val capture = (detailResult as AtlasCaptureDetailResult.Success).detail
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
                                    label = stringResource(R.string.atlas_library_capture_file),
                                    value = file.fileName,
                                    isDark = isDark
                                )
                                LibraryKeyValueRow(
                                    label = stringResource(R.string.atlas_library_capture_format),
                                    value = stringResource(
                                        R.string.atlas_library_capture_format_value,
                                        capture.header.version
                                    ),
                                    isDark = isDark
                                )
                                LibraryKeyValueRow(
                                    label = stringResource(R.string.atlas_library_capture_session),
                                    value = capture.header.sessionId,
                                    isDark = isDark
                                )
                                LibraryKeyValueRow(
                                    label = stringResource(R.string.atlas_library_capture_created),
                                    value = atlasFormatDateTime(capture.header.timestampMs),
                                    isDark = isDark
                                )
                                LibraryKeyValueRow(
                                    label = stringResource(R.string.atlas_library_capture_records),
                                    value = stringResource(
                                        R.string.atlas_library_records,
                                        capture.totalRecords
                                    ),
                                    isDark = isDark
                                )
                                if (capture.firstTimestampMs != null &&
                                    capture.lastTimestampMs != null
                                ) {
                                    LibraryKeyValueRow(
                                        label = stringResource(
                                            R.string.atlas_library_capture_time_range
                                        ),
                                        value = atlasCaptureTimeRange(
                                            capture.firstTimestampMs,
                                            capture.lastTimestampMs
                                        ),
                                        isDark = isDark
                                    )
                                }
                                if (capture.firstGps != null) {
                                    LibraryKeyValueRow(
                                        label = stringResource(
                                            R.string.atlas_library_capture_gps_range
                                        ),
                                        value = atlasCaptureGpsRange(
                                            capture.firstGps,
                                            capture.lastGps
                                        ),
                                        isDark = isDark
                                    )
                                }
                                LibraryKeyValueRow(
                                    label = stringResource(R.string.atlas_library_capture_location),
                                    value = capture.firstGps?.let {
                                        atlasFormatCoordinate(it.lat, it.lng)
                                    } ?: stringResource(R.string.atlas_library_capture_no_gps),
                                    isDark = isDark
                                )
                                val typeParts = ArrayList<String>(capture.counts.size)
                                for (entry in capture.counts) {
                                    typeParts.add(
                                        stringResource(captureTypeLabelRes(entry.key)) +
                                            " " + entry.value
                                    )
                                }
                                LibraryKeyValueRow(
                                    label = stringResource(R.string.atlas_library_capture_types),
                                    value = if (typeParts.isEmpty()) {
                                        stringResource(R.string.atlas_library_capture_no_records)
                                    } else {
                                        typeParts.joinToString(" · ")
                                    },
                                    isDark = isDark
                                )
                            }
                        }
                    }
                    item {
                        LibraryNote(
                            icon = Icons.Rounded.Info,
                            text = stringResource(R.string.atlas_library_capture_detail_note),
                            isDark = isDark
                        )
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { exportLauncher.launch(defaultExportName) },
                                enabled = !exporting,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.atlas_library_capture_export))
                            }
                            OutlinedButton(
                                onClick = { showDeleteConfirm = true },
                                enabled = !deleting,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.atlas_library_capture_delete),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { if (!deleting) showDeleteConfirm = false },
            title = { Text(stringResource(R.string.atlas_library_capture_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.atlas_library_capture_delete_message,
                        file.fileName
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (deleting) return@TextButton
                        deleting = true
                        scope.launch {
                            val success = try {
                                AtlasCaptureIO.deleteCapture(context, file.fileName)
                            } catch (_: Exception) {
                                false
                            }
                            deleting = false
                            showDeleteConfirm = false
                            if (success) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.atlas_library_capture_deleted),
                                    Toast.LENGTH_SHORT
                                ).show()
                                onDeleted()
                            } else {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.atlas_library_capture_delete_failed),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.atlas_library_capture_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    enabled = !deleting
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@androidx.annotation.StringRes
private fun captureTypeLabelRes(type: AtlasCaptureType): Int = when (type) {
    AtlasCaptureType.GPS -> R.string.atlas_library_capture_type_gps
    AtlasCaptureType.WIFI -> R.string.atlas_library_capture_type_wifi
    AtlasCaptureType.BLUETOOTH -> R.string.atlas_library_capture_type_bluetooth
    AtlasCaptureType.CELL -> R.string.atlas_library_capture_type_cell
}

private fun atlasCaptureTimeRange(firstTimestampMs: Long?, lastTimestampMs: Long?): String {
    if (firstTimestampMs == null || lastTimestampMs == null) return "—"
    if (firstTimestampMs == lastTimestampMs) return atlasFormatDateTime(firstTimestampMs)
    return atlasFormatDateTime(firstTimestampMs) + " – " + atlasFormatDateTime(lastTimestampMs)
}

private fun atlasCaptureGpsRange(
    firstGps: AtlasCapturePoint?,
    lastGps: AtlasCapturePoint?
): String {
    if (firstGps == null) return "—"
    val start = atlasFormatCoordinate(firstGps.lat, firstGps.lng)
    if (lastGps == null) return start
    val end = atlasFormatCoordinate(lastGps.lat, lastGps.lng)
    return if (start == end) start else "$start → $end"
}
