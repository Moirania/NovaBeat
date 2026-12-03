/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.network.http.parsing

private val rawCookieDelimiterRegex = Regex("[;\\r\\n]+")

fun parseRawCookieText(raw: String): LinkedHashMap<String, String> {
    val cookies = linkedMapOf<String, String>()
    raw.split(rawCookieDelimiterRegex)
        .asSequence()
        .map(String::trim)
        .filter { it.isNotBlank() }
        .forEach { segment ->
            val delimiterIndex = segment.indexOf('=')
            if (delimiterIndex <= 0) {
                return@forEach
            }
            val key = segment.substring(0, delimiterIndex).trim()
            val value = segment.substring(delimiterIndex + 1).trim()
            if (key.isNotEmpty() && value.isNotEmpty()) {
                cookies[key] = value
            }
        }
    return cookies
}
