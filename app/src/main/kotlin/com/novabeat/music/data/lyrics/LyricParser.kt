package com.novabeat.music.data.lyrics

import android.util.Xml
import com.novabeat.music.core.model.LyricDocument
import com.novabeat.music.core.model.LyricFormat
import com.novabeat.music.core.model.LyricLine
import com.novabeat.music.core.model.LyricSegment
import com.novabeat.music.core.model.RubySyllable
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader

/**
 * 统一歌词解析器。
 *
 * 支持：
 * - LRC：`[mm:ss.xx]` 多时间戳、增强 LRC 的 `<mm:ss.xx>` 词级时间戳；
 * - TTML / Apple Music 风格 XML：`<p begin/end>` 行时间、`<span begin/end>` 逐字时间、
 *   `itunes:timing="Word"`、`tts:ruby` 四层结构（container / base / textContainer / text）、
 *   单个基字对应多个带独立时间的注音音节、`itunes:key` 翻译轨与音译轨；
 * - 纯文本：每行一条，时间按 4 秒等分估算（无时间信息时的展示兜底）。
 *
 * 手写括号注音（`漢字(かんじ)` 等）也在这里转成 RubySyllable，兼容旧版手动标注。
 * 不接网络、不内置日文分词，汉字读音只能来自 TTML Ruby 或用户手写。
 */
object LyricParser {

    fun parse(raw: String, durationMs: Long = 0L, hint: String = ""): LyricDocument {
        if (raw.isBlank()) return LyricDocument(LyricFormat.PLAIN, emptyList(), raw)
        val t = raw.trimStart()
        val isTtml = hint.lowercase().endsWith(".ttml") ||
            (t.startsWith("<") && (t.contains("<tt", true) || t.contains("xmlns", true)))
        // 非 TTML 一律先清洗正文里的全角括号音译块，再进入 LRC / 纯文本解析。
        // 放在入口而不是各行，是为了让 LyricDocument.raw 与复制、保存的歌词一致。
        val text = if (isTtml) raw else LyricSanitizer.clean(raw)
        return when {
            isTtml -> runCatching { parseTtml(raw) }.getOrElse { parseLrc(LyricSanitizer.clean(raw)) }
            Regex("""\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?\]""").containsMatchIn(text) -> parseLrc(text)
            else -> parsePlain(text, durationMs)
        }
    }

    // ---------------------------------------------------------------- TTML

    private data class Frame(
        val role: String, val start: Long, val end: Long,
        val base: StringBuilder = StringBuilder(),
        val ruby: MutableList<RubySyllable> = mutableListOf(),
    )

    private fun attr(p: XmlPullParser, vararg names: String): String? {
        for (i in 0 until p.attributeCount) {
            val n = p.getAttributeName(i).substringAfterLast(':')
            if (names.any { it.equals(n, true) }) return p.getAttributeValue(i).orEmpty()
        }
        return null
    }

    /** TTML 时间：00:01.500 / 00:00:01.500 / 1.5s / 1500ms / 90s。 */
    private fun time(v: String?): Long {
        if (v.isNullOrBlank()) return -1L
        val s = v.trim()
        val suffixMs = Regex("""^(\d+(?:\.\d+)?)\s*ms$""").find(s)
        if (suffixMs != null) return (suffixMs.groupValues[1].toDoubleOrNull() ?: 0.0).toLong()
        val suffixS = Regex("""^(\d+(?:\.\d+)?)\s*s$""").find(s)
        if (suffixS != null) return ((suffixS.groupValues[1].toDoubleOrNull() ?: 0.0) * 1000).toLong()
        val parts = s.split(':')
        return runCatching {
            when (parts.size) {
                3 -> parts[0].toLong() * 3_600_000 + parts[1].toLong() * 60_000 +
                    (parts[2].toDouble() * 1000).toLong()
                2 -> parts[0].toLong() * 60_000 + (parts[1].toDouble() * 1000).toLong()
                else -> (parts[0].toDouble() * 1000).toLong()
            }
        }.getOrDefault(-1L)
    }

    private fun parseTtml(raw: String): LyricDocument {
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(StringReader(raw))
        val lines = mutableListOf<LyricLine>()
        val aux = LinkedHashMap<String, Pair<String, Boolean>>() // key -> (text, isRomaji)
        val stack = ArrayDeque<Frame>()
        var lineStart = -1L
        var lineEnd = -1L
        var lineKey = ""
        var lineSegs = mutableListOf<LyricSegment>()
        var lineText = StringBuilder()
        var inP = false
        var depth = 0

        fun flushContainer() {
            val f = stack.removeLastOrNull() ?: return
            val base = f.base.toString()
            if (f.base.isBlank() && f.ruby.isEmpty()) return
            lineSegs += LyricSegment(
                text = base.ifBlank { f.ruby.joinToString("") { it.text } },
                startMs = f.ruby.firstOrNull()?.startMs?.takeIf { it >= 0 } ?: f.start,
                endMs = f.ruby.lastOrNull()?.endMs?.takeIf { it >= 0 } ?: f.end,
                ruby = f.ruby.toList(),
            )
        }

        while (true) {
            when (p.next()) {
                XmlPullParser.START_TAG -> {
                    depth++
                    val tag = p.name.substringAfterLast(':')
                    val start = time(attr(p, "begin"))
                    val end = time(attr(p, "end"))
                    val key = attr(p, "key").orEmpty()
                    when (tag) {
                        "p" -> {
                            inP = true
                            lineStart = start; lineEnd = end; lineKey = key
                            lineSegs = mutableListOf(); lineText = StringBuilder()
                        }
                        "span" -> {
                            val role = attr(p, "ruby").orEmpty()
                            stack.addLast(Frame(role, start, end))
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (!inP || p.isWhitespace) continue
                    val txt = p.text
                    val top = stack.lastOrNull()
                    when {
                        top == null -> {
                            lineText.append(txt)
                            if (txt.isNotBlank()) {
                                lineSegs += LyricSegment(txt.trim(), lineStart, lineEnd, parseInlineRuby(txt.trim()))
                            }
                        }
                        top.role.equals("base", true) || top.role.equals("textContainer", true) -> top.base.append(txt)
                        top.role.equals("text", true) ->
                            top.ruby += RubySyllable(txt.trim(), top.start, top.end)
                        top.role.equals("container", true) -> Unit
                        else -> {
                            // 普通 <span begin/end>：逐字/逐词音节
                            val clean = txt.trim()
                            if (clean.isNotEmpty()) {
                                lineSegs += LyricSegment(clean, top.start, top.end, parseInlineRuby(clean))
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    depth--
                    val tag = p.name.substringAfterLast(':')
                    when (tag) {
                        "span" -> {
                            val f = stack.lastOrNull()
                            if (f?.role.equals("container", true)) flushContainer()
                            else stack.removeLastOrNull()
                        }
                        "p" -> {
                            if (inP) {
                                val text = lineText.toString().trim()
                                if (lineStart < 0) {
                                    // 无 begin 的 <p> 是翻译 / 音译辅助轨
                                    if (lineKey.isNotEmpty()) {
                                        val latin = text.count { it.code < 128 && it.isLetterOrDigit() } >=
                                            (text.length - text.count { it.isWhitespace() }) * 3 / 4
                                        aux[lineKey] = text to latin
                                    }
                                } else {
                                    val segs = if (lineSegs.isEmpty() && text.isNotEmpty())
                                        listOf(LyricSegment(text, lineStart, lineEnd, parseInlineRuby(text)))
                                    else lineSegs.toList()
                                    lines += LyricLine(lineStart, lineEnd, segs, key = lineKey)
                                }
                                inP = false
                            }
                        }
                    }
                }
                XmlPullParser.END_DOCUMENT -> break
            }
        }

        // 按时间稳定排序；辅助轨按 key 归并，key 缺失时按顺序对齐。
        val sorted = lines.sortedBy { it.startMs }
        val byKey = LinkedHashMap<String, Int>()
        sorted.forEachIndexed { i, l ->
            if (l.key.isNotBlank()) byKey[l.key] = i
            byKey.putIfAbsent("L${i + 1}", i)
        }
        val result = sorted.toMutableList()
        aux.forEach { (key, v) ->
            val idx = byKey[key] ?: return@forEach
            val l = result[idx]
            result[idx] = l.copy(
                translation = if (!v.second) v.first else l.translation,
                romaji = if (v.second) v.first else l.romaji,
            )
        }
        // 没有音译轨时，逐行生成拉丁音译：有 Ruby 注音优先用假名，否则用行正文。
        // 中文行得到拼音，日文行得到罗马字；绝不把原文当成「音译」再显示一遍。
        for (i in result.indices) {
            val l = result[i]
            if (l.romaji.isBlank()) {
                val src = if (l.segments.any { it.ruby.isNotEmpty() })
                    l.segments.joinToString("") { sg ->
                        sg.ruby.joinToString("") { it.text }.ifBlank { sg.text }
                    }
                else l.plainText
                result[i] = l.copy(romaji = toLatinTranslit(src))
            }
        }
        return LyricDocument(LyricFormat.TTML, result, raw)
    }

    // ---------------------------------------------------------------- LRC

    private val LRC_TAG = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]""")
    private val WORD_TAG = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>""")

    private fun tagMs(min: String, sec: String, frac: String): Long =
        min.toLong() * 60_000 + sec.toLong() * 1000 +
            frac.padEnd(3, '0').take(3).toLong()

    private fun parseLrc(raw: String): LyricDocument {
        val entries = mutableListOf<Pair<Long, String>>()
        raw.lines().forEach { line ->
            val tags = LRC_TAG.findAll(line).toList()
            if (tags.isEmpty()) return@forEach
            val body = LRC_TAG.replace(line, "").trim()
            if (body.isBlank()) return@forEach
            tags.forEach { m ->
                entries += tagMs(m.groupValues[1], m.groupValues[2], m.groupValues[3]) to body
            }
        }
        val sorted = entries.sortedBy { it.first }
        val lines = sorted.mapIndexed { i, (start, body) ->
            val end = sorted.getOrNull(i + 1)?.first ?: (start + 4000L)
            val segs = parseWordTiming(body, start, end)
            val src = if (segs.any { it.ruby.isNotEmpty() })
                segs.joinToString("") { sg -> sg.ruby.joinToString("") { r -> r.text }.ifBlank { sg.text } }
            else body
            LyricLine(start, end, segs, romaji = runCatching { toLatinTranslit(src) }.getOrDefault(""))
        }
        return LyricDocument(LyricFormat.LRC, lines, raw)
    }

    /** 增强 LRC 的词级时间戳 `<mm:ss.xx>词`；没有则整行一个音节。 */
    private fun parseWordTiming(body: String, start: Long, end: Long): List<LyricSegment> {
        val tags = WORD_TAG.findAll(body).toList()
        if (tags.isEmpty()) return listOf(LyricSegment(body, start, end, parseInlineRuby(body)))
        val out = mutableListOf<LyricSegment>()
        var cursor = 0
        tags.forEachIndexed { i, m ->
            if (m.range.first > cursor) {
                val pre = body.substring(cursor, m.range.first)
                if (pre.isNotBlank()) out += LyricSegment(pre, start, start, parseInlineRuby(pre))
            }
            val s = tagMs(m.groupValues[1], m.groupValues[2], m.groupValues[3])
            val next = tags.getOrNull(i + 1)
            val e = if (next != null) tagMs(next.groupValues[1], next.groupValues[2], next.groupValues[3]) else end
            val textStart = m.range.last + 1
            val textEnd = next?.range?.first ?: body.length
            val txt = body.substring(textStart, textEnd)
            if (txt.isNotBlank()) out += LyricSegment(txt, s, e, parseInlineRuby(txt))
            cursor = textEnd
        }
        if (cursor < body.length) {
            val tail = body.substring(cursor)
            if (tail.isNotBlank()) out += LyricSegment(tail, end, end, parseInlineRuby(tail))
        }
        return out.ifEmpty { listOf(LyricSegment(body, start, end, parseInlineRuby(body))) }
    }

    private fun parsePlain(raw: String, durationMs: Long): LyricDocument {
        val rows = raw.lines().map { it.trim() }.filter { it.isNotBlank() }
        val step = if (durationMs > 0 && rows.isNotEmpty()) (durationMs / rows.size).coerceAtLeast(500L) else 4000L
        return LyricDocument(
            LyricFormat.PLAIN,
            rows.mapIndexed { i, text ->
                LyricLine(i * step, (i + 1) * step,
                    listOf(LyricSegment(text, i * step, (i + 1) * step, parseInlineRuby(text))),
                    romaji = runCatching { toLatinTranslit(text) }.getOrDefault(""))
            },
            raw,
        )
    }

    /** 兼容旧版手写括号注音；四种括号配对，不允许开闭混搭。 */
    private val INLINE_RUBY = Regex(
        """([一-龥々〆ヶ]+)(?:\(([ぁ-んァ-ヴーゝゞ]+)\)|（([ぁ-んァ-ヴーゝゞ]+)）|《([ぁ-んァ-ヴーゝゞ]+)》|\[([ぁ-んァ-ヴーゝゞ]+)\]|\{([ぁ-んァ-ヴーゝゞ]+)\})"""
    )

    fun parseInlineRuby(text: String): List<RubySyllable> {
        val m = INLINE_RUBY.find(text) ?: return emptyList()
        val reading = (2..6).firstNotNullOfOrNull { m.groupValues[it].takeIf(String::isNotEmpty) }
            ?: return emptyList()
        return listOf(RubySyllable(reading))
    }

    /** 去掉括号注音，拿到基文。用于纯文本显示与复制。 */
    fun stripRuby(text: String): String = INLINE_RUBY.replace(text) { it.groupValues[1] }
}
