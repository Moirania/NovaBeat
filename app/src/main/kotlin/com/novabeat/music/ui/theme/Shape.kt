package com.novabeat.music.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * M3E 8 档形状（M3 的 5 档 + 3 个 Expressive 档）。
 * 数值来自 ShapeTokens.kt 14_1_0 的十级圆角量表：
 * 4 / 8 / 12 / 16 / 20 / 28 / 32 / 48 dp。
 * 嵌套容器遵循 inner = outer − padding，避免光学失衡。
 */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    largeIncreased = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
    extraLargeIncreased = RoundedCornerShape(32.dp),
    extraExtraLarge = RoundedCornerShape(48.dp),
)

/** 常用语义形状别名，供表达性容器复用。 */
val HeroShape = RoundedCornerShape(32.dp)
val CardShape = RoundedCornerShape(20.dp)
val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
val CapsuleShape = RoundedCornerShape(percent = 50)
