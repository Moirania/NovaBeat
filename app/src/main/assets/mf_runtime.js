/* NovaBeat · MusicFree 插件运行时宿主
 *
 * MusicFree 插件是 CommonJS 模块：module.exports = { platform, version,
 * async search(query, page, type), async getMediaSource(musicItem, quality),
 * async getLyric(musicItem), ... }。
 * 本运行时在 WebView 里提供 module/exports/require 与官方内置的 npm 包子集，
 * 网络一律经 __mfHost.http 由原生发出（不受跨域限制，也不给脚本文件/账号能力）。
 */
(function () {
  'use strict';
  var httpCbs = {}, httpSeq = 0, pendingCalls = {}, callSeq = 0;
  var moduleObj = { exports: {} };
  var exportsObj = moduleObj.exports;

  /* ---------- 轻量 DOM 选择器（cheerio 子集） ---------- */
  function parseHtml(html) {
    try { return new DOMParser().parseFromString(String(html), 'text/html'); }
    catch (e) { return document.implementation.createHTMLDocument(''); }
  }
  function Cheerio(nodes, doc) {
    this.nodes = nodes || [];
    this.length = this.nodes.length;
    this._doc = doc || document;
    for (var i = 0; i < this.length; i++) this[i] = this.nodes[i];
  }
  Cheerio.prototype.each = function (fn) {
    for (var i = 0; i < this.length; i++) fn.call(this[i], i, this[i]);
    return this;
  };
  Cheerio.prototype.map = function (fn) {
    var out = [];
    for (var i = 0; i < this.length; i++) {
      var v = fn.call(this[i], i, this[i]);
      if (v != null) out = out.concat(v && v.nodes ? v.nodes : [v]);
    }
    return new Cheerio(out, this._doc);
  };
  Cheerio.prototype.toArray = function () { return this.nodes.slice(); };
  Cheerio.prototype.get = function (i) { return this.nodes[i]; };
  Cheerio.prototype.eq = function (i) { return new Cheerio([this.nodes[i < 0 ? this.length + i : i]].filter(Boolean), this._doc); };
  Cheerio.prototype.first = function () { return this.eq(0); };
  Cheerio.prototype.last = function () { return this.eq(-1); };
  Cheerio.prototype.text = function () {
    var s = ''; for (var i = 0; i < this.length; i++) s += (this.nodes[i].textContent || ''); return s;
  };
  Cheerio.prototype.html = function () {
    var s = ''; for (var i = 0; i < this.length; i++) s += (this.nodes[i].innerHTML || ''); return s;
  };
  Cheerio.prototype.attr = function (name, value) {
    if (!this.length) return undefined;
    if (arguments.length === 1) return this.nodes[0].getAttribute ? this.nodes[0].getAttribute(name) : null;
    return this.each(function () { this.setAttribute(name, value); });
  };
  Cheerio.prototype.val = function () {
    return this.length ? (this.nodes[0].value || '') : '';
  };
  Cheerio.prototype.find = function (sel) {
    var out = [];
    for (var i = 0; i < this.length; i++) {
      var n = this.nodes[i];
      if (!n.querySelectorAll) continue;
      out = out.concat(Array.prototype.slice.call(n.querySelectorAll(sel)));
    }
    return new Cheerio(out, this._doc);
  };
  Cheerio.prototype.children = function (sel) {
    var out = [];
    for (var i = 0; i < this.length; i++) {
      var kids = Array.prototype.slice.call(this.nodes[i].children || []);
      out = out.concat(sel ? kids.filter(function (k) { return k.matches && k.matches(sel); }) : kids);
    }
    return new Cheerio(out, this._doc);
  };
  Cheerio.prototype.is = function (sel) {
    return this.length > 0 && this.nodes[0].matches && this.nodes[0].matches(sel);
  };
  Cheerio.prototype.trim = function () { return this; };
  function $(arg, ctx) {
    if (typeof arg === 'string') {
      if (/^\s*<[\s\S]*>/.test(arg)) {
        var d = parseHtml(arg);
        return new Cheerio(Array.prototype.slice.call(d.body.children), d);
      }
      var root = ctx && ctx._doc ? ctx._doc : document;
      try { return new Cheerio(Array.prototype.slice.call(root.querySelectorAll(arg)), root); }
      catch (e) { return new Cheerio([], root); }
    }
    if (arg && arg.nodes) return arg;
    if (arg && arg.nodeType) return new Cheerio([arg], document);
    return new Cheerio([], document);
  }
  $.load = function (html) {
    var d = parseHtml(html);
    var bound = function (a, c) { return $(a, c || { _doc: d }); };
    bound.html = function () { return d.documentElement.outerHTML; };
    return bound;
  };
  var cheerio = { load: $.load, default: $ };

  /* ---------- 纯 JS 摘要（crypto-js 常用子集，同步） ---------- */
  function utf8Bytes(s) { return new TextEncoder().encode(String(s)); }
  function bytesToHex(a) { var h = ''; for (var i = 0; i < a.length; i++) h += ('0' + a[i].toString(16)).slice(-2); return h; }
  function bytesToB64(a) { var s = ''; for (var i = 0; i < a.length; i++) s += String.fromCharCode(a[i]); return btoa(s); }
  function hexToBytes(h) {
    h = String(h).replace(/\s/g, ''); var a = [];
    for (var i = 0; i + 1 < h.length; i += 2) a.push(parseInt(h.substr(i, 2), 16));
    return new Uint8Array(a);
  }
  function b64ToBytes(s) { var b = atob(String(s)), a = []; for (var i = 0; i < b.length; i++) a.push(b.charCodeAt(i) & 255); return new Uint8Array(a); }
  function rotl(x, n) { return (x << n) | (x >>> (32 - n)); }
  function md5(bytes) {
    var s = [7,12,17,22,7,12,17,22,7,12,17,22,7,12,17,22,
             5,9,14,20,5,9,14,20,5,9,14,20,5,9,14,20,
             4,11,16,23,4,11,16,23,4,11,16,23,4,11,16,23,
             6,10,15,21,6,10,15,21,6,10,15,21,6,10,15,21];
    var K = [], i;
    for (i = 0; i < 64; i++) K[i] = Math.floor(Math.abs(Math.sin(i + 1)) * 4294967296);
    var msg = Array.prototype.slice.call(bytes);
    var bitLen = msg.length * 8;
    msg.push(0x80);
    while (msg.length % 64 !== 56) msg.push(0);
    var lo = bitLen >>> 0, hi = Math.floor(bitLen / 4294967296);
    msg.push(lo & 255, (lo >>> 8) & 255, (lo >>> 16) & 255, (lo >>> 24) & 255,
             hi & 255, (hi >>> 8) & 255, (hi >>> 16) & 255, (hi >>> 24) & 255);
    var a0 = 0x67452301, b0 = 0xefcdab89, c0 = 0x98badcfe, d0 = 0x10325476;
    for (var off = 0; off < msg.length; off += 64) {
      var M = [];
      for (i = 0; i < 16; i++) M[i] = (msg[off+i*4] | (msg[off+i*4+1]<<8) | (msg[off+i*4+2]<<16) | (msg[off+i*4+3]<<24)) >>> 0;
      var A = a0, B = b0, C = c0, D = d0;
      for (i = 0; i < 64; i++) {
        var F, g;
        if (i < 16) { F = (B & C) | (~B & D); g = i; }
        else if (i < 32) { F = (D & B) | (~D & C); g = (5*i + 1) % 16; }
        else if (i < 48) { F = B ^ C ^ D; g = (3*i + 5) % 16; }
        else { F = C ^ (B | ~D); g = (7*i) % 16; }
        F = (F + A + K[i] + M[g]) >>> 0;
        A = D; D = C; C = B; B = (B + rotl(F, s[i])) >>> 0;
      }
      a0 = (a0 + A) >>> 0; b0 = (b0 + B) >>> 0; c0 = (c0 + C) >>> 0; d0 = (d0 + D) >>> 0;
    }
    var out = [];
    [a0,b0,c0,d0].forEach(function (v) { for (i=0;i<4;i++) out.push((v >>> (i*8)) & 255); });
    return new Uint8Array(out);
  }
  /* SHA1 / SHA256 用宿主同步桥，避免在 JS 里再实现两遍 */
  function digest(kind, bytes) {
    var raw = __mfHost.digest(kind, bytesToB64(bytes));
    return b64ToBytes(raw || '');
  }
  function WordArray(bytes) {
    this.bytes = bytes;
    this.sigBytes = bytes.length;
    this.words = [];
    for (var i = 0; i < bytes.length; i += 4)
      this.words.push(((bytes[i]<<24)|((bytes[i+1]||0)<<16)|((bytes[i+2]||0)<<8)|(bytes[i+3]||0)) >>> 0);
  }
  WordArray.prototype.toString = function (encoder) {
    if (encoder === Hex || encoder === 'hex') return bytesToHex(this.bytes);
    if (encoder === Base64 || encoder === 'base64') return bytesToB64(this.bytes);
    return new TextDecoder().decode(this.bytes);
  };
  var Hex = {
    stringify: function (wa) { return bytesToHex(wa.bytes || hexToBytes(String(wa))); },
    parse: function (s) { return new WordArray(hexToBytes(s)); },
  };
  var Base64 = {
    stringify: function (wa) { return bytesToB64(wa.bytes || b64ToBytes(String(wa))); },
    parse: function (s) { return new WordArray(b64ToBytes(s)); },
  };
  var Utf8 = {
    stringify: function (wa) { return new TextDecoder().decode(wa.bytes || new Uint8Array()); },
    parse: function (s) { return new WordArray(utf8Bytes(s)); },
  };
  var Latin1 = {
    stringify: function (wa) { var s=''; (wa.bytes||[]).forEach(function(b){s+=String.fromCharCode(b);}); return s; },
    parse: function (s) { return new WordArray(Uint8Array.from(String(s).split('').map(function(c){return c.charCodeAt(0)&255;}))); },
  };
  var enc = { Hex: Hex, Base64: Base64, Utf8: Utf8, Latin1: Latin1 };
  function wa(v) { return v instanceof WordArray ? v : (typeof v === 'string' ? Utf8.parse(v) : new WordArray(new Uint8Array(v || []))); }
  function md5w(v) { return new WordArray(md5(wa(v).bytes)); }
  function sha1w(v) { return new WordArray(digest('SHA-1', wa(v).bytes)); }
  function sha256w(v) { return new WordArray(digest('SHA-256', wa(v).bytes)); }
  function hmac(digestFn, key, msg, block) {
    var k = wa(key).bytes;
    if (k.length > block) k = digestFn(new WordArray(k)).bytes;
    var ip = new Uint8Array(block), op = new Uint8Array(block), i;
    for (i = 0; i < block; i++) { ip[i] = 0x36 ^ (k[i] || 0); op[i] = 0x5c ^ (k[i] || 0); }
    var inner = digestFn(new WordArray(Array.prototype.slice.call(ip).concat(Array.prototype.slice.call(wa(msg).bytes)))).bytes;
    return new WordArray(digestFn(new WordArray(Array.prototype.slice.call(op).concat(Array.prototype.slice.call(inner)))).bytes);
  }
  var CryptoJS = {
    MD5: md5w, SHA1: sha1w, SHA256: sha256w, SHA224: sha256w,
    HmacMD5: function (m, k) { return hmac(md5w, k, m, 64); },
    HmacSHA1: function (m, k) { return hmac(sha1w, k, m, 64); },
    HmacSHA256: function (m, k) { return hmac(sha256w, k, m, 64); },
    enc: enc, lib: { WordArray: WordArray },
    AES: {
      encrypt: function (msg, key, cfg) {
        try {
          var iv = cfg && cfg.iv ? wa(cfg.iv).bytes : new Uint8Array(16);
          var mode = (cfg && cfg.mode && String(cfg.mode.name || cfg.mode)) || 'CBC';
          var raw = __mfHost.cryptoAES(
            bytesToB64(wa(msg).bytes), bytesToB64(wa(key).bytes), bytesToB64(iv),
            mode.toLowerCase().indexOf('ecb') >= 0 ? 'ecb' : 'cbc');
          return { toString: function () { return raw; }, ciphertext: Base64.parse(raw) };
        } catch (e) { return { toString: function () { return ''; } }; }
      },
      decrypt: function (c, key, cfg) {
        return { toString: function () { return ''; } };
      },
    },
    mode: { CBC: { name: 'CBC' }, ECB: { name: 'ECB' } },
    pad: { Pkcs7: {} },
  };

  /* ---------- dayjs / qs / he / big-integer 精简实现 ---------- */
  function dayjs(v) {
    var d = v == null ? new Date() : (v instanceof Date ? new Date(v.getTime()) :
      (typeof v === 'number' ? new Date(v) : new Date(String(v))));
    var api = {
      valueOf: function () { return d.getTime(); },
      unix: function () { return Math.floor(d.getTime() / 1000); },
      toDate: function () { return d; },
      toISOString: function () { return d.toISOString(); },
      format: function (f) {
        var p = function (n) { return ('0' + n).slice(-2); };
        return String(f || 'YYYY-MM-DDTHH:mm:ssZ')
          .replace(/YYYY/g, d.getFullYear()).replace(/MM/g, p(d.getMonth() + 1))
          .replace(/DD/g, p(d.getDate())).replace(/HH/g, p(d.getHours()))
          .replace(/mm/g, p(d.getMinutes())).replace(/ss/g, p(d.getSeconds()))
          .replace(/X/g, Math.floor(d.getTime() / 1000));
      },
      add: function (n, u) { var t = d.getTime(); if (/day/i.test(u)) t += n*864e5;
        else if (/hour/i.test(u)) t += n*36e5; else if (/minute/i.test(u)) t += n*6e4;
        else if (/second/i.test(u)) t += n*1e3; else if (/month/i.test(u)) t += n*2592e6;
        return dayjs(t); },
      subtract: function (n, u) { return api.add(-n, u); },
      isValid: function () { return !isNaN(d.getTime()); },
    };
    return api;
  }
  dayjs.extend = function () { return dayjs; };
  var qs = {
    stringify: function (o, opt) {
      var p = [], pre = (opt && opt.prefix) || '';
      Object.keys(o || {}).forEach(function (k) {
        var v = o[k];
        if (v == null) return;
        if (Array.isArray(v)) v.forEach(function (x) { p.push(encodeURIComponent(pre+k)+'='+encodeURIComponent(x)); });
        else p.push(encodeURIComponent(pre+k)+'='+encodeURIComponent(v));
      });
      return p.join('&');
    },
    parse: function (s) {
      var o = {};
      String(s || '').replace(/^\?/, '').split('&').forEach(function (p) {
        if (!p) return; var i = p.indexOf('='), k = decodeURIComponent(i < 0 ? p : p.slice(0, i));
        o[k] = decodeURIComponent(i < 0 ? '' : p.slice(i + 1));
      });
      return o;
    },
  };
  var he = {
    encode: function (s) { return String(s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;'); },
    decode: function (s) {
      var t = document.createElement('textarea'); t.innerHTML = String(s); return t.value;
    },
  };
  function bigInt(v) {
    var n = BigInt(String(v));
    var api = function () { return api; };
    api.toString = function () { return n.toString(); };
    api.valueOf = api.toJSNumber = function () { return Number(n); };
    api.add = function (x) { return bigInt(n + BigInt(String(x))); };
    api.subtract = function (x) { return bigInt(n - BigInt(String(x))); };
    api.multiply = function (x) { return bigInt(n * BigInt(String(x))); };
    api.divide = function (x) { return bigInt(n / BigInt(String(x))); };
    api.mod = function (x) { return bigInt(n % BigInt(String(x))); };
    api.pow = function (x) { return bigInt(n ** BigInt(String(x))); };
    api.and = function (x) { return bigInt(n & BigInt(String(x))); };
    api.or = function (x) { return bigInt(n | BigInt(String(x))); };
    api.xor = function (x) { return bigInt(n ^ BigInt(String(x))); };
    api.shiftLeft = function (x) { return bigInt(n << BigInt(String(x))); };
    api.shiftRight = function (x) { return bigInt(n >> BigInt(String(x))); };
    api.equals = function (x) { return n === BigInt(String(x)); };
    api.negate = function () { return bigInt(-n); };
    api.abs = function () { return bigInt(n < 0n ? -n : n); };
    return api;
  }
  bigInt.fromArray = function () { return bigInt(0); };
  var webdav = { createClient: function () { throw new Error('WebDAV 插件暂不支持'); } };

  /* ---------- axios：全部经原生 HTTP 桥 ---------- */
  function axiosRequest(config) {
    var cfg = config || {};
    var method = String(cfg.method || 'get').toUpperCase();
    var url = String(cfg.url || cfg);
    var headers = Object.assign({}, cfg.headers || {});
    var params = cfg.params;
    if (params && Object.keys(params).length) {
      url += (url.indexOf('?') < 0 ? '?' : '&') + qs.stringify(params);
    }
    var body = null;
    if (cfg.data != null) {
      body = (typeof cfg.data === 'string') ? cfg.data : JSON.stringify(cfg.data);
      if (!headers['Content-Type'] && !headers['content-type'])
        headers['Content-Type'] = typeof cfg.data === 'string' ? 'application/x-www-form-urlencoded' : 'application/json';
    }
    if (cfg.form) body = qs.stringify(cfg.form);
    return new Promise(function (resolve, reject) {
      var id = String(++httpSeq);
      httpCbs[id] = function (err, resp, text) {
        if (err) { reject(new Error(err)); return; }
        var data = text;
        if (resp && resp.headers && /json/i.test(resp.headers['content-type'] || '')) {
          try { data = JSON.parse(text); } catch (e) {}
        } else {
          try { if (text && /^[[{]/.test(text.trim())) data = JSON.parse(text); } catch (e) {}
        }
        resolve({ data: data, status: resp.statusCode || 200, statusText: '', headers: resp.headers || {}, config: cfg });
      };
      __mfHost.http(id, url, JSON.stringify({
        method: method, headers: headers, body: body, timeout: cfg.timeout || 10000,
      }));
    });
  }
  var axios = function (c) { return axiosRequest(c); };
  axios.get = function (u, c) { return axiosRequest(Object.assign({}, c, { url: u, method: 'get' })); };
  axios.post = function (u, d, c) { return axiosRequest(Object.assign({}, c, { url: u, data: d, method: 'post' })); };
  axios.put = function (u, d, c) { return axiosRequest(Object.assign({}, c, { url: u, data: d, method: 'put' })); };
  axios.delete = function (u, c) { return axiosRequest(Object.assign({}, c, { url: u, method: 'delete' })); };
  axios.request = axiosRequest;
  axios.create = function (base) {
    var b = base || {};
    var inst = function (c) { return axiosRequest(Object.assign({}, b, c || {})); };
    ['get','post','put','delete'].forEach(function (m) {
      inst[m] = function (u, d, c) {
        if (m === 'get' || m === 'delete') c = d;
        return axiosRequest(Object.assign({}, b, c, { url: (b.baseURL || '') + u, data: m === 'post' || m === 'put' ? d : undefined, method: m }));
      };
    });
    inst.request = function (c) { return axiosRequest(Object.assign({}, b, c || {})); };
    inst.default = inst;
    inst.__esModule = true;
    inst.getUri = axios.getUri;
    inst.CancelToken = axios.CancelToken;
    inst.isCancel = axios.isCancel;
    inst.all = axios.all;
    inst.spread = axios.spread;
    inst.defaults = b;
    inst.interceptors = {
      request: { use: function () { return 0; }, eject: function () {} },
      response: { use: function () { return 0; }, eject: function () {} },
    };
    return inst;
  };
  axios.defaults = { timeout: 10000, headers: {} };
  axios.interceptors = { request: { use: function () {} }, response: { use: function () {} } };

  /* TypeScript / webpack 打包的插件会以 axios_1.default、__importDefault(require('axios'))
     或 __importStar 取默认导出。让同一个可调用函数同时满足三种形态，
     否则会报 "axios_1.default is not a function" / "reading 'get' of undefined"。 */
  axios.default = axios;
  axios.__esModule = true;
  axios.AxiosError = function (message, code, config, request, response) {
    this.name = 'AxiosError'; this.message = message || ''; this.code = code || '';
    this.config = config || {}; this.request = request; this.response = response;
    this.isAxiosError = true;
  };
  axios.AxiosError.prototype = Object.create(Error.prototype);
  axios.CancelToken = function () {
    var self = this;
    this.promise = new Promise(function (res) { self._res = res; });
    this.reason = undefined;
    this.throwIfRequested = function () { if (this.reason) throw this.reason; };
  };
  axios.CancelToken.source = function () {
    var t = new axios.CancelToken();
    return { token: t, cancel: function (m) {
      if (t.reason) return;
      t.reason = { message: m || 'canceled', __CANCEL__: true };
      try { t._res(t.reason); } catch (e) {}
    } };
  };
  axios.isCancel = function (e) { return !!(e && e.__CANCEL__); };
  axios.all = function (arr) { return Promise.all(arr); };
  axios.spread = function (cb) { return function (arr) { return cb.apply(null, arr || []); }; };
  axios.getUri = function (cfg) {
    var c = cfg || {}, u = String(c.url || '');
    if (c.params && Object.keys(c.params).length)
      u += (u.indexOf('?') < 0 ? '?' : '&') + qs.stringify(c.params);
    return u;
  };
  ['head','options','patch'].forEach(function (m) {
    axios[m] = function (u, d, c) {
      if (m !== 'patch' && d && typeof d === 'object' && !Array.isArray(d) && c === undefined) { c = d; d = undefined; }
      return axiosRequest(Object.assign({}, c, { url: u, data: d, method: m }));
    };
  });
  axios.Axios = function (defaults) {
    var i = axios.create(defaults);
    i.default = i; i.__esModule = true;
    return i;
  };

  /* ---------- CommonJS require ---------- */
  var packages = {
    axios: axios, cheerio: cheerio, 'crypto-js': CryptoJS, dayjs: dayjs,
    qs: qs, he: he, 'big-integer': bigInt, webdav: webdav,
  };
  function require(name) {
    var key = String(name).replace(/.*\//, '');
    // 打包产物可能 require("axios/lib/core/Axios") 之类的子路径，一律回落到主对象。
    if (/^axios(\/|$)/i.test(String(name))) return axios;
    if (packages[key]) return packages[key];
    if (key === 'url') return { URL: URL, URLSearchParams: URLSearchParams };
    if (packages[name]) return packages[name];
    var msg = 'MusicFree 插件依赖未内置：' + name;
    globalThis.__mfErrors.push(msg);
    try { __mfHost.log(msg); } catch (e) {}
    throw new Error(msg);
  }
  globalThis.module = moduleObj;
  globalThis.exports = exportsObj;
  globalThis.require = require;
  globalThis.axios = axios;
  globalThis.CryptoJS = CryptoJS;
  globalThis.console = globalThis.console || {};
  ['log','warn','error','info'].forEach(function (k) {
    var orig = globalThis.console[k];
    globalThis.console[k] = function () {
      var s = k + ': ' + Array.prototype.slice.call(arguments).map(String).join(' ').slice(0, 300);
      try { __mfHost.log(s); } catch (e) {}
      if ((k === 'error' || k === 'warn') && globalThis.__mfErrors.length < 20) {
        globalThis.__mfErrors.push(s);
      }
      if (orig) try { orig.apply(console, arguments); } catch (e) {}
    };
  });
  /* ---------- MusicFree env：用户变量（WebDAV / Navidrome 等需要） ---------- */
  var userVarsCache = null;
  globalThis.env = {
    appVersion: '26.5.20', os: 'android', lang: 'zh-CN', userVariables: {},
    getUserVariables: function () {
      if (!userVarsCache) {
        try { userVarsCache = JSON.parse(__mfHost.vars() || '{}') || {}; }
        catch (e) { userVarsCache = {}; }
      }
      return userVarsCache;
    },
    setUserVariables: function (o) {
      userVarsCache = o || {};
      try { __mfHost.setVars(JSON.stringify(userVarsCache)); } catch (e) {}
    },
    getConfig: function (k) { return globalThis.env.getUserVariables()[k]; },
    setConfig: function (k, v) {
      var o = globalThis.env.getUserVariables(); o[k] = v;
      globalThis.env.setUserVariables(o);
    },
  };
  globalThis.process = { env: {}, platform: 'android', version: '1.0.0' };
  globalThis.setTimeout = setTimeout;
  globalThis.clearTimeout = clearTimeout;
  globalThis.setInterval = setInterval;
  globalThis.clearInterval = clearInterval;

  /* ---------- XHR 桥：插件自带浏览器版 axios 时也能发请求，且不受 CORS 限制 ---------- */
  function BridgeXHR() {
    this.readyState = 0; this.status = 0; this.statusText = '';
    this.responseText = ''; this.response = ''; this.responseURL = '';
    this.responseType = ''; this.timeout = 0; this.withCredentials = false;
    this._reqHeaders = {}; this._respHeaders = {}; this._aborted = false;
    this.onreadystatechange = null; this.onload = null; this.onerror = null;
    this.onloadend = null; this.ontimeout = null; this.onprogress = null;
    this.onabort = null; this.onloadstart = null;
  }
  BridgeXHR.UNSENT = 0; BridgeXHR.OPENED = 1; BridgeXHR.HEADERS_RECEIVED = 2;
  BridgeXHR.LOADING = 3; BridgeXHR.DONE = 4;
  BridgeXHR.prototype._fire = function (name) {
    var f = this['on' + name];
    try { if (typeof f === 'function') f.call(this); }
    catch (e) { try { __mfHost.log('xhr ' + name + ': ' + e); } catch (e2) {} }
  };
  BridgeXHR.prototype.open = function (method, url, async) {
    this._method = String(method || 'GET').toUpperCase();
    this._url = String(url); this.responseURL = this._url;
    this._async = async !== false;
    this.readyState = 1; this.status = 0;
    this._fire('loadstart'); this._fire('readystatechange');
  };
  BridgeXHR.prototype.setRequestHeader = function (k, v) { this._reqHeaders[k] = String(v); };
  BridgeXHR.prototype.getAllResponseHeaders = function () {
    return Object.keys(this._respHeaders || {}).map(function (k) {
      return k + ': ' + this._respHeaders[k];
    }, this).join('\r\n');
  };
  BridgeXHR.prototype.getResponseHeader = function (k) {
    var lk = String(k).toLowerCase(), h = this._respHeaders || {};
    for (var n in h) if (n.toLowerCase() === lk) return h[n];
    return null;
  };
  BridgeXHR.prototype.overrideMimeType = function () {};
  BridgeXHR.prototype.abort = function () {
    this._aborted = true; this.readyState = 4;
    this._fire('abort'); this._fire('loadend');
  };
  BridgeXHR.prototype.send = function (body) {
    var self = this;
    if (!this._url) return;
    var b = null;
    if (body != null) {
      if (typeof body === 'string') b = body;
      else { try { b = JSON.stringify(body); } catch (e) { b = String(body); } }
    }
    var id = 'x' + String(++httpSeq);
    httpCbs[id] = function (err, resp, text) {
      if (self._aborted) return;
      var code = (resp && resp.statusCode) || (err ? 0 : 200);
      self.status = code; self.statusText = String(code);
      self._respHeaders = (resp && resp.headers) || {};
      self.responseText = text || '';
      if (self.responseType === 'json') {
        try { self.response = JSON.parse(text || 'null'); } catch (e) { self.response = null; }
      } else self.response = self.responseText;
      self.readyState = 4;
      self._fire('readystatechange');
      if (err && !code) self._fire('error'); else self._fire('load');
      self._fire('loadend');
    };
    __mfHost.http(id, this._url, JSON.stringify({
      method: this._method, headers: this._reqHeaders, body: b,
      timeout: this.timeout || 10000, rawStatus: true,
    }));
  };
  globalThis.XMLHttpRequest = BridgeXHR;

  /* ---------- fetch 桥 ---------- */
  globalThis.fetch = function (input, init) {
    var url = typeof input === 'string' ? input : (input && input.url) || String(input);
    var o = init || {};
    if (input && typeof input === 'object' && typeof input.method === 'string' && !o.method) o.method = input.method;
    var headers = {};
    if (o.headers) {
      if (typeof o.headers.forEach === 'function') o.headers.forEach(function (v, k) { headers[k] = v; });
      else Object.keys(o.headers).forEach(function (k) { headers[k] = o.headers[k]; });
    } else if (input && typeof input === 'object' && input.headers) {
      var ih = input.headers;
      if (typeof ih.forEach === 'function') ih.forEach(function (v, k) { headers[k] = v; });
      else Object.keys(ih).forEach(function (k) { headers[k] = ih[k]; });
    }
    var b = o.body;
    if (b != null && typeof b !== 'string') { try { b = JSON.stringify(b); } catch (e) { b = String(b); } }
    return new Promise(function (resolve, reject) {
      var id = 'f' + String(++httpSeq);
      httpCbs[id] = function (err, resp, text) {
        if (err && !(resp && resp.statusCode)) { reject(new TypeError(err)); return; }
        var code = (resp && resp.statusCode) || 200, h = (resp && resp.headers) || {};
        var bodyText = text || '';
        var hdrs = {
          get: function (k) { var lk = String(k).toLowerCase(); for (var n in h) if (n.toLowerCase() === lk) return h[n]; return null; },
          has: function (k) { return this.get(k) !== null; },
          forEach: function (fn) { Object.keys(h).forEach(function (n) { fn(h[n], n); }); },
          entries: function () { return Object.keys(h).map(function (n) { return [n, h[n]]; }); },
        };
        resolve({
          ok: code >= 200 && code < 300, status: code, statusText: String(code),
          url: url, redirected: false, type: 'basic', bodyUsed: false, headers: hdrs,
          text: function () { return Promise.resolve(bodyText); },
          json: function () { try { return Promise.resolve(JSON.parse(bodyText)); } catch (e) { return Promise.reject(e); } },
          arrayBuffer: function () {
            var a = new Uint8Array(bodyText.length);
            for (var i = 0; i < bodyText.length; i++) a[i] = bodyText.charCodeAt(i) & 255;
            return Promise.resolve(a.buffer);
          },
          blob: function () { return Promise.resolve(new Blob([bodyText])); },
          clone: function () { return globalThis.fetch(input, init); },
        });
      };
      __mfHost.http(id, url, JSON.stringify({
        method: String(o.method || 'GET').toUpperCase(), headers: headers, body: b,
        timeout: o.timeout || 10000, rawStatus: true,
      }));
    });
  };

  /* ---------- 运行时自检：连接测试与日志里能看到桥是否齐全 ---------- */
  globalThis.__mfSelfCheck = function () {
    return JSON.stringify({
      axiosCallable: typeof axios === 'function',
      axiosDefault: typeof axios.default === 'function',
      axiosGet: typeof axios.get === 'function',
      axiosRequest: typeof axios.request === 'function',
      axiosCreateRequest: typeof axios.create().request === 'function',
      xhrBridged: globalThis.XMLHttpRequest === BridgeXHR,
      fetchBridged: typeof globalThis.fetch === 'function',
      userVars: typeof globalThis.env.getUserVariables === 'function',
    });
  };

  /* ---------- 宿主与插件之间的调用 ---------- */
  globalThis.__mfHttpCb = function (id, err, respJson, body) {
    var cb = httpCbs[id]; if (!cb) return;
    delete httpCbs[id];
    var resp = {}; try { resp = JSON.parse(respJson); } catch (e) {}
    try { cb(err || null, resp, body || ''); } catch (e) { __mfHost.log('http cb: ' + e); }
  };
  globalThis.__mfErrors = [];
  function looksLikePlugin(o) {
    if (!o || typeof o !== 'object') return false;
    return typeof o.search === 'function' || typeof o.getMediaSource === 'function' ||
      typeof o.getLyric === 'function' || (typeof o.platform === 'string' && o.platform);
  }
  function findPlugin() {
    var candidates = [
      moduleObj.exports,
      globalThis.module && globalThis.module.exports,
      globalThis.exports,
      globalThis.__plugin__, globalThis.plugin, globalThis.default,
    ];
    // webpack / UMD 打包的插件常把导出挂在全局对象上，逐个探测。
    try {
      var skip = { __mfHost:1, __mfMeta:1, __mfCall:1, __mfHttpCb:1, __mfReady:1,
        __mfErrors:1, module:1, exports:1, require:1, console:1, process:1,
        setTimeout:1, setInterval:1, axios:1, CryptoJS:1, env:1 };
      var keys = Object.keys(globalThis);
      for (var i = 0; i < keys.length && i < 400; i++) {
        var k = keys[i];
        if (skip[k]) continue;
        var v; try { v = globalThis[k]; } catch (e) { continue; }
        if (looksLikePlugin(v)) candidates.push(v);
      }
    } catch (e) {}
    for (var j = 0; j < candidates.length; j++) {
      var c = candidates[j];
      if (c && typeof c === 'object') {
        if (c.default && looksLikePlugin(c.default)) c = c.default;
        if (looksLikePlugin(c)) { moduleObj.exports = c; return c; }
      }
    }
    return null;
  }
  globalThis.__mfMeta = function () {
    try {
      var p = findPlugin();
      if (!p) {
        __mfHost.meta(JSON.stringify({
          error: '插件未导出可识别对象（module.exports / 全局导出都没找到 search 或 getMediaSource）',
          errors: globalThis.__mfErrors.slice(0, 8),
          globalKeys: Object.keys(globalThis).filter(function (k) {
            return /plugin|music|export|source/i.test(k);
          }).slice(0, 20),
        }));
        return;
      }
      __mfHost.meta(JSON.stringify({
        platform: p.platform || '', version: p.version || '',
        cacheControl: p.cacheControl || '',
        methods: Object.keys(p).filter(function (k) { return typeof p[k] === 'function'; }),
        srcUrl: p.srcUrl || '', primaryKey: p.primaryKey || '',
        author: p.author || '', description: p.description || '',
        supportedSearchType: p.supportedSearchType || ['music'],
        userVariables: p.userVariables || [],
        hints: p.hints || {},
        errors: globalThis.__mfErrors.slice(0, 8),
      }));
    } catch (e) {
      __mfHost.meta(JSON.stringify({ error: String(e && (e.message || e)),
        errors: globalThis.__mfErrors.slice(0, 8) }));
    }
  };
  globalThis.__mfCall = function (id, method, argsJson) {
    var p = moduleObj.exports || findPlugin() || {};
    var fn = p[method];
    if (typeof fn !== 'function') { __mfHost.reject(id, '插件未实现 ' + method); return; }
    var args = [];
    try { args = JSON.parse(argsJson); } catch (e) {}
    try {
      Promise.resolve(fn.apply(p, args)).then(function (v) {
        __mfHost.resolve(id, JSON.stringify(v === undefined ? null : v));
      }, function (e) { __mfHost.reject(id, String(e && (e.message || e))); });
    } catch (e) { __mfHost.reject(id, String(e && (e.message || e))); }
  };
  globalThis.__mfReady = true;
})();
