package com.novabeat.music.data.remote

import android.app.Application
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.json.JSONObject
import java.io.File

/** 用户导入的 LX / 洛雪自定义源脚本元信息（脚本正文单独存文件，不塞进索引）。 */
data class LxScriptSource(
    val id: String,
    val name: String,
    val version: String = "",
    val author: String = "",
    val homepage: String = "",
    val description: String = "",
    val fileName: String = "",
    val actions: List<String> = emptyList(),
    val sources: Map<String, String> = emptyMap(),
    val enabled: Boolean = true,
)

/**
 * 脚本音源持久化：索引写 index.json，正文写 <id>.js。
 * 不用 Room 是为了避免为一段 1MB 级文本做数据库迁移；这是工程决策。
 */
class LxSourceStore(private val app: Application) {
    private val gson = Gson()
    private val dir = File(app.filesDir, "lx_sources")
    private val indexFile = File(dir, "index.json")

    data class Config(
        val enabled: Boolean = true,
        val defaultSource: String = "wy",
        val quality: String = "128k",
    )

    private fun ensureDir() { if (!dir.exists()) dir.mkdirs() }

    private fun readIndex(): JSONObject = runCatching {
        if (indexFile.exists()) JSONObject(indexFile.readText(Charsets.UTF_8)) else JSONObject()
    }.getOrDefault(JSONObject())

    private fun writeIndex(o: JSONObject) {
        ensureDir()
        indexFile.writeText(o.toString(2), Charsets.UTF_8)
    }

    fun all(): List<LxScriptSource> {
        val arr = readIndex().optJSONArray("sources") ?: return emptyList()
        val type = object : TypeToken<List<LxScriptSource>>() {}.type
        return runCatching { gson.fromJson<List<LxScriptSource>>(arr.toString(), type) }
            .getOrDefault(emptyList())
    }

    fun config(): Config {
        val c = readIndex().optJSONObject("config") ?: return Config()
        return Config(
            c.optBoolean("enabled", true),
            c.optString("defaultSource", "wy").ifBlank { "wy" },
            c.optString("quality", "128k").ifBlank { "128k" },
        )
    }

    fun setConfig(config: Config) {
        val o = readIndex()
        o.put("config", JSONObject()
            .put("enabled", config.enabled)
            .put("defaultSource", config.defaultSource)
            .put("quality", config.quality))
        writeIndex(o)
    }

    /** 当前启用的脚本正文；没有则返回 null。 */
    fun activeScript(): String? {
        if (!config().enabled) return null
        val src = all().firstOrNull { it.enabled } ?: return null
        val f = File(dir, src.id + ".js")
        return if (f.exists()) f.readText(Charsets.UTF_8) else null
    }

    fun active(): LxScriptSource? = all().firstOrNull { it.enabled && config().enabled }

    fun save(src: LxScriptSource, script: String) {
        ensureDir()
        File(dir, src.id + ".js").writeText(script, Charsets.UTF_8)
        val o = readIndex()
        val list = all().filterNot { it.id == src.id }.toMutableList()
        list.add(0, src)
        o.put("sources", org.json.JSONArray(gson.toJson(list)))
        writeIndex(o)
    }

    fun remove(id: String) {
        val o = readIndex()
        o.put("sources", org.json.JSONArray(gson.toJson(all().filterNot { it.id == id })))
        writeIndex(o)
        runCatching { File(dir, "$id.js").delete() }
    }

    companion object {
        /** 脚本头部 @name / @version / @author / @homepage / @description。 */
        fun meta(script: String): Map<String, String> {
            val head = script.take(4000)
            val out = LinkedHashMap<String, String>()
            listOf("name", "version", "author", "homepage", "description", "repository")
                .forEach { key ->
                    Regex("""@$key\s+([^\r\n*]+)""", RegexOption.IGNORE_CASE)
                        .find(head)?.groupValues?.get(1)?.trim()?.let { out[key] = it }
                }
            return out
        }

        /** 是否为 LX Music 自定义源脚本：@name 元信息 + lx 宿主 API 特征。 */
        fun looksLikeLx(script: String): Boolean {
            val head = script.take(8000)
            val hasMeta = Regex("""@name\s+\S""", RegexOption.IGNORE_CASE).containsMatchIn(head)
            val api = listOf("EVENT_NAMES", "globalThis.lx", "lx.on", "lx.send", "lx.request", "musicUrl", "inited")
            return hasMeta && api.count { script.contains(it) } >= 2
        }
    }
}
