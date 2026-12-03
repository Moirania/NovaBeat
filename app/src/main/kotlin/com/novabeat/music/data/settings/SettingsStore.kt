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

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }
}
