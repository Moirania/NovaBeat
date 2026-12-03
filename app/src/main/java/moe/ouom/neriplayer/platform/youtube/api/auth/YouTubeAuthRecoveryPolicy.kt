/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.platform.youtube.api.auth

fun extractYouTubeRequestFailureCode(error: Throwable): Int? {
    val message = error.message.orEmpty()
    return Regex("""request failed:\s*(\d{3})""", RegexOption.IGNORE_CASE)
        .find(message)
        ?.groupValues
        ?.getOrNull(1)
        ?.toIntOrNull()
}

fun isYouTubeAuthRecoverableFailure(error: Throwable): Boolean {
    return extractYouTubeRequestFailureCode(error) in setOf(401, 403, 429)
}

fun shouldStartYouTubeWebAuthRecovery(error: Throwable): Boolean {
    return extractYouTubeRequestFailureCode(error) == 401
}
