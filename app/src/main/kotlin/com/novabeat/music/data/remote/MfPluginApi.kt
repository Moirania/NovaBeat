package com.novabeat.music.data.remote

import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.Track
import com.novabeat.music.core.log.AppLog
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * 把 MusicFree 插件的 CommonJS 结果映射成应用内 Track。
 *
 * 插件协议：`search(query, page, type) -> { isEnd, data: IMusicItem[] }`，
 * `getMediaSource(musicItem, quality) -> { url, headers } | string`，
 * 可选 `getLyric(musicItem) -> { lrc } | string`。
 * 原始 musicItem 只在内存缓存，供取流/取词时原样回传，不落盘、不写进 Track 字段。
 */
class MfPluginApi(private val host: MfPluginHost, private val store: MfPluginStore) {

    /** trackId -> 插件返回的原始 musicItem JSON。仅本次启动有效。 */
    private val items = ConcurrentHashMap<String, Pair<String, String>>() // pluginId, json

    private fun script(pluginId: String): String = store.script(pluginId).orEmpty()

    private fun str(o: JSONObject?, vararg keys: String): String {
        if (o == null) return ""
        keys.forEach { k -> o.optString(k).takeIf { it.isNotBlank() }?.let { return it } }
        return ""
    }

    private fun toTrack(pluginId: String, o: JSONObject, index: Int): Track? {
        val title = str(o, "title", "songname", "name", "musicName")
        if (title.isBlank()) return null
        val rawId = str(o, "id", "songmid", "mid", "musicId", "hash").ifBlank { index.toString() }
        val id = "mf|$pluginId|$rawId"
        val cover = str(o, "artwork", "cover", "pic", "picUrl", "img", "albumPic")
        val direct = listOfNotNull(str(o, "url", "music", "playUrl", "audio", "src").takeIf {
            it.startsWith("http") || it.startsWith("//") || it.startsWith("file")
        })
        items[id] = pluginId to o.toString()
        return Track(
            id = id,
            title = title,
            artist = str(o, "artist", "singer", "author", "artists"),
            album = str(o, "album", "albumName"),
            coverUrl = when { cover.startsWith("//") -> "https:$cover"; else -> cover },
            url = direct.firstOrNull()?.let { if (it.startsWith("//")) "https:$it" else it }.orEmpty(),
            durationMs = run {
                val raw = o.optDouble("duration", 0.0)
                when { raw <= 0 -> 0L; raw < 1000 -> (raw * 1000).toLong(); else -> raw.toLong() }
            },
            source = MusicSource.MUSICFREE,
        )
    }

    private fun parseSearch(raw: String?, pluginId: String): List<Track> {
        if (raw == null) return emptyList()
        val t = raw.trim()
        val arr = when {
            t.startsWith("[") -> runCatching { JSONArray(t) }.getOrNull() ?: return emptyList()
            else -> {
                val v = runCatching { JSONObject(t) }.getOrNull() ?: return emptyList()
                v.optJSONArray("data") ?: v.optJSONArray("list")
                    ?: v.optJSONArray("result") ?: v.optJSONArray("songs")
                    ?: v.optJSONArray("items") ?: return emptyList()
            }
        }
        return (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let { toTrack(pluginId, it, i) }
        }
    }

    suspend fun search(keyword: String, page: Int = 1, type: String = "music"): List<Track> =
        withContext(Dispatchers.IO) {
            coroutineScope {
                // 不再按导入时记录的 methods 预过滤：装载失败/导出形态不同会让 methods 为空，
                // 那时整个插件会被静默跳过，表现就是「导入成功但一首都搜不到」。
                // 改成逐个尝试，失败写日志，结果面板与连接测试都能看到。
                store.enabled().map { p ->
                    async {
                        val raw = host.call(p.id, script(p.id), "search",
                            JSONArray().put(keyword).put(page).put(type).toString(), timeoutMs = 14_000)
                        val out = parseSearch(raw, p.id)
                        AppLog.i("MF.SEARCH", "${p.name} 搜「$keyword」→ ${out.size} 条（raw=${raw?.length ?: 0}）")
                        out
                    }
                }.awaitAll().flatten().distinctBy { it.id }
            }
        }

    /** 给搜索结果补真实直链；返回带 url 的新 Track，拿不到返回原样（由调用方过滤）。 */
    suspend fun preResolve(track: Track): Track = withContext(Dispatchers.IO) {
        if (track.url.startsWith("http") || track.url.startsWith("content://") || track.url.startsWith("file://"))
            return@withContext track
        val (pluginId, itemJson) = items[track.id] ?: return@withContext track
        val p = store.enabled().firstOrNull { it.id == pluginId } ?: return@withContext track
        if ("getMediaSource" !in p.methods) return@withContext track
        val raw = host.call(pluginId, script(pluginId), "getMediaSource",
            JSONArray().put(JSONObject(itemJson)).put("standard").toString(), timeoutMs = 12_000)
            ?: return@withContext track
        val url = extractUrl(raw) ?: return@withContext track
        track.copy(url = url)
    }

    suspend fun resolve(track: Track): List<String> = withContext(Dispatchers.IO) {
        if (track.url.startsWith("http")) return@withContext listOf(track.url)
        val (pluginId, itemJson) = items[track.id] ?: return@withContext emptyList()
        val p = store.enabled().firstOrNull { it.id == pluginId } ?: return@withContext emptyList()
        if ("getMediaSource" !in p.methods) return@withContext emptyList()
        val raw = host.call(pluginId, script(pluginId), "getMediaSource",
            JSONArray().put(JSONObject(itemJson)).put("standard").toString(), timeoutMs = 12_000)
            ?: run { AppLog.w("MF.RESOLVE", "$pluginId 取流无响应"); return@withContext emptyList() }
        val u = extractUrl(raw)
        AppLog.i("MF.RESOLVE", "$pluginId 取流${if (u == null) "失败：${raw.take(120)}" else "成功"}")
        listOfNotNull(u)
    }

    suspend fun lyric(track: Track): String = withContext(Dispatchers.IO) {
        val (pluginId, itemJson) = items[track.id] ?: return@withContext ""
        val p = store.enabled().firstOrNull { it.id == pluginId } ?: return@withContext ""
        if ("getLyric" !in p.methods) return@withContext ""
        val raw = host.call(pluginId, script(pluginId), "getLyric",
            JSONArray().put(JSONObject(itemJson)).toString(), timeoutMs = 10_000)
            ?: return@withContext ""
        val v = raw.trim()
        if (v.startsWith("{")) str(JSONObject(v), "lrc", "lyric", "raw", "lyricText")
        else if (v.startsWith("[")) v else ""
    }

    /** 插件取流可能返回字符串、{url}、{url,headers}、{data:{url}}。 */
    private fun extractUrl(raw: String): String? {
        val t = raw.trim().removeSurrounding("\"")
        if (t.startsWith("http") || t.startsWith("//") || t.startsWith("file://"))
            return if (t.startsWith("//")) "https:$t" else t
        if (!t.startsWith("{")) return null
        val o = runCatching { JSONObject(t) }.getOrNull() ?: return null
        val data = o.optJSONObject("data")
        val u = str(o, "url", "music", "link", "playUrl", "audio")
            .ifBlank { if (data != null) str(data, "url", "music", "link") else "" }
        if (u.isBlank() || !(u.startsWith("http") || u.startsWith("//") || u.startsWith("file"))) return null
        return if (u.startsWith("//")) "https:$u" else u
    }

    companion object {
        /** 冷启动自动推荐轮播词：不需要用户手动搜索，进入首页就拉一批可播曲目。 */
        val DISCOVER_WORDS = listOf("热门", "推荐", "华语流行", "日语", "轻音乐", "电子", "治愈", "摇滚")
    }
}
