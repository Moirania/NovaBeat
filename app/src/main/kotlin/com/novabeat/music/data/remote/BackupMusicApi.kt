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
 * 平台由用户在设置或搜索页自选：qq / wy / kg，接口地址也可替换。
 * 服务方为 HTTP 明文接口，可用性与合规性由服务方决定；客户端只做解析。
 */
class BackupMusicApi {
    companion object {
        const val DEFAULT_BASE = "http://qqfun.cn/api/"
        val PLATFORMS = listOf("qq" to "QQ音乐", "wy" to "网易云", "kg" to "酷狗")

        fun platformLabel(code: String): String = PLATFORMS.firstOrNull { it.first == code }?.second ?: code

        /** id 用 | 分隔，避免关键词里的下划线破坏取流参数。 */
        fun trackId(platform: String, keyword: String, index: Int): String =
            "backup|$platform|${keyword.replace("|", " ").take(120)}|$index"
    }

    private fun arrayOf(root: JSONObject): JSONArray? = listOf("data", "music", "list", "song", "songs")
        .firstNotNullOfOrNull { root.optJSONArray(it) }

    private fun pickUrl(root: JSONObject): String {
        listOf("music", "url", "link", "play", "musicUrl", "songUrl").forEach { k ->
            val v = root.optString(k)
            if (v.startsWith("http")) return v
        }
        arrayOf(root)?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                listOf("music", "url", "link", "play").forEach { k ->
                    val v = o.optString(k)
                    if (v.startsWith("http")) return v
                }
            }
        }
        return ""
    }

    suspend fun search(keyword: String, platform: String = "qq", base: String = DEFAULT_BASE): List<Track> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = base.trimEnd('/') + "/diang?$platform=${Http.encode(keyword)}"
                val raw = Http.get(url)
                val root = JSONObject(raw)
                val arr = arrayOf(root) ?: return@withContext emptyList()
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val name = o.optString("name").ifBlank { o.optString("song") }
                        .ifBlank { o.optString("title") }
                    if (name.isBlank()) return@mapNotNull null
                    Track(
                        id = trackId(platform, keyword, i + 1),
                        title = name,
                        artist = o.optString("singer").ifBlank { o.optString("artist") }
                            .ifBlank { o.optString("author") },
                        coverUrl = Http.https(o.optString("cover").ifBlank { o.optString("pic") }),
                        url = pickUrl(root).takeIf { it.startsWith("http") && arr.length() == 1 }.orEmpty(),
                        source = MusicSource.BACKUP,
                    )
                }
            }.getOrDefault(emptyList())
        }

    /** 按关键词 + 序号取流；兼容响应把链接放在根字段或数组首项。 */
    suspend fun resolve(keyword: String, index: Int, platform: String = "qq", base: String = DEFAULT_BASE): String =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = base.trimEnd('/') + "/diang?$platform=${Http.encode(keyword)}&n=$index"
                val root = JSONObject(Http.get(url))
                pickUrl(root)
            }.getOrDefault("")
        }

    /** 解析由 search 生成的 id，避免依赖标题反推。 */
    suspend fun resolveByTrackId(id: String, base: String): String {
        val p = id.removePrefix("backup|").split("|")
        if (p.size < 4) return ""
        val platform = p[0]
        val keyword = p[1]
        val index = p[3].toIntOrNull() ?: 1
        return resolve(keyword, index, platform, base)
    }
}
