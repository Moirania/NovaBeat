/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.data.model.youtube.auth

data class YouTubeBootstrapSessionState(
    val origin: String = "",
    val loggedIn: Boolean = false,
    val sessionIndex: String = "",
    val delegatedSessionId: String = "",
    val userSessionId: String = ""
) {
    fun hasLiveSessionSignal(): Boolean {
        return loggedIn ||
            delegatedSessionId.isNotBlank() ||
            userSessionId.isNotBlank()
    }
}
