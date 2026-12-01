package com.novabeat.music.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * NovaBeat 唯一主题入口。
 *
 * - API 31+ 且启用动态取色：使用系统壁纸生成的 dynamicLight/DarkColorScheme，
 *   与现有 MainActivity 里的 DynamicColors.applyToActivityIfAvailable 保持一致。
 * - 其余情况回落到完整的 M3 语义明暗方案（见 Color.kt）。
 * - 3 级对比度、暗色主题、字体缩放均由系统 + 语义角色承接，不在界面里硬编码。
 *
 * 注意：项目当前同时存在 XML 主题（Theme.Material3.DayNight）与 Compose 主题，
 * 迁移期二者会短暂并存。每迁移完一个页面，就把该页面从 View 体系摘掉，
 * 最终删除 values/themes.xml 与 colors.xml 的 MD2 遗留色。
 */
@Composable
fun NovaBeatTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> NovaBeatDarkColorScheme
        else -> NovaBeatLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = NovaBeatTypography,
        shapes = NovaBeatShapes,
        content = content,
    )
}
