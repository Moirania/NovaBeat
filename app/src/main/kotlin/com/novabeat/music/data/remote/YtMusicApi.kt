package com.novabeat.music.data.remote

import com.novabeat.music.core.log.AppLog
import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/*
 * YouTube Music 音源：协议、端点、客户端常量与搜索 params 取自 NeriPlayer 源码
 * （https://github.com/cwuom/NeriPlayer · GPL-3.0 · 原作者 cwuom / ouom）：
 *   YouTubeMusicClient.kt / YouTubeMusicRequestContext.kt / YouTubeRequestSupport.kt
 *
 * 完整实现是 113 个 Kotlin 文件、跨 6 个模块（Innertube 页面解析、poToken、
 * EJS challenge、NewPipe 回退、HLS 与缓存）。这里移植的是「bootstrap → search →
 * player 直链」这一条最小可用链路：来源、常量与请求体与上游一致，复杂解析与
 * 签名求解未移植，因此部分曲目会明确提示「需要 poToken / 签名」而不是假装有直链。
 *
 * 账号会话由用户在 WebView 里登录或手动粘贴 Cookie 获得，仅存本机、仅用于请求头，
 * 不提供规避付费、DRM 或地区限制的方案。
 */
class YtMusicApi {
    companion object {
        private const val ORIGIN = "https://music.youtube.com"
        private const val CLIENT_NAME = "WEB_REMIX"
        private const val CLIENT_NAME_NUM = "67"
        // NeriPlayer: YouTubeMusicRequestContext.kt / YouTubeMusicSearchParams.SONGS
        private const val SONGS_PARAMS = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"
        private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    }

    data class Boot(val key: String, val version: String, val visitor: String, val loggedIn: Boolean)

    @Volatile private var boot: Boot? = null
    @Volatile private var bootAt = 0L

    private fun field(html: String, name: String): String {
        // ytcfg 字段可能是 "KEY":"value" / "KEY": "value" / KEY:"value" 三种形态
        val r = Regex("""["']?${Regex.escape(name)}["']?\s*:\s*"([^"\\]*(?:\\.[^"\\]*)*)${'"'}""")
        return r.find(html)?.groupValues?.get(1)?.replace("\\u0026", "&").orEmpty()
    }

    /** 抓首页 ytcfg：API key / client version / visitor data，10 分钟缓存。 */
    private suspend fun bootstrap(cookie: String, force: Boolean = false): Boot = withContext(Dispatchers.IO) {
        boot?.takeIf { !force && System.currentTimeMillis() - bootAt < 600_000L }?.let { return@withContext it }
        val h = buildMap {
            put("User-Agent", UA)
            put("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
            if (cookie.isNotBlank()) put("Cookie", cookie)
        }
        val html = Http.get("$ORIGIN/", h, connectMs = 6_000, readMs = 10_000)
        if (html.isBlank()) throw IllegalStateException("YouTube Music 首页无响应（该地区可能无法访问）")
        val key = field(html, "INNERTUBE_API_KEY").ifBlank { field(html, "API_KEY") }
        val ver = field(html, "INNERTUBE_CLIENT_VERSION").ifBlank { "1.20250310.01.00" }
        val visitor = field(html, "VISITOR_DATA")
        if (key.isBlank()) throw IllegalStateException("取不到 Innertube API key，检查网络或 Cookie")
        val b = Boot(key, ver, visitor, html.contains("\"LOGGED_IN\":true") || html.contains("LOGGED_IN:true"))
        boot = b; bootAt = System.currentTimeMillis()
        AppLog.i("YTM", "bootstrap ok clientVersion=$ver loggedIn=${b.loggedIn}")
        b
    }

    private fun headers(b: Boot, cookie: String) = buildMap {
        put("User-Agent", UA)
        put("Content-Type", "application/json")
        put("Accept", "application/json")
        put("Origin", ORIGIN)
        put("X-Origin", ORIGIN)
        put("Referer", "$ORIGIN/")
        put("X-YouTube-Client-Name", CLIENT_NAME_NUM)
        put("X-YouTube-Client-Version", b.version)
        if (b.visitor.isNotBlank()) put("X-Goog-Visitor-Id", b.visitor)
        if (cookie.isNotBlank()) put("Cookie", cookie)
    }

    private fun context(b: Boot) = JSONObject().put("client", JSONObject()
        .put("clientName", CLIENT_NAME).put("clientVersion", b.version)
        .put("hl", "zh-CN").put("gl", "CN"))

    /** 收集所有 musicResponsiveListItemRenderer，忽略层层嵌套的 shelf / section。 */
    private fun collectItems(node: Any?, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicResponsiveListItemRenderer")?.let { out += it }
                val it = node.keys()
                while (it.hasNext()) collectItems(node.opt(it.next()), out)
            }
            is JSONArray -> for (i in 0 until node.length()) collectItems(node.opt(i), out)
        }
    }

    private fun columnText(item: JSONObject, index: Int): String {
        val cols = item.optJSONArray("flexColumns") ?: return ""
        val c = cols.optJSONObject(index)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?: return ""
        val runs = c.optJSONObject("text")?.optJSONArray("runs") ?: return c.optJSONObject("text")?.optString("simpleText").orEmpty()
        return (0 until runs.length()).joinToString("") { i -> runs.optJSONObject(i)?.optString("text").orEmpty() }
    }

    suspend fun search(keyword: String, cookie: String): List<Track> = withContext(Dispatchers.IO) {
        runCatching {
            val b = bootstrap(cookie)
            val body = JSONObject()
                .put("context", context(b))
                .put("query", keyword)
                .put("params", SONGS_PARAMS)
                .toString()
            val raw = Http.get(
                "$ORIGIN/youtubei/v1/search?prettyPrint=false&key=${b.key}",
                headers(b, cookie), body, connectMs = 6_000, readMs = 10_000)
            if (raw.isBlank()) return@withContext emptyList()
            val items = mutableListOf<JSONObject>()
            collectItems(JSONObject(raw), items)
            items.mapNotNull { item ->
                // videoId 常藏在 watchEndpoint / playlistPanelVideoRenderer / navigationEndpoint
                val vid = Regex(""""videoId"\s*:\s*"([A-Za-z0-9_-]{11})${'"'}""")
                    .find(item.toString())?.groupValues?.get(1).orEmpty()
                if (vid.isBlank()) return@mapNotNull null
                val title = columnText(item, 0)
                if (title.isBlank()) return@mapNotNull null
                val artist = columnText(item, 1)
                val cover = Regex(""""url"\s*:\s*"(https:[^"\\]+)${'"'}""").find(item.toString())
                    ?.groupValues?.get(1)?.replace("\\u0026", "&").orEmpty()
                Track(
                    id = "ytm_$vid",
                    title = title,
                    artist = artist,
                    coverUrl = cover,
                    source = MusicSource.YOUTUBE,
                )
            }.distinctBy { it.id }.take(20)
        }.onFailure { AppLog.w("YTM", "search「$keyword」失败：${it.message}") }.getOrDefault(emptyList())
    }

    /** player 接口取音频直链；需要 poToken / signatureCipher 的会明确失败，不伪造地址。 */
    suspend fun resolveUrls(id: String, cookie: String): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            val vid = id.removePrefix("ytm_")
            val b = bootstrap(cookie)
            val body = JSONObject()
                .put("context", context(b))
                .put("videoId", vid)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true)
                .put("playbackContext", JSONObject().put("contentPlaybackContext",
                    JSONObject().put("html5Preference", "HTML5_PREF_WANTS")))
                .toString()
            val raw = Http.get(
                "$ORIGIN/youtubei/v1/player?prettyPrint=false&key=${b.key}",
                headers(b, cookie), body, connectMs = 6_000, readMs = 10_000)
            if (raw.isBlank()) return@withContext emptyList()
            val root = JSONObject(raw)
            val status = root.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
            if (status.isNotBlank() && status != "OK") {
                val reason = root.optJSONObject("playabilityStatus")?.optString("reason").orEmpty()
                AppLog.w("YTM", "player $vid 状态=$status $reason")
                return@withContext emptyList()
            }
            val formats = root.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")
                ?: root.optJSONObject("streamingData")?.optJSONArray("formats")
                ?: return@withContext emptyList()
            val urls = mutableListOf<String>()
            for (i in 0 until formats.length()) {
                val f = formats.optJSONObject(i) ?: continue
                if (!f.optString("mimeType").startsWith("audio/")) continue
                val u = f.optString("url")
                if (u.startsWith("http")) urls += u
                else if (f.optString("signatureCipher").isNotBlank())
                    AppLog.d("YTM", "$vid 音频需要签名解密（上游 EJS/poToken 链路未移植）")
            }
            urls.distinct()
        }.onFailure { AppLog.w("YTM", "player 取流失败：${it.message}") }.getOrDefault(emptyList())
    }

    /**
     * 手动粘贴 Cookie 的解析：沿用 NeriPlayer YouTubeAuthImportParser 的字段口径
     * （cookie / x-goog-authuser / user-agent / origin），多余字段丢弃。
     */
    fun parseCookie(raw: String): String {
        val t = raw.trim()
        if (t.isBlank()) return ""
        val cookieLine = t.lines().firstOrNull { it.trim().startsWith("cookie:", ignoreCase = true) }
            ?.substringAfter(':', "").orEmpty()
        val body = cookieLine.ifBlank { t }
        return body.split(';').map { it.trim() }
            .filter { it.contains('=') && !it.startsWith("#") }
            .joinToString("; ")
    }
}
