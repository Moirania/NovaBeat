package com.novabeat.music.ui.theme

import android.app.ActivityManager
import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/**
 * M3E 动效降级层（项目侧实现，不是 Google 官方新增 API）。
 *
 * 依据《Material 3 Expressive（M3E）设计规范手册》：
 *  - 6.2  Expressive 用于关键交互与状态切换，高频操作/设置保持克制；
 *  - 6.3  空间属性（形状/尺寸/位移）用 spatial spec，效果属性（颜色/透明度）用短 tween，
 *         不用带空间过冲的弹簧驱动透明度；
 *  - 6.6 / 6.7 / 10.6  尊重系统减少动态效果，低性能设备减少非必要动画，
 *         降级后静态视觉仍要能辨认状态，不得把动画结束当作业务成功；
 *  - 12.4 不臆造 API：官方 MotionScheme 由 Theme.kt 的 MaterialExpressiveTheme 提供，
 *         空间规格一律取 MaterialTheme.motionScheme.fastSpatialSpec<T>()，
 *         不把自定义弹簧数值宣称为官方 Expressive token（见手册 6.4）。
 *
 * Motion.kt 这类文件划分属于手册 2.3「项目建议」，不是官方强制目录名。
 */
enum class MotionLevel { EXPRESSIVE, REDUCED }

val LocalMotionLevel = staticCompositionLocalOf { MotionLevel.EXPRESSIVE }

/** 用户设置、系统「移除动画」、低内存设备，任一命中即降级。 */
@Composable
fun rememberMotionLevel(userReduce: Boolean): MotionLevel {
    val context = LocalContext.current
    return remember(userReduce) {
        val sysReduced = runCatching {
            val cr = context.contentResolver
            Settings.Global.getFloat(cr, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f ||
                Settings.Global.getFloat(cr, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        // 真机日志里出现过 256MB / 384MB 内存级别的设备；按 6.6-9 减少非必要动画。
        val lowRam = am?.isLowRamDevice == true || (am?.memoryClass ?: 512) <= 256
        if (userReduce || sysReduced || lowRam) MotionLevel.REDUCED else MotionLevel.EXPRESSIVE
    }
}

/** 空间属性专用（形状/尺寸/位移）；必须在 MaterialExpressiveTheme 内部调用。 */
@Composable
fun <T> motionSpatial(): AnimationSpec<T> =
    if (LocalMotionLevel.current == MotionLevel.REDUCED) snap()
    else MaterialTheme.motionScheme.fastSpatialSpec<T>()

/** 效果属性专用（颜色/透明度）；短 tween，无空间过冲；降级即时切换。 */
@Composable
fun <T> motionEffects(): AnimationSpec<T> =
    if (LocalMotionLevel.current == MotionLevel.REDUCED) snap()
    else tween(180)
