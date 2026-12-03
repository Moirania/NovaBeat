package com.novabeat.music.core.model

import androidx.compose.ui.graphics.Color

enum class Destination(val label: String) { HOME("首页"), DISCOVER("发现"), PODCAST("播客"), LIBRARY("音乐库") }
enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class MusicSource(val label: String) {
    LOCAL("本地"), NETEASE("网易云"), BILIBILI("B站"), BACKUP("备用"),
    CUSTOM("自定义"), MUSICFREE("插件"), YOUTUBE("YT Music"), SERVER("自建服务器")
}
enum class RepeatMode { OFF, ALL, ONE }
enum class LibraryTab(val label: String) {
    LIKED("我喜欢的歌曲"), PLAYLISTS("我的歌单"), SUBSCRIPTIONS("播客订阅"),
    DOWNLOADS("下载内容"), RECENT("最近播放"), LOCAL("本地音乐"), HISTORY("播放历史")
}
enum class SearchTarget(val label: String) { ALL("全部"), SONG("歌曲"), ARTIST("艺人"), ALBUM("专辑"), PLAYLIST("歌单"), PODCAST("播客"), HOST("主播") }

data class Track(
    val id: String,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val coverUrl: String = "",
    val url: String = "",
    val durationMs: Long = 0L,
    val source: MusicSource = MusicSource.LOCAL,
    val isLocal: Boolean = false,
    val lyric: String = "",
    val sample: Boolean = false,
)

data class Podcast(
    val id: String,
    val title: String,
    val author: String = "",
    val description: String = "",
    val coverUrl: String = "",
    val feedUrl: String = "",
    val category: String = "",
    val updated: String = "",
    val subscribed: Boolean = false,
    val sample: Boolean = false,
)

data class Episode(
    val id: String,
    val podcastId: String,
    val title: String,
    val podcastTitle: String = "",
    val author: String = "",
    val description: String = "",
    val coverUrl: String = "",
    val audioUrl: String = "",
    val durationMs: Long = 0L,
    val published: String = "",
    val progressMs: Long = 0L,
    val downloaded: Boolean = false,
    val sample: Boolean = false,
)

data class Playlist(val id: String, val name: String, val coverUrl: String = "", val trackIds: List<String> = emptyList())

/** 分类方块用语义角色色，不是随机渐变。 */
data class MusicCategory(val title: String, val query: String, val color: Color, val onColor: Color)

data class ChartGroup(val title: String, val tracks: List<Track>)

fun Long.asClock(): String {
    val total = this / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
