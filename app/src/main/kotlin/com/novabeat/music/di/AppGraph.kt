package com.novabeat.music.di

import android.content.Context
import androidx.room.Room
import com.google.gson.Gson
import com.novabeat.music.data.local.NovaBeatDatabase
import com.novabeat.music.data.remote.BackupMusicApi
import com.novabeat.music.data.remote.BilibiliApi
import com.novabeat.music.data.remote.CustomSourceApi
import com.novabeat.music.data.remote.NeteaseApi
import com.novabeat.music.data.remote.RssFeedParser
import com.novabeat.music.data.repository.LibraryRepository
import com.novabeat.music.data.repository.MusicRepository
import com.novabeat.music.data.repository.PodcastRepository
import com.novabeat.music.data.settings.SettingsStore
import com.novabeat.music.download.DownloadManager

/**
 * 手动 DI 容器。AGP 9 内置 Kotlin 与 KSP/Hilt 注解处理器的版本耦合在本次工具链升级中
 * 尚未验证稳定，故用显式构造替代 Hilt；Repository / ViewModel / Service 的分层与注入点不变。
 * 这是工程决策，不是设计规范的一部分。
 */
class AppGraph(private val context: Context) {
    val gson: Gson by lazy { Gson() }
    val database: NovaBeatDatabase by lazy {
        Room.databaseBuilder(context, NovaBeatDatabase::class.java, "novabeat.db")
            .fallbackToDestructiveMigration(false)
            .build()
    }
    val settings: SettingsStore by lazy { SettingsStore(context) }
    val netease: NeteaseApi by lazy { NeteaseApi() }
    val bilibili: BilibiliApi by lazy { BilibiliApi() }
    val backup: BackupMusicApi by lazy { BackupMusicApi() }
    val customApi: CustomSourceApi by lazy { CustomSourceApi() }
    val rss: RssFeedParser by lazy { RssFeedParser() }
    val downloads: DownloadManager by lazy { DownloadManager(context) }
    val music: MusicRepository by lazy { MusicRepository(context, netease, bilibili, backup) }
    val podcast: PodcastRepository by lazy { PodcastRepository(rss, downloads) }
    val library: LibraryRepository by lazy { LibraryRepository(database.localRecordDao(), gson) }

    companion object {
        @Volatile private var instance: AppGraph? = null
        fun get(context: Context): AppGraph = instance ?: synchronized(this) {
            instance ?: AppGraph(context.applicationContext).also { instance = it }
        }
    }
}
