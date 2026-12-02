package com.novabeat.music.data.lyrics

/**
 * 导入歌词的正文清洗。
 *
 * 有些 LRC 会把逐行拼音 / 罗马音直接写进歌词正文，用全角方括号包住，例如：
 *
 * `兰亭序 - 周杰伦 (Jay Chou)【LAN TING XU   -   ZHOU JIE LUN   ( J a y   C h o u )】`
 * `若花怨蝶 你会怨着谁【RUO HUA YUAN DIE NI HUI YUAN ZHE SHEI】`
 *
 * 这不是歌词。它会把正文撑长、让排版拥挤，还会和 NovaBeat 自己生成的逐行拉丁音译
 * 叠在一起，看起来像同一句拼音出现两遍。导入时统一清除。
 *
 * 判定刻意收紧，只删「块内不含汉字与假名、且至少含一个拉丁字母」的全角括号块：
 * - `【副歌】`、`【間奏】`、`【かんじ】` 这类有语义的标注保留；
 * - 半角 `[...]` 一律不动，LRC 时间标签、增强 LRC 逐字时间戳与手写振假名都依赖它。
 *
 * 这是客户端的文本清洗规则，不是任何歌词格式规范，属于设计决策。
 */
object LyricSanitizer {

    private val FULL_BRACKET = Regex("""[【〖]([^】〗]*)[】〗]""")

    private fun isCjk(c: Char): Boolean =
        c.code in 0x3400..0x9FFF || c.code in 0xF900..0xFAFF || c == '々' || c == '〆' || c == 'ヶ'

    private fun isKana(c: Char): Boolean =
        c.code in 0x3040..0x30FF || c.code in 0x31F0..0x31FF ||
            c.code in 0xFF66..0xFF9D || c == 'ー' || c == 'ゝ' || c == 'ゞ'

    /** 清洗单行；幂等，重复调用不会改变结果。 */
    fun cleanLine(line: String): String {
        if (!line.contains('【') && !line.contains('〖')) return line
        val out = FULL_BRACKET.replace(line) { m ->
            val inner = m.groupValues[1]
            val hasLatin = inner.any { it.code < 128 && it.isLetter() }
            val keep = !hasLatin || inner.any { isCjk(it) || isKana(it) }
            if (keep) m.value else ""
        }
        return out.replace(Regex(" {2,}"), " ").trim()
    }

    /**
     * 清洗整篇文本。含 XML 标签的行原样跳过，避免破坏 TTML 的属性空格与结构。
     */
    fun clean(raw: String): String = raw.lines().joinToString("\n") { line ->
        if (line.contains('<') && line.contains('>')) line else cleanLine(line)
    }
}
