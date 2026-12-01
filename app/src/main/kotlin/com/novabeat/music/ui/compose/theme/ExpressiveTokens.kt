/*
 * NovaBeat 26.6.0 设计系统。
 * 规则依据：hamen/material-3-skill 与 skydashnet/material-design-3-ui-skill
 * 采用语义角色 → 组件 token 的层级；M3 Expressive 只用于少数关键层级，
 * 例行列表、设置与表单保持克制。
 */
package com.novabeat.music.ui.compose.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 8dp 间距系统：所有页面边距、分组间距、控件间隙从这里取，不再散落魔法值 */
object Spacing {
    val xs: Dp = 4.dp
    val s: Dp = 8.dp
    val m: Dp = 16.dp
    val l: Dp = 24.dp
    val xl: Dp = 32.dp
    val xxl: Dp = 40.dp
    val page: Dp = 16.dp
    val section: Dp = 24.dp
    val touch: Dp = 48.dp
}

/**
 * 形状族：用形状对比区分角色，而不是把所有东西都做成胶囊。
 * 封面用连续曲率的大圆角（表达重点），列表用低圆角（保持冷静），按钮保持全圆。
 */
object AppShape {
    val coverLarge: Shape = RoundedCornerShape(28.dp)
    val coverSmall: Shape = RoundedCornerShape(12.dp)
    val card: Shape = RoundedCornerShape(20.dp)
    val group: Shape = RoundedCornerShape(16.dp)
    val sheet: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val button: Shape = CircleShape
    val mini: Shape = RoundedCornerShape(24.dp)
    val indicator: Shape = CircleShape
}

/** 组件 token：交给 MaterialTheme.shapes，所有 M3 组件默认继承 */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/** 强调排版：只用于正在播放的歌名与首页主标题，正文保持标准 type scale */
val AppTypography = Typography().let { base ->
    base.copy(
        headlineMedium = base.headlineMedium.copy(
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
        ),
        headlineSmall = base.headlineSmall.copy(
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
        ),
        titleLarge = base.titleLarge.copy(
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
        )
    )
}

/** 强调排版：只用于正在播放的歌名与首页主标题，正文保持标准 type scale */
object AppType {
    val hero: androidx.compose.ui.text.TextStyle
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.typography.headlineMedium.copy(
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
        )
    val nowPlaying: androidx.compose.ui.text.TextStyle
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.typography.headlineSmall.copy(
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
        )
}

/** M3 motion token：转场用 emphasized easing，控件反馈用 spring */
object AppMotion {
    val Emphasized: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    const val EnterMs = 400
    const val ExitMs = 200
    const val UtilityMs = 250

    fun <T> smooth(threshold: T? = null): SpringSpec<T> = spring(0.88f, 380f, threshold)
    fun <T> snappy(threshold: T? = null): SpringSpec<T> = spring(0.8f, 700f, threshold)
    fun <T> bouncy(threshold: T? = null): SpringSpec<T> = spring(0.7f, 460f, threshold)
}

/** 系统「减弱动态效果」开关。为 true 时所有非必要动画退化为即时状态切换 */
val LocalReduceMotion = staticCompositionLocalOf { false }

/** 窄屏 <600dp 用底部导航；>=600dp 用侧边导航栏，目的地身份与顺序保持一致 */
enum class WindowClass { COMPACT, MEDIUM, EXPANDED }

fun windowClassOf(widthDp: Int): WindowClass = when {
    widthDp < 600 -> WindowClass.COMPACT
    widthDp < 840 -> WindowClass.MEDIUM
    else -> WindowClass.EXPANDED
}
