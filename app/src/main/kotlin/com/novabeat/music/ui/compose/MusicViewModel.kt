package com.novabeat.music.ui.compose

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.novabeat.music.data.model.LyricResult
import com.novabeat.music.data.model.PlaybackState
import com.novabeat.music.data.model.RepeatMode
import com.novabeat.music.data.model.Song
import com.novabeat.music.data.remote.BackupMusicApiService
import com.novabeat.music.download.DownloadLocation
import com.novabeat.music.download.DownloadManager
import com.novabeat.music.data.repository.MusicRepository
import com.novabeat.music.data.repository.MusicSource
import com.novabeat.music.service.PlayerService
import com.novabeat.music.ui.compose.theme.ColorPreset
import com.novabeat.music.ui.compose.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class Tab(val label: String) { HOME("首页"), SEARCH("搜索"), LIBRARY("音乐库"), PROFILE("我的") }

data class UiState(
    val tab: Tab = Tab.HOME,
    val source: MusicSource = MusicSource.NETEASE,
    val query: String = "",
    val results: List<Song> = emptyList(),
    val localSongs: List<Song> = emptyList(),
    val favorites: Set<String> = emptySet(),
    val isLoading: Boolean = false,
    val isResolving: Boolean = false,
    val message: String? = null,
    val showPlayer: Boolean = false,
    val showLyrics: Boolean = false,
    val neteaseCookie: String = "",
    val biliCookie: String = "",
    val searchHistory: List<String> = emptyList(),
    val recentSongs: List<Song> = emptyList(),
    val playQueue: List<Song> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorPreset: ColorPreset = ColorPreset.DYNAMIC,
    val pureBlack: Boolean = false,
    val dynamicColor: Boolean = true,
    val customSeedHex: String = "#006C4C",
    val backupPlatform: BackupMusicApiService.Platform = BackupMusicApiService.Platform.QQ,
    val backupBase: String = BackupMusicApiService.DEFAULT_BASE,
    val autoFallback: Boolean = true,
    val autoMatchLyrics: Boolean = true,
    val reduceMotion: Boolean = false,
    val downloadedSongs: List<Song> = emptyList(),
    val progressStyle: ProgressStyle = ProgressStyle.LINEAR,
    val progressAnimation: ProgressAnimation = ProgressAnimation.FLOW,
    val lyricAnimation: LyricAnimation = LyricAnimation.FADE,
    val playbackSpeed: Float = 1.0f,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffle: Boolean = false
)

class MusicViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = MusicRepository(app)
    private val downloadManager = DownloadManager(app)
    private val prefs = app.getSharedPreferences("novabeat", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val songListType = object : TypeToken<List<Song>>() {}.type

    private val _service = MutableStateFlow<PlayerService?>(null)
    private var bound = false
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val service = (binder as PlayerService.PlayerBinder).getService()
            service.onRequestPlayIndex = { index ->
                playback.value.queue.getOrNull(index)?.let { play(it) }
            }
            // 恢复用户上次的播放偏好
            val s = _ui.value
            service.setPlaybackSpeed(s.playbackSpeed)
            service.setRepeatMode(s.repeatMode)
            service.setShuffle(s.shuffle)
            _service.value = service
        }
        override fun onServiceDisconnected(name: ComponentName?) { _service.value = null }
    }

    private fun loadSongs(key: String): List<Song> = runCatching {
        gson.fromJson<List<Song>>(prefs.getString(key, "") ?: "", songListType) ?: emptyList()
    }.getOrDefault(emptyList())

    private fun saveSongs(key: String, list: List<Song>) {
        prefs.edit().putString(key, gson.toJson(list)).apply()
    }

    private val _ui = MutableStateFlow(
        UiState(
            neteaseCookie = prefs.getString("netease_cookie", "") ?: "",
            biliCookie = prefs.getString("bili_cookie", "") ?: "",
            favorites = prefs.getStringSet("favorites", emptySet()) ?: emptySet(),
            searchHistory = prefs.getString("search_history", "")?.split("\u0001")
                ?.filter { it.isNotBlank() } ?: emptyList(),
            recentSongs = loadSongs("recent_songs"),
            playQueue = loadSongs("play_queue"),
            themeMode = runCatching { ThemeMode.valueOf(prefs.getString("theme_mode", "SYSTEM") ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            colorPreset = runCatching { ColorPreset.valueOf(prefs.getString("color_preset", "DYNAMIC") ?: "DYNAMIC") }.getOrDefault(ColorPreset.DYNAMIC),
            pureBlack = prefs.getBoolean("pure_black", false),
            dynamicColor = prefs.getBoolean("dynamic_color", true),
            customSeedHex = prefs.getString("custom_seed", "#006C4C") ?: "#006C4C",
            backupPlatform = runCatching { BackupMusicApiService.Platform.valueOf(prefs.getString("backup_platform", "QQ") ?: "QQ") }.getOrDefault(BackupMusicApiService.Platform.QQ),
            backupBase = prefs.getString("backup_base", BackupMusicApiService.DEFAULT_BASE)
                ?: BackupMusicApiService.DEFAULT_BASE,
            autoFallback = prefs.getBoolean("auto_fallback", true),
            autoMatchLyrics = prefs.getBoolean("auto_match_lyrics", true),
            reduceMotion = runCatching {
                android.provider.Settings.Global.getFloat(
                    app.contentResolver,
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f
                ) < 0.5f
            }.getOrDefault(false),
            progressStyle = runCatching { ProgressStyle.valueOf(prefs.getString("progress_style", "LINEAR") ?: "LINEAR") }.getOrDefault(ProgressStyle.LINEAR),
            progressAnimation = runCatching { ProgressAnimation.valueOf(prefs.getString("progress_animation", "FLOW") ?: "FLOW") }.getOrDefault(ProgressAnimation.FLOW),
            lyricAnimation = runCatching { LyricAnimation.valueOf(prefs.getString("lyric_animation", "FADE") ?: "FADE") }.getOrDefault(LyricAnimation.FADE),
            playbackSpeed = prefs.getFloat("playback_speed", 1.0f),
            repeatMode = runCatching { RepeatMode.valueOf(prefs.getString("repeat_mode", "OFF") ?: "OFF") }.getOrDefault(RepeatMode.OFF),
            shuffle = prefs.getBoolean("shuffle", false)
        )
    )
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    val playback: StateFlow<PlaybackState> = _service
        .flatMapLatest { it?.playbackState ?: flowOf(PlaybackState()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlaybackState())

    /** 高频进度独立流：只有进度条与歌词订阅，避免每 500ms 重组整棵 UI 树 */
    val progress: StateFlow<Pair<Long, Long>> = _service
        .flatMapLatest { it?.progress ?: flowOf(0L to 0L) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L to 0L)

    val downloads = downloadManager.records
    val downloadProgress = downloadManager.progress
    val downloadLocation = downloadManager.location

    val playerError: StateFlow<String?> = _service
        .flatMapLatest { it?.errors ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _lyric = MutableStateFlow(LyricResult())
    val lyric: StateFlow<LyricResult> = _lyric.asStateFlow()
    private var lyricJob: Job? = null

    init {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, PlayerService::class.java)
        ContextCompat.startForegroundService(ctx, intent)
        bound = ctx.bindService(intent, connection, Context.BIND_AUTO_CREATE)
        refreshLocal()
        viewModelScope.launch {
            downloadManager.records.collect { recs ->
                _ui.update { it.copy(downloadedSongs = recs.map { r -> r.toSong() }) }
            }
        }
    }

    override fun onCleared() {
        if (bound) {
            runCatching { getApplication<Application>().unbindService(connection) }
            bound = false
        }
        super.onCleared()
    }

    // ---------- 基础 UI 动作 ----------
    fun setTab(tab: Tab) = _ui.update { it.copy(tab = tab) }
    fun setSource(source: MusicSource) = _ui.update { it.copy(source = source, results = emptyList()) }
    fun setQuery(q: String) = _ui.update { it.copy(query = q) }
    fun setShowPlayer(show: Boolean) = _ui.update { it.copy(showPlayer = show) }
    fun setShowLyrics(show: Boolean) = _ui.update { it.copy(showLyrics = show) }
    fun clearMessage() = _ui.update { it.copy(message = null) }
    fun clearPlayerError() { _service.value?.clearError() }

    fun quickSearch(keyword: String, source: MusicSource) {
        _ui.update { it.copy(source = source, query = keyword, tab = Tab.SEARCH, results = emptyList()) }
        search()
    }

    // ---------- 主题偏好 ----------
    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString("theme_mode", mode.name).apply()
        _ui.update { it.copy(themeMode = mode) }
    }
    fun setColorPreset(preset: ColorPreset) {
        prefs.edit().putString("color_preset", preset.name).apply()
        _ui.update { it.copy(colorPreset = preset) }
    }
    fun setPureBlack(v: Boolean) {
        prefs.edit().putBoolean("pure_black", v).apply()
        _ui.update { it.copy(pureBlack = v) }
    }
    fun setDynamicColor(v: Boolean) {
        prefs.edit().putBoolean("dynamic_color", v).apply()
        _ui.update { it.copy(dynamicColor = v) }
    }
    fun setCustomSeed(hex: String) {
        val normalized = if (hex.matches(Regex("#[0-9a-fA-F]{6}"))) hex else return
        prefs.edit().putString("custom_seed", normalized).apply()
        _ui.update { it.copy(customSeedHex = normalized, colorPreset = ColorPreset.CUSTOM) }
        prefs.edit().putString("color_preset", "CUSTOM").apply()
    }

    // ---------- 播放偏好 ----------
    fun setProgressStyle(s: ProgressStyle) {
        prefs.edit().putString("progress_style", s.name).apply()
        _ui.update { it.copy(progressStyle = s) }
    }
    fun setProgressAnimation(a: ProgressAnimation) {
        prefs.edit().putString("progress_animation", a.name).apply()
        _ui.update { it.copy(progressAnimation = a) }
    }
    fun setLyricAnimation(a: LyricAnimation) {
        prefs.edit().putString("lyric_animation", a.name).apply()
        _ui.update { it.copy(lyricAnimation = a) }
    }
    fun setPlaybackSpeed(speed: Float) {
        prefs.edit().putFloat("playback_speed", speed).apply()
        _service.value?.setPlaybackSpeed(speed)
        _ui.update { it.copy(playbackSpeed = speed) }
    }
    fun setRepeatMode(mode: RepeatMode) {
        prefs.edit().putString("repeat_mode", mode.name).apply()
        _service.value?.setRepeatMode(mode)
        _ui.update { it.copy(repeatMode = mode) }
    }
    fun toggleShuffle() {
        val v = !_ui.value.shuffle
        prefs.edit().putBoolean("shuffle", v).apply()
        _service.value?.setShuffle(v)
        _ui.update { it.copy(shuffle = v) }
    }

    // ---------- 备用音源设置 ----------
    fun setBackupPlatform(p: BackupMusicApiService.Platform) {
        prefs.edit().putString("backup_platform", p.name).apply()
        _ui.update { it.copy(backupPlatform = p, results = emptyList()) }
    }
    fun setBackupBase(base: String) {
        val b = base.trim().ifBlank { BackupMusicApiService.DEFAULT_BASE }
        prefs.edit().putString("backup_base", b).apply()
        _ui.update { it.copy(backupBase = b) }
    }
    fun setAutoMatchLyrics(v: Boolean) {
        prefs.edit().putBoolean("auto_match_lyrics", v).apply()
        _ui.update { it.copy(autoMatchLyrics = v) }
    }
    fun setDownloadLocation(loc: DownloadLocation) {
        downloadManager.setLocation(loc)
        _ui.update { it.copy(message = "已切换为「${loc.label}」，仅对之后的下载生效") }
    }

    // ---------- 下载 ----------
    fun download(song: Song) {
        if (song.source == "downloaded") {
            _ui.update { it.copy(message = "这首歌已经在本地了") }
            return
        }
        viewModelScope.launch {
            val s = _ui.value
            val urls = runCatching {
                repo.resolveUrls(song, s.neteaseCookie, s.biliCookie, s.backupBase)
            }.getOrDefault(emptyList())
            val url = urls.firstOrNull { it.startsWith("http") }
            if (url.isNullOrBlank()) {
                _ui.update { it.copy(message = "这首歌暂时没有可下载的直链，可先播放或换一个音源") }
                return@launch
            }
            downloadManager.enqueue(song, url, downloadManager.location.value)
            _ui.update { it.copy(message = "已加入下载队列") }
        }
    }
    /** 已下载歌曲的 id 带 download_ 前缀，统一还原成下载记录的原始 id */
    private fun rawDownloadId(songId: String) = songId.removePrefix("download_")
    fun cancelDownload(songId: String) = downloadManager.cancel(rawDownloadId(songId))
    fun deleteDownload(songId: String) {
        downloadManager.recordFor(rawDownloadId(songId))?.let { downloadManager.delete(it) }
        _ui.update { it.copy(message = "已删除下载文件") }
    }

    fun setAutoFallback(v: Boolean) {
        prefs.edit().putBoolean("auto_fallback", v).apply()
        _ui.update { it.copy(autoFallback = v) }
    }

    // ---------- 搜索历史 ----------
    private fun pushHistory(keyword: String) {
        val next = (listOf(keyword) + _ui.value.searchHistory).distinct().take(12)
        prefs.edit().putString("search_history", next.joinToString("\u0001")).apply()
        _ui.update { it.copy(searchHistory = next) }
    }
    fun removeHistory(keyword: String) {
        val next = _ui.value.searchHistory.filterNot { it == keyword }
        prefs.edit().putString("search_history", next.joinToString("\u0001")).apply()
        _ui.update { it.copy(searchHistory = next) }
    }
    fun clearHistory() {
        prefs.edit().remove("search_history").apply()
        _ui.update { it.copy(searchHistory = emptyList()) }
    }
    fun useHistory(keyword: String) {
        _ui.update { it.copy(query = keyword) }
        search()
    }

    // ---------- 播放记录 / 队列（ViewModel 独立维护并持久化，不再依赖 Service 内部队列） ----------
    fun clearRecent() {
        saveSongs("recent_songs", emptyList())
        _ui.update { it.copy(recentSongs = emptyList()) }
    }
    fun clearQueue() {
        saveSongs("play_queue", emptyList())
        _ui.update { it.copy(playQueue = emptyList(), message = "播放队列已清空") }
    }
    fun addToQueue(song: Song) {
        if (_ui.value.playQueue.any { it.id == song.id }) {
            _ui.update { it.copy(message = "这首歌已在播放队列中") }
            return
        }
        val next = (_ui.value.playQueue + song).take(100)
        saveSongs("play_queue", next)
        _ui.update { it.copy(playQueue = next, message = "已加入播放队列") }
    }

    fun removeFromQueue(songId: String) {
        val next = _ui.value.playQueue.filterNot { it.id == songId }
        saveSongs("play_queue", next)
        _ui.update { it.copy(playQueue = next) }
    }

    private fun recordPlay(song: Song) {
        val recent = (listOf(song) + _ui.value.recentSongs).distinctBy { it.id }.take(30)
        val queue = (listOf(song) + _ui.value.playQueue).distinctBy { it.id }.take(100)
        saveSongs("recent_songs", recent)
        saveSongs("play_queue", queue)
        _ui.update { it.copy(recentSongs = recent, playQueue = queue) }
    }

    // ---------- 搜索 ----------
    fun search() {
        val q = _ui.value.query.trim()
        if (q.isBlank()) { _ui.update { it.copy(message = "请输入关键词") }; return }
        pushHistory(q)
        viewModelScope.launch {
            val s = _ui.value
            _ui.update { it.copy(isLoading = true, results = emptyList(), message = null) }
            val found = runCatching {
                repo.search(
                    s.source, q, s.neteaseCookie, s.biliCookie,
                    s.backupPlatform, s.backupBase
                )
            }.getOrElse { emptyList() }
            _ui.update {
                it.copy(
                    isLoading = false,
                    results = found,
                    message = if (found.isEmpty()) "没有找到结果，换个关键词或切换音源试试" else null
                )
            }
        }
    }

    fun refreshLocal() {
        viewModelScope.launch {
            runCatching {
                repo.scanLocalMusic().collect { list ->
                    _ui.update { it.copy(localSongs = list) }
                }
            }.onFailure {
                _ui.update { it.copy(message = "扫描本地音乐失败：${it.message}") }
            }
        }
    }

    // ---------- 播放 ----------
    fun play(song: Song) {
        viewModelScope.launch {
            val service = _service.value
            if (service == null) {
                _ui.update { it.copy(message = "播放器正在初始化，请稍候再点一次") }
                return@launch
            }
            val s = _ui.value
            _ui.update { it.copy(isResolving = true, message = "正在获取播放链接…") }

            var urls = runCatching {
                repo.resolveUrls(song, s.neteaseCookie, s.biliCookie, s.backupBase)
            }.getOrElse { emptyList() }

            var usedFallback = false
            if (urls.isEmpty() && s.autoFallback && song.source != "backup") {
                val (u, coverFromBackup) = repo.fallbackPlay(song.title, s.backupBase)
                if (u.isNotBlank()) {
                    urls = listOf(u)
                    usedFallback = true
                }
            }

            if (urls.isEmpty()) {
                _ui.update {
                    it.copy(
                        isResolving = false,
                        message = "主音源没有可用链接，备用音源也没找到。可在「我的」里更换备用音源平台或 API 地址"
                    )
                }
                return@launch
            }

            val resolved = song.copy(url = urls.first())
            service.playSong(resolved, urls.drop(1))
            recordPlay(resolved)
            _ui.update {
                it.copy(
                    isResolving = false, showPlayer = true,
                    message = if (usedFallback) "主音源不可用，已自动切换到备用音源" else null
                )
            }
            fetchLyrics(resolved)

            // 封面不阻塞播放：拿到后回写当前歌曲元数据
            if (resolved.coverUrl.isBlank()) {
                launch {
                    val pic = runCatching {
                        repo.enrichCover(resolved, s.neteaseCookie, s.backupBase)
                    }.getOrDefault("")
                    if (pic.isNotBlank()) {
                        val withCover = resolved.copy(coverUrl = pic)
                        service.updateCurrentSongMeta(withCover)
                        val recent = _ui.value.recentSongs.map { if (it.id == withCover.id) withCover else it }
                        val queue = _ui.value.playQueue.map { if (it.id == withCover.id) withCover else it }
                        saveSongs("recent_songs", recent)
                        saveSongs("play_queue", queue)
                        _ui.update { it.copy(recentSongs = recent, playQueue = queue) }
                    }
                }
            }
        }
    }

    private fun fetchLyrics(song: Song) {
        // 取消上一首仍在跑的匹配请求，否则慢请求回来会覆盖当前歌曲的歌词，
        // 这是「切歌后歌词还停在上一首」的竞态根因。
        lyricJob?.cancel()
        _lyric.value = LyricResult()
        lyricJob = viewModelScope.launch {
            val s = _ui.value
            val result = runCatching {
                repo.fetchLyricForSong(
                    song, s.neteaseCookie, s.backupBase,
                    allowApproximateMatch = s.autoMatchLyrics
                )
            }.getOrDefault(LyricResult())
            if (isActive) _lyric.value = result
        }
    }

    fun toggle() { _service.value?.togglePlayPause() }

    fun next() {
        val q = _ui.value.playQueue
        if (q.isEmpty()) { _service.value?.playNext(); return }
        val idx = q.indexOfFirst { it.id == playback.value.currentSong?.id }
        val target = q.getOrNull((idx + 1) % q.size) ?: return
        play(target)
    }

    fun prev() {
        val q = _ui.value.playQueue
        if (q.isEmpty()) { _service.value?.playPrev(); return }
        val idx = q.indexOfFirst { it.id == playback.value.currentSong?.id }
        val i = if (idx - 1 < 0) q.size - 1 else idx - 1
        q.getOrNull(i)?.let { play(it) }
    }

    fun seek(ms: Long) { _service.value?.seekTo(ms) }

    fun toggleFavorite(songId: String) {
        val next = _ui.value.favorites.toMutableSet()
        if (!next.add(songId)) next.remove(songId)
        prefs.edit().putStringSet("favorites", next).apply()
        _ui.update { it.copy(favorites = next) }
    }

    fun saveCredentials(netease: String, bili: String) {
        prefs.edit()
            .putString("netease_cookie", netease.trim())
            .putString("bili_cookie", bili.trim())
            .apply()
        _ui.update {
            it.copy(neteaseCookie = netease.trim(), biliCookie = bili.trim(),
                message = "已保存到本机，下次请求立即生效")
        }
    }
}
