package com.novabeat.podcast.core.theme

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

/**
 * 分类角色色：每个分类绑定一个固定语义色，收拢在主题层。
 * 方块上的文字色按底色取黑或白，保证对比度不低于 4.5:1。
 */
data class CategoryRole(
    val title: String,
    val color: Color,
    val onColor: Color,
    val tint: Long,
)

val CategoryRoles: List<CategoryRole> = listOf(
    CategoryRole("科技", Color(0xFF1ED760), Color(0xFF121212), 0xFF1ED760L),
    CategoryRole("故事", Color(0xFF5B3FBF), PureWhite, 0xFF5B3FBFL),
    CategoryRole("商业", Color(0xFFE8863C), Color(0xFF121212), 0xFFE8863CL),
    CategoryRole("喜剧", Color(0xFF2F6FD0), PureWhite, 0xFF2F6FD0L),
    CategoryRole("新闻", Color(0xFFC43D6F), PureWhite, 0xFFC43D6FL),
    CategoryRole("文化", Color(0xFF8A5A3C), PureWhite, 0xFF8A5A3CL),
)
