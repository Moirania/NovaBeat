/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.data.model.youtube.music

import java.util.Locale

data class YouTubeMusicRequestLocale(
    val hl: String,
    val gl: String
) {
    val acceptLanguage: String
        get() {
            val base = Locale.forLanguageTag(hl).language
            return listOfNotNull(hl, base.takeUnless { it.isBlank() || it == hl }?.let { "$it;q=0.9" })
                .joinToString(",")
        }
}
