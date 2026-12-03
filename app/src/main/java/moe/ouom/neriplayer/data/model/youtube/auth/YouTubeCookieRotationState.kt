/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.data.model.youtube.auth

/** 服务端没告诉我们周期时的兜底, 与它自己声明的 600 秒一致 */
const val ROTATION_DEFAULT_INTERVAL_MS = 600_000L

data class YouTubeCookieRotationState(
    val lastRotatedAtMs: Long = 0L,
    val rotationIntervalMs: Long = ROTATION_DEFAULT_INTERVAL_MS,
    val consecutiveRejections: Int = 0
)
