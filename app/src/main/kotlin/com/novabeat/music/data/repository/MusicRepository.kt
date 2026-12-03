package com.novabeat.music.data.repository

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.os.Build
import android.provider.MediaStore
import com.novabeat.music.core.model.CustomSource
import com.novabeat.music.core.log.AppLog
import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.Track
import com.novabeat.music.data.remote.BackupMusicApi
import com.novabeat.music.data.remote.BilibiliApi
import com.novabeat.music.data.remote.CustomSourceApi
import com.novabeat.music.data.remote.Http
import com.novabeat.music.data.remote.NeteaseApi
import com.novabeat.music.data.remote.YtMusicApi
import com.novabeat.music.data.remote.SubsonicApi
import com.novabeat.music.data.settings.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext

/** 四个音源的统一入口：搜索、地址解析、兜底、封面补齐、歌词、本地扫描。 */
class MusicRepository(
    private val context: Context,
    private val netease: NeteaseApi,
    private val bilibili: BilibiliApi,
    private val backup: BackupMusicApi,
) {
    private val customApi = CustomSourceApi()
    private val ytMusic = YtMusicApi(context)
    private val subsonic = SubsonicApi()

    suspend fun searchCustom(sources: List<CustomSource>, keyword: String): List<Track> = withContext(Dispatchers.IO) {
        sources.flatMap { runCatching { customApi.search(it, keyword) }.getOrDefault(emptyList()) }
            .distinctBy { it.id }
    }

    suspend fun resolveCustom(track: Track, sources: List<CustomSource>): List<String> = withContext(Dispatchers.IO) {
        if (track.url.startsWith("http")) return@withContext listOf(track.url)
        val parts = track.id.removePrefix("custom|").split("|")
        if (parts.size < 2) return@withContext emptyList()
        val src = sources.firstOrNull { it.id == parts[0] } ?: return@withContext emptyList()
        listOfNotNull(runCatching { customApi.resolve(src, parts.drop(1).joinToString("|")) }.getOrNull()
            ?.takeIf { it.isNotBlank() })
    }

    /** BV 号直达 / 分 P 列表 / 收藏夹导入 / 视频合并流，转给 B站 API。 */
    suspend fun biliPages(bvid: String, cookie: String) = bilibili.pages(bvid, cookie)
    suspend fun biliByBvid(bvid: String, cookie: String): List<Track> = bilibili.byBvid(bvid, cookie)
    suspend fun biliFavorites(mediaId: String, cookie: String): List<Track> = bilibili.favorites(mediaId, cookie)
    suspend fun biliParseImport(raw: String) = bilibili.parseImport(raw)
    suspend fun resolveBiliVideoUrl(id: String, cookie: String): List<String> =
        bilibili.resolveVideoUrl(id, cookie)
    /** fnval=0 无 durl 时取 dash 的 (video, audio) 分离流。 */
    suspend fun resolveBiliDashPair(id: String, cookie: String): Pair<String, String>? =
        bilibili.resolveDashPair(id, cookie)
    /** 多档 playurl + 全 backup + upos 主站优先，供 403 降档与多候选轮换。 */
    suspend fun biliStreamSet(id: String, cookie: String) =
        bilibili.streamSet(id, cookie)

    private fun cleanTitle(title: String): String = title
        .substringBefore("(").substringBefore("（")
        .substringBefore("[").substringBefore("【").trim()

    suspend fun search(source: MusicSource?, keyword: String, s: UserSettings): List<Track> = withContext(Dispatchers.IO) {
        runCatching {
            when (source) {
                MusicSource.LOCAL -> scanLocal()
                MusicSource.NETEASE -> netease.search(keyword, s.neteaseCookie)
                // 一次并发拉 3 页（每页 30 条），列表不再只有 20 首。
                MusicSource.BILIBILI -> bilibili.searchPaged(keyword, s.biliCookie, 3)
                MusicSource.BACKUP -> backup.search(keyword, s.backupPlatform, s.backupBase)
                MusicSource.CUSTOM -> emptyList() // 由 ViewModel 用已导入的配置单独检索
                MusicSource.MUSICFREE -> emptyList() // 由 ViewModel 走 MfPluginApi 检索
                MusicSource.YOUTUBE -> ytMusic.search(keyword, s.ytCookie)
                MusicSource.SERVER -> subsonic.search(keyword,
                    SubsonicApi.Config(s.serverUrl, s.serverUser, s.serverPass))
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
            MusicSource.CUSTOM -> emptyList() // 由 ViewModel 传入配置后调用 resolveCustom
            MusicSource.MUSICFREE -> emptyList() // 由 ViewModel 走 MfPluginApi 取流
            MusicSource.YOUTUBE -> ytMusic.resolveUrls(track.id, s.ytCookie)
            MusicSource.SERVER -> subsonic.resolveUrls(track.id,
                SubsonicApi.Config(s.serverUrl, s.serverUser, s.serverPass))
        }.map { Http.playable(it) }.filter { it.isNotBlank() }
    }

    /** 主音源拿不到链接时：按曲名在备用接口三个平台轮询，再尝试 B站。 */
    suspend fun resolveByQuery(title: String, artist: String, s: UserSettings): List<String> = withContext(Dispatchers.IO) {
        val clean = cleanTitle(title)
        if (clean.isBlank()) return@withContext emptyList()
        val platforms = (listOf(s.backupPlatform) + BackupMusicApi.PLATFORMS.map { it.first }).distinct()
        // 并行轮询，避免「4 个平台 × 每个慢请求」串行把 9 秒预算吃光。
        val hit = coroutineScope {
            platforms.map { p ->
                async {
                    runCatching {
                        backup.resolve(clean, 1, p, s.backupBase, 3_000, 5_000)
                    }.getOrDefault("")
                }
            }.awaitAll()
        }.firstOrNull { it.isNotBlank() }
        if (hit != null) return@withContext listOf(Http.playable(hit))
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
            track.lyric.isNotBlank() -> return@withContext track.lyric
            // 网易云自家曲目按 id 精确取词，不会错配。
            track.source == MusicSource.NETEASE ->
                return@withContext netease.lyric(track.id.removePrefix("netease_"), s.neteaseCookie)
        }
        // B站视频标题常只有【4K】【官方MV】【搬运】这类标签、压根没写歌名。
        // 这种情况下任何在线补词都是瞎猜，直接放弃，不再发起检索。
        if (track.source == MusicSource.BILIBILI &&
            !com.novabeat.music.data.lyrics.LyricMatcher.hasUsableSongName(track.title, track.artist)) {
            AppLog.w("Lyric", "B站标题无可识别歌名，放弃在线补词：${track.title}")
            return@withContext ""
        }
        // 非网易云曲目：先抽真歌名，再对搜索结果逐条打分，绝不用 firstOrNull 硬塞。
        val qs = com.novabeat.music.data.lyrics.LyricMatcher.queries(track.title, track.artist)
        if (qs.isEmpty()) {
            AppLog.i("Lyric", "无法从标题抽出歌名，放弃在线补词：${track.title}")
            return@withContext ""
        }
        AppLog.i("Lyric", "补词检索「${track.title}」→ ${qs.size} 条候选：${qs.joinToString(" / ") { it.search }}")
        val scored = mutableListOf<Pair<Track, Double>>()
        withTimeoutOrNull(6_000) {
            coroutineScope {
                qs.map { q -> async {
                    runCatching { netease.search(q.search, s.neteaseCookie) }.getOrDefault(emptyList())
                        .map { c -> c to com.novabeat.music.data.lyrics.LyricMatcher.score(q.target, c.title, track.artist, c.artist) }
                } }.awaitAll().forEach { scored.addAll(it) }
            }
        }
        val best = scored.maxByOrNull { it.second }
        if (best == null) {
            AppLog.i("Lyric", "补词无搜索结果，放弃：「${track.title}」")
            return@withContext ""
        }
        val (hit, score) = best
        AppLog.i("Lyric", "补词最高分 ${"%.2f".format(score)}：「${track.title}」→「${hit.title}」(${hit.artist})")
        // B站标题噪声多，阈值比其它音源更严；候选曲名本身也必须像个歌名。
        val minScore = if (track.source == MusicSource.BILIBILI) 0.70
            else com.novabeat.music.data.lyrics.LyricMatcher.ACCEPT
        if (score < minScore ||
            !com.novabeat.music.data.lyrics.LyricMatcher.isCredibleTarget(hit.title)) {
            // 宁可空歌词，也不显示一首不相干歌的 LRC。
            AppLog.w("Lyric", "拒绝低分/非歌名匹配（${"%.2f".format(score)} < ${minScore}），不显示错歌词")
            return@withContext ""
        }
        runCatching { netease.lyric(hit.id.removePrefix("netease_"), s.neteaseCookie) }.getOrDefault("")
    }

    /** 只把音频后缀或 audio 类 MIME 计入结果；SAF 目录里常有封面与 nfo，不能混进曲库。 */
    private fun isAudio(mime: String, name: String): Boolean {
        if (mime.startsWith("audio/")) return true
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in setOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav", "wma", "ape", "aiff", "mp4", "mkv", "webm")
    }

    /** 递归遍历用户通过 SAF 选中的目录树，构造可播放的 content:// 曲目。 */
    private fun walkTree(
        tree: Uri, parentDocId: String, depth: Int,
        out: MutableList<Pair<Uri, String>>,
    ) {
        if (depth > 6 || out.size >= 3000) return
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        )
        runCatching {
            context.contentResolver.query(children, projection, null, null, null)?.use { c ->
                while (c.moveToNext() && out.size < 3000) {
                    fun str(n: String): String {
                        val i = c.getColumnIndex(n)
                        return if (i >= 0 && !c.isNull(i)) c.getString(i).orEmpty() else ""
                    }
                    val docId = str(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val mime = str(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val name = str(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    if (docId.isBlank()) continue
                    when {
                        mime == DocumentsContract.Document.MIME_TYPE_DIR ->
                            walkTree(tree, docId, depth + 1, out)
                        isAudio(mime, name) ->
                            out += DocumentsContract.buildDocumentUriUsingTree(tree, docId) to name
                    }
                }
            }
        }
    }

    /**
     * 本地扫描：设置了「媒体库文件夹」时只扫这些目录树（SAF，无需存储权限）；
     * 未设置时退回 MediaStore 全盘扫描。两条路径都返回可直接交给播放器的 content:// URI。
     */
    fun scanLocal(folders: List<String> = emptyList()): List<Track> {
        if (folders.isNotEmpty()) {
            val found = mutableListOf<Pair<Uri, String>>()
            folders.forEach { raw ->
                val tree = runCatching { Uri.parse(raw) }.getOrNull() ?: return@forEach
                val rootId = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull()
                    ?: return@forEach
                walkTree(tree, rootId, 0, found)
            }
            return found.distinctBy { it.first.toString() }.mapIndexed { i, (uri, name) ->
                Track(
                    id = "saf_${uri.toString().hashCode()}",
                    title = name.substringBeforeLast('.', name).ifBlank { "未知曲目" },
                    artist = "",
                    album = "",
                    coverUrl = "",
                    url = uri.toString(),
                    durationMs = 0L,
                    source = MusicSource.LOCAL,
                    isLocal = true,
                )
            }
        }
        return scanMediaStore()
    }

    private fun scanMediaStore(): List<Track> {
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
                        artist = str(MediaStore.Audio.Media.ARTIST).let {
                            if (it.isBlank() || it.equals("<unknown>", true) || it.equals("unknown", true)) "未知艺人" else it
                        },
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
