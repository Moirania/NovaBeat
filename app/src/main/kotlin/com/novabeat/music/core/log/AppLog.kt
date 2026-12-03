package com.novabeat.music.core.log

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 全局调试日志：覆盖启动、生命周期、导航、设置、搜索、音源、播放、下载、歌单与错误。
 *
 * 内存环形缓冲 + 追加写盘，由用户在设置里主动导出 .log 文件。
 * 只记录诊断信息，不记录账号、Cookie、完整播放直链或用户文件内容；
 * 导出的文件名带设备名与日期时间，方便多次导出不撞名、发回时能对上机器。
 */
object AppLog {

    /** 常用分类，便于按 tag 过滤；仍可直接传自定义 tag。 */
    object Tag {
        const val APP = "App"
        const val LIFE = "Lifecycle"
        const val UI = "UI"
        const val SETTINGS = "Settings"
        const val SEARCH = "SEARCH"
        const val PLAYBACK = "PLAYBACK"
        const val SOURCE = "SOURCE"
        const val LIBRARY = "Library"
        const val DOWNLOAD = "Download"
        const val HTTP = "HTTP"
        const val MF = "MF"
        const val ERROR = "Error"
    }

    private const val MAX_LINES = 4000
    private const val MAX_FILE_BYTES = 4 * 1024 * 1024
    private val lock = Any()
    private val lines = ArrayDeque<String>()
    // SimpleDateFormat 非线程安全，日志来自多个协程线程，用 ThreadLocal 隔离。
    private val fmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
    }
    private val nameFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
    }
    private fun now(): String = fmt.get()!!.format(Date())
    private fun stamp(): String = nameFmt.get()!!.format(Date())
    @Volatile private var dir: File? = null
    @Volatile private var file: File? = null
    @Volatile private var started = false
    @Volatile private var sessionId: String = ""
    @Volatile private var header: String = ""
    @Volatile private var versionName: String = "unknown"

    /** 文件名安全化：保留字母数字、点、连字符、下划线，其余换下划线。 */
    private fun fileSafe(s: String): String = s.trim()
        .replace(Regex("""[^A-Za-z0-9._\-]"""), "_").take(64).ifBlank { "unknown" }

    private fun deviceName(): String {
        val raw = Build.MODEL?.takeIf { it.isNotBlank() } ?: Build.DEVICE ?: "Android"
        // 文件名安全：只留字母数字、下划线与连字符，中文机型保留但不留空格/斜杠。
        return raw.trim().replace(Regex("""[\\/:*?"<>|\s]+"""), "_").take(32).ifBlank { "Android" }
    }

    /** 导出文件名：软件名-版本号-设备型号-yyyyMMdd_HHmmss.log */
    fun exportName(): String =
        "NovaBeat-${fileSafe(versionName)}-${deviceName()}-${stamp()}.log"

    fun init(app: Application) {
        synchronized(lock) {
            if (started) return
            dir = File(app.filesDir, "logs").apply { mkdirs() }
            file = File(dir!!, "novabeat.log")
            started = true
            sessionId = "S" + stamp() + "_" +
                Integer.toHexString(System.identityHashCode(this))
            val pm = app.packageManager
            val ver = runCatching { pm.getPackageInfo(app.packageName, 0).versionName }.getOrDefault("?")
            versionName = ver ?: "unknown"
            val vcode = runCatching {
                val p = pm.getPackageInfo(app.packageName, 0)
                if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()
            }.getOrDefault(-1L)
            header = buildString {
                appendLine("NovaBeat 全局调试日志")
                appendLine("导出时间：${now()}（${TimeZone.getDefault().id}）")
                appendLine("会话 ID：$sessionId")
                appendLine("应用版本：$ver (code=$vcode)  包名：${app.packageName}")
                appendLine("设备：${Build.MANUFACTURER} / ${Build.MODEL} / ${Build.DEVICE}")
                appendLine("系统：Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})  ${Build.DISPLAY}")
                appendLine("ABI：${Build.SUPPORTED_ABIS.joinToString(",")}  语言：${Locale.getDefault()}")
                appendLine("内存级别：${Runtime.getRuntime().maxMemory() / 1024 / 1024}MB 上限")
                appendLine("说明：不含账号、Cookie、完整播放直链与用户文件内容；仅记录状态与错误摘要。")
                appendLine("覆盖：启动 / 生命周期 / 导航 / 设置 / 搜索 / 音源 / 播放 / 下载 / 歌单 / 错误")
                appendLine("----------------------------------------")
            }
        }
        i(Tag.APP, "=== session start $sessionId ===")
        i(Tag.APP, "设备 ${Build.MANUFACTURER} ${Build.MODEL} Android ${Build.VERSION.RELEASE} API ${Build.VERSION.SDK_INT}")
    }

    private fun write(level: String, tag: String, msg: String) {
        val safe = msg.replace('\n', ' ').replace('\r', ' ').take(1000)
        val line = "${now()} $level/$tag: $safe"
        synchronized(lock) {
            lines.addLast(line)
            while (lines.size > MAX_LINES) lines.removeFirst()
            val f = file ?: return
            try {
                if (f.exists() && f.length() > MAX_FILE_BYTES) {
                    val bak = File(f.parentFile, "novabeat.log.1")
                    runCatching { f.copyTo(bak, overwrite = true) }
                    f.writeText("", Charsets.UTF_8)
                    lines.addLast("${now()} I/${Tag.APP}: 日志已轮转，旧内容见 novabeat.log.1")
                }
                FileOutputStream(f, true).use { it.write((line + "\n").toByteArray(Charsets.UTF_8)) }
            } catch (_: Exception) { }
        }
    }

    fun d(tag: String, msg: String) = write("D", tag, msg)
    fun i(tag: String, msg: String) = write("I", tag, msg)
    fun w(tag: String, msg: String) = write("W", tag, msg)
    fun e(tag: String, msg: String) = write("E", tag, msg)

    /** UI / 交互事件统一走这里，方便在日志里按 UI 过滤。 */
    fun event(what: String, detail: String = "") =
        i(Tag.UI, "$what${if (detail.isBlank()) "" else "：$detail"}")

    fun snapshot(): List<String> = synchronized(lock) { lines.toList() }

    fun text(): String = synchronized(lock) {
        buildString {
            append(header)
            appendLine("本次导出行数：${lines.size}（内存缓冲上限 $MAX_LINES）")
            appendLine("----------------------------------------")
            lines.forEach { appendLine(it) }
            appendLine("----------------------------------------")
            appendLine("=== 导出结束 ===")
        }
    }

    fun clear() = synchronized(lock) {
        lines.clear()
        runCatching { file?.writeText("", Charsets.UTF_8) }
        i(Tag.APP, "日志已清空")
    }

    /** 导出到用户通过系统文件选择器指定的 URI。 */
    fun export(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { os ->
            os.write(text().toByteArray(Charsets.UTF_8))
            os.flush()
        } ?: return false
        true
    }.getOrElse {
        e(Tag.ERROR, "导出失败：${it.message?.take(120)}")
        false
    }
}
