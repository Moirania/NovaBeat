package com.novabeat.music.core.model

/** UI 层枚举。歌曲实体直接复用 data.model.Song，不再另造一套。 */

enum class Destination { HOME, SEARCH, LIBRARY, MINE }

enum class ThemeMode { SYSTEM, DARK, LIGHT }

enum class LibraryFilter { ALL, LOCAL, DOWNLOADED, RECENT, QUEUE }

/** 搜索页「浏览全部」的音乐风格分类；点击后作为关键词发起真实搜索。 */
data class MusicCategory(
    val title: String,
    val color: androidx.compose.ui.graphics.Color,
    val onColor: androidx.compose.ui.graphics.Color,
    val query: String,
)

fun Long.asClock(): String {
    val total = this / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
