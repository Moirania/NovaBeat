/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.data.model.youtube.auth

const val YOUTUBE_MUSIC_ORIGIN: String = "https://music.youtube.com"

data class YouTubeAuthBundle(
    val cookieHeader: String = "",
    val cookies: Map<String, String> = emptyMap(),
    val authorization: String = "",
    val xGoogAuthUser: String = "",
    val origin: String = YOUTUBE_MUSIC_ORIGIN,
    val userAgent: String = "",
    val savedAt: Long = 0L
) {
    companion object
}

enum class YouTubeAuthState {
    Missing,
    Valid
}

data class YouTubeAuthHealth(
    val state: YouTubeAuthState = YouTubeAuthState.Missing,
    val savedAt: Long = 0L,
    val checkedAt: Long = 0L,
    val ageMs: Long = Long.MAX_VALUE,
    val loginCookieKeys: List<String> = emptyList(),
    val activeCookieKeys: List<String> = emptyList()
) {
    val shouldPromptRelogin: Boolean
        get() = false
}
