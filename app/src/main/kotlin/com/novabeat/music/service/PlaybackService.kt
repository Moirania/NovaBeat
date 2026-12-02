package com.novabeat.music.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import com.novabeat.music.MainActivity
import com.novabeat.music.R
import com.novabeat.music.core.model.RepeatMode
import com.novabeat.music.data.remote.Http
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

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
 * Media3 前台播放服务。后台播放、锁屏 / 通知控制、耳机按键由 MediaSession 承担；
 * 高频进度走独立 StateFlow，不并入 UI 主状态，避免整树重组。
 */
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
    private var mediaSession: MediaSession? = null
    private val handler = Handler(Looper.getMainLooper())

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
    private var current: PlayItem? = null

    inner class LocalBinder : Binder() { fun service(): PlaybackService = this@PlaybackService }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(UA)
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(mapOf("Accept" to "*/*"))
        // 按域名注入请求头：B站 CDN 需要 Referer / Origin，网易云 CDN 需要自家 Referer；
        // 其余域名保持干净请求，避免把 B站头带去第三方接口。
        val resolving = ResolvingDataSource.Factory(http) { spec: DataSpec ->
            val host = spec.uri.host.orEmpty()
            val h = mutableMapOf<String, String>()
            when {
                host.contains("bilibili") || host.contains("hdslb") || host.contains("bili") -> {
                    h["Referer"] = "https://www.bilibili.com/"
                    h["Origin"] = "https://www.bilibili.com"
                }
                host.contains("163.com") || host.contains("126.net") -> h["Referer"] = "https://music.163.com/"
            }
            if (h.isEmpty()) spec else spec.buildUpon().setHttpRequestHeaders(h).build()
        }
        val dataSource = DefaultDataSource.Factory(this, resolving)
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
            .setAudioAttributes(AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA).build(), true)
            .build()
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(playing = isPlaying)
                notifyNow()
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) onEnded?.invoke()
                if (state == Player.STATE_READY) {
                    _state.value = _state.value.copy(durationMs = player.duration.coerceAtLeast(0L))
                    notifyNow()
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                if (candidateIndex + 1 < candidates.size) {
                    candidateIndex++
                    startCandidate()
                } else {
                    _errors.value = friendly(error)
                    notifyNow()
                }
            }
        })
        mediaSession = MediaSession.Builder(this, player).build()
        handler.post(progressRunnable)
        startForeground(NOTIFICATION_ID, buildNotification())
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
            handler.postDelayed(this, 500L)
        }
    }

    private fun friendly(e: PlaybackException): String {
        val msg = e.message.orEmpty()
        return when {
            msg.contains("403") || msg.contains("BAD_HTTP_STATUS") -> "音源拒绝了这次请求，可切换音源或稍后重试"
            msg.contains("404") -> "音频地址已失效，试试其他版本"
            msg.contains("CLEARTEXT") -> "明文链接被系统拦截，已尝试升级为 HTTPS"
            msg.contains("TIMEOUT") || msg.contains("Unable to connect") -> "网络连接超时，检查网络后重试"
            else -> "播放失败：${msg.take(60)}"
        }
    }

    fun play(item: PlayItem, urls: List<String>) {
        // 明文地址同时给 http 与 https 两个候选，失败时 onPlayerError 自动换下一个。
        candidates = urls.flatMap { raw ->
            val u = Http.playable(raw)
            listOfNotNull(u, Http.httpsVariant(u))
        }.filter { it.startsWith("http") || it.startsWith("content://") || it.startsWith("file://") }
            .distinct()
        if (candidates.isEmpty()) {
            _errors.value = "这首暂时取不到播放链接。版权受限或接口不可用时，切换音源或填写 Cookie 试试"
            return
        }
        current = item
        candidateIndex = 0
        _state.value = _state.value.copy(item = item, durationMs = item.durationMs)
        _progress.value = item.startMs to item.durationMs
        startCandidate()
        notifyNow()
    }

    private fun startCandidate() {
        val url = candidates.getOrNull(candidateIndex) ?: return
        player.setMediaItem(MediaItem.Builder().setUri(url).setMediaId(current?.id.orEmpty()).build())
        player.setPlaybackParameters(PlaybackParameters(_state.value.speed))
        player.prepare()
        if ((current?.startMs ?: 0L) > 0) player.seekTo(current!!.startMs) else player.seekTo(0L)
        // 显式 play()：不依赖 playWhenReady 的残留状态，避免「点了没反应、要拉一下进度条才动」。
        player.play()
        _errors.value = null
    }

    fun togglePlayPause() { if (player.isPlaying) player.pause() else player.play() }
    fun seekTo(ms: Long) { player.seekTo(ms.coerceAtLeast(0)) }
    fun skipBy(deltaMs: Long) { player.seekTo((player.currentPosition + deltaMs).coerceAtLeast(0)) }
    fun setSpeed(value: Float) {
        _state.value = _state.value.copy(speed = value)
        player.setPlaybackParameters(PlaybackParameters(value))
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
            val channel = NotificationChannel(CHANNEL_ID, "正在播放", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun pending(action: String): PendingIntent {
        val intent = Intent(this, PlaybackService::class.java).setAction(action)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getService(this, action.hashCode(), intent, flags)
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        )
        val item = _state.value.item
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_music)
            .setContentTitle(item?.title ?: "NovaBeat")
            .setContentText(item?.artist?.ifBlank { "正在播放" } ?: "正在播放")
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(_state.value.playing)
            .addAction(android.R.drawable.ic_media_previous, "上一首", pending(ACTION_PREV))
            .addAction(
                if (_state.value.playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (_state.value.playing) "暂停" else "播放", pending(ACTION_TOGGLE)
            )
            .addAction(android.R.drawable.ic_media_next, "下一首", pending(ACTION_NEXT))
            .build()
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
        handler.removeCallbacks(progressRunnable)
        mediaSession?.release()
        player.release()
        super.onDestroy()
    }
}
