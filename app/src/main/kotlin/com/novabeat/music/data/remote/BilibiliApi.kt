package com.novabeat.music.data.remote

import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * 哔哩哔哩音源：官方 api.bilibili.com。
 * WBI 签名（nav 取 img_key/sub_key → mixinKeyEncTab 重排 → w_rid）与匿名 buvid3/buvid4/b_nut；
 * WBI 通道失败时回退旧版 search/type 通道。view 取 cid、playurl(fnval=16) 取 dash.audio。
 * Cookie 仅用于提高可用率，不内置账号。
 */
class BilibiliApi {
    companion object {
        const val API = "https://api.bilibili.com"
        const val REFERER = "https://www.bilibili.com/"
        val MIXIN = intArrayOf(
            46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
            27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
            37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
            22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52
        )
    }

    @Volatile private var mixinKey = ""
    @Volatile private var mixinAt = 0L
    @Volatile private var anonymousCookie = ""

    private fun md5(s: String) = MessageDigest.getInstance("MD5")
        .digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private fun headers(cookie: String, referer: String = REFERER) = buildMap {
        put("Referer", referer)
        put("Origin", "https://www.bilibili.com")
        put("Accept", "application/json, text/plain, */*")
        val all = listOf(cookie, anonymousCookie).filter { it.isNotBlank() }.joinToString("; ")
        if (all.isNotBlank()) put("Cookie", all)
    }

    private suspend fun ensureFingerprint() = runCatching {
        if (anonymousCookie.isNotBlank()) return@runCatching
        val d = Http.getJson("$API/x/frontend/finger/spi", headers("")).optJSONObject("data")
        val parts = mutableListOf<String>()
        d?.optString("b_3")?.takeIf { it.isNotBlank() }?.let { parts += "buvid3=$it" }
        d?.optString("b_4")?.takeIf { it.isNotBlank() }?.let { parts += "buvid4=$it" }
        parts += "b_nut=${System.currentTimeMillis() / 1000}"
        parts += "_uuid=${java.util.UUID.randomUUID()}"
        anonymousCookie = parts.joinToString("; ")
    }

    private suspend fun getMixin(): String {
        if (mixinKey.isNotEmpty() && System.currentTimeMillis() - mixinAt < 600_000L) return mixinKey
        runCatching {
            val d = Http.getJson("$API/x/web-interface/nav", headers("")).optJSONObject("data")
            val wbi = d?.optJSONObject("wbi_img") ?: return@runCatching
            val raw = wbi.optString("img_url").substringAfterLast('/').substringBefore('.') +
                    wbi.optString("sub_url").substringAfterLast('/').substringBefore('.')
            if (raw.length >= 32) {
                mixinKey = MIXIN.take(32).map { raw.getOrElse(it) { '0' } }.joinToString("")
                mixinAt = System.currentTimeMillis()
            }
        }
        return mixinKey
    }

    private fun toTracks(arr: JSONArray?): List<Track> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val bvid = o.optString("bvid").ifBlank { o.optString("arcurl").substringAfterLast('/') }
            if (bvid.isBlank()) return@mapNotNull null
            val title = o.optString("title").replace(Regex("<[^>]*>"), "")
            val pic = o.optString("pic").let { if (it.startsWith("//")) "https:$it" else Http.https(it) }
            Track(id = "bili_$bvid", title = title, artist = o.optString("author").ifBlank { "哔哩哔哩" },
                coverUrl = pic, source = MusicSource.BILIBILI)
        }
    }

    private suspend fun searchWbi(keyword: String, cookie: String): List<Track> {
        val key = getMixin()
        if (key.isBlank()) return emptyList()
        val wts = (System.currentTimeMillis() / 1000).toString()
        val params = sortedMapOf(
            "keyword" to keyword, "search_type" to "video",
            "page" to "1", "page_size" to "20", "wts" to wts,
        )
        val sorted = params.entries.joinToString("&") { "${it.key}=${Http.encode(it.value)}" }
        val signed = md5(sorted + key)
        val url = "$API/x/web-interface/wbi/search/type?$sorted&w_rid=$signed"
        val root = Http.getJson(url, headers(cookie))
        if (root.optInt("code", -1) != 0) return emptyList()
        return toTracks(root.optJSONObject("data")?.optJSONArray("result")
            ?: root.optJSONArray("result"))
    }

    private suspend fun searchLegacy(keyword: String, cookie: String): List<Track> {
        val url = "$API/x/web-interface/search/type?search_type=video&keyword=${Http.encode(keyword)}&page=1"
        val root = Http.getJson(url, headers(cookie))
        return toTracks(root.optJSONObject("data")?.optJSONArray("result")
            ?: root.optJSONArray("result"))
    }

    suspend fun search(keyword: String, cookie: String = ""): List<Track> = withContext(Dispatchers.IO) {
        ensureFingerprint()
        val wbi = runCatching { searchWbi(keyword, cookie) }.getOrDefault(emptyList())
        if (wbi.isNotEmpty()) wbi else runCatching { searchLegacy(keyword, cookie) }.getOrDefault(emptyList())
    }

    suspend fun resolveUrls(id: String, cookie: String = ""): List<String> = withContext(Dispatchers.IO) {
        ensureFingerprint()
        val bvid = id.removePrefix("bili_")
        runCatching {
            val cid = Http.getJson("$API/x/web-interface/view?bvid=$bvid", headers(cookie))
                .optJSONObject("data")?.optLong("cid", 0L) ?: 0L
            if (cid == 0L) return@withContext emptyList()
            val root = Http.getJson("$API/x/player/playurl?bvid=$bvid&cid=$cid&fnval=16&fourk=1", headers(cookie))
            val out = mutableListOf<String>()
            val addUrl = { u: String ->
                if (u.startsWith("//")) out += "https:$u"
                else if (u.startsWith("http")) out += u
            }
            root.optJSONObject("data")?.optJSONObject("dash")?.optJSONArray("audio")?.let { audio ->
                for (i in 0 until audio.length()) {
                    val a = audio.optJSONObject(i) ?: continue
                    addUrl(a.optString("baseUrl")); addUrl(a.optString("backupUrl"))
                    a.optJSONArray("backupUrl")?.let { bu ->
                        for (j in 0 until bu.length()) addUrl(bu.optString(j))
                    }
                }
            }
            if (out.isEmpty()) root.optJSONObject("data")?.optJSONArray("durl")?.let { du ->
                for (i in 0 until du.length()) addUrl(du.optJSONObject(i)?.optString("url").orEmpty())
            }
            out.distinct()
        }.getOrDefault(emptyList())
    }
}
