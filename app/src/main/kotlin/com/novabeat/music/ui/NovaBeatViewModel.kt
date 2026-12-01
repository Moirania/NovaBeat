package com.novabeat.music.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.novabeat.music.core.model.Destination
import com.novabeat.music.core.model.LibraryFilter
import com.novabeat.music.core.model.SampleData
import com.novabeat.music.core.model.ThemeMode
import com.novabeat.music.data.model.LyricResult
import com.novabeat.music.data.model.RepeatMode
import com.novabeat.music.data.model.Song
import com.novabeat.music.data.remote.BackupMusicApiService
import com.novabeat.music.data.repository.MusicRepository
import com.novabeat.music.data.repository.MusicSource
import com.novabeat.music.service.PlayerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 音乐 App 状态容器。
 * 播放由前台 PlayerService 承担；高频进度走独立 StateFlow，不并入主 UI 状态，
 * 避免每 500ms 让整棵树重组。
 */
class NovaBeatViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = MusicRepository(app)
    private val prefs = app.getSharedPreferences("novabeat_prefs", Context.MODE_PRIVATE)
    private var service: PlayerService? = null
    private var bound = false

    private val _progress = MutableStateFlow(0L to 0L)
    val progress: StateFlow<Pair<Long, Long>> = _progress.asStateFlow()

    // ---------- 导航与界面 ----------
    var destination by mutableStateOf(Destination.HOME)
        private set
    var showPlayer by mutableStateOf(false)
        private set
    var showSponsor by mutableStateOf(false)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var infoText by mutableStateOf<String?>(null)
        private set
    var themeMode by mutableStateOf(ThemeMode.DARK)
        private set
    var reduceMotionByUser by mutableStateOf(false)
        private set
    var gridView by mutableStateOf(true)
        private set
    var libraryFilter by mutableStateOf(LibraryFilter.ALL)
        private set
    var showLyrics by mutableStateOf(true)
        private set

    // ---------- 音源 ----------
    /** null 表示「全部」，并发搜索网易云 / B站 / 备用三源。 */
    var selectedSource by mutableStateOf<MusicSource?>(null)
        private set
    var neteaseCookie by mutableStateOf("")
        private set
    var biliCookie by mutableStateOf("")
        private set
    var backupBase by mutableStateOf(BackupMusicApiService.DEFAULT_BASE)
        private set
    var backupPlatform by mutableStateOf(BackupMusicApiService.Platform.QQ)
        private set

    // ---------- 内容 ----------
    var songs by mutableStateOf<List<Song>>(emptyList())
        private set
    var localSongs by mutableStateOf<List<Song>>(emptyList())
        private set
    var recentSongs by mutableStateOf<List<Song>>(emptyList())
        private set
    var downloadedSongs by mutableStateOf<List<Song>>(emptyList())
        private set
    var query by mutableStateOf("")
        private set
    var history by mutableStateOf<List<String>>(emptyList())
        private set
    var lyrics by mutableStateOf(LyricResult())
        private set

    // ---------- 播放镜像（低频） ----------
    var currentSong by mutableStateOf<Song?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var queue by mutableStateOf<List<Song>>(emptyList())
        private set
    var durationMs by mutableStateOf(0L)
        private set
    var previewPositionMs by mutableStateOf<Long?>(null)
        private set
    var speed by mutableStateOf(1.0f)
        private set
    var repeatMode by mutableStateOf(RepeatMode.OFF)
        private set
    var favoriteIds by mutableStateOf<Set<String>>(emptySet())
        private set

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = (binder as? PlayerService.PlayerBinder)?.getService()
            bound = true
            service?.let { s ->
                s.setPlaybackSpeed(speed)
                s.setRepeatMode(repeatMode)
                observeService(s)
            }
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            bound = false
            service = null
        }
    }

    init {
        themeMode = runCatching {
            ThemeMode.valueOf(prefs.getString("theme", ThemeMode.DARK.name) ?: ThemeMode.DARK.name)
        }.getOrDefault(ThemeMode.DARK)
        reduceMotionByUser = prefs.getBoolean("reduce_motion", false)
        neteaseCookie = prefs.getString("netease_cookie", "") ?: ""
        biliCookie = prefs.getString("bili_cookie", "") ?: ""
        backupBase = prefs.getString("backup_base", BackupMusicApiService.DEFAULT_BASE)
            ?: BackupMusicApiService.DEFAULT_BASE
        history = prefs.getStringSet("history", emptySet())?.toList().orEmpty()
        favoriteIds = prefs.getStringSet("favorites", emptySet()) ?: emptySet()

        val intent = Intent(app, PlayerService::class.java)
        app.startService(intent)
        app.bindService(intent, connection, Context.BIND_AUTO_CREATE)
    }

    private fun observeService(s: PlayerService) {
        viewModelScope.launch {
            s.playbackState.collect { st ->
                isPlaying = st.isPlaying
                currentSong = st.currentSong
                queue = st.queue
                durationMs = st.durationMs
                repeatMode = st.repeatMode
            }
        }
        viewModelScope.launch {
            s.progress.collect { _progress.value = it }
        }
        viewModelScope.launch {
            s.errors.collect { err ->
                if (!err.isNullOrBlank()) {
                    showInfo(err)
                    s.clearError()
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (bound) runCatching { getApplication<Application>().unbindService(connection) }
    }

    // ---------- 导航 ----------
    fun selectDestination(value: Destination) {
        destination = value
        showSponsor = false
    }
    fun openPlayer() { showPlayer = true }
    fun closePlayer() { showPlayer = false }
    fun openSponsor() { showSponsor = true }
    fun closeSponsor() { showSponsor = false }
    fun showInfo(text: String) { infoText = text }
    fun clearInfo() { infoText = null }

    // ---------- 设置 ----------
    fun updateThemeMode(value: ThemeMode) {
        themeMode = value
        prefs.edit().putString("theme", value.name).apply()
    }
    fun updateReduceMotionByUser(value: Boolean) {
        reduceMotionByUser = value
        prefs.edit().putBoolean("reduce_motion", value).apply()
    }
    fun toggleGridView() { gridView = !gridView }
    fun updateLibraryFilter(value: LibraryFilter) { libraryFilter = value }
    fun toggleLyrics() { showLyrics = !showLyrics }
    fun updateNeteaseCookie(value: String) {
        neteaseCookie = value.trim()
        prefs.edit().putString("netease_cookie", neteaseCookie).apply()
    }
    fun updateBiliCookie(value: String) {
        biliCookie = value.trim()
        prefs.edit().putString("bili_cookie", biliCookie).apply()
    }
    fun updateBackupBase(value: String) {
        backupBase = value.trim().ifBlank { BackupMusicApiService.DEFAULT_BASE }
        prefs.edit().putString("backup_base", backupBase).apply()
    }
    fun updateBackupPlatform(value: BackupMusicApiService.Platform) { backupPlatform = value }
    fun updateSelectedSource(value: MusicSource?) { selectedSource = value }

    // ---------- 搜索 ----------
    fun updateQuery(value: String) { query = value }

    fun addHistory(word: String) {
        val w = word.trim()
        if (w.isEmpty()) return
        val next = listOf(w) + (history - w).take(11)
        history = next
        prefs.edit().putStringSet("history", next.toSet()).apply()
    }
    fun removeHistory(word: String) {
        history = history - word
        prefs.edit().putStringSet("history", history.toSet()).apply()
    }
    fun clearHistory() {
        history = emptyList()
        prefs.edit().remove("history").apply()
    }

    fun search(keyword: String = query) {
        val k = keyword.trim()
        if (k.isEmpty()) return
        updateQuery(k)
        addHistory(k)
        viewModelScope.launch {
            isLoading = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val src = selectedSource
                    if (src == null) {
                        val n = async { repo.search(MusicSource.NETEASE, k, neteaseCookie, biliCookie, backupPlatform, backupBase) }
                        val b = async { repo.search(MusicSource.BILIBILI, k, neteaseCookie, biliCookie, backupPlatform, backupBase) }
                        val q = async { repo.search(MusicSource.BACKUP, k, neteaseCookie, biliCookie, backupPlatform, backupBase) }
                        (n.await() + b.await() + q.await()).distinctBy { it.id }
                    } else {
                        repo.search(src, k, neteaseCookie, biliCookie, backupPlatform, backupBase)
                    }
                }.getOrElse { emptyList() }
            }
            songs = result
            if (result.isEmpty()) {
                showInfo("没有搜到歌曲，检查网络、换个关键词或切换音源试试")
            }
            isLoading = false
        }
    }

    /** 本地音乐扫描，需要 READ_MEDIA_AUDIO 权限。 */
    fun loadLocal() {
        viewModelScope.launch {
            isLoading = true
            val list = withContext(Dispatchers.IO) {
                runCatching {
                    var out: List<Song> = emptyList()
                    repo.scanLocalMusic().collect { out = it }
                    out
                }.getOrElse { emptyList() }
            }
            localSongs = list
            if (songs.isEmpty() && destination == Destination.HOME) songs = list
            if (list.isEmpty()) showInfo("没有扫描到本地音频，确认已授权且设备里有音乐文件")
            isLoading = false
        }
    }

    // ---------- 播放 ----------
    fun play(song: Song, playlist: List<Song> = songs.ifEmpty { localSongs }) {
        viewModelScope.launch {
            isLoading = true
            val resolved = withContext(Dispatchers.IO) {
                runCatching {
                    repo.resolveUrls(song, neteaseCookie, biliCookie, backupBase)
                }.getOrElse { emptyList() }
            }
            val urls = if (resolved.isNotEmpty()) resolved else {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val (u, _) = repo.fallbackPlay(song.title, backupBase)
                        if (u.isBlank()) emptyList() else listOf(u)
                    }.getOrElse { emptyList() }
                }
            }
            val first = urls.firstOrNull()
            if (first.isNullOrBlank()) {
                showInfo("这首暂时取不到播放链接。版权受限或接口不可用时，可切换音源或填写 Cookie 试试")
                isLoading = false
                return@launch
            }
            val list = if (playlist.isEmpty()) listOf(song) else playlist
            service?.setQueue(list, list.indexOfFirst { it.id == song.id }.coerceAtLeast(0))
            service?.playSong(song.copy(url = first), urls.drop(1))
            addRecent(song)
            loadLyrics(song)
            isLoading = false
        }
    }

    fun togglePlay() { service?.togglePlayPause() }
    fun playNext() { service?.playNext() }
    fun playPrev() { service?.playPrev() }
    fun onPreviewPosition(value: Float) { previewPositionMs = value.toLong() }
    fun commitSeek() {
        previewPositionMs?.let { service?.seekTo(it) }
        previewPositionMs = null
    }
    fun skipBy(deltaMs: Long) {
        val base = previewPositionMs ?: _progress.value.first
        service?.seekTo((base + deltaMs).coerceAtLeast(0))
        previewPositionMs = null
    }
    fun updateSpeed(value: Float) {
        speed = value
        service?.setPlaybackSpeed(value)
    }
    fun updateRepeatMode(value: RepeatMode) {
        repeatMode = value
        service?.setRepeatMode(value)
    }
    fun toggleFavorite(songId: String) {
        favoriteIds = if (songId in favoriteIds) favoriteIds - songId else favoriteIds + songId
        prefs.edit().putStringSet("favorites", favoriteIds).apply()
    }

    private fun loadLyrics(song: Song) {
        viewModelScope.launch {
            lyrics = withContext(Dispatchers.IO) {
                runCatching {
                    repo.fetchLyricForSong(song, neteaseCookie, backupBase, true)
                }.getOrElse { LyricResult() }
            }
        }
    }

    private fun addRecent(song: Song) {
        recentSongs = listOf(song) + recentSongs.filter { it.id != song.id }.take(29)
    }

    val categories get() = SampleData.categories
}
