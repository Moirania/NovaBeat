/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.platform.youtube.api.auth

import moe.ouom.neriplayer.data.model.youtube.auth.YouTubeAuthAutoRefreshResult
import moe.ouom.neriplayer.data.model.youtube.auth.YouTubeAuthBundle
import moe.ouom.neriplayer.data.model.youtube.auth.YouTubeAuthHealth

interface YouTubeAuthProvider {
    fun getAuthOnce(): YouTubeAuthBundle
    fun getAuthHealthOnce(): YouTubeAuthHealth
}

interface YouTubeAuthRefresher {
    suspend fun refreshIfNeeded(reason: String, force: Boolean = false): YouTubeAuthAutoRefreshResult
}
