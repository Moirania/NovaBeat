package com.novabeat.music.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 直接使用 Material3 库提供的官方 type scale：
 * Display / Headline / Title / Body / Label × Large / Medium / Small。
 *
 * 这里刻意不复制一份字号表：官方 spec 会演进，手写数值会漂移。
 * 规则来源：skills/material-3/references/typography-and-shape.md、
 * skills/material-design-3-ui/references/typography.md。
 *
 * Android 上默认字族即 Roboto，符合 MD3 默认，不需要替换成「更有设计感」的字族。
 * 屏幕里使用 MaterialTheme.typography.titleLarge / bodyMedium / labelSmall 等语义角色，
 * 禁止再出现 android:textSize="14sp" 这类魔法数值。
 */
internal val NovaBeatTypography = Typography()

/**
 * 品牌化示例：仅当某个关键场景（如正在播放的曲名）确需强调时使用，
 * 且只覆盖权重，不另造字号 —— 保持与官方 scale 一致。
 * 对应 M3 Expressive 的 emphasized 变体，属于可选层，不要全屏铺开。
 */
internal val EmphasizedTitleLarge: TextStyle = NovaBeatTypography.titleLarge.copy(
    fontWeight = FontWeight.W700,
    letterSpacing = 0.sp,
)
