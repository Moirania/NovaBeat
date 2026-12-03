/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.network.security

import java.util.Locale

private fun normalizeHostValidationValue(host: String): String {
    return host.trim().trim('.').lowercase(Locale.US)
}

fun String.matchesRootDomain(rootDomain: String): Boolean {
    val normalizedHost = normalizeHostValidationValue(this)
    val normalizedRoot = normalizeHostValidationValue(rootDomain)
    if (normalizedHost.isBlank() || normalizedRoot.isBlank()) {
        return false
    }
    return normalizedHost == normalizedRoot || normalizedHost.endsWith(".$normalizedRoot")
}
