package com.novabeat.music.data.remote

import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 备用音源：用户提供的第三方接口 http://qqfun.cn/api/。
 * 搜索 {base}diang?{plat}={关键词}；取流 {base}diang?{plat}={关键词}&n={序号}。
 * 平台由用户在设置里自选：qq / wy / kg；接口地址也可替换。
 * 服务方为 HTTP 明文接口，可用性与合规性由服务方决定；客户端只做解析。
 */
class BackupMusicApi {
    companion object {
        const val DEFAULT_BASE = "http://qqfun.cn/api/"
        val PLATFORMS = listOf("qq" to "QQ音乐", "wy" to "网易云", "kg" to "酷狗")

        fun platformLabel(code: String): String = PLATFORMS.firstOrNull { it.first == code }?.second ?: code

        /** id = backup|平台|关键词|序号。关键词里的 | 会被替换，避免破坏分隔。 */
        fun trackId(platform: String, keyword: String, index: Int): String =
            "backup|$platform|${keyword.replace("|", " ").take(120)}|$index"
    }

    private fun arrayOf(root: JSONObject): JSONArray? = listOf("data", "music", "list", "song", "songs")
        .firstNotNullOfOrNull { root.optJSONArray(it) }

    private fun normalize(u: String): String = when {
        u.startsWith("//") -> "https:$u"
        u.startsWith("http") -> u
        else -> ""
    }

    private fun pickUrl(root: JSONObject): String {
        listOf("music", "url", "link", "play", "musicUrl", "songUrl", "data", "mp3", "audio").forEach { k ->
            root.optString(k).takeIf { it.startsWith("http") || it.startsWith("//") }?.let { return normalize(it) }
        }
        arrayOf(root)?.let { arr ->
            for (i in 0 until arr.length()) {
                when (val v = arr.opt(i)) {
                    is String -> if (v.startsWith("http") || v.startsWith("//")) return normalize(v)
                    is JSONObject -> listOf("music", "url", "link", "play", "mp3").forEach { k ->
                        v.optString(k).takeIf { it.startsWith("http") || it.startsWith("//") }?.let { return normalize(it) }
                    }
                }
            }
        }
        return ""
    }

    private fun urlFrom(raw: String): String {
        val t = raw.trim()
        if (t.startsWith("http") || t.startsWith("//")) return normalize(t.lineSequence().first().trim())
        return runCatching { pickUrl(JSONObject(t)) }.getOrDefault("")
    }

    suspend fun search(keyword: String, platform: String = "qq", base: String = DEFAULT_BASE): List<Track> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = base.trimEnd('/') + "/diang?$platform=${Http.encode(keyword)}"
                val raw = Http.get(url)
                val root = JSONObject(raw)
                val arr = arrayOf(root) ?: return@withContext emptyList()
                val single = urlFrom(raw)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: arr.optString(i).takeIf { it.isNotBlank() }?.let { JSONObject().put("name", it) }
                        ?: return@mapNotNull null
                    val name = o.optString("name").ifBlank { o.optString("song") }
                        .ifBlank { o.optString("title") }.ifBlank { o.optString("songname") }
                    if (name.isBlank()) return@mapNotNull null
                    Track(
                        id = trackId(platform, keyword, i + 1),
                        title = name,
                        artist = o.optString("singer").ifBlank { o.optString("artist") }
                            .ifBlank { o.optString("author") }.ifBlank { o.optString("singername") },
                        coverUrl = normalize(o.optString("cover").ifBlank { o.optString("pic") }
                            .ifBlank { o.optString("img") }),
                        url = if (arr.length() == 1) single else "",
                        source = MusicSource.BACKUP,
                    )
                }
            }.getOrDefault(emptyList())
        }

    /** 按关键词 + 序号取流；兼容 JSON 根字段、数组首项与纯文本直链。 */
    suspend fun resolve(
        keyword: String, index: Int, platform: String = "qq", base: String = DEFAULT_BASE,
        connectMs: Int = 8_000, readMs: Int = 12_000,
    ): String = withContext(Dispatchers.IO) {
            runCatching {
                val url = base.trimEnd('/') + "/diang?$platform=${Http.encode(keyword)}&n=$index"
                urlFrom(Http.get(url, connectMs = connectMs, readMs = readMs))
            }.getOrDefault("")
        }

    /** 解析 search 生成的 id：backup|平台|关键词|序号（共 3 段，旧版按 4 段判断导致永远取不到流）。 */
    suspend fun resolveByTrackId(id: String, base: String): String {
        val p = id.removePrefix("backup|").split("|")
        if (p.size < 3) return ""
        val platform = p[0]
        val keyword = p[1]
        val index = p[2].toIntOrNull() ?: 1
        return resolve(keyword, index, platform, base)
    }
}
