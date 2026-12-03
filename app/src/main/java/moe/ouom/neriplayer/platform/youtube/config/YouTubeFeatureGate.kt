/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.platform.youtube.config

import java.io.IOException

object YouTubeFeatureGate {
    @Volatile
    private var enabled = true

    fun isEnabled(): Boolean = enabled

    fun update(enabled: Boolean) {
        this.enabled = enabled
    }
}

class YouTubeFeatureDisabledException : IOException(
    "YouTube is disabled in settings"
)
