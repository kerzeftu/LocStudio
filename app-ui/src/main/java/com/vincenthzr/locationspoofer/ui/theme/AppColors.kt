package com.vincenthzr.locationspoofer.ui.theme

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color

// 基础主色调与中性色（Atlas · A 地图工作台：墨蓝底色 + 亮青强调）
// 深色调色板：近似 index.html 的 --ink-0 ~ --ink-3 / --text / --muted
val DarkBg = Color(0xFF050C11)
val SurfaceDark = Color(0xFF07131B)
val SurfaceCardDark = Color(0xFF0B1922)
val SurfaceVariantDark = Color(0xFF102530)
val DividerColorDark = Color(0xFF1B3441)
val TextPrimaryDark = Color(0xFFE7F3F6)
val TextSecondaryDark = Color(0xFF8CA6B0)

// 浅色调色板：同一墨蓝-青体系在纸白底上的对应值
val LightBg = Color(0xFFF1F7F9)
val SurfaceLight = Color(0xFFFFFFFF)
val SurfaceCardLight = Color(0xFFFFFFFF)
val SurfaceCardCustomLight = Color(0xFFE9F2F5)
val SurfaceVariantLight = Color(0xFFDFECF0)
val DividerColorLight = Color(0xFFC7DCE2)
val TextPrimaryLight = Color(0xFF0A1B23)
val TextSecondaryLight = Color(0xFF4C6873)

// 强调品牌色：Atlas 亮青（深色）/ 深青（浅色），保留 AccentBlue 名称供既有页签复用
val AtlasCyan = Color(0xFF63E6FF)
val AtlasCyanDeep = Color(0xFF38B9D4)
val AtlasCyanLight = Color(0xFF0B6F84)
val AccentBlue = AtlasCyanDeep
val AccentBlueContainerLight = Color(0xFFD3F2F8)
val AccentBlueContainerDark = Color(0xFF0B3540)
val AccentGreen = Color(0xFF2EA043)
val AccentOrange = Color(0xFFF0B269)
val ErrorRed = Color(0xFFFF6B6B)
val ErrorRedLight = Color(0xFFCF222E)
val ErrorContainerLight = Color(0xFFFFE9E7)
val ErrorContainerDark = Color(0xFF3B1A1C)

// 全局配色方案
val AppColorSchemeLight = lightColorScheme(
    primary = AtlasCyanLight,
    onPrimary = Color.White,
    primaryContainer = AccentBlueContainerLight,
    onPrimaryContainer = Color(0xFF053B47),
    inversePrimary = AtlasCyan,

    secondary = AccentGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6F6EC),
    onSecondaryContainer = Color(0xFF0E6221),

    tertiary = AccentOrange,
    onTertiary = Color(0xFF1A1206),
    tertiaryContainer = Color(0xFFFFF1DE),
    onTertiaryContainer = Color(0xFF5C3A0E),

    background = LightBg,
    onBackground = TextPrimaryLight,

    surface = SurfaceCardLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = TextSecondaryLight,
    surfaceTint = AtlasCyanLight,
    inverseSurface = Color(0xFF0A1B23),
    inverseOnSurface = Color(0xFFF1F7F9),

    error = ErrorRedLight,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = Color(0xFF82071E),

    outline = DividerColorLight,
    outlineVariant = Color(0xFFDCEAEF),
    scrim = Color(0x99000000)
)

val AppColorSchemeDark = darkColorScheme(
    primary = AtlasCyan,
    onPrimary = Color(0xFF04161D),
    primaryContainer = AccentBlueContainerDark,
    onPrimaryContainer = Color(0xFFBDF3FF),
    inversePrimary = AtlasCyanLight,

    secondary = AccentGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF163E21),
    onSecondaryContainer = Color(0xFF9AE6B4),

    tertiary = AccentOrange,
    onTertiary = Color(0xFF241503),
    tertiaryContainer = Color(0xFF3D2A12),
    onTertiaryContainer = Color(0xFFFFDF9E),

    background = DarkBg,
    onBackground = TextPrimaryDark,

    surface = SurfaceCardDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = TextSecondaryDark,
    surfaceTint = AtlasCyan,
    inverseSurface = Color(0xFFE7F3F6),
    inverseOnSurface = Color(0xFF050C11),

    error = ErrorRed,
    onError = Color(0xFF2B0A0C),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFD1D0),

    outline = DividerColorDark,
    outlineVariant = Color(0xFF102530),
    scrim = Color(0xCC000000)
)

object AppColors {
    fun textSecondary(isDark: Boolean) = if (isDark) TextSecondaryDark else TextSecondaryLight
    fun surface(isDark: Boolean) = if (isDark) SurfaceDark else SurfaceLight
    fun cardBackground(isDark: Boolean) = if (isDark) SurfaceCardDark else SurfaceCardCustomLight
    fun topBarBackground(isDark: Boolean) = if (isDark) SurfaceDark else SurfaceCardCustomLight
    fun background(isDark: Boolean) = if (isDark) DarkBg else LightBg

    /** Atlas 主强调色：深色用亮青，浅色用深青，保证两种系统主题下都可读。 */
    fun accent(isDark: Boolean) = if (isDark) AtlasCyan else AtlasCyanLight

    /** Atlas 强调色的低透明度容器，用于图标底、状态 chip。 */
    fun accentContainer(isDark: Boolean) =
        if (isDark) AtlasCyan.copy(alpha = 0.12f) else AtlasCyanLight.copy(alpha = 0.10f)

    /** 卡片浮起色，比背景亮一阶。 */
    fun elevated(isDark: Boolean) = if (isDark) SurfaceVariantDark else SurfaceLight

    /** 1dp 描边 / 分隔线。 */
    fun line(isDark: Boolean) = if (isDark) DividerColorDark else DividerColorLight

    /** 地图上叠加的悬浮层底色（半透明，避免遮死地图）。 */
    fun overlay(isDark: Boolean) =
        if (isDark) Color(0xFF07131B).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.94f)
}

/**
 * 彻底取消点击水波纹/高亮特效的全局 Modifier 扩展
 */
fun Modifier.noRippleClickable(onClick: () -> Unit): Modifier = composed {
    clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = onClick
    )
}


