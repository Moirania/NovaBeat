package com.novabeat.music.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

/**
 * 手动振假名（ruby / ルビ）标注。支持四种写法：
 *
 * - `漢字(かんじ)`、`漢字（かんじ）`
 * - `漢字《かんじ》`、`漢字[かんじ]`、`漢字{かんじ}`
 *
 * 不内置日文形态分析或在线分词：假名完全由用户在歌词里手写，应用只负责把
 * 小字排到对应汉字上方。未标注的片段按普通文本渲染，长行自动折行。
 * 这是产品决策，不是 Material 3 组件。
 */
private data class RubySegment(val base: String, val ruby: String?)

private val RUBY_PATTERN = Regex(
    """([一-龥々〆ヶ]+)[（(\[《{]([ぁ-んァ-ヴーゝゞ]+)[）)\]》}]"""
)

private fun parseRuby(text: String): List<RubySegment> {
    val out = mutableListOf<RubySegment>()
    var last = 0
    RUBY_PATTERN.findAll(text).forEach { m ->
        if (m.range.first > last) out += RubySegment(text.substring(last, m.range.first), null)
        out += RubySegment(m.groupValues[1], m.groupValues[2])
        last = m.range.last + 1
    }
    if (last < text.length) out += RubySegment(text.substring(last), null)
    return out.ifEmpty { listOf(RubySegment(text, null)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RubyText(
    text: String,
    style: TextStyle,
    color: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    rubyColor: Color = MaterialTheme.colorScheme.primary,
    maxLines: Int = 2,
) {
    val segments = remember(text, enabled) { if (enabled) parseRuby(text) else emptyList() }
    if (!enabled || segments.size == 1 && segments[0].ruby == null) {
        Text(text, style = style, color = color, maxLines = maxLines, modifier = modifier)
        return
    }
    val small = (style.fontSize.value * 0.46f).sp
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.Start,
        verticalArrangement = Arrangement.Bottom,
    ) {
        segments.forEach { seg ->
            if (seg.ruby == null) {
                Text(seg.base, style = style, color = color, maxLines = 1)
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        seg.ruby!!,
                        style = style.copy(fontSize = small, letterSpacing = 0.sp),
                        color = rubyColor,
                        maxLines = 1,
                    )
                    Text(seg.base, style = style, color = color, maxLines = 1)
                }
            }
        }
    }
}
