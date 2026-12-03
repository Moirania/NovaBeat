package com.novabeat.music.data.remote

import com.novabeat.music.core.log.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * 订阅索引与插件脚本的下载器。
 *
 * Gitee raw 对 Android 默认 UA / 无 Referer 的请求常返回 403 或被站点策略拒绝，
 * 所以统一带浏览器 UA + Referer；失败时自动切到 raw.gitusercontent.com 镜像再试一次。
 * 返回体与 HTTP 状态一起回传，便于「连接测试」把失败点显示给用户。
 */
object MfFetch {

    const val BROWSER_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    data class Result(val body: String = "", val code: Int = 0, val error: String = "", val url: String = "") {
        val ok: Boolean get() = code in 200..299 && body.isNotBlank()
    }

    private fun headers(referer: String): Map<String, String> = mapOf(
        "User-Agent" to BROWSER_UA,
        "Accept" to "application/json, text/javascript, text/plain, */*",
        "Referer" to referer,
    )

    /** gitee.com/<o>/<r>/raw/<branch>/... -> raw.gitusercontent.com/<o>/<r>/<branch>/... */
    fun mirror(url: String): String? = runCatching {
        val u = URL(url)
        if (!u.host.equals("gitee.com", true)) return null
        val m = Regex("^/([^/]+)/([^/]+)/raw/(.+)").find(u.path) ?: return null
        "https://raw.gitusercontent.com/${m.groupValues[1]}/${m.groupValues[2]}/${m.groupValues[3]}" +
            (u.query?.let { "?$it" }.orEmpty())
    }.getOrNull()

    private fun once(url: String, referer: String, timeoutMs: Int): Result {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                headers(referer).forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let {
                java.io.BufferedReader(java.io.InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
            }.orEmpty()
            Result(body, code, if (code !in 200..299) "HTTP $code" else "", url)
        } catch (e: Exception) {
            Result("", 0, e.message?.take(160) ?: "网络异常", url)
        } finally { conn?.disconnect() }
    }

    suspend fun get(urlRaw: String, referer: String = "https://gitee.com/",
                    timeoutMs: Int = 12_000): Result = withContext(Dispatchers.IO) {
        val url = urlRaw.filter { !it.isWhitespace() }
        val first = once(url, referer, timeoutMs)
        AppLog.d("MF.FETCH", "$url → ${first.code} ${first.body.length}B ${first.error}")
        if (first.ok) return@withContext first
        val alt = mirror(url)
        if (alt == null) return@withContext first
        val second = once(alt, "https://github.com/", timeoutMs)
        AppLog.d("MF.FETCH", "镜像 $alt → ${second.code} ${second.body.length}B ${second.error}")
        if (second.ok) second else first.copy(
            error = "${first.error.ifBlank { "空响应" }}；镜像也失败：${second.error.ifBlank { "HTTP ${second.code}" }}"
        )
    }
}
