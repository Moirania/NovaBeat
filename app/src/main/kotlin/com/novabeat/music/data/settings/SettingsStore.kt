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
import com.novabeat.music.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "novabeat_settings")

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val reduceMotion: Boolean = false,
    val speed: Float = 1.0f,
    val sleepMinutes: Int = 0,
    val neteaseCookie: String = "",
    val biliCookie: String = "",
    val backupBase: String = "http://qqfun.cn/api/",
    val lastDeviceName: String = "本设备",
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val DYNAMIC = booleanPreferencesKey("dynamic_color")
        val REDUCE = booleanPreferencesKey("reduce_motion")
        val SPEED = floatPreferencesKey("speed")
        val SLEEP = intPreferencesKey("sleep_minutes")
        val NETEASE = stringPreferencesKey("netease_cookie")
        val BILI = stringPreferencesKey("bili_cookie")
        val BACKUP = stringPreferencesKey("backup_base")
        val DEVICE = stringPreferencesKey("last_device")
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { p ->
        UserSettings(
            themeMode = runCatching { ThemeMode.valueOf(p[Keys.THEME] ?: ThemeMode.SYSTEM.name) }.getOrDefault(ThemeMode.SYSTEM),
            dynamicColor = p[Keys.DYNAMIC] ?: true,
            reduceMotion = p[Keys.REDUCE] ?: false,
            speed = p[Keys.SPEED] ?: 1.0f,
            sleepMinutes = p[Keys.SLEEP] ?: 0,
            neteaseCookie = p[Keys.NETEASE].orEmpty(),
            biliCookie = p[Keys.BILI].orEmpty(),
            backupBase = p[Keys.BACKUP] ?: "http://qqfun.cn/api/",
            lastDeviceName = p[Keys.DEVICE] ?: "本设备",
        )
    }

    suspend fun setTheme(value: ThemeMode) = edit { it[Keys.THEME] = value.name }
    suspend fun setDynamic(value: Boolean) = edit { it[Keys.DYNAMIC] = value }
    suspend fun setReduceMotion(value: Boolean) = edit { it[Keys.REDUCE] = value }
    suspend fun setSpeed(value: Float) = edit { it[Keys.SPEED] = value }
    suspend fun setSleep(minutes: Int) = edit { it[Keys.SLEEP] = minutes }
    suspend fun setNeteaseCookie(value: String) = edit { it[Keys.NETEASE] = value }
    suspend fun setBiliCookie(value: String) = edit { it[Keys.BILI] = value }
    suspend fun setBackupBase(value: String) = edit { it[Keys.BACKUP] = value }
    suspend fun setDevice(value: String) = edit { it[Keys.DEVICE] = value }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }
}
