package com.vincenthzr.locationspoofer.ui.screen.tabs

import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vincenthzr.locationspoofer.data.state.SpoofRuntimeStatus
import com.vincenthzr.locationspoofer.ui.R
import com.vincenthzr.locationspoofer.ui.theme.AppColors
import com.vincenthzr.locationspoofer.ui.theme.noRippleClickable

/**
 * Atlas 运行状态的唯一视觉词表。
 * 四种状态在“形状 + 文字 + 颜色”三个维度同时区分，任何单一维度都不足以表达状态，
 * 也绝不允许把 UNKNOWN 画成 ACTIVE 或“未模拟”。
 */
fun atlasStatusColor(status: SpoofRuntimeStatus, isDark: Boolean) = when (status) {
    SpoofRuntimeStatus.ACTIVE -> AppColors.accent(isDark)
    SpoofRuntimeStatus.INACTIVE -> AppColors.textSecondary(isDark)
    SpoofRuntimeStatus.CHECKING -> if (isDark) androidx.compose.ui.graphics.Color(0xFFF0B269)
    else androidx.compose.ui.graphics.Color(0xFF8A5A12)
    SpoofRuntimeStatus.UNKNOWN -> if (isDark) androidx.compose.ui.graphics.Color(0xFFFF8A8A)
    else androidx.compose.ui.graphics.Color(0xFFB42318)
}

@StringRes
fun atlasStatusLabelRes(status: SpoofRuntimeStatus): Int = when (status) {
    SpoofRuntimeStatus.ACTIVE -> R.string.atlas_status_active
    SpoofRuntimeStatus.INACTIVE -> R.string.atlas_status_inactive
    SpoofRuntimeStatus.CHECKING -> R.string.atlas_status_checking
    SpoofRuntimeStatus.UNKNOWN -> R.string.atlas_status_unknown
}

@StringRes
fun atlasStatusSubtitleRes(status: SpoofRuntimeStatus): Int = when (status) {
    SpoofRuntimeStatus.ACTIVE -> R.string.atlas_status_subtitle_active
    SpoofRuntimeStatus.INACTIVE -> R.string.atlas_status_subtitle_inactive
    SpoofRuntimeStatus.CHECKING -> R.string.atlas_status_subtitle_checking
    SpoofRuntimeStatus.UNKNOWN -> R.string.atlas_status_subtitle_unknown
}

@StringRes
fun atlasStatusEvidenceRes(status: SpoofRuntimeStatus): Int = when (status) {
    SpoofRuntimeStatus.ACTIVE -> R.string.atlas_status_evidence_active
    SpoofRuntimeStatus.INACTIVE -> R.string.atlas_status_evidence_inactive
    SpoofRuntimeStatus.CHECKING -> R.string.atlas_status_evidence_checking
    SpoofRuntimeStatus.UNKNOWN -> R.string.atlas_status_evidence_unknown
}

/**
 * 形状语义：
 * - ACTIVE：实心菱形（唯一实心、唯一菱形）
 * - INACTIVE：开口圆环 + 中心点（静止）
 * - CHECKING：旋转弧线（唯一的动态形状）
 * - UNKNOWN：虚线圆环 + “?”（唯一虚线、唯一问号）
 */
@Composable
fun AtlasStatusIndicator(
    status: SpoofRuntimeStatus,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    val color = atlasStatusColor(status, isDark)
    val rotation = if (status == SpoofRuntimeStatus.CHECKING) {
        val transition = rememberInfiniteTransition(label = "atlas_status_spin")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
            label = "atlas_status_angle"
        )
        angle
    } else {
        0f
    }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = this.size.minDimension * 0.11f
            val radius = this.size.minDimension * 0.34f
            val stroke = Stroke(width = strokeWidth)
            when (status) {
                SpoofRuntimeStatus.ACTIVE -> {
                    val half = this.size.minDimension * 0.34f
                    val diamond = Path().apply {
                        moveTo(center.x, center.y - half)
                        lineTo(center.x + half, center.y)
                        lineTo(center.x, center.y + half)
                        lineTo(center.x - half, center.y)
                        close()
                    }
                    drawPath(diamond, color)
                }

                SpoofRuntimeStatus.INACTIVE -> {
                    drawCircle(color = color, radius = radius, style = stroke)
                    drawCircle(color = color, radius = strokeWidth * 0.75f)
                }

                SpoofRuntimeStatus.CHECKING -> {
                    rotate(rotation, pivot = center) {
                        drawArc(
                            color = color,
                            startAngle = -90f,
                            sweepAngle = 280f,
                            useCenter = false,
                            style = stroke
                        )
                    }
                }

                SpoofRuntimeStatus.UNKNOWN -> {
                    drawCircle(
                        color = color,
                        radius = radius,
                        style = Stroke(
                            width = strokeWidth,
                            pathEffect = PathEffect.dashPathEffect(
                                floatArrayOf(
                                    this.size.minDimension * 0.16f,
                                    this.size.minDimension * 0.16f
                                )
                            )
                        )
                    )
                }
            }
        }
        if (status == SpoofRuntimeStatus.UNKNOWN) {
            Text(
                text = "?",
                fontSize = (size.value * 0.52f).sp,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

/** 地图顶部的常驻状态胶囊（文字 + 形状 + 颜色三重表达）。 */
@Composable
fun AtlasStatusPill(
    status: SpoofRuntimeStatus,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(50)
    Surface(
        modifier = modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.noRippleClickable(onClick) else Modifier),
        shape = shape,
        color = AppColors.overlay(isDark),
        border = androidx.compose.foundation.BorderStroke(1.dp, AppColors.line(isDark)),
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AtlasStatusIndicator(status = status, isDark = isDark, size = 15.dp)
            Spacer(Modifier.width(7.dp))
            Text(
                text = stringResource(atlasStatusLabelRes(status)),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/** 抽屉里的“状态依据”：四种状态 chip + 当前证据 + 证据来源。 */
@Composable
fun AtlasStatusEvidencePanel(
    status: SpoofRuntimeStatus,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.elevated(isDark).copy(alpha = if (isDark) 0.55f else 0.75f))
            .border(1.dp, AppColors.line(isDark), shape)
            .padding(12.dp)
    ) {
        Text(
            text = stringResource(R.string.atlas_status_evidence_title),
            fontSize = 10.5.sp,
            letterSpacing = 1.sp,
            fontWeight = FontWeight.SemiBold,
            color = AppColors.textSecondary(isDark)
        )
        Spacer(Modifier.height(8.dp))
        val rows = listOf(
            listOf(SpoofRuntimeStatus.CHECKING, SpoofRuntimeStatus.ACTIVE),
            listOf(SpoofRuntimeStatus.INACTIVE, SpoofRuntimeStatus.UNKNOWN)
        )
        rows.forEach { rowStatuses ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowStatuses.forEach { item ->
                    AtlasStatusChip(
                        status = item,
                        selected = item == status,
                        isDark = isDark,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        Text(
            text = stringResource(atlasStatusEvidenceRes(status)),
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.atlas_status_source),
            fontSize = 10.sp,
            lineHeight = 14.sp,
            color = AppColors.textSecondary(isDark).copy(alpha = 0.8f)
        )
    }
}

@Composable
private fun AtlasStatusChip(
    status: SpoofRuntimeStatus,
    selected: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    val accent = atlasStatusColor(status, isDark)
    Row(
        modifier = modifier
            .clip(shape)
            .background(
                if (selected) accent.copy(alpha = 0.14f)
                else MaterialTheme.colorScheme.surface.copy(alpha = 0.35f)
            )
            .border(
                width = if (selected) 1.2.dp else 1.dp,
                color = if (selected) accent.copy(alpha = 0.75f) else AppColors.line(isDark),
                shape = shape
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AtlasStatusIndicator(status = status, isDark = isDark, size = 12.dp)
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(atlasStatusLabelRes(status)),
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onSurface
            else AppColors.textSecondary(isDark),
            maxLines = 1
        )
    }
}
