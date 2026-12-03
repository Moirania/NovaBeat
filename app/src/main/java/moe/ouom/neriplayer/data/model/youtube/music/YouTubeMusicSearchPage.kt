/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.data.model.youtube.music

data class YouTubeMusicSearchCursor(
    val token: String,
    val locale: YouTubeMusicRequestLocale,
    val visitedTokens: Set<String>
)

data class YouTubeMusicSearchPage<T>(
    val items: List<T>,
    val next: YouTubeMusicSearchCursor? = null
)
