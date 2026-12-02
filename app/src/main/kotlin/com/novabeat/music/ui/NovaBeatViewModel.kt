package com.novabeat.music.ui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.novabeat.music.core.model.Destination
import com.novabeat.music.core.model.Episode
import com.novabeat.music.core.model.LibraryTab
import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.Playlist
import com.novabeat.music.core.model.Podcast
import com.novabeat.music.core.model.RepeatMode
import com.novabeat.music.core.model.SampleData
import com.novabeat.music.core.model.SearchTarget
import com.novabeat.music.core.model.ThemeMode
import com.novabeat.music.core.model.Track
import com.novabeat.music.data.settings.UserSettings
import com.novabeat.music.di.AppGraph
import com.novabeat.music.service.PlayItem
import com.novabeat.music.service.PlaybackService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlin.random.Random
import kotlinx.coroutines.launch

class NovaBeatViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = AppGraph.get(app)
    private val music = graph.music
    private val podcastRepo = graph.podcast
    private val library = graph.library
    private val settingsStore = graph.settings

    private var service: PlaybackService? = null
    private var bound = false

    private val _settings = MutableStateFlow(UserSettings())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()
    private val _progress = MutableStateFlow(0L to 0L)
    val progress: StateFlow<Pair<Long, Long>> = _progress.asStateFlow()

    // 导航与浮层
    var destination by mutableStateOf(Destination.HOME); private set
    var showMusicPlayer by mutableStateOf(false); private set
    var showPodcastPlayer by mutableStateOf(false); private set
    var showSearch by mutableStateOf(false); private set
    var showQueue by mutableStateOf(false); private set
    var showSponsor by mutableStateOf(false); private set
    var detailPodcast by mutableStateOf<Podcast?>(null); private set
    var snack by mutableStateOf<String?>(null); private set
    var loading by mutableStateOf(false); private set
    var libraryTab by mutableStateOf(LibraryTab.LIKED); private set
    var searchTarget by mutableStateOf(SearchTarget.ALL); private set
    var selectedSource by mutableStateOf<MusicSource?>(null); private set
    var query by mutableStateOf(""); private set
    var showAddFeed by mutableStateOf(false); private set

    // 内容
    var searchResults by mutableStateOf<List<Track>>(emptyList()); private set
    var localTracks by mutableStateOf<List<Track>>(emptyList()); private set
    var favorites by mutableStateOf<List<Track>>(emptyList()); private set
    var playlists by mutableStateOf<List<Playlist>>(emptyList()); private set
    var subscriptions by mutableStateOf<List<Podcast>>(emptyList()); private set
    var episodes by mutableStateOf<List<Episode>>(emptyList()); private set
    var downloads by mutableStateOf<List<Episode>>(emptyList()); private set
    var recent by mutableStateOf<List<Track>>(emptyList()); private set
    var history by mutableStateOf<List<Episode>>(emptyList()); private set
    var searchHistory by mutableStateOf<List<String>>(emptyList()); private set
    var downloadProgress by mutableStateOf<Float?>(null); private set

    // 播放
    var queue by mutableStateOf<List<Track>>(emptyList()); private set
    var queueIndex by mutableStateOf(-1); private set
    var episodeQueue by mutableStateOf<List<Episode>>(emptyList()); private set
    var episodeIndex by mutableStateOf(-1); private set
    var currentTrack by mutableStateOf<Track?>(null); private set
    var currentEpisode by mutableStateOf<Episode?>(null); private set
    var lyrics by mutableStateOf(""); private set
    var isPlaying by mutableStateOf(false); private set
    var durationMs by mutableStateOf(0L); private set
    var speed by mutableStateOf(1.0f); private set
    var repeat by mutableStateOf(RepeatMode.OFF); private set
    var shuffle by mutableStateOf(false); private set
    var sleepMinutes by mutableStateOf(0); private set

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = (binder as? PlaybackService.LocalBinder)?.service()
            bound = true
            service?.let { s ->
                s.onNext = { next() }
                s.onPrev = { prev() }
                s.onEnded = { onEnded() }
                s.setSpeed(speed); s.setRepeat(repeat); s.setShuffle(shuffle)
                viewModelScope.launch { s.state.collect { st -> isPlaying = st.playing; durationMs = st.durationMs } }
                viewModelScope.launch { s.progress.collect { _progress.value = it } }
                viewModelScope.launch { s.errors.collect { e -> if (!e.isNullOrBlank()) { snack = e; s.clearError() } } }
            }
        }
        override fun onServiceDisconnected(name: ComponentName?) { bound = false; service = null }
    }

    init {
        viewModelScope.launch { settingsStore.settings.collect { _settings.value = it; speed = it.speed } }
        viewModelScope.launch { refreshLibrary() }
        val intent = Intent(app, PlaybackService::class.java)
        app.startService(intent)
        app.bindService(intent, connection, android.content.Context.BIND_AUTO_CREATE)
    }

    private suspend fun refreshLibrary() {
        favorites = library.favorites(); playlists = library.playlists()
        subscriptions = library.subscriptions(); downloads = library.downloads()
        recent = library.recent(); history = library.history(); searchHistory = library.searchHistory()
    }

    override fun onCleared() {
        if (bound) runCatching { getApplication<Application>().unbindService(connection) }
        super.onCleared()
    }

    // ---- 导航 ----
    fun select(d: Destination) { destination = d; detailPodcast = null }
    fun openMusicPlayer() { showMusicPlayer = true }
    fun closeMusicPlayer() { showMusicPlayer = false }
    fun openPodcastPlayer() { showPodcastPlayer = true }
    fun closePodcastPlayer() { showPodcastPlayer = false }
    fun openSearch() { showSearch = true }
    fun closeSearch() { showSearch = false }
    fun toggleQueue() { showQueue = !showQueue }
    fun closeQueue() { showQueue = false }
    fun openSponsor() { showSponsor = true }
    fun closeSponsor() { showSponsor = false }
    fun openDetail(p: Podcast) { detailPodcast = p; episodes = emptyList(); loadEpisodes(p) }
    fun closeDetail() { detailPodcast = null }
    fun openAddFeed() { showAddFeed = true }
    fun closeAddFeed() { showAddFeed = false }
    fun chooseLibraryTab(t: LibraryTab) { libraryTab = t }
    fun chooseSearchTarget(t: SearchTarget) { searchTarget = t; if (query.isNotBlank()) search(query) }
    fun setSource(s: MusicSource?) { selectedSource = s }
    fun updateQuery(q: String) { query = q }
    fun notify(text: String) { snack = text }
    fun clearSnack() { snack = null }

    // ---- 设置 ----
    fun setTheme(v: ThemeMode) = viewModelScope.launch { settingsStore.setTheme(v) }
    fun setDynamic(v: Boolean) = viewModelScope.launch { settingsStore.setDynamic(v) }
    fun setReduceMotion(v: Boolean) = viewModelScope.launch { settingsStore.setReduceMotion(v) }
    fun setNeteaseCookie(v: String) = viewModelScope.launch { settingsStore.setNeteaseCookie(v) }
    fun setBiliCookie(v: String) = viewModelScope.launch { settingsStore.setBiliCookie(v) }
    fun setBackupBase(v: String) = viewModelScope.launch { settingsStore.setBackupBase(v) }

    // ---- 搜索 ----
    fun search(keyword: String = query) {
        val k = keyword.trim(); if (k.isEmpty()) return
        query = k
        viewModelScope.launch {
            loading = true
            library.addSearch(k); searchHistory = library.searchHistory()
            val s = settingsStore.settings.first()
            val results = when (searchTarget) {
                SearchTarget.PODCAST, SearchTarget.HOST -> emptyList()
                else -> music.search(selectedSource, k, s)
            }
            searchResults = results
            if (results.isEmpty()) snack = "没有搜到内容，检查网络、换个关键词或切换音源"
            loading = false
        }
    }
    fun clearSearchHistory() = viewModelScope.launch { library.clearSearch(); searchHistory = emptyList() }

    // ---- 本地音乐 ----
    fun scanLocal() = viewModelScope.launch {
        loading = true
        localTracks = music.scanLocal()
        if (localTracks.isEmpty()) snack = "没有扫描到本地音频，确认已授权且设备里有音乐文件"
        loading = false
    }

    // ---- 音乐播放 ----
    fun playTrack(track: Track, list: List<Track> = searchResults.ifEmpty { localTracks }) {
        if (track.sample) { snack = "这是示例条目，没有真实音频；去搜索在线音源或扫描本地音乐"; return }
        viewModelScope.launch {
            loading = true
            queue = list.ifEmpty { listOf(track) }
            queueIndex = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            currentEpisode = null
            val s = settingsStore.settings.first()
            var urls = music.resolveUrls(track, s)
            if (urls.isEmpty()) urls = music.fallback(track.title, s)
            if (urls.isEmpty()) {
                snack = "取不到播放链接。版权受限或接口不可用时，切换音源或填写 Cookie 试试"
                loading = false; return@launch
            }
            currentTrack = track.copy(url = urls.first())
            service?.play(
                PlayItem(track.id, track.title, track.artist, track.coverUrl, track.durationMs, false),
                urls,
            )
            library.addRecent(track); recent = library.recent()
            lyrics = music.lyric(track, s)
            loading = false
        }
    }

    fun playEpisode(episode: Episode, list: List<Episode> = episodes) {
        if (episode.sample || episode.audioUrl.isBlank()) { snack = "这是示例单集，添加 RSS 订阅后可播放"; return }
        viewModelScope.launch {
            episodeQueue = list.ifEmpty { listOf(episode) }
            episodeIndex = episodeQueue.indexOfFirst { it.id == episode.id }.coerceAtLeast(0)
            currentTrack = null
            val start = library.progress(episode.id)
            val url = if (podcastRepo.isDownloaded(episode)) podcastRepo.downloadedPath(episode) else episode.audioUrl
            currentEpisode = episode
            service?.play(
                PlayItem(episode.id, episode.title, episode.author, episode.coverUrl, episode.durationMs, true, start),
                listOf(url),
            )
            library.addHistory(episode); history = library.history()
        }
    }

    fun togglePlay() { service?.togglePlayPause() }
    fun next() {
        if (currentEpisode != null && episodeQueue.isNotEmpty()) {
            val i = (episodeIndex + 1) % episodeQueue.size; episodeIndex = i; playEpisode(episodeQueue[i], episodeQueue)
        } else if (queue.isNotEmpty()) {
            val i = if (shuffle) Random.nextInt(queue.size) else (queueIndex + 1) % queue.size
            queueIndex = i; playTrack(queue[i], queue)
        }
    }
    fun prev() {
        if (currentEpisode != null && episodeQueue.isNotEmpty()) {
            val i = (episodeIndex - 1 + episodeQueue.size) % episodeQueue.size; episodeIndex = i; playEpisode(episodeQueue[i], episodeQueue)
        } else if (queue.isNotEmpty()) {
            val i = (queueIndex - 1 + queue.size) % queue.size; queueIndex = i; playTrack(queue[i], queue)
        }
    }
    private fun onEnded() {
        when (repeat) {
            RepeatMode.ONE -> { service?.seekTo(0); service?.togglePlayPause() }
            RepeatMode.OFF -> if ((currentEpisode?.let { episodeIndex } ?: queueIndex) < ((currentEpisode?.let { episodeQueue.size } ?: queue.size) - 1)) next()
            RepeatMode.ALL -> next()
        }
    }
    fun seekTo(ms: Long) { service?.seekTo(ms) }
    fun skipBy(delta: Long) { service?.skipBy(delta) }
    fun changeSpeed(v: Float) { speed = v; service?.setSpeed(v); viewModelScope.launch { settingsStore.setSpeed(v) } }
    fun changeRepeat(v: RepeatMode) { repeat = v; service?.setRepeat(v) }
    fun toggleShuffle() { shuffle = !shuffle; service?.setShuffle(shuffle) }
    fun setSleep(minutes: Int) { sleepMinutes = minutes; service?.setSleep(minutes); viewModelScope.launch { settingsStore.setSleep(minutes) } }

    // ---- 收藏 / 歌单 ----
    fun toggleFavorite(track: Track) = viewModelScope.launch {
        if (favorites.any { it.id == track.id }) library.removeFavorite(track.id) else library.addFavorite(track)
        favorites = library.favorites()
    }
    fun createPlaylist(name: String) = viewModelScope.launch {
        library.savePlaylist(Playlist("pl_${System.currentTimeMillis()}", name, trackIds = emptyList()))
        playlists = library.playlists(); snack = "歌单已创建"
    }
    fun removePlaylist(id: String) = viewModelScope.launch { library.removePlaylist(id); playlists = library.playlists() }

    // ---- 播客 ----
    fun loadEpisodes(p: Podcast) = viewModelScope.launch {
        loading = true
        episodes = if (p.sample) SampleData.sampleEpisodes.filter { it.podcastId == p.id } else podcastRepo.episodes(p)
        loading = false
    }
    fun addFeed(url: String) = viewModelScope.launch {
        val u = url.trim()
        loading = true
        val result = podcastRepo.validateFeed(u)
        result.fold(
            onSuccess = { p ->
                library.subscribe(p); subscriptions = library.subscriptions()
                showAddFeed = false; snack = "已订阅：${p.title}"
            },
            onFailure = { snack = "订阅失败：地址无法解析，或不是有效的 RSS / Atom 源" }
        )
        loading = false
    }
    fun toggleSubscribe(p: Podcast) = viewModelScope.launch {
        if (subscriptions.any { it.id == p.id }) library.unsubscribe(p.id) else library.subscribe(p)
        subscriptions = library.subscriptions()
    }
    fun downloadEpisode(episode: Episode) = viewModelScope.launch {
        if (episode.sample || episode.audioUrl.isBlank()) { snack = "示例单集不能下载"; return@launch }
        downloadProgress = 0f
        val r = podcastRepo.download(episode) { downloadProgress = it }
        r.fold(
            onSuccess = { library.addDownload(episode.copy(downloaded = true)); downloads = library.downloads(); snack = "已下载，可离线收听" },
            onFailure = { snack = "下载失败：${it.message?.take(50) ?: "网络不可用"}" }
        )
        downloadProgress = null
    }
    fun removeDownload(episode: Episode) = viewModelScope.launch {
        podcastRepo.deleteDownload(episode); library.removeDownload(episode.id); downloads = library.downloads()
    }
    fun savePodcastProgress() {
        val e = currentEpisode ?: return
        val pos = service?.currentPosition() ?: return
        viewModelScope.launch { library.saveProgress(e.id, pos) }
    }

    val categories get() = SampleData.categories
    val featuredTracks get() = SampleData.featuredTracks
    val featuredPodcasts get() = SampleData.featuredPodcasts
    val hotSearches get() = SampleData.hotSearches
}
