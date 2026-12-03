package com.novabeat.music.data.remote

import android.content.Context
import com.novabeat.music.core.log.AppLog
import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.ouom.neriplayer.data.model.youtube.auth.YouTubeAuthBundle
import moe.ouom.neriplayer.data.model.youtube.auth.YouTubeAuthHealth
import moe.ouom.neriplayer.data.model.youtube.auth.YouTubeAuthState
import moe.ouom.neriplayer.platform.youtube.api.auth.YouTubeAuthProvider
import moe.ouom.neriplayer.platform.youtube.api.auth.parseCookieHeader
import moe.ouom.neriplayer.platform.youtube.api.client.YouTubeMusicClient
import moe.ouom.neriplayer.platform.youtube.api.protocol.YouTubeMusicSearchFilter
import moe.ouom.neriplayer.platform.youtube.repository.YouTubeMusicPlaybackRepository
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * NovaBeat → NeriPlayer 完整 YouTube Music 链路的桥接。
 *
 * 上游 70 个 Kotlin 文件已按原包名逐文件移植到 `moe/ouom/neriplayer/**`，
 * 这里只做三件事：把本机 Cookie 包成上游的 `YouTubeAuthBundle`、把上游搜索结果
 * 映射成 NovaBeat 的 `Track`、把 `getBestPlayableAudio` 的结果交给播放器。
 *
 * 因此取流走的是上游真实链路：`YouTubeMusicPlaybackRepository` → bootstrap →
 * poToken provider（WebView / BotGuard）/ EJS challenge solver（JavaScriptSandbox
 * 或 WebView fallback）/ signatureCipher 解密 / NewPipe 回退 / HLS manifest，
 * 而不是上一版那条简化 Innertube 直链。
 */
class YtMusicApi(private val context: Context) {

    companion object {
        private const val TAG = "YTM"

        /** 沿用上游 YouTubeAuthImportParser 的字段口径：只认 cookie 行或分号键值。 */
        fun parseCookie(raw: String): String {
            val t = raw.trim()
            if (t.isBlank()) return ""
            val cookieLine = t.lines()
                .firstOrNull { it.trim().startsWith("cookie:", ignoreCase = true) }
                ?.substringAfter(':', "").orEmpty()
            val body = cookieLine.ifBlank { t }
            val map = parseCookieHeader(body)
            return map.entries.joinToString("; ") { "${it.key}=${it.value}" }
        }
    }

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    @Volatile private var cookieRaw: String = ""

    private fun bundle(): YouTubeAuthBundle {
        val c = cookieRaw.trim()
        val cookies = if (c.isBlank()) linkedMapOf() else parseCookieHeader(c)
        return YouTubeAuthBundle(
            cookieHeader = cookies.entries.joinToString("; ") { "${it.key}=${it.value}" },
            cookies = cookies,
            savedAt = if (cookies.isEmpty()) 0L else System.currentTimeMillis(),
        )
    }

    private val authProvider = object : YouTubeAuthProvider {
        override fun getAuthOnce(): YouTubeAuthBundle = bundle()
        override fun getAuthHealthOnce(): YouTubeAuthHealth = YouTubeAuthHealth(
            state = if (cookieRaw.isBlank()) YouTubeAuthState.Missing else YouTubeAuthState.Valid,
            savedAt = if (cookieRaw.isBlank()) 0L else System.currentTimeMillis(),
            checkedAt = System.currentTimeMillis(),
            ageMs = 0L,
        )
    }

    /** 上游官方客户端：search / browse / player，含 bootstrap 与重试。 */
    private val client: YouTubeMusicClient by lazy { YouTubeMusicClient(authProvider, http) }

    /**
     * 上游完整取流仓库：EJS challenge（androidx.javascriptengine）、poToken、
     * streaming cipher 解密、NewPipe 回退、HLS 与缓存都在这里。
     */
    private val playback: YouTubeMusicPlaybackRepository by lazy {
        YouTubeMusicPlaybackRepository(
            okHttpClient = http,
            applicationContext = context.applicationContext,
            authProvider = { bundle() },
        )
    }

    fun updateCookie(raw: String) { cookieRaw = raw }

    suspend fun search(keyword: String, cookie: String): List<Track> = withContext(Dispatchers.IO) {
        updateCookie(cookie)
        runCatching {
            client.search(keyword, 20, YouTubeMusicSearchFilter.Song).mapNotNull { r ->
                if (r.videoId.isBlank() || r.title.isBlank()) return@mapNotNull null
                Track(
                    id = "ytm_${r.videoId}",
                    title = r.title,
                    artist = r.artist.ifBlank { r.subtitle },
                    album = r.album,
                    coverUrl = r.coverUrl,
                    durationMs = r.durationMs,
                    source = MusicSource.YOUTUBE,
                )
            }.distinctBy { it.id }
        }.onFailure {
            AppLog.w(TAG, "search「$keyword」失败：${it.javaClass.simpleName} ${it.message?.take(120)}")
        }.getOrDefault(emptyList())
    }

    /** 走完整链路取一条可播地址；HLS manifest 也一并返回（Media3 已接 exoplayer-hls）。 */
    suspend fun resolveUrls(id: String, cookie: String): List<String> = withContext(Dispatchers.IO) {
        updateCookie(cookie)
        val vid = id.removePrefix("ytm_")
        runCatching {
            val audio = playback.getBestPlayableAudio(videoId = vid, forceRefresh = true)
            if (audio == null) {
                AppLog.w(TAG, "$vid 完整链路未取得可播地址（poToken / EJS / NewPipe 均未命中）")
                return@withContext emptyList<String>()
            }
            AppLog.i(TAG, "$vid 取流成功 type=${audio.streamType} mime=${audio.mimeType}")
            listOf(audio.url)
        }.onFailure {
            AppLog.w(TAG, "$vid 取流异常：${it.javaClass.simpleName} ${it.message?.take(120)}")
        }.getOrDefault(emptyList())
    }
}
