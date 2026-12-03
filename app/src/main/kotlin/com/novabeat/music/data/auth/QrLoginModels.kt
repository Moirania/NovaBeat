/*
 * 移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom  ·  GPL-3.0-or-later
 * Copyright (C) 2025 NeriPlayer developers
 *
 * 本文件为原源码的适配移植：仅替换包名、日志门面与网络代理注入点，
 * 登录协议、加密与轮询逻辑保持原实现。NovaBeat 同为 GPL-3.0 发布。
 * 致谢与应用内署名见 docs/NeriPlayer登录移植与署名.md。
 */
package com.novabeat.music.data.auth

data class NeteaseQrLoginSession(
    val key: String,
    val chainId: String,
    val ydDeviceToken: String,
    val seedCookieKeys: Set<String>,
    val qrContent: String
)

data class NeteaseQrLoginCheckResult(
    val code: Int,
    val message: String,
    val cookies: Map<String, String> = emptyMap()
) {
    val isConfirmed: Boolean
        get() = code == 803
}

data class NeteaseQrHttpResult(
    val text: String,
    val refreshToken: String = ""
)

data class NeteaseYdDeviceSnapshot(
    val token: String = "",
    val sDeviceId: String = "",
    val cookies: Map<String, String> = emptyMap()
)

data class BiliQrLoginSession(
    val key: String,
    val qrContent: String
)

data class BiliQrLoginCheckResult(
    val code: Int,
    val message: String,
    val cookies: Map<String, String> = emptyMap()
) {
    val isConfirmed: Boolean
        get() = code == 0
}

