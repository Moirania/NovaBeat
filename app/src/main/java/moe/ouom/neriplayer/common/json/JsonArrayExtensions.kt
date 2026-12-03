/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.common.json

import org.json.JSONArray
import org.json.JSONObject

/** 只跳过非对象成员和映射返回的 null，业务校验失败仍由调用方处理 */
inline fun <T : Any> JSONArray.mapObjectsNotNull(
    transform: (JSONObject) -> T?
): List<T> = buildList(length()) {
    for (index in 0 until length()) {
        val item = optJSONObject(index) ?: continue
        transform(item)?.let(::add)
    }
}
