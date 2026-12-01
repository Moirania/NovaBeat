package com.novabeat.music.data.remote

import android.util.Log
import com.novabeat.music.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 备用音源 —— 按用户提供的 QQ 插件源码（main.txt）里的 `diang` 协议接入。
 *
 * 协议（从源码 738-798 / 1774-1797 / 2119-2147 行提取）：
 *   BASE = http://qqfun.cn/api/            （源码里 Base64: aHR0cDovL3FxZnVuLmNuL2FwaS8）
 *   搜索  GET  {BASE}diang?{plat}={关键词}          plat = qq | wy | kg
 *         → {"code":0,"data":[{"song":"..","singer":"..","cover":".."}, ...]}
 *   取链接 GET  {BASE}diang?{plat}={关键词}&n={序号}  序号从 1 开始
 *         → {"code":0,"data":{"song":"..","singer":"..","music":"<mp3>","cover":"..","quality":".."}}
 *   qq = QQ音乐，wy = 网易云，kg = 酷狗
 *
 * 说明：这是第三方公开接口、HTTP 明文，可用性与合规性由服务方决定，
 * 应用只做客户端解析，不内置任何账号或密钥。BASE 可在「我的」里自行替换。
 */
class BackupMusicApiService(private val baseUrl: String = DEFAULT_BASE) {

    companion object {
        private const val TAG = "BackupMusic"
        const val DEFAULT_BASE = "http://qqfun.cn/api/"
        private const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

        /** 图片地址补协议；第三方图床可能不支持 https，不做强制升级 */
        fun normalize(u: String): String {
            val s = u.trim()
            if (s.startsWith("//")) return "https:$s"
            if (s.startsWith("http://") || s.startsWith("https://")) return s
            return if (s.isBlank()) "" else "https://$s"
        }
    }

    /** 三个可用平台，对应源码里的 platKeys */
    enum class Platform(val key: String, val label: String) {
        QQ("qq", "QQ音乐"),
        WY("wy", "网易云"),
        KG("kg", "酷狗")
    }

    data class BackupSong(
        val index: Int,
        val keyword: String,
        val platform: String,
        val title: String,
        val artist: String,
        val coverUrl: String,
        val lrc: String = ""
    ) {
        fun toSong(): Song = Song(
            id = "backup_${platform}_${keyword}_$index",
            title = title,
            artist = artist,
            album = when (platform) {
                "qq" -> "QQ音乐"
                "wy" -> "网易云"
                else -> "酷狗音乐"
            },
            coverUrl = BackupMusicApiService.normalize(coverUrl),
            url = "",
            durationMs = 0,
            format = "mp3",
            source = "backup"
        )
    }

    private fun endpoint(): String {
        val b = baseUrl.trim()
        return if (b.endsWith("/")) b else "$b/"
    }

    private fun httpGet(urlStr: String): String {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 12_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", UA)
            conn.setRequestProperty("Accept", "application/json, text/plain, */*")
            conn.instanceFollowRedirects = true
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
            if (code !in 200..299) {
                Log.w(TAG, "HTTP $code @ ${urlStr.take(90)}")
                return ""
            }
            return text
        } finally {
            conn.disconnect()
        }
    }

    private fun ok(json: JSONObject): Boolean {
        val c = json.optInt("code", -1)
        return c == 0 || c == 200 || c == 1
    }

    private fun firstString(o: JSONObject, vararg keys: String): String {
        for (k in keys) {
            val v = o.optString(k, "")
            if (v.isNotBlank() && v != "null") return v
        }
        return ""
    }

    /** 有些服务把列表包在 data.list / data.songs / result 里 */
    private fun extractArray(json: JSONObject): JSONArray? {
        json.optJSONArray("data")?.let { return it }
        json.optJSONObject("data")?.let { d ->
            d.optJSONArray("list")?.let { return it }
            d.optJSONArray("songs")?.let { return it }
            d.optJSONArray("result")?.let { return it }
        }
        json.optJSONArray("result")?.let { return it }
        json.optJSONArray("list")?.let { return it }
        return null
    }

    suspend fun search(keyword: String, platform: Platform): List<BackupSong> =
        withContext(Dispatchers.IO) {
            val clean = keyword.replace(Regex("[\\n\\r\\t]"), " ").replace(Regex("\\s+"), " ").trim()
            if (clean.isBlank()) return@withContext emptyList()
            val enc = URLEncoder.encode(clean, "UTF-8")
            val url = "${endpoint()}diang?${platform.key}=$enc"
            runCatching {
                val resp = httpGet(url)
                if (resp.isBlank()) return@runCatching emptyList()
                val json = JSONObject(resp)
                if (!ok(json)) return@runCatching emptyList()
                val arr = extractArray(json) ?: return@runCatching emptyList()
                val out = mutableListOf<BackupSong>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = firstString(o, "song", "title", "name", "musicName")
                    if (title.isBlank()) continue
                    out.add(
                        BackupSong(
                            index = i + 1,
                            keyword = clean,
                            platform = platform.key,
                            title = title,
                            artist = firstString(o, "singer", "artist", "author", "artists").ifBlank { "未知歌手" },
                            coverUrl = firstString(o, "cover", "pic", "img", "picUrl", "coverUrl"),
                            lrc = firstString(o, "lrc", "lyric", "lyrics", "lrcText")
                        )
                    )
                }
                Log.d(TAG, "备用音源 ${platform.key} 搜到 ${out.size} 首")
                out
            }.onFailure { Log.w(TAG, "备用音源搜索失败: ${it.message}") }.getOrDefault(emptyList())
        }

    /** 取真实播放地址：diang?plat=关键词&n=序号 */
    suspend fun resolve(keyword: String, index: Int, platform: String): Pair<String, String> =
        withContext(Dispatchers.IO) {
            val clean = keyword.replace(Regex("[\\n\\r\\t]"), " ").replace(Regex("\\s+"), " ").trim()
            val enc = URLEncoder.encode(clean, "UTF-8")
            val url = "${endpoint()}diang?$platform=$enc&n=$index"
            runCatching {
                val resp = httpGet(url)
                if (resp.isBlank()) return@runCatching "" to ""
                val json = JSONObject(resp)
                if (!ok(json)) return@runCatching "" to ""
                val d = json.optJSONObject("data")
                    ?: json.optJSONObject("result")
                    ?: return@runCatching "" to ""
                val music = firstString(d, "music", "url", "mp3", "playUrl", "musicUrl", "src", "link")
                val cover = normalize(firstString(d, "cover", "pic", "img", "picUrl"))
                if (!music.startsWith("http")) "" to "" else music to cover
            }.onFailure { Log.w(TAG, "备用音源取链接失败: ${it.message}") }.getOrDefault("" to "")
        }

    /**
     * 取备用音源自带的 LRC 文本。
     * 你提供的 diang 协议样例里没有歌词字段，但服务方升级后可能在 `&n=` 响应里带
     * `lrc` / `lyric`；这里宽松兼容，取不到就返回空串，由上层按歌名匹配网易云官方歌词。
     */
    suspend fun fetchLrc(keyword: String, index: Int, platform: String): String =
        withContext(Dispatchers.IO) {
            val clean = keyword.replace(Regex("[\\n\\r\\t]"), " ").replace(Regex("\\s+"), " ").trim()
            val enc = URLEncoder.encode(clean, "UTF-8")
            val url = "${endpoint()}diang?$platform=$enc&n=$index"
            runCatching {
                val resp = httpGet(url)
                if (resp.isBlank()) return@runCatching ""
                val json = JSONObject(resp)
                if (!ok(json)) return@runCatching ""
                val d = json.optJSONObject("data") ?: json.optJSONObject("result") ?: return@runCatching ""
                firstString(d, "lrc", "lyric", "lyrics", "lrcText", "lrcContent")
            }.onFailure { Log.w(TAG, "备用音源取歌词失败: ${it.message}") }.getOrDefault("")
        }

    /** 用歌名直接在备用音源兜底找一条能播的（主音源失败时自动调用） */
    suspend fun fallback(keyword: String, platform: Platform = Platform.QQ): Pair<String, String> =
        withContext(Dispatchers.IO) {
            val list = search(keyword, platform)
            if (list.isEmpty()) return@withContext "" to ""
            for (s in list.take(3)) {
                val (url, cover) = resolve(s.keyword, s.index, s.platform)
                if (url.isNotBlank()) return@withContext url to cover
            }
            "" to ""
        }
}
