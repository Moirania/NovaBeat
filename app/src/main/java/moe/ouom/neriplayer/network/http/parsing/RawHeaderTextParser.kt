/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.network.http.parsing

fun parseRawHeaderText(raw: String): LinkedHashMap<String, String> {
    val headers = linkedMapOf<String, String>()
    raw.lineSequence()
        .map(String::trim)
        .filter { it.isNotBlank() && !it.startsWith(':') }
        .forEach { line ->
            val delimiterIndex = line.indexOf(':')
            if (delimiterIndex <= 0) {
                return@forEach
            }
            val key = line.substring(0, delimiterIndex).trim().lowercase()
            val value = line.substring(delimiterIndex + 1).trim()
            if (key.isNotBlank() && value.isNotBlank()) {
                headers[key] = value
            }
        }
    return headers
}
