package com.novabeat.music.ui.compose.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色")
}

/** 8 套配色，seed 色驱动整套 M3 语义角色 */
enum class ColorPreset(val label: String, val seed: Color) {
    DYNAMIC("动态取色", Color(0xFF006C4C)),
    GREEN("青绿", Color(0xFF006C4C)),
    BLUE("海蓝", Color(0xFF00639B)),
    PURPLE("紫罗兰", Color(0xFF6750A4)),
    ROSE("玫瑰", Color(0xFF9C4146)),
    AMBER("琥珀", Color(0xFF8B5000)),
    CYAN("湖蓝", Color(0xFF00696F)),
    INDIGO("靛青", Color(0xFF3F51B5)),
    CUSTOM("自定义", Color(0xFF006C4C))
}

/** HSL → ARGB，纯 Kotlin 实现，不依赖可能随版本变化的 Color.hsl 扩展 */
private fun hslColor(hue: Float, saturation: Float, lightness: Float): Color {
    val h = (hue % 360f + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val l = lightness.coerceIn(0f, 1f)
    val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
    val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val (r, g, b) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        AndroidColor.rgb(
            ((r + m) * 255).toInt().coerceIn(0, 255),
            ((g + m) * 255).toInt().coerceIn(0, 255),
            ((b + m) * 255).toInt().coerceIn(0, 255)
        )
    )
}

/** 由 seed 生成一套近似 M3 tonal palette 的语义色 */
private class SeedPalette(seed: Color) {
    val hue: Float
    private val sat: Float

    init {
        val hsv = FloatArray(3)
        AndroidColor.RGBToHSV(
            (seed.red * 255).toInt(), (seed.green * 255).toInt(), (seed.blue * 255).toInt(), hsv
        )
        hue = hsv[0]
        sat = (hsv[1] * 0.78f).coerceIn(0.20f, 0.70f)
    }

    fun tone(t: Float, hueShift: Float = 0f, saturation: Float = sat): Color =
        hslColor(hue + hueShift, saturation, (t / 100f).coerceIn(0f, 1f))

    fun neutral(t: Float): Color = hslColor(hue, 0.05f, (t / 100f).coerceIn(0f, 1f))
}

private fun schemeFor(seed: Color, dark: Boolean, pureBlack: Boolean) = with(SeedPalette(seed)) {
    val p = if (dark) 80f else 40f
    val onP = if (dark) 20f else 100f
    val pc = if (dark) 30f else 90f
    val onPc = if (dark) 90f else 10f
    val sHue = 38f
    val tHue = -52f
    val surfaceTone = if (dark) (if (pureBlack) 0f else 6f) else 98f
    val lowest = if (dark) (if (pureBlack) 0f else 4f) else 100f

    val colors = lightColorScheme(
        primary = tone(p),
        onPrimary = tone(onP),
        primaryContainer = tone(pc),
        onPrimaryContainer = tone(onPc),
        secondary = tone(p, sHue),
        onSecondary = tone(onP, sHue),
        secondaryContainer = tone(pc, sHue),
        onSecondaryContainer = tone(onPc, sHue),
        tertiary = tone(p, tHue),
        onTertiary = tone(onP, tHue),
        tertiaryContainer = tone(pc, tHue),
        onTertiaryContainer = tone(onPc, tHue),
        error = if (dark) Color(0xFFFFB4AB) else Color(0xFFB3261E),
        onError = if (dark) Color(0xFF690005) else Color.White,
        errorContainer = if (dark) Color(0xFF93000A) else Color(0xFFF9DEDC),
        onErrorContainer = if (dark) Color(0xFFFFDAD6) else Color(0xFF410E0B),
        background = neutral(surfaceTone),
        onBackground = neutral(if (dark) 90f else 10f),
        surface = neutral(surfaceTone),
        onSurface = neutral(if (dark) 90f else 10f),
        surfaceVariant = neutral(if (dark) 25f else 90f),
        onSurfaceVariant = neutral(if (dark) 80f else 30f),
        outline = neutral(if (dark) 60f else 50f),
        outlineVariant = neutral(if (dark) 30f else 80f),
        surfaceDim = neutral(if (dark) 6f else 87f),
        surfaceBright = neutral(if (dark) 24f else 98f),
        surfaceContainerLowest = neutral(lowest),
        surfaceContainerLow = neutral(if (dark) 10f else 96f),
        surfaceContainer = neutral(if (dark) 12f else 94f),
        surfaceContainerHigh = neutral(if (dark) 17f else 92f),
        surfaceContainerHighest = neutral(if (dark) 22f else 90f),
        inverseSurface = neutral(if (dark) 90f else 20f),
        inverseOnSurface = neutral(if (dark) 20f else 95f),
        inversePrimary = tone(if (dark) 40f else 80f),
        scrim = Color.Black
    )
    // darkColorScheme 只用于补齐默认项；上面已显式给出全部主要角色
    if (dark) darkColorScheme(
        primary = colors.primary, onPrimary = colors.onPrimary,
        primaryContainer = colors.primaryContainer, onPrimaryContainer = colors.onPrimaryContainer,
        secondary = colors.secondary, onSecondary = colors.onSecondary,
        secondaryContainer = colors.secondaryContainer, onSecondaryContainer = colors.onSecondaryContainer,
        tertiary = colors.tertiary, onTertiary = colors.onTertiary,
        tertiaryContainer = colors.tertiaryContainer, onTertiaryContainer = colors.onTertiaryContainer,
        error = colors.error, onError = colors.onError,
        errorContainer = colors.errorContainer, onErrorContainer = colors.onErrorContainer,
        background = colors.background, onBackground = colors.onBackground,
        surface = colors.surface, onSurface = colors.onSurface,
        surfaceVariant = colors.surfaceVariant, onSurfaceVariant = colors.onSurfaceVariant,
        outline = colors.outline, outlineVariant = colors.outlineVariant,
        surfaceDim = colors.surfaceDim, surfaceBright = colors.surfaceBright,
        surfaceContainerLowest = colors.surfaceContainerLowest,
        surfaceContainerLow = colors.surfaceContainerLow,
        surfaceContainer = colors.surfaceContainer,
        surfaceContainerHigh = colors.surfaceContainerHigh,
        surfaceContainerHighest = colors.surfaceContainerHighest,
        inverseSurface = colors.inverseSurface, inverseOnSurface = colors.inverseOnSurface,
        inversePrimary = colors.inversePrimary, scrim = colors.scrim
    ) else colors
}

@Composable
private fun themeColor(target: Color): Color =
    animateColorAsState(target, tween(420), label = "themeColor").value

/** 明暗 / 配色切换时，对每个语义角色做颜色插值，整棵树平滑过渡不闪屏 */
@Composable
private fun animatedColorScheme(target: ColorScheme): ColorScheme {
    return target.copy(
        primary = themeColor(target.primary),
        onPrimary = themeColor(target.onPrimary),
        primaryContainer = themeColor(target.primaryContainer),
        onPrimaryContainer = themeColor(target.onPrimaryContainer),
        secondary = themeColor(target.secondary),
        onSecondary = themeColor(target.onSecondary),
        secondaryContainer = themeColor(target.secondaryContainer),
        onSecondaryContainer = themeColor(target.onSecondaryContainer),
        tertiary = themeColor(target.tertiary),
        onTertiary = themeColor(target.onTertiary),
        tertiaryContainer = themeColor(target.tertiaryContainer),
        onTertiaryContainer = themeColor(target.onTertiaryContainer),
        background = themeColor(target.background),
        onBackground = themeColor(target.onBackground),
        surface = themeColor(target.surface),
        onSurface = themeColor(target.onSurface),
        surfaceVariant = themeColor(target.surfaceVariant),
        onSurfaceVariant = themeColor(target.onSurfaceVariant),
        outline = themeColor(target.outline),
        outlineVariant = themeColor(target.outlineVariant),
        surfaceDim = themeColor(target.surfaceDim),
        surfaceBright = themeColor(target.surfaceBright),
        surfaceContainerLowest = themeColor(target.surfaceContainerLowest),
        surfaceContainerLow = themeColor(target.surfaceContainerLow),
        surfaceContainer = themeColor(target.surfaceContainer),
        surfaceContainerHigh = themeColor(target.surfaceContainerHigh),
        surfaceContainerHighest = themeColor(target.surfaceContainerHighest),
        inverseSurface = themeColor(target.inverseSurface),
        inverseOnSurface = themeColor(target.inverseOnSurface),
        inversePrimary = themeColor(target.inversePrimary),
        error = themeColor(target.error),
        onError = themeColor(target.onError),
        errorContainer = themeColor(target.errorContainer),
        onErrorContainer = themeColor(target.onErrorContainer)
    )
}

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx != null) {
        if (ctx is Activity) return ctx
        ctx = (ctx as? ContextWrapper)?.baseContext
    }
    return null
}

@Composable
fun NovaBeatTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    preset: ColorPreset = ColorPreset.DYNAMIC,
    pureBlack: Boolean = false,
    dynamicColor: Boolean = true,
    customSeed: Color? = null,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val view = LocalView.current

    // 状态栏 / 导航栏彻底透明，去掉 M3 XML 主题带来的紫色条；
    // 图标颜色随明暗自动反转
    LaunchedEffect(darkTheme) {
        val window = context.findActivity()?.window ?: return@LaunchedEffect
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.Transparent.toArgb()
        window.navigationBarColor = Color.Transparent.toArgb()
        WindowInsetsControllerCompat(window, view).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val useDynamic = dynamicColor && preset == ColorPreset.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val scheme = when {
        useDynamic -> {
            val base = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (darkTheme && pureBlack) base.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(0xFF0A0A0A),
                surfaceContainer = Color(0xFF101010),
                surfaceContainerHigh = Color(0xFF161616),
                surfaceContainerHighest = Color(0xFF1C1C1C)
            ) else base
        }
        else -> schemeFor(
            if (preset == ColorPreset.CUSTOM) customSeed ?: ColorPreset.CUSTOM.seed else preset.seed,
            darkTheme, pureBlack
        )
    }

    MaterialTheme(
        colorScheme = animatedColorScheme(scheme),
        shapes = AppShapes,
        typography = AppTypography,
        content = content
    )
}
