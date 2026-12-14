package com.novabeat.music.ui.theme

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontFamily
import com.novabeat.music.core.model.ThemeMode
import com.novabeat.music.core.model.ThemePreset
import com.novabeat.music.data.settings.FontManager
import kotlin.math.sqrt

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
 * 主题圆形揭示的触发口：设置页按下主题按钮时，把真实触点在根布局坐标系里的位置传进来。
 * 默认空实现，未接入口的界面走简单回退过渡。
 */
val LocalThemeReveal = staticCompositionLocalOf<(Offset) -> Unit> { { } }

/** 圆形揭示期间上层是新主题预览层；一次性副作用（权限、Snackbar、返回键）应跳过。 */
val LocalThemeRevealPreview = staticCompositionLocalOf { false }

/** 触点到视口四角的最远距离，保证展开的圆完全盖满屏幕。 */
private fun farthestCornerRadius(c: Offset, s: Size): Float {
    fun d(x: Float, y: Float) = sqrt(x * x + y * y)
    return maxOf(
        d(c.x, c.y), d(c.x, s.height - c.y),
        d(s.width - c.x, c.y), d(s.width - c.x, s.height - c.y),
    )
}

/** 一层完整主题：30 个角色 + 官方 MotionScheme；两层只在揭示的短暂时窗内并存。 */
@Composable
private fun ThemeLayer(
    scheme: ColorScheme,
    typography: Typography,
    shapes: Shapes,
    level: MotionLevel,
    preview: Boolean,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalMotionLevel provides level,
        LocalThemeRevealPreview provides preview,
    ) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            typography = typography,
            shapes = shapes,
            content = content,
        )
    }
}

/**
 * 圆形遮罩：半径 = 触点到最远视口角的距离 × 单一进度。
 * Shape 实例固定、进度在 createOutline 里以 snapshot state 读取，因此每帧只重绘不重组。
 */
private class RevealCircleShape(
    private val center: Offset,
    private val fraction: State<Float>,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(Path().apply { addOval(Rect(center, farthestCornerRadius(center, size) * fraction.value)) })
}

/**
 * 圆形揭示容器：下层旧主题、上层新主题，两层同尺寸同位置，不缩放页面内容；
 * 只对上层做圆形遮罩裁切。颜色与透明度不参与过冲；进度由官方 fastSpatialSpec 驱动。
 */
@Composable
private fun RadialThemeSurface(
    baseScheme: ColorScheme,
    revealScheme: ColorScheme,
    center: Offset?,
    revealProgress: Animatable<Float, *>,
    typography: Typography,
    shapes: Shapes,
    level: MotionLevel,
    content: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        ThemeLayer(baseScheme, typography, shapes, level, preview = false, content = content)
        if (center != null && revealProgress.value < 1f) {
            Box(Modifier.fillMaxSize().clip(RevealCircleShape(center, revealProgress))) {
                ThemeLayer(revealScheme, typography, shapes, level, preview = true, content = content)
            }
        }
    }
}

/** 一次颜色过渡的起点与终点色板。 */
private data class SchemePair(val from: ColorScheme, val to: ColorScheme)

/** 30 个主要语义角色用同一个进度做线性插值：每帧只算一次，角色之间严格同步。 */
private fun lerpColorScheme(from: ColorScheme, to: ColorScheme, f: Float): ColorScheme = to.copy(
    primary = lerp(from.primary, to.primary, f),
    onPrimary = lerp(from.onPrimary, to.onPrimary, f),
    primaryContainer = lerp(from.primaryContainer, to.primaryContainer, f),
    onPrimaryContainer = lerp(from.onPrimaryContainer, to.onPrimaryContainer, f),
    secondary = lerp(from.secondary, to.secondary, f),
    onSecondary = lerp(from.onSecondary, to.onSecondary, f),
    secondaryContainer = lerp(from.secondaryContainer, to.secondaryContainer, f),
    onSecondaryContainer = lerp(from.onSecondaryContainer, to.onSecondaryContainer, f),
    tertiary = lerp(from.tertiary, to.tertiary, f),
    onTertiary = lerp(from.onTertiary, to.onTertiary, f),
    tertiaryContainer = lerp(from.tertiaryContainer, to.tertiaryContainer, f),
    onTertiaryContainer = lerp(from.onTertiaryContainer, to.onTertiaryContainer, f),
    background = lerp(from.background, to.background, f),
    onBackground = lerp(from.onBackground, to.onBackground, f),
    surface = lerp(from.surface, to.surface, f),
    onSurface = lerp(from.onSurface, to.onSurface, f),
    surfaceVariant = lerp(from.surfaceVariant, to.surfaceVariant, f),
    onSurfaceVariant = lerp(from.onSurfaceVariant, to.onSurfaceVariant, f),
    surfaceContainer = lerp(from.surfaceContainer, to.surfaceContainer, f),
    surfaceContainerHigh = lerp(from.surfaceContainerHigh, to.surfaceContainerHigh, f),
    surfaceContainerHighest = lerp(from.surfaceContainerHighest, to.surfaceContainerHighest, f),
    outline = lerp(from.outline, to.outline, f),
    outlineVariant = lerp(from.outlineVariant, to.outlineVariant, f),
    error = lerp(from.error, to.error, f),
    onError = lerp(from.onError, to.onError, f),
    errorContainer = lerp(from.errorContainer, to.errorContainer, f),
    onErrorContainer = lerp(from.onErrorContainer, to.onErrorContainer, f),
    surfaceTint = lerp(from.surfaceTint, to.surfaceTint, f),
    inversePrimary = lerp(from.inversePrimary, to.inversePrimary, f),
    scrim = lerp(from.scrim, to.scrim, f),
)

/**
 * Material 3 Expressive 主题入口。
 * 点击主题按钮时按真实触点做圆形揭示（新旧两套色板同尺寸叠放，只裁上层）；
 * 拿不到触点、系统切换深色、减弱动效或低内存设备回退到 30 角色单进度插值（220ms tween）。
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
    val revealSpec = motionSpatial<Float>()          // 空间属性：官方 fastSpatialSpec
    val fallbackSpec = tween<Float>(220, easing = FastOutSlowInEasing)

    // fallback 通道：30 个角色由单一进度同步插值（无过冲），只在没有圆形揭示时使用。
    var pair by remember { mutableStateOf(SchemePair(target, target)) }
    val progress = remember { Animatable(1f) }
    val displayed: ColorScheme = if (progress.value >= 1f) pair.to
        else lerpColorScheme(pair.from, pair.to, progress.value)

    // 圆形揭示通道：触点由设置页在按下按钮的同一帧写入，target 随后变化触发下方 effect。
    var revealCenter by remember { mutableStateOf<Offset?>(null) }
    var revealBase by remember { mutableStateOf<ColorScheme?>(null) }
    val revealProgress = remember { Animatable(1f) }
    val trigger: (Offset) -> Unit = remember { { revealCenter = it } }

    LaunchedEffect(target) {
        val center = revealCenter
        if (center != null && level != MotionLevel.REDUCED) {
            // 冻结下层为当前显示色板，上层直接是目标色板，不再对颜色做插值。
            revealBase = displayed
            revealProgress.snapTo(0f)
            revealProgress.animateTo(1f, revealSpec)
            pair = SchemePair(target, target)
            progress.snapTo(1f)
            revealCenter = null
            revealBase = null
        } else {
            // simple fallback：系统深色切换、未接触点的入口、减弱动效、低内存设备。
            val cur = displayed
            if (level == MotionLevel.REDUCED) {
                pair = SchemePair(target, target)
                progress.snapTo(1f)
            } else {
                pair = SchemePair(cur, target)
                progress.snapTo(0f)
                progress.animateTo(1f, fallbackSpec)
            }
            revealCenter = null
            revealBase = null
        }
    }

    val base = revealBase ?: displayed
    val showingReveal = revealCenter != null && revealBase != null && revealProgress.value < 1f

    // 触发口放在两层之外，设置页读到的始终是同一个回调。
    CompositionLocalProvider(LocalThemeReveal provides trigger) {
        if (showingReveal) {
            RadialThemeSurface(
                baseScheme = base,
                revealScheme = target,
                center = revealCenter,
                revealProgress = revealProgress,
                typography = typography,
                shapes = AppShapes,
                level = level,
                content = content,
            )
        } else {
            ThemeLayer(
                scheme = displayed,
                typography = typography,
                shapes = AppShapes,
                level = level,
                preview = false,
                content = content,
            )
        }
    }
}
