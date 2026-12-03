package com.novabeat.music.data.auth

import com.novabeat.music.core.log.AppLog
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * NeriPlayer 源码里的日志门面与 IO 扩展，在本工程内提供等价实现，
 * 使移植文件除包名外不需要改写调用点。
 */
internal object NPLogger {
    fun d(tag: String, msg: String, error: Throwable? = null) =
        AppLog.d(tag, error?.let { "$msg: ${it.message}" } ?: msg)
    fun i(tag: String, msg: String, error: Throwable? = null) =
        AppLog.i(tag, error?.let { "$msg: ${it.message}" } ?: msg)
    fun w(tag: String, msg: String, error: Throwable? = null) =
        AppLog.w(tag, error?.let { "$msg: ${it.message}" } ?: msg)
    fun e(tag: String, msg: String, error: Throwable? = null) =
        AppLog.e(tag, error?.let { "$msg: ${it.message}" } ?: msg)
}

/** 带上限的流读取，防止异常响应把内存打满（原 readBytesLimited 等价实现）。 */
internal fun InputStream.readBytesLimited(limit: Long): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    var total = 0L
    while (total < limit) {
        val n = read(buf, 0, minOf(buf.size.toLong(), limit - total).toInt())
        if (n < 0) break
        out.write(buf, 0, n)
        total += n
    }
    return out.toByteArray()
}
