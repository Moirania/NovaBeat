package com.novabeat.music.data.remote

import android.annotation.SuppressLint
import android.app.Application
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.content.Context
import com.novabeat.music.core.log.AppLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * MusicFree 插件运行时：每个插件一个独立 WebView 会话，避免全局变量互相污染。
 *
 * 与 LX 音源脚本是**两套不同协议**：LX 用 `globalThis.lx.on('request')` 事件驱动且只补
 * `musicUrl`；MusicFree 是 CommonJS 模块，`module.exports.search / getMediaSource / getLyric`
 * 同时提供搜索与取流。两者可共存，互不覆盖。
 *
 * WebView 全部操作在主线程；`@JavascriptInterface` 回调在 JavaBridge 线程，回 JS 一律
 * `main.post`；网络放 IO 线程池；调用方用 CompletableDeferred 挂起等待。
 *
 * 能力边界同脚本音源：只给「按插件指定 URL 发 HTTP」与纯本地计算，不暴露文件、账号、
 * Cookie 或应用内部对象。不提供规避付费 / DRM / 地区限制的能力。
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
class MfPluginHost private constructor(private val app: Application) {

    private val prefs by lazy { app.getSharedPreferences("mf_user_vars", Context.MODE_PRIVATE) }
    private val main = Handler(Looper.getMainLooper())
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessions = LinkedHashMap<String, Session>()
    private val runtimeJs: String by lazy {
        runCatching { app.assets.open("mf_runtime.js").bufferedReader().use { it.readText() } }
            .getOrDefault("")
    }
    @Volatile var lastError: String? = null; private set
    @Volatile var lastSelfCheck: String = ""; private set

    private inner class Session(val id: String) {
        var webView: WebView? = null
        val pageReady = CompletableDeferred<Unit>()
        val pending = ConcurrentHashMap<String, CompletableDeferred<String>>()
        var metaWaiter: CompletableDeferred<String>? = null
        var meta: String = "{}"

        fun bridge() = object : Any() {
            @JavascriptInterface fun meta(json: String) {
                this@Session.meta = json
                metaWaiter?.takeIf { !it.isCompleted }?.complete(json)
            }
            @JavascriptInterface fun resolve(callId: String, json: String) {
                pending.remove(callId)?.takeIf { !it.isCompleted }?.complete(json)
            }
            @JavascriptInterface fun reject(callId: String, message: String) {
                lastError = message
                pending.remove(callId)?.takeIf { !it.isCompleted }?.completeExceptionally(Exception(message))
            }
            @JavascriptInterface fun log(message: String) {
                lastError = message.take(300)
                AppLog.d("MF", message.take(300))
            }

            /** 插件用户变量（WebDAV / Navidrome 等需要服务器地址），由设置面板写入。 */
            @JavascriptInterface fun vars(): String =
                prefs.getString("vars", "{}") ?: "{}"
            @JavascriptInterface fun setVars(json: String) {
                prefs.edit().putString("vars", json.take(20_000)).apply()
                AppLog.d("MF", "插件更新用户变量 ${json.length} 字符")
            }
            @JavascriptInterface fun selfcheck(json: String) {
                lastSelfCheck = json
                AppLog.i("MF.SELFCHECK", json.take(400))
            }

            @JavascriptInterface fun http(httpId: String, url: String, optionsJson: String) {
                io.launch {
                    val host = runCatching { java.net.URI(url).host }.getOrNull().orEmpty()
                    // 只记路径，不记 query：插件可能把 token / 密码放在 URL 参数里。
                    AppLog.d("MF.HTTP", "请求 $host ${url.substringBefore('?').take(120)}")
                    val (err, respJson, body) = httpOnce(url, optionsJson)
                    AppLog.d("MF.HTTP", "响应 $host ${if (err == null) "OK ${body.length}B" else err}")
                    main.post {
                        webView?.evaluateJavascript(
                            "__mfHttpCb(${q(httpId)},${q(err)},${q(respJson)},${q(body)})", null
                        )
                    }
                }
            }

            /** 同步摘要：SHA-1 / SHA-256，输入输出都是 base64。 */
            @JavascriptInterface fun digest(kind: String, b64: String): String = runCatching {
                val data = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                val alg = when (kind.uppercase()) { "SHA-256" -> "SHA-256"; "SHA-1" -> "SHA-1"; else -> "MD5" }
                android.util.Base64.encodeToString(MessageDigest.getInstance(alg).digest(data),
                    android.util.Base64.NO_WRAP)
            }.getOrDefault("")

            /** 同步 AES：data / key / iv 均为 base64，mode 为 cbc | ecb。 */
            @JavascriptInterface fun cryptoAES(dataB64: String, keyB64: String, ivB64: String, mode: String): String = runCatching {
                val dec = { s: String -> android.util.Base64.decode(s, android.util.Base64.DEFAULT) }
                val data = dec(dataB64)
                val key = dec(keyB64).copyOf(16)
                val iv = dec(ivB64).copyOf(16)
                val t = if (mode == "ecb") "AES/ECB/PKCS5Padding" else "AES/CBC/PKCS5Padding"
                val c = Cipher.getInstance(t)
                val sk = SecretKeySpec(key, "AES")
                if (t.contains("CBC")) c.init(Cipher.ENCRYPT_MODE, sk, IvParameterSpec(iv))
                else c.init(Cipher.ENCRYPT_MODE, sk)
                android.util.Base64.encodeToString(c.doFinal(data), android.util.Base64.NO_WRAP)
            }.getOrDefault("")
        }
    }

    private fun q(s: String?): String = JSONObject.quote(s.orEmpty())

    private fun httpOnce(urlStr: String, optionsJson: String): Triple<String?, String, String> {
        var conn: HttpURLConnection? = null
        return try {
            val o = runCatching { JSONObject(optionsJson) }.getOrDefault(JSONObject())
            val method = o.optString("method", "GET").uppercase()
            val timeout = o.optInt("timeout", 10_000).coerceIn(2_000, 30_000)
            val rawStatus = o.optBoolean("rawStatus", false)
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = timeout
                readTimeout = timeout
                setRequestProperty("User-Agent", MfFetch.BROWSER_UA)
                setRequestProperty("Accept", "*/*")
                val h = o.optJSONObject("headers")
                if (h != null) { val it = h.keys(); while (it.hasNext()) { val k = it.next(); setRequestProperty(k, h.optString(k)) } }
                val body = o.optString("body")
                if (body.isNotBlank() && method != "GET") {
                    doOutput = true
                    outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { java.io.BufferedReader(java.io.InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
            val headers = JSONObject()
            conn.headerFields.forEach { (k, v) -> if (!k.isNullOrBlank()) headers.put(k, v?.joinToString(", ").orEmpty()) }
            val resp = JSONObject().put("statusCode", code).put("headers", headers).put("body", body)
            // rawStatus：XHR / fetch 桥需要把 4xx/5xx 当正常响应（带 body）交给插件，
            // 由插件自己判断；axios 语义仍按非 2xx reject。
            Triple(if (!rawStatus && code !in 200..299) "HTTP $code" else null, resp.toString(), body)
        } catch (e: Exception) {
            Triple(e.message?.take(200) ?: "网络请求失败", "{}", "")
        } finally { conn?.disconnect() }
    }

    /** 装载插件脚本，返回 module.exports 的元信息 JSON。 */
    suspend fun load(pluginId: String, script: String, timeoutMs: Long = 15_000): Result<String> = withContext(Dispatchers.IO) {
        if (runtimeJs.isBlank()) return@withContext Result.failure(Exception("插件运行时资源缺失"))
        val s = Session(pluginId)
        val d = CompletableDeferred<String>()
        s.metaWaiter = d
        lastError = null
        withContext(Dispatchers.Main) {
            sessions[pluginId]?.webView?.let { runCatching { it.destroy() } }
            val wv = WebView(app).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.userAgentString = Http.UA
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                addJavascriptInterface(s.bridge(), "__mfHost")
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        s.pageReady.takeIf { !it.isCompleted }?.complete(Unit)
                    }
                }
            }
            s.webView = wv
            sessions[pluginId] = s
            // 索引里有 12 个插件；上限太小会让 search 期间会话被销毁重建（日志里的 cancelled）。
            // 移除时跳过还有未完成调用的会话，避免把正在搜的插件掐断。
            while (sessions.size > 16) {
                val victim = sessions.entries.firstOrNull { it.key != pluginId && it.value.pending.isEmpty() }
                    ?: break
                sessions.remove(victim.key)
                main.post { victim.value.webView?.let { runCatching { it.destroy() } } }
            }
            wv.loadDataWithBaseURL("https://music.163.com/", HOST_HTML, "text/html", "utf-8", null)
        }
        withTimeoutOrNull(timeoutMs) { s.pageReady.await() }
            ?: return@withContext Result.failure(Exception("WebView 初始化超时"))
        // runtime 与插件脚本放进同一次 evaluateJavascript：
        // 分开注入时脚本顶层的 const/let 不会进入第二次调用的全局词法环境，
        // 而且三次异步调用之间存在时序竞争，会导致 module.exports 读不到。
        val combined = runtimeJs + "\n;\ntry {\n" + script +
            "\n} catch (e) { globalThis.__mfErrors.push(String(e && (e.message || e))); }" +
            "\n;__mfHost.selfcheck(__mfSelfCheck());\n;__mfMeta();"
        AppLog.i("MF", "装载插件 $pluginId，脚本 ${script.length} 字符")
        withContext(Dispatchers.Main) {
            s.webView?.evaluateJavascript(combined, null)
        }
        val meta = try { withTimeoutOrNull(timeoutMs) { d.await() } } catch (e: Exception) { null }
        if (meta == null) {
            val why = "插件运行时无响应：${lastError ?: "脚本可能用了未内置依赖或反调试"}"
            AppLog.e("MF", "$pluginId $why")
            return@withContext Result.failure(Exception(why))
        }
        val o = runCatching { JSONObject(meta) }.getOrDefault(JSONObject())
        val err = o.optString("error")
        val methods = o.optJSONArray("methods")
        if (err.isNotBlank() || methods == null || methods.length() == 0) {
            val detail = err.ifBlank { "导出对象里没有任何函数" }
            val extras = o.optJSONArray("errors")?.let { a ->
                (0 until a.length()).joinToString(" | ") { a.optString(it) }
            }.orEmpty()
            val why = "$detail${if (extras.isBlank()) "" else "；$extras"}"
            AppLog.e("MF", "$pluginId 装载失败：$why")
            return@withContext Result.failure(Exception(why.take(240)))
        }
        AppLog.i("MF", "$pluginId 装载成功：${o.optString("platform")} v${o.optString("version")} methods=$methods")
        Result.success(meta)
    }

    /** 调用插件方法，返回 JSON 字符串结果。 */
    suspend fun call(pluginId: String, script: String, method: String,
                     argsJson: String, timeoutMs: Long = 15_000): String? = withContext(Dispatchers.IO) {
        var s = sessions[pluginId]
        if (s == null) {
            load(pluginId, script).onFailure { return@withContext null }
            s = sessions[pluginId] ?: return@withContext null
        }
        val callId = "c" + System.nanoTime()
        val d = CompletableDeferred<String>()
        s.pending[callId] = d
        withContext(Dispatchers.Main) {
            s.webView?.evaluateJavascript(
                "__mfCall(${q(callId)},${q(method)},${q(argsJson)})", null)
        }
        try {
            val v = withTimeoutOrNull(timeoutMs) { d.await() }
            if (v == null) AppLog.w("MF", "$pluginId.$method 超时或返回空")
            else AppLog.d("MF", "$pluginId.$method 返回 ${v.length} 字符")
            v
        }
        catch (e: Exception) {
            lastError = e.message?.take(200)
            val m = lastError.orEmpty()
            // 超时取消与「插件未实现」是预期情况，降为 D 级，避免 E 级刷屏。
            if (m.contains("cancelled", true) || m.contains("未实现", false) ||
                m.contains("Timed out", true)) {
                AppLog.d("MF", "$pluginId.$method 结束：$m")
            } else {
                AppLog.e("MF", "$pluginId.$method 异常：$m")
            }
            null
        }
        finally { s.pending.remove(callId) }
    }

    companion object {
        @Volatile private var instance: MfPluginHost? = null
        fun get(app: Application): MfPluginHost = instance ?: synchronized(this) {
            instance ?: MfPluginHost(app).also { instance = it }
        }
        private const val HOST_HTML =
            "<!doctype html><html><head><meta charset=\"utf-8\">" +
                "<script type=\"text/javascript\">/* NovaBeat MusicFree host */</script></head>" +
                "<body></body></html>"
    }
}
