package com.novabeat.music.data.remote

import com.novabeat.music.core.model.CustomSource
import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 用户自行导入的公开音源。地址与字段映射全部来自配置文件，应用不内置任何
 * 未经验证的第三方接口，也不代理、不分发内容；请求由本机直接发出。
 */
class CustomSourceApi {

    private fun normalize(u: String): String = when {
        u.startsWith("//") -> "https:$u"
        u.startsWith("http://") || u.startsWith("https://") -> u
        else -> ""
    }

    private fun obj(root: JSONObject, vararg names: String): String {
        names.forEach { n -> root.optString(n).takeIf { it.isNotBlank() }?.let { return it } }
        return ""
    }

    private fun jsonArray(raw: String, path: String): JSONArray? = runCatching {
        val t = raw.trim()
        if (t.startsWith("[")) return@runCatching JSONArray(t)
        var cur = JSONObject(t)
        if (path.isBlank()) return@runCatching listOf("data", "list", "songs", "music", "result")
            .firstNotNullOfOrNull { cur.optJSONArray(it) }
        var arr: JSONArray? = null
        val parts = path.split('.')
        for (i in parts.indices) {
            if (i == parts.lastIndex) { arr = cur.optJSONArray(parts[i]); break }
            cur = cur.optJSONObject(parts[i]) ?: return@runCatching null
        }
        arr
    }.getOrNull()

    private fun headers(src: CustomSource): Map<String, String> =
        if (src.referer.isBlank()) emptyMap() else mapOf("Referer" to src.referer)

    private fun directUrl(raw: String): String {
        val t = raw.trim()
        if (t.startsWith("http") || t.startsWith("//")) return normalize(t.lineSequence().first().trim())
        return runCatching {
            val o = JSONObject(t)
            listOf("music", "url", "link", "play", "mp3", "audio", "data")
                .firstNotNullOfOrNull { k -> o.optString(k).takeIf { it.startsWith("http") || it.startsWith("//") } }
                ?.let { return@runCatching normalize(it) }
            ""
        }.getOrDefault("")
    }

    suspend fun search(src: CustomSource, keyword: String): List<Track> = withContext(Dispatchers.IO) {
        runCatching {
            val url = src.search.replace("{query}", Http.encode(keyword))
            val raw = Http.get(url, headers(src))
            val arr = jsonArray(raw, src.list) ?: return@withContext emptyList()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i)
                    ?: arr.optString(i).takeIf { it.isNotBlank() }?.let { JSONObject().put("name", it) }
                    ?: return@mapNotNull null
                val title = obj(o, src.fieldTitle, "name", "title", "song", "songname")
                if (title.isBlank()) return@mapNotNull null
                val rawId = obj(o, src.fieldId, "id", "songid", "mid").ifBlank { (i + 1).toString() }
                val link = normalize(obj(o, src.fieldUrl, "music", "url", "link", "play", "mp3"))
                val cover = normalize(obj(o, src.fieldCover, "pic", "cover", "img", "coverUrl"))
                Track(
                    id = "custom|${src.id}|$rawId",
                    title = title,
                    artist = obj(o, src.fieldArtist, "singer", "artist", "author", "singername"),
                    coverUrl = cover,
                    url = link,
                    source = MusicSource.CUSTOM,
                )
            }
        }.getOrDefault(emptyList())
    }

    /** 搜索结果没给直链时，用取流模板按 id 再取一次；兼容纯文本直链与 JSON 根字段。 */
    suspend fun resolve(src: CustomSource, rawId: String): String = withContext(Dispatchers.IO) {
        if (src.resolve.isBlank()) return@withContext ""
        runCatching {
            val url = src.resolve.replace("{id}", Http.encode(rawId))
            directUrl(Http.get(url, headers(src)))
        }.getOrDefault("")
    }

    companion object {
        /** 配置模板：地址留空，由用户填写自己的公开接口，不预置任何第三方服务。 */
        fun template(): String = JSONObject().apply {
            put("name", "我的音源")
            put("search", "https://example.com/search?q={query}")
            put("resolve", "")
            put("list", "data")
            put("fields", JSONObject().apply {
                put("id", "id"); put("title", "name"); put("artist", "singer")
                put("cover", "pic"); put("url", "music")
            })
            put("referer", "")
        }.toString(2)
    }
}
