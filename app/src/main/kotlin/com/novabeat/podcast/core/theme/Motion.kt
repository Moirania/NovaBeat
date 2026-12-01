package com.novabeat.podcast.core.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing

/** 所有动效时长与曲线收拢于此，屏幕不写魔法数字。 */
object NovaBeatMotion {
    const val Instant = 120
    const val Short = 200
    const val Standard = 250
    const val Medium = 320
    const val Container = 400
    const val ThemeFade = 420

    val StandardEasing: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
}
