@file:OptIn(androidx.media3.common.util.UnstableApi::class)
package com.novabeat.music.download

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.novabeat.music.core.log.AppLog
import com.novabeat.music.data.remote.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.ouom.neriplayer.core.player.engine.datasource.BiliStreamHeaders
import moe.ouom.neriplayer.platform.bilibili.api.stream.BiliStreamCredentialInterceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit

/** 一次下载的结果：可直接播放的 URI 与给用户的落盘位置说明（音频与视频共用）。 */
data class SavedAudio(val uri: String, val where: String)

/**
 * 下载：音频落到公共「音乐/NovaBeat」，视频落到「电影/NovaBeat」，能在系统文件管理器与其他播放器里看到；
 * 播客单集仍放应用私有目录。API 29+ 走 MediaStore，API 28 走公共目录 + 媒体扫描。
 *
 * B站修复：旧版用裸 HttpURLConnection + Android UA + 带斜杠的 Referer，且只取第一条直链，
 * 而 B站 CDN 要 PC UA / 无斜杠 Referer / 登录 Cookie / Range，且高码率稿件首条常是 403 的
 * mcdn 镜像。现在复用播放链路移植的 NeriPlayer BiliStreamHeaders，并对全部候选逐条重试。
 * 只保存已解析到、能播放的直链；不处理加密、DRM 或会员内容。
 */
class DownloadManager(private val context: Context) {
    private val dir: File get() = File(context.filesDir, "downloads").apply { mkdirs() }
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addNetworkInterceptor(BiliStreamCredentialInterceptor())
            .build()
    }

    fun localFile(key: String): File =
        File(dir, key.filter { it.isLetterOrDigit() || it == '_' }.take(80) + ".audio")

    private fun extOf(url: String, contentType: String, default: String): String {
        val path = runCatching { URL(url).path.lowercase() }.getOrDefault("")
        listOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav", "mp4", "webm", "flv").firstOrNull {
            path.endsWith(".$it")
        }?.let { return it }
        return when {
            contentType.contains("mpeg") && !contentType.contains("mp4") -> "mp3"
            contentType.contains("mp4") || contentType.contains("m4a") -> "m4a"
            contentType.contains("flac") -> "flac"
            contentType.contains("ogg") -> "ogg"
            else -> default
        }
    }

    private fun mimeOf(ext: String): String = when (ext) {
        "mp3" -> "audio/mpeg"; "m4a", "mp4" -> if (ext == "mp4") "video/mp4" else "audio/mp4"
        "aac" -> "audio/aac"; "flac" -> "audio/flac"; "ogg", "opus" -> "audio/ogg"
        "wav" -> "audio/wav"; "flv", "webm" -> "video/mp4"; else -> "audio/mpeg"
    }

    private fun safeName(name: String): String =
        name.map { if (it in "/\\:*?\"<>|\r\n") ' ' else it }.joinToString("")
            .trim().take(60).ifBlank { "NovaBeat" }

    /** 与播放器完全一致的请求头：保留 Range、PC UA、无斜杠 Referer、登录 Cookie。 */
    private fun headersFor(url: String, cookie: String, referer: String): Map<String, String> {
        val uri = Uri.parse(url)
        val host = BiliStreamHeaders.hostOf(uri)
        val spec = androidx.media3.datasource.DataSpec.Builder().setUri(uri).build()
        val h = if (BiliStreamHeaders.shouldInject(uri, host))
            BiliStreamHeaders.build(spec, host, cookie).httpRequestHeaders.toMutableMap()
        else mutableMapOf("User-Agent" to Http.UA, "Accept" to "*/*")
        // B站部分 CDN 拒绝没有 Range 的整段 GET；下载本来就是全量，加上不消耗额外流量。
        if (BiliStreamHeaders.shouldInject(uri, host)) h["Range"] = "bytes=0-"
        if (referer.isNotBlank() && !h.containsKey("Referer")) h["Referer"] = referer
        return h
    }

    private fun open(url: String, cookie: String, referer: String): Response {
        val req = Request.Builder().url(url).get().apply {
            headersFor(url, cookie, referer).forEach { (k, v) -> header(k, v) }
        }.build()
        val resp = client.newCall(req).execute()
        if (!resp.isSuccessful) {
            val code = resp.code
            resp.close()
            error("HTTP $code")
        }
        return resp
    }

    /** 一次请求同时拿到 Content-Type 与数据流，不再像旧版那样先探测再重开一次连接。 */
    private suspend fun write(resp: Response, output: OutputStream,
                              onProgress: suspend (Float) -> Unit) {
        val body = resp.body ?: error("响应无内容")
        val total = body.contentLength().toFloat().coerceAtLeast(1f)
        body.byteStream().use { input ->
            val buf = ByteArray(64 * 1024)
            var read: Int; var done = 0f; var lastEmit = 0L
            while (input.read(buf).also { read = it } > 0) {
                output.write(buf, 0, read); done += read
                val now = System.currentTimeMillis()
                if (now - lastEmit > 120) { lastEmit = now; onProgress((done / total).coerceIn(0f, 1f)) }
            }
        }
        onProgress(1f)
    }

    /** 逐条尝试候选：403 / 连接失败自动换下一条（upos 主站已排在镜像前面）。 */
    private suspend fun <T> withCandidate(
        urls: List<String>, cookie: String, referer: String,
        block: suspend (Response, String) -> T,
    ): T {
        var last: Throwable? = null
        for ((i, u) in urls.withIndex()) {
            var resp: Response? = null
            try {
                resp = open(u, cookie, referer)
                return block(resp, resp.header("Content-Type").orEmpty().lowercase())
            } catch (e: Throwable) {
                last = e
                AppLog.w("DOWNLOAD", "候选 ${i + 1}/${urls.size} 失败：${e.message?.take(80)}")
            } finally { runCatching { resp?.close() } }
        }
        throw last ?: IllegalStateException("没有可用的直链")
    }

    /** 播客单集：私有目录，保持旧行为。 */
    suspend fun download(
        url: String, key: String, referer: String = "",
        onProgress: suspend (Float) -> Unit = {},
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val target = localFile(key)
            FileOutputStream(target).use { copyTo(url, it, referer, onProgress) }
            "file://${target.absolutePath}"
        }
    }

    /**
     * 歌曲音频：公共音乐目录。B站传全部候选（audio + durl backup），失败自动换线路。
     * 失败时明确报错，不再悄悄塞进私有目录让用户找不到。
     */
    suspend fun downloadToMusic(
        urls: List<String>, name: String, artist: String = "",
        referer: String = "", cookie: String = "",
        onProgress: suspend (Float) -> Unit = {},
    ): Result<SavedAudio> = withContext(Dispatchers.IO) {
        runCatching {
            val candidates = urls.filter { it.startsWith("http") }.distinct()
            if (candidates.isEmpty()) error("没有可用的直链")
            var ext = "audio"
            var mime = "audio/mpeg"
            // 先探第一条成功的响应拿类型，再在同一条响应上落盘，避免二次握手。
            var opened: Response? = null
            try {
                for ((i, u) in candidates.withIndex()) {
                    try {
                        val r = open(u, cookie, referer)
                        opened = r
                        val ct = r.header("Content-Type").orEmpty().lowercase()
                        ext = extOf(u, ct, "m4a")
                        mime = mimeOf(ext)
                        break
                    } catch (e: Throwable) {
                        AppLog.w("DOWNLOAD", "音频候选 ${i + 1}/${candidates.size} 失败：${e.message?.take(80)}")
                    }
                }
                val r = opened ?: error("所有直链均不可用（B站可能返回 403，请确认已登录且线路可用）")
                val fileName = "${safeName(name)}.$ext"
                val saved = insertAudio(fileName, mime, name, artist) { out ->
                    r.use { write(it, out, onProgress) }
                }
                saved
            } finally { runCatching { opened?.close() } }
        }
    }

    private suspend fun insertAudio(
        fileName: String, mime: String, name: String, artist: String,
        writer: suspend (OutputStream) -> Unit,
    ): SavedAudio {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, if (mime.startsWith("video")) "audio/mp4" else mime)
                put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/NovaBeat")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
                put(MediaStore.Audio.Media.TITLE, name)
                put(MediaStore.Audio.Media.ARTIST, artist.ifBlank { "NovaBeat" })
            }
            val uri = context.contentResolver.insert(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values
            ) ?: error("无法在公共音乐目录创建文件")
            val out = context.contentResolver.openOutputStream(uri) ?: error("无法写入公共音乐目录")
            try { writer(out) } finally { out.close() }
            values.clear(); values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            return SavedAudio(uri.toString(), "音乐/NovaBeat/$fileName")
        }
        val publicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "NovaBeat")
        val canWrite = publicDir.exists() || publicDir.mkdirs()
        val file = if (canWrite) File(publicDir, fileName) else File(dir, fileName)
        val fout = FileOutputStream(file)
        try { writer(fout) } finally { fout.close() }
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(mime), null)
        return SavedAudio(Uri.fromFile(file).toString(),
            if (canWrite) "音乐/NovaBeat/$fileName" else "应用私有目录（未获存储权限）")
    }

    /**
     * B站视频下载：优先 fnval=0 的 durl 合并流（音视频同轨，直接存成 mp4）；
     * 只有 dash 分离流时分别下载 video / audio，再用 MediaMuxer 本地封装成一个 mp4。
     * 封装不解码，不受设备 MediaCodec 支持范围限制。
     */
    suspend fun downloadBiliVideo(
        combined: List<String>, videos: List<String>, audios: List<String>,
        name: String, artist: String, cookie: String,
        onProgress: suspend (Float) -> Unit = {},
    ): Result<SavedAudio> = withContext(Dispatchers.IO) {
        runCatching {
            val ref = BiliStreamHeaders.BILI_REFERER
            val fileName = "${safeName(name)}.mp4"
            if (combined.isNotEmpty()) {
                AppLog.i("DOWNLOAD", "B站视频：使用 durl 合并流，${combined.size} 条候选")
                withCandidate(combined, cookie, ref) { r, ct ->
                    val ext = when {
                        ct.contains("flv") || r.request.url.encodedPath.endsWith(".flv") -> "flv"
                        else -> "mp4"
                    }
                    insertVideo("${safeName(name)}.$ext", "video/mp4") { out ->
                        r.use { write(it, out, onProgress) }
                    }
                }
            } else {
                if (videos.isEmpty() || audios.isEmpty())
                    error("该稿件既没有合并流也没有分离流，无法下载视频")
                AppLog.i("DOWNLOAD", "B站视频：dash 分离流合并，video=${videos.size} audio=${audios.size}")
                val vFile = File(context.cacheDir, "nb_dl_video_${System.currentTimeMillis()}.m4s")
                val aFile = File(context.cacheDir, "nb_dl_audio_${System.currentTimeMillis()}.m4s")
                val outFile = File(context.cacheDir, "nb_dl_mux_${System.currentTimeMillis()}.mp4")
                try {
                    withCandidate(videos, cookie, ref) { r, _ ->
                        val o = FileOutputStream(vFile)
                        try { r.use { write(it, o) { onProgress(it * 0.45f) } } } finally { o.close() }
                        Unit
                    }
                    withCandidate(audios, cookie, ref) { r, _ ->
                        val o = FileOutputStream(aFile)
                        try { r.use { write(it, o) { onProgress(0.45f + it * 0.45f) } } } finally { o.close() }
                        Unit
                    }
                    mux(vFile, aFile, outFile)
                    onProgress(0.95f)
                    val saved = insertVideo(fileName, "video/mp4") { out ->
                        outFile.inputStream().use { it.copyTo(out) }
                    }
                    onProgress(1f)
                    saved
                } catch (e: Throwable) {
                    AppLog.w("DOWNLOAD", "分离流合并失败，改为分别保存：${e.message?.take(100)}")
                    // 某些编码（AV1 / HEVC）MediaMuxer 不接受，降级为两个可独立打开的文件。
                    val a = insertVideo("${safeName(name)}_画面.mp4", "video/mp4") { o ->
                        vFile.inputStream().use { it.copyTo(o) }
                    }
                    insertAudio("${safeName(name)}_音频.m4a", "audio/mp4", name, artist) { o ->
                        aFile.inputStream().use { it.copyTo(o) }
                    }
                    SavedAudio(a.uri, "电影/NovaBeat/${safeName(name)}_画面.mp4（另存同名音频）")
                } finally {
                    vFile.delete(); aFile.delete(); outFile.delete()
                }
            }
        }
    }

    private suspend fun insertVideo(fileName: String, mime: String,
                                    writer: suspend (OutputStream) -> Unit): SavedAudio {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, mime)
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/NovaBeat")
                put(MediaStore.Video.Media.IS_PENDING, 1)
                put(MediaStore.Video.Media.TITLE, fileName.removeSuffix(".mp4"))
                put(MediaStore.Video.Media.ARTIST, "NovaBeat")
            }
            val uri = context.contentResolver.insert(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values
            ) ?: error("无法在公共电影目录创建文件")
            val out = context.contentResolver.openOutputStream(uri) ?: error("无法写入公共电影目录")
            try { writer(out) } finally { out.close() }
            values.clear(); values.put(MediaStore.Video.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            return SavedAudio(uri.toString(), "电影/NovaBeat/$fileName")
        }
        val publicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "NovaBeat")
        val canWrite = publicDir.exists() || publicDir.mkdirs()
        val file = if (canWrite) File(publicDir, fileName) else File(dir, fileName)
        val fout = FileOutputStream(file)
        try { writer(fout) } finally { fout.close() }
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(mime), null)
        return SavedAudio(Uri.fromFile(file).toString(),
            if (canWrite) "电影/NovaBeat/$fileName" else "应用私有目录（未获存储权限）")
    }

    /** 把两个 fMP4 分片封装成一个普通 mp4；只搬运样本，不解码。 */
    private fun mux(video: File, audio: File, out: File) {
        val vEx = MediaExtractor(); val aEx = MediaExtractor()
        val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            vEx.setDataSource(video.absolutePath); aEx.setDataSource(audio.absolutePath)
            fun pick(ex: MediaExtractor, prefix: String): Int {
                for (i in 0 until ex.trackCount) {
                    val mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith(prefix)) return i
                }
                return -1
            }
            val vi = pick(vEx, "video/"); val ai = pick(aEx, "audio/")
            if (vi < 0 || ai < 0) error("分离流里找不到视频或音频轨")
            vEx.selectTrack(vi); aEx.selectTrack(ai)
            val vTrack = muxer.addTrack(vEx.getTrackFormat(vi))
            val aTrack = muxer.addTrack(aEx.getTrackFormat(ai))
            muxer.start()
            fun pump(ex: MediaExtractor, track: Int) {
                val info = MediaCodec.BufferInfo()
                val buf = ByteBuffer.allocate(1024 * 1024)
                while (true) {
                    val size = ex.readSampleData(buf, 0)
                    if (size < 0) break
                    info.set(0, size, ex.sampleTime, ex.sampleFlags)
                    muxer.writeSampleData(track, buf, info)
                    ex.advance()
                }
            }
            pump(vEx, vTrack); pump(aEx, aTrack)
        } finally {
            runCatching { muxer.stop() }; runCatching { muxer.release() }
            vEx.release(); aEx.release()
        }
    }

    /** 播客沿用：旧的直连写法，referer 只给普通站点。 */
    private suspend fun copyTo(
        url: String, output: OutputStream, referer: String,
        onProgress: suspend (Float) -> Unit,
    ) {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000; conn.readTimeout = 30_000
            conn.setRequestProperty("User-Agent", Http.UA)
            if (referer.isNotBlank()) conn.setRequestProperty("Referer", referer)
            val total = conn.contentLength.toFloat().coerceAtLeast(1f)
            conn.inputStream.use { input: InputStream ->
                val buf = ByteArray(64 * 1024)
                var read: Int; var done = 0f; var lastEmit = 0L
                while (input.read(buf).also { read = it } > 0) {
                    output.write(buf, 0, read); done += read
                    val now = System.currentTimeMillis()
                    if (now - lastEmit > 120) { lastEmit = now; onProgress((done / total).coerceIn(0f, 1f)) }
                }
            }
            onProgress(1f)
        } finally { conn.disconnect() }
    }

    fun delete(key: String) { localFile(key).delete() }
    fun exists(key: String): Boolean = localFile(key).length() > 0

    /** 删除公共目录里的歌曲 / 视频；兼容旧版本留在私有目录的 file://。 */
    fun deletePublic(uriOrPath: String) {
        runCatching {
            when {
                uriOrPath.startsWith("content://") ->
                    context.contentResolver.delete(Uri.parse(uriOrPath), null, null)
                uriOrPath.startsWith("file://") -> File(uriOrPath.removePrefix("file://")).delete()
            }
        }
    }
}
