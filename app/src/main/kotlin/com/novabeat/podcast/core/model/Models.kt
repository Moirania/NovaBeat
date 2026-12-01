package com.novabeat.podcast.core.model

/** 纯 Kotlin 模型，不含 Android 与 Compose 依赖，便于后续拆为独立模块。 */

data class Chapter(
    val startMs: Long,
    val title: String,
)

data class TranscriptLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

data class Podcast(
    val id: String,
    val title: String,
    val author: String,
    val cadence: String,
    val description: String,
    val coverTint: Long,
    val category: String,
    val subscriberCount: Int,
    val episodeCount: Int,
    val unplayedCount: Int,
    val subscribed: Boolean = false,
)

data class Episode(
    val id: String,
    val podcastId: String,
    val title: String,
    val publishDate: String,
    val durationMs: Long,
    val description: String,
    val positionMs: Long = 0L,
    val played: Boolean = false,
    val downloaded: Boolean = false,
    val chapters: List<Chapter> = emptyList(),
    val transcript: List<TranscriptLine> = emptyList(),
)

enum class Destination { HOME, SEARCH, LIBRARY, MINE }

enum class ContentType { MUSIC, PODCAST }

enum class ThemeMode { SYSTEM, DARK, LIGHT }

enum class LibraryFilter { SUBSCRIBED, DOWNLOADED, RECENT, QUEUE }

fun Long.asClock(): String {
    val total = this / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
