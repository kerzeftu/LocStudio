package com.vincenthzr.locationspoofer.ui.screen.fieldcapture

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vincenthzr.locationspoofer.data.state.SpoofRuntimeStatus
import com.vincenthzr.locationspoofer.ui.R
import com.vincenthzr.locationspoofer.ui.theme.AppColors
import com.vincenthzr.locationspoofer.ui.theme.ErrorRed
import com.vincenthzr.locationspoofer.ui.theme.ErrorRedLight

/**
 * 全局唯一的现场采集对话框宿主，由 T01 shell 在页签内容之外只组合一次。
 *
 * 设置、部分采集确认、结束/保存、保存中、已保存和中断都在这里呈现；地图内的
 * 紧凑进度由 [AtlasCaptureControls] 单独负责。
 */
@Composable
fun AtlasCaptureDialogs(capture: AtlasCapture) {
    when (capture.phase) {
        AtlasCapturePhase.PREVIEW -> {
            if (capture.partialConfirmPending) {
                PartialConfirmDialog(capture)
            } else {
                SetupDialog(capture)
            }
        }

        AtlasCapturePhase.FINISHING -> FinishDialog(capture)
        AtlasCapturePhase.SAVING -> SavingDialog()
        AtlasCapturePhase.SAVED -> SavedDialog(capture)
        AtlasCapturePhase.INTERRUPTED -> InterruptedDialog(capture)
        else -> Unit
    }
}

@Composable
private fun SetupDialog(capture: AtlasCapture) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val permissionMissing = capture.sourceStatuses.any {
        it.detail == AtlasSourceDetail.PERMISSION
    }
    val runtimeRes = runtimeTitleRes(capture.runtimeStatus)
    val runtimeColor = when (capture.runtimeStatus) {
        SpoofRuntimeStatus.INACTIVE -> AppColors.accent(isDark)
        SpoofRuntimeStatus.CHECKING -> AppColors.textSecondary(isDark)
        else -> if (isDark) ErrorRed else ErrorRedLight
    }
    val startEnabled = capture.runtimeStatus == SpoofRuntimeStatus.INACTIVE &&
        !capture.isRequestingPermission

    CaptureDialog(
        onDismissRequest = capture::dismissPreview,
        dismissible = !capture.isRequestingPermission
    ) {
        Text(
            text = stringResource(R.string.atlas_capture_setup_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = stringResource(R.string.atlas_capture_setup_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.textSecondary(isDark)
        )
        Spacer(Modifier.height(16.dp))

        OutlinedTextField(
            value = capture.nameInput,
            onValueChange = capture::onNameInputChanged,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !capture.isRequestingPermission,
            isError = capture.previewIssue == AtlasCaptureIssue.NAME_INVALID,
            label = { Text(stringResource(R.string.atlas_capture_name_label)) }
        )

        Spacer(Modifier.height(16.dp))
        SectionLabel(stringResource(R.string.atlas_capture_setup_runtime))
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(runtimeRes),
            style = MaterialTheme.typography.bodyMedium,
            color = runtimeColor
        )

        Spacer(Modifier.height(14.dp))
        SectionLabel(stringResource(R.string.atlas_capture_setup_sources))
        Spacer(Modifier.height(4.dp))
        capture.sourceStatuses.forEach { status ->
            SetupSourceRow(status = status, isDark = isDark)
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.atlas_capture_setup_body),
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.textSecondary(isDark)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.atlas_capture_permission_note),
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.textSecondary(isDark)
        )

        capture.previewIssue?.let { issue ->
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(issueRes(issue)),
                style = MaterialTheme.typography.bodySmall,
                color = if (isDark) ErrorRed else ErrorRedLight
            )
        }

        if (permissionMissing) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = capture::requestPermissions,
                    enabled = !capture.isRequestingPermission
                ) {
                    Text(stringResource(R.string.atlas_capture_grant_permissions))
                }
                TextButton(onClick = capture::openAppSettings) {
                    Text(stringResource(R.string.atlas_capture_open_settings))
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        if (!startEnabled) {
            Text(
                text = stringResource(R.string.atlas_capture_start_blocked),
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.textSecondary(isDark)
            )
            Spacer(Modifier.height(6.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = capture::dismissPreview,
                enabled = !capture.isRequestingPermission
            ) {
                Text(stringResource(R.string.atlas_capture_cancel))
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = capture::requestStart,
                enabled = startEnabled,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 20.dp,
                    vertical = 10.dp
                )
            ) {
                Text(stringResource(R.string.atlas_capture_start))
            }
        }
    }
}

@Composable
private fun PartialConfirmDialog(capture: AtlasCapture) {
    val context = LocalContext.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val unavailable = capture.sourceStatuses
        .filter { it.source != AtlasCaptureSource.GPS && it.state != AtlasSourceState.READY }
        .joinToString(", ") { context.getString(sourceLabelRes(it.source)) }

    CaptureDialog(
        onDismissRequest = capture::cancelPartialStart,
        dismissible = true
    ) {
        Text(
            text = stringResource(R.string.atlas_capture_partial_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.atlas_capture_partial_body, unavailable),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.atlas_capture_partial_warning),
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.textSecondary(isDark)
        )
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = capture::cancelPartialStart) {
                Text(stringResource(R.string.atlas_capture_back))
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = capture::confirmPartialStart) {
                Text(stringResource(R.string.atlas_capture_partial_confirm))
            }
        }
    }
}

@Composable
private fun FinishDialog(capture: AtlasCapture) {
    val context = LocalContext.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var confirmDiscard by remember { mutableStateOf(false) }
    val hasPoints = capture.points.isNotEmpty()
    val issue = capture.finishIssue
    val includedSources = capture.sourceStatuses
        .filter { it.state != AtlasSourceState.EXCLUDED }
        .joinToString(", ") { context.getString(sourceLabelRes(it.source)) }

    if (confirmDiscard) {
        CaptureDialog(
            onDismissRequest = { confirmDiscard = false },
            dismissible = true
        ) {
            Text(
                text = stringResource(R.string.atlas_capture_discard_capture),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.atlas_capture_discard_confirm_body),
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.textSecondary(isDark)
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = { confirmDiscard = false }) {
                    Text(stringResource(R.string.atlas_capture_cancel))
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = capture::discard,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.atlas_capture_discard))
                }
            }
        }
        return
    }

    CaptureDialog(
        onDismissRequest = capture::cancelFinish,
        dismissible = !capture.isSaving
    ) {
        Text(
            text = stringResource(R.string.atlas_capture_finish_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.atlas_capture_finish_body),
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.textSecondary(isDark)
        )
        Spacer(Modifier.height(14.dp))

        SummaryRow(
            label = stringResource(R.string.atlas_capture_finish_name),
            value = capture.name
        )
        SummaryRow(
            label = stringResource(R.string.atlas_capture_finish_points),
            value = capture.points.size.toString()
        )
        SummaryRow(
            label = stringResource(R.string.atlas_capture_finish_sources),
            value = includedSources
        )

        if (!hasPoints) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.atlas_capture_finish_no_points),
                style = MaterialTheme.typography.bodySmall,
                color = if (isDark) ErrorRed else ErrorRedLight
            )
        } else if (capture.runtimeStatus != SpoofRuntimeStatus.INACTIVE) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.atlas_capture_finish_runtime_warning),
                style = MaterialTheme.typography.bodySmall,
                color = if (isDark) ErrorRed else ErrorRedLight
            )
        }

        issue?.let {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(issueRes(it)),
                style = MaterialTheme.typography.bodySmall,
                color = if (isDark) ErrorRed else ErrorRedLight
            )
        }
        capture.saveErrorDetail?.let { detail ->
            Spacer(Modifier.height(4.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.textSecondary(isDark)
            )
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = { confirmDiscard = true },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text(stringResource(R.string.atlas_capture_discard))
            }
            Spacer(Modifier.weight(1f))
            if (hasPoints && issue != AtlasCaptureIssue.SAVE_FAILED) {
                TextButton(onClick = capture::cancelFinish) {
                    Text(stringResource(R.string.atlas_capture_keep_recording))
                }
            } else if (!hasPoints) {
                TextButton(onClick = capture::cancelFinish) {
                    Text(stringResource(R.string.atlas_capture_close))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = capture::save,
            modifier = Modifier.fillMaxWidth(),
            enabled = hasPoints
        ) {
            Text(stringResource(R.string.atlas_capture_save))
        }
    }
}

@Composable
private fun SavingDialog() {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    CaptureDialog(onDismissRequest = {}, dismissible = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = AppColors.accent(isDark)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.atlas_capture_saving_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.atlas_capture_saving_body),
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.textSecondary(isDark)
        )
    }
}

@Composable
private fun SavedDialog(capture: AtlasCapture) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    CaptureDialog(
        onDismissRequest = capture::dismissSaved,
        dismissible = true
    ) {
        Text(
            text = stringResource(R.string.atlas_capture_saved_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.atlas_capture_saved_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(
                R.string.atlas_capture_saved_file,
                capture.savedFileName ?: ""
            ),
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.textSecondary(isDark)
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = capture::dismissSaved,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.atlas_capture_done))
        }
    }
}

@Composable
private fun InterruptedDialog(capture: AtlasCapture) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val reasonRes = when (capture.interruptReason) {
        AtlasCaptureInterruptReason.MOCK -> R.string.atlas_capture_interrupted_mock
        AtlasCaptureInterruptReason.RUNTIME -> R.string.atlas_capture_interrupted_runtime
        AtlasCaptureInterruptReason.PERMISSION -> R.string.atlas_capture_interrupted_permission
        AtlasCaptureInterruptReason.STORAGE -> R.string.atlas_capture_interrupted_storage
        AtlasCaptureInterruptReason.NONE -> R.string.atlas_capture_interrupted_runtime
    }
    CaptureDialog(
        onDismissRequest = capture::dismissInterrupted,
        dismissible = true
    ) {
        Text(
            text = stringResource(R.string.atlas_capture_interrupted_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(reasonRes),
            style = MaterialTheme.typography.bodyMedium,
            color = if (isDark) ErrorRed else ErrorRedLight
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.atlas_capture_interrupted_body),
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.textSecondary(isDark)
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = capture::dismissInterrupted,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.atlas_capture_understood))
        }
    }
}

@Composable
private fun SetupSourceRow(status: AtlasSourceStatus, isDark: Boolean) {
    val dotColor = sourceStateColor(status.state, isDark)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(6.dp),
            shape = CircleShape,
            color = dotColor
        ) {}
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(sourceLabelRes(status.source)),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(64.dp)
        )
        Text(
            text = stringResource(stateRes(status.state)),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (status.detail != AtlasSourceDetail.NONE) {
            Text(
                text = " · " + stringResource(detailRes(status.detail)),
                style = MaterialTheme.typography.labelSmall,
                color = AppColors.textSecondary(isDark)
            )
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(120.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.3.sp),
        color = AppColors.textSecondary(
            MaterialTheme.colorScheme.background.luminance() < 0.5f
        ),
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun CaptureDialog(
    onDismissRequest: () -> Unit,
    dismissible: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = { if (dismissible) onDismissRequest() },
        properties = DialogProperties(
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = dismissible,
            usePlatformDefaultWidth = false
        )
    ) {
        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 480.dp),
            shape = RoundedCornerShape(20.dp),
            color = AppColors.cardBackground(isDark),
            border = BorderStroke(1.dp, AppColors.line(isDark)),
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .heightIn(max = 580.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                content = content
            )
        }
    }
}

private fun runtimeTitleRes(status: SpoofRuntimeStatus): Int = when (status) {
    SpoofRuntimeStatus.INACTIVE -> R.string.atlas_capture_runtime_ready
    SpoofRuntimeStatus.ACTIVE -> R.string.atlas_capture_runtime_blocked
    SpoofRuntimeStatus.CHECKING -> R.string.atlas_capture_runtime_checking
    SpoofRuntimeStatus.UNKNOWN -> R.string.atlas_capture_runtime_unknown
}
