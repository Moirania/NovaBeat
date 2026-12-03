package com.novabeat.music.data.remote

import android.annotation.SuppressLint
import android.app.Application
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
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
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * LX Music（洛雪）自定义音源脚本运行时。
 *
 * 选 Android 系统 WebView 而不是 JS 引擎 JNI 库，理由：
 * - 这类脚本的目标环境就是移动端 WebView 沙箱，依赖 `window` / `document` /
 *   `navigator`，并处理了 V8 的反调试自检；系统 V8 与它完全同源，兼容性最高；
 * - 不引入任何第三方 native 库，包体积不增长，也不新增 Maven 依赖；
 * - ES2020 / Promise / 混淆代码全部由系统 WebView 承担。
 *
 * 宿主协议按官方「自定义源脚本编写说明」实现：
 * `globalThis.lx = { EVENT_NAMES, env, version, on, send, request, utils, currentScriptInfo }`，
 * `on('request', handler)` 的 handler 必须返回 Promise，`send('inited', { sources })` 声明能力。
 *
 * 线程模型：WebView 全部操作在主线程；`addJavascriptInterface` 的回调在 JavaBridge 线程，
 * 因此回 JS 一律 main.post；网络请求放 IO 线程池；调用方用 CompletableDeferred 挂起等待。
 *
 * 安全边界：脚本是用户主动导入的第三方代码，只授予「按脚本指定的 URL 发 HTTP 请求」
 * 与「纯本地计算」能力；不暴露文件、账号、Cookie 或应用内部对象。不执行任何脚本之外的逻辑。
 * 这是能力收敛的设计决策，不是 LX 官方规范。
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
class LxScriptHost private constructor(private val app: Application) {

    data class Init(
        val raw: String,
        val sources: Map<String, String>,
        val actions: Set<String>,
    )

    private val main = Handler(Looper.getMainLooper())
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = ConcurrentHashMap<String, CompletableDeferred<String>>()
    private var webView: WebView? = null
    @Volatile private var pageReady = CompletableDeferred<Unit>()
    @Volatile private var initWaiter: CompletableDeferred<String>? = null
    @Volatile private var loadedScript: String? = null
    @Volatile var lastInit: Init? = null; private set
    @Volatile var lastError: String? = null; private set

    companion object {
        @Volatile private var instance: LxScriptHost? = null
        fun get(app: Application): LxScriptHost = instance ?: synchronized(this) {
            instance ?: LxScriptHost(app).also { instance = it }
        }

        /** 页面里放一个 script 标签：混淆音源会读 document.getElementsByTagName('script')[0].innerText。 */
        private const val HOST_HTML =
            "<!doctype html><html><head><meta charset=\"utf-8\">" +
                "<script type=\"text/javascript\">/* NovaBeat LX host */</script></head>" +
                "<body></body></html>"

        private const val BOOTSTRAP = """
(function () {
  var handlers = {}, httpCbs = {}, httpSeq = 0;
  function bytes(str, fmt) {
    try {
      if (!fmt || fmt === 'utf8' || fmt === 'utf-8') return new TextEncoder().encode(String(str));
      if (fmt === 'hex') { var h = String(str).replace(/\s/g,''), a = [];
        for (var i=0;i+1<h.length;i+=2) a.push(parseInt(h.substr(i,2),16)); return new Uint8Array(a); }
      if (fmt === 'base64') { var b = atob(String(str)), a2 = [];
        for (var j=0;j<b.length;j++) a2.push(b.charCodeAt(j)&255); return new Uint8Array(a2); }
    } catch (e) {}
    return new TextEncoder().encode(String(str));
  }
  function strOf(bytes, fmt) {
    try {
      var a = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes || []);
      if (fmt === 'hex') { var h=''; for (var i=0;i<a.length;i++) h += ('0'+a[i].toString(16)).slice(-2); return h; }
      if (fmt === 'base64') { var s=''; for (var j=0;j<a.length;j++) s += String.fromCharCode(a[j]); return btoa(s); }
      return new TextDecoder().decode(a);
    } catch (e) { return ''; }
  }
  function arr(v) { return Array.prototype.slice.call(v instanceof Uint8Array ? v : (v||[])); }
  globalThis.window = globalThis;
  globalThis.lx = {
    EVENT_NAMES: { inited:'inited', request:'request', updateAlert:'updateAlert' },
    env: 'mobile',
    version: '2.0.0',
    currentScriptInfo: {},
    on: function (name, fn) { handlers[name] = fn; },
    send: function (name, data) {
      if (name === 'inited') __nbHost.inited(JSON.stringify(data || {}));
      else __nbHost.log('send(' + name + ')=' + JSON.stringify(data || {}).slice(0, 400));
    },
    request: function (url, options, callback) {
      var id = String(++httpSeq);
      httpCbs[id] = callback;
      __nbHost.http(id, String(url), JSON.stringify(options || {}));
      return function () { delete httpCbs[id]; __nbHost.cancelHttp(id); };
    },
    utils: {
      buffer: { from: bytes, bufToString: strOf },
      crypto: {
        md5: function (s) { return __nbHost.crypto('md5', String(s), '', ''); },
        randomBytes: function (n) { return bytes(__nbHost.crypto('random', String(n|0), '', ''), 'base64'); },
        aesEncrypt: function (buf, mode, key, iv) {
          var r = __nbHost.crypto('aes', JSON.stringify({ data: btoa(String.fromCharCode.apply(null, arr(buf))), mode: mode, key: key, iv: iv }), '', '');
          return bytes(r, 'base64');
        },
        rsaEncrypt: function (buf, key) {
          var r = __nbHost.crypto('rsa', JSON.stringify({ data: btoa(String.fromCharCode.apply(null, arr(buf))), key: key }), '', '');
          return bytes(r, 'base64');
        }
      }
    }
  };
  globalThis.__nbHttpCb = function (id, err, respJson, body) {
    var cb = httpCbs[id]; if (!cb) return; delete httpCbs[id];
    var resp = null; try { resp = JSON.parse(respJson); } catch (e) { resp = {}; }
    try { cb(err ? new Error(err) : null, resp, body); }
    catch (e) { __nbHost.log('http callback error: ' + e); }
  };
  globalThis.__nbInvoke = function (id, dataJson) {
    var h = handlers['request'];
    if (!h) { __nbHost.reject(id, '脚本未注册 request 处理器（可能未完成初始化）'); return; }
    try {
      Promise.resolve(h(JSON.parse(dataJson))).then(function (v) {
        __nbHost.resolve(id, JSON.stringify(v === undefined ? null : v));
      }, function (e) { __nbHost.reject(id, String(e && (e.message || e))); });
    } catch (e) { __nbHost.reject(id, String(e && (e.message || e))); }
  };
  globalThis.__nbReady = true;
})();
"""
    }

    private inner class Bridge {
        @JavascriptInterface
        fun inited(json: String) {
            lastError = null
            lastInit = runCatching {
                val o = JSONObject(json)
                val src = o.optJSONObject("sources")
                val names = LinkedHashMap<String, String>()
                val acts = LinkedHashSet<String>()
                if (src != null) {
                    val it = src.keys()
                    while (it.hasNext()) {
                        val k = it.next()
                        val v = src.optJSONObject(k) ?: continue
                        names[k] = v.optString("name", k)
                        val a = v.optJSONArray("actions")
                        if (a != null) for (i in 0 until a.length()) acts += a.optString(i)
                    }
                }
                Init(json, names, acts)
            }.getOrNull()
            initWaiter?.takeIf { !it.isCompleted }?.complete(json)
        }

        @JavascriptInterface
        fun resolve(id: String, json: String) {
            pending.remove(id)?.takeIf { !it.isCompleted }?.complete(json)
        }

        @JavascriptInterface
        fun reject(id: String, message: String) {
            lastError = message
            pending.remove(id)?.takeIf { !it.isCompleted }?.completeExceptionally(Exception(message))
        }

        @JavascriptInterface
        fun log(message: String) { lastError = message.take(300) }

        @JavascriptInterface
        fun cancelHttp(id: String) { /* 取消由调用方忽略回调即可，HTTP 已在 IO 线程发出 */ }

        /** 脚本发起 HTTP：在 IO 线程执行，完成后回主线程回调 JS。 */
        @JavascriptInterface
        fun http(id: String, url: String, optionsJson: String) {
            io.launch {
                val (err, respJson, body) = httpOnce(url, optionsJson)
                main.post {
                    webView?.evaluateJavascript(
                        "__nbHttpCb(${q(id)},${q(err)},${q(respJson)},${q(body)})", null
                    )
                }
            }
        }

        /** 纯本地同步计算：md5 / 随机字节 / AES。rsaEncrypt 不提供密钥解析，返回空。 */
        @JavascriptInterface
        fun crypto(op: String, input: String, @Suppress("UNUSED_PARAMETER") a: String,
                   @Suppress("UNUSED_PARAMETER") b: String): String = runCatching {
            when (op) {
                "md5" -> {
                    val d = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
                    d.joinToString("") { "%02x".format(it) }
                }
                "random" -> {
                    val n = input.toIntOrNull()?.coerceIn(0, 1024) ?: 16
                    val buf = ByteArray(n).also { SecureRandom().nextBytes(it) }
                    android.util.Base64.encodeToString(buf, android.util.Base64.NO_WRAP)
                }
                "aes" -> {
                    val o = JSONObject(input)
                    val data = android.util.Base64.decode(o.optString("data"), android.util.Base64.DEFAULT)
                    val key = hexOrRaw(o.optString("key"))
                    val iv = hexOrRaw(o.optString("iv"))
                    val mode = o.optString("mode").lowercase()
                    val transformation = if (mode.contains("ecb")) "AES/ECB/PKCS5Padding" else "AES/CBC/PKCS5Padding"
                    val cipher = Cipher.getInstance(transformation)
                    val sk = SecretKeySpec(key.copyOf(16), "AES")
                    if (transformation.contains("CBC")) cipher.init(Cipher.ENCRYPT_MODE, sk, IvParameterSpec(iv.copyOf(16)))
                    else cipher.init(Cipher.ENCRYPT_MODE, sk)
                    android.util.Base64.encodeToString(cipher.doFinal(data), android.util.Base64.NO_WRAP)
                }
                else -> ""
            }
        }.getOrDefault("")

        private fun hexOrRaw(s: String): ByteArray = runCatching {
            if (s.length % 2 == 0 && s.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
                ByteArray(s.length / 2) { i -> s.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
            } else s.toByteArray(Charsets.UTF_8)
        }.getOrDefault(s.toByteArray(Charsets.UTF_8))
    }

    private fun q(s: String?): String = JSONObject.quote(s.orEmpty())

    private fun httpOnce(urlStr: String, optionsJson: String): Triple<String?, String, String> {
        var conn: HttpURLConnection? = null
        return try {
            val o = runCatching { JSONObject(optionsJson) }.getOrDefault(JSONObject())
            val method = o.optString("method", "GET").uppercase()
            val timeout = o.optInt("timeout", 10_000).coerceIn(2_000, 30_000)
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = timeout
                readTimeout = timeout
                setRequestProperty("User-Agent", Http.UA)
                setRequestProperty("Accept", "*/*")
                val h = o.optJSONObject("headers")
                if (h != null) {
                    val it = h.keys()
                    while (it.hasNext()) { val k = it.next(); setRequestProperty(k, h.optString(k)) }
                }
                val body = when {
                    o.has("body") -> o.optString("body")
                    o.has("form") -> o.optString("form")
                    else -> o.optJSONObject("formData")?.toString()
                }
                if (!body.isNullOrBlank() && method != "GET") {
                    doOutput = true
                    if (h?.has("Content-Type") != true) setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { java.io.BufferedReader(java.io.InputStreamReader(it)).use { r -> r.readText() } }.orEmpty()
            val resp = JSONObject().put("statusCode", code).put("headers", JSONObject()).put("body", body)
            val err = if (code !in 200..299) "HTTP $code" else null
            Triple(err, resp.toString(), body)
        } catch (e: Exception) {
            Triple(e.message?.take(200) ?: "网络请求失败", "{}", "")
        } finally { conn?.disconnect() }
    }

    /** 重建 WebView，装载 bootstrap 与用户脚本，等待 inited。 */
    suspend fun load(script: String, timeoutMs: Long = 15_000): Result<Init> = withContext(Dispatchers.IO) {
        val d = CompletableDeferred<String>()
        initWaiter = d
        lastError = null
        lastInit = null
        withContext(Dispatchers.Main) {
            runCatching { webView?.destroy() }
            val wv = WebView(app).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.userAgentString = Http.UA
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                addJavascriptInterface(Bridge(), "__nbHost")
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        pageReady.takeIf { !it.isCompleted }?.complete(Unit)
                    }
                }
            }
            webView = wv
            pageReady = CompletableDeferred()
            wv.loadDataWithBaseURL("https://music.163.com/", HOST_HTML, "text/html", "utf-8", null)
        }
        withTimeoutOrNull(timeoutMs) { pageReady.await() }
            ?: return@withContext Result.failure(Exception("WebView 初始化超时"))
        withContext(Dispatchers.Main) {
            webView?.evaluateJavascript(BOOTSTRAP, null)
            webView?.evaluateJavascript(script, null)
        }
        val raw = try {
            withTimeoutOrNull(timeoutMs) { d.await() }
        } catch (e: Exception) { null }
        loadedScript = script
        val init = lastInit
        if (raw == null || init == null) {
            Result.failure(Exception("脚本未发送 inited：${lastError ?: "可能被反调试拦截，或不是 LX 自定义源脚本"}"))
        } else Result.success(init)
    }

    /** 调用脚本的 request 处理器，返回 JSON 字符串结果。 */
    suspend fun request(dataJson: String, timeoutMs: Long = 15_000): String? = withContext(Dispatchers.IO) {
        if (loadedScript == null) return@withContext null
        val id = "r" + System.nanoTime()
        val d = CompletableDeferred<String>()
        pending[id] = d
        withContext(Dispatchers.Main) {
            webView?.evaluateJavascript("__nbInvoke(${q(id)},$dataJson)", null)
        }
        try {
            withTimeoutOrNull(timeoutMs) { d.await() }
        } catch (e: Exception) {
            lastError = e.message?.take(200)
            null
        } finally { pending.remove(id) }
    }
}
