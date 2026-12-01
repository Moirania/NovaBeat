package com.novabeat.podcast.core.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** 形状承担内容识别，不是统一圆角装饰。 */
val CoverShape = RoundedCornerShape(8.dp)
val GridCardShape = RoundedCornerShape(10.dp)
val CategoryTileShape = RoundedCornerShape(8.dp)
val MiniPlayerShape = RoundedCornerShape(12.dp)

val NovaBeatShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

object NovaBeatDimens {
    val PagePadding = 16.dp
    val SectionGap = 24.dp
    val ItemGap = 8.dp
    val TouchTarget = 48.dp
    val CoverSmall = 56.dp
    val CoverGrid = 88.dp
    val CoverShelf = 138.dp
    val CoverDetail = 176.dp
    val CoverPlayer = 300.dp
    val MiniPlayerHeight = 62.dp
    val PrimaryButtonSize = 68.dp
}
