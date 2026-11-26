package com.vincenthzr.locationspoofer.ui.screen.gps

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp

/**
 * 只用 Canvas 画投影后的轨迹线，不引入地图 SDK，也不代表真实地理底图。
 */
@Composable
internal fun GpsTrackPreview(
    points: List<GpsTrackPoint>,
    modifier: Modifier = Modifier,
    showGrid: Boolean = true,
    compact: Boolean = false
) {
    val colors = LocalGpsColors.current
    Canvas(modifier = modifier) {
        val radiusPx = (if (compact) 10.dp else 14.dp).toPx()
        val corner = CornerRadius(radiusPx)
        val clip = Path().apply {
            addRoundRect(
                RoundRect(
                    left = 0f,
                    top = 0f,
                    right = size.width,
                    bottom = size.height,
                    cornerRadius = corner
                )
            )
        }

        clipPath(clip) {
            drawRect(color = colors.surfaceHigh)

            if (showGrid) {
                val gridColor = colors.border.copy(alpha = 0.55f)
                val stroke = 1.dp.toPx()
                for (index in 1..3) {
                    val x = size.width * index / 4f
                    drawLine(
                        color = gridColor,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = stroke
                    )
                    val y = size.height * index / 4f
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = stroke
                    )
                }
            }

            val paddingPx = (if (compact) 8.dp else 20.dp).toPx()
            val projected = GpsTrackPolicy.project(points, size.width, size.height, paddingPx)
            if (projected.size >= 2) {
                val line = Path().apply {
                    moveTo(projected.first().x, projected.first().y)
                    for (index in 1 until projected.size) {
                        lineTo(projected[index].x, projected[index].y)
                    }
                }
                drawPath(
                    path = line,
                    color = colors.accent,
                    style = Stroke(
                        width = (if (compact) 1.5.dp else 2.5.dp).toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
                drawMarker(
                    center = Offset(projected.first().x, projected.first().y),
                    color = colors.accent,
                    backgroundColor = colors.surfaceHigh,
                    radius = (if (compact) 3.dp else 4.dp).toPx()
                )
                drawMarker(
                    center = Offset(projected.last().x, projected.last().y),
                    color = colors.warning,
                    backgroundColor = colors.surfaceHigh,
                    radius = (if (compact) 3.5.dp else 5.dp).toPx()
                )
            } else if (projected.size == 1) {
                drawMarker(
                    center = Offset(projected.first().x, projected.first().y),
                    color = colors.accent,
                    backgroundColor = colors.surfaceHigh,
                    radius = (if (compact) 4.dp else 6.dp).toPx()
                )
            } else {
                drawCircle(
                    color = colors.textMuted.copy(alpha = 0.35f),
                    radius = (if (compact) 8.dp else 14.dp).toPx(),
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )
                drawCircle(
                    color = colors.textMuted.copy(alpha = 0.5f),
                    radius = (if (compact) 2.dp else 3.dp).toPx(),
                    center = center
                )
            }
        }

        drawRoundRect(
            color = colors.border,
            cornerRadius = corner,
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMarker(
    center: Offset,
    color: androidx.compose.ui.graphics.Color,
    backgroundColor: androidx.compose.ui.graphics.Color,
    radius: Float
) {
    drawCircle(color = backgroundColor, radius = radius + 2.dp.toPx(), center = center)
    drawCircle(color = color, radius = radius, center = center)
}
