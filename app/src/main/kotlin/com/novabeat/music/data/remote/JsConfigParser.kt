package com.novabeat.music.data.remote

import org.json.JSONObject

/**
 * 把「写成 .js 的声明式音源配置」转成严格 JSON 文本。
 *
 * 只做**文本规范化，绝不执行脚本**。支持：
 * - `export default {...}` / `module.exports = {...}` / `const cfg = {...}` / 直接 `{...}`
 * - `//` 行注释、`/* */` 块注释（字符串内的 `//` 如 https:// 不受影响）
 * - 单引号字符串、无引号键名、尾逗号（常见 JSON5 写法）
 * - 多个顶层对象时自动挑含 `search` 字段的那个
 *
 * 含函数、箭头函数、require / import / fetch / 模板逻辑的真脚本不在能力内，
 * 会返回明确原因，而不是笼统的「解析失败」。
 *
 * 这是客户端文本规则，不是任何音源格式规范，属于设计决策。
 */
object JsConfigParser {

    data class Outcome(val json: String?, val reason: String = "")

    private val SCRIPT_MARKERS = listOf(
        "function ", "function(", "=>", "require(", "import ", "fetch(",
        "async ", "await ", "new Promise", "XMLHttpRequest", "eval(",
    )

    fun toJson(raw: String): Outcome {
        val src = raw.removePrefix("\uFEFF").trim()
        if (src.isEmpty()) return Outcome(null, "文件是空的")
        // 严格 JSON 直接放行，不做任何改写。
        runCatching { JSONObject(src) }.onSuccess { return Outcome(src) }

        if (SCRIPT_MARKERS.any { src.contains(it) }) {
            return Outcome(null,
                "这是带可执行逻辑的 JS 脚本，不是声明式配置。应用不执行第三方脚本：" +
                    "请把接口地址与字段映射写成纯配置对象（参考「复制配置模板」）。")
        }

        val noComments = stripComments(src)
        val candidates = topLevelObjects(noComments)
        if (candidates.isEmpty()) return Outcome(null, "没找到配置对象：文件里没有 {...} 配置块")

        val normalized = candidates.map { normalize(it) }
        val valid = normalized.firstNotNullOfOrNull { n ->
            runCatching {
                val o = JSONObject(n)
                val hasSearch = o.has("search") || o.has("searchUrl")
                if (hasSearch) n else null
            }.getOrNull()
        }
        if (valid != null) return Outcome(valid)

        // 没有一个对象含 search：给出更准的提示，而不是「格式错误」。
        val firstError = runCatching {
            normalized.firstOrNull()?.let { JSONObject(it); "配置对象缺少 search（或 searchUrl）字段" }
        }.getOrElse { "配置对象不是有效的对象字面量：${it.message.orEmpty().take(60)}" }
        return Outcome(null, firstError ?: "配置对象缺少 search（或 searchUrl）字段")
    }

    /** 去掉注释，字符串内容原样保留，避免误伤 https://。 */
    private fun stripComments(s: String): String {
        val out = StringBuilder()
        var i = 0
        var quote = '\u0000'
        while (i < s.length) {
            val c = s[i]
            if (quote != '\u0000') {
                out.append(c)
                if (c == '\\' && i + 1 < s.length) { out.append(s[i + 1]); i += 2; continue }
                if (c == quote) quote = '\u0000'
                i++; continue
            }
            if (c == '"' || c == '\'' || c == '`') { quote = c; out.append(c); i++; continue }
            if (c == '/' && i + 1 < s.length && s[i + 1] == '/') {
                while (i < s.length && s[i] != '\n') i++
                continue
            }
            if (c == '/' && i + 1 < s.length && s[i + 1] == '*') {
                i += 2
                while (i + 1 < s.length && !(s[i] == '*' && s[i + 1] == '/')) i++
                i = (i + 2).coerceAtMost(s.length)
                out.append(' ')
                continue
            }
            out.append(c); i++
        }
        return out.toString()
    }

    /** 收集所有顶层平衡 {...} 块；字符串内的括号不计入深度。 */
    private fun topLevelObjects(s: String): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < s.length) {
            if (s[i] != '{') { i++; continue }
            val start = i
            var depth = 0
            var quote = '\u0000'
            while (i < s.length) {
                val c = s[i]
                if (quote != '\u0000') {
                    if (c == '\\' && i + 1 < s.length) { i += 2; continue }
                    if (c == quote) quote = '\u0000'
                    i++; continue
                }
                when {
                    c == '"' || c == '\'' || c == '`' -> { quote = c; i++ }
                    c == '{' -> { depth++; i++ }
                    c == '}' -> {
                        depth--; i++
                        if (depth == 0) { out += s.substring(start, i); break }
                    }
                    else -> i++
                }
            }
            if (depth != 0) break // 括号不闭合，交给 JSON 解析报错
        }
        return out
    }

    private data class Seg(val text: String, val isString: Boolean)

    /** 切成字符串段与非字符串段，只对非字符串段做键名/尾逗号规范化。 */
    private fun segments(s: String): List<Seg> {
        val out = mutableListOf<Seg>()
        val buf = StringBuilder()
        var i = 0
        var quote = '\u0000'
        var segStart = 0
        fun flush(isStr: Boolean) {
            if (buf.isNotEmpty()) { out += Seg(buf.toString(), isStr); buf.setLength(0) }
        }
        while (i < s.length) {
            val c = s[i]
            if (quote == '\u0000' && (c == '"' || c == '\'')) {
                flush(false)
                quote = c
                val b = StringBuilder().append('"') // 统一输出双引号
                i++
                while (i < s.length) {
                    val d = s[i]
                    if (d == '\\' && i + 1 < s.length) {
                        val n = s[i + 1]
                        // 单引号字符串里 \' 不需要转义；其余保留
                        if (n == '\'' && quote == '\'') b.append('\'') else { b.append('\\').append(n) }
                        i += 2; continue
                    }
                    if (d == quote) { i++; break }
                    if (d == '"' && quote == '\'') b.append("\\\"") else b.append(d)
                    i++
                }
                b.append('"')
                out += Seg(b.toString(), true)
                quote = '\u0000'
                segStart = i
                continue
            }
            buf.append(c); i++
        }
        flush(false)
        return out
    }

    private val BARE_KEY = Regex("""([{,]\s*)([A-Za-z_$][A-Za-z0-9_$]*)(\s*:)""")
    private val TRAILING_COMMA = Regex(""",(\s*[}\]])""")

    private fun normalize(block: String): String {
        val sb = StringBuilder()
        segments(block).forEach { seg ->
            if (seg.isString) sb.append(seg.text)
            else sb.append(
                TRAILING_COMMA.replace(
                    BARE_KEY.replace(seg.text) { m -> m.groupValues[1] + "\"" + m.groupValues[2] + "\"" + m.groupValues[3] },
                ) { m -> m.groupValues[1] },
            )
        }
        return sb.toString()
    }
}
