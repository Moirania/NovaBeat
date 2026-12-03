package com.novabeat.music.data.remote

import kotlinx.coroutines.Dispatchers
import com.novabeat.music.core.log.AppLog
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object Http {
    const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    fun https(url: String): String =
        if (url.startsWith("http://") && !url.contains("qqfun.cn")) "https://" + url.removePrefix("http://") else url

    /** 交给播放器的地址：只去掉空白。明文/HTTPS 由 PlaybackService 生成双候选后择优。 */
    fun playable(url: String): String = url.trim()

    /** 给一个 http 地址生成可回退的同站 https 版本；第三方小接口保持原样。 */
    fun httpsVariant(url: String): String? {
        val u = url.trim()
        if (!u.startsWith("http://") || u.contains("qqfun.cn")) return null
        return "https://" + u.removePrefix("http://")
    }

    suspend fun get(
        urlStr: String,
        headers: Map<String, String> = emptyMap(),
        postBody: String? = null,
        connectMs: Int = 8_000,
        readMs: Int = 12_000,
    ): String = withContext(Dispatchers.IO) {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = if (postBody == null) "GET" else "POST"
            conn.connectTimeout = connectMs
            conn.readTimeout = readMs
            conn.setRequestProperty("User-Agent", UA)
            conn.setRequestProperty("Accept", "application/json, text/plain, */*")
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            if (postBody != null) {
                conn.doOutput = true
                // 调用方传了 Content-Type 就尊重它：Innertube 需要 application/json。
                if (!headers.keys.any { it.equals("Content-Type", ignoreCase = true) }) {
                    conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                }
                conn.outputStream.use { it.write(postBody.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it)).use { r -> r.readText() } }.orEmpty()
            val host = runCatching { java.net.URI(urlStr).host }.getOrNull().orEmpty()
            AppLog.d("HTTP", "${if (postBody == null) "GET" else "POST"} $host → $code ${body.length}B")
            body
        } finally {
            conn.disconnect()
        }
    }

    suspend fun getJson(url: String, headers: Map<String, String> = emptyMap(), postBody: String? = null): JSONObject =
        runCatching { JSONObject(get(url, headers, postBody)) }.getOrDefault(JSONObject())

    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
