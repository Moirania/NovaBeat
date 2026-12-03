package com.novabeat.music.data.remote

import com.novabeat.music.core.log.AppLog
import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.MessageDigest
import kotlin.random.Random

/**
 * 自建音乐服务器音源（Navidrome / Airsonic / Subsonic 兼容协议）。
 *
 * NeriPlayer 的自建服务器用的是它自己的 API 文档约定，不是 Subsonic，且依赖
 * 独立的 server 模块与账号层，无法整块复制。这里按公开的 Subsonic REST 协议
 * 实现同一类「自己的服务器 + 自己的账号」能力：token+salt 鉴权、search3 检索、
 * stream 取流。登录信息只存本机、只发给用户自己填的服务器地址。
 */
class SubsonicApi {
    data class Config(val url: String = "", val user: String = "", val pass: String = "") {
        val valid: Boolean get() = url.startsWith("http") && user.isNotBlank() && pass.isNotBlank()
    }

    private fun md5(s: String) = MessageDigest.getInstance("MD5")
        .digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private fun base(c: Config): String = c.url.trim().trimEnd('/').let {
        if (it.endsWith("/rest")) it else "$it/rest"
    }

    private fun url(c: Config, view: String, extra: String = ""): String {
        val salt = (0 until 10).map { "abcdefghijklmnopqrstuvwxyz0123456789"[Random.nextInt(36)] }.joinToString("")
        val token = md5(c.pass + salt)
        return "${base(c)}/$view?u=${Http.encode(c.user)}&t=$token&s=$salt" +
            "&v=1.16.1&c=NovaBeat&f=json$extra"
    }

    suspend fun search(keyword: String, c: Config): List<Track> = withContext(Dispatchers.IO) {
        if (!c.valid) return@withContext emptyList()
        runCatching {
            val raw = Http.get(url(c, "search3", "&query=${Http.encode(keyword)}&songCount=30"),
                connectMs = 5_000, readMs = 8_000)
            if (raw.isBlank()) return@withContext emptyList()
            val resp = JSONObject(raw).optJSONObject("subsonic-response") ?: return@withContext emptyList()
            val arr = resp.optJSONObject("searchResult3")?.optJSONArray("song") ?: return@withContext emptyList()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id")
                if (id.isBlank()) return@mapNotNull null
                Track(
                    id = "sub_$id",
                    title = o.optString("title"),
                    artist = o.optString("artist"),
                    album = o.optString("album"),
                    coverUrl = o.optString("coverArt").takeIf { it.isNotBlank() }
                        ?.let { url(c, "getCoverArt", "&id=${Http.encode(it)}&size=300") }.orEmpty(),
                    durationMs = o.optInt("duration", 0) * 1000L,
                    source = MusicSource.SERVER,
                )
            }
        }.onFailure { AppLog.w("SUBSONIC", "search「$keyword」失败：${it.message}") }.getOrDefault(emptyList())
    }

    suspend fun resolveUrls(id: String, c: Config): List<String> = withContext(Dispatchers.IO) {
        if (!c.valid) return@withContext emptyList()
        val sid = id.removePrefix("sub_")
        listOf(url(c, "stream", "&id=${Http.encode(sid)}&maxBitRate=320&format=raw"))
    }
}
