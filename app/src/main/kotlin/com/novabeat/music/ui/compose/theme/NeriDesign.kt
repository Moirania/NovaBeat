/*
 * 界面语言取自 NeriPlayer (GPL-3.0)：https://github.com/cwuom/NeriPlayer
 * 原样移植其 Clean 风格的几何 token、缓动曲线与迷你播放器尺寸常量，
 * 仅去掉了原工程里 UiStyle / materialkolor / glass effect 的依赖，以便在本工程编译。
 */
package com.novabeat.music.ui.compose.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class NeriDesignTokens(
    val cardShape: Shape,
    val groupShape: Shape,
    val controlShape: Shape,
    val chipShape: Shape,
    val coverSmallShape: Shape,
    val coverLargeShape: Shape,
    val dialogShape: Shape,
    val sheetShape: Shape,
    val menuShape: Shape,
    val miniPlayerShape: Shape,
    val pageHorizontalPadding: Dp,
    val sectionSpacing: Dp,
    val hairlineAlpha: Float,
    val pressScaleEnabled: Boolean
)

/** NeriPlayer Clean 风格几何常量（原文件 CleanDesignTokens） */
val NeriCleanTokens = NeriDesignTokens(
    cardShape = RoundedCornerShape(20.dp),
    groupShape = RoundedCornerShape(22.dp),
    controlShape = CircleShape,
    chipShape = CircleShape,
    coverSmallShape = ContinuousRoundedCornerShape(10.dp),
    coverLargeShape = ContinuousRoundedCornerShape(18.dp),
    dialogShape = RoundedCornerShape(30.dp),
    sheetShape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
    menuShape = RoundedCornerShape(18.dp),
    miniPlayerShape = RoundedCornerShape(22.dp),
    pageHorizontalPadding = 20.dp,
    sectionSpacing = 28.dp,
    hairlineAlpha = 0.06f,
    pressScaleEnabled = true
)

val LocalNeriDesign = staticCompositionLocalOf { NeriCleanTokens }

object NeriDesign {
    val tokens: NeriDesignTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalNeriDesign.current
}

/** NeriPlayer 的非线性动效语汇（原文件 NeriMotion），页面切换与控件反馈共用 */
object NeriMotion {
    val Emphasized: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val SmoothInOut: Easing = CubicBezierEasing(0.45f, 0f, 0.15f, 1f)

    const val SmoothDamping = 0.88f
    const val SmoothStiffness = 380f
    const val SnappyDamping = 0.8f
    const val SnappyStiffness = 700f
    const val BouncyDamping = 0.7f
    const val BouncyStiffness = 460f

    fun <T> smooth(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(SmoothDamping, SmoothStiffness, visibilityThreshold)

    fun <T> snappy(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(SnappyDamping, SnappyStiffness, visibilityThreshold)

    fun <T> bouncy(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(BouncyDamping, BouncyStiffness, visibilityThreshold)
}

/** NeriPlayer 迷你播放器尺寸（原文件 NeriMiniPlayerDefaults） */
object NeriMiniPlayerDefaults {
    val Height = 64.dp
    val ContentVerticalPadding = 8.dp
    val ContentHorizontalPadding = 12.dp
    val ContentSpacing = 12.dp
    val CoverSize = 40.dp
    val ControlButtonSize = 48.dp
}
