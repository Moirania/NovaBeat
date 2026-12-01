package com.novabeat.music.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Google I/O 2026 的 8dp 间距系统。所有 margin / padding / gap 从这里取，
 * 让布局可以按设备类型与密度程序化适配，而不是散落 4/8/16/20/24/32 魔法数值。
 * 规则来源：skills/material-3/SKILL.md（Current Updates: Google I/O 2026）、
 * skills/material-design-3-ui/references/spacing-and-layout.md。
 */
object NovaBeatSpacing {
    val xs = 4.dp
    val s = 8.dp
    val m = 16.dp
    val l = 24.dp
    val xl = 32.dp
    val xxl = 48.dp

    /** 最小可点击区域，含可见图标更小的情况。 */
    val minTouchTarget = 48.dp

    /** 大屏上正文最大可读宽度，避免行宽无限拉长。 */
    val maxContentWidth = 840.dp
}
