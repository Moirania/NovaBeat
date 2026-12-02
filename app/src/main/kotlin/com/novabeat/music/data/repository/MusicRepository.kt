package com.novabeat.music.data.repository

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.Track
import com.novabeat.music.data.remote.BackupMusicApi
import com.novabeat.music.data.remote.BilibiliApi
import com.novabeat.music.data.remote.Http
import com.novabeat.music.data.remote.NeteaseApi
import com.novabeat.music.data.settings.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext

/** 四个音源的统一入口：搜索、地址解析、兜底、封面补齐、歌词、本地扫描。 */
class MusicRepository(
    private val context: Context,
    private val netease: NeteaseApi,
    private val bilibili: BilibiliApi,
    private val backup: BackupMusicApi,
) {
    private fun cleanTitle(title: String): String = title
        .substringBefore("(").substringBefore("（")
        .substringBefore("[").substringBefore("【").trim()

    suspend fun search(source: MusicSource?, keyword: String, s: UserSettings): List<Track> = withContext(Dispatchers.IO) {
        runCatching {
            when (source) {
                MusicSource.LOCAL -> scanLocal()
                MusicSource.NETEASE -> netease.search(keyword, s.neteaseCookie)
                MusicSource.BILIBILI -> bilibili.search(keyword, s.biliCookie)
                MusicSource.BACKUP -> backup.search(keyword, s.backupPlatform, s.backupBase)
                null -> {
                    val n = async { netease.search(keyword, s.neteaseCookie) }
                    val b = async { bilibili.search(keyword, s.biliCookie) }
                    val q = async { backup.search(keyword, s.backupPlatform, s.backupBase) }
                    (n.await() + b.await() + q.await()).distinctBy { it.id }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun resolveUrls(track: Track, s: UserSettings): List<String> = withContext(Dispatchers.IO) {
        if (track.url.startsWith("http") || track.url.startsWith("content://") || track.url.startsWith("file://")) {
            return@withContext listOf(track.url)
        }
        when (track.source) {
            MusicSource.NETEASE -> netease.resolveUrls(track.id.removePrefix("netease_"), s.neteaseCookie)
            MusicSource.BILIBILI -> bilibili.resolveUrls(track.id, s.biliCookie)
            MusicSource.BACKUP -> listOfNotNull(
                backup.resolveByTrackId(track.id, s.backupBase).takeIf { it.isNotBlank() }
            )
            MusicSource.LOCAL -> listOf(track.url)
        }.map { Http.playable(it) }.filter { it.isNotBlank() }
    }

    /** 主音源拿不到链接时：按曲名在备用接口三个平台轮询，再尝试 B站。 */
    suspend fun resolveByQuery(title: String, artist: String, s: UserSettings): List<String> = withContext(Dispatchers.IO) {
        val clean = cleanTitle(title)
        if (clean.isBlank()) return@withContext emptyList()
        val platforms = (listOf(s.backupPlatform) + BackupMusicApi.PLATFORMS.map { it.first }).distinct()
        for (p in platforms) {
            val u = backup.resolve(clean, 1, p, s.backupBase)
            if (u.isNotBlank()) return@withContext listOf(Http.playable(u))
        }
        val query = listOf(clean, artist.substringBefore("/").trim()).filter { it.isNotBlank() }.joinToString(" ")
        val bs = bilibili.search(query, s.biliCookie).take(2)
        for (b in bs) {
            val u = bilibili.resolveUrls(b.id, s.biliCookie)
            if (u.isNotEmpty()) return@withContext u.map { Http.playable(it) }
        }
        emptyList()
    }

    suspend fun fallback(title: String, s: UserSettings): List<String> = resolveByQuery(title, "", s)

    suspend fun cover(track: Track, s: UserSettings): String = withContext(Dispatchers.IO) {
        if (track.coverUrl.isNotBlank()) return@withContext track.coverUrl
        if (track.source == MusicSource.NETEASE) {
            netease.enrichCover(track.id.removePrefix("netease_"), s.neteaseCookie)
        } else ""
    }

    suspend fun lyric(track: Track, s: UserSettings): String = withContext(Dispatchers.IO) {
        when {
            track.lyric.isNotBlank() -> track.lyric
            track.source == MusicSource.NETEASE -> netease.lyric(track.id.removePrefix("netease_"), s.neteaseCookie)
            else -> runCatching {
                netease.search("${cleanTitle(track.title)} ${track.artist}".trim(), s.neteaseCookie)
                    .firstOrNull()?.let { netease.lyric(it.id.removePrefix("netease_"), s.neteaseCookie) }.orEmpty()
            }.getOrDefault("")
        }
    }

    fun scanLocal(): List<Track> {
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
        )
        return runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
                val out = mutableListOf<Track>()
                val idCol = c.getColumnIndex(MediaStore.Audio.Media._ID)
                while (c.moveToNext()) {
                    val id = if (idCol >= 0) c.getLong(idCol) else continue
                    fun str(name: String): String {
                        val i = c.getColumnIndex(name)
                        return if (i >= 0 && !c.isNull(i)) c.getString(i).orEmpty() else ""
                    }
                    val albumId = runCatching { str(MediaStore.Audio.Media.ALBUM_ID).toLongOrNull() }.getOrNull()
                    val cover = albumId?.let {
                        ContentUris.withAppendedId(android.net.Uri.parse("content://media/external/audio/albumart"), it).toString()
                    }.orEmpty()
                    out += Track(
                        id = "local_$id",
                        title = str(MediaStore.Audio.Media.TITLE).ifBlank { "未知曲目" },
                        artist = str(MediaStore.Audio.Media.ARTIST).ifBlank { "未知艺人" },
                        album = str(MediaStore.Audio.Media.ALBUM),
                        coverUrl = cover,
                        url = ContentUris.withAppendedId(uri, id).toString(),
                        durationMs = runCatching { str(MediaStore.Audio.Media.DURATION).toLongOrNull() ?: 0L }.getOrDefault(0L),
                        source = MusicSource.LOCAL,
                        isLocal = true,
                    )
                }
                out
            }.orEmpty()
        }.getOrDefault(emptyList())
    }
}
