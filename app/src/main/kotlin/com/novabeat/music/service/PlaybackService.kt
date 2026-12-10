package com.novabeat.music.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.novabeat.music.core.model.VideoAspect
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import moe.ouom.neriplayer.core.player.engine.datasource.BILI_AKAMAI_HOST
import moe.ouom.neriplayer.core.player.engine.datasource.BiliStreamHeaders
import moe.ouom.neriplayer.platform.bilibili.api.stream.BiliStreamCredentialInterceptor
import moe.ouom.neriplayer.platform.bilibili.api.stream.isBiliStreamUrl
import moe.ouom.neriplayer.platform.bilibili.api.stream.prioritizeBiliStreamUrls
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.novabeat.music.MainActivity
import com.novabeat.music.R
import com.novabeat.music.core.log.AppLog
import com.novabeat.music.core.model.RepeatMode
import com.novabeat.music.data.remote.Http
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class PlayItem(
    val id: String,
    val title: String,
    val artist: String,
    val coverUrl: String,
    val durationMs: Long,
    val isPodcast: Boolean,
    val startMs: Long = 0L,
)

data class PlayerState(
    val item: PlayItem? = null,
    val playing: Boolean = false,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f,
    val repeat: RepeatMode = RepeatMode.OFF,
    val shuffle: Boolean = false,
    val sleepEndsAt: Long = 0L,
    val volume: Float = 1.0f,
)

/**
 * 前台播放服务。27.5.0 起通知改为标准 Android 媒体样式：
 * NotificationCompat.MediaStyle + 唯一 active 的 MediaSessionCompat，
 * 因此会出现在系统媒体控制（Android 11+ 快速设置媒体面板）、锁屏、蓝牙与耳机按键里。
 * 队列切换仍由应用侧 onNext / onPrev 承担（Media3 播放器只有单 MediaItem）。
 */
@UnstableApi
class PlaybackService : Service() {

    companion object {
        const val CHANNEL_ID = "novabeat_playback"
        const val NOTIFICATION_ID = 1001
        const val ACTION_TOGGLE = "com.novabeat.music.TOGGLE"
        const val ACTION_NEXT = "com.novabeat.music.NEXT"
        const val ACTION_PREV = "com.novabeat.music.PREV"
        const val ACTION_STOP = "com.novabeat.music.STOP"
        const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
    }

    private val binder = LocalBinder()
    private lateinit var player: ExoPlayer
    /** 本机登录态，只注入到 B站 https 拉流请求；不写日志、不上传。 */
    @Volatile private var biliCookie: String = ""
    private val probeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var playGeneration = 0L
    @Volatile private var probeGeneration = 0L
    private lateinit var streamClient: OkHttpClient
    /** 视频合并流（dash video + audio）复用同一套带 B站请求头的 DataSource。 */
    private lateinit var mediaDataSource: DataSource.Factory
    /** 播放器上报的真实视频宽高比（含像素宽高比与旋转修正）；null = 还没有画面或纯音频。 */
    private val _videoRatio = MutableStateFlow<Float?>(null)
    val videoRatio: StateFlow<Float?> = _videoRatio

    fun updateBiliCookie(raw: String) {
        biliCookie = raw.trim()
        AppLog.i(AppLog.Tag.PLAYBACK, "B站 Cookie ${if (biliCookie.isBlank()) "已清除" else "已同步到拉流层"}")
    }
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state
    private val _progress = MutableStateFlow(0L to 0L)
    val progress: StateFlow<Pair<Long, Long>> = _progress
    private val _errors = MutableStateFlow<String?>(null)
    val errors: StateFlow<String?> = _errors

    var onNext: (() -> Unit)? = null
    var onPrev: (() -> Unit)? = null
    var onEnded: (() -> Unit)? = null

    private var candidates: List<String> = emptyList()
    private var candidateIndex = 0
    /** dash 分离流的 (video, audio) 候选组；403 时换下一组 CDN 线路。 */
    private var pairCandidates: List<Pair<String, String>> = emptyList()
    private var pairIndex = 0
    private var pairMode = false
    /** 是否收到过视频尺寸上报；没收到说明该组编码/线路的设备解码器没起来。 */
    @Volatile private var videoSeen = false
    private var current: PlayItem? = null
    private var compatSession: MediaSessionCompat? = null
    private var coverBitmap: Bitmap? = null
    private var tick = 0

    inner class LocalBinder : Binder() { fun service(): PlaybackService = this@PlaybackService }

    /** 同进程 UI 直接绑定视频画面；未初始化时返回 null。 */
    fun exoPlayer(): ExoPlayer? = if (::player.isInitialized) player else null
    fun attachVideoSurface(sv: android.view.SurfaceView) {
        if (::player.isInitialized) player.setVideoSurfaceView(sv)
    }
    fun clearVideoSurface() {
        if (::player.isInitialized) player.clearVideoSurface()
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        // 逐文件移植 NeriPlayer 的拉流 DataSource：OkHttp 逐重定向保留请求头，
        // BiliStreamCredentialInterceptor 防止登录 Cookie 被带到外部重定向域。
        streamClient = OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addNetworkInterceptor(BiliStreamCredentialInterceptor())
            .build()
        val http = OkHttpDataSource.Factory(streamClient)
            .setDefaultRequestProperties(mapOf("Accept" to "*/*"))
        val resolving = ResolvingDataSource.Factory(http) { spec: DataSpec ->
            val host = BiliStreamHeaders.hostOf(spec.uri)
            when {
                // 上游同款：保留原 headers（含 Range）后注入 Referer / PC UA / 登录 Cookie。
                BiliStreamHeaders.shouldInject(spec.uri, host) ->
                    BiliStreamHeaders.build(spec, host, biliCookie)
                host.contains("163.com") || host.contains("126.net") -> {
                    val h = LinkedHashMap(spec.httpRequestHeaders)
                    h["Referer"] = "https://music.163.com/"
                    spec.buildUpon().setHttpRequestHeaders(h).build()
                }
                else -> spec
            }
        }
        mediaDataSource = DefaultDataSource.Factory(this, resolving)
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(mediaDataSource))
            // 起播缓冲从默认 2.5s 降到 1.5s，同时保留足够的播放中缓冲，缩短「点了没声」的等待。
            .setLoadControl(DefaultLoadControl.Builder()
                .setBufferDurationsMs(20_000, 50_000, 1_500, 2_000)
                .build())
            .setAudioAttributes(AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA).build(), true)
            .build()
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(playing = isPlaying)
                notifyNow(); updateCompatState()
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                videoSeen = true
                val w = videoSize.width.toFloat()
                val h = videoSize.height.toFloat()
                if (w <= 0f || h <= 0f) { _videoRatio.value = null; return }
                var r = (w / h) * videoSize.pixelWidthHeightRatio
                // 旋转 90/270 度的竖屏稿件，上报的仍是未旋转尺寸，需要交换宽高。
                if (videoSize.unappliedRotationDegrees == 90 || videoSize.unappliedRotationDegrees == 270)
                    r = 1f / r
                val final = if (r.isFinite() && r > 0f) r else null
                _videoRatio.value = final
                AppLog.i(AppLog.Tag.PLAYBACK,
                    "视频尺寸 ${videoSize.width}x${videoSize.height} par=${videoSize.pixelWidthHeightRatio} rot=${videoSize.unappliedRotationDegrees} → 比例 ${final?.let { String.format("%.3f", it) } ?: "未知"}")
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) onEnded?.invoke()
                if (state == Player.STATE_READY) {
                    _state.value = _state.value.copy(durationMs = player.duration.coerceAtLeast(0L))
                    notifyNow(); updateCompatState()
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                val host = runCatching {
                    java.net.URI(
                        if (pairMode) pairCandidates.getOrNull(pairIndex)?.first.orEmpty()
                        else candidates.getOrNull(candidateIndex).orEmpty()
                    ).host
                }.getOrNull().orEmpty()
                // 原始错误码、底层 cause 与候选域名写进全局日志，
                // 不再只留一句「音频地址不可用」让人猜。
                AppLog.e(AppLog.Tag.PLAYBACK,
                    "Media3 错误 code=${error.errorCode} host=$host cause=${error.cause?.toString()?.take(200)} msg=${error.message?.take(200)} 候选 ${if (pairMode) "${pairIndex + 1}/${pairCandidates.size}" else "${candidateIndex + 1}/${candidates.size}"}")
                if (pairMode) {
                    // 分离流模式下不要退回纯音频候选（否则又变黑屏），只换下一组 CDN 线路。
                    if (pairIndex + 1 < pairCandidates.size) {
                        pairIndex++
                        AppLog.w(AppLog.Tag.PLAYBACK,
                            "切换下一组 dash 线路 ${pairIndex + 1}/${pairCandidates.size}")
                        startPairCandidate()
                    } else {
                        _errors.value = friendly(error)
                        notifyNow()
                    }
                    return
                }
                if (candidateIndex + 1 < candidates.size) {
                    // 旧逻辑 9 条候选逐条 prepare，每条 403 要等 3~4 秒，累计 30 秒以上。
                    // 现在并发探测剩余候选，只把真正返回 2xx 的地址排到前面。
                    val gen = ++probeGeneration
                    val playGen = playGeneration
                    val rest = candidates.drop(candidateIndex + 1)
                    probeScope.launch {
                        val good = probeUrls(rest.take(8))
                        withContext(Dispatchers.Main) {
                            if (gen != probeGeneration || playGeneration != playGen) return@withContext
                            if (good.isNotEmpty()) {
                                candidates = candidates.take(candidateIndex + 1) + good +
                                    rest.filter { it !in good }
                                AppLog.i(AppLog.Tag.PLAYBACK, "并发预检留下 ${good.size} 条可用直链")
                            }
                            candidateIndex++
                            AppLog.w(AppLog.Tag.PLAYBACK, "切换下一条候选 ${candidateIndex + 1}/${candidates.size}")
                            startCandidate()
                        }
                    }
                } else {
                    _errors.value = friendly(error)
                    notifyNow()
                }
            }
        })

        // 唯一 active 的系统媒体会话。系统媒体控制、锁屏、蓝牙与媒体按钮都从这里进。
        compatSession = MediaSessionCompat(this, "NovaBeat").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() { player.play() }
                override fun onPause() { player.pause() }
                override fun onStop() { player.pause() }
                override fun onSkipToNext() { onNext?.invoke() }
                override fun onSkipToPrevious() { onPrev?.invoke() }
                override fun onSeekTo(pos: Long) { player.seekTo(pos) }
                override fun onMediaButtonEvent(mediaButtonEvent: Intent?) =
                    super.onMediaButtonEvent(mediaButtonEvent)
            })
            setFlags(
                MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS
            )
            isActive = true
        }
        handler.post(progressRunnable)
        startForeground(NOTIFICATION_ID, buildNotification())
        updateCompatState()
    }

    private val progressRunnable = object : Runnable {
        override fun run() {
            val d = player.duration.coerceAtLeast(0L)
            _progress.value = player.currentPosition.coerceAtLeast(0L) to d
            val end = _state.value.sleepEndsAt
            if (end > 0 && System.currentTimeMillis() >= end) {
                player.pause()
                _state.value = _state.value.copy(sleepEndsAt = 0L)
            }
            // 厂商胶囊按 PlaybackState 的 position/speed 算实时进度：
            // 兼容模式每 1s 推一次，关闭时维持原来的 2s，省一点后台唤醒。
            if (tick++ % (if (liveCapsule) 2 else 4) == 0) updateCompatState()
            handler.postDelayed(this, 500L)
        }
    }

    private fun updateCompatState() {
        val session = compatSession ?: return
        val item = current
        val playing = _state.value.playing
        val actions = PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or PlaybackStateCompat.ACTION_SEEK_TO or
            PlaybackStateCompat.ACTION_STOP
        session.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(actions)
                .setState(
                    if (playing) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                    player.currentPosition.coerceAtLeast(0L),
                    _state.value.speed,
                )
                .setBufferedPosition(player.bufferedPosition.coerceAtLeast(0L))
                .build()
        )
        val meta = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, item?.title ?: "NovaBeat")
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, item?.artist?.ifBlank { "正在播放" } ?: "正在播放")
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, player.duration.coerceAtLeast(0L))
        // 流体云 / 灵动岛 / Now Bar 常读的标准字段：mediaId、专辑、显示描述。
        // 不写厂商私有 extras 键；私有胶囊由系统按这套标准数据决定是否提升。
        if (liveCapsule) {
            item?.let {
                meta.putString(MediaMetadataCompat.METADATA_KEY_MEDIA_ID, it.id)
                meta.putString(MediaMetadataCompat.METADATA_KEY_ALBUM, "NovaBeat")
                meta.putString(MediaMetadataCompat.METADATA_KEY_ALBUM_ARTIST,
                    it.artist.ifBlank { "NovaBeat" })
                meta.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_DESCRIPTION,
                    "${it.title} · ${it.artist.ifBlank { "未知艺人" }}")
            }
            meta.putLong(MediaMetadataCompat.METADATA_KEY_TRACK_NUMBER, 1L)
            meta.putLong(MediaMetadataCompat.METADATA_KEY_NUM_TRACKS, 1L)
        }
        coverBitmap?.let { meta.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, it) }
        // 蓝牙、车载与部分 OEM 媒体面板不读 Bitmap，只认 URI；两套都给。
        // 标题副标题用 DISPLAY_* 键，避免不同设备取到空串。
        current?.coverUrl?.takeIf { it.startsWith("http") }?.let {
            meta.putString(MediaMetadataCompat.METADATA_KEY_ALBUM_ART_URI, it)
            meta.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON_URI, it)
        }
        meta.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, item?.title ?: "NovaBeat")
        meta.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE,
            item?.artist?.ifBlank { "正在播放" } ?: "正在播放")
        session.setMetadata(meta.build())
    }

    /** 封面小图异步加载，供通知 largeIcon 与系统媒体控制显示；失败就留空，不阻塞播放。 */
    private fun loadCover(url: String) {
        coverBitmap = null
        notifyNow()
        if (url.isBlank()) return
        scope.launch {
            val bmp = withContext(Dispatchers.IO) { decodeCover(url) }
            coverBitmap = bmp
            notifyNow(); updateCompatState()
        }
    }

    /**
     * 封面统一裁成 320×320 方形并压到 ARGB_8888。
     *
     * 原因：MediaSession 元数据经 Binder 跨进程传给系统媒体面板、蓝牙与车载，
     * 大图会触发 TransactionTooLargeException，表现为「其他设备上不显示封面」；
     * 非方形图在 1:1 的媒体卡片里会被裁掉一截，表现为「显示不完整」。
     */
    private fun decodeCover(url: String): Bitmap? = runCatching {
        val raw = when {
            url.startsWith("http") -> {
                val conn = URL(url).openConnection() as HttpURLConnection
                try {
                    conn.connectTimeout = 6_000; conn.readTimeout = 8_000
                    conn.setRequestProperty("User-Agent", UA)
                    conn.setRequestProperty("Referer", if (url.contains("bilibili") || url.contains("hdslb"))
                        "https://www.bilibili.com/" else "https://music.163.com/")
                    conn.inputStream.use { BitmapFactory.decodeStream(it) }
                } finally { conn.disconnect() }
            }
            url.startsWith("content://") || url.startsWith("file://") || url.startsWith("/") ->
                (if (url.startsWith("/")) java.io.FileInputStream(url)
                else contentResolver.openInputStream(Uri.parse(url)))?.use { BitmapFactory.decodeStream(it) }
            else -> null
        } ?: return null
        val size = 320
        val w = raw.width; val h = raw.height
        if (w <= 0 || h <= 0) return null
        val scale = maxOf(size.toFloat() / w, size.toFloat() / h)
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate((size - w * scale) / 2f, (size - h * scale) / 2f)
        }
        val square = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(square)
        val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(raw, matrix, paint)
        if (!raw.isRecycled) raw.recycle()
        square
    }.getOrNull()

    private fun friendly(e: PlaybackException): String {
        val msg = e.message.orEmpty()
        return when {
            msg.contains("Source error", true) -> "播放失败：音频地址不可用"
            msg.contains("403") || msg.contains("BAD_HTTP_STATUS") -> "音源拒绝了这次请求，音频地址不可用"
            msg.contains("404") -> "音频地址已失效"
            msg.contains("CLEARTEXT") -> "明文链接被系统拦截，已尝试升级为 HTTPS"
            msg.contains("TIMEOUT") || msg.contains("Unable to connect") -> "网络连接超时，检查网络后重试"
            else -> "播放失败：${msg.take(60)}"
        }
    }

    /** 把播放器从错误态复位成「可重播」，不自动重试坏链。 */
    fun resetAfterError() {
        runCatching {
            player.stop()
            player.seekTo(0L)
        }
        _state.value = _state.value.copy(playing = false)
        _errors.value = null
        notifyNow(); updateCompatState()
    }

    /** 本次起播已经失败过的候选，交给换源逻辑排除。 */
    fun failedCandidates(): List<String> =
        if (pairMode) pairCandidates.take(pairIndex + 1).flatMap { listOf(it.first, it.second) }
        else candidates.take(candidateIndex + 1).map { it }

    /** 本地文件交给 DefaultDataSource 的 Content/File 分支，不走网络候选生成。 */
    private fun isLocalUri(u: String): Boolean =
        u.startsWith("content://") || u.startsWith("file://")

    fun play(item: PlayItem, urls: List<String>) {
        AppLog.i(AppLog.Tag.PLAYBACK, "play() ${item.title}，传入 ${urls.size} 条地址")
        pairMode = false
        pairCandidates = emptyList()
        _videoRatio.value = null
        val cleaned = urls.map { Http.playable(it) }
            .filter { it.isNotBlank() && (it.startsWith("http") || isLocalUri(it)) }
            .distinct()
        // 根因修复：旧实现 base = ...filter { startsWith("http") }，把 content:// / file://
        // 全部丢掉，后面那层允许本地 scheme 的 filter 形同虚设 → 本地音乐点了没声音，
        // 换源又按曲名去搜网络，日志里就出现「本地曲目传入 21 条候选」。
        val local = cleaned.filter { isLocalUri(it) }
        if (local.isNotEmpty()) {
            candidates = local
            AppLog.i(AppLog.Tag.PLAYBACK, "本地文件直播 ${local.size} 条（跳过网络候选生成）")
        } else {
            val base = cleaned.filter { it.startsWith("http") }
            // 上游同款排序：upos 主站优先、bilivideo 次之、第三方镜像最后。
            val ordered = if (base.size > 1 && base.all { isBiliStreamUrl(it) })
                prioritizeBiliStreamUrls(base.first(), base.drop(1)) else base
            candidates = ordered.flatMap { u ->
                // https 优先：明文直链在 Android 9+ 常被拦截，先试 https 能省一次超时等待。
                listOfNotNull(Http.httpsVariant(u) ?: u, u)
            }.filter { it.startsWith("http") }.distinct()
        }
        if (candidates.isEmpty()) {
            _errors.value = "这首暂时取不到播放链接。版权受限或接口不可用时，切换音源或填写 Cookie 试试"
            return
        }
        playGeneration++
        current = item
        candidateIndex = 0
        _state.value = _state.value.copy(item = item, durationMs = item.durationMs)
        _progress.value = item.startMs to item.durationMs
        loadCover(item.coverUrl)
        startCandidate()
        notifyNow(); updateCompatState()
    }

    /** 与播放器完全一致的请求头；Range 只取 2 字节，不消耗流量。 */
    private fun headersFor(url: String): Map<String, String> {
        val uri = android.net.Uri.parse(url)
        val host = BiliStreamHeaders.hostOf(uri)
        val h = LinkedHashMap<String, String>()
        h["Accept"] = "*/*"
        h["Range"] = "bytes=0-1"
        when {
            BiliStreamHeaders.shouldInject(uri, host) -> {
                h["Referer"] = BiliStreamHeaders.BILI_REFERER
                h["User-Agent"] = BiliStreamHeaders.BILI_USER_AGENT
                if (url.startsWith("https", true) && host != BILI_AKAMAI_HOST && biliCookie.isNotBlank())
                    h["Cookie"] = biliCookie
            }
            host.contains("163.com") || host.contains("126.net") ->
                h["Referer"] = "https://music.163.com/"
        }
        return h
    }

    /** 并发短探测：只把 200/206 的直链留下，按响应耗时排序。 */
    private suspend fun probeUrls(urls: List<String>): List<String> = coroutineScope {
        // OkHttp 只接受 http/https；本地 URI 交给系统 DataSource，不参与网络预检。
        val http = urls.filter { it.startsWith("http") }
        if (http.isEmpty()) return@coroutineScope emptyList()
        http.map { u -> async {
            val t0 = System.currentTimeMillis()
            val code = runCatching {
                val req = Request.Builder().url(u).get().apply {
                    headersFor(u).forEach { (k, v) -> header(k, v) }
                }.build()
                streamClient.newCall(req).execute().use { it.code }
            }.getOrDefault(0)
            if (code in 200..299) u to (System.currentTimeMillis() - t0) else null
        } }.awaitAll().filterNotNull().sortedBy { it.second }.map { it.first }
    }

    /** 用户切换画面策略：自适应 = 完整显示（可能有黑边），铺满 = 裁剪四周。 */
    fun setVideoAspect(v: VideoAspect) {
        if (!::player.isInitialized) return
        player.videoScalingMode = if (v.isFill)
            C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
        else C.VIDEO_SCALING_MODE_SCALE_TO_FIT
        AppLog.i(AppLog.Tag.PLAYBACK, "视频画面策略 ${v.label}")
    }

    /**
     * B站 fnval=0 没给 durl 合并流时，dash 只有分离的 video / audio 两条轨道。
     * 用 MergingMediaSource 拼成一条带声带画的媒体源，避免「有 SurfaceView 但整屏黑」。
     */
    fun playPair(item: PlayItem, videoUrls: List<String>, audioUrls: List<String>) {
        val v = videoUrls.map { Http.playable(it) }.filter { it.startsWith("http") }.distinct().take(4)
        val a = audioUrls.map { Http.playable(it) }.filter { it.startsWith("http") }.distinct().take(3)
        if (v.isEmpty() || a.isEmpty()) { play(item, audioUrls); return }
        playGeneration++
        pairMode = true
        pairCandidates = v.flatMap { vv -> a.map { aa -> vv to aa } }
        pairIndex = 0
        _videoRatio.value = null
        current = item
        candidates = a
        candidateIndex = 0
        _state.value = _state.value.copy(item = item, durationMs = item.durationMs)
        _progress.value = item.startMs to item.durationMs
        loadCover(item.coverUrl)
        startPairCandidate()
        scheduleVideoWatchdog()
        _errors.value = null
        AppLog.i(AppLog.Tag.PLAYBACK,
            "dash 分离流合并起播 ${item.title}，${pairCandidates.size} 组候选（403 自动换线路）")
        notifyNow(); updateCompatState()
    }

    /**
     * 设备解码兜底：B站 dash.video 混有 AVC / HEVC / AV1，老手机与部分平板的
     * MediaCodec 硬解不支持后两者，音频照常播但画面永远不出来（onVideoSizeChanged 不回调）。
     * 3.5 秒还没收到视频尺寸就自动换下一组线路/编码，直到出画面或候选耗尽。
     */
    private fun scheduleVideoWatchdog() {
        val gen = playGeneration
        val idx = pairIndex
        scope.launch {
            kotlinx.coroutines.delay(3500)
            if (gen != playGeneration || !pairMode || videoSeen) return@launch
            // 期间若 403 已经切过组，重新计时，避免一次跳掉两组。
            if (pairIndex != idx) { scheduleVideoWatchdog(); return@launch }
            if (pairIndex + 1 >= pairCandidates.size) {
                AppLog.w(AppLog.Tag.PLAYBACK,
                    "视频轨始终未就绪（${pairCandidates.size} 组候选），疑似设备解码器不支持该编码")
                return@launch
            }
            pairIndex++
            AppLog.w(AppLog.Tag.PLAYBACK,
                "视频轨未就绪，自动切换下一组线路 ${pairIndex + 1}/${pairCandidates.size}（编码兼容）")
            startPairCandidate()
            scheduleVideoWatchdog()
        }
    }

    private fun startPairCandidate() {
        val (v, a) = pairCandidates.getOrNull(pairIndex) ?: return
        videoSeen = false
        val factory = ProgressiveMediaSource.Factory(mediaDataSource)
        val videoSource = factory.createMediaSource(MediaItem.Builder().setUri(v).build())
        val audioSource = factory.createMediaSource(MediaItem.Builder().setUri(a).build())
        player.setMediaSource(MergingMediaSource(videoSource, audioSource))
        player.setPlaybackParameters(PlaybackParameters(_state.value.speed))
        player.prepare()
        if ((current?.startMs ?: 0L) > 0) player.seekTo(current!!.startMs) else player.seekTo(0L)
        player.play()
        _videoRatio.value = null
        _errors.value = null
    }

    private fun startCandidate() {
        val url = candidates.getOrNull(candidateIndex) ?: return
        player.setMediaItem(MediaItem.Builder().setUri(url).setMediaId(current?.id.orEmpty()).build())
        player.setPlaybackParameters(PlaybackParameters(_state.value.speed))
        player.prepare()
        if ((current?.startMs ?: 0L) > 0) player.seekTo(current!!.startMs) else player.seekTo(0L)
        player.play()
        _errors.value = null
    }

    /** 起播后后台补齐封面时刷新通知与系统媒体卡片，不重新 prepare 播放器。 */
    fun updateCover(url: String) {
        if (url.isBlank() || current == null) return
        current = current!!.copy(coverUrl = url)
        loadCover(url)
    }

    fun togglePlayPause() { if (player.isPlaying) player.pause() else player.play() }
    fun seekTo(ms: Long) { player.seekTo(ms.coerceAtLeast(0)) }
    fun skipBy(deltaMs: Long) { player.seekTo((player.currentPosition + deltaMs).coerceAtLeast(0)) }
    fun setSpeed(value: Float) {
        _state.value = _state.value.copy(speed = value)
        player.setPlaybackParameters(PlaybackParameters(value))
        updateCompatState()
    }
    /** 流体云 / 灵动岛兼容模式：把标准媒体会话与通知元数据补到最完整（默认开）。 */
    @Volatile private var liveCapsule = true
    fun setLiveCapsule(value: Boolean) {
        liveCapsule = value
        updateCompatState()
        notifyNow()
    }

    fun setRepeat(value: RepeatMode) { _state.value = _state.value.copy(repeat = value) }
    fun setShuffle(value: Boolean) { _state.value = _state.value.copy(shuffle = value) }
    fun setVolume(value: Float) {
        val v = value.coerceIn(0f, 1f)
        player.volume = v
        _state.value = _state.value.copy(volume = v)
    }
    fun setSleep(minutes: Int) {
        _state.value = _state.value.copy(
            sleepEndsAt = if (minutes > 0) System.currentTimeMillis() + minutes * 60_000L else 0L
        )
    }
    fun clearError() { _errors.value = null }
    fun currentPosition(): Long = player.currentPosition
    fun stopPlayback() { player.stop(); _state.value = _state.value.copy(playing = false) }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // LOW 会被部分 OEM 折叠进「静默通知」，下拉通知栏看起来像「没有通知」。
            // 提到 DEFAULT 但关掉声音/震动，媒体卡片留在常规通知区。
            val channel = NotificationChannel(CHANNEL_ID, "正在播放", NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun pending(action: String): PendingIntent {
        val intent = Intent(this, PlaybackService::class.java).setAction(action)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getService(this, action.hashCode(), intent, flags)
    }

    private fun buildNotification(): android.app.Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        )
        val item = _state.value.item
        // 标准媒体样式：关联唯一 active 的 MediaSessionCompat，系统媒体控制面板才会收录。
        val style = MediaStyle()
            .setShowActionsInCompactView(0, 1, 2)
            .setShowCancelButton(false)
        compatSession?.sessionToken?.let { style.setMediaSession(it) }
        val b = NotificationCompat.Builder(this, CHANNEL_ID)
            .setStyle(style)
            .setSmallIcon(R.drawable.ic_stat_music)
            .setContentTitle(item?.title ?: "NovaBeat")
            .setContentText(item?.artist?.ifBlank { "正在播放" } ?: "正在播放")
            .setLargeIcon(coverBitmap)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setSound(null)
            .setVibrate(null)
            // 兼容模式下暂停也常驻，避免厂商胶囊在暂停瞬间闪退。
            .setOngoing(if (liveCapsule) true else _state.value.playing)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_previous, "上一首", pending(ACTION_PREV))
            .addAction(
                if (_state.value.playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (_state.value.playing) "暂停" else "播放", pending(ACTION_TOGGLE)
            )
            .addAction(android.R.drawable.ic_media_next, "下一首", pending(ACTION_NEXT))
        if (liveCapsule) OemLiveCapsule.applyNotification(b, _state.value.playing, player.currentPosition)
        return b.build()
    }

    private fun notifyNow() {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> togglePlayPause()
            ACTION_NEXT -> onNext?.invoke()
            ACTION_PREV -> onPrev?.invoke()
            ACTION_STOP -> stopPlayback()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        probeScope.cancel()
        handler.removeCallbacks(progressRunnable)
        scope.cancel()
        compatSession?.isActive = false
        compatSession?.release()
        player.release()
        super.onDestroy()
    }
}
