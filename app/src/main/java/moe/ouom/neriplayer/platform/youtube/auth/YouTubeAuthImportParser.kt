/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.platform.youtube.auth

import moe.ouom.neriplayer.data.model.youtube.auth.YOUTUBE_MUSIC_ORIGIN
import moe.ouom.neriplayer.data.model.youtube.auth.YouTubeAuthBundle
import moe.ouom.neriplayer.network.http.parsing.parseRawCookieText
import moe.ouom.neriplayer.network.http.parsing.parseRawHeaderText

private val YOUTUBE_IMPORT_HEADER_KEYS = setOf(
    "cookie",
    "authorization",
    "x-goog-authuser",
    "x-origin",
    "origin",
    "user-agent"
)

fun parseYouTubeAuthBundleFromRaw(
    raw: String,
    savedAt: Long = System.currentTimeMillis()
): YouTubeAuthBundle? {
    val normalizedRaw = raw.trim()
    if (normalizedRaw.isBlank()) {
        return null
    }

    val parsedHeaders = parseRawHeaderText(normalizedRaw)
        .filterKeys { it in YOUTUBE_IMPORT_HEADER_KEYS }
    if (parsedHeaders.isNotEmpty()) {
        val cookieHeader = parsedHeaders["cookie"].orEmpty()
        val cookies = parseRawCookieText(cookieHeader)
        if (cookies.isNotEmpty()) {
            return YouTubeAuthBundle(
                cookieHeader = cookieHeader,
                cookies = cookies,
                authorization = parsedHeaders["authorization"].orEmpty(),
                xGoogAuthUser = parsedHeaders["x-goog-authuser"].orEmpty(),
                origin = parsedHeaders["x-origin"].orEmpty()
                    .ifBlank { parsedHeaders["origin"].orEmpty() }
                    .ifBlank { YOUTUBE_MUSIC_ORIGIN },
                userAgent = parsedHeaders["user-agent"].orEmpty(),
                savedAt = savedAt
            )
        }
    }

    val parsedCookies = parseRawCookieText(normalizedRaw)
    if (parsedCookies.isEmpty()) {
        return null
    }
    return YouTubeAuthBundle(
        cookieHeader = parsedCookies.entries.joinToString("; ") { (key, value) -> "$key=$value" },
        cookies = parsedCookies,
        savedAt = savedAt
    )
}
