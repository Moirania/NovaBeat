package com.novabeat.music.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import com.novabeat.music.core.model.ThemeMode
import com.novabeat.music.core.model.ThemePreset
import com.novabeat.music.data.settings.FontManager

/** 把 #RRGGBB 或 RRGGBB 解析为种子色，非法输入返回 null。 */
private fun parseSeed(text: String): Color? {
    val t = text.trim().removePrefix("#")
    if (t.length != 6 && t.length != 8) return null
    return runCatching {
        val v = t.toLong(16)
        if (t.length == 6) Color((0xFF000000L or v).toInt()) else Color(v.toInt())
    }.getOrNull()
}

private fun rgbToHsl(c: Color): Triple<Float, Float, Float> {
    val r = c.red; val g = c.green; val b = c.blue
    val max = maxOf(r, g, b); val min = minOf(r, g, b)
    val l = (max + min) / 2f
    if (max == min) return Triple(0f, 0f, l)
    val d = max - min
    val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
    val h = when (max) {
        r -> ((g - b) / d + (if (g < b) 6f else 0f))
        g -> ((b - r) / d + 2f)
        else -> ((r - g) / d + 4f)
    } * 60f
    return Triple((h + 360f) % 360f, s, l)
}

private fun hsl(h: Float, s: Float, l: Float) = Color.hsl((h + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))

/**
 * 由单个种子色派生一套成对语义角色。自定义主题是产品侧的色彩推导，
 * 不是官方 HCT 生成器；M3E 契约要求屏幕只引用角色，不写死色值，这里满足。
 */
private fun schemeFromSeed(seed: Color, dark: Boolean, pureBlack: Boolean): ColorScheme {
    val (h, s, l) = rgbToHsl(seed)
    val base = l.coerceIn(0.35f, 0.62f)
    val primary = if (dark) hsl(h, s * 0.55f, 0.80f) else hsl(h, s, base)
    val onPrimary = if (dark) hsl(h, 0.35f, 0.16f) else Color.White
    val primaryContainer = if (dark) hsl(h, 0.35f, 0.28f) else hsl(h, 0.45f, 0.90f)
    val onPrimaryContainer = if (dark) hsl(h, 0.45f, 0.92f) else hsl(h, 0.50f, 0.18f)
    val secondary = hsl(h + 25f, s * 0.42f, if (dark) 0.78f else 0.38f)
    val onSecondary = if (dark) hsl(h, 0.22f, 0.14f) else Color.White
    val secondaryContainer = if (dark) hsl(h + 25f, 0.22f, 0.26f) else hsl(h + 25f, 0.28f, 0.91f)
    val onSecondaryContainer = if (dark) hsl(h, 0.20f, 0.92f) else hsl(h, 0.30f, 0.20f)
    val tertiary = hsl(h + 70f, 0.32f, if (dark) 0.78f else 0.40f)
    val onTertiary = if (dark) hsl(h, 0.22f, 0.14f) else Color.White
    val tertiaryContainer = if (dark) hsl(h + 70f, 0.24f, 0.27f) else hsl(h + 70f, 0.34f, 0.91f)
    val onTertiaryContainer = if (dark) hsl(h, 0.20f, 0.92f) else hsl(h + 70f, 0.32f, 0.20f)
    val bgL = if (dark) if (pureBlack) 0f else 0.065f else 0.985f
    val background = if (pureBlack && dark) Color.Black else hsl(h, if (dark) 0.10f else 0.06f, bgL)
    val onBackground = if (dark) hsl(h, 0.08f, 0.90f) else hsl(h, 0.12f, 0.14f)
    val surface = background
    val onSurface = onBackground
    val surfaceContainer = if (pureBlack && dark) Color(0xFF101010) else hsl(h, if (dark) 0.09f else 0.07f, if (dark) 0.12f else 0.95f)
    val surfaceContainerHigh = if (pureBlack && dark) Color(0xFF181818) else hsl(h, if (dark) 0.09f else 0.07f, if (dark) 0.16f else 0.92f)
    val surfaceContainerHighest = if (pureBlack && dark) Color(0xFF202020) else hsl(h, if (dark) 0.08f else 0.07f, if (dark) 0.20f else 0.89f)
    val surfaceVariant = hsl(h, 0.14f, if (dark) 0.24f else 0.90f)
    val onSurfaceVariant = hsl(h, 0.10f, if (dark) 0.78f else 0.34f)
    val outline = hsl(h, 0.10f, if (dark) 0.62f else 0.50f)
    val outlineVariant = hsl(h, 0.10f, if (dark) 0.32f else 0.80f)
    val error = if (dark) Color(0xFFF2B8B5) else Color(0xFFB3261E)
    val onError = if (dark) Color(0xFF601410) else Color.White
    val errorContainer = if (dark) Color(0xFF8C1D18) else Color(0xFFF9DEDC)
    val onErrorContainer = if (dark) Color(0xFFF9DEDC) else Color(0xFF410E0B)

    val common = { b: ColorScheme -> b }
    return if (dark) darkColorScheme(
        primary = primary, onPrimary = onPrimary, primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer, secondary = secondary, onSecondary = onSecondary,
        secondaryContainer = secondaryContainer, onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary, onTertiary = onTertiary, tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer, background = background, onBackground = onBackground,
        surface = surface, onSurface = onSurface, surfaceVariant = surfaceVariant, onSurfaceVariant = onSurfaceVariant,
        surfaceContainer = surfaceContainer, surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest, outline = outline, outlineVariant = outlineVariant,
        error = error, onError = onError, errorContainer = errorContainer, onErrorContainer = onErrorContainer,
        surfaceTint = primary, inversePrimary = hsl(h, s, 0.42f),
        scrim = Color.Black,
    ).let(common) else lightColorScheme(
        primary = primary, onPrimary = onPrimary, primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer, secondary = secondary, onSecondary = onSecondary,
        secondaryContainer = secondaryContainer, onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary, onTertiary = onTertiary, tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer, background = background, onBackground = onBackground,
        surface = surface, onSurface = onSurface, surfaceVariant = surfaceVariant, onSurfaceVariant = onSurfaceVariant,
        surfaceContainer = surfaceContainer, surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest, outline = outline, outlineVariant = outlineVariant,
        error = error, onError = onError, errorContainer = errorContainer, onErrorContainer = onErrorContainer,
        surfaceTint = primary, inversePrimary = hsl(h, s * 0.6f, 0.82f),
        scrim = Color.Black,
    ).let(common)
}

/**
 * Material 3 Expressive 主题入口。
 * 切换明暗 / 换预设 / 改自定义种子色 / 纯黑 / Monet 时，主要语义角色统一按
 * slow effects 弹簧插值（阻尼 1.0，不过冲）；减弱动态效果时退化为即时切换。
 */
@Composable
fun NovaBeatTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    themePreset: ThemePreset = ThemePreset.VIOLET,
    customSeed: String = "",
    pureBlack: Boolean = false,
    reduceMotion: Boolean = false,
    fontPath: String = "",
    fontScope: String = "GLOBAL",
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    // 字族优先序：自定义字体（GLOBAL 范围）> 随包内置 HarmonyOS Sans SC > 系统默认。
    // 30 个排版角色（15 baseline + 15 emphasized）只换 fontFamily，字号/字重/行高/字距不动 M3E 字阶。
    val typography = remember(fontPath, fontScope) {
        val custom = FontManager.typeface(fontPath)?.let { runCatching { FontFamily(it) }.getOrNull() }
        val base = FontManager.defaultFontFamily(context)
        typographyWith(if (fontScope == "LYRIC") base else custom ?: base)
    }
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val target = remember(themeMode, dynamicColor, themePreset, customSeed, pureBlack, darkTheme) {
        val seed = parseSeed(customSeed) ?: parseSeed(themePreset.seedHex) ?: Color(0xFF6750A4)
        if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val dyn = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (pureBlack && darkTheme) dyn.copy(background = Color.Black, surface = Color.Black) else dyn
        } else schemeFromSeed(seed, darkTheme, pureBlack)
    }

    // 用户设置 + 系统「移除动画」+ 低内存设备统一降级（手册 6.7 / 10.6）。
    val level = rememberMotionLevel(reduceMotion)
    // 整屏变色属大面积效果：用手册 7.1 的 slow effects（damping 1.0 / stiffness 800），
    // 颜色与透明度永不过冲；减弱动效时 snap()。
    val spec: androidx.compose.animation.core.AnimationSpec<Color> =
        if (level == MotionLevel.REDUCED) snap<Color>()
        else spring<Color>(dampingRatio = 1f, stiffness = 800f)
    val primary by animateColorAsState(target.primary, spec, label = "primary")
    val onPrimary by animateColorAsState(target.onPrimary, spec, label = "onPrimary")
    val primaryContainer by animateColorAsState(target.primaryContainer, spec, label = "primaryContainer")
    val onPrimaryContainer by animateColorAsState(target.onPrimaryContainer, spec, label = "onPrimaryContainer")
    val secondary by animateColorAsState(target.secondary, spec, label = "secondary")
    val onSecondary by animateColorAsState(target.onSecondary, spec, label = "onSecondary")
    val secondaryContainer by animateColorAsState(target.secondaryContainer, spec, label = "secondaryContainer")
    val onSecondaryContainer by animateColorAsState(target.onSecondaryContainer, spec, label = "onSecondaryContainer")
    val tertiary by animateColorAsState(target.tertiary, spec, label = "tertiary")
    val onTertiary by animateColorAsState(target.onTertiary, spec, label = "onTertiary")
    val tertiaryContainer by animateColorAsState(target.tertiaryContainer, spec, label = "tertiaryContainer")
    val onTertiaryContainer by animateColorAsState(target.onTertiaryContainer, spec, label = "onTertiaryContainer")
    val background by animateColorAsState(target.background, spec, label = "background")
    val onBackground by animateColorAsState(target.onBackground, spec, label = "onBackground")
    val surface by animateColorAsState(target.surface, spec, label = "surface")
    val onSurface by animateColorAsState(target.onSurface, spec, label = "onSurface")
    val surfaceVariant by animateColorAsState(target.surfaceVariant, spec, label = "surfaceVariant")
    val onSurfaceVariant by animateColorAsState(target.onSurfaceVariant, spec, label = "onSurfaceVariant")
    val surfaceContainer by animateColorAsState(target.surfaceContainer, spec, label = "surfaceContainer")
    val surfaceContainerHigh by animateColorAsState(target.surfaceContainerHigh, spec, label = "surfaceContainerHigh")
    val surfaceContainerHighest by animateColorAsState(target.surfaceContainerHighest, spec, label = "surfaceContainerHighest")
    val outline by animateColorAsState(target.outline, spec, label = "outline")
    val outlineVariant by animateColorAsState(target.outlineVariant, spec, label = "outlineVariant")
    val error by animateColorAsState(target.error, spec, label = "error")
    val onError by animateColorAsState(target.onError, spec, label = "onError")
    val errorContainer by animateColorAsState(target.errorContainer, spec, label = "errorContainer")
    val onErrorContainer by animateColorAsState(target.onErrorContainer, spec, label = "onErrorContainer")
    val surfaceTint by animateColorAsState(target.surfaceTint, spec, label = "surfaceTint")
    val inversePrimary by animateColorAsState(target.inversePrimary, spec, label = "inversePrimary")
    val scrim by animateColorAsState(target.scrim, spec, label = "scrim")

    // 明暗 / 预设 / 自定义种子色 / 纯黑 / Monet 切换时，主要语义角色一起插值，
    // 不再出现「少数角色渐变、其余瞬间跳变」的割裂感。
    val scheme = target.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        onTertiary = onTertiary,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        outline = outline,
        outlineVariant = outlineVariant,
        error = error,
        onError = onError,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
        surfaceTint = surfaceTint,
        inversePrimary = inversePrimary,
        scrim = scrim,
    )

    // 官方 MotionScheme 保留 expressive；降级由 LocalMotionLevel 让每个组件
    // 把 spec 换成 snap()，不替换成未经核验的主题 API。
    CompositionLocalProvider(LocalMotionLevel provides level) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            typography = typography,
            shapes = AppShapes,
            content = content,
        )
    }
}
