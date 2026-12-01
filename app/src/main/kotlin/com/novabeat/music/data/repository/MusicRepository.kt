package com.novabeat.music.data.repository

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.novabeat.music.data.model.*
import com.novabeat.music.data.remote.BackupMusicApiService
import com.novabeat.music.data.remote.BilibiliApiService
import com.novabeat.music.data.remote.NeteaseApiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

/** 音源枚举，供 Compose UI 切换 */
enum class MusicSource(val label: String, val short: String) {
    NETEASE("网易云音乐", "网易云"),
    BILIBILI("哔哩哔哩", "B站"),
    BACKUP("备用音源", "备用"),
    LOCAL("本地音乐", "本地")
}

class MusicRepository(private val context: Context) {

    private val netease = NeteaseApiService()
    private val bilibili = BilibiliApiService()

    private fun backup(base: String) = BackupMusicApiService(
        base.ifBlank { BackupMusicApiService.DEFAULT_BASE }
    )

    // ---------- 本地音乐 ----------
    /**
     * 修复点：
     * - 去掉 `IS_MUSIC != 0` 过滤（大量真实音频该列为 0，导致列表全空）
     * - 不再用 getColumnIndexOrThrow（部分 ROM 缺 DURATION / ALBUM_ID 会直接崩）
     * - Android 10+ 用 VOLUME_EXTERNAL，兼容分区存储
     * - 专辑封面走 MediaStore.Audio.Albums 的 ALBUM_ART 回退
     */
    fun scanLocalMusic(): Flow<List<Song>> = flow {
        val songs = withContext(Dispatchers.IO) {
            val list = mutableListOf<Song>()
            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }
            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.MIME_TYPE,
                MediaStore.Audio.Media.DISPLAY_NAME
            )
            runCatching {
                context.contentResolver.query(
                    uri, projection, null, null, "${MediaStore.Audio.Media.TITLE} ASC"
                )?.use { c ->
                    fun col(name: String) = c.getColumnIndex(name).takeIf { it >= 0 }
                    val idCol = col(MediaStore.Audio.Media._ID) ?: return@use
                    val titleCol = col(MediaStore.Audio.Media.TITLE)
                    val artistCol = col(MediaStore.Audio.Media.ARTIST)
                    val albumCol = col(MediaStore.Audio.Media.ALBUM)
                    val durCol = col(MediaStore.Audio.Media.DURATION)
                    val albumIdCol = col(MediaStore.Audio.Media.ALBUM_ID)
                    val mimeCol = col(MediaStore.Audio.Media.MIME_TYPE)
                    val displayCol = col(MediaStore.Audio.Media.DISPLAY_NAME)

                    fun str(i: Int?): String = if (i == null || c.isNull(i)) "" else (c.getString(i) ?: "")

                    while (c.moveToNext()) {
                        val id = c.getLong(idCol)
                        val mime = str(mimeCol)
                        if (mime.isNotBlank() && !mime.startsWith("audio/") &&
                            !mime.contains("mpeg") && !mime.contains("flac") && !mime.contains("ogg")
                        ) continue

                        val durationMs = if (durCol != null && !c.isNull(durCol)) c.getLong(durCol) else 0L
                        // 时长列缺失时不过滤；存在时过滤掉 <10s 的提示音/录音碎片
                        if (durCol != null && durationMs in 1..9_999) continue

                        var title = str(titleCol)
                        if (title.isBlank() || title.equals("<unknown>", true)) {
                            title = str(displayCol).substringBeforeLast('.').ifBlank { "未知歌曲" }
                        }
                        val albumId = if (albumIdCol != null && !c.isNull(albumIdCol)) c.getLong(albumIdCol) else 0L
                        val cover = if (albumId > 0) {
                            // 旧 URI 在部分 ROM 上仍有效；失败时 Coil 会回退占位图
                            ContentUris.withAppendedId(
                                Uri.parse("content://media/external/audio/albumart"), albumId
                            ).toString()
                        } else ""

                        list.add(
                            Song(
                                id = "local_$id",
                                title = title,
                                artist = str(artistCol).let {
                                    if (it.isBlank() || it.equals("<unknown>", true)) "未知艺术家" else it
                                },
                                album = str(albumCol),
                                coverUrl = cover,
                                url = ContentUris.withAppendedId(uri, id).toString(),
                                durationMs = durationMs,
                                isLocal = true,
                                source = "local"
                            )
                        )
                    }
                }
            }
            list.distinctBy { it.id }
        }
        emit(songs)
    }

    // ---------- 统一搜索 ----------
    suspend fun search(
        source: MusicSource,
        keyword: String,
        neteaseCookie: String = "",
        biliCookie: String = "",
        backupPlatform: BackupMusicApiService.Platform = BackupMusicApiService.Platform.QQ,
        backupBase: String = BackupMusicApiService.DEFAULT_BASE
    ): List<Song> = when (source) {
        MusicSource.NETEASE -> {
            val api = if (neteaseCookie.isNotBlank()) netease.withCookie(neteaseCookie) else netease
            val songs = api.searchMusic(keyword).map { it.toSong() }
            val needCover = songs.filter { it.coverUrl.isBlank() }.map { it.id }
            val withDetail = if (needCover.isEmpty()) songs else {
                val covers = api.enrichCovers(needCover)
                songs.map { s ->
                    val pic = covers[s.id] ?: covers[s.id.removePrefix("netease_")]
                    if (s.coverUrl.isBlank() && !pic.isNullOrBlank()) s.copy(coverUrl = pic) else s
                }
            }
            // 仍缺封面的，用备用音源同名搜索的 cover 兜底
            fillMissingCovers(withDetail, keyword, backupPlatform, backupBase)
        }
        MusicSource.BILIBILI -> (if (biliCookie.isNotBlank()) bilibili.withCookie(biliCookie) else bilibili)
            .searchMusic(keyword).map { it.toSong() }
        MusicSource.BACKUP -> backup(backupBase).search(keyword, backupPlatform).map { it.toSong() }
        MusicSource.LOCAL -> emptyList()
    }

    /** 备用音源结果自带 cover，用它给主音源缺封面的条目兜底 */
    private suspend fun fillMissingCovers(
        songs: List<Song>,
        keyword: String,
        platform: BackupMusicApiService.Platform,
        base: String
    ): List<Song> {
        val missing = songs.count { it.coverUrl.isBlank() }
        if (missing == 0) return songs
        return runCatching {
            val fromBackup = backup(base).search(keyword, platform)
            var k = 0
            songs.map { s ->
                if (s.coverUrl.isNotBlank()) s
                else fromBackup.getOrNull(k++)?.let { s.copy(coverUrl = it.coverUrl) } ?: s
            }
        }.getOrDefault(songs)
    }

    /**
     * 播放时再补一次封面。
     * 链路：已有 URL → 官方 detail / weapi → 按歌名在网易云官方搜索 → 备用音源 cover。
     * 上一版在 detail 被风控后只能落到备用音源，网易云结果经常全空，这里补上第三条通道。
     */
    suspend fun enrichCover(
        song: Song,
        neteaseCookie: String = "",
        backupBase: String = BackupMusicApiService.DEFAULT_BASE
    ): String {
        if (song.coverUrl.isNotBlank()) return song.coverUrl
        val api = if (neteaseCookie.isNotBlank()) netease.withCookie(neteaseCookie) else netease
        if (song.source == "netease" || song.source.isEmpty()) {
            val pic = runCatching { api.enrichCovers(listOf(song.id))[song.id] }.getOrNull()
            if (!pic.isNullOrBlank()) return pic
        }
        // 按歌名匹配，搜索接口通常直接给 picUrl，不受 detail 风控影响
        val (_, byKeyword) = runCatching {
            api.searchBestMatch(song.title, song.artist)
        }.getOrDefault("" to "")
        if (byKeyword.isNotBlank()) return byKeyword
        return runCatching {
            val (_, cover) = backup(backupBase).fallback(song.title, BackupMusicApiService.Platform.QQ)
            cover
        }.getOrDefault("")
    }

    /**
     * 统一解析**多个**可播放候选地址。第一个失败时 PlayerService 会自动切下一个。
     */
    suspend fun resolveUrls(
        song: Song,
        neteaseCookie: String = "",
        biliCookie: String = "",
        backupBase: String = BackupMusicApiService.DEFAULT_BASE
    ): List<String> {
        // 已下载的私有目录文件是 file://，本地扫描结果是 content://，两者都可直接交给播放器
        if (song.url.startsWith("http") || song.url.startsWith("content://") ||
            song.url.startsWith("file://")) {
            return listOf(normalizeUrl(song.url))
        }
        val list: List<String> = when (song.source) {
            "bilibili" -> {
                val api = if (biliCookie.isNotBlank()) bilibili.withCookie(biliCookie) else bilibili
                api.getPlayUrls(song.id.removePrefix("bili_"))
            }
            "netease", "" -> {
                val api = if (neteaseCookie.isNotBlank()) netease.withCookie(neteaseCookie) else netease
                api.getMusicUrls(song.id.removePrefix("netease_"))
            }
            "backup" -> {
                val (platform, keyword, index) = parseBackupId(song.id)
                val (url, _) = backup(backupBase).resolve(keyword, index, platform)
                if (url.isBlank()) emptyList() else listOf(url)
            }
            else -> listOf(song.url)
        }
        // 备用音源服务方返回的 CDN 可能只支持 http，保持原样交给播放器
        if (song.source == "backup") {
            return list.filter {
                it.startsWith("http") || it.startsWith("content://") || it.startsWith("file://")
            }.distinct()
        }
        return list.map(::normalizeUrl)
            .filter {
                it.startsWith("http") || it.startsWith("content://") || it.startsWith("file://")
            }
            .distinct()
    }

    /** 主音源失败时，用备用音源按歌名兜底找可播链接 */
    suspend fun fallbackPlay(
        title: String,
        backupBase: String = BackupMusicApiService.DEFAULT_BASE
    ): Pair<String, String> = runCatching {
        backup(backupBase).fallback(normalizeSongTitle(title), BackupMusicApiService.Platform.QQ)
    }.getOrDefault("" to "")

    private fun normalizeSongTitle(t: String): String =
        t.replace(Regex("\\s*[\\[(（][^\\])）]*[\\])）]\\s*"), " ")
            .replace(Regex("\\s+"), " ").trim()

    /** id = backup_{platform}_{keyword}_{index} */
    fun parseBackupId(id: String): Triple<String, String, Int> {
        val body = id.removePrefix("backup_")
        val last = body.lastIndexOf('_')
        val index = body.substringAfterLast('_').toIntOrNull() ?: 1
        val head = if (last > 0) body.substring(0, last) else body
        val first = head.indexOf('_')
        val platform = if (first > 0) head.substring(0, first) else "qq"
        val keyword = if (first > 0) head.substring(first + 1) else head
        return Triple(platform, keyword, index)
    }

    /** 备用音源服务方只提供 http，不能强制升级；其余音源统一升级到 https */
    private fun normalizeUrl(u: String): String =
        if (u.startsWith("http://") && !u.contains("qqfun.cn"))
            "https://" + u.removePrefix("http://")
        else u

    suspend fun resolveUrl(
        song: Song,
        neteaseCookie: String = "",
        biliCookie: String = ""
    ): String = resolveUrls(song, neteaseCookie, biliCookie).firstOrNull() ?: ""

    suspend fun fetchLyric(songId: String, cookie: String = ""): LyricResult {
        val s = if (cookie.isNotBlank()) netease.withCookie(cookie) else netease
        return s.getLyric(songId)
    }

    /**
     * 备用音源 / B站 / 本地歌曲没有歌词接口，按「歌名 + 歌手」在网易云官方搜索里
     * 找同名曲目，再取它的官方歌词。匹配不到时返回空结果，由界面提示「暂无歌词」。
     */
    suspend fun fetchLyricByTitle(
        title: String,
        artist: String = "",
        cookie: String = "",
        strict: Boolean = true
    ): LyricResult {
        val s = if (cookie.isNotBlank()) netease.withCookie(cookie) else netease
        val strictMatch = s.searchLyricMatch(title, artist)
        val match = strictMatch ?: if (!strict) {
            // 仅用于用户显式放宽；默认绝不走这里，避免「歌词不匹配严重」
            val (id, _) = s.searchBestMatch(title, artist)
            if (id.isBlank()) null
            else NeteaseApiService.LyricMatch(id, "", title, artist, 0.6f)
        } else null
        if (match == null) return LyricResult()
        val result = runCatching { s.getLyric(match.id) }.getOrDefault(LyricResult())
        if (result.lines.isEmpty()) return LyricResult()
        val pct = (match.confidence * 100).toInt()
        return result.copy(
            sourceLabel = "按歌名近似匹配：${match.matchedTitle}" +
                (if (match.matchedArtist.isNotBlank()) " · ${match.matchedArtist}" else "") +
                "（置信度 $pct%）",
            matchConfidence = match.confidence
        )
    }

    /**
     * 统一歌词入口，按来源分流：
     * - 网易云：直接用歌曲 ID 取官方歌词
     * - 备用音源：先读服务方可能返回的 lrc，没有再按歌名匹配网易云官方歌词
     * - B站 / 本地：按歌名匹配网易云官方歌词
     */
    suspend fun fetchLyricForSong(
        song: Song,
        cookie: String = "",
        backupBase: String = BackupMusicApiService.DEFAULT_BASE,
        allowApproximateMatch: Boolean = true
    ): LyricResult {
        val s = if (cookie.isNotBlank()) netease.withCookie(cookie) else netease
        return when (song.source) {
            "netease" -> {
                val r = runCatching {
                    s.getLyric(song.id.removePrefix("netease_"))
                }.getOrDefault(LyricResult())
                if (r.lines.isEmpty()) LyricResult()
                else r.copy(sourceLabel = "网易云官方歌词", matchConfidence = 1f)
            }
            "backup" -> {
                val (platform, keyword, index) = parseBackupId(song.id)
                val raw = runCatching {
                    backup(backupBase).fetchLrc(keyword, index, platform)
                }.getOrDefault("")
                if (raw.isNotBlank()) {
                    val lines = s.parseLrc(raw)
                    if (lines.isNotEmpty()) LyricResult(
                        rawLrc = raw, lines = lines,
                        sourceLabel = "备用音源自带歌词", matchConfidence = 1f
                    ) else approximate(song, cookie, allowApproximateMatch)
                } else approximate(song, cookie, allowApproximateMatch)
            }
            else -> approximate(song, cookie, allowApproximateMatch)
        }
    }

    private suspend fun approximate(song: Song, cookie: String, allow: Boolean): LyricResult =
        if (allow) fetchLyricByTitle(song.title, song.artist, cookie, strict = true)
        else LyricResult(sourceLabel = "已关闭按歌名自动匹配，可在「我的」中开启")

    fun getRandomShareText(): String = netease.getRandomText()
}
