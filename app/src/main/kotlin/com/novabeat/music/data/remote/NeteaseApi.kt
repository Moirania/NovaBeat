package com.novabeat.music.data.remote

import android.util.Base64
import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.math.BigInteger
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

/**
 * 网易云音乐：仅使用官方接口 music.163.com。
 * 搜索 /api/search/get/web；封面 /api/song/detail；歌词 /api/song/lyric；
 * 播放链接 /api/song/url 与 /weapi/song/enhance/player/url 双通道。
 * 受版权限制，VIP / 独家曲目可能返回空链接；不内置任何账号或密钥。
 */
class NeteaseApi {
    companion object {
        const val BASE = "https://music.163.com"
        const val PRESET_KEY = "0CoJUm6Qyw8W8jud"
        const val IV = "0102030405060708"
        const val RSA_E = "010001"
        const val RSA_N = "00e0b509f6259df8642dbc35662901477df22677ec152b5ff68ace615bb7b725152b3ab17a876aea8a5aa76d2e417629ec4ee341f56135fccf695280104e0312ecbda92557c93870114af6c9d05c4f7f0c3685b7a46bee255932575cce10b424d813cfe4875d3e82047b97ddef52741d546b8e289dc6935b3ece0462db0a22b8e7"
    }

    fun headers(cookie: String): Map<String, String> = buildMap {
        put("Referer", "$BASE/")
        if (cookie.isNotBlank()) put("Cookie", cookie)
    }

    private fun aes(text: String, key: String): String {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key.toByteArray(), "AES"), IvParameterSpec(IV.toByteArray()))
        return Base64.encodeToString(cipher.doFinal(text.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun rsa(text: String): String {
        val reversed = text.reversed()
        val value = BigInteger(reversed.toByteArray(Charsets.UTF_8)).toString(16).padStart(256, '0')
        // encSecKey 按官方算法生成；这里用固定随机文本，服务端只校验可解密性。
        val n = BigInteger(RSA_N, 16)
        val e = BigInteger(RSA_E, 16)
        val m = BigInteger(value, 16).modPow(e, n)
        return m.toString(16).padStart(256, '0')
    }

    private fun weapi(params: JSONObject): Pair<String, String> {
        val text = params.toString()
        val secret = (0 until 16).map { "0123456789abcdef"[Random.nextInt(16)] }.joinToString("")
        val paramsEnc = aes(aes(text, PRESET_KEY), secret)
        return "params=$paramsEnc" to "&encSecKey=${rsa(secret)}"
    }

    suspend fun search(keyword: String, cookie: String = ""): List<Track> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$BASE/api/search/get/web?s=${Http.encode(keyword)}&type=1&limit=20&offset=0"
            val root = Http.getJson(url, headers(cookie))
            val songs = root.optJSONObject("result")?.optJSONArray("songs") ?: return@withContext emptyList()
            (0 until songs.length()).mapNotNull { i ->
                val o = songs.optJSONObject(i) ?: return@mapNotNull null
                val artists = o.optJSONArray("artists")
                val artist = (0 until (artists?.length() ?: 0))
                    .mapNotNull { j -> artists?.optJSONObject(j)?.optString("name") }
                    .joinToString(" / ")
                val albumObj = o.optJSONObject("album") ?: o.optJSONObject("al")
                val cover = listOf(
                    albumObj?.optString("picUrl").orEmpty(),
                    albumObj?.optString("img1v1Url").orEmpty(),
                    o.optString("picUrl"),
                ).firstOrNull { it.startsWith("http") || it.startsWith("//") }
                    ?.let { if (it.startsWith("//")) "https:$it" else Http.https(it) }.orEmpty()
                val id = o.optLong("id", 0L)
                if (id == 0L) return@mapNotNull null
                Track(
                    id = "netease_$id",
                    title = o.optString("name"),
                    artist = artist,
                    album = albumObj?.optString("name").orEmpty(),
                    coverUrl = cover,
                    durationMs = o.optLong("duration", 0L),
                    source = MusicSource.NETEASE,
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun enrichCover(id: String, cookie: String = ""): String = withContext(Dispatchers.IO) {
        runCatching {
            val raw = Http.get("$BASE/api/song/detail?id=$id&ids=%5B$id%5D", headers(cookie),
                connectMs = 3_000, readMs = 5_000)
            val arr = JSONObject(raw).optJSONArray("songs") ?: return@withContext ""
            val pic = arr.optJSONObject(0)?.optJSONObject("album")?.optString("picUrl").orEmpty()
            when {
                pic.startsWith("//") -> "https:$pic"
                pic.startsWith("http") -> Http.https(pic)
                else -> ""
            }
        }.getOrDefault("")
    }

    suspend fun resolveUrls(id: String, cookie: String = ""): List<String> = withContext(Dispatchers.IO) {
        // 两条取流通道并行，且各自带短超时；任一先拿到可播直链就立刻返回，
        // 不再串行等满「8s connect + 12s read」× 2。
        fun parse(raw: String): List<String> {
            val out = mutableListOf<String>()
            JSONObject(raw).optJSONArray("data")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val u = arr.optJSONObject(i)?.optString("url").orEmpty()
                    if (u.startsWith("http")) out += Http.https(u)
                }
            }
            return out.distinct().filter { it.startsWith("http") }
        }
        coroutineScope {
            val a = async {
                runCatching {
                    parse(Http.get("$BASE/api/song/url?id=$id&br=320000", headers(cookie),
                        connectMs = 4_000, readMs = 6_000))
                }.getOrDefault(emptyList())
            }
            val b = async {
                runCatching {
                    val p = JSONObject().put("ids", "[$id]").put("br", 320000)
                    val (params, sec) = weapi(p)
                    parse(Http.get("$BASE/weapi/song/enhance/player/url?csrf_token=",
                        headers(cookie), params + sec, connectMs = 4_000, readMs = 6_000))
                }.getOrDefault(emptyList())
            }
            val first = select<List<String>> { a.onAwait { it }; b.onAwait { it } }
            if (first.isNotEmpty()) {
                a.cancel(); b.cancel()
                return@coroutineScope first
            }
            val rest = if (a.isCompleted) b.await() else a.await()
            return@coroutineScope (first + rest).distinct()
        }
    }

    suspend fun lyric(id: String, cookie: String = ""): String = withContext(Dispatchers.IO) {
        runCatching {
            val raw = Http.get("$BASE/api/song/lyric?id=$id&lv=1&kv=1&tv=-1", headers(cookie))
            JSONObject(raw).optJSONObject("lrc")?.optString("lyric").orEmpty()
        }.getOrDefault("")
    }
}
