package com.novabeat.music.download

/*
 * NovaBeat 26.6.0 下载引擎。
 * 只下载当前已解析到、可播放的直链；复用播放链路的 Referer / UA / Cookie。
 * 不绕过会员、DRM 或地区限制，不内置任何账号或密钥。
 */
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.novabeat.music.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

enum class DownloadLocation(val label: String, val hint: String) {
    PUBLIC("公共音乐目录", "存到 Music/NovaBeat，卸载后保留，可被系统音乐库与其他播放器扫到"),
    PRIVATE("应用私有目录", "不需要任何权限，卸载即删，仅 NovaBeat 内可见")
}

enum class DownloadPhase { QUEUED, RUNNING, DONE, FAILED }

data class DownloadProgress(
    val phase: DownloadPhase = DownloadPhase.QUEUED,
    val progress: Float = 0f,
    val bytes: Long = 0L,
    val message: String = ""
)

data class DownloadRecord(
    val songId: String,
    val title: String,
    val artist: String,
    val album: String,
    val coverUrl: String,
    val source: String,
    val location: DownloadLocation,
    val uri: String,
    val displayName: String,
    val sizeBytes: Long,
    val createdAt: Long,
    val durationMs: Long = 0L
) {
    fun toSong(): Song = Song(
        id = "download_$songId",
        title = title,
        artist = artist,
        album = album,
        coverUrl = coverUrl,
        url = uri,
        durationMs = durationMs,
        format = displayName.substringAfterLast('.', "mp3"),
        isLocal = true,
        filePath = uri,
        source = "downloaded"
    )
}

/** 输出目标：把 MediaStore / 文件两种写入方式收敛成同一个回调接口 */
private class Sink(
    val output: OutputStream,
    val uri: String,
    val location: DownloadLocation,
    val onSuccess: (Long) -> Unit,
    val onFailure: () -> Unit
)

class DownloadManager(private val context: Context) {

    companion object {
        private const val UA =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        private const val PREF = "novabeat_downloads"
        private const val KEY_RECORDS = "records"
        private const val KEY_LOCATION = "location"
    }

    private val prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    private val appPrefs = context.getSharedPreferences("novabeat", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val listType = object : TypeToken<List<DownloadRecord>>() {}.type
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()

    private val _records = MutableStateFlow(loadRecords())
    val records: StateFlow<List<DownloadRecord>> = _records.asStateFlow()

    private val _progress = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    val progress: StateFlow<Map<String, DownloadProgress>> = _progress.asStateFlow()

    private val _location = MutableStateFlow(loadLocation())
    val location: StateFlow<DownloadLocation> = _location.asStateFlow()

    private fun loadRecords(): List<DownloadRecord> = runCatching {
        val raw = prefs.getString(KEY_RECORDS, "") ?: ""
        if (raw.isBlank()) emptyList()
        else gson.fromJson<List<DownloadRecord>>(raw, listType) ?: emptyList()
    }.getOrDefault(emptyList())

    private fun loadLocation(): DownloadLocation = runCatching {
        DownloadLocation.valueOf(prefs.getString(KEY_LOCATION, "PUBLIC") ?: "PUBLIC")
    }.getOrDefault(DownloadLocation.PUBLIC)

    fun setLocation(loc: DownloadLocation) {
        prefs.edit().putString(KEY_LOCATION, loc.name).apply()
        _location.value = loc
    }

    fun saveRecords(list: List<DownloadRecord>) {
        prefs.edit().putString(KEY_RECORDS, gson.toJson(list)).apply()
        _records.value = list
    }

    fun recordFor(songId: String): DownloadRecord? = _records.value.firstOrNull { it.songId == songId }
    fun isDownloaded(songId: String): Boolean = recordFor(songId) != null

    fun delete(record: DownloadRecord) {
        jobs.remove(record.songId)?.cancel()
        runCatching {
            if (record.uri.startsWith("content://")) {
                context.contentResolver.delete(android.net.Uri.parse(record.uri), null, null)
            } else {
                File(record.uri.removePrefix("file://")).delete()
            }
        }
        saveRecords(_records.value.filterNot { it.songId == record.songId })
        _progress.update { it - record.songId }
    }

    fun cancel(songId: String) {
        jobs.remove(songId)?.cancel()
        _progress.update { it - songId }
    }

    private fun Song.downloadId(): String = id.ifBlank { "$title|$artist" }

    fun enqueue(song: Song, url: String, location: DownloadLocation = _location.value) {
        val id = song.downloadId()
        if (url.isBlank() || jobs[id]?.isActive == true) return
        if (isDownloaded(id)) {
            _progress.update { it + (id to DownloadProgress(DownloadPhase.DONE, 1f, message = "已下载")) }
            return
        }
        _progress.update { it + (id to DownloadProgress(DownloadPhase.QUEUED, 0f)) }
        val job = scope.launch {
            _progress.update { it + (id to DownloadProgress(DownloadPhase.RUNNING, 0f)) }
            runCatching { download(song, url, location, id) }
                .onSuccess { record ->
                    saveRecords((listOf(record) + _records.value).distinctBy { it.songId })
                }
                .onFailure { e ->
                    _progress.update {
                        it + (id to DownloadProgress(
                            DownloadPhase.FAILED, 0f,
                            message = e.message?.take(80) ?: "下载失败"
                        ))
                    }
                }
            jobs.remove(id)
        }
        jobs[id] = job
    }

    private suspend fun download(
        song: Song, url: String, location: DownloadLocation, id: String
    ): DownloadRecord = withContext(Dispatchers.IO) {
        val ext = guessExt(url)
        val mime = when (ext) {
            "flac" -> "audio/flac"
            "m4a", "aac" -> "audio/mp4"
            "ogg" -> "audio/ogg"
            "wav" -> "audio/wav"
            else -> "audio/mpeg"
        }
        val name = safeName("${song.title} - ${song.artist}") + ".$ext"

        // 公共目录写入失败（旧版本缺权限等）时自动回退私有目录，避免出现「点了没反应」
        val sink = runCatching { if (location == DownloadLocation.PUBLIC) publicSink(name, mime) else privateSink(name) }
            .getOrElse { privateSink(name) }

        var written = 0L
        var succeeded = false
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 20_000
            conn.readTimeout = 30_000
            conn.instanceFollowRedirects = true
            applyHeaders(conn, url)
            val code = conn.responseCode
            if (code !in 200..299) error("服务端返回 HTTP $code")
            val total = conn.contentLength.toLong().coerceAtLeast(0L)
            conn.inputStream.use { input ->
                sink.output.use { output ->
                    val buf = ByteArray(16 * 1024)
                    var lastEmitAt = 0L
                    var lastEmitBytes = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        written += n
                        // 限流状态推送：最多每 64KB / 120ms 一次，避免高频重组
                        val now = System.currentTimeMillis()
                        if (total > 0 &&
                            (written - lastEmitBytes > 64 * 1024 || now - lastEmitAt > 120)
                        ) {
                            lastEmitAt = now
                            lastEmitBytes = written
                            _progress.update {
                                it + (id to DownloadProgress(
                                    DownloadPhase.RUNNING,
                                    (written.toFloat() / total).coerceIn(0f, 0.99f),
                                    written
                                ))
                            }
                        }
                    }
                    output.flush()
                }
            }
            sink.onSuccess(written)
            succeeded = true
            val record = DownloadRecord(
                songId = id, title = song.title, artist = song.artist,
                album = song.album, coverUrl = song.coverUrl, source = song.source,
                location = sink.location, uri = sink.uri, displayName = name,
                sizeBytes = written, createdAt = System.currentTimeMillis(),
                durationMs = song.durationMs
            )
            _progress.update { it + (id to DownloadProgress(DownloadPhase.DONE, 1f, written)) }
            record
        } finally {
            conn.disconnect()
            if (!succeeded) sink.onFailure()
        }
    }

    private fun publicSink(name: String, mime: String): Sink {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, name)
                put(MediaStore.Audio.Media.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/NovaBeat")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values
            ) ?: error("无法在公共音乐目录创建文件")
            val out = context.contentResolver.openOutputStream(uri)
                ?: error("无法打开公共音乐目录写入流")
            return Sink(
                output = out, uri = uri.toString(), location = DownloadLocation.PUBLIC,
                onSuccess = { size ->
                    val done = ContentValues().apply {
                        put(MediaStore.Audio.Media.IS_PENDING, 0)
                        put(MediaStore.Audio.Media.SIZE, size)
                    }
                    context.contentResolver.update(uri, done, null, null)
                },
                onFailure = { runCatching { context.contentResolver.delete(uri, null, null) } }
            )
        }
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "NovaBeat")
        if (!dir.exists() && !dir.mkdirs()) error("无法创建公共音乐目录（缺少存储权限）")
        val file = File(dir, name)
        return Sink(
            FileOutputStream(file), "file://${file.absolutePath}", DownloadLocation.PUBLIC,
            onSuccess = { }, onFailure = { runCatching { file.delete() } }
        )
    }

    private fun privateSink(name: String): Sink {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "NovaBeat")
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, name)
        return Sink(
            FileOutputStream(file), "file://${file.absolutePath}", DownloadLocation.PRIVATE,
            onSuccess = { }, onFailure = { runCatching { file.delete() } }
        )
    }

    private fun applyHeaders(conn: HttpURLConnection, url: String) {
        val host = runCatching { URL(url).host.orEmpty().lowercase() }.getOrDefault("")
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Accept", "*/*")
        when {
            host.contains("bilibili") || host.contains("hdslb") || host.contains("akamaized") ||
                host.contains("upos") || host.contains("mcdn") || host.contains("mirror") -> {
                conn.setRequestProperty("Referer", "https://www.bilibili.com/")
                conn.setRequestProperty("Origin", "https://www.bilibili.com")
                appPrefs.getString("bili_cookie", "").orEmpty().takeIf { it.isNotBlank() }
                    ?.let { conn.setRequestProperty("Cookie", it) }
            }
            host.contains("126.net") || host.contains("163.com") -> {
                conn.setRequestProperty("Referer", "https://music.163.com/")
                appPrefs.getString("netease_cookie", "").orEmpty().takeIf { it.isNotBlank() }
                    ?.let { conn.setRequestProperty("Cookie", it) }
            }
            else -> conn.setRequestProperty("Referer", "https://music.163.com/")
        }
    }

    private fun guessExt(url: String): String {
        val path = runCatching { URL(url).path.lowercase() }.getOrDefault("")
        return listOf("mp3", "flac", "m4a", "aac", "ogg", "wav")
            .firstOrNull { path.contains(".$it") || path.endsWith(it) } ?: "mp3"
    }

    private fun safeName(s: String): String = s
        .replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]"), "_")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(90)
        .ifBlank { "NovaBeat" }
}
