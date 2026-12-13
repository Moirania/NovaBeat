package com.novabeat.music.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 15 个基线排版角色。数值取自 M3 Expressive TypeScaleTokens (v0_103)：
 * 57/45/36 · 32/28/24 · 22/16/14 · 16/14/12 · 14/12/11 sp。
 * 15 个 *Emphasized 槽位留给官方默认（Medium / Bold），在首页 Hero 与播放器标题上按需取用，
 * 不在此硬编码，避免与上游 token 漂移。
 */
val AppTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 57.sp, lineHeight = 64.sp, letterSpacing = (-0.2).sp),
    displayMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 45.sp, lineHeight = 52.sp, letterSpacing = 0.sp),
    displaySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 36.sp, lineHeight = 44.sp, letterSpacing = 0.sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 32.sp, lineHeight = 40.sp, letterSpacing = 0.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 28.sp, lineHeight = 36.sp, letterSpacing = 0.sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 24.sp, lineHeight = 32.sp, letterSpacing = 0.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = 0.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.2.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.5.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.2.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.5.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.5.sp),
)

/**
 * 全局字体：把自定义 family 覆盖到 15 个基线字阶与 15 个 *Emphasized 字阶，
 * 字号 / 字重 / 行高 / 字距一律沿用 [AppTypography]，不改动 M3E 字阶数值。
 */
fun typographyWith(family: FontFamily?): Typography {
    if (family == null) return AppTypography
    fun TextStyle.with() = copy(fontFamily = family)
    return AppTypography.copy(
        displayLarge = AppTypography.displayLarge.with(),
        displayMedium = AppTypography.displayMedium.with(),
        displaySmall = AppTypography.displaySmall.with(),
        headlineLarge = AppTypography.headlineLarge.with(),
        headlineMedium = AppTypography.headlineMedium.with(),
        headlineSmall = AppTypography.headlineSmall.with(),
        titleLarge = AppTypography.titleLarge.with(),
        titleMedium = AppTypography.titleMedium.with(),
        titleSmall = AppTypography.titleSmall.with(),
        bodyLarge = AppTypography.bodyLarge.with(),
        bodyMedium = AppTypography.bodyMedium.with(),
        bodySmall = AppTypography.bodySmall.with(),
        labelLarge = AppTypography.labelLarge.with(),
        labelMedium = AppTypography.labelMedium.with(),
        labelSmall = AppTypography.labelSmall.with(),
        displayLargeEmphasized = AppTypography.displayLargeEmphasized.with(),
        displayMediumEmphasized = AppTypography.displayMediumEmphasized.with(),
        displaySmallEmphasized = AppTypography.displaySmallEmphasized.with(),
        headlineLargeEmphasized = AppTypography.headlineLargeEmphasized.with(),
        headlineMediumEmphasized = AppTypography.headlineMediumEmphasized.with(),
        headlineSmallEmphasized = AppTypography.headlineSmallEmphasized.with(),
        titleLargeEmphasized = AppTypography.titleLargeEmphasized.with(),
        titleMediumEmphasized = AppTypography.titleMediumEmphasized.with(),
        titleSmallEmphasized = AppTypography.titleSmallEmphasized.with(),
        bodyLargeEmphasized = AppTypography.bodyLargeEmphasized.with(),
        bodyMediumEmphasized = AppTypography.bodyMediumEmphasized.with(),
        bodySmallEmphasized = AppTypography.bodySmallEmphasized.with(),
        labelLargeEmphasized = AppTypography.labelLargeEmphasized.with(),
        labelMediumEmphasized = AppTypography.labelMediumEmphasized.with(),
        labelSmallEmphasized = AppTypography.labelSmallEmphasized.with(),
    )
}
