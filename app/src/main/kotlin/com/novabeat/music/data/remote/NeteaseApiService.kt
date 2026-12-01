package com.novabeat.music.data.remote

import android.util.Base64
import android.util.Log
import com.novabeat.music.data.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.math.BigInteger
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

/**
 * 网易云音乐音源 —— 仅使用官方接口，不依赖任何第三方解析服务。
 *
 * 旧实现依赖公共 Meting 实例，且外链接口 /song/media/outer/url 早已失效，
 * 导致「能搜到但播不出声」。本次改为：
 * - 搜索：官方 /api/search/get/web
 * - 封面：官方 /api/song/detail
 * - 歌词：官方 /api/song/lyric
 * - 播放链接：明文 /api/song/url + weapi /weapi/song/enhance/player/url 双通道
 *
 * 限制：受版权限制，VIP / 独家曲目可能返回不可用链接或试听片段；
 * 登录 Cookie 仅用于提高可用率，不内置任何账号或密钥。
 */
class NeteaseApiService(private val cookie: String = "") {

    companion object {
        private const val TAG = "NeteaseApi"
        private const val BASE = "https://music.163.com"
        private const val PRESET_KEY = "0CoJUm6Qyw8W8jud"
        private const val AES_IV = "0102030405060708"
        private const val RSA_E = "010001"
        private const val RSA_N =
            "00e0b509f6259df8642dbc35662901477df22677ec152b5ff68ace615bb7b725152b3ab17a" +
            "876aea8a5aa76d2e417629ec4ee341f56135fccf695280104e0312ecbda92557c93870114af" +
            "6c9d05c4f7f0c3685b7a46bee255932575cce10b424d813cfe4875d3e82047b97ddef52741" +
            "d546b8e289dc6935b3ece0462db0a22b8e7"
    }

    /** Android 9+ 禁止明文 HTTP；音源 CDN 基本都同时支持 HTTPS，统一升级 */
    fun toHttps(url: String): String =
        if (url.startsWith("http://")) "https://" + url.removePrefix("http://") else url

    /**
     * 老接口只给 picId 时拼出官方图片地址。
     * 注意：新版接口返回的 `pic_str` 是加密串，明文数字拼 URL 会得到 404；
     * 这里只接受纯数字 ID，加密串交给 detail / 搜索通道解析。
     */
    private fun picFromId(id: String): String {
        val s = id.trim()
        if (s.isBlank() || s == "0" || !s.all { it.isDigit() }) return ""
        return "https://p1.music.126.net/$s.jpg?param=200y200"
    }

    private val randomTexts = listOf(
        "分享一首好听的歌",
        "音乐是生活的调味剂",
        "希望你喜欢这首歌",
        "深夜治愈系歌单",
        "听见好声音"
    )

    private suspend fun httpGet(urlStr: String): String =
        withContext(Dispatchers.IO) {
            val conn = URL(urlStr).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            conn.setRequestProperty("Referer", "$BASE/")
            conn.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
            )
            if (cookie.isNotBlank()) conn.setRequestProperty("Cookie", cookie)
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val text = BufferedReader(InputStreamReader(stream)).use { it.readText() }
            conn.disconnect()
            text
        }

    /** 官方搜索接口 */
    suspend fun searchMusic(songName: String, offset: Int = 0, limit: Int = 20): List<NeteaseSong> =
        withContext(Dispatchers.IO) {
            try {
                val url = "$BASE/api/search/get/web?s=${URLEncoder.encode(songName, "UTF-8")}" +
                        "&type=1&limit=$limit&offset=$offset"
                val resp = httpGet(url)
                val jsonObj = JSONObject(resp)
                if (jsonObj.optInt("code", -1) != 200) {
                    Log.w(TAG, "搜索接口返回错误: ${jsonObj.optInt("code", -1)}")
                    return@withContext emptyList()
                }
                val songsArray = jsonObj.optJSONObject("result")?.optJSONArray("songs")
                    ?: return@withContext emptyList()
                val songs = mutableListOf<NeteaseSong>()
                for (i in 0 until songsArray.length()) {
                    val o = songsArray.getJSONObject(i)
                    val artists = mutableListOf<NeteaseArtist>()
                    o.optJSONArray("artists")?.let { arr ->
                        for (j in 0 until arr.length()) {
                            artists.add(NeteaseArtist(name = arr.getJSONObject(j).optString("name", "")))
                        }
                    }
                    val albumObj = o.optJSONObject("album") ?: o.optJSONObject("al")
                    val album = albumObj?.let {
                        // 搜索接口在部分环境下只给 pic_str（加密串）/ picId，picUrl 为空。
                        // 加密串不能拼图床 URL，只保留可用的明文 URL；缺的交给 enrichCovers 补。
                        val rawPic = it.optString("picUrl", "")
                            .ifBlank { it.optString("img1v1Url", "") }
                        val pic = when {
                            rawPic.startsWith("http") -> toHttps(rawPic)
                            else -> picFromId(
                                it.optString("picId", "").ifBlank { it.optLong("pic", 0L).toString() }
                            )
                        }
                        NeteaseAlbum(name = it.optString("name", ""), picUrl = pic)
                    }
                    songs.add(
                        NeteaseSong(
                            id = o.optLong("id", 0),
                            name = o.optString("name", ""),
                            artists = artists,
                            album = album,
                            duration = o.optInt("duration", 0)
                        )
                    )
                }
                songs
            } catch (e: Exception) {
                Log.e(TAG, "searchMusic error", e)
                emptyList()
            }
        }

    // ---------- weapi 加密（官方 Web 客户端同款，不依赖任何第三方解析服务） ----------
    private fun aesCbc(text: String, key: String): String {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(AES_IV.toByteArray(Charsets.UTF_8))
        )
        return Base64.encodeToString(cipher.doFinal(text.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun rsaEncSecKey(secretKey: String): String {
        val reversed = secretKey.reversed()
        val n = BigInteger(RSA_N, 16)
        val e = BigInteger(RSA_E, 16)
        val m = BigInteger(1, reversed.toByteArray(Charsets.UTF_8))
        return m.modPow(e, n).toString(16).padStart(256, '0')
    }

    private fun randomKey(len: Int): String {
        val alphabet = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
        return (1..len).map { alphabet[Random.nextInt(alphabet.length)] }.joinToString("")
    }

    private fun csrf(): String =
        Regex("""__csrf=([^;\s]+)""").find(cookie)?.groupValues?.get(1) ?: ""

    private fun httpPostForm(urlStr: String, body: String): String {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            conn.setRequestProperty("Referer", "$BASE/")
            conn.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
            )
            if (cookie.isNotBlank()) conn.setRequestProperty("Cookie", cookie)
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            return BufferedReader(InputStreamReader(stream)).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * 取可播放地址。旧外链 /song/media/outer/url 早已失效（返回空/404），
     * 这是上一版「搜索得到结果但点开没声音」的根因。这里改为三级回退：
     * 明文 /api/song/url → weapi /weapi/song/enhance/player/url → 明文 enhance 接口。
     */
    suspend fun getMusicUrls(id: String, br: String = "320000"): List<String> =
        withContext(Dispatchers.IO) {
            val numericId = id.removePrefix("netease_").substringBefore('.')
            val out = linkedSetOf<String>()

            fun collect(resp: String) {
                runCatching {
                    JSONObject(resp).optJSONArray("data")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val u = arr.optJSONObject(i)?.optString("url", "") ?: ""
                            if (u.startsWith("http")) out.add(toHttps(u))
                        }
                    }
                }
            }

            // 方式 1：明文老接口
            runCatching { collect(httpGet("$BASE/api/song/url?id=$numericId&br=$br")) }
                .onFailure { Log.w(TAG, "明文 url 接口失败: ${it.message}") }

            // 方式 2：weapi（官方 Web 播放器同款），Cookie 里的 MUSIC_U 在这里生效
            runCatching {
                val secretKey = randomKey(16)
                val payload = JSONObject().apply {
                    put("ids", "[$numericId]")
                    put("br", br)
                    put("csrf_token", csrf())
                }.toString()
                val params = aesCbc(aesCbc(payload, PRESET_KEY), secretKey)
                val encSecKey = rsaEncSecKey(secretKey)
                val body = "params=${URLEncoder.encode(params, "UTF-8")}" +
                        "&encSecKey=${URLEncoder.encode(encSecKey, "UTF-8")}"
                collect(httpPostForm("$BASE/weapi/song/enhance/player/url?csrf_token=${csrf()}", body))
            }.onFailure { Log.w(TAG, "weapi 失败: ${it.message}") }

            // 方式 3：明文 enhance
            runCatching { collect(httpGet("$BASE/api/song/enhance/player/url?ids=%5B$numericId%5D&br=$br")) }
                .onFailure { Log.w(TAG, "enhance 接口失败: ${it.message}") }

            // 方式 4：低码率兜底（高码率被风控时常见）
            if (out.isEmpty()) {
                runCatching { collect(httpGet("$BASE/api/song/url?id=$numericId&br=128000")) }
            }
            Log.d(TAG, "网易云 $numericId 解析到 ${out.size} 个候选播放地址")
            out.toList()
        }

    /** 兼容旧调用 */
    suspend fun getMusicUrl(id: String, br: String = "320000"): MusicUrlData {
        val u = getMusicUrls(id, br).firstOrNull() ?: ""
        return MusicUrlData(url = u, code = if (u.isEmpty()) 404 else 200, type = "mp3")
    }

    /** 批量补封面：搜索接口常不给 picUrl，用官方 detail 接口一次拿齐 */
    suspend fun enrichCovers(ids: List<String>): Map<String, String> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptyMap()
        val numeric = ids.map { it.removePrefix("netease_").substringBefore('.') }
        val result = mutableMapOf<String, String>()
        val endpoints = listOf(
            "$BASE/api/song/detail?ids=%5B${numeric.joinToString(",")}%5D",
            "$BASE/api/v3/song/detail?ids=%5B${numeric.joinToString(",")}%5D"
        )
        fun parse(resp: String) {
            val songs = JSONObject(resp).optJSONArray("songs") ?: return
            for (i in 0 until songs.length()) {
                val s = songs.optJSONObject(i) ?: continue
                val id = s.optLong("id", 0L).toString()
                val al = s.optJSONObject("album") ?: s.optJSONObject("al")
                val pic = al?.let { a ->
                    a.optString("picUrl", "")
                        .ifBlank { a.optString("img1v1Url", "") }
                        .ifBlank { picFromId(a.optString("picId", "")) }
                } ?: ""
                if (id != "0" && pic.isNotBlank()) result[id] = toHttps(pic)
            }
        }

        for (ep in endpoints) {
            runCatching { parse(httpGet(ep)) }
                .onFailure { Log.w(TAG, "批量封面失败: ${it.message}") }
            if (result.isNotEmpty()) break
        }

        // 明文 detail 被风控时，用官方 Web 播放器同款 weapi
        if (result.isEmpty()) {
            runCatching {
                val secretKey = randomKey(16)
                val idJson = numeric.joinToString(",", "[", "]") { "\"$it\"" }
                val payload = JSONObject().apply {
                    put("c", idJson)
                    put("ids", "[${numeric.joinToString(",")}]")
                    put("csrf_token", csrf())
                }.toString()
                val params = aesCbc(aesCbc(payload, PRESET_KEY), secretKey)
                val body = "params=${URLEncoder.encode(params, "UTF-8")}" +
                        "&encSecKey=${URLEncoder.encode(rsaEncSecKey(secretKey), "UTF-8")}"
                parse(httpPostForm("$BASE/weapi/v3/song/detail?csrf_token=${csrf()}", body))
            }.onFailure { Log.w(TAG, "weapi 批量封面失败: ${it.message}") }
        }
        result
    }

    /** 一次官方搜索的候选，供严格歌词匹配与宽松封面补齐共用 */
    private data class Candidate(
        val id: String, val title: String, val artists: String,
        val cover: String, val rank: Int
    )

    data class LyricMatch(
        val id: String, val cover: String, val matchedTitle: String,
        val matchedArtist: String, val confidence: Float
    )

    /**
     * 版本标记不同（Live / 伴奏 / Remix / 翻唱）时，歌词几乎必然对不上。
     * 这里把它们单独抽出来做互斥校验，而不是简单删掉后强行匹配。
     */
    private val versionWords = listOf(
        "live", "remix", "instrumental", "karaoke", "acoustic", "cover",
        "伴奏", "纯音乐", "翻唱", "现场", "版", "dj", "radio edit", "demo"
    )

    private fun normalizeTitle(s: String): String = s.lowercase()
        .replace(Regex("""[\p{P}\p{S}\s]+"""), "")
        .trim()

    private fun versionFlags(s: String): Set<String> {
        val low = s.lowercase()
        return versionWords.filter { low.contains(it) }.toSet()
    }

    private fun artistTokens(s: String): Set<String> = s.lowercase()
        .split(Regex("[、,，/&\\s]+"))
        .map { it.trim() }
        .filter { it.length >= 2 }
        .toSet()

    /** 标题相似度：完全相等优先，否则用字符二元组 Jaccard，避免「同名不同曲」瞎配 */
    private fun titleSimilarity(a: String, b: String): Float {
        val x = normalizeTitle(a)
        val y = normalizeTitle(b)
        if (x.isBlank() || y.isBlank()) return 0f
        if (x == y) return 1f
        if (x.contains(y) || y.contains(x)) {
            return minOf(x.length, y.length).toFloat() / maxOf(x.length, y.length) * 0.9f
        }
        fun bigrams(s: String) = (0 until s.length - 1).map { s.substring(it, it + 2) }.toSet()
        val bx = bigrams(x); val by = bigrams(y)
        if (bx.isEmpty() || by.isEmpty()) return 0f
        return (bx intersect by).size.toFloat() / (bx union by).size
    }

    private suspend fun searchCandidates(keyword: String, artist: String): List<Candidate> =
        withContext(Dispatchers.IO) {
            val clean = keyword
                .replace(Regex("""\s*[\[(（][^\])）]*[\])）]\s*"""), " ")
                .replace(Regex("""\s+"""), " ").trim()
            if (clean.isBlank()) return@withContext emptyList()
            // 带上歌手一起搜，让官方排序先按相关性收敛
            val q = if (artist.isNotBlank()) "$clean $artist" else clean
            val url = "$BASE/api/search/get/web?s=${URLEncoder.encode(q, "UTF-8")}" +
                    "&type=1&limit=15&offset=0"
            val json = JSONObject(httpGet(url))
            if (json.optInt("code", -1) != 200) return@withContext emptyList()
            val arr = json.optJSONObject("result")?.optJSONArray("songs")
                ?: return@withContext emptyList()
            val out = mutableListOf<Candidate>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val singers = StringBuilder()
                o.optJSONArray("artists")?.let { a ->
                    for (j in 0 until a.length()) {
                        singers.append(a.optJSONObject(j)?.optString("name", "")).append(" ")
                    }
                }
                val al = o.optJSONObject("album") ?: o.optJSONObject("al")
                val raw = al?.optString("picUrl", "")?.ifBlank { al.optString("img1v1Url", "") } ?: ""
                val cover = if (raw.startsWith("http")) toHttps(raw)
                else picFromId(al?.optString("picId", "") ?: "")
                out.add(
                    Candidate(
                        id = o.optLong("id", 0L).toString(),
                        title = o.optString("name", ""),
                        artists = singers.toString().trim(),
                        cover = cover, rank = i
                    )
                )
            }
            out
        }

    /**
     * 严格歌词匹配：标题相似度、歌手交集、版本标记互斥三重校验。
     * 任何一项不达标就返回 null，宁可显示「暂无歌词」也不乱配。
     */
    suspend fun searchLyricMatch(keyword: String, artist: String = ""): LyricMatch? =
        runCatching {
            val wantedTokens = artistTokens(artist)
            val wantedFlags = versionFlags(keyword)
            var best: LyricMatch? = null
            for (c in searchCandidates(keyword, artist)) {
                val ts = titleSimilarity(keyword, c.title)
                if (ts < 0.78f) continue
                // 一方有 Live / 伴奏 / Remix 而另一方没有，直接排除
                val flags = versionFlags(c.title)
                if (wantedFlags != flags) continue
                val gotTokens = artistTokens(c.artists)
                val artistScore = when {
                    wantedTokens.isEmpty() -> 0.72f
                    (wantedTokens intersect gotTokens).isNotEmpty() -> 1f
                    else -> 0f
                }
                if (artistScore == 0f) continue
                val confidence = ts * 0.7f + artistScore * 0.3f
                if (confidence < 0.75f) continue
                if ((best?.confidence ?: 0f) < confidence) {
                    best = LyricMatch(c.id, c.cover, c.title, c.artists, confidence)
                }
            }
            best
        }.onFailure { Log.w(TAG, "严格歌词匹配失败: ${it.message}") }.getOrNull()

    /**
     * 宽松封面匹配：封面错配的代价远低于歌词错配，所以只做标题相似度 + 排序兜底。
     * 返回 (歌曲ID, 封面URL)。
     */
    suspend fun searchBestMatch(keyword: String, artist: String = ""): Pair<String, String> =
        runCatching {
            val list = searchCandidates(keyword, artist)
            val wanted = versionFlags(keyword)
            val scored = list.map { c ->
                val ts = titleSimilarity(keyword, c.title)
                val flagPenalty = if (wanted != versionFlags(c.title)) 0.25f else 0f
                c to (ts - flagPenalty - c.rank * 0.005f)
            }.filter { it.second >= 0.55f }.maxByOrNull { it.second }
            val c = scored?.first
            if (c == null || c.id == "0") "" to "" else c.id to c.cover
        }.onFailure { Log.w(TAG, "按歌名匹配封面失败: ${it.message}") }.getOrDefault("" to "")

    /** 官方歌曲详情接口取封面，不再回退到第三方图片服务 */
    suspend fun fetchAlbumCover(songId: String, cookie: String = ""): String =
        withContext(Dispatchers.IO) {
            try {
                val id = songId.removePrefix("netease_").substringBefore('.')
                val resp = httpGet("$BASE/api/song/detail/?ids=%5B$id%5D")
                val songs = JSONObject(resp).optJSONArray("songs") ?: return@withContext ""
                if (songs.length() == 0) return@withContext ""
                songs.getJSONObject(0).optJSONObject("album")?.optString("picUrl", "") ?: ""
            } catch (e: Exception) {
                Log.e(TAG, "fetchAlbumCover error", e)
                ""
            }
        }

    /** 官方歌词接口 */
    suspend fun getLyric(id: String): LyricResult =
        withContext(Dispatchers.IO) {
            try {
                val numericId = id.removePrefix("netease_").substringBefore('.')
                val resp = httpGet("$BASE/api/song/lyric?id=$numericId&lv=1&tv=1")
                val jsonObj = JSONObject(resp)
                val lrc = jsonObj.optJSONObject("lrc")?.optString("lyric", "") ?: ""
                val tlyric = jsonObj.optJSONObject("tlyric")?.optString("lyric", "") ?: ""
                LyricResult(
                    rawLrc = lrc,
                    rawTlyric = tlyric,
                    lines = parseLrc(lrc) + parseLrc(tlyric, isTranslation = true)
                )
            } catch (e: Exception) {
                Log.e(TAG, "getLyric error", e)
                LyricResult()
            }
        }

    fun parseLrc(rawLrc: String, isTranslation: Boolean = false): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        val timeRegex = Regex("""\[(\d{2}):(\d{2})(?:\.(\d{2,3}))?\](.*)""")
        rawLrc.lines().forEach { line ->
            val match = timeRegex.find(line) ?: return@forEach
            val min = match.groupValues[1].toInt()
            val sec = match.groupValues[2].toInt()
            val ms = match.groupValues[3].let { if (it.length == 2) it.toInt() * 10 else it.toInt() }
            val text = match.groupValues[4].trim()
            if (text.isNotBlank()) {
                lines.add(
                    LyricLine(
                        timeMs = min * 60000L + sec * 1000L + ms,
                        text = text,
                        translation = if (isTranslation) text else ""
                    )
                )
            }
        }
        return lines.sortedBy { it.timeMs }
    }

    fun getCookie(): String = cookie
    fun withCookie(cookie: String): NeteaseApiService = NeteaseApiService(cookie = cookie)
    fun getRandomText(): String = randomTexts[Random.nextInt(randomTexts.size)]
}
