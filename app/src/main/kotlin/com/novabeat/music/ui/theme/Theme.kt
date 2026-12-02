package com.novabeat.music.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.novabeat.music.core.model.ThemeMode

/**
 * Material 3 Expressive 主题入口。
 * - MaterialExpressiveTheme：默认的 expressive 色板与 expressive 动效
 * - MotionScheme.expressive()：默认空间弹簧 damping 0.8 / stiffness 380，
 *   快速 0.6 / 800，慢速 0.8 / 200；effects 恒为 damping 1.0 无过冲
 * - Android 12+ 走 Monet 动态取色，低版本回退到 #6750A4 种子色板
 * - 系统「移除动画」开启时 MotionScheme 自动退化，不再手写分支
 */
@Composable
fun NovaBeatTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
