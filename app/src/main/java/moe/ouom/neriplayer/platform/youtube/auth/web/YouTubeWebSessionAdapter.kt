/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.platform.youtube.auth.web

import android.webkit.CookieManager
import moe.ouom.neriplayer.platform.youtube.api.auth.YouTubeCookieSupport
import moe.ouom.neriplayer.platform.youtube.api.potoken.YouTubeWebSession
import moe.ouom.neriplayer.network.weblogin.ForegroundWebLoginGuard

internal object YouTubeWebSessionAdapter : YouTubeWebSession {
    override val isForegroundLoginActive: Boolean
        get() = ForegroundWebLoginGuard.isActive

    override val foregroundLoginSkipReason: String
        get() = ForegroundWebLoginGuard.SKIP_REASON

    override fun applyAuthCookies(cookieManager: CookieManager, cookies: Map<String, String>) {
        applyYouTubeWebCookies(
            cookieManager = cookieManager,
            cookies = cookies,
            urls = YouTubeCookieSupport.webCookieReadUrls,
            skipExisting = true,
            includeConsentCookie = true
        )
    }
}
