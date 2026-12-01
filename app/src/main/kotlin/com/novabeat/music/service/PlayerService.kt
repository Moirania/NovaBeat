package com.novabeat.music.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.audiofx.Equalizer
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
import com.novabeat.music.data.model.*
import com.novabeat.music.ui.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class PlayerService : Service() {

    companion object {
        const val TAG = "PlayerService"
        const val CHANNEL_ID = "novabeat_player_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_PLAY_PAUSE = "action_play_pause"
        const val ACTION_NEXT = "action_next"
        const val ACTION_PREV = "action_prev"
        const val ACTION_STOP = "action_stop"
        const val UA =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
    }

    private val binder = PlayerBinder()
    private lateinit var exoPlayer: ExoPlayer
    private lateinit var mediaSession: MediaSession
    private val handler = Handler(Looper.getMainLooper())

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState

    /**
     * 高频播放进度独立于 PlaybackState。
     * 旧实现每 500ms copy 整个 PlaybackState，导致所有订阅者（首页、音乐库、
     * 迷你播放器、全屏播放器、歌词）整树重组；叠加每帧无限动画后在中低端机上明显掉帧。
     * 现在只有真正需要进度的组件订阅这一条流。
     */
    private val _progress = MutableStateFlow(0L to 0L)
    val progress: StateFlow<Pair<Long, Long>> = _progress

    private val _error = MutableStateFlow<String?>(null)
    val errors: StateFlow<String?> = _error
    fun clearError() { _error.value = null }

    /** 队列里的歌若还没解析过真实地址，交给 ViewModel 重新解析后再播 */
    var onRequestPlayIndex: ((Int) -> Unit)? = null

    private val queue = mutableListOf<Song>()
    private var currentIndex = -1
    private var currentSong: Song? = null
    private var favorites = mutableSetOf<String>()

    /** 当前歌曲的多个候选播放地址，失败时自动逐个切换 */
    private var currentAlternatives: List<String> = emptyList()
    private var currentAltIndex = 0

    internal var equalizer: Equalizer? = null
        private set

    val eqPresets = mapOf(
        "默认" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        "流行" to listOf(-1f, 2f, 4f, 3f, 0f, -1f, -1f, 0f, 1f, 2f),
        "摇滚" to listOf(4f, 3f, -1f, -2f, -2f, -1f, 1f, 3f, 4f, 4f),
        "古典" to listOf(3f, 2f, 0f, -1f, -2f, -1f, 0f, 2f, 3f, 3f),
        "电子" to listOf(3f, 2f, 1f, -1f, -2f, -1f, 1f, 3f, 4f, 4f),
        "爵士" to listOf(2f, 1f, 1f, -1f, -2f, -2f, -1f, 0f, 2f, 3f)
    )

    private var currentPreset = "默认"
    private var currentSpeed = 1.0f
    private var repeatMode = RepeatMode.OFF
    private var shuffle = false

    private val progressRunnable = object : Runnable {
        override fun run() {
            if (this@PlayerService::exoPlayer.isInitialized) {
                val pos = exoPlayer.currentPosition
                val dur = exoPlayer.duration
                // 只推高频流；PlaybackState 里的 durationMs 在切歌时一次性写入，
                // 不再每 500ms 触发整棵 Compose 树重组。
                _progress.value = pos to (if (dur > 0) dur else _progress.value.second)
                handler.postDelayed(this, 500)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        initPlayer()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "NovaBeat 播放器", NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "音乐播放控制通知"
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun initPlayer() {
        android.util.Log.d(TAG, "初始化播放器")
        try {
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent(UA)
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(20_000)
                .setAllowCrossProtocolRedirects(true)

            val prefs = getSharedPreferences("novabeat", MODE_PRIVATE)

            // 音源 CDN 会校验 Referer / Origin / Cookie。之前只覆盖少数域名且只加 Referer，
            // 导致部分 B站音频 403（ERROR_CODE_IO_BAD_HTTP_STATUS）。这里按 host 精确补全，
            // 并在每次请求时重新读取凭据，保证「保存 Cookie」后立即生效。
            val headerAwareFactory = ResolvingDataSource.Factory(httpFactory) { dataSpec: DataSpec ->
                val scheme = dataSpec.uri.scheme?.lowercase().orEmpty()
                // content:// / file:// 是本地音乐，必须由 ContentDataSource 读取。
                // 之前这里只有 HTTP DataSource，本地文件 URI 被当成网络请求直接失败，
                // 表现为「本地音乐全都播放不了」。
                if (scheme != "http" && scheme != "https") {
                    return@Factory dataSpec
                }
                val host = dataSpec.uri.host.orEmpty().lowercase()
                val isBili = listOf(
                    "bili", "hdslb", "akamaized", "upos", "mcdn", "szbdyd", "mirrorali", "mirror"
                ).any { host.contains(it) }
                val isNetease = listOf("126.net", "163.com", "music.126").any { host.contains(it) }

                val headers = dataSpec.httpRequestHeaders.toMutableMap()
                when {
                    isBili -> {
                        headers["Referer"] = "https://www.bilibili.com/"
                        headers["Origin"] = "https://www.bilibili.com"
                        prefs.getString("bili_cookie", "").orEmpty().takeIf { it.isNotBlank() }
                            ?.let { headers["Cookie"] = it }
                    }
                    isNetease -> {
                        headers["Referer"] = "https://music.163.com/"
                        prefs.getString("netease_cookie", "").orEmpty().takeIf { it.isNotBlank() }
                            ?.let { headers["Cookie"] = it }
                    }
                    else -> headers["Referer"] = "https://www.bilibili.com/"
                }
                headers["User-Agent"] = UA
                headers["Accept"] = "*/*"
                dataSpec.buildUpon().setHttpRequestHeaders(headers).build()
            }

            // DefaultDataSource 按 scheme 自动分派：content/file 走本地，http(s) 走上面的 header 工厂
            val compositeFactory = DefaultDataSource.Factory(this, headerAwareFactory)

            exoPlayer = ExoPlayer.Builder(this)
                .setMediaSourceFactory(DefaultMediaSourceFactory(compositeFactory))
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.CONTENT_TYPE_MUSIC)
                        .build(), true
                )
                .setHandleAudioBecomingNoisy(true)
                .build()

            exoPlayer.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    when (state) {
                        Player.STATE_ENDED -> onEnded()
                        Player.STATE_READY -> {
                            initEqualizer()
                            updateState { copy(isPlaying = exoPlayer.isPlaying) }
                        }
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    android.util.Log.e(TAG, "播放失败: ${error.errorCodeName} ${error.message}")
                    val next = currentAltIndex + 1
                    if (next < currentAlternatives.size) {
                        // 自动切换备用 CDN 地址，不打扰用户
                        currentAltIndex = next
                        val url = currentAlternatives[next]
                        android.util.Log.w(TAG, "切换备用地址 ${next + 1}/${currentAlternatives.size}")
                        if (currentIndex in queue.indices) {
                            queue[currentIndex] = queue[currentIndex].copy(url = url)
                        }
                        exoPlayer.setMediaItem(
                            MediaItem.Builder().setUri(url).setMediaId(currentSong?.id ?: "").build()
                        )
                        exoPlayer.prepare()
                        exoPlayer.play()
                        return
                    }
                    _error.value = friendlyError(error, currentAlternatives.size)
                    updateState { copy(isPlaying = false) }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    updateState { copy(isPlaying = isPlaying) }
                    handler.removeCallbacks(progressRunnable)
                    if (isPlaying) handler.post(progressRunnable)
                }
            })

            mediaSession = MediaSession.Builder(this, exoPlayer).build()
        } catch (e: Exception) {
            android.util.Log.e(TAG, "初始化播放器失败", e)
        }
    }

    /** 把 ExoPlayer 的原始错误码翻译成用户能看懂、能行动的提示 */
    private fun friendlyError(error: PlaybackException, tried: Int): String {
        val name = error.errorCodeName
        val suffix = if (tried > 1) "（已尝试 $tried 个地址）" else ""
        return when {
            name.contains("CLEARTEXT") ->
                "系统拦截了明文链接，已升级 HTTPS 仍失败$suffix。请检查网络或切换音源"
            name.contains("BAD_HTTP_STATUS") ->
                "音源服务器拒绝访问$suffix。可切换音源，或在「我的」里填入对应 Cookie 后重试"
            name.contains("TIMEOUT") || name.contains("NETWORK") ->
                "网络连接超时$suffix，请检查网络后重试"
            name.contains("PARSING") || name.contains("DECODING") ->
                "音频格式无法解码$suffix，换一首试试"
            else -> "播放失败：${error.message ?: name}$suffix"
        }
    }

    private fun getAudioSessionId(): Int = try {
        val field = exoPlayer.javaClass.getDeclaredField("audioSessionId")
        field.isAccessible = true
        field.getInt(exoPlayer)
    } catch (e: Exception) {
        android.util.Log.w(TAG, "音频会话ID获取失败，使用全局会话")
        0
    }

    private fun initEqualizer() {
        try {
            val sessionId = getAudioSessionId()
            equalizer?.release()
            equalizer = null
            if (sessionId > 0) {
                equalizer = Equalizer(0, sessionId).apply { enabled = true }
                applyPreset(currentPreset)
            }
        } catch (e: Exception) {
            android.util.Log.e(TAG, "均衡器初始化失败", e)
        }
    }

    fun setEqualizerBand(index: Int, value: Float) {
        try {
            equalizer?.let { eq ->
                val minLevel = eq.bandLevelRange[0]
                val maxLevel = eq.bandLevelRange[1]
                eq.setBandLevel(index.toShort(), (value * 100).toInt().toShort().coerceIn(minLevel, maxLevel))
            }
        } catch (e: Exception) { android.util.Log.e(TAG, "EQ set failed", e) }
    }

    fun applyPreset(name: String) {
        currentPreset = name
        eqPresets[name]?.forEachIndexed { i, v -> setEqualizerBand(i, v) }
    }

    fun getCurrentPreset(): String = currentPreset

    fun setPlaybackSpeed(speed: Float) {
        currentSpeed = speed
        exoPlayer.playbackParameters = PlaybackParameters(speed)
    }

    fun getPlaybackSpeed(): Float = currentSpeed

    fun setRepeatMode(mode: RepeatMode) {
        repeatMode = mode
        android.util.Log.d(TAG, "循环模式: $mode")
    }

    fun getRepeatMode(): RepeatMode = repeatMode

    fun setShuffle(enabled: Boolean) {
        shuffle = enabled
    }

    fun isShuffle(): Boolean = shuffle

    /** 播放结束按循环模式决定行为：单曲重播 / 列表循环 / 顺序播完停止 / 随机 */
    private fun onEnded() {
        if (queue.isEmpty()) return
        when {
            repeatMode == RepeatMode.ONE -> {
                exoPlayer.seekTo(0)
                exoPlayer.play()
            }
            shuffle -> {
                val next = (queue.indices).randomOrNull() ?: return
                playIndex(next)
            }
            currentIndex + 1 >= queue.size && repeatMode == RepeatMode.OFF -> {
                exoPlayer.seekTo(0)
                exoPlayer.pause()
                updateState { copy(isPlaying = false, currentPositionMs = 0) }
            }
            else -> playNext()
        }
    }

    /** 播放成功后补齐封面/元数据，不打断播放 */
    fun updateCurrentSongMeta(song: Song) {
        if (currentSong?.id != song.id) return
        currentSong = song
        if (currentIndex in queue.indices) queue[currentIndex] = song
        updateState { copy(currentSong = song, queue = queue.toList()) }
        try {
            startForeground(NOTIFICATION_ID, buildNotification(song))
        } catch (e: Exception) { android.util.Log.w(TAG, "通知更新失败", e) }
    }

    fun setQueue(songs: List<Song>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        queue.clear()
        queue.addAll(songs)
        currentIndex = startIndex.coerceIn(songs.indices)
        currentSong = songs.getOrNull(currentIndex)
        updateState {
            copy(queue = queue.toList(), currentIndex = currentIndex,
                currentSong = currentSong, durationMs = currentSong?.durationMs ?: 0)
        }
    }

    /**
     * @param alternatives 备用播放地址。第一个 403/404 时自动切换下一个。
     */
    fun playSong(song: Song, alternatives: List<String> = emptyList()) {
        val urls = (listOf(song.url) + alternatives)
            .filter {
                it.startsWith("http") || it.startsWith("content://") || it.startsWith("file://")
            }
            .distinct()
        currentAlternatives = urls
        currentAltIndex = 0
        val primary = urls.firstOrNull() ?: song.url
        val resolved = song.copy(url = primary)

        val idx = queue.indexOfFirst { it.id == song.id }
        // 必须替换旧对象：搜索结果里的 Song.url / coverUrl 可能是空的
        val newIndex = if (idx >= 0) { queue[idx] = resolved; idx } else { queue.add(resolved); queue.size - 1 }

        exoPlayer.setMediaItem(MediaItem.Builder().setUri(primary).setMediaId(song.id).build())
        exoPlayer.prepare()
        exoPlayer.play()
        // 切歌立刻清零，避免新歌前 500ms 沿用上一首的进度
        _progress.value = 0L to song.durationMs.coerceAtLeast(0L)
        currentSong = resolved
        currentIndex = newIndex
        updateState {
            copy(currentSong = resolved, currentIndex = newIndex, isPlaying = true,
                queue = queue.toList(), durationMs = song.durationMs)
        }
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
    }

    fun playNext() {
        if (queue.isEmpty()) return
        playIndex((currentIndex + 1) % queue.size)
    }

    fun playPrev() {
        if (queue.isEmpty()) return
        playIndex(if (currentIndex - 1 < 0) queue.size - 1 else currentIndex - 1)
    }

    fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs)
        _progress.value = positionMs to _progress.value.second
    }

    private fun playIndex(index: Int) {
        val target = queue.getOrNull(index) ?: return
        // 队列里是搜索结果（url 为空），必须让 UI 重新解析，否则会播一个空地址
        if (target.url.isBlank()) {
            currentIndex = index
            onRequestPlayIndex?.invoke(index)
            return
        }
        currentSong = target
        currentIndex = index
        currentAlternatives = listOf(target.url)
        currentAltIndex = 0
        exoPlayer.setMediaItem(MediaItem.Builder().setUri(target.url).setMediaId(target.id).build())
        exoPlayer.prepare()
        exoPlayer.play()
        updateState {
            copy(currentIndex = index, currentSong = target, isPlaying = true,
                durationMs = target.durationMs)
        }
    }

    fun getQueue(): List<Song> = queue.toList()

    fun playFromQueue(index: Int) {
        if (index in queue.indices) playIndex(index)
    }

    fun toggleFavorite(songId: String): Boolean =
        if (favorites.contains(songId)) { favorites.remove(songId); false }
        else { favorites.add(songId); true }

    fun isFavorite(songId: String): Boolean = favorites.contains(songId)
    fun getFavorites(): List<Song> = queue.filter { favorites.contains(it.id) }

    private fun updateState(update: PlaybackState.() -> PlaybackState) {
        _playbackState.value = _playbackState.value.update()
    }

    fun buildNotification(song: Song?): Notification {
        val contentIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, contentIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(song?.title ?: "NovaBeat")
            .setContentText(song?.artist ?: "")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(pendingIntent)
            .setOngoing(exoPlayer.isPlaying)
            .addAction(android.R.drawable.ic_media_previous, "上一首", getPendingIntent(ACTION_PREV))
            .addAction(
                if (exoPlayer.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (exoPlayer.isPlaying) "暂停" else "播放",
                getPendingIntent(ACTION_PLAY_PAUSE)
            )
            .addAction(android.R.drawable.ic_media_next, "下一首", getPendingIntent(ACTION_NEXT))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun getPendingIntent(action: String): PendingIntent {
        val intent = Intent(this, PlayerService::class.java).setAction(action)
        return PendingIntent.getService(
            this, action.hashCode(), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForeground(NOTIFICATION_ID, buildNotification(currentSong))
        } catch (e: Exception) { android.util.Log.e(TAG, "startForeground failed", e) }
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> togglePlayPause()
            ACTION_NEXT -> playNext()
            ACTION_PREV -> playPrev()
            ACTION_STOP -> { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    inner class PlayerBinder : Binder() {
        fun getService(): PlayerService = this@PlayerService
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(progressRunnable)
        if (this::exoPlayer.isInitialized) exoPlayer.release()
        if (this::mediaSession.isInitialized) mediaSession.release()
        equalizer?.release()
    }
}
