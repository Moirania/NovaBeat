package com.novabeat.music.core.log

import android.app.Application
import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 全局调试日志：内存环形缓冲 + 追加写盘，可由用户在设置里导出 .log 文件。
 *
 * 只记录诊断信息（网络状态、插件装载、搜索与取流结果），不记录账号、Cookie、
 * 音源直链全文或任何用户内容；导出完全由用户主动触发。
 */
object AppLog {

    private const val MAX_LINES = 1200
    private const val MAX_FILE_BYTES = 2 * 1024 * 1024
    private val lock = Any()
    private val lines = ArrayDeque<String>()
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    @Volatile private var dir: File? = null
    @Volatile private var file: File? = null
    @Volatile private var started = false

    fun init(app: Application) {
        synchronized(lock) {
            if (started) return
            dir = File(app.filesDir, "logs").apply { mkdirs() }
            file = File(dir!!, "novabeat.log")
            started = true
        }
        i("AppLog", "=== session start ===")
    }

    private fun write(level: String, tag: String, msg: String) {
        val safe = msg.replace('\n', ' ').replace('\r', ' ').take(800)
        val line = "${fmt.format(Date())} $level/$tag: $safe"
        synchronized(lock) {
            lines.addLast(line)
            while (lines.size > MAX_LINES) lines.removeFirst()
            val f = file ?: return
            try {
                if (f.exists() && f.length() > MAX_FILE_BYTES) {
                    val bak = File(f.parentFile, "novabeat.log.1")
                    runCatching { f.copyTo(bak, overwrite = true) }
                    f.writeText("", Charsets.UTF_8)
                }
                FileOutputStream(f, true).use { it.write((line + "\n").toByteArray(Charsets.UTF_8)) }
            } catch (_: Exception) { }
        }
    }

    fun d(tag: String, msg: String) = write("D", tag, msg)
    fun i(tag: String, msg: String) = write("I", tag, msg)
    fun w(tag: String, msg: String) = write("W", tag, msg)
    fun e(tag: String, msg: String) = write("E", tag, msg)

    fun snapshot(): List<String> = synchronized(lock) { lines.toList() }

    fun text(): String = synchronized(lock) {
        buildString {
            appendLine("NovaBeat 调试日志")
            appendLine("导出时间：${fmt.format(Date())}")
            appendLine("条目数：${lines.size}")
            appendLine("说明：不含账号、Cookie 与完整播放直链；仅记录状态与错误摘要。")
            appendLine("----------------------------------------")
            lines.forEach { appendLine(it) }
        }
    }

    fun clear() = synchronized(lock) {
        lines.clear()
        runCatching { file?.writeText("", Charsets.UTF_8) }
        i("AppLog", "日志已清空")
    }

    /** 导出到用户通过系统文件选择器指定的 URI。 */
    fun export(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { os ->
            os.write(text().toByteArray(Charsets.UTF_8))
            os.flush()
        } ?: return false
        true
    }.getOrElse {
        e("AppLog", "导出失败：${it.message?.take(120)}")
        false
    }
}
