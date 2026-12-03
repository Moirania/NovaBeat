package com.novabeat.music.data.remote

import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.Track
import com.novabeat.music.core.log.AppLog
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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

    /** 连续失败计数；达到阈值后本次启动内暂时跳过，避免每次搜索都白等超时。 */
    private val failStreak = ConcurrentHashMap<String, Int>()
    private val circuitOpen = ConcurrentHashMap.newKeySet<String>()
    private val FAIL_LIMIT = 2

    private fun noteOk(id: String) { failStreak.remove(id) }
    private fun noteFail(id: String, name: String) {
        val n = (failStreak[id] ?: 0) + 1
        failStreak[id] = n
        if (n >= FAIL_LIMIT && circuitOpen.add(id)) {
            AppLog.w("MF.SEARCH", "$name 连续 $n 次无结果或超时，本次启动暂不参与搜索（重启后恢复）")
        }
    }

    /** 设置里可手动复位熔断。 */
    fun resetCircuit() {
        circuitOpen.clear(); failStreak.clear()
        AppLog.i("MF.SEARCH", "插件熔断已复位")
    }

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
            val all = store.enabled()
            // 装载稳定后按 methods 过滤：suno、歌词千寻、歌词网之类不实现 search 的
            // 不再被无谓调用（旧日志里它们每次都白跑，还各占一次 13s 超时）。
            // 若所有插件 methods 都为空（旧记录 / 装载异常），则不过滤，保持兜底能力。
            val declared = all.filter { "search" in it.methods }
            val usable = (declared.ifEmpty { all }).filter { it.id !in circuitOpen }
            val skippedAll = all.size - usable.size
            val t0 = System.currentTimeMillis()
            AppLog.i("MF.SEARCH", "search「$keyword」启用 ${all.size} 个插件，实际调用 ${usable.size} 个，跳过 $skippedAll 个")
            if (usable.isEmpty()) return@withContext emptyList()

            val jobs = coroutineScope {
                usable.map { p ->
                    async {
                        val t1 = System.currentTimeMillis()
                        val args = JSONArray().put(keyword).put(page).put(type).toString()
                        // 单插件 6s 上限：网络不可达的 Youtube / Audiomack / 音悦台
                        // 不再把整批搜索拖到 13~14 秒。
                        val raw = try {
                            withTimeoutOrNull(6_000) {
                                host.call(p.id, script(p.id), "search", args, timeoutMs = 6_000)
                            }
                        } catch (e: Exception) { null }
                        val ms = System.currentTimeMillis() - t1
                        val out = parseSearch(raw, p.id)
                        // raw 内容摘要写进日志：24 字符到底是 [] 还是风控页，一眼能看出。
                        val preview = raw?.trim()?.take(120)?.replace('\n', ' ') ?: "null"
                        AppLog.i("MF.SEARCH",
                            "${p.name}「$keyword」→ ${out.size} 条，${ms}ms，raw=${raw?.length ?: 0}「$preview」")
                        if (out.isEmpty()) noteFail(p.id, p.name) else noteOk(p.id)
                        out
                    }
                }
            }

            // 整批 8s 早停：只收已经完成的结果，不等最慢的那个。
            val collected = mutableListOf<Track>()
            withTimeoutOrNull(8_000) {
                jobs.awaitAll().forEach { collected.addAll(it) }
            }
            jobs.forEach { d ->
                if (d.isCompleted) runCatching { d.getCompleted() }.getOrNull()?.let { collected.addAll(it) }
            }
            val distinct = collected.distinctBy { it.id }
            AppLog.i("MF.SEARCH", "search「$keyword」汇总 ${distinct.size} 条，耗时 ${System.currentTimeMillis() - t0}ms")
            distinct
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
