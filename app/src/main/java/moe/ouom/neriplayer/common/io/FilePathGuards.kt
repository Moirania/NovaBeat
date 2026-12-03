/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.common.io

import java.io.File

fun isFileInsideDirectory(file: File, directory: File): Boolean {
    val filePath = runCatching { file.canonicalFile.toPath() }
        .getOrElse { file.absoluteFile.toPath() }
    val directoryPath = runCatching { directory.canonicalFile.toPath() }
        .getOrElse { directory.absoluteFile.toPath() }
    return filePath.startsWith(directoryPath)
}
