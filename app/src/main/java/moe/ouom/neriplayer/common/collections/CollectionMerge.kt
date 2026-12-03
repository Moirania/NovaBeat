/*
 * 逐文件移植自 NeriPlayer —— https://github.com/cwuom/NeriPlayer
 * 原作者：cwuom / ouom · GPL-3.0-or-later
 * 本文件保留上游原始包名与实现，未改写协议逻辑；仅由 NovaBeat 兼容层提供环境符号。
 */
package moe.ouom.neriplayer.common.collections

/** 保留同一身份首次出现的条目，达到结果上限后停止读取后续输入 */
fun <T, K> Iterable<T>.mergeDistinctBy(
    incoming: Iterable<T>,
    limit: Int = Int.MAX_VALUE,
    keySelector: (T) -> K
): List<T> = (asSequence() + incoming.asSequence())
    .distinctBy(keySelector)
    .take(limit)
    .toList()
