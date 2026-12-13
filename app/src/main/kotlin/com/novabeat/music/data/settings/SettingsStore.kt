package com.novabeat.music.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.novabeat.music.core.model.LyricAlign
import com.novabeat.music.core.model.LyricAnimation
import com.novabeat.music.core.model.SeekStyle
import com.novabeat.music.core.model.ThemeMode
import com.novabeat.music.core.model.ThemePreset
import com.novabeat.music.core.model.VideoAspect
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "novabeat_settings")

/** 歌词与封面的显示关系。 */
enum class LyricLayout { SIDE_BY_SIDE, SEPARATE }

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val reduceMotion: Boolean = false,
    val themePreset: ThemePreset = ThemePreset.VIOLET,
    val customSeed: String = "",
    val pureBlack: Boolean = false,
    val displayName: String = "",
    val avatarUri: String = "",
    val speed: Float = 1.0f,
    val sleepMinutes: Int = 0,
    val neteaseCookie: String = "",
    val biliCookie: String = "",
    // 27.5.20-Alpha.20261203.1：YouTube Music 与自建服务器账号（只存本机）。
    val ytCookie: String = "",
    val serverUrl: String = "",
    val serverUser: String = "",
    val serverPass: String = "",
    val backupBase: String = "http://qqfun.cn/api/",
    val backupPlatform: String = "qq",
    val lastDeviceName: String = "本设备",
    // 27.5.0 起：播放页样式、振假名、歌词滚动、媒体库文件夹。
    val lyricLayout: LyricLayout = LyricLayout.SIDE_BY_SIDE,
    val showFurigana: Boolean = false,
    val lyricScrollMs: Int = 420,
    val libraryFolders: List<String> = emptyList(),
    // 27.6.0：歌词排版与封面。
    val lyricAlign: LyricAlign = LyricAlign.START,
    val lyricAnimation: LyricAnimation = LyricAnimation.LINE,
    val showRomaji: Boolean = false,
    val hideCover: Boolean = false,
    val seekStyle: SeekStyle = SeekStyle.CAPSULE,
    // 20261203.1 重构建：歌曲列表扩容、自定义推荐池、B站视频模式。
    val recommendCount: Int = 30,          // 首页「为你推荐」条数：30 / 50 / 100
    val pageSize: Int = 20,                // 搜索结果每页条数
    val customPoolEnabled: Boolean = false,
    val customPoolSources: List<String> = emptyList(),  // 勾选的音源 name
    val customPoolKeywords: String = "",   // 换行分隔的发现词
    val customPoolLocal: Boolean = true,   // 把媒体库文件夹里的本地曲目混入池
    val customPoolTracksJson: String = "", // BV / 收藏夹导入并勾选后的本机曲目
    val biliVideoMode: Boolean = false,    // B站视频：false=纯音频 dash.audio，true=合并流带画面
    val videoAspect: VideoAspect = VideoAspect.AUTO,  // 自适应（横 16:9 / 竖屏自动）/ 铺满裁剪
    // 流体云 / 灵动岛：把标准媒体会话与通知元数据补到最完整，供各厂商系统侧胶囊读取。
    val liveCapsule: Boolean = true,
    // 播放页快捷按钮栏：整行隐藏、显示位置、逐项勾选与顺序（存 id，逗号分隔）。
    val actionBarVisible: Boolean = true,
    val actionBarSlot: String = "BOTTOM",
    val actionBarItems: String = "download,playlist,volume,output,speed,queue,more",
    // 全局字体（应用私有目录里的 .ttf / .otf）；沿用历史字段名，现由主题套到整套排版。
    val lyricFontPath: String = "",
    val lyricFontName: String = "",
    // GLOBAL = 整应用字阶；LYRIC = 只作用于歌词正文与高亮行。
    val fontScope: String = "GLOBAL",
    val lyricSeekOnTap: Boolean = true,
    // 首启「免费开源 / 请勿倒卖 / 反馈交流群」提示，仅自动展示一次。
    val noticeShown: Boolean = false,
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val DYNAMIC = booleanPreferencesKey("dynamic_color")
        val REDUCE = booleanPreferencesKey("reduce_motion")
        val PRESET = stringPreferencesKey("theme_preset")
        val CUSTOM_SEED = stringPreferencesKey("custom_seed")
        val PURE_BLACK = booleanPreferencesKey("pure_black")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val AVATAR_URI = stringPreferencesKey("avatar_uri")
        val SPEED = floatPreferencesKey("speed")
        val SLEEP = intPreferencesKey("sleep_minutes")
        val NETEASE = stringPreferencesKey("netease_cookie")
        val BILI = stringPreferencesKey("bili_cookie")
        val YT = stringPreferencesKey("yt_cookie")
        val SERVER_URL = stringPreferencesKey("server_url")
        val SERVER_USER = stringPreferencesKey("server_user")
        val SERVER_PASS = stringPreferencesKey("server_pass")
        val BACKUP = stringPreferencesKey("backup_base")
        val BACKUP_PLATFORM = stringPreferencesKey("backup_platform")
        val DEVICE = stringPreferencesKey("last_device")
        val LYRIC_LAYOUT = stringPreferencesKey("lyric_layout")
        val FURIGANA = booleanPreferencesKey("show_furigana")
        val LYRIC_SCROLL = intPreferencesKey("lyric_scroll_ms")
        val LIBRARY_FOLDERS = stringPreferencesKey("library_folders")
        val LYRIC_ALIGN = stringPreferencesKey("lyric_align")
        val LYRIC_ANIMATION = stringPreferencesKey("lyric_animation")
        val SHOW_ROMAJI = booleanPreferencesKey("show_romaji")
        val HIDE_COVER = booleanPreferencesKey("hide_cover")
        val SEEK_STYLE = stringPreferencesKey("seek_style")
        val RECOMMEND_COUNT = intPreferencesKey("recommend_count")
        val PAGE_SIZE = intPreferencesKey("page_size")
        val CUSTOM_POOL_ENABLED = booleanPreferencesKey("custom_pool_enabled")
        val CUSTOM_POOL_SOURCES = stringPreferencesKey("custom_pool_sources")
        val CUSTOM_POOL_KEYWORDS = stringPreferencesKey("custom_pool_keywords")
        val CUSTOM_POOL_LOCAL = booleanPreferencesKey("custom_pool_local")
        val CUSTOM_POOL_TRACKS = stringPreferencesKey("custom_pool_tracks")
        val BILI_VIDEO_MODE = booleanPreferencesKey("bili_video_mode")
        val VIDEO_ASPECT = stringPreferencesKey("video_aspect")
        val LIVE_CAPSULE = booleanPreferencesKey("live_capsule")
        val ACTION_BAR_VISIBLE = booleanPreferencesKey("action_bar_visible")
        val ACTION_BAR_SLOT = stringPreferencesKey("action_bar_slot")
        val ACTION_BAR_ITEMS = stringPreferencesKey("action_bar_items")
        val LYRIC_FONT_PATH = stringPreferencesKey("lyric_font_path")
        val LYRIC_FONT_NAME = stringPreferencesKey("lyric_font_name")
        val LYRIC_SEEK_ON_TAP = booleanPreferencesKey("lyric_seek_on_tap")
        val FONT_SCOPE = stringPreferencesKey("font_scope")
        val NOTICE_SHOWN = booleanPreferencesKey("notice_shown")
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { p ->
        UserSettings(
            themeMode = runCatching { ThemeMode.valueOf(p[Keys.THEME] ?: ThemeMode.SYSTEM.name) }.getOrDefault(ThemeMode.SYSTEM),
            dynamicColor = p[Keys.DYNAMIC] ?: false,
            reduceMotion = p[Keys.REDUCE] ?: false,
            themePreset = runCatching { ThemePreset.valueOf(p[Keys.PRESET] ?: ThemePreset.VIOLET.name) }.getOrDefault(ThemePreset.VIOLET),
            customSeed = p[Keys.CUSTOM_SEED].orEmpty(),
            pureBlack = p[Keys.PURE_BLACK] ?: false,
            displayName = p[Keys.DISPLAY_NAME].orEmpty(),
            avatarUri = p[Keys.AVATAR_URI].orEmpty(),
            speed = p[Keys.SPEED] ?: 1.0f,
            sleepMinutes = p[Keys.SLEEP] ?: 0,
            neteaseCookie = p[Keys.NETEASE].orEmpty(),
            biliCookie = p[Keys.BILI].orEmpty(),
            ytCookie = p[Keys.YT].orEmpty(),
            serverUrl = p[Keys.SERVER_URL].orEmpty(),
            serverUser = p[Keys.SERVER_USER].orEmpty(),
            serverPass = p[Keys.SERVER_PASS].orEmpty(),
            backupBase = p[Keys.BACKUP] ?: "http://qqfun.cn/api/",
            backupPlatform = p[Keys.BACKUP_PLATFORM] ?: "qq",
            lastDeviceName = p[Keys.DEVICE] ?: "本设备",
            lyricLayout = runCatching { LyricLayout.valueOf(p[Keys.LYRIC_LAYOUT] ?: LyricLayout.SIDE_BY_SIDE.name) }
                .getOrDefault(LyricLayout.SIDE_BY_SIDE),
            showFurigana = p[Keys.FURIGANA] ?: false,
            lyricScrollMs = (p[Keys.LYRIC_SCROLL] ?: 420).coerceIn(0, 1600),
            libraryFolders = p[Keys.LIBRARY_FOLDERS].orEmpty().split("\n")
                .map { it.trim() }.filter { it.isNotBlank() },
            lyricAlign = runCatching { LyricAlign.valueOf(p[Keys.LYRIC_ALIGN] ?: LyricAlign.START.name) }
                .getOrDefault(LyricAlign.START),
            lyricAnimation = runCatching { LyricAnimation.valueOf(p[Keys.LYRIC_ANIMATION] ?: LyricAnimation.LINE.name) }
                .getOrDefault(LyricAnimation.LINE),
            showRomaji = p[Keys.SHOW_ROMAJI] ?: false,
            hideCover = p[Keys.HIDE_COVER] ?: false,
            seekStyle = runCatching { SeekStyle.valueOf(p[Keys.SEEK_STYLE] ?: SeekStyle.CAPSULE.name) }
                .getOrDefault(SeekStyle.CAPSULE),
            recommendCount = (p[Keys.RECOMMEND_COUNT] ?: 30).coerceIn(8, 100),
            pageSize = (p[Keys.PAGE_SIZE] ?: 20).coerceIn(10, 50),
            customPoolEnabled = p[Keys.CUSTOM_POOL_ENABLED] ?: false,
            customPoolSources = p[Keys.CUSTOM_POOL_SOURCES].orEmpty().split(",")
                .map { it.trim() }.filter { it.isNotBlank() },
            customPoolKeywords = p[Keys.CUSTOM_POOL_KEYWORDS].orEmpty(),
            customPoolLocal = p[Keys.CUSTOM_POOL_LOCAL] ?: true,
            customPoolTracksJson = p[Keys.CUSTOM_POOL_TRACKS].orEmpty(),
            biliVideoMode = p[Keys.BILI_VIDEO_MODE] ?: false,
            videoAspect = runCatching { VideoAspect.valueOf(p[Keys.VIDEO_ASPECT] ?: VideoAspect.AUTO.name) }
                .getOrDefault(VideoAspect.AUTO),
            liveCapsule = p[Keys.LIVE_CAPSULE] ?: true,
            actionBarVisible = p[Keys.ACTION_BAR_VISIBLE] ?: true,
            actionBarSlot = p[Keys.ACTION_BAR_SLOT] ?: "BOTTOM",
            actionBarItems = p[Keys.ACTION_BAR_ITEMS] ?: "download,playlist,volume,output,speed,queue,more",
            lyricFontPath = p[Keys.LYRIC_FONT_PATH].orEmpty(),
            lyricFontName = p[Keys.LYRIC_FONT_NAME].orEmpty(),
            lyricSeekOnTap = p[Keys.LYRIC_SEEK_ON_TAP] ?: true,
            fontScope = p[Keys.FONT_SCOPE] ?: "GLOBAL",
            noticeShown = p[Keys.NOTICE_SHOWN] ?: false,
        )
    }

    suspend fun setTheme(value: ThemeMode) = edit { it[Keys.THEME] = value.name }
    suspend fun setDynamic(value: Boolean) = edit { it[Keys.DYNAMIC] = value }
    suspend fun setReduceMotion(value: Boolean) = edit { it[Keys.REDUCE] = value }
    suspend fun setThemePreset(value: ThemePreset) = edit { it[Keys.PRESET] = value.name }
    suspend fun setCustomSeed(value: String) = edit { it[Keys.CUSTOM_SEED] = value }
    suspend fun setPureBlack(value: Boolean) = edit { it[Keys.PURE_BLACK] = value }
    suspend fun setDisplayName(value: String) = edit { it[Keys.DISPLAY_NAME] = value }
    suspend fun setAvatarUri(value: String) = edit { it[Keys.AVATAR_URI] = value }
    suspend fun setSpeed(value: Float) = edit { it[Keys.SPEED] = value }
    suspend fun setSleep(minutes: Int) = edit { it[Keys.SLEEP] = minutes }
    suspend fun setNeteaseCookie(value: String) = edit { it[Keys.NETEASE] = value }
    suspend fun setBiliCookie(value: String) = edit { it[Keys.BILI] = value }
    suspend fun setYtCookie(value: String) = edit { it[Keys.YT] = value }
    suspend fun setServerUrl(value: String) = edit { it[Keys.SERVER_URL] = value }
    suspend fun setServerUser(value: String) = edit { it[Keys.SERVER_USER] = value }
    suspend fun setServerPass(value: String) = edit { it[Keys.SERVER_PASS] = value }
    suspend fun setBackupBase(value: String) = edit { it[Keys.BACKUP] = value }
    suspend fun setBackupPlatform(value: String) = edit { it[Keys.BACKUP_PLATFORM] = value }
    suspend fun setDevice(value: String) = edit { it[Keys.DEVICE] = value }
    suspend fun setLyricLayout(value: LyricLayout) = edit { it[Keys.LYRIC_LAYOUT] = value.name }
    suspend fun setShowFurigana(value: Boolean) = edit { it[Keys.FURIGANA] = value }
    suspend fun setLyricScrollMs(value: Int) = edit { it[Keys.LYRIC_SCROLL] = value.coerceIn(0, 1600) }
    suspend fun setLibraryFolders(value: List<String>) = edit {
        it[Keys.LIBRARY_FOLDERS] = value.distinct().filter { it.isNotBlank() }.joinToString("\n")
    }
    suspend fun setLyricAlign(value: LyricAlign) = edit { it[Keys.LYRIC_ALIGN] = value.name }
    suspend fun setLyricAnimation(value: LyricAnimation) = edit { it[Keys.LYRIC_ANIMATION] = value.name }
    suspend fun setShowRomaji(value: Boolean) = edit { it[Keys.SHOW_ROMAJI] = value }
    suspend fun setHideCover(value: Boolean) = edit { it[Keys.HIDE_COVER] = value }
    suspend fun setSeekStyle(value: SeekStyle) = edit { it[Keys.SEEK_STYLE] = value.name }
    suspend fun setRecommendCount(v: Int) = edit { it[Keys.RECOMMEND_COUNT] = v.coerceIn(8, 100) }
    suspend fun setPageSize(v: Int) = edit { it[Keys.PAGE_SIZE] = v.coerceIn(10, 50) }
    suspend fun setCustomPoolEnabled(v: Boolean) = edit { it[Keys.CUSTOM_POOL_ENABLED] = v }
    suspend fun setCustomPoolSources(v: List<String>) = edit {
        it[Keys.CUSTOM_POOL_SOURCES] = v.distinct().filter { it.isNotBlank() }.joinToString(",")
    }
    suspend fun setCustomPoolKeywords(v: String) = edit { it[Keys.CUSTOM_POOL_KEYWORDS] = v }
    suspend fun setCustomPoolLocal(v: Boolean) = edit { it[Keys.CUSTOM_POOL_LOCAL] = v }
    suspend fun setCustomPoolTracksJson(v: String) = edit { it[Keys.CUSTOM_POOL_TRACKS] = v }
    suspend fun setBiliVideoMode(v: Boolean) = edit { it[Keys.BILI_VIDEO_MODE] = v }
    suspend fun setVideoAspect(v: VideoAspect) = edit { it[Keys.VIDEO_ASPECT] = v.name }
    suspend fun setLiveCapsule(v: Boolean) = edit { it[Keys.LIVE_CAPSULE] = v }
    suspend fun setActionBarVisible(v: Boolean) = edit { it[Keys.ACTION_BAR_VISIBLE] = v }
    suspend fun setActionBarSlot(v: String) = edit { it[Keys.ACTION_BAR_SLOT] = v }
    suspend fun setActionBarItems(v: String) = edit { it[Keys.ACTION_BAR_ITEMS] = v }
    suspend fun setLyricFont(path: String, name: String) = edit {
        it[Keys.LYRIC_FONT_PATH] = path
        it[Keys.LYRIC_FONT_NAME] = name
    }
    suspend fun setLyricSeekOnTap(v: Boolean) = edit { it[Keys.LYRIC_SEEK_ON_TAP] = v }
    suspend fun setFontScope(v: String) = edit { it[Keys.FONT_SCOPE] = if (v == "LYRIC") "LYRIC" else "GLOBAL" }
    suspend fun setNoticeShown(v: Boolean) = edit { it[Keys.NOTICE_SHOWN] = v }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }
}
