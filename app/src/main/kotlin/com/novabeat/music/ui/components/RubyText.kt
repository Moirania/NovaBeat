package com.novabeat.music.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.novabeat.music.core.model.LyricAlign
import com.novabeat.music.core.model.LyricSegment
import com.novabeat.music.data.lyrics.LyricParser

/**
 * 按 JLREQ（日文排版需求）的单字行间注 / 分词连写行间注规则排版。
 *
 * 关键约束：
 * - 横排时注文在基文上方，居中对齐；
 * - 单字行间注（mono ruby）的注文**不跨越相邻基字**：单元宽度取
 *   max(基文宽, 注文宽)，注文比基文长时把基文与邻字拉开，而不是让注文溢出；
 * - 只能在行间注单元之间折行，不能从单元中间断开；
 * - 注文字号约为基文的一半，行高同时容纳两层。
 *
 * 数据来源是 LyricSegment：
 * - TTML Ruby 的四层结构由 LyricParser 解析成 `ruby: List<RubySyllable>`，每个音节带自己的时间；
 * - 旧版手写括号注音也在这里转回 RubySyllable，保持兼容。
 *
 * 不内置日文形态分析；汉字读音只能来自 TTML 或用户手写。
 */
private data class RubyUnit(
    val base: String,
    val reading: String,
    val startMs: Long,
    val endMs: Long,
    val ratio: Float,
)

private fun expand(segments: List<LyricSegment>, posMs: Long, wordSync: Boolean): List<RubyUnit> {
    val out = mutableListOf<RubyUnit>()
    segments.forEach { seg ->
        val inline = LyricParser.parseInlineRuby(seg.text)
        val base = if (inline.isEmpty()) seg.text else LyricParser.stripRuby(seg.text)
        val ruby = seg.ruby.ifEmpty { inline }
        val reading = ruby.joinToString("") { it.text }
        if (reading.isNotEmpty()) {
            // 分词连写行间注：整个基文对应一条注文，作为一个不可拆的单元。
            out += RubyUnit(base, reading, seg.startMs, seg.endMs,
                progress(posMs, seg.startMs, seg.endMs, wordSync))
        } else {
            // 普通文本：CJK 逐字可折，拉丁词整体不可拆。
            var i = 0
            while (i < base.length) {
                val c = base[i]
                if (c.isLetterOrDigit() && c.code < 128) {
                    var j = i
                    while (j < base.length && base[j].isLetterOrDigit() && base[j].code < 128) j++
                    out += RubyUnit(base.substring(i, j), "", seg.startMs, seg.endMs,
                        progress(posMs, seg.startMs, seg.endMs, wordSync))
                    i = j
                } else {
                    out += RubyUnit(c.toString(), "", seg.startMs, seg.endMs,
                        progress(posMs, seg.startMs, seg.endMs, wordSync))
                    i++
                }
            }
        }
    }
    // 没有逐字时间时，按单元数把整行进度均分，仍能得到「逐字推进」的观感。
    if (wordSync && out.isNotEmpty() && out.none { it.startMs >= 0 && it.endMs > it.startMs }) {
        val n = out.size
        return out.mapIndexed { idx, u ->
            u.copy(ratio = ((posMs / 4000f) * n - idx).coerceIn(0f, 1f))
        }
    }
    return out
}

private fun progress(posMs: Long, start: Long, end: Long, enabled: Boolean): Float {
    if (!enabled || posMs < 0 || start < 0 || end <= start) return 0f
    return ((posMs - start).toFloat() / (end - start).toFloat()).coerceIn(0f, 1f)
}

@Composable
fun RubyText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    segments: List<LyricSegment> = emptyList(),
    rubyEnabled: Boolean = true,
    rubyColor: Color = MaterialTheme.colorScheme.primary,
    align: LyricAlign = LyricAlign.START,
    posMs: Long = -1L,
    wordSync: Boolean = false,
    activeColor: Color = MaterialTheme.colorScheme.primary,
) {
    val units = remember(text, segments, rubyEnabled, posMs, wordSync) {
        val src = segments.ifEmpty {
            listOf(LyricSegment(text, -1L, -1L, LyricParser.parseInlineRuby(text)))
        }
        expand(src, posMs, wordSync).let { if (rubyEnabled) it else it.map { u -> u.copy(reading = "") } }
    }
    if (units.isEmpty()) return

    val small = (style.fontSize.value * 0.46f).sp
    val baseStyle = style.copy(lineHeight = style.fontSize * 1.35f)
    val rubyStyle = style.copy(fontSize = small, letterSpacing = 0.sp,
        lineHeight = small * 1.1f)

    Layout(
        modifier = modifier,
        content = {
            units.forEach { u ->
                val tint = if (wordSync && u.ratio > 0f) lerp(color, activeColor, u.ratio) else color
                if (u.reading.isEmpty()) {
                    Text(u.base, style = baseStyle, color = tint, maxLines = 1)
                } else {
                    // 单元宽度 = max(基文, 注文)，注文居中，不与相邻基字重叠。
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(u.reading, style = rubyStyle, color = rubyColor, maxLines = 1)
                        Text(u.base, style = baseStyle, color = tint, maxLines = 1)
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }
        val maxW = constraints.maxWidth
        val rows = mutableListOf<MutableList<Int>>()
        var cur = mutableListOf<Int>()
        var curW = 0
        var curH = 0
        placeables.forEachIndexed { i, p ->
            if (cur.isNotEmpty() && curW + p.width > maxW) {
                rows += cur; cur = mutableListOf(); curW = 0; curH = 0
            }
            cur += i; curW += p.width; curH = maxOf(curH, p.height)
        }
        if (cur.isNotEmpty()) rows += cur
        var totalH = 0
        val positions = mutableListOf<Triple<Int, Int, Int>>() // index, x, y
        rows.forEach { row ->
            val rowW = row.sumOf { placeables[it].width }
            val rowH = row.maxOf { placeables[it].height }
            var x = when (align) {
                LyricAlign.START -> 0
                LyricAlign.CENTER -> ((maxW - rowW) / 2).coerceAtLeast(0)
                LyricAlign.END -> (maxW - rowW).coerceAtLeast(0)
            }
            row.forEach { i ->
                val pl = placeables[i]
                // 同一行内按基线底部对齐：两层注文的行高高于纯基文。
                positions += Triple(i, x, totalH + (rowH - pl.height))
                x += pl.width
            }
            totalH += rowH
        }
        layout(maxW, totalH.coerceAtMost(constraints.maxHeight)) {
            positions.forEach { (i, x, y) -> placeables[i].placeRelative(x, y) }
        }
    }
}
