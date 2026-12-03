/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.platform.youtube.api.protocol

import java.util.Locale
import moe.ouom.neriplayer.data.model.youtube.music.YouTubeCatalogPolicy

object YouTubeCatalogSource {
    private class Providers(val policy: () -> YouTubeCatalogPolicy, val systemLocale: () -> Locale)
    private val defaults = object : YouTubeCatalogPolicy {}

    @Volatile
    private var providers = Providers({ defaults }, Locale::getDefault)

    fun bind(policy: () -> YouTubeCatalogPolicy, systemLocale: () -> Locale) {
        providers = Providers(policy, systemLocale)
    }

    internal val policy: YouTubeCatalogPolicy get() = providers.policy()
    internal fun systemLocale(): Locale = providers.systemLocale()
}
