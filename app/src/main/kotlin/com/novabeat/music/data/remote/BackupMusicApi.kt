package com.novabeat.music.data.remote

import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 备用音源：用户提供的第三方接口 http://qqfun.cn/api/。
 * 搜索 {base}diang?{plat}={关键词}，取流 {base}diang?{plat}={关键词}&n={序号}。
 * 服务方为 HTTP 明文接口，可用性与合规性由服务方决定；客户端只做解析，
 * 不内置账号、密钥或任何规避限制的方案。BASE 可在设置里替换。
 */
class BackupMusicApi {
    companion object {
        const val DEFAULT_BASE = "http://qqfun.cn/api/"
        val PLATFORMS = listOf("qq" to "QQ音乐", "wy" to "网易云", "kg" to "酷狗")
    }

    suspend fun search(keyword: String, platform: String = "qq", base: String = DEFAULT_BASE): List<Track> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = base.trimEnd('/') + "/diang?$platform=${Http.encode(keyword)}"
                val raw = Http.get(url)
                val root = JSONObject(raw)
                val arr = when {
                    root.optJSONArray("data") != null -> root.optJSONArray("data")!!
                    root.optJSONArray("music") != null -> root.optJSONArray("music")!!
                    root.optJSONArray("list") != null -> root.optJSONArray("list")!!
                    else -> return@withContext emptyList()
                }
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val name = o.optString("name").ifBlank { o.optString("song") }
                    if (name.isBlank()) return@mapNotNull null
                    Track(
                        id = "backup_${platform}_${Http.encode(keyword)}_${i + 1}",
                        title = name,
                        artist = o.optString("singer").ifBlank { o.optString("artist") },
                        coverUrl = Http.https(o.optString("cover").ifBlank { o.optString("pic") }),
                        source = MusicSource.BACKUP,
                    )
                }
            }.getOrDefault(emptyList())
        }

    suspend fun resolve(keyword: String, index: Int, platform: String = "qq", base: String = DEFAULT_BASE): String =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = base.trimEnd('/') + "/diang?$platform=${Http.encode(keyword)}&n=$index"
                val root = JSONObject(Http.get(url))
                listOf("music", "url", "link").firstNotNullOfOrNull { root.optString(it).takeIf { u -> u.startsWith("http") } }.orEmpty()
            }.getOrDefault("")
        }
}
