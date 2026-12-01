package com.novabeat.music.core.theme

import androidx.compose.ui.graphics.Color

/**
 * 字面色值只允许出现在本文件。
 * 屏幕与组件只引用 MaterialTheme.colorScheme 的语义角色，不直接引用这些常量。
 */

val SurfaceInk = Color(0xFF121212)
val ContainerCharcoal = Color(0xFF242424)
val BrandGreen = Color(0xFF1ED760)
val OnBrandInk = Color(0xFF121212)
val PureWhite = Color(0xFFFFFFFF)
val SecondaryGrey = Color(0xFFB3B3B3)
val OutlineDark = Color(0xFF4A4A4A)
val ErrorRed = Color(0xFFFF6B6B)
val PlayerGradientTop = Color(0xFF1B4332)

// 浅色主题中与亮绿互补的深绿，保证主色上的白字对比度
val BrandGreenDeep = Color(0xFF0B7A3B)
val SurfaceLight = Color(0xFFFAFAFA)
val ContainerLight = Color(0xFFEFEFEF)
val OnSurfaceLight = Color(0xFF161616)
val SecondaryLight = Color(0xFF5A5A5A)

/** 分类方块的颜色由 core.model.MusicCategory 提供，仍属于主题层的语义角色色。 */
