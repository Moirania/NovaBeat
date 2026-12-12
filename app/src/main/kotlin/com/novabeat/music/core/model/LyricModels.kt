package com.novabeat.music.core.model

/** 歌词来源格式。导入 / 导出共用一套枚举，见 LyricFormats。 */
enum class LyricFormat { LRC, TTML, VTT, QRC, YRC, KRC, PLAIN }

/** 用户可选的歌词水平对齐。 */
enum class LyricAlign { START, CENTER, END }

/** 用户可选的歌词动画预设。 */
enum class LyricAnimation(val label: String) {
    NONE("无"), LINE("整行淡入"), WORD("逐字同步"), KARAOKE("逐字擦亮"),
}

/**
 * 一个带时间的注音音节。TTML Ruby 允许一个基字对应多个带独立时间的假名，
 * 例如「所」对应「し」「ょ」两个音节。
 */
data class RubySyllable(val text: String, val startMs: Long = -1L, val endMs: Long = -1L)

/**
 * 歌词的最小显示单元。整行 String 的模型被替换成音节序列，
 * 逐字高亮、Ruby 注音、罗马音都挂在这一层。
 */
data class LyricSegment(
    val text: String,
    val startMs: Long = -1L,
    val endMs: Long = -1L,
    val ruby: List<RubySyllable> = emptyList(),
)

data class LyricLine(
    val startMs: Long,
    val endMs: Long = -1L,
    val segments: List<LyricSegment> = emptyList(),
    val translation: String = "",
    /** 逐行拉丁音译：TTML 音译轨优先，否则由汉字拼音 / 假名罗马字机械生成。 */
    val romaji: String = "",
    /** TTML 的 itunes:key，用于把翻译轨与音译轨归并到对应正文行。 */
    val key: String = "",
) {
    /** 给不需要逐字动画、SelectionContainer、复制与保存用的纯文本。 */
    val plainText: String get() = segments.joinToString("") { it.text }
    val rubyText: String get() = segments.joinToString("") { s ->
        if (s.ruby.isEmpty()) s.text else s.text + "(" + s.ruby.joinToString("") { it.text } + ")"
    }
}

data class LyricDocument(
    val format: LyricFormat,
    val lines: List<LyricLine>,
    val raw: String,
) {
    fun activeIndex(posMs: Long, fallback: Int = -1): Int =
        lines.indexOfLast { it.startMs <= posMs }.let { if (it >= 0) it else fallback }
}

fun emptyLyricDocument(raw: String = "") = LyricDocument(LyricFormat.PLAIN, emptyList(), raw)
