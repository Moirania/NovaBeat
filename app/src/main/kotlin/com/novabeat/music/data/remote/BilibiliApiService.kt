package com.novabeat.music.data.remote

import android.util.Log
import com.novabeat.music.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * 哔哩哔哩音源（补全实现，可真实播放）。
 *
 * 与旧版被删掉的实现不同，这里补齐了三件关键的事：
 * 1. WBI 签名：/x/web-interface/wbi/search/type 必须带 wts + w_rid，
 *    从 /x/web-interface/nav 取 img_key/sub_key 后按官方 mixinKeyEncTab 重排。
 * 2. buvid3 指纹：先请求 /x/frontend/finger/spi 拿匿名 Cookie，否则搜索接口风控 -412。
 * 3. 播放链路：view 取 cid → playurl(fnval=16) 取 dash.audio[0].baseUrl。
 *    注：B站 CDN 校验 Referer，ExoPlayer 侧已在 PlayerService 注入全局请求头。
 */
class BilibiliApiService(private val cookie: String = "") {

    companion object {
        private const val TAG = "BilibiliApi"
        private const val API = "https://api.bilibili.com"
        private const val REFERER = "https://www.bilibili.com/"
        private const val UA =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

        private val MIXIN_KEY_ENC_TAB = intArrayOf(
            46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
            27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
            37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
            22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52
        )

        @Volatile
        private var cachedMixinKey: String = ""
        @Volatile
        private var mixinKeyTime: Long = 0L
        @Volatile
        private var anonymousCookie: String = ""
    }

    private fun md5(input: String): String =
        MessageDigest.getInstance("MD5")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun baseHeaders(referer: String = REFERER): MutableMap<String, String> = mutableMapOf(
        "User-Agent" to UA,
        "Referer" to referer,
        "Accept" to "application/json, text/plain, */*",
        "Origin" to "https://www.bilibili.com"
    ).also {
        val c = listOf(cookie, anonymousCookie).filter { it.isNotBlank() }.joinToString("; ")
        if (c.isNotBlank()) it["Cookie"] = c
    }

    private fun request(
        urlStr: String,
        method: String = "GET",
        body: String? = null,
        referer: String = REFERER
    ): String {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            baseHeaders(referer).forEach { (k, v) -> conn.setRequestProperty(k, v) }
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            // 收集匿名 Cookie（buvid3 / buvid4）
            conn.getHeaderFields()["Set-Cookie"]?.forEach { line ->
                val kv = line.substringBefore(';')
                if (kv.startsWith("buvid3=") || kv.startsWith("buvid4=")) {
                    anonymousCookie = listOf(anonymousCookie, kv).filter { it.isNotBlank() }.joinToString("; ")
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { BufferedReader(InputStreamReader(it)).use(BufferedReader::readText) }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code: ${text.take(160)}")
            return text
        } finally {
            conn.disconnect()
        }
    }

    /** 取匿名指纹 Cookie，避免搜索接口 -412 风控 */
    private suspend fun ensureFingerprint() = withContext(Dispatchers.IO) {
        if (anonymousCookie.isNotBlank()) return@withContext
        runCatching {
            val json = JSONObject(request("$API/x/frontend/finger/spi"))
            val d = json.optJSONObject("data") ?: return@runCatching
            val b3 = d.optString("b_3", "")
            val b4 = d.optString("b_4", "")
            anonymousCookie = listOf(
                if (b3.isNotBlank()) "buvid3=$b3" else "",
                if (b4.isNotBlank()) "buvid4=$b4" else ""
            ).filter { it.isNotBlank() }.joinToString("; ")
            Log.d(TAG, "已获取匿名指纹 Cookie")
        }.onFailure { Log.w(TAG, "指纹获取失败: ${it.message}") }
    }

    /** WBI mixinKey，缓存 10 分钟 */
    private suspend fun mixinKey(): String = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (cachedMixinKey.isNotEmpty() && now - mixinKeyTime < 600_000L) return@withContext cachedMixinKey
        runCatching {
            val d = JSONObject(request("$API/x/web-interface/nav")).optJSONObject("data")
            val wbi = d?.optJSONObject("wbi_img") ?: return@runCatching
            fun keyOf(url: String) = url.substringAfterLast('/').substringBefore('.')
            val raw = keyOf(wbi.optString("img_url", "")) + keyOf(wbi.optString("sub_url", ""))
            if (raw.length >= 64) {
                cachedMixinKey = MIXIN_KEY_ENC_TAB.take(32).map { raw[it] }.joinToString("")
                mixinKeyTime = now
                Log.d(TAG, "WBI mixinKey 已更新")
            }
        }.onFailure { Log.w(TAG, "WBI key 获取失败: ${it.message}") }
        cachedMixinKey
    }

    /** 按 key 排序 + 值过滤特殊字符后签名 */
    private fun signedQuery(params: LinkedHashMap<String, String>, key: String): String {
        params["wts"] = (System.currentTimeMillis() / 1000L).toString()
        val sorted = params.toSortedMap()
        val query = sorted.entries.joinToString("&") { (k, v) ->
            val safe = v.filterNot { c -> c in "!'()*" }
            "$k=${URLEncoder.encode(safe, "UTF-8")}"
        }
        val wRid = md5(query + key)
        return "$query&w_rid=$wRid"
    }

    suspend fun searchMusic(keyword: String, page: Int = 1): List<BilibiliSong> =
        withContext(Dispatchers.IO) {
            ensureFingerprint()
            val key = mixinKey()
            val params = linkedMapOf(
                "search_type" to "video",
                "keyword" to keyword,
                "page" to page.toString(),
                "order" to "totalrank"
            )
            val query = if (key.isNotEmpty()) signedQuery(params, key) else
                params.entries.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
            val endpoints = listOf(
                "$API/x/web-interface/wbi/search/type?$query",
                // WBI 失败时回退到旧搜索接口
                "$API/x/web-interface/search/type?${
                    params.entries.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
                }"
            )
            for (url in endpoints) {
                runCatching {
                    val json = JSONObject(request(url))
                    if (json.optInt("code", -1) != 0) {
                        Log.w(TAG, "搜索返回 code=${json.optInt("code", -1)}")
                        return@runCatching
                    }
                    val result = json.optJSONObject("data")?.optJSONArray("result") ?: return@runCatching
                    val songs = mutableListOf<BilibiliSong>()
                    for (i in 0 until result.length()) {
                        val o = result.optJSONObject(i) ?: continue
                        val bvid = o.optString("bvid", "")
                        val title = o.optString("title", "")
                            .replace(Regex("<[^>]+>"), "")
                            .replace("&quot;", "\"")
                            .replace("&amp;", "&")
                        if (bvid.isBlank() || title.isBlank()) continue
                        val pic = o.optString("pic", "").let { if (it.startsWith("//")) "https:$it" else it }
                        songs.add(
                            BilibiliSong(
                                bvid = bvid,
                                title = title,
                                author = o.optString("author", "未知UP主"),
                                coverUrl = pic,
                                durationMs = parseDuration(o.optString("duration", "0:00"))
                            )
                        )
                    }
                    if (songs.isNotEmpty()) return@withContext songs
                }.onFailure { Log.w(TAG, "搜索端点失败: ${it.message}") }
            }
            emptyList()
        }

    /**
     * view → cid → playurl，返回**多个**可播放候选地址。
     *
     * 之前只取 dash.audio[0].baseUrl，实测部分视频该地址 403（ERROR_CODE_IO_BAD_HTTP_STATUS），
     * 而 backupUrl / 低码率流可用。这里把 baseUrl + 所有 backupUrl + durl 全部收集，
     * 由 PlayerService 在播放失败时自动逐个重试。
     */
    suspend fun getPlayUrls(bvid: String): List<String> = withContext(Dispatchers.IO) {
        ensureFingerprint()
        val videoReferer = "https://www.bilibili.com/video/$bvid/"
        val cid = runCatching {
            val data = JSONObject(request("$API/x/web-interface/view?bvid=$bvid", referer = videoReferer))
                .optJSONObject("data") ?: return@runCatching 0L
            data.optLong("cid", 0L).takeIf { it > 0 }
                ?: data.optJSONArray("pages")?.optJSONObject(0)?.optLong("cid", 0L) ?: 0L
        }.onFailure { Log.w(TAG, "取 cid 失败: ${it.message}") }.getOrDefault(0L)
        if (cid <= 0L) return@withContext emptyList()

        val candidates = linkedSetOf<String>()
        val endpoints = listOf(
            "$API/x/player/playurl?bvid=$bvid&cid=$cid&fnval=16&fnver=0&fourk=1",
            "$API/x/player/wbi/playurl?bvid=$bvid&cid=$cid&fnval=16&fnver=0&fourk=1",
            // 兜底：低清合流，至少能出声
            "$API/x/player/playurl?bvid=$bvid&cid=$cid&fnval=0&fnver=0&fourk=0"
        )
        for (url in endpoints) {
            runCatching {
                val json = JSONObject(request(url, referer = videoReferer))
                if (json.optInt("code", -1) != 0) return@runCatching
                val data = json.optJSONObject("data") ?: return@runCatching

                // dash 音频流：按码率分组，(id, url) 全部收集，baseUrl 与 backupUrl 都保留
                val audioPairs = mutableListOf<Pair<Int, String>>()
                data.optJSONObject("dash")?.optJSONArray("audio")?.let { audio ->
                    for (i in 0 until audio.length()) {
                        val a = audio.optJSONObject(i) ?: continue
                        val id = a.optInt("id", 0)
                        val primary = a.optString("baseUrl", "").ifBlank { a.optString("base_url", "") }
                        if (primary.startsWith("http")) audioPairs.add(id to primary)
                        a.optJSONArray("backupUrl")?.let { bu ->
                            for (j in 0 until bu.length()) {
                                val u = bu.optString(j, "")
                                if (u.startsWith("http")) audioPairs.add(id to u)
                            }
                        }
                        a.optJSONArray("backup_url")?.let { bu ->
                            for (j in 0 until bu.length()) {
                                val u = bu.optString(j, "")
                                if (u.startsWith("http")) audioPairs.add(id to u)
                            }
                        }
                    }
                }
                // 常用可匿名播放的 m4a 码率优先，杜比/无损(30250+)放后面，避免解码失败
                audioPairs
                    .sortedWith(compareBy<Pair<Int, String>> { if (it.first in 30200..30249) 0 else 1 }
                        .thenByDescending { it.first })
                    .forEach { candidates.add(it.second) }

                // 非 dash 合流回退
                data.optJSONArray("durl")?.let { durl ->
                    for (i in 0 until durl.length()) {
                        val u = durl.optJSONObject(i)?.optString("url", "") ?: ""
                        if (u.startsWith("http")) candidates.add(u)
                        durl.optJSONObject(i)?.optJSONArray("backup_url")?.let { bu ->
                            for (j in 0 until bu.length()) {
                                val bu2 = bu.optString(j, "")
                                if (bu2.startsWith("http")) candidates.add(bu2)
                            }
                        }
                    }
                }
            }.onFailure { Log.w(TAG, "取播放地址失败($url): ${it.message}") }
            if (candidates.isNotEmpty()) break
        }
        Log.d(TAG, "bvid=$bvid 解析到 ${candidates.size} 个候选播放地址")
        candidates.toList()
    }

    /** 兼容旧调用：取第一个候选 */
    suspend fun getPlayUrl(bvid: String): String = getPlayUrls(bvid).firstOrNull() ?: ""

    private fun parseDuration(value: String): Long = runCatching {
        val parts = value.split(":")
        when (parts.size) {
            2 -> (parts[0].toLong() * 60 + parts[1].toLong()) * 1000
            3 -> (parts[0].toLong() * 3600 + parts[1].toLong() * 60 + parts[2].toLong()) * 1000
            else -> 0L
        }
    }.getOrDefault(0L)

    fun withCookie(cookie: String): BilibiliApiService = BilibiliApiService(cookie)

    data class BilibiliSong(
        val bvid: String,
        val title: String,
        val author: String,
        val coverUrl: String = "",
        val durationMs: Long = 0
    ) {
        fun toSong(): Song = Song(
            id = "bili_$bvid",
            title = title,
            artist = author,
            album = "哔哩哔哩",
            coverUrl = coverUrl,
            url = "",
            durationMs = durationMs,
            format = "m4a",
            isLocal = false,
            source = "bilibili"
        )
    }
}
