/*
 * 逐行移植自 NeriPlayer 的 ConditionalHttpDataSourceFactory.buildBiliDataSpec()
 * https://github.com/cwuom/NeriPlayer · GPL-3.0-or-later
 *
 * 上游这个类还依赖 BiliCookieRepository / YouTubeAuthRepository / TrafficStatsRepository /
 * ServerAwareHttpDataSource / ResumableChunkedHttpDataSource，整块搬进单模块工程编译不过。
 * 这里只保留 B站拉流分支，凭据改由 NovaBeat 的本地设置传入，其余逻辑与上游一致。
 *
 * 与旧 NovaBeat 实现的关键差别（也是日志里 *.bilivideo.com 全部 403 的根因）：
 *  1. 旧实现 setHttpRequestHeaders(h) 用新 map 覆盖，丢掉 Media3 生成的 Range 等头；
 *     上游用 LinkedHashMap(dataSpec.httpRequestHeaders) 保留后再注入。
 *  2. 上游 Referer 是 https://www.bilibili.com（无尾部斜杠）。
 *  3. 上游 UA 是 PC Chrome 124，而不是 Android Chrome 120。
 *  4. 上游会注入登录 Cookie，且仅 https + 非 Akamai 域携带。
 *  5. 流域名判定含 bilivideo.cn / mountaintoys.cn，旧实现只认含 "bili" 的域名。
 */
package moe.ouom.neriplayer.core.player.engine.datasource

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import moe.ouom.neriplayer.network.range.ResumableHttpRangeSupport
import moe.ouom.neriplayer.network.security.normalizeTrustedHost
import moe.ouom.neriplayer.platform.bilibili.api.stream.isBiliStreamHost
import moe.ouom.neriplayer.platform.bilibili.api.stream.isBiliStreamUrl

internal const val BILI_AKAMAI_HOST = "upos-hz-mirrorakam.akamaized.net"

object BiliStreamHeaders {

    const val BILI_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
        "AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/124.0.0.0 Safari/537.36"
    const val BILI_REFERER = "https://www.bilibili.com"
    private const val BILI_OVERSEAS_COS_HOST = "upos-sz-mirrorcosov.bilivideo.com"

    fun shouldInject(uri: Uri, host: String): Boolean =
        (uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("http", ignoreCase = true)) &&
            (host == BILI_AKAMAI_HOST || isBiliStreamHost(host) || isBiliStreamUrl(uri.toString()))

    /** 与上游 buildBiliDataSpec 一致：保留原头 → 注入 Referer/UA/Cookie → 海外 COS 补 Range。 */
    @UnstableApi
    fun build(dataSpec: DataSpec, host: String, cookieHeader: String): DataSpec {
        val headers = LinkedHashMap(dataSpec.httpRequestHeaders)
        headers["Referer"] = BILI_REFERER
        headers["User-Agent"] = BILI_USER_AGENT
        val allowCookies = dataSpec.uri.scheme.equals("https", ignoreCase = true) && host != BILI_AKAMAI_HOST
        if (!allowCookies) {
            headers.keys.removeAll { it.equals("Cookie", ignoreCase = true) }
        } else if (cookieHeader.isNotBlank()) {
            headers["Cookie"] = cookieHeader
        }

        // 海外 COS 会拒绝无 Range 的整段 GET；Media3 只为有偏移/长度的请求生成 Range。
        if (host == BILI_OVERSEAS_COS_HOST &&
            dataSpec.httpMethod == DataSpec.HTTP_METHOD_GET &&
            dataSpec.position == 0L &&
            dataSpec.length == C.LENGTH_UNSET.toLong() &&
            !ResumableHttpRangeSupport.hasExplicitRangeHeader(headers)
        ) {
            headers["Range"] = "bytes=0-"
        }

        return dataSpec.buildUpon()
            .setHttpRequestHeaders(headers)
            .build()
    }

    fun hostOf(uri: Uri): String = normalizeTrustedHost(uri.host)
}
