/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.platform.youtube.api.playback

import moe.ouom.neriplayer.data.model.youtube.playback.YouTubePlaybackSourcePreference

internal enum class YouTubePlayerClientSource {
    VISION_OS,
    ANDROID_VR,
    WEB_REMIX,
    TV_HTML5,
    WEB_CREATOR,
    TV_HTML5_LEGACY
}

internal fun resolveYouTubePlayerClientOrder(
    preference: YouTubePlaybackSourcePreference,
    preferAuthenticatedWebPlayback: Boolean = false
): List<YouTubePlayerClientSource> {
    val anonymousAutomaticOrder = listOf(
        YouTubePlayerClientSource.VISION_OS,
        YouTubePlayerClientSource.ANDROID_VR,
        YouTubePlayerClientSource.WEB_REMIX,
        YouTubePlayerClientSource.TV_HTML5,
        YouTubePlayerClientSource.WEB_CREATOR,
        YouTubePlayerClientSource.TV_HTML5_LEGACY
    )
    // 登录态先走可携带 cookie 和 GVS PoToken 的 WEB_REMIX，但保留匿名客户端作为最后回退
    val automaticOrder = if (preferAuthenticatedWebPlayback) {
        listOf(
            YouTubePlayerClientSource.WEB_REMIX,
            YouTubePlayerClientSource.TV_HTML5,
            YouTubePlayerClientSource.WEB_CREATOR,
            YouTubePlayerClientSource.TV_HTML5_LEGACY,
            YouTubePlayerClientSource.VISION_OS,
            YouTubePlayerClientSource.ANDROID_VR
        )
    } else {
        anonymousAutomaticOrder
    }
    val preferred = when (preference) {
        YouTubePlaybackSourcePreference.Automatic -> null
        YouTubePlaybackSourcePreference.VisionOs -> YouTubePlayerClientSource.VISION_OS
        YouTubePlaybackSourcePreference.AndroidVr -> YouTubePlayerClientSource.ANDROID_VR
        YouTubePlaybackSourcePreference.WebRemix -> YouTubePlayerClientSource.WEB_REMIX
        YouTubePlaybackSourcePreference.TvHtml5 -> YouTubePlayerClientSource.TV_HTML5
        YouTubePlaybackSourcePreference.WebCreator -> YouTubePlayerClientSource.WEB_CREATOR
    }
    return if (preferred == null) {
        automaticOrder
    } else {
        listOf(preferred) + automaticOrder.filterNot { it == preferred }
    }
}

fun shouldUseAnonymousYouTubeNewPipeFallback(hasLoginCookies: Boolean): Boolean {
    return !hasLoginCookies
}
