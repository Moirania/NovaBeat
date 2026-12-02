package com.novabeat.music.data.lyrics

/**
 * 假名 → 罗马字（修订 Hepburn）的机械转写表。
 *
 * 如实说明：这不是日文形态分析，也不做汉字读音推断。只有歌词里已经存在的
 * 假名（或 TTML Ruby 的注音）能被转写；汉字本身不会被自动读出来。
 * 长音「ー」与促音「っ」按常见规则简化处理，不保证与歌手实际唱法一致。
 */
private val KANA: Map<String, String> = mapOf(
    "きゃ" to "kya", "きゅ" to "kyu", "きょ" to "kyo", "ぎゃ" to "gya", "ぎゅ" to "gyu", "ぎょ" to "gyo",
    "しゃ" to "sha", "しゅ" to "shu", "しょ" to "sho", "じゃ" to "ja", "じゅ" to "ju", "じょ" to "jo",
    "ちゃ" to "cha", "ちゅ" to "chu", "ちょ" to "cho", "ぢゃ" to "ja", "ぢゅ" to "ju", "ぢょ" to "jo",
    "にゃ" to "nya", "にゅ" to "nyu", "にょ" to "nyo", "ひゃ" to "hya", "ひゅ" to "hyu", "ひょ" to "hyo",
    "びゃ" to "bya", "びゅ" to "byu", "びょ" to "byo", "ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo",
    "みゃ" to "mya", "みゅ" to "myu", "みょ" to "myo", "りゃ" to "rya", "りゅ" to "ryu", "りょ" to "ryo",
    "ふぁ" to "fa", "ふぃ" to "fi", "ふぇ" to "fe", "ふぉ" to "fo", "うぃ" to "wi", "うぇ" to "we", "うぉ" to "wo",
    "ヴぁ" to "va", "ヴぃ" to "vi", "ヴぇ" to "ve", "ヴぉ" to "vo", "ヴ" to "vu",
    "キャ" to "kya", "キュ" to "kyu", "キョ" to "kyo", "ギャ" to "gya", "ギュ" to "gyu", "ギョ" to "gyo",
    "シャ" to "sha", "シュ" to "shu", "ショ" to "sho", "ジャ" to "ja", "ジュ" to "ju", "ジョ" to "jo",
    "チャ" to "cha", "チュ" to "chu", "チョ" to "cho", "ヂャ" to "ja", "ヂュ" to "ju", "ヂョ" to "jo",
    "ニャ" to "nya", "ニュ" to "nyu", "ニョ" to "nyo", "ヒャ" to "hya", "ヒュ" to "hyu", "ヒョ" to "hyo",
    "ビャ" to "bya", "ビュ" to "byu", "ビョ" to "byo", "ピャ" to "pya", "ピュ" to "pyu", "ピョ" to "pyo",
    "ミャ" to "mya", "ミュ" to "myu", "ミョ" to "myo", "リャ" to "rya", "リュ" to "ryu", "リョ" to "ryo",
    "ファ" to "fa", "フィ" to "fi", "フェ" to "fe", "フォ" to "fo", "ウィ" to "wi", "ウェ" to "we", "ウォ" to "wo",
    "あ" to "a", "い" to "i", "う" to "u", "え" to "e", "お" to "o",
    "か" to "ka", "き" to "ki", "く" to "ku", "け" to "ke", "こ" to "ko",
    "が" to "ga", "ぎ" to "gi", "ぐ" to "gu", "げ" to "ge", "ご" to "go",
    "さ" to "sa", "し" to "shi", "す" to "su", "せ" to "se", "そ" to "so",
    "ざ" to "za", "じ" to "ji", "ず" to "zu", "ぜ" to "ze", "ぞ" to "zo",
    "た" to "ta", "ち" to "chi", "つ" to "tsu", "て" to "te", "と" to "to",
    "だ" to "da", "ぢ" to "ji", "づ" to "zu", "で" to "de", "ど" to "do",
    "な" to "na", "に" to "ni", "ぬ" to "nu", "ね" to "ne", "の" to "no",
    "は" to "ha", "ひ" to "hi", "ふ" to "fu", "へ" to "he", "ほ" to "ho",
    "ば" to "ba", "び" to "bi", "ぶ" to "bu", "べ" to "be", "ぼ" to "bo",
    "ぱ" to "pa", "ぴ" to "pi", "ぷ" to "pu", "ぺ" to "pe", "ぽ" to "po",
    "ま" to "ma", "み" to "mi", "む" to "mu", "め" to "me", "も" to "mo",
    "や" to "ya", "ゆ" to "yu", "よ" to "yo",
    "ら" to "ra", "り" to "ri", "る" to "ru", "れ" to "re", "ろ" to "ro",
    "わ" to "wa", "を" to "wo", "ん" to "n", "っ" to "", "ゃ" to "ya", "ゅ" to "yu", "ょ" to "yo",
    "ア" to "a", "イ" to "i", "ウ" to "u", "エ" to "e", "オ" to "o",
    "カ" to "ka", "キ" to "ki", "ク" to "ku", "ケ" to "ke", "コ" to "ko",
    "ガ" to "ga", "ギ" to "gi", "グ" to "gu", "ゲ" to "ge", "ゴ" to "go",
    "サ" to "sa", "シ" to "shi", "ス" to "su", "セ" to "se", "ソ" to "so",
    "ザ" to "za", "ジ" to "ji", "ズ" to "zu", "ゼ" to "ze", "ゾ" to "zo",
    "タ" to "ta", "チ" to "chi", "ツ" to "tsu", "テ" to "te", "ト" to "to",
    "ダ" to "da", "ヂ" to "ji", "ヅ" to "zu", "デ" to "de", "ド" to "do",
    "ナ" to "na", "ニ" to "ni", "ヌ" to "nu", "ネ" to "ne", "ノ" to "no",
    "ハ" to "ha", "ヒ" to "hi", "フ" to "fu", "ヘ" to "he", "ホ" to "ho",
    "バ" to "ba", "ビ" to "bi", "ブ" to "bu", "ベ" to "be", "ボ" to "bo",
    "パ" to "pa", "ピ" to "pi", "プ" to "pu", "ペ" to "pe", "ポ" to "po",
    "マ" to "ma", "ミ" to "mi", "ム" to "mu", "メ" to "me", "モ" to "mo",
    "ヤ" to "ya", "ユ" to "yu", "ヨ" to "yo",
    "ラ" to "ra", "リ" to "ri", "ル" to "ru", "レ" to "re", "ロ" to "ro",
    "ワ" to "wa", "ヲ" to "wo", "ン" to "n", "ッ" to "", "ャ" to "ya", "ュ" to "yu", "ョ" to "yo",
    "ぁ" to "a", "ぃ" to "i", "ぅ" to "u", "ぇ" to "e", "ぉ" to "o",
    "ァ" to "a", "ィ" to "i", "ゥ" to "u", "ェ" to "e", "ォ" to "o",
    "。" to ".", "、" to ",", "「" to "\"", "」" to "\"", "・" to " ", "ー" to "",
)

/** 把含假名的文本转成罗马字。汉字、拉丁字母与标点原样保留。 */
fun toRomaji(input: String): String {
    if (input.isBlank()) return ""
    val out = StringBuilder()
    var i = 0
    var pendingSmallTsu = false
    var lastVowel = ""
    while (i < input.length) {
        val c = input[i]
        if (c == 'っ' || c == 'ッ') { pendingSmallTsu = true; i++; continue }
        if (c == 'ー') {
            if (lastVowel.isNotEmpty()) out.append(lastVowel)
            i++; continue
        }
        val two = if (i + 1 < input.length) input.substring(i, i + 2) else ""
        val hit = if (two.isNotEmpty() && KANA.containsKey(two)) two to KANA.getValue(two)
        else c.toString().let { if (KANA.containsKey(it)) it to KANA.getValue(it) else null }
        if (hit != null) {
            var r = hit.second
            if (pendingSmallTsu && r.isNotEmpty()) {
                // 促音：双写下一个辅音（ち→tchi、し→sshi 等按 Hepburn 简化为 t/s）
                val first = r.first()
                r = when (first) {
                    'c' -> "t" + r
                    's' -> "s" + r
                    else -> first + r
                }
                pendingSmallTsu = false
            }
            if (r.isEmpty()) {
                // 长音或单独的小假名：不输出
            } else {
                if (out.isNotEmpty() && out.last() != ' ' && r.first().isLetter() &&
                    !out.endsWith(' ') && out.last().isLetter() && shouldSpace(out, r)
                ) out.append(' ')
                out.append(r)
                lastVowel = r.lastOrNull()?.takeIf { it in "aeiou" }?.toString().orEmpty()
            }
            i += hit.first.length
        } else {
            if (pendingSmallTsu) { pendingSmallTsu = false }
            if (c == ' ' || c == '\n') {
                if (out.isNotEmpty() && out.last() != ' ') out.append(' ')
            } else out.append(c)
            lastVowel = ""
            i++
        }
    }
    return out.trim().replace(Regex(" {2,}"), " ")
}

private fun shouldSpace(sb: StringBuilder, next: String): Boolean {
    // 相邻两个假名转写之间加空格，避免 "a i u" 糊成 "aiu" 后无法回读；
    // 汉字与假名边界不加空格，保持歌词可读性。
    val prev = sb.lastOrNull() ?: return false
    return prev.isLowerCase() && next.first().isLowerCase()
}


// ---------------------------------------------------------------- 拉丁音译

/** ICU Han-Latin：汉字转带声调拼音；Latin-ASCII 去变音符号。Android 7（API 24）起可用。 */
private val HAN_LATIN: android.icu.text.Transliterator? by lazy {
    runCatching { android.icu.text.Transliterator.getInstance("Han-Latin; Latin-ASCII") }.getOrNull()
        ?: runCatching { android.icu.text.Transliterator.getInstance("Han-Latin") }.getOrNull()
}

private fun isCjk(c: Char): Boolean = c.code in 0x3400..0x9FFF || c.code in 0xF900..0xFAFF
private fun isKana(c: Char): Boolean = c.code in 0x3040..0x30FF || c.code in 0x31F0..0x31FF ||
    c.code in 0xFF66..0xFF9D || c == 'ー' || c == '々' || c == '〆' || c == 'ヶ'

private fun hanPinyin(c: Char): String {
    val t = HAN_LATIN ?: return ""
    val out = runCatching { t.transliterate(c.toString()) }.getOrDefault("").let {
        java.text.Normalizer.normalize(it, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
    }
    return out.filter { it.isLetterOrDigit() }
}

/**
 * 逐行拉丁音译：中文汉字走 ICU 拼音，日文假名走修订 Hepburn 罗马字，拉丁字母原样保留。
 * 输出为全大写、词间空格，与「歌词下方一行音译」的排版一致。
 *
 * 如实说明：汉字的拼音取 Unihan 普通话读音，不是日语训读 / 音读；日文汉字的正确读音
 * 只能来自 TTML 注音轨或用户手写。ICU 转写表缺失时该字会被跳过，不会编造读音。
 */
fun toLatinTranslit(input: String): String {
    if (input.isBlank()) return ""
    val out = StringBuilder()
    var i = 0
    while (i < input.length) {
        val c = input[i]
        when {
            isCjk(c) -> {
                val p = hanPinyin(c)
                if (p.isNotEmpty()) out.append(p).append(' ')
                i++
            }
            isKana(c) -> {
                var j = i
                while (j < input.length && isKana(input[j])) j++
                val r = toRomaji(input.substring(i, j))
                if (r.isNotBlank()) out.append(r).append(' ')
                i = j
            }
            c.isWhitespace() -> {
                if (out.isNotEmpty() && !out.endsWith(' ')) out.append(' ')
                i++
            }
            c.isLetterOrDigit() && c.code < 128 -> { out.append(c); i++ }
            else -> i++ // 标点不进音译行
        }
    }
    return out.toString().uppercase().replace(Regex(" {2,}"), " ").trim()
}
