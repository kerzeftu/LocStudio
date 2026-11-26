package com.vincenthzr.locationspoofer.ui.screen.gps

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vincenthzr.locationspoofer.ui.R

@Composable
internal fun GpsSaveDialog(
    points: List<GpsTrackPoint>,
    isSaving: Boolean,
    saveError: GpsSaveError?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    onClearError: () -> Unit
) {
    val colors = LocalGpsColors.current
    val context = LocalContext.current
    val defaultName = remember {
        context.getString(
            R.string.gps_default_name,
            formatClockTime(System.currentTimeMillis())
        )
    }
    var name by rememberSaveable { mutableStateOf(defaultName) }

    val distance = gpsDistanceText(GpsTrackPolicy.distanceMeters(points))
    val duration = formatElapsed(GpsTrackPolicy.durationMs(points))
    val summary = stringResource(R.string.gps_save_summary, distance, duration, points.size)

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        shape = RoundedCornerShape(22.dp),
        containerColor = colors.surface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = {
            Text(
                text = stringResource(R.string.gps_save_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { updated ->
                        name = truncateCodePoints(updated, GpsTrackPolicy.MAX_NAME_CODE_POINTS)
                        if (saveError != null) onClearError()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isSaving,
                    singleLine = true,
                    isError = saveError != null,
                    label = { Text(stringResource(R.string.gps_save_name_label)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (name.isNotBlank() && !isSaving) onConfirm(name.trim())
                        }
                    )
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = stringResource(
                            R.string.gps_save_name_counter,
                            name.codePointCount(0, name.length),
                            GpsTrackPolicy.MAX_NAME_CODE_POINTS
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (saveError == GpsSaveError.NAME_TOO_LONG) {
                            colors.danger
                        } else {
                            colors.textMuted
                        }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surfaceHigh, RoundedCornerShape(12.dp))
                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.gps_save_source_title),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textMuted
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.gps_save_source_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                if (saveError != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = saveErrorMessage(saveError),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
                        textAlign = TextAlign.Start
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (!isSaving) onConfirm(name.trim()) },
                enabled = name.isNotBlank() && !isSaving
            ) {
                Text(
                    text = stringResource(
                        if (isSaving) R.string.gps_saving else R.string.gps_save_confirm
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = if (name.isNotBlank() && !isSaving) colors.accent else colors.textMuted
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text(
                    text = stringResource(R.string.gps_save_cancel),
                    color = colors.textMuted
                )
            }
        }
    )
}

@Composable
internal fun GpsConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false
) {
    val colors = LocalGpsColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = colors.surface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Text(text = body, style = MaterialTheme.typography.bodyMedium)
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = confirmLabel,
                    fontWeight = FontWeight.SemiBold,
                    color = if (destructive) colors.danger else colors.accent
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.gps_save_cancel),
                    color = colors.textMuted
                )
            }
        }
    )
}

@Composable
private fun saveErrorMessage(error: GpsSaveError): String {
    return when (error) {
        GpsSaveError.EMPTY_NAME -> stringResource(R.string.gps_error_empty_name)
        GpsSaveError.NAME_TOO_LONG -> stringResource(R.string.gps_error_name_too_long)
        GpsSaveError.TOO_FEW_POINTS -> stringResource(R.string.gps_error_too_few_points)
        GpsSaveError.INVALID_DATA -> stringResource(R.string.gps_error_invalid_data)
        GpsSaveError.WRITE_FAILED -> stringResource(R.string.gps_error_write_failed)
        GpsSaveError.UNKNOWN -> stringResource(R.string.gps_error_unknown)
    }
}

private fun truncateCodePoints(value: String, maxCodePoints: Int): String {
    if (value.codePointCount(0, value.length) <= maxCodePoints) return value
    val endIndex = value.offsetByCodePoints(0, maxCodePoints)
    return value.substring(0, endIndex)
}
