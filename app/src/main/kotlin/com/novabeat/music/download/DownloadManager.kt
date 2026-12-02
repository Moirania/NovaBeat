package com.novabeat.music.download

import android.content.Context
import com.novabeat.music.data.remote.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * 单集 / 歌曲下载到应用私有目录，不申请存储权限。
 * 只保存已解析到、能播放的直链；不处理加密、DRM 或会员内容。
 */
class DownloadManager(private val context: Context) {
    private val dir: File get() = File(context.filesDir, "downloads").apply { mkdirs() }

    fun localFile(key: String): File = File(dir, key.filter { it.isLetterOrDigit() || it == '_' }.take(80) + ".audio")

    suspend fun download(
        url: String,
        key: String,
        referer: String = "",
        onProgress: suspend (Float) -> Unit = {},
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val target = localFile(key)
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 15_000
                conn.readTimeout = 30_000
                conn.setRequestProperty("User-Agent", Http.UA)
                if (referer.isNotBlank()) conn.setRequestProperty("Referer", referer)
                val total = conn.contentLength.toFloat().coerceAtLeast(1f)
                conn.inputStream.use { input ->
                    FileOutputStream(target).use { output ->
                        val buf = ByteArray(64 * 1024)
                        var read: Int
                        var done = 0f
                        var lastEmit = 0L
                        while (input.read(buf).also { read = it } > 0) {
                            output.write(buf, 0, read)
                            done += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit > 120) {
                                lastEmit = now
                                onProgress((done / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                onProgress(1f)
            } finally {
                conn.disconnect()
            }
            "file://${target.absolutePath}"
        }
    }

    fun delete(key: String) { localFile(key).delete() }
    fun exists(key: String): Boolean = localFile(key).length() > 0
}
