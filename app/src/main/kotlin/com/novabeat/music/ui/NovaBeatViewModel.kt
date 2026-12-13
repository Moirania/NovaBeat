package com.novabeat.music.ui

import android.app.Application
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.content.ServiceConnection
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.novabeat.music.core.model.CustomSource
import com.novabeat.music.core.model.DownloadMode
import com.novabeat.music.core.model.Destination
import com.novabeat.music.core.model.LyricAlign
import com.novabeat.music.core.model.LyricAnimation
import com.novabeat.music.core.model.Episode
import com.novabeat.music.core.model.LibraryTab
import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.Playlist
import com.novabeat.music.core.model.Podcast
import com.novabeat.music.core.model.RepeatMode
import com.novabeat.music.core.model.SeekStyle
import com.novabeat.music.core.model.VideoAspect
import com.novabeat.music.core.model.SourceImportState
import com.novabeat.music.core.model.SampleData
import com.novabeat.music.core.model.SearchTarget
import com.novabeat.music.core.model.ThemeMode
import com.novabeat.music.core.model.ThemePreset
import com.novabeat.music.core.model.Track
import com.novabeat.music.data.lyrics.LyricFormats
import com.novabeat.music.data.lyrics.LyricParser
import com.novabeat.music.data.remote.CustomSourceApi
import com.novabeat.music.data.remote.Http
import com.novabeat.music.data.remote.JsConfigParser
import com.novabeat.music.data.remote.LxScriptHost
import com.novabeat.music.data.remote.LxScriptSource
import com.novabeat.music.data.remote.LxSourceStore
import com.novabeat.music.data.remote.MfPlugin
import com.novabeat.music.data.remote.MfPluginApi
import com.novabeat.music.data.remote.MfPluginHost
import com.novabeat.music.data.remote.MfPluginStore
import com.novabeat.music.data.remote.MfFetch
import com.novabeat.music.core.log.AppLog
import com.novabeat.music.data.settings.FontManager
import com.novabeat.music.data.settings.LyricLayout
import com.novabeat.music.data.settings.UserSettings
import com.novabeat.music.core.model.ActionBarSlot
import com.novabeat.music.core.model.PlayerAction
import com.novabeat.music.core.model.PlayerActionBarConfig
import com.novabeat.music.di.AppGraph
import com.novabeat.music.service.PlayItem
import com.novabeat.music.service.PlaybackService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import android.graphics.Bitmap
import com.novabeat.music.data.auth.BiliQrLoginClient
import com.novabeat.music.data.remote.YtMusicApi
import com.novabeat.music.data.remote.BilibiliApi
import com.novabeat.music.data.auth.NeteaseQrLoginClient
import com.novabeat.music.data.auth.QrBitmap
import com.novabeat.music.data.auth.NeteaseQrLoginSession
import com.novabeat.music.data.auth.BiliQrLoginSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.random.Random

enum class QrKind { NETEASE, BILIBILI }

class NovaBeatViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = AppGraph.get(app)
    private val music = graph.music
    private val podcastRepo = graph.podcast
    private val library = graph.library
    private val settingsStore = graph.settings
    private val downloadManager = graph.downloads
    private val lxStore = LxSourceStore(app)
    private val lxHost by lazy { LxScriptHost.get(app) }
    private val mfStore = MfPluginStore(app)
    private val mfHost by lazy { MfPluginHost.get(app) }
    private val mfApi by lazy { MfPluginApi(mfHost, mfStore) }

    private var service: PlaybackService? = null
    private var bound = false
    private var pending: Pair<PlayItem, List<String>>? = null
    /** 本次启动内已解析过的直链，二次点同一首歌零延迟。 */
    private val resolvedCache = LinkedHashMap<String, List<String>>(64, 0.75f, true)
    /** 播放失败时每首歌只允许自动换源重试一次，避免错误风暴里无限循环。 */
    private val fallbackTried = HashSet<String>()
    /** 本次启动内已确认播放失败的直链（按去协议的 key 存，http/https 变体一并排除）。 */
    private val failedUrls = HashSet<String>()

    // ---- 扫码登录（源码移植自 NeriPlayer，GPL-3.0）----
    var qrKind by mutableStateOf<QrKind?>(null); private set
    var qrBitmap by mutableStateOf<Bitmap?>(null); private set
    var qrStatus by mutableStateOf(""); private set
    var qrDone by mutableStateOf(false); private set
    private var qrJob: Job? = null

    private fun cookieHeader(cookies: Map<String, String>): String =
        cookies.entries.filter { it.key.isNotBlank() && it.value.isNotBlank() }
            .joinToString("; ") { "${it.key}=${it.value}" }

    /** 生成二维码并轮询；Cookie 只写本机 DataStore，不上传、不写日志。 */
    fun startQrLogin(kind: QrKind) {
        qrJob?.cancel()
        qrKind = kind
        qrDone = false
        qrBitmap = null
        qrStatus = "正在生成二维码…"
        AppLog.i("AUTH", "开始扫码登录 $kind")
        qrJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                if (kind == QrKind.NETEASE) {
                    val client = NeteaseQrLoginClient(getApplication())
                    val session: NeteaseQrLoginSession = withTimeoutOrNull(15_000) {
                        runCatching { client.createSession() }.getOrNull()
                    } ?: run { withContext(Dispatchers.Main) { qrStatus = "生成二维码失败，检查网络后重试" }; return@launch }
                    withContext(Dispatchers.Main) {
                        qrBitmap = QrBitmap.create(session.qrContent)
                        qrStatus = "请用网易云 App 扫码"
                    }
                    val deadline = System.currentTimeMillis() + 180_000
                    while (isActive && System.currentTimeMillis() < deadline) {
                        delay(1_500)
                        val r = runCatching { client.checkLogin(session) }.getOrNull() ?: continue
                        when (r.code) {
                            803 -> {
                                val header = cookieHeader(r.cookies)
                                if (header.isBlank()) { withContext(Dispatchers.Main) { qrStatus = "登录成功但没拿到 Cookie，请重试" }; continue }
                                settingsStore.setNeteaseCookie(header)
                                withContext(Dispatchers.Main) {
                                    qrDone = true
                                    qrStatus = "网易云登录成功，Cookie 已保存到本机"
                                    snack = "网易云已登录，受限曲目现在可用账号权限取流"
                                }
                                AppLog.i("AUTH", "网易云扫码登录成功，cookie keys=${r.cookies.keys}")
                                return@launch
                            }
                            800 -> { withContext(Dispatchers.Main) { qrStatus = "二维码已过期，点「刷新二维码」" }; return@launch }
                            801 -> withContext(Dispatchers.Main) { qrStatus = "等待扫码…" }
                            802 -> withContext(Dispatchers.Main) { qrStatus = "已扫码，请在手机上确认" }
                        }
                    }
                    withContext(Dispatchers.Main) { if (!qrDone) qrStatus = "登录超时，点「刷新二维码」" }
                } else {
                    val client = BiliQrLoginClient()
                    val session: BiliQrLoginSession = withTimeoutOrNull(15_000) {
                        runCatching { client.createSession() }.getOrNull()
                    } ?: run { withContext(Dispatchers.Main) { qrStatus = "生成二维码失败，检查网络后重试" }; return@launch }
                    withContext(Dispatchers.Main) {
                        qrBitmap = QrBitmap.create(session.qrContent)
                        qrStatus = "请用哔哩哔哩 App 扫码"
                    }
                    val deadline = System.currentTimeMillis() + 180_000
                    while (isActive && System.currentTimeMillis() < deadline) {
                        delay(1_500)
                        val r = runCatching { client.checkLogin(session) }.getOrNull() ?: continue
                        when (r.code) {
                            0 -> {
                                val header = cookieHeader(r.cookies)
                                settingsStore.setBiliCookie(header)
                                service?.updateBiliCookie(header)
                                withContext(Dispatchers.Main) {
                                    qrDone = true
                                    qrStatus = "B站登录成功，Cookie 已保存到本机"
                                    snack = "B站已登录，音频取流可用账号权限"
                                }
                                AppLog.i("AUTH", "B站扫码登录成功，cookie keys=${r.cookies.keys}")
                                return@launch
                            }
                            86038 -> { withContext(Dispatchers.Main) { qrStatus = "二维码已过期，点「刷新二维码」" }; return@launch }
                            86090 -> withContext(Dispatchers.Main) { qrStatus = "已扫码，请在手机上确认" }
                            86101 -> withContext(Dispatchers.Main) { qrStatus = "等待扫码…" }
                            else -> AppLog.d("AUTH", "B站扫码状态 code=${r.code} ${r.message}")
                        }
                    }
                    withContext(Dispatchers.Main) { if (!qrDone) qrStatus = "登录超时，点「刷新二维码」" }
                }
            } catch (e: Exception) {
                AppLog.e("AUTH", "扫码登录异常：${e.message}")
                withContext(Dispatchers.Main) { qrStatus = "登录出错：${e.message?.take(60).orEmpty()}" }
            }
        }
    }

    fun cancelQrLogin() {
        qrJob?.cancel()
        qrJob = null
        qrKind = null
        qrBitmap = null
        qrStatus = ""
        qrDone = false
        AppLog.i("AUTH", "取消扫码登录")
    }

    fun refreshQrLogin() { qrKind?.let { startQrLogin(it) } }
    private fun urlKey(u: String): String = u.trim()
        .removePrefix("https://").removePrefix("http://").trimEnd('/')
    /** 用户看得见的播放错误；非空时播放页显示「重试」。 */
    var playbackError by mutableStateOf<String?>(null); private set

    private val _settings = MutableStateFlow(UserSettings())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()
    private val _progress = MutableStateFlow(0L to 0L)
    val progress: StateFlow<Pair<Long, Long>> = _progress.asStateFlow()

    var destination by mutableStateOf(Destination.HOME); private set
    var showMusicPlayer by mutableStateOf(false); private set
    var showPodcastPlayer by mutableStateOf(false); private set
    var showSearch by mutableStateOf(false); private set
    var showQueue by mutableStateOf(false); private set
    var showSponsor by mutableStateOf(false); private set
    var detailPodcast by mutableStateOf<Podcast?>(null); private set
    var snack by mutableStateOf<String?>(null); private set
    var loading by mutableStateOf(false); private set
    var searching by mutableStateOf(false); private set
    var resolving by mutableStateOf(false); private set
    /** 只标在正在解析的那一行，不再把整页搜索结果压成「正在解析播放链接」。 */
    var resolvingId by mutableStateOf<String?>(null); private set
    var libraryTab by mutableStateOf(LibraryTab.LIKED); private set
    var searchTarget by mutableStateOf(SearchTarget.ALL); private set
    var selectedSource by mutableStateOf<MusicSource?>(null); private set
    var query by mutableStateOf(""); private set
    var showAddFeed by mutableStateOf(false); private set
    var showAddToPlaylist by mutableStateOf(false); private set
    var addTracksPlaylistId by mutableStateOf<String?>(null); private set
    var showVolume by mutableStateOf(false); private set
    var showOutput by mutableStateOf(false); private set
    var showExitConfirm by mutableStateOf(false); private set
    var showLyricEditor by mutableStateOf(false); private set
    var showLyricActions by mutableStateOf(false); private set
    var lyricActionText by mutableStateOf(""); private set
    /** 本机导入的封面：trackId -> 应用私有文件路径。 */
    var coverOverrides by mutableStateOf<Map<String, String>>(emptyMap()); private set
    /** 用户导入的公开音源配置。 */
    var customSources by mutableStateOf<List<CustomSource>>(emptyList()); private set
    /** 音源导入的可见进度与结果：面板内持久显示，不依赖会被 BottomSheet 盖住的 Snackbar。 */
    var sourceImport by mutableStateOf(SourceImportState.IDLE); private set
    /** 用户导入的 LX / 洛雪音源脚本。 */
    var lxSources by mutableStateOf<List<LxScriptSource>>(emptyList()); private set
    var lxConfig by mutableStateOf(LxSourceStore.Config()); private set
    /** MusicFree 插件：与 LX 脚本是两套协议，互不覆盖。 */
    var mfPlugins by mutableStateOf<List<MfPlugin>>(emptyList()); private set
    var mfImport by mutableStateOf(SourceImportState.IDLE); private set
    var showMfAgreement by mutableStateOf(false); private set
    /** 首启开源与反馈提示：只自动展示一次，之后可在设置「关于」里再看。 */
    var showWelcomeNotice by mutableStateOf(false); private set

    fun openWelcomeNotice() { showWelcomeNotice = true }

    fun dismissWelcomeNotice() {
        showWelcomeNotice = false
        viewModelScope.launch {
            settingsStore.setNoticeShown(true)
            AppLog.i("UI", "开源与反馈提示已展示")
            // 与权属声明排队，避免两个首启弹窗叠在一起。
            if (!showMfAgreement) showMfAgreement = !mfStore.agreementAccepted()
        }
    }

    fun copyFeedbackQq() {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("NovaBeat 反馈交流群", FEEDBACK_QQ))
        notify("群号已复制：$FEEDBACK_QQ")
    }
    var mfSubUrl by mutableStateOf(MfPluginStore.SUBSCRIPTION_URL); private set
    fun dismissSourceImportMf() { mfImport = SourceImportState.IDLE }
    fun updateMfSubUrl(v: String) { mfSubUrl = v }
    /** 连接测试的逐项结果；不依赖 Snackbar，直接显示在设置面板里。 */
    var mfTest by mutableStateOf(MfTestState.IDLE); private set
    fun dismissMfTest() { mfTest = MfTestState.IDLE }
    /** WebDAV / Navidrome 等插件需要的用户变量（每行 key=value）。 */
    var mfUserVars by mutableStateOf(""); private set
    fun loadMfUserVars() {
        val raw = getApplication<Application>().getSharedPreferences("mf_user_vars", Context.MODE_PRIVATE)
            .getString("vars", "{}").orEmpty()
        mfUserVars = runCatching {
            val o = JSONObject(raw)
            o.keys().asSequence().map { k -> "$k=${o.optString(k)}" }.joinToString("\n")
        }.getOrDefault("")
    }
    fun saveMfUserVars(text: String) {
        val o = JSONObject()
        text.lines().map { it.trim() }.filter { it.isNotBlank() && !it.startsWith("#") }.forEach { line ->
            val i = line.indexOf('=')
            if (i > 0) o.put(line.substring(0, i).trim(), line.substring(i + 1).trim())
        }
        getApplication<Application>().getSharedPreferences("mf_user_vars", Context.MODE_PRIVATE)
            .edit().putString("vars", o.toString()).apply()
        mfUserVars = text
        AppLog.i("MF", "已保存 ${o.length()} 个插件用户变量")
        snack = "已保存 ${o.length()} 个用户变量；重新搜索即可生效"
    }
    /**
     * 歌词代次：切歌或手动导入歌词时自增。
     * 后台歌词是 suspend 网络请求，旧歌的请求可能在新歌起播后才返回，
     * 只用 currentTrack?.id 在「发起前」校验挡不住这种晚到覆盖，
     * 结果就是「切歌后歌词与歌曲货不对板」。赋值前必须再比一次代次。
     */
    private var lyricGeneration = 0

    /** 自动推荐节流：recent 变化、插件开关、导入完成都会触发，60s 内只跑一次。 */
    private var lastRecAt = 0L
    private var lastRecWord = ""
    /** 冷启动自动推荐：进入首页就有一批带直链、点开即播的曲目，不需要手动搜索。 */
    var recommendations by mutableStateOf<List<Track>>(emptyList()); private set
    var recommendLoading by mutableStateOf(false); private set
    private var recWordIndex = 0
    private var recJob: kotlinx.coroutines.Job? = null
    /** 搜索结果后台预取直链的 Job；用户点歌时立即取消，把网络让给起播。 */
    private var prefetchJob: kotlinx.coroutines.Job? = null
    /** 播放器上报的真实视频宽高比：横屏 16:9、竖屏 9:16 自动识别。 */
    private val _videoRatio = kotlinx.coroutines.flow.MutableStateFlow<Float?>(null)
    val videoRatio: kotlinx.coroutines.flow.StateFlow<Float?> = _videoRatio
    /** fnval=0 没给 durl 时，dash 的多组 (video, audio) 分离流暂存到起播。 */
    private var pendingDashPairs: List<Pair<String, String>> = emptyList()
    /**
     * 视频模式专用缓存：resolvedCache 里存的是纯音频 dash.audio（预取也是纯音频），
     * 命中它就会绕过视频取流 → 有声音、SurfaceView 全黑，这正是「部分视频渲染不出来」的根因。
     * 视频链路单独缓存 (video, audio) 组与合并流，命中仍零网络起播，但一定带画面。
     */
    private val videoPairCache = LinkedHashMap<String, List<Pair<String, String>>>(32, 0.75f, true)
    private val videoCombinedCache = LinkedHashMap<String, List<String>>(32, 0.75f, true)
    var volume by mutableStateOf(1.0f); private set
    var backupPlatform by mutableStateOf("qq"); private set

    var searchResults by mutableStateOf<List<Track>>(emptyList()); private set
    /** 搜索结果按「每页条数」增量显示；点「加载更多」再展开一页。 */
    var searchVisibleCount by mutableStateOf(20); private set
    /** BV 号 / 收藏夹导入后展开的候选分 P 列表，供勾选加入自定义池或队列。 */
    var biliImportResults by mutableStateOf<List<Track>>(emptyList()); private set
    var biliImportSelected by mutableStateOf<Set<String>>(emptySet()); private set
    var biliImportBusy by mutableStateOf(false); private set
    var localTracks by mutableStateOf<List<Track>>(emptyList()); private set
    var favorites by mutableStateOf<List<Track>>(emptyList()); private set
    var playlists by mutableStateOf<List<Playlist>>(emptyList()); private set
    var subscriptions by mutableStateOf<List<Podcast>>(emptyList()); private set
    var episodes by mutableStateOf<List<Episode>>(emptyList()); private set
    var downloads by mutableStateOf<List<Episode>>(emptyList()); private set
    var downloadedTracks by mutableStateOf<List<Track>>(emptyList()); private set
    var recent by mutableStateOf<List<Track>>(emptyList()); private set
    var history by mutableStateOf<List<Episode>>(emptyList()); private set
    var searchHistory by mutableStateOf<List<String>>(emptyList()); private set
    var downloadProgress by mutableStateOf<Float?>(null); private set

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
    // 默认列表循环（ALL），仅「为你推荐」进来的队列不循环；用户手动切过模式后不再自动改。
    var repeat by mutableStateOf(RepeatMode.ALL); private set
    private var repeatUserOverride = false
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
                s.setLiveCapsule(_settings.value.liveCapsule)
                // 登录态必须在绑定后也推一次，否则冷启动到扫码前那段拉流拿不到 Cookie。
                s.updateBiliCookie(_settings.value.biliCookie)
                s.setVideoAspect(_settings.value.videoAspect)
                viewModelScope.launch { s.videoRatio.collect { _videoRatio.value = it } }
                viewModelScope.launch { s.state.collect { st -> isPlaying = st.playing; durationMs = st.durationMs } }
                viewModelScope.launch { s.progress.collect { _progress.value = it } }
                viewModelScope.launch { s.errors.collect { e -> if (!e.isNullOrBlank()) { handlePlaybackError(e); s.clearError() } } }
                pendingDash?.let { (itm, v, a) -> s.playPair(itm, v, a); pendingDash = null; pending = null }
                    ?: pending?.let { s.play(it.first, it.second); pending = null }
            }
        }
        override fun onServiceDisconnected(name: ComponentName?) { bound = false; service = null }
    }

    init {
        viewModelScope.launch {
            settingsStore.settings.collect {
                _settings.value = it
                speed = it.speed
                backupPlatform = it.backupPlatform
                service?.updateBiliCookie(it.biliCookie)
                service?.setVideoAspect(it.videoAspect)
                service?.setLiveCapsule(it.liveCapsule)
            }
        }
        viewModelScope.launch {
            refreshLibrary()
            lxSources = lxStore.all()
            lxConfig = lxStore.config()
            lxStore.activeScript()?.let { script ->
                runCatching { lxHost.load(script) }.onFailure { e ->
                    android.util.Log.w("NovaBeat", "LX 脚本初始化失败", e)
                }
            }
            mfPlugins = mfStore.all()
            loadMfUserVars()
            // 旧版导入的插件记录可能 methods 为空（当时导出探测不全），启动时重新装载补全，
            // 否则这些插件会被当成「没装好」，表现就是导入成功却搜不到歌。
            // 错峰到首帧之后：12 个脚本装载 + 预热会打出大量请求，别和用户点歌抢网络。
            viewModelScope.launch { kotlinx.coroutines.delay(2_500); refreshMfPlugins() }
            // 首启先给一次「免费开源 / 请勿倒卖 / 反馈交流群」提示，再排队权属声明。
            if (!settingsStore.settings.first().noticeShown) showWelcomeNotice = true
            else showMfAgreement = !mfStore.agreementAccepted()
            refreshRecommendations()
        }
        val intent = Intent(app, PlaybackService::class.java)
        app.startService(intent)
        app.bindService(intent, connection, android.content.Context.BIND_AUTO_CREATE)
    }

    private fun playableDirect(t: Track): Boolean = t.url.startsWith("http") ||
        t.url.startsWith("content://") || t.url.startsWith("file://")

    /**
     * 冷启动自动推荐：不用用户先搜索，进入首页就在后台拉一批「已拿到直链」的曲目。
     * 优先级：本机可播（下载/本地/收藏）→ 已装插件的默认发现词自动检索并预先取流。
     * 展示出来的每一首 url 都非空，点一下直接走 direct 分支出声，不出现「搜得到听不了」。
     */
    fun refreshRecommendations(force: Boolean = false, user: Boolean = false) {
        val now = System.currentTimeMillis()
        // 「换一批」是用户主动操作，跳过冷却；其余触发（recent 变化、插件开关、
        // 导入完成）60s 内且同一发现词只跑一次，避免 12 个插件被反复全量检索。
        if (!user && now - lastRecAt < 60_000 && lastRecWord == MfPluginApi.DISCOVER_WORDS[recWordIndex % MfPluginApi.DISCOVER_WORDS.size]) {
            AppLog.d("SEARCH", "自动推荐冷却中，跳过本次刷新")
            return
        }
        lastRecAt = now
        lastRecWord = MfPluginApi.DISCOVER_WORDS[recWordIndex % MfPluginApi.DISCOVER_WORDS.size]
        if (user) recWordIndex++
        recJob?.cancel()
        AppLog.i("SEARCH", "刷新自动推荐：词=$lastRecWord user=$user")
        recJob = viewModelScope.launch {
            recommendLoading = true
            try {
                // 冷启动让首帧先渲染：推荐预取不与 UI 抢主线程，也不与点歌抢网络。
                if (!user) kotlinx.coroutines.delay(1_200)
                val heard = recent.map { it.id }.toHashSet()
                val own = (downloadedTracks + localTracks + favorites + recent)
                    .filter { playableDirect(it) }
                    .distinctBy { it.id }
                val cfg = settingsStore.settings.first()
                val want = cfg.recommendCount
                val hasSearchPlugin = mfPlugins.any { it.enabled && "search" in it.methods }
                val word = MfPluginApi.DISCOVER_WORDS[recWordIndex % MfPluginApi.DISCOVER_WORDS.size]
                // 自定义推荐池：导入曲目 + 勾选音源×关键词 +（可选）本地文件夹曲目。
                val found = if (cfg.customPoolEnabled) {
                    val imported = parsePoolTracks(cfg.customPoolTracksJson)
                    val words = cfg.customPoolKeywords.lines().map { it.trim() }
                        .filter { it.length >= 2 }.take(3).ifEmpty { listOf(word) }
                    val sources = cfg.customPoolSources.mapNotNull {
                        runCatching { MusicSource.valueOf(it) }.getOrNull()
                    }.ifEmpty { listOf(MusicSource.NETEASE, MusicSource.BILIBILI) }
                    val poolSem = Semaphore(3)
                    val searched = coroutineScope {
                        words.flatMap { w -> sources.map { src -> w to src } }.map { (w, src) ->
                            async {
                                poolSem.withPermit {
                                    withTimeoutOrNull(8_000) {
                                        runCatching { music.search(src, w, cfg) }.getOrDefault(emptyList())
                                    }.orEmpty()
                                }
                            }
                        }.awaitAll()
                    }.flatten()
                    val local = if (cfg.customPoolLocal) localTracks else emptyList()
                    AppLog.i("SEARCH", "自定义推荐池：导入 ${imported.size} / 检索 ${searched.size} / 本地 ${local.size}")
                    (imported + searched + local).distinctBy { it.id }
                } else {
                    // 默认：进首页自动检索，再把直链预先取好，点一下直接出声。
                    val fromPlugins = if (hasSearchPlugin) withTimeoutOrNull(8_000) {
                        runCatching { mfApi.search(word) }.getOrDefault(emptyList())
                    }.orEmpty() else emptyList()
                    // 12 个插件全超时/全 0 条时别让推荐池空着：回落到已验证的内置音源。
                    if (fromPlugins.isNotEmpty()) fromPlugins else {
                        AppLog.i("SEARCH", "插件检索 0 条，回落内置音源：$word")
                        withTimeoutOrNull(8_000) {
                            runCatching { music.search(null, word, cfg) }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                }
                // 预取上限随推荐条数放大，但并发限 6，避免一次打出上百个请求被限流。
                // 上限从 90 收到 40，并发从 6 降到 3：上一版 30 首推荐会在启动 8 秒内
                // 打出上百个请求，用户点歌时全部排队，这正是「播放延迟高」的体感来源。
                val budget = minOf(want, 40)
                val sem = Semaphore(3)
                val auto = coroutineScope {
                    found.take(budget).map { t ->
                        async {
                            sem.withPermit {
                                when {
                                    playableDirect(t) -> t
                                    t.source == MusicSource.MUSICFREE ->
                                        runCatching { mfApi.preResolve(t) }.getOrDefault(t)
                                    else -> {
                                        val u = withTimeoutOrNull(6_000) {
                                            runCatching { music.resolveUrls(t, cfg) }.getOrDefault(emptyList())
                                                .ifEmpty {
                                                    runCatching { music.resolveByQuery(t.title, t.artist, cfg) }
                                                        .getOrDefault(emptyList())
                                                }
                                        }.orEmpty().firstOrNull().orEmpty()
                                        if (u.isNotBlank()) t.copy(url = u) else t
                                    }
                                }
                            }
                        }
                    }.awaitAll()
                }.filter { playableDirect(it) }
                val pool = (auto + own).distinctBy { it.id }
                val fresh = pool.filter { it.id !in heard }
                val base = fresh.ifEmpty { pool }
                recommendations = base.shuffled(Random(recWordIndex * 31 + 7)).take(want)
                AppLog.i("SEARCH", "推荐池 ${recommendations.size}/$want 条（候选 ${found.size}）")
            } finally {
                recommendLoading = false
            }
        }
    }

    /** 重新装载已保存的插件，补全 methods / platform，顺手预热 WebView。 */
    private var mfStartupChecked = false
    private suspend fun refreshMfPlugins() {
        if (mfStartupChecked) return
        mfStartupChecked = true
        val all = withContext(Dispatchers.IO) { mfStore.all() }
        // 日志里同一批 12 个插件在冷启动被装载两遍（search 路径 + 启动检查），
        // methods 已完整的无需再跑一遍 WebView；suno 也会因此白打一次 503 请求。
        val stale = all.filter { it.enabled && it.methods.isEmpty() }
        AppLog.i("MF", "启动检查 ${all.size} 个已存插件，需补全 ${stale.size} 个")
        stale.forEach { p ->
            val script = withContext(Dispatchers.IO) { mfStore.script(p.id) }.orEmpty()
            if (script.isBlank()) return@forEach
            val r = runCatching { mfHost.load(p.id, script, timeoutMs = 10_000) }.getOrNull()
            val meta = r?.getOrNull()
            if (meta != null) {
                val m = runCatching { JSONObject(meta) }.getOrDefault(JSONObject())
                val a = m.optJSONArray("methods") ?: org.json.JSONArray()
                val methods = (0 until a.length()).map { a.optString(it) }
                if (methods.isNotEmpty() && methods != p.methods) {
                    withContext(Dispatchers.IO) {
                        mfStore.save(p.copy(
                            platform = m.optString("platform").ifBlank { p.platform },
                            methods = methods,
                        ), script)
                    }
                }
                AppLog.i("MF", "预热 ${p.name}：${methods.size} 个方法")
            } else {
                AppLog.w("MF", "${p.name} 预热失败：${r?.exceptionOrNull()?.message?.take(100)}")
            }
        }
        mfPlugins = withContext(Dispatchers.IO) { mfStore.all() }
    }

    // ---- MusicFree 插件订阅 ----
    fun openMfAgreement() { showMfAgreement = true }
    fun closeMfAgreement() { showMfAgreement = false }

    /** 用户点「同意并导入」：接受权属声明，然后按订阅索引逐个下载并装载插件。 */
    fun acceptMfAgreementAndImport(url: String = mfSubUrl) = viewModelScope.launch {
        withContext(Dispatchers.IO) { mfStore.setAgreement(true) }
        showMfAgreement = false
        importMfSubscription(url)
    }

    fun importMfSubscription(urlRaw: String) = viewModelScope.launch {
        val url = urlRaw.filter { !it.isWhitespace() }   // 清理复制时带进来的空格与换行
        if (!url.startsWith("http")) {
            mfImport = SourceImportState.done(false, "订阅地址要是完整的 http(s) 链接，且不要带空格或换行")
            return@launch
        }
        mfImport = SourceImportState.running(0.06f, "拉取订阅索引")
        AppLog.i("MF.IMPORT", "开始导入订阅：$url")
        val res = MfFetch.get(url)
        if (!res.ok) {
            val why = res.error.ifBlank { "HTTP ${res.code}，响应 ${res.body.length} 字节" }
            AppLog.e("MF.IMPORT", "索引失败：$why；body=${res.body.take(120)}")
            mfImport = SourceImportState.done(false,
                "索引拉取失败：$why。可点「连接测试」看具体环节，或改用「手动粘贴索引内容」")
            return@launch
        }
        val sub = MfPluginStore.parseSubscription(res.body)
        if (sub.entries.isEmpty()) {
            AppLog.e("MF.IMPORT", "索引解析不出插件：${res.body.take(160)}")
            mfImport = SourceImportState.done(false, "索引里没有可用插件，或不是 MusicFree plugins.json 格式")
            return@launch
        }
        installEntries(sub.entries)
    }

    /** 站点防盗链拉不到时，允许用户把 plugins.json 内容直接粘进来。 */
    fun importMfIndexText(raw: String) = viewModelScope.launch {
        val sub = MfPluginStore.parseSubscription(raw)
        if (sub.entries.isEmpty()) {
            mfImport = SourceImportState.done(false, "内容不是有效的 plugins.json 索引")
            return@launch
        }
        AppLog.i("MF.IMPORT", "手动粘贴索引：${sub.entries.size} 个插件")
        installEntries(sub.entries)
    }

    /** 下载、装载、落库共用的流程；失败原因逐条写日志并汇总到进度条。 */
    private suspend fun installEntries(entries: List<MfPluginStore.Entry>) {
        var installed = 0
        val reasons = mutableListOf<String>()
        entries.forEachIndexed { i, e ->
            val p = 0.12f + 0.8f * i / entries.size
            mfImport = SourceImportState.running(p, "下载插件 ${i + 1}/${entries.size} · ${e.name}")
            val res = MfFetch.get(e.url)
            if (!res.ok) {
                val why = "${e.name}：下载失败 ${res.error.ifBlank { "HTTP ${res.code}" }}"
                reasons += why; AppLog.e("MF.IMPORT", why); return@forEachIndexed
            }
            val script = res.body
            val looksJs = script.contains("module.exports") || script.contains("exports.") ||
                script.contains("function") || script.contains("=>") ||
                script.contains("const ") || script.contains("var ")
            if (script.length < 200 || !looksJs) {
                val why = "${e.name}：内容不像 JS（${script.length} 字节）${script.take(60)}"
                reasons += why; AppLog.e("MF.IMPORT", why); return@forEachIndexed
            }
            val id = "mf_" + Integer.toHexString((e.name + e.url).hashCode())
            mfImport = SourceImportState.running(p + 0.03f, "装载插件 · ${e.name}")
            val result = runCatching { mfHost.load(id, script) }.getOrNull()
            val meta = result?.getOrNull()
            if (meta == null) {
                val why = "${e.name}：装载失败 ${result?.exceptionOrNull()?.message?.take(120)
                    ?: mfHost.lastError?.take(120) ?: "未知原因"}"
                reasons += why; AppLog.e("MF.IMPORT", why); return@forEachIndexed
            }
            val m = runCatching { JSONObject(meta) }.getOrDefault(JSONObject())
            val a = m.optJSONArray("methods") ?: org.json.JSONArray()
            val methods = (0 until a.length()).map { a.optString(it) }
            withContext(Dispatchers.IO) {
                mfStore.save(MfPlugin(id, m.optString("platform").ifBlank { e.name }, e.version,
                    e.url, m.optString("platform"), methods,
                    m.optString("author"), m.optString("description")), script)
            }
            installed++
            AppLog.i("MF.IMPORT", "已安装 ${e.name}，方法：${methods.joinToString("、")}")
        }
        mfPlugins = withContext(Dispatchers.IO) { mfStore.all() }
        val tail = if (reasons.isEmpty()) "" else "；失败 ${reasons.size} 个：${reasons.first().take(90)}" +
            (if (reasons.size > 1) " 等" else "")
        mfImport = SourceImportState.done(installed > 0,
            "已安装 $installed 个插件$tail。详情可导出调试日志查看")
        AppLog.i("MF.IMPORT", "导入结束：成功 $installed / ${entries.size}")
        refreshRecommendations()
    }

    /** 连接测试：把「索引 → 脚本 → 运行时 → search → getMediaSource」逐段跑一遍。 */
    fun testMfConnections() = viewModelScope.launch {
        val lines = mutableListOf<String>()
        fun add(ok: Boolean, text: String) {
            lines += (if (ok) "✓ " else "✗ ") + text
            mfTest = MfTestState(running = true, lines = lines.toList(), stage = text)
        }
        AppLog.i("MF.TEST", "=== 连接测试开始 ===")
        lines += "运行时自检：" + (mfHost.lastSelfCheck.ifBlank { "尚未装载插件" })
        val url = mfSubUrl.filter { !it.isWhitespace() }
        if (!url.startsWith("http")) { add(false, "订阅地址不是 http(s)"); mfTest = MfTestState(false, lines); return@launch }

        mfTest = MfTestState(running = true, stage = "测试订阅索引…", lines = lines)
        val idx = MfFetch.get(url)
        val sub = if (idx.ok) MfPluginStore.parseSubscription(idx.body) else MfPluginStore.Subscription("", emptyList())
        add(idx.ok, "订阅索引：HTTP ${idx.code}，${idx.body.length} 字节，解析出 ${sub.entries.size} 个插件" +
            (if (!idx.ok) "（${idx.error} ${idx.body.take(60)}）" else ""))
        if (!idx.ok) {
            val alt = MfFetch.mirror(url)
            add(false, if (alt != null) "已自动尝试镜像 $alt，仍失败；网络或站点策略拦截" else "无可切换镜像")
            lines += "建议：点「手动粘贴索引内容」，把 plugins.json 全文粘进来。"
            AppLog.e("MF.TEST", "索引不通，终止")
            mfTest = MfTestState(false, lines); return@launch
        }
        if (sub.entries.isEmpty()) {
            add(false, "索引内容解析不出插件，可能不是 plugins.json")
            mfTest = MfTestState(false, lines); return@launch
        }

        // 只测前 3 个，避免 12 个 WebView 串行把用户等太久。
        sub.entries.take(3).forEach { e ->
            val f = MfFetch.get(e.url)
            add(f.ok, "脚本 ${e.name}：HTTP ${f.code}，${f.body.length} 字节" +
                (if (!f.ok) "（${f.error} ${f.body.take(60)}）" else ""))
            if (!f.ok) return@forEach
            val id = "test_" + Integer.toHexString(e.url.hashCode())
            val r = runCatching { mfHost.load(id, f.body) }.getOrNull()
            val meta = r?.getOrNull()
            val m = runCatching { JSONObject(meta.orEmpty()) }.getOrDefault(JSONObject())
            val methods = m.optJSONArray("methods")
            val okLoad = meta != null && methods != null && methods.length() > 0
            add(okLoad, "运行时 ${e.name}：${m.optString("platform").ifBlank { "未声明" }} " +
                "方法 ${methods?.length() ?: 0} 个" +
                (if (!okLoad) "（${r?.exceptionOrNull()?.message?.take(100) ?: m.optString("error").take(100)}）" else ""))
            if (!okLoad) return@forEach
            val raw = mfHost.call(id, f.body, "search", org.json.JSONArray().put("热门").put(1).put("music").toString(), 12_000)
            val count = runCatching {
                val t = raw.orEmpty().trim()
                val arr = when {
                    t.startsWith("[") -> org.json.JSONArray(t)
                    else -> {
                        val o = org.json.JSONObject(t)
                        o.optJSONArray("data") ?: o.optJSONArray("list") ?: org.json.JSONArray()
                    }
                }
                arr.length()
            }.getOrDefault(0)
            add(count > 0, "search(\"热门\") ${e.name}：返回 $count 条" +
                (if (count == 0) "（raw=${raw?.take(100).orEmpty()}）" else ""))
        }

        // 已安装插件的实际检索
        val installed = withContext(Dispatchers.IO) { mfStore.enabled() }
        add(installed.isNotEmpty(), "已安装并启用 ${installed.size} 个插件")
        if (installed.isNotEmpty()) {
            val got = withTimeoutOrNull(14_000) { runCatching { mfApi.search("热门") }.getOrDefault(emptyList()) }.orEmpty()
            add(got.isNotEmpty(), "全插件搜索「热门」：${got.size} 条")
        } else {
            lines += "没有启用中的插件：先在上方「导入订阅」，成功后才能在搜索页搜到歌。"
        }
        lines += "完整过程已写入调试日志，可点「导出 .log」保存后发回。"
        AppLog.i("MF.TEST", "=== 连接测试结束 ===")
        mfTest = MfTestState(false, lines, finished = true)
    }

    /** 导出全局调试日志到用户选择的 .log 文件。 */
    fun exportDebugLog(uri: Uri) {
        val ok = AppLog.export(getApplication(), uri)
        snack = if (ok) "调试日志已导出为 .log 文件" else "日志导出失败，换个目录再试"
        AppLog.i("AppLog", if (ok) "用户导出日志" else "用户导出失败")
    }
    fun clearDebugLog() { AppLog.clear(); snack = "调试日志已清空" }

    fun toggleMfPlugin(id: String, enabled: Boolean) = viewModelScope.launch {
        withContext(Dispatchers.IO) { mfStore.setEnabled(id, enabled) }
        mfPlugins = withContext(Dispatchers.IO) { mfStore.all() }
        refreshRecommendations()
    }
    fun removeMfPlugin(id: String) = viewModelScope.launch {
        withContext(Dispatchers.IO) { mfStore.remove(id) }
        mfPlugins = withContext(Dispatchers.IO) { mfStore.all() }
        refreshRecommendations()
    }

    private suspend fun refreshLibrary() {
        coverOverrides = library.allCoverOverrides()
        customSources = library.customSources()
        localTracks = library.importedTracks()
        favorites = library.favorites(); playlists = library.playlists()
        subscriptions = library.subscriptions(); downloads = library.downloads()
        downloadedTracks = library.downloadedTracks()
        recent = library.recent(); history = library.history(); searchHistory = library.searchHistory()
    }

    override fun onCleared() {
        if (bound) runCatching { getApplication<Application>().unbindService(connection) }
        super.onCleared()
    }

    private fun playOrPending(item: PlayItem, urls: List<String>) {
        val s = service
        if (s != null) s.play(item, urls) else pending = item to urls
    }

    /** 服务还没绑定时也要能排队 dash 合并流。 */
    private var pendingDash: Triple<PlayItem, List<String>, List<String>>? = null
    private fun playOrPendingPair(item: PlayItem, videos: List<String>, audios: List<String>) {
        val s = service
        if (s != null) s.playPair(item, videos, audios)
        else { pendingDash = Triple(item, videos, audios); pending = item to audios }
    }

    // ---- 导航 ----
    fun select(d: Destination) {
        destination = d; detailPodcast = null
        AppLog.event("切换页面", d.name)
    }
    fun openMusicPlayer() { showMusicPlayer = true; AppLog.event("展开音乐播放页") }
    fun closeMusicPlayer() { showMusicPlayer = false; AppLog.event("收起音乐播放页") }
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
    fun openAddToPlaylist() { showAddToPlaylist = true }
    fun closeAddToPlaylist() { showAddToPlaylist = false }
    fun openAddTracks(playlistId: String) { addTracksPlaylistId = playlistId }
    fun closeAddTracks() { addTracksPlaylistId = null }
    fun openVolume() { showVolume = true }
    fun closeVolume() { showVolume = false }
    fun openOutput() { showOutput = true }
    fun closeOutput() { showOutput = false }
    fun openExitConfirm() { showExitConfirm = true }
    fun closeExitConfirm() { showExitConfirm = false }
    fun openLyricEditor() { showLyricEditor = true }
    fun closeLyricEditor() { showLyricEditor = false }
    fun openLyricActions(text: String) { lyricActionText = text; showLyricActions = true }
    fun closeLyricActions() { showLyricActions = false }
    /** 当前封面的有效地址：用户导入 > 在线/本地原始封面；隐藏封面时返回空。 */
    /** 给 UI 用的便捷入口：沿用当前「隐藏封面」设置与用户导入的封面覆盖。 */
    fun coverFor(track: Track?): String = effectiveCover(track, _settings.value.hideCover)

    fun effectiveCover(track: Track?, hide: Boolean): String {
        if (track == null || hide) return ""
        return coverOverrides[track.id]?.takeIf { it.isNotBlank() } ?: track.coverUrl
    }
    fun changeVolume(v: Float) { volume = v.coerceIn(0f, 1f); service?.setVolume(volume) }
    fun chooseLibraryTab(t: LibraryTab) { libraryTab = t }
    fun chooseSearchTarget(t: SearchTarget) { searchTarget = t; if (query.isNotBlank()) search(query) }
    fun setSource(s: MusicSource?) { selectedSource = s }
    fun updateQuery(q: String) { query = q }
    fun notify(text: String) { snack = text }
    fun clearSnack() { snack = null }
    fun dismissSourceImport() { sourceImport = SourceImportState.IDLE }

    /** SAF 读文本：显式 UTF-8、去 BOM；出现替换字符说明不是 UTF-8，回退 GBK。 */
    private fun readDocument(uri: Uri): String {
        val resolver = getApplication<Application>().contentResolver
        val bytes = runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull() ?: return ""
        if (bytes.isEmpty()) return ""
        val utf8 = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        if (!utf8.contains('\uFFFD')) return utf8
        return runCatching { String(bytes, charset("GBK")).removePrefix("\uFEFF") }.getOrDefault(utf8)
    }

    // ---- 设置 ----
    fun setTheme(v: ThemeMode) = viewModelScope.launch { settingsStore.setTheme(v) }
    fun setDynamic(v: Boolean) = viewModelScope.launch { settingsStore.setDynamic(v) }
    fun setReduceMotion(v: Boolean) = viewModelScope.launch { settingsStore.setReduceMotion(v) }
    fun setThemePreset(v: ThemePreset) = viewModelScope.launch { settingsStore.setThemePreset(v) }
    fun setCustomSeed(v: String) = viewModelScope.launch { settingsStore.setCustomSeed(v) }
    fun setPureBlack(v: Boolean) = viewModelScope.launch { settingsStore.setPureBlack(v) }
    fun setDisplayName(v: String) = viewModelScope.launch { settingsStore.setDisplayName(v) }
    fun setAvatarUri(v: String) = viewModelScope.launch { settingsStore.setAvatarUri(v) }
    fun setNeteaseCookie(v: String) = viewModelScope.launch { settingsStore.setNeteaseCookie(v) }
    fun setBiliCookie(v: String) = viewModelScope.launch { settingsStore.setBiliCookie(v) }
    fun setYtCookie(v: String) = viewModelScope.launch { settingsStore.setYtCookie(v) }
    fun setServerUrl(v: String) = viewModelScope.launch { settingsStore.setServerUrl(v) }
    fun setServerUser(v: String) = viewModelScope.launch { settingsStore.setServerUser(v) }
    fun setServerPass(v: String) = viewModelScope.launch { settingsStore.setServerPass(v) }

    /** 手动粘贴 YouTube Music Cookie：按 NeriPlayer 的字段口径清洗后存本机。 */
    fun importYtCookie(raw: String) = viewModelScope.launch {
        val c = YtMusicApi.parseCookie(raw)
        if (c.isBlank()) { snack = "没识别出 Cookie，粘贴 cookie: 开头那一行或分号分隔的键值"; return@launch }
        settingsStore.setYtCookie(c)
        snack = "YouTube Music Cookie 已保存到本机"
        AppLog.i("AUTH", "手动导入 YT Music Cookie（不记录内容）")
    }

    /** WebView 登录拿到的 Cookie 写回本机，不写日志。 */
    fun saveYtWebViewCookie(cookie: String) = viewModelScope.launch {
        if (cookie.isBlank()) { snack = "没读到 Cookie，确认已在页面里登录"; return@launch }
        settingsStore.setYtCookie(cookie)
        snack = "YouTube Music 登录成功，Cookie 已保存到本机"
        AppLog.i("AUTH", "WebView 登录得到 YT Music Cookie（不记录内容）")
    }
    fun setBackupBase(v: String) = viewModelScope.launch { settingsStore.setBackupBase(v) }
    fun setBackupPlatform(v: String) = viewModelScope.launch { settingsStore.setBackupPlatform(v) }
    fun setLyricLayout(v: LyricLayout) = viewModelScope.launch { settingsStore.setLyricLayout(v) }
    fun setShowFurigana(v: Boolean) = viewModelScope.launch { settingsStore.setShowFurigana(v) }
    fun setLyricScrollMs(v: Int) = viewModelScope.launch { settingsStore.setLyricScrollMs(v) }
    fun addLibraryFolder(uri: String) = viewModelScope.launch {
        val cur = settingsStore.settings.first().libraryFolders
        settingsStore.setLibraryFolders((cur + uri).distinct())
        scanLocal()
        snack = "已加入媒体库文件夹，正在重新扫描"
    }
    fun removeLibraryFolder(uri: String) = viewModelScope.launch {
        settingsStore.setLibraryFolders(settingsStore.settings.first().libraryFolders - uri)
        scanLocal()
        snack = "已从媒体库移除该文件夹"
    }
    fun saveLyricOverride(trackId: String, text: String) = viewModelScope.launch {
        lyricGeneration++
        library.saveLyricOverride(trackId, text)
        if (currentTrack?.id == trackId) lyrics = text
        snack = if (text.isBlank()) "已恢复在线歌词" else "已保存手动标注歌词"
    }

    /** 导入 LRC / TTML / VTT / QRC / YRC / KRC / 纯文本歌词，按当前曲目覆盖。 */
    fun importLyric(trackId: String, text: String, name: String = "") = viewModelScope.launch {
        if (text.isBlank()) { snack = "文件是空的，没有导入"; return@launch }
        val fmt = LyricFormats.detect(text, name)
        // 只有 LRC / 纯文本需要清洗正文里的全角括号音译块；XML 与逐字格式原样解析。
        val cleaned = if (fmt == com.novabeat.music.core.model.LyricFormat.LRC ||
            fmt == com.novabeat.music.core.model.LyricFormat.PLAIN)
            com.novabeat.music.data.lyrics.LyricSanitizer.clean(text) else text
        val doc = LyricFormats.parse(cleaned, 0L, name)
        lyricGeneration++
        library.saveLyricOverride(trackId, cleaned)
        if (currentTrack?.id == trackId) lyrics = cleaned
        AppLog.i("Lyric", "导入 ${doc.format.name} 歌词 ${doc.lines.size} 行，来源 ${name.ifBlank { "内容嗅探" }}")
        val removed = text.length - cleaned.length
        snack = if (removed > 0)
            "已导入 ${doc.format.name} 歌词，共 ${doc.lines.size} 行；已过滤 $removed 字多余音译"
        else "已导入 ${doc.format.name} 歌词，共 ${doc.lines.size} 行"
    }

    /** 把文本复制到系统剪贴板。 */
    fun copyText(text: String) {
        if (text.isBlank()) { snack = "没有可复制的歌词"; return }
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("NovaBeat 歌词", text))
        snack = "歌词已复制到剪贴板"
    }

    /** 把导入的封面图片复制到应用私有目录，按曲目 id 持久化。 */
    fun setCoverOverride(trackId: String, source: Uri) = viewModelScope.launch {
        val path = withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(getApplication<Application>().filesDir, "covers").apply { mkdirs() }
                val dest = File(dir, "${trackId.hashCode()}.img")
                getApplication<Application>().contentResolver.openInputStream(source)?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                } ?: return@runCatching null
                dest.absolutePath
            }.getOrNull()
        }
        if (path == null) { snack = "读取图片失败，换一张试试"; return@launch }
        library.saveCoverOverride(trackId, path)
        coverOverrides = library.allCoverOverrides()
        val t = currentTrack
        if (t?.id == trackId) currentTrack = t.copy(coverUrl = path)
        snack = "已为这首歌曲导入封面"
    }

    fun clearCoverOverride(trackId: String) = viewModelScope.launch {
        library.saveCoverOverride(trackId, "")
        coverOverrides = library.allCoverOverrides()
        snack = "已清除导入的封面"
    }

    fun setLyricAlign(v: LyricAlign) = viewModelScope.launch { settingsStore.setLyricAlign(v) }
    fun setLyricAnimation(v: LyricAnimation) = viewModelScope.launch { settingsStore.setLyricAnimation(v) }
    fun setShowRomaji(v: Boolean) = viewModelScope.launch { settingsStore.setShowRomaji(v) }
    fun setHideCover(v: Boolean) = viewModelScope.launch { settingsStore.setHideCover(v) }
    fun setSeekStyle(v: SeekStyle) = viewModelScope.launch { settingsStore.setSeekStyle(v) }
    fun setRecommendCount(v: Int) = viewModelScope.launch {
        settingsStore.setRecommendCount(v); refreshRecommendations(force = true, user = true)
    }
    fun setPageSize(v: Int) = viewModelScope.launch {
        settingsStore.setPageSize(v); searchVisibleCount = v
    }
    fun setCustomPoolEnabled(v: Boolean) = viewModelScope.launch {
        settingsStore.setCustomPoolEnabled(v); refreshRecommendations(force = true, user = true)
    }
    fun setCustomPoolKeywords(v: String) = viewModelScope.launch { settingsStore.setCustomPoolKeywords(v) }
    fun setCustomPoolLocal(v: Boolean) = viewModelScope.launch {
        settingsStore.setCustomPoolLocal(v); refreshRecommendations(force = true, user = true)
    }
    fun toggleCustomPoolSource(name: String) = viewModelScope.launch {
        val cur = settingsStore.settings.first().customPoolSources.toMutableList()
        if (cur.contains(name)) cur.remove(name) else cur.add(name)
        settingsStore.setCustomPoolSources(cur)
        refreshRecommendations(force = true, user = true)
    }
    fun setLiveCapsule(v: Boolean) = viewModelScope.launch { settingsStore.setLiveCapsule(v) }
    fun setActionBarVisible(v: Boolean) = viewModelScope.launch { settingsStore.setActionBarVisible(v) }
    fun setActionBarSlot(v: ActionBarSlot) = viewModelScope.launch { settingsStore.setActionBarSlot(v.name) }
    fun setLyricSeekOnTap(v: Boolean) = viewModelScope.launch { settingsStore.setLyricSeekOnTap(v) }

    /** 勾选 / 取消一个快捷按钮；顺序即按钮在栏里的左右顺序。 */
    fun toggleActionBarItem(action: PlayerAction) = viewModelScope.launch {
        val cur = PlayerActionBarConfig.parse(settingsStore.settings.first().actionBarItems).toMutableList()
        if (cur.contains(action)) cur.remove(action) else cur.add(action)
        settingsStore.setActionBarItems(PlayerActionBarConfig.encode(cur))
    }

    fun resetActionBarItems() = viewModelScope.launch {
        settingsStore.setActionBarItems(PlayerActionBarConfig.DEFAULT_IDS)
    }

    /** 导入全局字体（.ttf / .otf），经主题套到全部排版角色。 */
    fun importFont(uri: Uri, name: String) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            FontManager.import(getApplication<Application>(), uri, name)
        }
        if (result == null) {
            snack = "字体导入失败：请选 .ttf / .otf 文件，且文件未损坏"
        } else {
            settingsStore.setLyricFont(result.first, result.second)
            AppLog.i("Font", "已导入全局字体：${result.second}")
            snack = "已应用全局字体：${result.second}"
        }
    }

    /** 字体作用范围：GLOBAL=整应用，LYRIC=仅歌词正文与高亮行。 */
    fun setFontScope(v: String) = viewModelScope.launch {
        val scope = if (v == "LYRIC") "LYRIC" else "GLOBAL"
        settingsStore.setFontScope(scope)
        AppLog.i("Font", "字体作用范围：$scope")
        snack = if (scope == "GLOBAL") "字体已作用于整个应用" else "字体仅作用于歌词"
    }

    fun clearLyricFont() = viewModelScope.launch {
        FontManager.clear()
        settingsStore.setLyricFont("", "")
        snack = "已恢复系统默认字体"
    }
    fun setVideoAspect(v: VideoAspect) = viewModelScope.launch {
        settingsStore.setVideoAspect(v)
        service?.setVideoAspect(v)
        snack = if (v.isFill) "已铺满裁剪，竖屏视频会裁掉两侧" else "已自适应，横屏 16:9 / 竖屏 9:16 自动识别"
    }
    fun setBiliVideoMode(v: Boolean) = viewModelScope.launch {
        settingsStore.setBiliVideoMode(v)
        // 音频/视频用的不是同一条直链，切换时清掉缓存，下次点歌重新取流。
        resolvedCache.clear()
        videoPairCache.clear()
        videoCombinedCache.clear()
        snack = if (v) "B站视频画面已开启，重新点歌生效" else "已切回纯音频模式"
    }
    fun loadMoreSearch() {
        if (searchVisibleCount < searchResults.size) searchVisibleCount += settings.value.pageSize
    }
    /** 播放页的 SurfaceView 直接绑到同进程的 Media3 播放器。 */
    fun attachVideoSurface(sv: android.view.SurfaceView) { service?.attachVideoSurface(sv) }
    fun clearVideoSurface() { service?.clearVideoSurface() }

    // ---- 用户导入的公开音源 ----
    /** 导入 LX / 洛雪音源脚本：在 WebView 运行时里真正执行，验证 inited 后保存。 */
    private fun importLxScript(text: String, displayName: String) = viewModelScope.launch {
        sourceImport = SourceImportState.running(0.45f, "初始化脚本运行时（WebView）")
        val result = withContext(Dispatchers.IO) {
            runCatching { lxHost.load(text, timeoutMs = 18_000) }.getOrElse { e -> Result.failure(e) }
        }
        val init = result.getOrNull()
        if (init == null) {
            sourceImport = SourceImportState.done(false,
                "脚本装载失败：${(result.exceptionOrNull()?.message ?: lxHost.lastError ?: "未知原因").take(160)}")
            return@launch
        }
        sourceImport = SourceImportState.running(0.82f, "写入音源库")
        delay(80)
        val m = LxSourceStore.meta(text)
        val name = m["name"]?.take(40)?.ifBlank { null }
            ?: displayName.substringAfterLast('/').substringBeforeLast('.', "LX 音源")
        val id = "lx_" + (name + m["version"].orEmpty()).hashCode().toString().replace("-", "n")
        val src = LxScriptSource(
            id = id,
            name = name,
            version = m["version"].orEmpty(),
            author = m["author"].orEmpty(),
            homepage = m["homepage"].orEmpty().ifBlank { m["repository"].orEmpty() },
            description = m["description"].orEmpty(),
            fileName = displayName,
            actions = init.actions.toList(),
            sources = init.sources,
            enabled = true,
        )
        withContext(Dispatchers.IO) { lxStore.save(src, text) }
        lxSources = lxStore.all()
        lxConfig = lxStore.config()
        val caps = if (init.sources.isEmpty()) "未声明音源" else init.sources.values.joinToString("、")
        sourceImport = SourceImportState.done(true,
            "已载入洛雪脚本「$name」${m["version"]?.let { " $it" }.orEmpty()}；支持：$caps；动作：${init.actions.joinToString("、").ifBlank { "无" }}")
    }

    fun removeLxSource(id: String) = viewModelScope.launch {
        withContext(Dispatchers.IO) { lxStore.remove(id) }
        lxSources = lxStore.all()
        sourceImport = SourceImportState.done(true, "已移除该脚本音源；当前运行时将在下次启动重新装载")
    }

    fun setLxConfig(enabled: Boolean, source: String, quality: String) = viewModelScope.launch {
        val c = LxSourceStore.Config(enabled, source, quality)
        withContext(Dispatchers.IO) { lxStore.setConfig(c) }
        lxConfig = c
        if (enabled) {
            sourceImport = SourceImportState.running(0.5f, "装载脚本音源")
            val script = withContext(Dispatchers.IO) { lxStore.activeScript() }
            if (script != null) {
                val r = withContext(Dispatchers.IO) { runCatching { lxHost.load(script) }.getOrNull() }
                sourceImport = SourceImportState.done(r?.isSuccess == true,
                    if (r?.isSuccess == true) "脚本音源已启用" else "脚本装载失败：${r?.exceptionOrNull()?.message?.take(120) ?: "未知原因"}")
            } else {
                sourceImport = SourceImportState.done(false, "还没有导入脚本音源")
            }
        } else {
            sourceImport = SourceImportState.done(true, "脚本音源已停用；现有音源不受影响")
        }
    }

    /**
     * 调用 LX 脚本的 musicUrl 动作取直链。
     *
     * 官方协议里脚本只声明 musicUrl、不提供搜索，因此这里把 NovaBeat 搜索到的 Track
     * 映射成洛雪体系的 musicInfo（songmid / name / singer / source），由脚本补链。
     * songmid 用平台原始 id：网易云数字 id 最可靠；其它平台用清洗后的曲名兜底，
     * 脚本取不到时会返回失败，自动回退到现有音源链路，不会卡住播放。
     */
    private suspend fun scriptResolve(track: Track): List<String> {
        val active = lxStore.active() ?: return emptyList()
        if (!active.actions.contains("musicUrl")) return emptyList()
        val cfg = lxStore.config()
        val source = when (track.source) {
            MusicSource.NETEASE -> "wy"
            MusicSource.BACKUP -> cfg.defaultSource.takeIf { it != "wy" } ?: "tx"
            else -> cfg.defaultSource
        }
        val songmid = track.id
            .removePrefix("netease_").removePrefix("backup|").removePrefix("bili_")
            .substringBefore('|').trim()
            .ifBlank { track.title }
        val musicInfo = JSONObject()
            .put("songmid", songmid)
            .put("name", track.title)
            .put("singer", track.artist)
            .put("album", track.album)
            .put("source", source)
            .put("interval", (track.durationMs / 1000).toString())
            .put("picUrl", track.coverUrl)
        val data = JSONObject()
            .put("source", source)
            .put("action", "musicUrl")
            .put("info", JSONObject().put("type", cfg.quality).put("musicInfo", musicInfo))
        val raw = lxHost.request(data.toString(), timeoutMs = 12_000) ?: return emptyList()
        return runCatching {
            val t = raw.trim()
            val quote = '"'.toString()
            val out: List<String> = when {
                t.startsWith(quote) -> {
                    val v = JSONObject("{" + quote + "v" + quote + ":" + t + "}").optString("v")
                    if (v.startsWith("http")) listOf(v) else emptyList()
                }
                t.startsWith("{") -> {
                    val j = JSONObject(t)
                    val u = j.optString("url").ifBlank { j.optString("musicUrl") }
                        .ifBlank { j.optString("data") }
                    if (u.startsWith("http")) listOf(u) else emptyList()
                }
                t.startsWith("http") -> listOf(t.removeSuffix(quote))
                else -> emptyList()
            }
            out
        }.getOrDefault(emptyList()).filter { it.startsWith("http") }
    }

    /**
     * 导入音源配置：.json 严格 JSON，.js 走声明式 JS 规范化（不执行脚本）。
     * 读取、解析、校验、写入四个阶段都有可见进度与明确结果，失败不再静默。
     */
    fun importCustomSourceFromUri(uri: Uri, displayName: String = "") = viewModelScope.launch {
        sourceImport = SourceImportState.running(0.08f, "读取文件")
        val text = withContext(Dispatchers.IO) { readDocument(uri) }
        delay(90)
        if (text.isBlank()) {
            sourceImport = SourceImportState.done(false, "文件是空的，或没有读取权限")
            return@launch
        }
        sourceImport = SourceImportState.running(0.38f, "解析配置")
        delay(90)
        val outcome = withContext(Dispatchers.Default) { JsConfigParser.toJson(text) }
        if (outcome.json == null) {
            // 不是声明式配置：尝试按 LX Music 自定义源脚本装载。
            if (LxSourceStore.looksLikeLx(text)) {
                importLxScript(text, displayName)
                return@launch
            }
            sourceImport = SourceImportState.done(false, outcome.reason)
            return@launch
        }
        val src = withContext(Dispatchers.Default) { CustomSource.fromJson(outcome.json!!) }
        sourceImport = SourceImportState.running(0.66f, "校验字段")
        delay(90)
        if (src == null || src.search.isBlank()) {
            sourceImport = SourceImportState.done(false, "配置缺少 search 字段，或字段值不是 http(s) 地址")
            return@launch
        }
        if (!src.search.startsWith("http")) {
            sourceImport = SourceImportState.done(false,
                "search 要以 http(s) 开头，并用 {query} 占位关键词；当前是「${src.search.take(40)}」")
            return@launch
        }
        sourceImport = SourceImportState.running(0.86f, "写入音源库")
        delay(90)
        val named = if (src.name == "自定义音源" && displayName.isNotBlank())
            src.copy(name = displayName.substringAfterLast('/').substringBeforeLast('.', displayName))
        else src
        library.saveCustomSource(named)
        customSources = library.customSources()
        sourceImport = SourceImportState.done(true,
            "已导入「${named.name}」" + if (displayName.endsWith(".js", true)) "（.js 声明式配置，未执行脚本）" else "")
    }

    /** 手动添加：用默认字段映射，适合返回 {data:[{name,singer,pic,music}]} 的接口。 */
    fun addCustomSource(name: String, search: String, referer: String = "") = viewModelScope.launch {
        if (search.isBlank() || !search.startsWith("http")) {
            sourceImport = SourceImportState.done(false, "搜索地址要是完整的 http(s) 链接，并用 {query} 占位关键词")
            return@launch
        }
        val src = CustomSource(
            id = "cs_" + System.currentTimeMillis().toString(),
            name = name.trim().ifBlank { "自定义音源" },
            search = search.trim(),
            referer = referer.trim(),
        )
        library.saveCustomSource(src)
        customSources = library.customSources()
        sourceImport = SourceImportState.done(true, "已添加「${src.name}」")
    }

    fun removeCustomSource(id: String) = viewModelScope.launch {
        library.removeCustomSource(id)
        customSources = library.customSources()
        sourceImport = SourceImportState.done(true, "已移除该音源")
    }

    fun customSourceTemplate(): String = CustomSourceApi.template()

    // ---- 用户导入的本机音频文件 ----
    fun importLocalFiles(uris: List<Uri>) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        val resolver = getApplication<Application>().contentResolver
        val added = mutableListOf<Track>()
        val total = uris.size.coerceAtLeast(1)
        uris.forEachIndexed { idx, uri ->
            sourceImport = SourceImportState.running(
                0.05f + 0.85f * idx / total, "读取本地音频 ${idx + 1}/$total")
            runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            var name = uri.lastPathSegment.orEmpty()
            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) name = c.getString(0).orEmpty()
                }
            }
            val title = name.substringAfterLast('/').substringBeforeLast('.', name).ifBlank { "本地音频" }
            added += Track(
                id = "file|${uri.toString().hashCode()}",
                title = title,
                artist = "",
                url = uri.toString(),
                source = MusicSource.LOCAL,
                isLocal = true,
            )
            library.addImportedTrack(added.last())
            if (idx % 4 == 0) delay(60)
        }
        localTracks = (localTracks + added).distinctBy { it.id }
        sourceImport = SourceImportState.done(true, "已导入 ${added.size} 个本地音频文件，可在音乐库播放")
    }

    fun removeImportedTrack(id: String) = viewModelScope.launch {
        library.removeImportedTrack(id)
        localTracks = localTracks.filterNot { it.id == id }
        snack = "已从曲库移除（文件本身未删除）"
    }

    // ---- BV 号 / 收藏夹导入与自定义池 ----
    private fun encodePoolTracks(list: List<Track>): String {
        val arr = org.json.JSONArray()
        list.forEach { t ->
            arr.put(org.json.JSONObject()
                .put("id", t.id).put("title", t.title).put("artist", t.artist)
                .put("album", t.album).put("cover", t.coverUrl)
                .put("url", t.url).put("dur", t.durationMs)
                .put("src", t.source.name).put("lyric", t.lyric))
        }
        return arr.toString()
    }

    private fun parsePoolTracks(raw: String): List<Track> = runCatching {
        val arr = org.json.JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val src = runCatching { MusicSource.valueOf(o.optString("src")) }
                .getOrDefault(MusicSource.LOCAL)
            Track(id = o.optString("id"), title = o.optString("title"),
                artist = o.optString("artist"), album = o.optString("album"),
                coverUrl = o.optString("cover"), url = o.optString("url"),
                durationMs = o.optLong("dur", 0L), source = src,
                lyric = o.optString("lyric"))
        }.filter { it.id.isNotBlank() }
    }.getOrDefault(emptyList())

    /** 粘贴 BV 号、BV 链接、收藏夹链接（fid/media_id）或纯数字 ID。 */
    fun importBiliList(raw: String) = viewModelScope.launch {
        val parsed = music.biliParseImport(raw)
        if (parsed == null) {
            snack = "没识别出 BV 号或收藏夹 ID：粘贴 BV 开头 12 位，或带 fid= 的链接"
            return@launch
        }
        biliImportBusy = true
        val cookie = settingsStore.settings.first().biliCookie
        val list = withTimeoutOrNull(13_000) {
            if (parsed.first == "bv") music.biliByBvid(parsed.second, cookie)
            else music.biliFavorites(parsed.second, cookie)
        }.orEmpty()
        biliImportBusy = false
        biliImportResults = list
        biliImportSelected = list.map { it.id }.toSet()
        AppLog.i("BILI", "导入 ${parsed.first}=${parsed.second} → ${list.size} 条")
        snack = if (list.isEmpty()) "没读到内容：收藏夹可能需要登录 Cookie，或该 BV 已失效"
            else "展开 ${list.size} 条，可逐条勾选后加入推荐池 / 队列"
    }

    fun toggleBiliImport(id: String) {
        val m = biliImportSelected.toMutableSet()
        if (!m.add(id)) m.remove(id)
        biliImportSelected = m
    }

    fun addBiliImportToPool() = viewModelScope.launch {
        val chosen = biliImportResults.filter { it.id in biliImportSelected }
        if (chosen.isEmpty()) { snack = "先勾选要加入的条目"; return@launch }
        val old = parsePoolTracks(settingsStore.settings.first().customPoolTracksJson)
        settingsStore.setCustomPoolTracksJson(encodePoolTracks((old + chosen).distinctBy { it.id }))
        settingsStore.setCustomPoolEnabled(true)
        snack = "已加入自定义推荐池 ${chosen.size} 条"
        refreshRecommendations(force = true, user = true)
    }

    fun addBiliImportToQueue() {
        val chosen = biliImportResults.filter { it.id in biliImportSelected }
        if (chosen.isEmpty()) { snack = "先勾选要播放的条目"; return }
        playTrack(chosen.first(), chosen)
        snack = "已把 ${chosen.size} 条加入播放队列"
    }

    fun clearCustomPool() = viewModelScope.launch {
        settingsStore.setCustomPoolTracksJson("")
        snack = "自定义推荐池里的导入曲目已清空"
        refreshRecommendations(force = true, user = true)
    }

    // ---- 搜索 ----
    fun search(keyword: String = query) {
        val k = keyword.trim(); if (k.isEmpty()) return
        query = k
        viewModelScope.launch {
            searching = true
            val t0 = System.currentTimeMillis()
            AppLog.i(AppLog.Tag.SEARCH, "开始搜索「$k」音源=${selectedSource?.name ?: "全部"}")
            try {
                library.addSearch(k); searchHistory = library.searchHistory()
                val s = settingsStore.settings.first()
                // BV 号直达：不走关键词检索，直接把该视频的全部分 P 展开成列表。
                val bv = BilibiliApi.BV.find(k)?.value
                val results = if (bv != null &&
                    (selectedSource == null || selectedSource == MusicSource.BILIBILI)) {
                    AppLog.i(AppLog.Tag.SEARCH, "BV 直达 $bv，展开分 P")
                    withTimeoutOrNull(10_000) {
                        runCatching { music.biliByBvid(bv, s.biliCookie) }.getOrDefault(emptyList())
                    }.orEmpty()
                } else when (searchTarget) {
                    SearchTarget.PODCAST, SearchTarget.HOST -> emptyList()
                    else -> when (selectedSource) {
                        // 只导入了 LX 脚本时，customSources 为空：脚本只补直链、不提供搜索，
                        // 所以用内置音源检索，播放时再由脚本 musicUrl 参与取流。
                        MusicSource.CUSTOM -> {
                            val declared = music.searchCustom(customSources, k)
                            val plugin = runCatching { mfApi.search(k) }.getOrDefault(emptyList())
                            val builtIn = if (declared.isEmpty() && plugin.isEmpty())
                                runCatching { music.search(null, k, s) }.getOrDefault(emptyList())
                            else emptyList()
                            (declared + plugin + builtIn).distinctBy { it.id }
                        }
                        MusicSource.MUSICFREE -> {
                            val plugin = runCatching { mfApi.search(k) }.getOrDefault(emptyList())
                            // 插件整体不可用时，不让用户面对空列表：用内置音源补一批可播曲目。
                            if (plugin.isNotEmpty()) plugin
                            else {
                                AppLog.w("SEARCH", "插件返回空，回落内置音源补搜「$k」")
                                runCatching { music.search(null, k, s) }.getOrDefault(emptyList())
                            // 不能改成 NETEASE：这里混着 B站 / 备用 / 本地结果，
                            // 改了 source 会用错 id 去解析，正是「搜得到却放不了」的主因。
                            }
                        }
                        null -> (music.search(null, k, s) + music.searchCustom(customSources, k)
                            + runCatching { mfApi.search(k) }.getOrDefault(emptyList())
                            + (if (s.ytCookie.isNotBlank()) runCatching<List<Track>> { music.search(MusicSource.YOUTUBE, k, s) }.getOrDefault(emptyList()) else emptyList<Track>())
                            + (if (s.serverUrl.isNotBlank()) runCatching<List<Track>> { music.search(MusicSource.SERVER, k, s) }.getOrDefault(emptyList()) else emptyList<Track>()))
                            .distinctBy { it.id }
                        else -> music.search(selectedSource, k, s)
                    }
                }
                searchResults = results
                searchVisibleCount = s.pageSize
                AppLog.i(AppLog.Tag.SEARCH,
                    "「$k」source=${selectedSource?.name ?: "全部"} → ${results.size} 条，耗时 ${System.currentTimeMillis() - t0}ms；已装插件 ${mfPlugins.size} 个")
                if (results.isEmpty()) snack = when (selectedSource) {
                    MusicSource.MUSICFREE -> if (mfPlugins.isEmpty())
                        "还没有装好插件：去设置里导入订阅，再跑一次「连接测试」"
                    else "插件没返回结果：去设置跑「连接测试」，或导出 .log 看具体失败环节"
                    MusicSource.CUSTOM -> "自定义音源没返回结果：检查配置地址，或跑「连接测试」"
                    else -> "没有搜到内容，检查网络、换个关键词或切换音源"
                }
                else {
                    enrichCovers(k, results, s)
                    // 点开即播：结果一出来就后台把前 12 条的真实直链取好，
                    // 点歌时 playTrack 命中 direct / resolvedCache，零网络等待直接出声。
                    // 并发限 4，避免一次搜索打出几十个请求被平台限流。
                    val need = results.filter { !playableDirect(it) }.take(12)
                    if (need.isNotEmpty()) {
                    prefetchJob?.cancel()
                    prefetchJob = viewModelScope.launch {
                        val sem = Semaphore(3)
                        val pre = coroutineScope {
                            need.map { t -> async {
                                sem.withPermit {
                                    val u = withTimeoutOrNull(6_000) {
                                        when (t.source) {
                                            MusicSource.MUSICFREE -> runCatching { mfApi.preResolve(t) }.getOrDefault(t).url
                                            MusicSource.CUSTOM -> runCatching {
                                                music.resolveCustom(t.copy(url = ""), customSources)
                                            }.getOrDefault(emptyList()).firstOrNull().orEmpty()
                                            else -> runCatching {
                                                music.resolveUrls(t.copy(url = ""), s)
                                            }.getOrDefault(emptyList()).firstOrNull().orEmpty()
                                        }
                                    }.orEmpty()
                                    t.id to u
                                }
                            } }.awaitAll()
                        }
                        pre.forEach { (id, u) ->
                            if (u.isNotBlank() && urlKey(u) !in failedUrls) resolvedCache[id] = listOf(u)
                        }
                        val byId = pre.toMap()
                        searchResults = searchResults.map { t ->
                            byId[t.id]?.takeIf { it.isNotBlank() }?.let { t.copy(url = it) } ?: t
                        }
                        AppLog.i(AppLog.Tag.SEARCH,
                            "预取直链 ${pre.count { it.second.isNotBlank() }}/${pre.size} 条：列表内点歌可直接起播")
                    }
                    }
                }
            } finally { searching = false }
        }
    }
    /** 网易云搜索结果常缺 picUrl，异步补封面后原地更新列表，不虚构封面图。 */
    private fun enrichCovers(keyword: String, results: List<Track>, s: UserSettings) = viewModelScope.launch {
        // 并行补齐，避免 12 个串行请求长时间占住 IO 线程、拖慢随后的点歌解析。
        val found = coroutineScope {
            results.take(12).mapIndexed { i, t ->
                async {
                    if (t.coverUrl.isBlank()) {
                        val c = runCatching { music.cover(t, s) }.getOrDefault("")
                        if (c.isNotBlank()) i to c else null
                    } else null
                }
            }.awaitAll().filterNotNull()
        }
        if (found.isEmpty() || query != keyword) return@launch
        val updated = results.toMutableList()
        found.forEach { (i, c) -> if (i < updated.size) updated[i] = updated[i].copy(coverUrl = c) }
        searchResults = updated
    }

    fun clearSearchHistory() = viewModelScope.launch { library.clearSearch(); searchHistory = emptyList() }
    fun removeSearch(word: String) = viewModelScope.launch { library.removeSearch(word); searchHistory = library.searchHistory() }

    // ---- 本地音乐 ----
    fun scanLocal() = viewModelScope.launch {
        loading = true
        val folders = settingsStore.settings.first().libraryFolders
        val scanned = withContext(Dispatchers.IO) { music.scanLocal(folders) }
        val imported = library.importedTracks()
        localTracks = (scanned + imported).distinctBy { it.id }
        if (localTracks.isEmpty()) {
            snack = if (folders.isEmpty()) "没有扫描到本地音频，确认已授权且设备里有音乐文件"
            else "所选文件夹里没有找到音频文件，可在设置里换一个目录"
        }
        loading = false
    }

    /** 播放报 Source error / 403 / 404 时，自动按曲名换一批备用链接重试一次。 */
    private fun handlePlaybackError(message: String) {
        val track = currentTrack
        // 本地文件失败只能靠重新授权/重新扫描恢复，按曲名去网上换源只会播成另一首歌。
        if (track != null && (track.isLocal || track.source == MusicSource.LOCAL)) {
            playbackError = "本地文件无法读取：可能已被移动/删除，或文件夹授权已失效"
            snack = "本地文件读不到：去设置重新授权文件夹，或在音乐库点「扫描本地」"
            service?.resetAfterError()
            AppLog.w(AppLog.Tag.PLAYBACK, "本地播放失败，不按曲名换源：${track.id}")
            return
        }
        val retryable = message.contains("播放失败", false) ||
            message.contains("音源拒绝", false) || message.contains("失效", false) ||
            message.contains("403", false) || message.contains("404", false) ||
            message.contains("Source error", true)
        if (track == null || !retryable || !fallbackTried.add(track.id)) {
            playbackError = message
            snack = message
            service?.resetAfterError()
            return
        }
        // 先把已经试过且失败的候选记下来，换源时别再拿回同一条坏链。
        service?.failedCandidates()?.let { list -> failedUrls.addAll(list.map { urlKey(it) }) }
        playbackError = message
        snack = "播放失败，正在尝试自动换源…"
        AppLog.w(AppLog.Tag.PLAYBACK, "${track.title}（${track.id}）播放失败，开始换源：$message")
        viewModelScope.launch {
            val st = settingsStore.settings.first()
            // B站 CDN 403 时先降档重取官方流：4K/Hi-Res 稿件的 mcdn / edge 镜像常被拒，
            // fnval=0 qn=64/16 的低码率 durl 或 upos 主站 backup 往往还能播。
            // 旧版直接跳到「按曲名换源」，拿不到视频轨，于是换源无果 + 全屏黑。
            if (track.source == MusicSource.BILIBILI &&
                (message.contains("403") || message.contains("Source error", true))) {
                val fresh = runCatching { music.biliStreamSet(track.id, st.biliCookie) }.getOrNull()
                val item = PlayItem(track.id, track.title, track.artist,
                    effectiveCover(track, st.hideCover), track.durationMs, false)
                if (fresh != null) {
                    val goodCombined = fresh.combined.filter { urlKey(it) !in failedUrls }
                    if (goodCombined.isNotEmpty()) {
                        AppLog.i(AppLog.Tag.PLAYBACK,
                            "403 降档重取：${track.id} 合并流 ${goodCombined.size} 条候选")
                        videoCombinedCache[track.id] = goodCombined
                        videoPairCache.remove(track.id)
                        resolvedCache[track.id] = goodCombined
                        playbackError = null
                        snack = "已切换低码率/主站线路，正在恢复播放"
                        playOrPending(item, goodCombined)
                        return@launch
                    }
                    val pairs = fresh.pairs().filter { urlKey(it.first) !in failedUrls }
                    if (pairs.isNotEmpty()) {
                        AppLog.i(AppLog.Tag.PLAYBACK,
                            "403 降档重取：${track.id} dash ${pairs.size} 组候选")
                        videoPairCache[track.id] = pairs
                        videoCombinedCache.remove(track.id)
                        playbackError = null
                        snack = "已切换低码率/主站线路，正在恢复播放"
                        playOrPendingPair(item, pairs.map { it.first }.distinct(),
                            pairs.map { it.second }.distinct())
                        return@launch
                    }
                }
            }
            val urls = withTimeoutOrNull(7_000) {
                runCatching { music.resolveByQuery(track.title, track.artist, st) }.getOrDefault(emptyList())
            }.orEmpty()
            val pluginUrls = if (urls.isEmpty())
                runCatching { mfApi.resolve(track.copy(url = "")) }.getOrDefault(emptyList()) else emptyList()
            val finalUrls = (urls.ifEmpty { pluginUrls })
                .map { it.trim() }
                .filter { it.isNotBlank() && urlKey(it) !in failedUrls }
                .distinct()
            resolvedCache.remove(track.id)
            if (finalUrls.isEmpty()) {
                // 不让播放器停在错误态：复位成「可重播」，并给一个真正能点的重试入口。
                service?.resetAfterError()
                playbackError = "这首暂时没有可播链接"
                snack = "已自动换源仍无可播链接：点播放页「重试」，或换个音源 / 填 Cookie"
                AppLog.w("PLAYBACK", "${track.id} 换源无果，已复位等待重试")
                return@launch
            }
            resolvedCache[track.id] = finalUrls
            playbackError = null
            snack = "已自动换源，正在恢复播放"
            AppLog.i("PLAYBACK", "${track.id} 换源拿到 ${finalUrls.size} 条候选，重新起播")
            playOrPending(
                PlayItem(track.id, track.title, track.artist,
                    effectiveCover(track, settingsStore.settings.first().hideCover), track.durationMs, false),
                finalUrls,
            )
        }
    }

    /** 用户在播放页点「重试」：清掉坏链与一次性标记，重新解析起播。 */
    fun retryCurrent() {
        val track = currentTrack ?: return
        resolvedCache.remove(track.id)
        videoPairCache.remove(track.id)
        videoCombinedCache.remove(track.id)
        fallbackTried.remove(track.id)
        playbackError = null
        AppLog.i("PLAYBACK", "用户手动重试 ${track.id}")
        // 本地曲目必须保留原 URI：清空会走网络解析通道按曲名搜歌，
        // 把「鱼」换成 21 条网络候选，既货不对板也依旧无声。
        val retry = if (track.isLocal || track.source == MusicSource.LOCAL) track
        else track.copy(url = "")
        playTrack(retry, queue, preserveRepeat = true)
    }

    // ---- 音乐播放 ----
    fun playTrack(
        track: Track,
        list: List<Track> = searchResults.ifEmpty { localTracks },
        fromRecommend: Boolean = false,
        preserveRepeat: Boolean = false,
    ) {
        // 用户主动点歌优先级最高：停掉后台直链预取，别让几十个探测请求堵住这一次起播。
        prefetchJob?.cancel()
        pendingDashPairs = emptyList()
        viewModelScope.launch {
            // 用户主动点歌就允许再次换源，不再被上一轮的「只试一次」永久拦住。
            fallbackTried.remove(track.id)
            playbackError = null
            if (!preserveRepeat && !repeatUserOverride) {
                val r = if (fromRecommend) RepeatMode.OFF else RepeatMode.ALL
                repeat = r
                service?.setRepeat(r)
            }
            // 本地文件：URI 本身就是播放源，绝不进四通道网络解析，也不查坏链缓存。
            // 这是「本地音乐无法播放」的第二处根因（第一处在 PlaybackService.play）。
            if (track.isLocal || track.source == MusicSource.LOCAL) {
                val localUrl = track.url.trim()
                if (localUrl.isNotBlank() &&
                    (localUrl.startsWith("content://") || localUrl.startsWith("file://"))) {
                    queue = list.ifEmpty { listOf(track) }
                    queueIndex = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                    currentEpisode = null
                    resolvedCache.remove(track.id)
                    failedUrls.remove(localUrl)
                    startPlayback(track, listOf(localUrl))
                    AppLog.i(AppLog.Tag.PLAYBACK, "本地直链起播：${track.id}")
                    return@launch
                }
                playbackError = "本地文件位置已失效，请重新扫描音乐库或重新授权文件夹"
                snack = playbackError
                AppLog.w(AppLog.Tag.PLAYBACK, "本地曲目缺少可用 URI：${track.id}")
                return@launch
            }
            queue = list.ifEmpty { listOf(track) }
            queueIndex = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            currentEpisode = null
            val wantVideo = _settings.value.biliVideoMode && track.source == MusicSource.BILIBILI
            val direct = track.url.takeIf {
                it.startsWith("http") || it.startsWith("content://") || it.startsWith("file://")
            }
            val cached = resolvedCache[track.id]
            // 缓存/直链里若全是已失败的地址，不再直接起播，而是继续往下重新解析。
            val directOk = direct?.takeIf { urlKey(it) !in failedUrls }
            val cachedOk = cached?.filter { urlKey(it) !in failedUrls }?.takeIf { it.isNotEmpty() }
            if (wantVideo) {
                // 视频模式绝不复用纯音频缓存/直链，否则 SurfaceView 收不到视频轨 → 整屏黑。
                videoCombinedCache[track.id]?.filter { urlKey(it) !in failedUrls }
                    ?.takeIf { it.isNotEmpty() }?.let {
                        pendingDashPairs = emptyList()
                        AppLog.i(AppLog.Tag.PLAYBACK, "命中视频合并流缓存：${track.id}")
                        startPlayback(track, it)
                        return@launch
                    }
                videoPairCache[track.id]?.filter { urlKey(it.first) !in failedUrls }
                    ?.takeIf { it.isNotEmpty() }?.let {
                        pendingDashPairs = it
                        AppLog.i(AppLog.Tag.PLAYBACK, "命中 dash 分离流缓存：${track.id}，${it.size} 组")
                        startPlayback(track, it.map { p -> p.second }.distinct())
                        return@launch
                    }
            } else if (directOk != null || cachedOk != null) {
                startPlayback(track, directOk?.let { listOf(it) } ?: cachedOk!!)
                return@launch
            }
            resolvedCache.remove(track.id)
            // 解析通道遇到「track.url 是 http」会直接把旧坏链原样返回，
            // 所以统一用一个清空 url 的副本去重新取流。
            val probe = track.copy(url = "")
            if (track.source == MusicSource.MUSICFREE) {
                resolving = true; resolvingId = track.id
                val mf = withTimeoutOrNull(9_000) {
                    runCatching { mfApi.resolve(probe) }.getOrDefault(emptyList())
                }.orEmpty()
                resolving = false; resolvingId = null
                if (mf.isEmpty()) {
                    snack = "插件没有返回播放地址：该曲目可能受平台规则限制，换个插件或音源试试"
                    return@launch
                }
                val good = mf.map { it.trim() }
                    .filter { it.isNotBlank() && urlKey(it) !in failedUrls }.distinct()
                if (good.isEmpty()) {
                    snack = "插件返回的地址刚失败过，点「重试」或换个插件"
                    playbackError = "这首暂时没有可播链接"
                    return@launch
                }
                resolvedCache[track.id] = good
                startPlayback(track, good)
                return@launch
            }
            if (track.source == MusicSource.CUSTOM) {
                resolving = true; resolvingId = track.id
                val custom = withTimeoutOrNull(7_000) {
                    runCatching { music.resolveCustom(probe, customSources) }.getOrDefault(emptyList())
                }.orEmpty()
                resolving = false; resolvingId = null
                if (custom.isEmpty()) {
                    snack = "自定义音源没返回播放地址：检查取流模板或搜索结果的 url 字段"
                    return@launch
                }
                val good = custom.map { it.trim() }
                    .filter { it.isNotBlank() && urlKey(it) !in failedUrls }.distinct()
                if (good.isEmpty()) {
                    snack = "自定义音源返回的地址刚失败过，点「重试」或检查配置"
                    playbackError = "这首暂时没有可播链接"
                    return@launch
                }
                resolvedCache[track.id] = good
                startPlayback(track, good)
                return@launch
            }
            // 两个解析通道并行，取第一个非空结果；总预算 9 秒，不再串行等满 26 秒。
            resolving = true; resolvingId = track.id
            val s = settingsStore.settings.first()
            val urls = withTimeoutOrNull(7_000) {
                val a = async {
                    // 视频模式用合并流（fnval=0，有画面也有声音），纯音频模式用 dash.audio。
                    if (track.source == MusicSource.BILIBILI && s.biliVideoMode) {
                        // 一次拿全多档 playurl 的 durl / dash.video / dash.audio + 所有 backup，
                        // 按 upos 主站优先排序。旧版只取第一条 URL，其余全是 mcdn/edge 镜像 → CDN 403。
                        val st = runCatching { music.biliStreamSet(probe.id, s.biliCookie) }.getOrNull()
                        when {
                            st == null -> emptyList()
                            st.combined.isNotEmpty() -> {
                                videoCombinedCache[probe.id] = st.combined
                                videoPairCache.remove(probe.id)
                                AppLog.i(AppLog.Tag.PLAYBACK,
                                    "视频合并流 ${st.combined.size} 条候选（upos 主站优先）")
                                st.combined
                            }
                            st.videoPair() != null -> {
                                // 返回非空音频，避免 select 被「按曲名换源 / 插件」的纯音频通道抢走，
                                // 否则 SurfaceView 又收不到视频轨 → 整屏黑。
                                pendingDashPairs = st.pairs()
                                videoPairCache[probe.id] = st.pairs()
                                videoCombinedCache.remove(probe.id)
                                AppLog.i(AppLog.Tag.PLAYBACK,
                                    "durl 为空，dash 分离流 ${pendingDashPairs.size} 组候选")
                                st.audio.take(6)
                            }
                            else -> emptyList()
                        }
                    }
                    else
                        runCatching { music.resolveUrls(probe, s) }.getOrDefault(emptyList())
                }
                val b = async { runCatching { music.resolveByQuery(track.title, track.artist, s) }.getOrDefault(emptyList()) }
                val c = async { runCatching { scriptResolve(probe) }.getOrDefault(emptyList()) }
                val d = async { runCatching { mfApi.resolve(probe) }.getOrDefault(emptyList()) }
                try {
                    if (s.biliVideoMode && track.source == MusicSource.BILIBILI) {
                        // 视频取流要打 2~4 次 playurl，常比「按曲名换源 / 插件」慢。
                        // 旧 select 会被更快的纯音频通道抢走 → 有声音无画面。
                        // 视频模式必须等视频通道先出结果，空了才允许音频兜底。
                        val v = runCatching { a.await() }.getOrDefault(emptyList())
                        if (v.isNotEmpty()) v
                        else {
                            AppLog.w(AppLog.Tag.PLAYBACK, "视频流未取到，退回音频兜底：${track.id}")
                            listOf(b, c, d)
                                .map { x -> runCatching { x.await() }.getOrDefault(emptyList()) }
                                .firstOrNull { it.isNotEmpty() } ?: emptyList()
                        }
                    } else {
                        val first = select<List<String>> { a.onAwait { it }; b.onAwait { it }; c.onAwait { it }; d.onAwait { it } }
                        if (first.isNotEmpty()) first
                        else listOf(a, b, c, d)
                            .map { x -> runCatching { x.await() }.getOrDefault(emptyList()) }
                            .firstOrNull { it.isNotEmpty() } ?: emptyList()
                    }
                } finally { a.cancel(); b.cancel(); c.cancel(); d.cancel() }
            }.orEmpty()
            resolving = false; resolvingId = null
            if (urls.isEmpty()) {
                snack = "取不到播放链接：版权受限或接口不可用。可切换音源、填写 Cookie，或换备用平台"
                return@launch
            }
            val good = urls.map { it.trim() }
                .filter { it.isNotBlank() && urlKey(it) !in failedUrls }.distinct()
            if (good.isEmpty()) {
                snack = "取到的播放地址刚失败过，点播放页「重试」或换个音源"
                playbackError = "这首暂时没有可播链接"
                return@launch
            }
            if (!wantVideo) resolvedCache[track.id] = good
            startPlayback(track, good)
        }
    }

    /** 拿到直链后立刻起播；封面、最近播放、歌词一律后台补，任何网络请求都不阻塞出声。 */
    private fun startPlayback(track: Track, urls: List<String>) {
        // 列表里点歌立刻展开全屏播放页。showMusicPlayer 在容器转场里的优先级高于
        // showSearch，退出播放页会自然回到搜索结果，不需要 closeSearch。
        showMusicPlayer = true
        // 起播链路只做内存赋值 + 一次服务调用，没有 suspend 网络请求。
        currentTrack = track.copy(url = urls.first())
        AppLog.i(AppLog.Tag.PLAYBACK,
            "起播 ${track.title} / ${track.source.label}，${urls.size} 条候选")
        val gen = ++lyricGeneration
        lyrics = ""
        AppLog.d(AppLog.Tag.PLAYBACK, "歌词代次 → $gen（${track.title}）")
        // 非视频模式立刻解绑画面，避免上一首 B站视频残留在 SurfaceView 上。
        if (track.source != MusicSource.BILIBILI || !settings.value.biliVideoMode) clearVideoSurface()
        val item = PlayItem(track.id, track.title, track.artist,
            effectiveCover(track, _settings.value.hideCover), track.durationMs, false)
        val pairs = pendingDashPairs
        pendingDashPairs = emptyList()
        if (pairs.isNotEmpty()) {
            playOrPendingPair(item, pairs.map { it.first }.distinct(),
                (pairs.map { it.second } + urls).distinct())
            AppLog.i(AppLog.Tag.PLAYBACK, "起播视频合并流：${track.title}，${pairs.size} 组候选")
        } else playOrPending(item, urls)
        viewModelScope.launch {
            val s = settingsStore.settings.first()
            val cover = if (track.coverUrl.isBlank())
                withTimeoutOrNull(4_000) { runCatching { music.cover(track, s) }.getOrDefault("") }.orEmpty()
            else track.coverUrl
            val withCover = track.copy(coverUrl = cover, url = urls.first())
            if (currentTrack?.id == track.id) {
                currentTrack = withCover.copy(url = urls.first())
                if (cover.isNotBlank()) service?.updateCover(cover)
                library.addRecent(withCover); recent = library.recent()
            }
            val manual = runCatching { library.lyricOverride(track.id) }.getOrDefault("")
            if (gen != lyricGeneration || currentTrack?.id != track.id) {
                AppLog.d(AppLog.Tag.PLAYBACK,
                    "丢弃过期歌词：${track.title} gen=$gen 当前=$lyricGeneration")
                return@launch
            }
            var lyricSource = "手动标注"
            val text = if (manual.isNotBlank()) manual
            else {
                // 插件曲目按原始 musicItem 调 getLyric 精确取词，比按曲名猜更可靠。
                val pluginText = if (track.source == MusicSource.MUSICFREE)
                    withTimeoutOrNull(4_000) { runCatching { mfApi.lyric(track) }.getOrDefault("") }.orEmpty()
                else ""
                if (pluginText.isNotBlank()) {
                    lyricSource = "插件精确"
                    pluginText
                } else {
                    lyricSource = "在线匹配"
                    withTimeoutOrNull(8_000) {
                        runCatching { music.lyric(track, s) }.getOrDefault("")
                    }.orEmpty()
                }
            }
            // 关键：网络请求期间用户可能已经切歌，返回后必须再比一次代次。
            if (gen != lyricGeneration || currentTrack?.id != track.id) {
                AppLog.d(AppLog.Tag.PLAYBACK,
                    "丢弃晚到歌词：${track.title} gen=$gen 当前=$lyricGeneration")
                return@launch
            }
            lyrics = text
            AppLog.i(AppLog.Tag.PLAYBACK,
                "歌词就位 ${track.title} 来源=$lyricSource 字数=${text.length}" +
                    if (text.isBlank()) "（无歌词：拒绝错配或接口无词）" else "")
        }
    }

    fun playEpisode(episode: Episode, list: List<Episode> = episodes) {
        val url = if (episode.audioUrl.isBlank()) "" else Http.playable(episode.audioUrl)
        if (url.isBlank()) { snack = "这个单集没有音频地址，检查订阅源是否有效"; return }
        lyricGeneration++
        lyrics = ""
        viewModelScope.launch {
            episodeQueue = list.ifEmpty { listOf(episode) }
            episodeIndex = episodeQueue.indexOfFirst { it.id == episode.id }.coerceAtLeast(0)
            currentTrack = null
            val start = library.progress(episode.id)
            val playUrl = if (podcastRepo.isDownloaded(episode)) podcastRepo.downloadedPath(episode) else url
            currentEpisode = episode
            playOrPending(
                PlayItem(episode.id, episode.title, episode.author, episode.coverUrl, episode.durationMs, true, start),
                listOf(playUrl),
            )
            library.addHistory(episode); history = library.history()
        }
    }

    /** 分享歌曲：只发歌名、艺人与来源文案，不附带音源直链，避免扩散受版权保护的链接。 */
    fun shareTrack(track: Track) {
        val text = buildString {
            append("我在 NovaBeat 听《${track.title}》")
            if (track.artist.isNotBlank()) append(" — ${track.artist}")
            append("\n来自 ${track.source.label}")
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_TITLE, track.title)
        }
        runCatching {
            val chooser = Intent.createChooser(send, "分享歌曲")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            getApplication<Application>().startActivity(chooser)
        }.onFailure { snack = "没有找到可以分享的应用" }
    }

    fun togglePlay() { service?.togglePlayPause() }
    fun next() {
        if (currentEpisode != null && episodeQueue.isNotEmpty()) {
            val i = (episodeIndex + 1) % episodeQueue.size; episodeIndex = i; playEpisode(episodeQueue[i], episodeQueue)
        } else if (queue.isNotEmpty()) {
            val i = if (shuffle) Random.nextInt(queue.size) else (queueIndex + 1) % queue.size
            queueIndex = i; playTrack(queue[i], queue, preserveRepeat = true)
        }
    }
    fun prev() {
        if (currentEpisode != null && episodeQueue.isNotEmpty()) {
            val i = (episodeIndex - 1 + episodeQueue.size) % episodeQueue.size; episodeIndex = i; playEpisode(episodeQueue[i], episodeQueue)
        } else if (queue.isNotEmpty()) {
            val i = (queueIndex - 1 + queue.size) % queue.size; queueIndex = i; playTrack(queue[i], queue, preserveRepeat = true)
        }
    }
    private fun onEnded() {
        // 循环是音乐队列的默认行为；播客单集仍按「播完不自动连下一集」处理。
        if (currentEpisode != null) {
            if (episodeIndex < episodeQueue.size - 1) next()
            return
        }
        when (repeat) {
            RepeatMode.ONE -> { service?.seekTo(0); service?.togglePlayPause() }
            RepeatMode.OFF -> if (queueIndex < queue.size - 1) next()
            RepeatMode.ALL -> next()
        }
    }
    fun seekTo(ms: Long) { service?.seekTo(ms) }
    fun skipBy(delta: Long) { service?.skipBy(delta) }
    fun changeSpeed(v: Float) {
        speed = v; service?.setSpeed(v)
        AppLog.i(AppLog.Tag.SETTINGS, "倍速 → ${v}x")
        viewModelScope.launch { settingsStore.setSpeed(v) }
    }
    fun changeRepeat(v: RepeatMode) {
        repeat = v; repeatUserOverride = true; service?.setRepeat(v)
        AppLog.i(AppLog.Tag.SETTINGS, "循环模式 → $v")
    }
    fun toggleShuffle() {
        shuffle = !shuffle; service?.setShuffle(shuffle)
        AppLog.i(AppLog.Tag.SETTINGS, "随机播放 → $shuffle")
    }
    fun setSleep(minutes: Int) { sleepMinutes = minutes; service?.setSleep(minutes); viewModelScope.launch { settingsStore.setSleep(minutes) } }

    // ---- 收藏 / 歌单 ----
    fun toggleFavorite(track: Track) = viewModelScope.launch {
        val had = favorites.any { it.id == track.id }
        if (had) library.removeFavorite(track.id) else library.addFavorite(track)
        favorites = library.favorites()
        AppLog.i(AppLog.Tag.LIBRARY, "${if (had) "取消收藏" else "收藏"} ${track.title}")
    }
    fun createPlaylist(name: String) = viewModelScope.launch {
        library.savePlaylist(Playlist("pl_${System.currentTimeMillis()}", name.trim().ifBlank { "新歌单" }, trackIds = emptyList()))
        playlists = library.playlists(); snack = "歌单已创建，点「加歌」添加歌曲"
    }
    fun removePlaylist(id: String) = viewModelScope.launch { library.removePlaylist(id); playlists = library.playlists() }
    fun addTrackToPlaylist(playlistId: String, track: Track) = viewModelScope.launch {
        library.addTrackToPlaylist(playlistId, track)
        playlists = library.playlists()
        snack = "已加入歌单"
    }
    fun createPlaylistAndAdd(name: String, track: Track) = viewModelScope.launch {
        val pl = Playlist("pl_${System.currentTimeMillis()}", name.trim().ifBlank { "新歌单" }, trackIds = listOf(track.id))
        library.savePlaylist(pl)
        playlists = library.playlists()
        snack = "已新建歌单并加入"
    }

    /** 选歌候选：最近播放、本地、收藏、下载、搜索结果去重。 */
    val candidateTracks: List<Track> get() =
        (recent + localTracks + favorites + downloadedTracks + searchResults).distinctBy { it.id }

    /**
     * 歌曲下载：解析真实直链后写入公共目录，其他播放器与文件管理器可见。
     * B站修复：旧版只取第一条直链、裸 UA、Referer 带斜杠、不带 Cookie，遇到
     * mcdn/edge 镜像 403 就直接失败。现在走 biliStreamSet 拿多档 audio + 所有 backup，
     * 由 DownloadManager 用与播放器一致的 B站请求头逐条重试。
     */
    fun downloadTrack(track: Track, mode: DownloadMode = DownloadMode.AUDIO) = viewModelScope.launch {
        if (mode == DownloadMode.VIDEO) { downloadBiliVideo(track); return@launch }
        AppLog.i(AppLog.Tag.DOWNLOAD, "开始下载音频 ${track.title}（${track.source.label}）")
        if (downloadedTracks.any { it.id == track.id }) { snack = "这首已经下载过了，去音乐库「下载内容」里找"; return@launch }
        downloadProgress = 0f
        val s = settingsStore.settings.first()
        val isBili = track.source == MusicSource.BILIBILI
        val urls = if (isBili) {
            // 多档 playurl 的 audio + durl 全部候选，upos 主站已排在镜像前面。
            runCatching { music.biliStreamSet(track.id, s.biliCookie) }.getOrNull()
                ?.let { (it.audio + it.combined).distinct() }.orEmpty()
                .ifEmpty { resolvedCache[track.id].orEmpty() }
        } else {
            val direct = track.url.takeIf { it.startsWith("http") }
                ?: resolvedCache[track.id]?.firstOrNull()
            if (direct != null) listOf(direct) else
                withTimeoutOrNull(7_000) { music.resolveUrls(track, s) }.orEmpty()
                    .ifEmpty { withTimeoutOrNull(7_000) { music.resolveByQuery(track.title, track.artist, s) }.orEmpty() }
        }
        if (urls.isEmpty()) {
            downloadProgress = null
            snack = "下载失败：取不到播放链接，切换音源或填写 Cookie 再试"
            return@launch
        }
        val r = downloadManager.downloadToMusic(
            urls = urls, name = track.title, artist = track.artist,
            referer = if (isBili) "https://www.bilibili.com" else "",
            cookie = if (isBili) s.biliCookie else "",
        ) { downloadProgress = it }
        r.fold(
            onSuccess = { saved ->
                val cover = if (track.coverUrl.isBlank()) runCatching { music.cover(track, s) }.getOrDefault("") else track.coverUrl
                library.addTrackDownload(track.copy(url = saved.uri, coverUrl = cover, isLocal = true))
                downloadedTracks = library.downloadedTracks()
                snack = "已保存到 ${saved.where}，可在文件管理器或其他播放器里打开"
            },
            onFailure = { snack = "下载失败：${it.message?.take(80) ?: "写不进音乐目录"}；B站请确认已登录，Android 9 需允许存储权限" }
        )
        downloadProgress = null
    }

    /** B站视频下载：durl 合并流优先，只有 dash 分离流时本地封装成一个 mp4。 */
    private fun downloadBiliVideo(track: Track) = viewModelScope.launch {
        AppLog.i(AppLog.Tag.DOWNLOAD, "开始下载视频 ${track.title}")
        val key = "${track.id}_video"
        if (downloadedTracks.any { it.id == key }) { snack = "这个视频已经下载过了，去音乐库「下载内容」里找"; return@launch }
        downloadProgress = 0f
        val s = settingsStore.settings.first()
        val st = runCatching { music.biliStreamSet(track.id, s.biliCookie) }.getOrNull()
        if (st == null || (st.combined.isEmpty() && (st.video.isEmpty() || st.audio.isEmpty()))) {
            downloadProgress = null
            snack = "视频下载失败：该稿件没有可下载的视频流（可能需要登录或受版权限制）"
            return@launch
        }
        val r = downloadManager.downloadBiliVideo(
            combined = st.combined, videos = st.video, audios = st.audio,
            name = track.title, artist = track.artist, cookie = s.biliCookie,
        ) { downloadProgress = it }
        r.fold(
            onSuccess = { saved ->
                library.addTrackDownload(track.copy(
                    id = key, url = saved.uri,
                    coverUrl = if (track.coverUrl.isBlank()) runCatching { music.cover(track, s) }.getOrDefault("") else track.coverUrl,
                    isLocal = true,
                ))
                downloadedTracks = library.downloadedTracks()
                snack = "视频已保存到 ${saved.where}"
            },
            onFailure = { snack = "视频下载失败：${it.message?.take(80) ?: "线路不可用"}；请确认已登录 B站" }
        )
        downloadProgress = null
    }

    fun removeTrackDownload(track: Track) = viewModelScope.launch {
        downloadManager.deletePublic(track.url)                       // 新版公共文件
        downloadManager.delete("song_${track.id.hashCode()}")        // 兼容 27.2.0 私有文件
        library.removeTrackDownload(track.id)
        downloadedTracks = library.downloadedTracks()
        snack = "已删除下载（文件与记录一起移除）"
    }

    // ---- 播客 ----
    fun loadEpisodes(p: Podcast) = viewModelScope.launch {
        loading = true
        episodes = podcastRepo.episodes(p)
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
        if (episode.audioUrl.isBlank()) { snack = "这个单集没有可下载的音频"; return@launch }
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

    companion object { const val FEEDBACK_QQ = "1128443365" }
}

/** 连接测试的可见状态：逐项结果、是否进行中、是否结束。 */
data class MfTestState(
    val running: Boolean = false,
    val lines: List<String> = emptyList(),
    val stage: String = "",
    val finished: Boolean = false,
) {
    companion object { val IDLE = MfTestState() }
}
