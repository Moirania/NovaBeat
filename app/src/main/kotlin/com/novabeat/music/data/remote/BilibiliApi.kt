package com.novabeat.music.data.remote

import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import moe.ouom.neriplayer.platform.bilibili.api.stream.prioritizeBiliStreamUrls
import java.security.MessageDigest

/**
 * 哔哩哔哩音源：官方 api.bilibili.com。
 * WBI 签名（nav 取 img_key/sub_key → mixinKeyEncTab 重排 → w_rid）与匿名 buvid3/buvid4/b_nut；
 * WBI 通道失败时回退旧版 search/type 通道。view 取 cid、playurl(fnval=16) 取 dash.audio。
 * Cookie 仅用于提高可用率，不内置账号。
 *
 * 20261203.1 扩展：多页检索、BV 号直达、分 P 列表、收藏夹导入、合并流视频地址。
 */
class BilibiliApi {
    companion object {
        const val API = "https://api.bilibili.com"
        const val REFERER = "https://www.bilibili.com/"
        val BV = Regex("""BV[0-9A-Za-z]{10}""")
        val MIXIN = intArrayOf(
            46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
            27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
            37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
            22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52
        )
    }

    /** 一条稿件的全部可用直链：视频轨、音频轨、合并流（durl）。各自按 upos 主站优先排序。 */
    data class BiliStreams(
        val video: List<String> = emptyList(),
        val audio: List<String> = emptyList(),
        val combined: List<String> = emptyList(),
    ) {
        fun playable(): List<String> = (combined + audio + video).distinct()
        fun videoPair(): Pair<String, String>? {
            val v = video.firstOrNull().orEmpty()
            val a = audio.firstOrNull().orEmpty()
            return if (v.isNotBlank() && a.isNotBlank()) v to a else null
        }
        /** 所有 (video, audio) 组合，供 403 时换下一组。 */
        fun pairs(): List<Pair<String, String>> {
            if (video.isEmpty() || audio.isEmpty()) return emptyList()
            return video.take(6).flatMap { v -> audio.take(4).map { a -> v to a } }
        }
    }

    /** 一个分 P：cid 决定取哪一段流。 */
    data class Page(val bvid: String, val cid: Long, val index: Int, val part: String,
                    val durationSec: Long, val cover: String, val title: String)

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

    private suspend fun searchWbi(keyword: String, cookie: String, page: Int, size: Int): List<Track> {
        val key = getMixin()
        if (key.isBlank()) return emptyList()
        val wts = (System.currentTimeMillis() / 1000).toString()
        val params = sortedMapOf(
            "keyword" to keyword, "search_type" to "video",
            "page" to page.toString(), "page_size" to size.toString(), "wts" to wts,
        )
        val sorted = params.entries.joinToString("&") { "${it.key}=${Http.encode(it.value)}" }
        val signed = md5(sorted + key)
        val url = "$API/x/web-interface/wbi/search/type?$sorted&w_rid=$signed"
        val root = Http.getJson(url, headers(cookie))
        if (root.optInt("code", -1) != 0) return emptyList()
        return toTracks(root.optJSONObject("data")?.optJSONArray("result")
            ?: root.optJSONArray("result"))
    }

    private suspend fun searchLegacy(keyword: String, cookie: String, page: Int): List<Track> {
        val url = "$API/x/web-interface/search/type?search_type=video&keyword=${Http.encode(keyword)}&page=$page"
        val root = Http.getJson(url, headers(cookie))
        return toTracks(root.optJSONObject("data")?.optJSONArray("result")
            ?: root.optJSONArray("result"))
    }

    /** 一次关键词检索并发拉多页，解决「歌曲列表太少」。 */
    suspend fun searchPaged(keyword: String, cookie: String = "", pages: Int = 3): List<Track> =
        withContext(Dispatchers.IO) {
            ensureFingerprint()
            val wbi = getMixin()
            val list = coroutineScope {
                (1..pages.coerceIn(1, 4)).map { p ->
                    async {
                        runCatching {
                            if (wbi.isNotBlank()) searchWbi(keyword, cookie, p, 30)
                            else searchLegacy(keyword, cookie, p)
                        }.getOrDefault(emptyList())
                    }
                }.awaitAll()
            }.flatten()
            // WBI 通道整批失败时再走旧版第一页兜底
            val merged = list.distinctBy { it.id }
            if (merged.isNotEmpty()) merged
            else runCatching { searchLegacy(keyword, cookie, 1) }.getOrDefault(emptyList())
        }

    suspend fun search(keyword: String, cookie: String = ""): List<Track> = searchPaged(keyword, cookie, 3)

    /** x/web-interface/view：一次拿到标题、封面与全部分 P。 */
    suspend fun view(bvid: String, cookie: String = ""): JSONObject? = withContext(Dispatchers.IO) {
        ensureFingerprint()
        runCatching {
            Http.getJson("$API/x/web-interface/view?bvid=$bvid", headers(cookie))
                .optJSONObject("data")
        }.getOrNull()
    }

    suspend fun pages(bvid: String, cookie: String = ""): List<Page> = withContext(Dispatchers.IO) {
        val d = view(bvid, cookie) ?: return@withContext emptyList()
        val title = d.optString("title")
        val cover = d.optString("pic").let { if (it.startsWith("//")) "https:$it" else Http.https(it) }
        val arr = d.optJSONArray("pages") ?: return@withContext emptyList()
        (0 until arr.length()).mapNotNull { i ->
            val p = arr.optJSONObject(i) ?: return@mapNotNull null
            val cid = p.optLong("cid", 0L)
            if (cid == 0L) return@mapNotNull null
            Page(bvid = bvid, cid = cid, index = p.optInt("page", i + 1),
                part = p.optString("part").ifBlank { "P${i + 1}" },
                durationSec = p.optLong("duration", 0L), cover = cover, title = title)
        }
    }

    /** BV 号直达：多 P 视频展开成逐 P 曲目，单 P 也走同一结构。 */
    suspend fun byBvid(bvid: String, cookie: String = ""): List<Track> = withContext(Dispatchers.IO) {
        val ps = pages(bvid, cookie)
        val d = view(bvid, cookie)
        val author = d?.optJSONObject("owner")?.optString("name").orEmpty().ifBlank { "哔哩哔哩" }
        if (ps.isEmpty()) {
            // view 拿不到 pages 时至少给一条，让 BV 直达不至于空手而归
            return@withContext listOf(Track(id = "bili_$bvid", title = d?.optString("title").orEmpty()
                .ifBlank { bvid }, artist = author,
                coverUrl = d?.optString("pic").orEmpty().let { if (it.startsWith("//")) "https:$it" else it },
                source = MusicSource.BILIBILI))
        }
        ps.map { p ->
            Track(
                id = "bili_${p.bvid}|${p.cid}",
                title = if (ps.size > 1) "${p.title} · ${p.part}" else p.title,
                artist = author, album = p.title, coverUrl = p.cover,
                durationMs = p.durationSec * 1000L, source = MusicSource.BILIBILI,
            )
        }
    }

    /** 收藏夹内容：media_id 即 fid，公开收藏夹无需登录也可读取部分内容。 */
    suspend fun favorites(mediaId: String, cookie: String = ""): List<Track> = withContext(Dispatchers.IO) {
        ensureFingerprint()
        runCatching {
            val root = Http.getJson(
                "$API/x/v3/fav/resource/list?media_id=${Http.encode(mediaId)}&pn=1&ps=40&order=mtime&type=0",
                headers(cookie))
            if (root.optInt("code", -1) != 0) return@withContext emptyList()
            val arr = root.optJSONObject("data")?.optJSONArray("medias") ?: return@withContext emptyList()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val bvid = o.optString("bvid")
                if (bvid.isBlank()) return@mapNotNull null
                Track(id = "bili_$bvid", title = o.optString("title"),
                    artist = o.optJSONObject("upper")?.optString("name").orEmpty().ifBlank { "哔哩哔哩" },
                    coverUrl = o.optString("cover").let { if (it.startsWith("//")) "https:$it" else it },
                    durationMs = o.optLong("duration", 0L) * 1000L,
                    source = MusicSource.BILIBILI)
            }
        }.getOrDefault(emptyList())
    }

    /** 从「BV 号 / 收藏夹链接 / 纯 media_id」里解析出第一条意图。 */
    fun parseImport(raw: String): Pair<String, String>? {
        val t = raw.trim()
        if (t.isBlank()) return null
        BV.find(t)?.let { return "bv" to it.value }
        Regex("""(?:fid|media_id)[=:]\s*(\d+)""", RegexOption.IGNORE_CASE).find(t)?.let {
            return "fav" to it.groupValues[1]
        }
        if (t.all { it.isDigit() } && t.length >= 6) return "fav" to t
        return null
    }

    /** 取流：id 形如 bili_BVxxx 或 bili_BVxxx|<cid>（分 P）。 */
    /** 把一个流对象里所有可能的 URL 字段收全（含 backup 数组与单串）。 */
    private fun collectUrls(o: JSONObject): List<String> {
        val out = mutableListOf<String>()
        fun add(u: String) {
            if (u.startsWith("//")) out += "https:$u"
            else if (u.startsWith("http")) out += u
        }
        for (k in listOf("url", "baseUrl", "base_url", "backupUrl", "backup_url", "backupUrlList")) {
            val v = o.opt(k) ?: continue
            when (v) {
                is JSONArray -> for (i in 0 until v.length()) add(v.optString(i))
                is String -> add(v)
            }
        }
        return out
    }

    /** B站 playurl：优先 WBI 签名端点，失败回退旧端点。带 fnval/qn/fourk 档位。 */
    private suspend fun playurl(bvid: String, cid: Long, cookie: String,
                                fnval: Int, fourk: Int, qn: Int): JSONObject {
        val wts = (System.currentTimeMillis() / 1000).toString()
        val params = sortedMapOf(
            "bvid" to bvid, "cid" to cid.toString(), "fnval" to fnval.toString(),
            "fnver" to "0", "fourk" to fourk.toString(), "qn" to qn.toString(), "wts" to wts,
        )
        val sorted = params.entries.joinToString("&") { "${it.key}=${Http.encode(it.value)}" }
        val key = getMixin()
        val h = headers(cookie)
        if (key.isNotBlank()) {
            val signed = "$API/x/player/wbi/playurl?$sorted&w_rid=${md5(sorted + key)}"
            val r = Http.getJson(signed, h)
            if (r.optInt("code", -1) == 0 && r.optJSONObject("data") != null) return r
        }
        return Http.getJson("$API/x/player/playurl?$sorted", h)
    }

    /**
     * 多档取流：4K/Hi-Res 稿件常只返回 mcdn / edge.mountaintoys 镜像域名，CDN 会 403。
     * 依次试 (fnval16 fourk1 qn127) → (fnval16 fourk0 qn80) → (fnval0 qn64) → (fnval0 qn16)，
     * 每档把 durl / dash.video / dash.audio 的 baseUrl 与全部 backup 收齐，
     * 再按上游 prioritizeBiliStreamUrls 把 upos 主站排到镜像前面。
     * 这样 403 时播放器还能自动切下一条候选，而不是「候选 1/1」直接放弃。
     */
    suspend fun streamSet(id: String, cookie: String = ""): BiliStreams = withContext(Dispatchers.IO) {
        ensureFingerprint()
        val raw = id.removePrefix("bili_")
        val bvid = raw.substringBefore('|')
        val cidFixed = raw.substringAfter('|', "").toLongOrNull() ?: 0L
        val cid = if (cidFixed > 0L) cidFixed else runCatching {
            Http.getJson("$API/x/web-interface/view?bvid=$bvid", headers(cookie))
                .optJSONObject("data")?.optLong("cid", 0L) ?: 0L
        }.getOrDefault(0L)
        if (cid == 0L) return@withContext BiliStreams()

        val video = mutableListOf<String>()
        // dash.video 常有 AVC(H.264) / HEVC / AV1 多套编码。老设备与部分平板的
        // MediaCodec 硬解不支持 HEVC/AV1：拿到视频轨也渲染不出来，音频却照常播。
        // 这里按编码打分，AVC 优先，其余编码只作为后续候选（播放器会逐组轮换）。
        val videoEntries = mutableListOf<Pair<String, List<String>>>()
        val audio = mutableListOf<String>()
        val combined = mutableListOf<String>()
        val tiers = listOf(intArrayOf(16, 1, 127), intArrayOf(16, 0, 80),
            intArrayOf(0, 0, 64), intArrayOf(0, 0, 16))
        for (t in tiers) {
            runCatching {
                val d = playurl(bvid, cid, cookie, t[0], t[1], t[2]).optJSONObject("data")
                    ?: return@runCatching
                d.optJSONArray("durl")?.let { du ->
                    for (i in 0 until du.length()) {
                        val o = du.optJSONObject(i) ?: continue
                        combined += collectUrls(o)
                    }
                }
                d.optJSONObject("dash")?.let { dash ->
                    dash.optJSONArray("video")?.let { va ->
                        for (i in 0 until va.length()) {
                            val o = va.optJSONObject(i) ?: continue
                            videoEntries += (o.optString("codecs", "") to collectUrls(o))
                        }
                    }
                    dash.optJSONArray("audio")?.let { aa ->
                        for (i in 0 until aa.length()) {
                            val o = aa.optJSONObject(i) ?: continue
                            audio += collectUrls(o)
                        }
                    }
                }
            }
            // 已经凑够多条可播候选就停，避免为了降档多打四轮网络。
            if (combined.size >= 2 || (video.size >= 2 && audio.size >= 2)) break
        }
        fun codecScore(c: String): Int = when {
            c.contains("avc", true) -> 3          // H.264：兼容性最好
            c.contains("hev", true) || c.contains("hvc", true) -> 2
            c.contains("av01", true) || c.contains("av1", true) -> 1
            else -> 2
        }
        video.addAll(videoEntries.sortedByDescending { codecScore(it.first) }
            .flatMap { it.second })
        fun order(list: List<String>): List<String> {
            val d = list.distinct().filter { it.startsWith("http") }
            return if (d.isEmpty()) emptyList()
            else prioritizeBiliStreamUrls(d.first(), d.drop(1)).distinct()
        }
        BiliStreams(order(video), order(audio), order(combined))
    }

    /** 纯音频模式：多档音频 + 合并流全部候选，交给播放器逐条轮换。 */
    suspend fun resolveUrls(id: String, cookie: String = ""): List<String> =
        streamSet(id, cookie).let { (it.audio + it.combined).distinct() }

    /** fnval=0 无 durl 时：多档 dash 的 video+audio 配对。 */
    suspend fun resolveDashPair(id: String, cookie: String = ""): Pair<String, String>? =
        streamSet(id, cookie).videoPair()

    /** 视频模式：fnval=0 合并流（音视频同轨）的全部候选，含降档 durl。 */
    suspend fun resolveVideoUrl(id: String, cookie: String = ""): List<String> =
        streamSet(id, cookie).combined
}
