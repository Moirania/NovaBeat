package com.novabeat.music.data.lyrics

import android.util.Xml
import com.novabeat.music.core.model.LyricDocument
import com.novabeat.music.core.model.LyricFormat
import com.novabeat.music.core.model.LyricLine
import com.novabeat.music.core.model.LyricSegment
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader

/**
 * 多格式歌词的导入 / 导出。
 *
 * 统一落到 [LyricDocument] 的「行 + 音节」模型，所以导入后逐字高亮、振假名、
 * 罗马音、翻译轨与点击跳转在 7 种格式上行为一致。
 *
 * 如实边界：
 * - QRC / KRC 存在平台加密变体（QQ 音乐加密 QRC、酷狗 krc1 XOR）。本模块只解析
 *   **明文 / 已解密的文本**，不提供解密、不绕过任何保护措施；二进制文件会走纯文本兜底。
 * - 导出的是等价的公开明文结构，不承诺被对应客户端直接当作官方格式识别。
 */
object LyricFormats {

    data class Option(val format: LyricFormat, val label: String, val ext: String)

    val EXPORT_OPTIONS = listOf(
        Option(LyricFormat.LRC, "LRC（通用 / 增强逐字）", "lrc"),
        Option(LyricFormat.TTML, "TTML（Apple 风格逐字）", "ttml"),
        Option(LyricFormat.VTT, "WebVTT（字幕）", "vtt"),
        Option(LyricFormat.QRC, "QRC（QQ 音乐明文）", "qrc"),
        Option(LyricFormat.YRC, "YRC（网易云逐字）", "yrc"),
        Option(LyricFormat.KRC, "KRC（酷狗明文）", "krc"),
        Option(LyricFormat.PLAIN, "纯文本（无时间）", "txt"),
    )

    /** 导入时文件选择器接受全部类型，再由扩展名 + 文件头嗅探分派。 */
    val IMPORT_MIMES = arrayOf("*/*")

    fun extOf(format: LyricFormat): String = EXPORT_OPTIONS.firstOrNull { it.format == format }?.ext ?: "txt"

    fun fromName(name: String): LyricFormat? {
        val ext = name.substringAfterLast('.', "").lowercase().substringBefore('?')
        return EXPORT_OPTIONS.firstOrNull { it.ext == ext }?.format
    }

    fun fileName(title: String, format: LyricFormat): String {
        val safe = title.replace(Regex("""[\\/:*?"<>|\r\n]"""), "_").trim().take(40).ifBlank { "lyrics" }
        return "$safe.${extOf(format)}"
    }

    /** 扩展名优先，其次按内容特征嗅探，最后回到原有 LRC / TTML / 纯文本解析。 */
    fun detect(raw: String, hint: String): LyricFormat {
        fromName(hint)?.let { return it }
        val t = raw.trimStart()
        return when {
            t.startsWith("WEBVTT", true) -> LyricFormat.VTT
            t.startsWith("<") && t.contains("QrcInfos", true) -> LyricFormat.QRC
            t.startsWith("<") && (t.contains("<tt", true) || t.contains("xmlns", true)) -> LyricFormat.TTML
            t.startsWith("krc1") || t.startsWith("[id:") -> LyricFormat.KRC
            Regex("""^\[\d+,\d+\]""", RegexOption.MULTILINE).containsMatchIn(t) && t.contains("(") -> LyricFormat.YRC
            else -> LyricFormat.LRC // 交给 LyricParser 复用成熟的 LRC / 纯文本分支
        }
    }

    fun parse(raw: String, durationMs: Long = 0L, hint: String = ""): LyricDocument {
        if (raw.isBlank()) return LyricParser.parse(raw, durationMs)
        return when (detect(raw, hint)) {
            LyricFormat.VTT -> runCatching { parseVtt(raw) }.getOrElse { LyricParser.parse(raw, durationMs) }
            LyricFormat.QRC -> runCatching { parseOffsetWords(raw, LyricFormat.QRC, qrc = true) }
                .getOrElse { LyricParser.parse(raw, durationMs) }
            LyricFormat.YRC -> runCatching { parseOffsetWords(raw, LyricFormat.YRC, qrc = false) }
                .getOrElse { LyricParser.parse(raw, durationMs) }
            LyricFormat.KRC -> runCatching { parseOffsetWords(raw, LyricFormat.KRC, qrc = false, krc = true) }
                .getOrElse { LyricParser.parse(raw, durationMs) }
            else -> LyricParser.parse(raw, durationMs, hint)
        }
    }

    // ------------------------------------------------------------ 公共小工具

    private fun clock(ms: Long, withHours: Boolean = false): String {
        val v = ms.coerceAtLeast(0)
        val h = v / 3_600_000
        val m = (v / 60_000) % 60
        val s = (v / 1000) % 60
        val cs = (v % 1000)
        return if (withHours) String.format("%02d:%02d:%02d.%03d", h, m, s, cs)
        else String.format("%02d:%02d.%03d", m + h * 60, s, cs)
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")

    private fun unesc(s: String) = s.replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")

    private fun line(text: String, start: Long, end: Long, segs: List<LyricSegment>): LyricLine =
        LyricLine(
            start, end,
            segs.ifEmpty { listOf(LyricSegment(text, start, end, LyricParser.parseInlineRuby(text))) },
            romaji = runCatching { toLatinTranslit(text) }.getOrDefault(""),
        )

    private val VTT_TIME = Regex("""(\d{1,3}):(\d{2})(?::(\d{2}))?[.](\d{1,3})""")

    private fun vttMs(m: MatchResult): Long {
        val a = m.groupValues[1].toLong()
        val b = m.groupValues[2].toLong()
        val c = m.groupValues[3]
        val frac = m.groupValues[4].padEnd(3, '0').take(3).toLong()
        return if (c.isEmpty()) a * 60_000 + b * 1000 + frac
        else a * 3_600_000 + b * 60_000 + c.toLong() * 1000 + frac
    }

    // ------------------------------------------------------------ WebVTT

    private fun parseVtt(raw: String): LyricDocument {
        val out = mutableListOf<LyricLine>()
        var start = -1L
        var end = -1L
        val body = StringBuilder()
        fun flush() {
            if (start < 0) return
            val text = body.toString().trim()
            if (text.isNotBlank()) out += line(text, start, if (end > start) end else start + 4000L, parseWordTags(text, start, end))
            body.setLength(0); start = -1L; end = -1L
        }
        raw.lines().forEach { l ->
            val s = l.trim()
            val cue = Regex("""^(\d{1,3}:\d{2}(?::\d{2})?[.]\d{1,3})\s*-->\s*(\d{1,3}:\d{2}(?::\d{2})?[.]\d{1,3})""").find(s)
            when {
                cue != null -> {
                    flush()
                    start = VTT_TIME.find(cue.groupValues[1])?.let { vttMs(it) } ?: -1L
                    end = VTT_TIME.find(cue.groupValues[2])?.let { vttMs(it) } ?: -1L
                }
                s.isEmpty() -> flush()
                s.startsWith("WEBVTT", true) || s.startsWith("NOTE", true) || s.all { it.isDigit() } -> Unit
                start >= 0 -> body.append(s).append('\n')
            }
        }
        flush()
        return LyricDocument(LyricFormat.VTT, out.sortedBy { it.startMs }, raw)
    }

    /** WebVTT 内嵌 `<00:00:01.500>` 词级时间戳。 */
    private fun parseWordTags(text: String, start: Long, end: Long): List<LyricSegment> {
        val tags = Regex("""<(\d{1,3}:\d{2}(?::\d{2})?[.]\d{1,3})>""").findAll(text).toList()
        if (tags.isEmpty()) return emptyList()
        val segs = mutableListOf<LyricSegment>()
        val cleanEnd = if (end > start) end else start + 4000L
        tags.forEachIndexed { i, m ->
            val s = VTT_TIME.find(m.groupValues[1])?.let { vttMs(it) } ?: start
            val from = m.range.last + 1
            val to = tags.getOrNull(i + 1)?.range?.first ?: text.length
            val piece = text.substring(from, to).trim()
            val e = tags.getOrNull(i + 1)?.let { VTT_TIME.find(it.groupValues[1])?.let { vttMs(it) } ?: cleanEnd } ?: cleanEnd
            if (piece.isNotBlank() && !piece.startsWith("<")) segs += LyricSegment(piece, s, e, LyricParser.parseInlineRuby(piece))
        }
        return segs.filter { !it.text.startsWith("<") }
    }

    // ------------------------------------------- QRC / YRC / KRC 明文逐字

    private val LINE_HEAD = Regex("""\[(\d+),(\d+)\]""")
    private val WORD_PAREN = Regex("""\((\d+),(\d+)(?:,\d+)?\)([^()\[\]]*)""")
    private val WORD_ANGLE = Regex("""<(\d+),(\d+)(?:,\d+)?>([^<>\[\]]*)""")

    private fun qrcContent(raw: String): String? {
        if (!raw.contains("QrcInfos", true)) return null
        return runCatching {
            val p = Xml.newPullParser()
            p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            p.setInput(StringReader(raw))
            var content: String? = null
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                if (p.eventType == XmlPullParser.START_TAG) {
                    for (i in 0 until p.attributeCount) {
                        if (p.getAttributeName(i).equals("LyricContent", true)) {
                            content = unesc(p.getAttributeValue(i).orEmpty())
                        }
                    }
                }
            }
            content
        }.getOrNull()
    }

    private fun parseOffsetWords(raw: String, format: LyricFormat, qrc: Boolean, krc: Boolean = false): LyricDocument {
        val body = if (qrc) qrcContent(raw) ?: raw else raw
        val out = mutableListOf<LyricLine>()
        body.lines().forEach { row ->
            val head = LINE_HEAD.find(row) ?: return@forEach
            val start = head.groupValues[1].toLong()
            val dur = head.groupValues[2].toLong()
            val end = start + dur
            val tail = row.substring(head.range.last + 1)
            val pattern = if (krc) WORD_ANGLE else WORD_PAREN
            val words = pattern.findAll(tail).toList()
            val segs = mutableListOf<LyricSegment>()
            if (words.isNotEmpty()) {
                words.forEach { m ->
                    val off = m.groupValues[1].toLong()
                    val len = m.groupValues[2].toLong()
                    val text = m.groupValues[3].trim()
                    if (text.isNotBlank()) segs += LyricSegment(text, start + off, start + off + len, LyricParser.parseInlineRuby(text))
                }
            }
            val plain = if (segs.isEmpty()) {
                // 没有词级时间戳时，剥掉可能的裸标记，只留正文。
                tail.replace(Regex("""[<(]\s*\d+\s*,\s*\d+[^>)]*[>)]"""), "").trim()
            } else segs.joinToString("") { it.text }
            out += line(plain, start, end, segs)
        }
        if (out.isEmpty()) return LyricDocument(format, emptyList(), raw)
        return LyricDocument(format, out.sortedBy { it.startMs }, raw)
    }

    // ------------------------------------------------------------ 导出

    fun export(doc: LyricDocument, format: LyricFormat): String = when (format) {
        LyricFormat.LRC -> exportLrc(doc)
        LyricFormat.TTML -> exportTtml(doc)
        LyricFormat.VTT -> exportVtt(doc)
        LyricFormat.QRC -> exportQrc(doc)
        LyricFormat.YRC -> exportOffsetWords(doc, LyricFormat.YRC)
        LyricFormat.KRC -> exportOffsetWords(doc, LyricFormat.KRC)
        LyricFormat.PLAIN -> doc.lines.joinToString("\n") { it.plainText }
    }

    private fun exportLrc(doc: LyricDocument): String = buildString {
        doc.lines.forEach { l ->
            val segs = l.segments.filter { it.text.isNotBlank() && it.startMs >= 0 }
            if (segs.size > 1) {
                append('[').append(clock(l.startMs).dropLast(1)).append(']')
                segs.forEach { s -> append('<').append(clock(s.startMs).dropLast(1)).append('>').append(s.text) }
                append('\n')
            } else {
                append('[').append(clock(l.startMs).dropLast(1)).append(']').append(l.plainText).append('\n')
            }
        }
    }

    private fun exportTtml(doc: LyricDocument): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        append("""<tt xmlns="http://www.w3.org/ns/ttml" xmlns:itunes="http://music.apple.com/lyric-ttml-internal"><body><div>""").append('\n')
        doc.lines.forEachIndexed { i, l ->
            val key = "L${i + 1}"
            append("""<p begin="${clock(l.startMs, true)}" end="${clock(l.endMs.coerceAtLeast(l.startMs + 1), true)}" itunes:key="$key">""")
            val segs = l.segments.filter { it.text.isNotBlank() }
            if (segs.size > 1) segs.forEach { s ->
                append("""<span begin="${clock(s.startMs, true)}" end="${clock(s.endMs.coerceAtLeast(s.startMs + 1), true)}">${esc(s.text)}</span>""")
            } else append(esc(l.plainText))
            append("</p>\n")
            // 只写一条辅助轨；音译由 LyricParser 从正文 / Ruby 机械生成，避免同 key 覆盖。
            if (l.translation.isNotBlank()) append("""<p itunes:key="$key">${esc(l.translation)}</p>""").append('\n')
        }
        append("</div></body></tt>\n")
    }

    private fun exportVtt(doc: LyricDocument): String = buildString {
        append("WEBVTT\n\n")
        doc.lines.forEachIndexed { i, l ->
            append(i + 1).append('\n')
            append(clock(l.startMs, true)).append(" --> ").append(clock(l.endMs.coerceAtLeast(l.startMs + 1), true)).append('\n')
            val segs = l.segments.filter { it.text.isNotBlank() && it.startMs >= 0 }
            if (segs.size > 1) segs.forEach { s -> append('<').append(clock(s.startMs, true)).append('>').append(s.text) }
            else append(l.plainText)
            append("\n\n")
        }
    }

    private fun exportQrc(doc: LyricDocument): String {
        val body = exportOffsetWords(doc, LyricFormat.QRC)
        return """<?xml version="1.0" encoding="UTF-8"?><QrcInfos><Lyric_1 LyricType="1" LyricContent="${esc(body)}"/></QrcInfos>"""
    }

    /** YRC 用 (offset,duration,0)字，KRC 用 <offset,duration,0>字；行头统一 [start,duration]。 */
    private fun exportOffsetWords(doc: LyricDocument, format: LyricFormat): String = buildString {
        if (format == LyricFormat.KRC) append("[id:NovaBeat]\n[ar:]\n[ti:]\n[offset:0]\n")
        doc.lines.forEach { l ->
            val dur = (l.endMs - l.startMs).coerceAtLeast(1)
            append('[').append(l.startMs).append(',').append(dur).append(']')
            val segs = l.segments.filter { it.text.isNotBlank() && it.startMs >= 0 }
            if (segs.size > 1) segs.forEach { s ->
                val off = (s.startMs - l.startMs).coerceAtLeast(0)
                val len = (s.endMs - s.startMs).coerceAtLeast(1)
                if (format == LyricFormat.KRC) append('<').append(off).append(',').append(len).append(",0>").append(s.text)
                else append('(').append(off).append(',').append(len).append(",0)").append(s.text)
            } else append(l.plainText)
            append('\n')
        }
    }
}
