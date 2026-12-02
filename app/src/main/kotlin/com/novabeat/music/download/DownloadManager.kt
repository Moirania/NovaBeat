package com.novabeat.music.download

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.novabeat.music.data.remote.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** 一次下载的结果：可直接播放的 URI 与给用户的落盘位置说明。 */
data class SavedAudio(val uri: String, val where: String)

/**
 * 下载：歌曲落到公共「音乐/NovaBeat」目录，能在系统文件管理器与其他播放器里看到；
 * 播客单集仍放应用私有目录。API 29+ 走 MediaStore，API 28 走公共目录 + 媒体扫描。
 * 只保存已解析到、能播放的直链；不处理加密、DRM 或会员内容。
 */
class DownloadManager(private val context: Context) {
    private val dir: File get() = File(context.filesDir, "downloads").apply { mkdirs() }

    fun localFile(key: String): File = File(dir, key.filter { it.isLetterOrDigit() || it == '_' }.take(80) + ".audio")

    private fun extOf(url: String, contentType: String): String {
        val path = runCatching { URL(url).path.lowercase() }.getOrDefault("")
        listOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav", "mp4", "webm").firstOrNull {
            path.endsWith(".$it")
        }?.let { return it }
        return when {
            contentType.contains("mpeg") -> "mp3"
            contentType.contains("mp4") || contentType.contains("m4a") -> "m4a"
            contentType.contains("flac") -> "flac"
            contentType.contains("ogg") -> "ogg"
            else -> "audio"
        }
    }

    private fun mimeOf(ext: String): String = when (ext) {
        "mp3" -> "audio/mpeg"; "m4a", "mp4" -> "audio/mp4"; "aac" -> "audio/aac"
        "flac" -> "audio/flac"; "ogg", "opus" -> "audio/ogg"; "wav" -> "audio/wav"
        else -> "audio/mpeg"
    }

    private fun safeName(name: String): String =
        name.map { if (it in "/\\:*?\"<>|\r\n") ' ' else it }.joinToString("")
            .trim().take(60).ifBlank { "NovaBeat" }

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

    /** 歌曲：公共音乐目录；失败时明确报错，不再悄悄塞进私有目录让用户找不到。 */
    suspend fun downloadToMusic(
        url: String, name: String, artist: String = "", referer: String = "",
        onProgress: suspend (Float) -> Unit = {},
    ): Result<SavedAudio> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL(url).openConnection() as HttpURLConnection
            val contentType = try {
                conn.connectTimeout = 15_000; conn.readTimeout = 30_000
                conn.setRequestProperty("User-Agent", Http.UA)
                if (referer.isNotBlank()) conn.setRequestProperty("Referer", referer)
                conn.contentType.orEmpty().lowercase()
            } finally { conn.disconnect() }
            val ext = extOf(url, contentType)
            val fileName = "${safeName(name)}.$ext"
            val mime = mimeOf(ext)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Audio.Media.MIME_TYPE, mime)
                    put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/NovaBeat")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                    put(MediaStore.Audio.Media.TITLE, name)
                    put(MediaStore.Audio.Media.ARTIST, artist.ifBlank { "NovaBeat" })
                }
                val uri = context.contentResolver.insert(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values
                ) ?: error("无法在公共音乐目录创建文件")
                val out = context.contentResolver.openOutputStream(uri) ?: error("无法写入公共音乐目录")
                out.use { copyTo(url, it, referer, onProgress) }
                values.clear(); values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
                SavedAudio(uri.toString(), "音乐/NovaBeat/$fileName")
            } else {
                val publicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "NovaBeat")
                val canWrite = publicDir.exists() || publicDir.mkdirs()
                if (canWrite) {
                    val file = File(publicDir, fileName)
                    FileOutputStream(file).use { copyTo(url, it, referer, onProgress) }
                    MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(mime), null)
                    SavedAudio(Uri.fromFile(file).toString(), "音乐/NovaBeat/$fileName")
                } else {
                    // 没拿到存储权限时仍能离线播放，只是不出现在系统音乐库。
                    val file = File(dir, fileName)
                    FileOutputStream(file).use { copyTo(url, it, referer, onProgress) }
                    SavedAudio(Uri.fromFile(file).toString(), "应用私有目录（未获存储权限）")
                }
            }
        }
    }

    private suspend fun copyTo(
        url: String, output: java.io.OutputStream, referer: String,
        onProgress: suspend (Float) -> Unit,
    ) {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000; conn.readTimeout = 30_000
            conn.setRequestProperty("User-Agent", Http.UA)
            if (referer.isNotBlank()) conn.setRequestProperty("Referer", referer)
            val total = conn.contentLength.toFloat().coerceAtLeast(1f)
            conn.inputStream.use { input ->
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

    /** 删除公共目录里的歌曲；兼容旧版本留在私有目录的 file://。 */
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
