package com.novabeat.music.data.remote

import android.app.Application
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class MfPlugin(
    val id: String,
    val name: String,
    val version: String = "",
    val url: String = "",
    val platform: String = "",
    val methods: List<String> = emptyList(),
    val author: String = "",
    val description: String = "",
    val enabled: Boolean = true,
)

/**
 * MusicFree 插件订阅与本地插件库。
 *
 * 内置的是**订阅索引地址**，不是任何音源接口；是否拉取、装哪些插件完全由用户决定，
 * 首次使用前必须接受权属声明。索引与正文都落本机，不分发内容。
 */
class MfPluginStore(private val app: Application) {
    private val gson = Gson()
    private val dir = File(app.filesDir, "mf_plugins")
    private val indexFile = File(dir, "index.json")

    private fun ensureDir() { if (!dir.exists()) dir.mkdirs() }

    private fun read(): JSONObject = runCatching {
        if (indexFile.exists()) JSONObject(indexFile.readText(Charsets.UTF_8)) else JSONObject()
    }.getOrDefault(JSONObject())

    private fun write(o: JSONObject) { ensureDir(); indexFile.writeText(o.toString(2), Charsets.UTF_8) }

    fun all(): List<MfPlugin> {
        val arr = read().optJSONArray("plugins") ?: return emptyList()
        val type = object : TypeToken<List<MfPlugin>>() {}.type
        return runCatching { gson.fromJson<List<MfPlugin>>(arr.toString(), type) }.getOrDefault(emptyList())
    }

    fun enabled(): List<MfPlugin> = all().filter { it.enabled }

    fun agreementAccepted(): Boolean = read().optBoolean("agreementAccepted", false)

    fun setAgreement(accepted: Boolean) {
        val o = read(); o.put("agreementAccepted", accepted); write(o)
    }

    fun script(id: String): String? {
        val f = File(dir, "$id.js")
        return if (f.exists()) f.readText(Charsets.UTF_8) else null
    }

    fun save(p: MfPlugin, script: String) {
        ensureDir()
        File(dir, p.id + ".js").writeText(script, Charsets.UTF_8)
        val o = read()
        val list = all().filterNot { it.id == p.id }.toMutableList()
        list.add(0, p)
        o.put("plugins", JSONArray(gson.toJson(list)))
        write(o)
    }

    fun remove(id: String) {
        val o = read()
        o.put("plugins", JSONArray(gson.toJson(all().filterNot { it.id == id })))
        write(o)
        runCatching { File(dir, "$id.js").delete() }
    }

    fun setEnabled(id: String, enabled: Boolean) {
        val list = all().map { if (it.id == id) it.copy(enabled = enabled) else it }
        val o = read(); o.put("plugins", JSONArray(gson.toJson(list))); write(o)
    }

    /** 订阅索引：{desc, plugins:[{name,url,version}]}。 */
    data class Subscription(val desc: String, val entries: List<Entry>)
    data class Entry(val name: String, val url: String, val version: String)

    companion object {
        /** 用户指定的公开订阅地址；仅作为索引，应用不内置任何音源接口。 */
        const val SUBSCRIPTION_URL =
            "https://gitee.com/maotoumao/MusicFreePlugins/raw/master/plugins.json"

        const val AGREEMENT = """音源链接：
https://gitee.com/maotoumao/MusicFreePlugins/raw/master/plugins.json

导入教程：
首次打开软件会提示导入音源，复制上方音源链接导入即可。
（仅复制链接，注意不要有空格和换行，换行和空格自行清理一下）

权属声明：
您所导入的音源文件均来源于公开网络，其相关知识产权（包括但不限于著作权、邻接权等）归原始权利人所有。本软件仅提供技术导入工具，不对音源内容的合法性、真实性、安全性及权属状态作任何明示或暗示的保证。
生效与异议：
若您不同意本声明任何条款，请勿执行导入操作。一旦执行导入，即表示您无条件接受本声明的全部约束。"""

        fun parseSubscription(raw: String): Subscription = runCatching {
            val o = JSONObject(raw.trim().removePrefix("\uFEFF"))
            val arr = o.optJSONArray("plugins") ?: JSONArray()
            val list = (0 until arr.length()).mapNotNull { i ->
                val e = arr.optJSONObject(i) ?: return@mapNotNull null
                val u = e.optString("url")
                if (!u.startsWith("http")) return@mapNotNull null
                Entry(e.optString("name").ifBlank { "未命名插件" }, u, e.optString("version"))
            }
            Subscription(o.optString("desc"), list)
        }.getOrDefault(Subscription("", emptyList()))
    }
}
