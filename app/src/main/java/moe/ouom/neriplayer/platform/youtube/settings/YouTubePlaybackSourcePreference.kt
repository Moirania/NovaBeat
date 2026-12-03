/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.platform.youtube.settings

import java.util.Locale
import moe.ouom.neriplayer.data.model.youtube.playback.YouTubePlaybackSourcePreference

const val DEFAULT_YOUTUBE_PLAYBACK_SOURCE = "automatic"

object YouTubePlaybackSourcePreferencePolicy {
    fun normalize(value: String): String = fromStorage(value).storageValue

    fun fromStorage(value: String?): YouTubePlaybackSourcePreference {
        return when (value?.trim()?.lowercase(Locale.ROOT)) {
            YouTubePlaybackSourcePreference.Automatic.storageValue ->
                YouTubePlaybackSourcePreference.Automatic
            YouTubePlaybackSourcePreference.VisionOs.storageValue,
            "vision_os" -> YouTubePlaybackSourcePreference.VisionOs
            YouTubePlaybackSourcePreference.AndroidVr.storageValue,
            "androidvr" -> YouTubePlaybackSourcePreference.AndroidVr
            YouTubePlaybackSourcePreference.TvHtml5.storageValue ->
                YouTubePlaybackSourcePreference.TvHtml5
            YouTubePlaybackSourcePreference.WebCreator.storageValue,
            "creator" -> YouTubePlaybackSourcePreference.WebCreator
            YouTubePlaybackSourcePreference.WebRemix.storageValue ->
                YouTubePlaybackSourcePreference.WebRemix
            else -> YouTubePlaybackSourcePreference.Automatic
        }
    }
}
