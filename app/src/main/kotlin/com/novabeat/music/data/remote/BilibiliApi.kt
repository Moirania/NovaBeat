package com.novabeat.music.data.remote

import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.MessageDigest

/**
 * 哔哩哔哩音源：官方 api.bilibili.com。
 * WBI 签名（nav 取 img_key/sub_key → mixinKeyEncTab 重排 → w_rid）、
 * /x/frontend/finger/spi 取匿名 buvid3 防 -412、
 * view 取 cid、playurl(fnval=16) 取 dash.audio，收集全部备用 CDN 地址。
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
        val all = listOf(cookie, anonymousCookie).filter { it.isNotBlank() }.joinToString("; ")
        if (all.isNotBlank()) put("Cookie", all)
    }

    private suspend fun ensureFingerprint() = runCatching {
        if (anonymousCookie.isNotBlank()) return@runCatching
        val d = Http.getJson("$API/x/frontend/finger/spi", headers("")).optJSONObject("data")
        anonymousCookie = listOf(
            d?.optString("b_3")?.let { "buvid3=$it" }.orEmpty(),
            d?.optString("b_4")?.let { "buvid4=$it" }.orEmpty(),
        ).filter { it.isNotBlank() }.joinToString("; ")
    }

    private suspend fun getMixin(): String {
        if (mixinKey.isNotEmpty() && System.currentTimeMillis() - mixinAt < 600_000L) return mixinKey
        runCatching {
            val d = Http.getJson("$API/x/web-interface/nav", headers("")).optJSONObject("data")
            val wbi = d?.optJSONObject("wbi_img") ?: return@runCatching
            val raw = wbi.optString("img_url").substringAfterLast('/').substringBefore('.') +
                    wbi.optString("sub_url").substringAfterLast('/').substringBefore('.')
            mixinKey = MIXIN.take(32).map { raw.getOrElse(it) { '0' } }.joinToString("")
            mixinAt = System.currentTimeMillis()
        }
        return mixinKey
    }

    suspend fun search(keyword: String, cookie: String = ""): List<Track> = withContext(Dispatchers.IO) {
        ensureFingerprint()
        runCatching {
            val key = getMixin()
            val wts = (System.currentTimeMillis() / 1000).toString()
            val base = "keyword=${Http.encode(keyword)}&search_type=video&page=1&wts=$wts"
            // 标准 WBI：对排序后的参数串 + mixinKey 取 md5
            val sorted = base.split("&").sorted().joinToString("&")
            val signed = md5(sorted + key)
            val url = "$API/x/web-interface/wbi/search/type?$base&w_rid=$signed"
            val arr = Http.getJson(url, headers(cookie)).optJSONObject("data")?.optJSONArray("result")
                ?: return@withContext emptyList()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val bvid = o.optString("bvid")
                if (bvid.isBlank()) return@mapNotNull null
                val title = o.optString("title").replace(Regex("<[^>]*>"), "")
                val pic = o.optString("pic").let { if (it.startsWith("//")) "https:$it" else Http.https(it) }
                Track(
                    id = "bili_$bvid",
                    title = title,
                    artist = o.optString("author"),
                    coverUrl = pic,
                    source = MusicSource.BILIBILI,
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun resolveUrls(id: String, cookie: String = ""): List<String> = withContext(Dispatchers.IO) {
        ensureFingerprint()
        val bvid = id.removePrefix("bili_")
        runCatching {
            val cid = Http.getJson("$API/x/web-interface/view?bvid=$bvid", headers(cookie))
                .optJSONObject("data")?.optLong("cid", 0L) ?: 0L
            if (cid == 0L) return@withContext emptyList()
            val root = Http.getJson("$API/x/player/playurl?bvid=$bvid&cid=$cid&fnval=16&fourk=1", headers(cookie))
            val dash = root.optJSONObject("data")?.optJSONObject("dash")
            val out = mutableListOf<String>()
            dash?.optJSONArray("audio")?.let { audio ->
                for (i in 0 until audio.length()) {
                    val a = audio.optJSONObject(i) ?: continue
                    listOf(a.optString("baseUrl"), a.optString("backupUrl")).forEach { u ->
                        if (u.startsWith("http")) out += u
                    }
                    a.optJSONArray("backupUrl")?.let { bu ->
                        for (j in 0 until bu.length()) {
                            val u = bu.optString(j)
                            if (u.startsWith("http")) out += u
                        }
                    }
                }
            }
            if (out.isEmpty()) {
                root.optJSONObject("data")?.optJSONArray("durl")?.let { du ->
                    for (i in 0 until du.length()) {
                        val u = du.optJSONObject(i)?.optString("url").orEmpty()
                        if (u.startsWith("http")) out += u
                    }
                }
            }
            out.distinct()
        }.getOrDefault(emptyList())
    }
}
