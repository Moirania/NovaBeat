package com.novabeat.music.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * M3 shape scale。组件一律引用 MaterialTheme.shapes.*，禁止在 XML 里写
 * app:cardCornerRadius="24dp" 这类孤立数值。
 * 规则来源：skills/material-3/SKILL.md（Shape Tokens）、
 * skills/material-design-3-ui/references/shape-and-elevation.md。
 */
internal val NovaBeatShapes = Shapes(
    extraSmall = 4.dp,   // chips、snackbar
    small = 8.dp,        // text field、menu
    medium = 12.dp,      // card
    large = 16.dp,       // FAB、navigation drawer
    extraLarge = 28.dp,  // dialog、bottom sheet
)

/** Google I/O 2026 expressive 扩展档位，仅在需要表达性强调时按场景取用。 */
object NovaBeatShapeTokens {
    val LargeIncreased = RoundedCornerShape(20.dp)
    val ExtraLargeIncreased = RoundedCornerShape(32.dp)
    val ExtraExtraLarge = RoundedCornerShape(48.dp)
    val Full = RoundedCornerShape(percent = 50) // button、chip、badge
}
