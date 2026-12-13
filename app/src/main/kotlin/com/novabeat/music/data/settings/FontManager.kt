package com.novabeat.music.data.settings

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/**
 * 用户自定义字体（.ttf / .otf）。
 *
 * 文件通过 SAF 复制到应用私有目录后由系统 [Typeface] 解析，经主题套到全部排版角色；
 * 不读取系统字体目录、不写入外部存储、不上传。解析失败的文件直接删掉不落盘。
 */
object FontManager {

    val ACCEPT_MIMES = arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/x-font-otf", "*/*")

    private val cache = HashMap<String, Typeface>()

    /** 返回（本机路径, 显示名）；扩展名不符或字体无法解析时返回 null。 */
    fun import(context: Context, uri: Uri, name: String): Pair<String, String>? {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext != "ttf" && ext != "otf") return null
        val dir = File(context.filesDir, "fonts").apply { mkdirs() }
        val dest = File(dir, "custom_${uri.toString().hashCode()}.$ext")
        val ok = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            } != null
        }.getOrDefault(false)
        if (!ok || dest.length() < 64) { dest.delete(); return null }
        val tf = runCatching { Typeface.createFromFile(dest) }.getOrNull()
        if (tf == null) { dest.delete(); return null }
        synchronized(cache) {
            val old = cache.keys.toList()
            cache.clear()
            old.forEach { runCatching { File(it).delete() } }
            cache[dest.absolutePath] = tf
        }
        return dest.absolutePath to name
    }

    fun typeface(path: String): Typeface? {
        if (path.isBlank()) return null
        return synchronized(cache) {
            cache[path] ?: run {
                if (!File(path).isFile) null
                else runCatching { Typeface.createFromFile(File(path)) }.getOrNull()?.also { cache[path] = it }
            }
        }
    }

    fun clear() = synchronized(cache) {
        cache.keys.toList().forEach { runCatching { File(it).delete() } }
        cache.clear()
    }
}
