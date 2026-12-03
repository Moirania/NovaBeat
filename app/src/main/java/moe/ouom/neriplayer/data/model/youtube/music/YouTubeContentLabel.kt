/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.data.model.youtube.music

enum class YouTubeContentLabel(val explicit: Boolean, val musicVideo: Boolean, val cacheCode: Char) {
    EXPLICIT(true, false, 'e'),
    MUSIC_VIDEO(false, true, 'v'),
    EXPLICIT_MUSIC_VIDEO(true, true, 'b');

    companion object {
        fun fromName(name: String?): YouTubeContentLabel? = entries.firstOrNull { it.name == name }

        fun from(explicit: Boolean, musicVideo: Boolean): YouTubeContentLabel? = when {
            explicit && musicVideo -> EXPLICIT_MUSIC_VIDEO
            explicit -> EXPLICIT
            musicVideo -> MUSIC_VIDEO
            else -> null
        }
    }
}
