package com.novabeat.desktop;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.GZIPInputStream;

/** 基础设施：JSON、HTTP、日志、配置、流代理。纯 JDK 11，无第三方依赖。 */
public final class Core {

    public static final String VERSION = "26.5.20-Beta.20261203.2-Linux.1";
    public static final String UA_PC = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
    public static final String UA_APP = "NovaBeat-Linux/" + VERSION;
    public static final String BILI_REFERER = "https://www.bilibili.com"; // 上游无尾部斜杠

    public static final Path HOME = Paths.get(System.getProperty("user.home"));
    public static final Path CONFIG_DIR = HOME.resolve(".config/novabeat");
    public static final Path DATA_DIR = HOME.resolve(".local/share/novabeat");
    public static final Path MUSIC_DIR = HOME.resolve("Music/NovaBeat");
    public static final Path VIDEO_DIR = HOME.resolve("Videos/NovaBeat");
    public static final Path LOG_DIR = DATA_DIR.resolve("logs");

    private Core() {}

    // ────────────────────────────── JSON ──────────────────────────────

    /** 极简递归下降 JSON 解析器：object / array / string / number / bool / null。 */
    public static final class Json {
        private final String s;
        private int p;
        private Json(String s) { this.s = s; }

        public static Object parse(String text) {
            if (text == null) return null;
            String t = text.trim();
            if (t.startsWith("\uFEFF")) t = t.substring(1);
            Json j = new Json(t);
            Object v = j.value();
            j.ws();
            return v;
        }

        private void ws() { while (p < s.length() && Character.isWhitespace(s.charAt(p))) p++; }
        private char peek() { ws(); return p < s.length() ? s.charAt(p) : '\0'; }

        private Object value() {
            char c = peek();
            switch (c) {
                case '{': return obj();
                case '[': return arr();
                case '"': return str();
                case 't': expect("true"); return Boolean.TRUE;
                case 'f': expect("false"); return Boolean.FALSE;
                case 'n': expect("null"); return null;
                default: return num();
            }
        }
        private void expect(String w) {
            if (!s.regionMatches(p, w, 0, w.length())) throw err("expected " + w);
            p += w.length();
        }
        private Map<String, Object> obj() {
            LinkedHashMap<String, Object> m = new LinkedHashMap<>();
            p++; // {
            if (peek() == '}') { p++; return m; }
            while (true) {
                String k = str();
                if (peek() != ':') throw err("expected :");
                p++;
                m.put(k, value());
                char c = peek();
                if (c == ',') { p++; continue; }
                if (c == '}') { p++; return m; }
                throw err("expected , or }");
            }
        }
        private List<Object> arr() {
            ArrayList<Object> a = new ArrayList<>();
            p++; // [
            if (peek() == ']') { p++; return a; }
            while (true) {
                a.add(value());
                char c = peek();
                if (c == ',') { p++; continue; }
                if (c == ']') { p++; return a; }
                throw err("expected , or ]");
            }
        }
        private String str() {
            if (peek() != '"') throw err("expected string");
            p++;
            StringBuilder b = new StringBuilder();
            while (p < s.length()) {
                char c = s.charAt(p++);
                if (c == '"') return b.toString();
                if (c == '\\') {
                    char e = s.charAt(p++);
                    switch (e) {
                        case '"': b.append('"'); break;
                        case '\\': b.append('\\'); break;
                        case '/': b.append('/'); break;
                        case 'b': b.append('\b'); break;
                        case 'f': b.append('\f'); break;
                        case 'n': b.append('\n'); break;
                        case 'r': b.append('\r'); break;
                        case 't': b.append('\t'); break;
                        case 'u':
                            b.append((char) Integer.parseInt(s.substring(p, p + 4), 16));
                            p += 4; break;
                        default: b.append(e);
                    }
                } else b.append(c);
            }
            throw err("unterminated string");
        }
        private Object num() {
            int st = p;
            while (p < s.length() && "-+.eE0123456789".indexOf(s.charAt(p)) >= 0) p++;
            String n = s.substring(st, p);
            if (n.isEmpty()) throw err("invalid value near " + s.substring(Math.max(0, p - 12), Math.min(s.length(), p + 12)));
            try {
                if (n.indexOf('.') < 0 && n.indexOf('e') < 0 && n.indexOf('E') < 0) return Long.parseLong(n);
                return Double.parseDouble(n);
            } catch (NumberFormatException e) { throw err("bad number " + n); }
        }
        private RuntimeException err(String m) { return new IllegalArgumentException("JSON@" + p + ": " + m); }

        public static String stringify(Object o) {
            StringBuilder b = new StringBuilder();
            write(o, b);
            return b.toString();
        }
        private static void write(Object o, StringBuilder b) {
            if (o == null) { b.append("null"); return; }
            if (o instanceof String) { quote((String) o, b); return; }
            if (o instanceof Boolean || o instanceof Number) { b.append(o); return; }
            if (o instanceof Map) {
                b.append('{');
                boolean first = true;
                for (Map.Entry<?, ?> e : ((Map<?, ?>) o).entrySet()) {
                    if (!first) b.append(',');
                    first = false;
                    quote(String.valueOf(e.getKey()), b);
                    b.append(':');
                    write(e.getValue(), b);
                }
                b.append('}'); return;
            }
            if (o instanceof Iterable) {
                b.append('[');
                boolean first = true;
                for (Object v : (Iterable<?>) o) {
                    if (!first) b.append(',');
                    first = false;
                    write(v, b);
                }
                b.append(']'); return;
            }
            quote(String.valueOf(o), b);
        }
        private static void quote(String s, StringBuilder b) {
            b.append('"');
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                switch (c) {
                    case '"': b.append("\\\""); break;
                    case '\\': b.append("\\\\"); break;
                    case '\n': b.append("\\n"); break;
                    case '\r': b.append("\\r"); break;
                    case '\t': b.append("\\t"); break;
                    default:
                        if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                        else b.append(c);
                }
            }
            b.append('"');
        }

        @SuppressWarnings("unchecked")
        public static Map<String, Object> map(Object o) {
            return o instanceof Map ? (Map<String, Object>) o : new LinkedHashMap<>();
        }
        public static List<Object> list(Object o) {
            return o instanceof List ? (List<Object>) o : new ArrayList<>();
        }
        public static String str(Object o) { return o == null ? "" : (o instanceof String ? (String) o : String.valueOf(o)); }
        public static long lng(Object o) {
            if (o instanceof Number) return ((Number) o).longValue();
            try { return Long.parseLong(str(o)); } catch (Exception e) { return 0L; }
        }
        public static int integer(Object o) { return (int) lng(o); }
        /** 变长路径：字符串键走 Map，整数走 List 下标。 */
        public static Object at(Object o, Object... path) {
            Object cur = o;
            for (Object k : path) {
                if (cur == null) return null;
                if (k instanceof Integer && cur instanceof List) {
                    List<Object> l = list(cur);
                    int i = (Integer) k;
                    cur = i >= 0 && i < l.size() ? l.get(i) : null;
                } else if (cur instanceof Map) {
                    cur = map(cur).get(String.valueOf(k));
                } else return null;
            }
            return cur;
        }
        public static String atStr(Object o, Object... path) { return str(at(o, path)); }
    }

    public static Map<String, Object> obj(Object... kv) {
        LinkedHashMap<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(String.valueOf(kv[i]), kv[i + 1]);
        return m;
    }
    public static List<Object> arr(Object... v) { return new ArrayList<>(Arrays.asList(v)); }

    // ────────────────────────────── 日志 ──────────────────────────────

    public static final class Log {
        private static volatile PrintWriter out;
        private static volatile String path;
        private static volatile int lines;
        private static final Object LOCK = new Object();
        private static final int MAX_LINES = 4000, MAX_BYTES = 4 * 1024 * 1024;

        public static synchronized void init() {
            try {
                Files.createDirectories(LOG_DIR);
                String host = safeHost();
                String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
                String name = "NovaBeat-" + VERSION + "-" + host + "-" + stamp + ".log";
                Path f = LOG_DIR.resolve(name);
                out = new PrintWriter(new OutputStreamWriter(Files.newOutputStream(f,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND), StandardCharsets.UTF_8), true);
                path = f.toString();
                out.println("=== NovaBeat Linux " + VERSION + " ===");
                out.println("time=" + new Date() + " os=" + System.getProperty("os.name") + " "
                        + System.getProperty("os.version") + " arch=" + System.getProperty("os.arch")
                        + " java=" + System.getProperty("java.version") + " tz=" + TimeZone.getDefault().getID());
                lines = 2;
            } catch (IOException e) { System.err.println("日志初始化失败: " + e); }
        }
        private static String safeHost() {
            String h;
            try { h = InetAddress.getLocalHost().getHostName(); } catch (Exception e) { h = "localhost"; }
            return h.replaceAll("[^A-Za-z0-9._-]", "_");
        }
        public static String path() { return path == null ? "(未初始化)" : path; }

        private static void write(String level, String tag, String msg) {
            String line = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS").format(new Date())
                    + " " + level + "/" + tag + ": " + sanitize(msg);
            System.out.println(line);
            synchronized (LOCK) {
                if (out == null) return;
                out.println(line);
                lines++;
                if (lines >= MAX_LINES || (path != null && new File(path).length() > MAX_BYTES)) rotate();
            }
        }
        /** 不记录完整直链与 Cookie：query 一律剥掉，Cookie 值脱敏。 */
        private static String sanitize(String s) {
            if (s == null) return "";
            return s.replaceAll("(?i)(cookie|set-cookie|sessdata|music_u|csrf_token|appid|privatekey|apikey|access_token|token)=[^;\\s]+", "$1=***")
                    .replaceAll("(https?://[^\\s?]+)\\?[^\\s]*", "$1");
        }
        private static void rotate() {
            try {
                out.close();
                String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
                Path f = LOG_DIR.resolve("NovaBeat-" + VERSION + "-" + safeHost() + "-" + stamp + ".log");
                out = new PrintWriter(new OutputStreamWriter(Files.newOutputStream(f,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND), StandardCharsets.UTF_8), true);
                path = f.toString(); lines = 0;
                out.println("=== 日志轮转续写 " + new Date() + " ===");
            } catch (IOException ignored) {}
        }
        public static void d(String t, String m) { write("D", t, m); }
        public static void i(String t, String m) { write("I", t, m); }
        public static void w(String t, String m) { write("W", t, m); }
        public static void e(String t, String m) { write("E", t, m); }

        /** 给前端 /api/logs 用的最近若干行。 */
        public static String tail(int n) {
            try {
                if (path == null) return "";
                List<String> all = Files.readAllLines(Paths.get(path), StandardCharsets.UTF_8);
                int from = Math.max(0, all.size() - n);
                return String.join("\n", all.subList(from, all.size()));
            } catch (IOException e) { return "读取日志失败: " + e; }
        }
    }

    // ────────────────────────────── 配置 ──────────────────────────────

    public static final class Config {
        private static volatile Map<String, Object> data = new LinkedHashMap<>();
        private static final Path FILE = CONFIG_DIR.resolve("config.json");

        public static synchronized void load() {
            try {
                Files.createDirectories(CONFIG_DIR);
                if (Files.exists(FILE)) {
                    String t = new String(Files.readAllBytes(FILE), StandardCharsets.UTF_8);
                    Object o = Json.parse(t);
                    if (o instanceof Map) data = Json.map(o);
                }
            } catch (Exception e) { Log.e("CONFIG", "读取失败 " + e); }
            data.putIfAbsent("port", 18732L);
            data.putIfAbsent("consent", false);
            data.putIfAbsent("pluginsUrl", "https://gitee.com/maotoumao/MusicFreePlugins/raw/master/plugins.json");
            data.putIfAbsent("biliCookie", "");
            data.putIfAbsent("neteaseCookie", "");
            data.putIfAbsent("ytCookie", "");
            data.putIfAbsent("serverUrl", "");
            data.putIfAbsent("serverUser", "");
            data.putIfAbsent("serverPass", "");
            data.putIfAbsent("mpris", true);
            data.putIfAbsent("videoAspect", "contain");
            data.putIfAbsent("ncmEnabled", true);
            data.putIfAbsent("ncmPath", "");
            save();
        }
        public static synchronized String s(String k) { return Json.str(data.get(k)); }
        public static synchronized int port() { return Json.integer(data.getOrDefault("port", 18732L)); }
        public static synchronized boolean consent() { return Boolean.TRUE.equals(data.get("consent")); }
        public static synchronized void set(String k, Object v) { data.put(k, v); save(); }
        public static synchronized Map<String, Object> all() {
            LinkedHashMap<String, Object> c = new LinkedHashMap<>(data);
            // 不把凭据明文回给网页
            c.put("biliCookie", mask(Json.str(data.get("biliCookie"))));
            c.put("neteaseCookie", mask(Json.str(data.get("neteaseCookie"))));
            c.put("ytCookie", mask(Json.str(data.get("ytCookie"))));
            c.put("serverPass", mask(Json.str(data.get("serverPass"))));
            return c;
        }
        private static String mask(String v) { return v.isEmpty() ? "" : "已设置(" + v.length() + "字符)"; }
        private static void save() {
            try {
                Files.createDirectories(CONFIG_DIR);
                Files.write(FILE, Json.stringify(data).getBytes(StandardCharsets.UTF_8),
                        StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            } catch (IOException e) { Log.e("CONFIG", "写入失败 " + e); }
        }
    }

    // ────────────────────────────── HTTP ──────────────────────────────

    public static final class Http {
        private static final HttpClient CLIENT = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(6))
                .followRedirects(HttpClient.Redirect.NEVER)
                .version(HttpClient.Version.HTTP_1_1)
                .build();

        public static final class Res {
            public final int code;
            public final Map<String, List<String>> headers;
            public final byte[] body;
            public final String url;
            Res(int c, Map<String, List<String>> h, byte[] b, String u) { code = c; headers = h; body = b; url = u; }
            public String text() { return new String(body, StandardCharsets.UTF_8); }
            public Object json() { try { return Json.parse(text()); } catch (Exception e) { return null; } }
            public String header(String k) {
                for (Map.Entry<String, List<String>> e : headers.entrySet())
                    if (e.getKey().equalsIgnoreCase(k) && !e.getValue().isEmpty()) return e.getValue().get(0);
                return "";
            }
        }

        public static Res request(String method, String url, Map<String, String> headers, byte[] body,
                                  int timeoutMs, boolean follow) throws Exception {
            String cur = url;
            Map<String, String> h = new LinkedHashMap<>(headers);
            byte[] payload = body;
            for (int hop = 0; hop < 6; hop++) {
                HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(cur))
                        .timeout(Duration.ofMillis(timeoutMs));
                for (Map.Entry<String, String> e : h.entrySet()) {
                    if (e.getValue() == null || e.getValue().isEmpty()) continue;
                    try { b.header(e.getKey(), e.getValue()); } catch (IllegalArgumentException ignored) {}
                }
                if (payload == null) b.method(method, HttpRequest.BodyPublishers.noBody());
                else b.method(method, HttpRequest.BodyPublishers.ofByteArray(payload));
                HttpResponse<byte[]> r = CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
                int c = r.statusCode();
                if (follow && (c == 301 || c == 302 || c == 303 || c == 307 || c == 308)) {
                    String loc = r.headers().firstValue("Location").orElse("");
                    if (loc.isEmpty()) break;
                    String next = resolve(cur, loc);
                    // 逐跳保留请求头；Cookie 仅在同属可信域时继续携带
                    if (!trustedNext(url, next)) h.remove("Cookie");
                    if (c == 303) { payload = null; method = "GET"; }
                    cur = next;
                    Log.d("HTTP", "重定向 " + c + " → " + stripQuery(cur));
                    continue;
                }
                Map<String, List<String>> rh = new LinkedHashMap<>();
                r.headers().map().forEach((k, v) -> rh.put(k, v));
                byte[] out = r.body();
                String enc = r.headers().firstValue("Content-Encoding").orElse("");
                if (enc.equalsIgnoreCase("gzip")) {
                    try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(out));
                         ByteArrayOutputStream bo = new ByteArrayOutputStream()) {
                        gz.transferTo(bo); out = bo.toByteArray();
                    } catch (IOException ignored) {}
                }
                return new Res(c, rh, out, cur);
            }
            return new Res(0, new LinkedHashMap<>(), new byte[0], cur);
        }

        public static Res get(String url, Map<String, String> h, int timeout) throws Exception {
            return request("GET", url, h, null, timeout, true);
        }
        public static Res get(String url, Map<String, String> h) throws Exception { return get(url, h, 8000); }
        public static Res postForm(String url, Map<String, String> h, String form, int timeout) throws Exception {
            LinkedHashMap<String, String> hh = new LinkedHashMap<>(h);
            hh.put("Content-Type", "application/x-www-form-urlencoded");
            return request("POST", url, hh, form.getBytes(StandardCharsets.UTF_8), timeout, true);
        }

        /** 只用于代理：返回原始流，调用方负责关闭。 */
        public static HttpResponse<InputStream> open(String url, Map<String, String> h, int timeout) throws Exception {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMillis(timeout));
            for (Map.Entry<String, String> e : h.entrySet())
                if (e.getValue() != null && !e.getValue().isEmpty())
                    try { b.header(e.getKey(), e.getValue()); } catch (IllegalArgumentException ignored) {}
            return CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofInputStream());
        }

        private static String resolve(String base, String loc) {
            try { return new URI(base).resolve(loc).toString(); } catch (Exception e) { return loc; }
        }
        /** Cookie 只在同主机或同一可信域组内继续携带，绝不跨到任意第三方域。 */
        private static boolean trustedNext(String original, String next) {
            try {
                String a = new URI(original).getHost().toLowerCase();
                String b = new URI(next).getHost().toLowerCase();
                if (a.equals(b)) return true;
                if (trustedBili(a) && trustedBili(b)) return true;
                return is163(a) && is163(b);
            } catch (Exception e) { return false; }
        }
        public static boolean is163(String host) {
            return host != null && (host.endsWith("music.163.com") || host.endsWith(".163.com"));
        }
        public static boolean trustedBili(String host) {
            if (host == null) return false;
            String h = host.toLowerCase();
            return h.endsWith("bilibili.com") || h.endsWith("bilivideo.com")
                    || h.endsWith("bilivideo.cn") || h.endsWith("mountaintoys.cn")
                    || h.endsWith("akamaized.net") || h.endsWith("biliapi.net");
        }
        public static String stripQuery(String u) {
            int i = u.indexOf('?');
            return i < 0 ? u : u.substring(0, i);
        }
        public static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
        public static String md5(String s) {
            try {
                byte[] d = MessageDigest.getInstance("MD5").digest(s.getBytes(StandardCharsets.UTF_8));
                StringBuilder b = new StringBuilder();
                for (byte x : d) b.append(String.format("%02x", x));
                return b.toString();
            } catch (Exception e) { return ""; }
        }
        public static String b64url(String s) {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));
        }
        public static String unb64url(String s) {
            return new String(Base64.getUrlDecoder().decode(s), StandardCharsets.UTF_8);
        }
    }

    // ────────────────────────────── 流代理 ──────────────────────────────

    /**
     * /api/stream?u=&lt;base64url 直链&gt;
     * 浏览器直连 B站 CDN 会被 CORS 与 Referer/Cookie 拦住，由本地服务代理并逐跳注入头。
     * Range 透传，网页 &lt;audio&gt;/&lt;video&gt; 才能拖动进度。
     */
    public static final class StreamProxy {
        public static void handle(HttpExchange ex, String rawUrl) throws IOException {
            String range = ex.getRequestHeaders().getFirst("Range");
            String host = "";
            try { host = new URI(rawUrl).getHost(); } catch (Exception ignored) {}

            // 本地文件：离线也能播，且可真机验证 seek
            if (rawUrl.startsWith("file:")) {
                try {
                    Path p = Paths.get(new URI(rawUrl));
                    long size = Files.size(p);
                    long start = 0, end = size - 1;
                    boolean partial = range != null && range.startsWith("bytes=");
                    if (partial) {
                        String[] se = range.substring(6).split("-", 2);
                        start = Long.parseLong(se[0].trim());
                        if (se.length > 1 && !se[1].trim().isEmpty()) end = Long.parseLong(se[1].trim());
                    }
                    end = Math.min(end, size - 1);
                    long len = end - start + 1;
                    Headers h = ex.getResponseHeaders();
                    h.set("Content-Type", guessType(p.toString()));
                    h.set("Accept-Ranges", "bytes");
                    if (partial) h.set("Content-Range", "bytes " + start + "-" + end + "/" + size);
                    h.set("Cache-Control", "no-store");
                    ex.sendResponseHeaders(partial ? 206 : 200, len);
                    try (RandomAccessFile raf = new RandomAccessFile(p.toFile(), "r");
                         OutputStream os = ex.getResponseBody()) {
                        raf.seek(start);
                        byte[] buf = new byte[64 * 1024];
                        long left = len;
                        while (left > 0) {
                            int n = raf.read(buf, 0, (int) Math.min(buf.length, left));
                            if (n < 0) break;
                            os.write(buf, 0, n);
                            left -= n;
                        }
                    }
                    Log.d("STREAM", "file " + p.getFileName() + " range=" + range + " len=" + len);
                    return;
                } catch (Exception e) {
                    fail(ex, 404, "本地文件不可读: " + e);
                    return;
                }
            }

            LinkedHashMap<String, String> base = new LinkedHashMap<>();
            base.put("User-Agent", UA_PC);
            base.put("Accept", "*/*");
            base.put("Accept-Encoding", "identity");
            if (range != null) base.put("Range", range);

            try {
                HttpResponse<InputStream> r = openFollow(rawUrl, base, range);
                int code = r.statusCode();
                Headers oh = ex.getResponseHeaders();
                copyHeaders(r, oh);
                oh.set("Accept-Ranges", "bytes");
                oh.set("Cache-Control", "no-store");
                // 用 chunked，避免上游 chunked / 无 Content-Length 时长度对不上
                ex.sendResponseHeaders(code, 0);
                try (InputStream in = r.body(); OutputStream os = ex.getResponseBody()) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                }
                Log.d("STREAM", Http.stripQuery(rawUrl) + " → " + code + " range=" + range);
            } catch (Exception e) {
                Log.w("STREAM", Http.stripQuery(rawUrl) + " 代理失败 " + e);
                fail(ex, 502, "音源不可达: " + e);
            }
        }
        /** 逐跳跟随 302，每跳重新注入头；Cookie 只在同主机或同可信域组内保留。 */
        private static HttpResponse<InputStream> openFollow(String url, Map<String, String> base, String range) throws Exception {
            String cur = url;
            for (int hop = 0; hop < 6; hop++) {
                String host = "";
                try { host = new URI(cur).getHost(); } catch (Exception ignored) {}
                LinkedHashMap<String, String> h = new LinkedHashMap<>(base);
                if (Http.trustedBili(host)) {
                    h.put("Referer", BILI_REFERER);
                    h.put("Origin", "https://www.bilibili.com");
                    String ck = Config.s("biliCookie");
                    // Akamai 域不携带登录态，与上游一致
                    if (!ck.isEmpty() && !host.endsWith("akamaized.net") && cur.startsWith("https")) h.put("Cookie", ck);
                    if (host.contains("mirrorcosov") && range == null) h.put("Range", "bytes=0-");
                } else if (Http.is163(host)) {
                    h.put("Referer", "https://music.163.com/");
                    String ck = Config.s("neteaseCookie");
                    if (!ck.isEmpty()) h.put("Cookie", ck);
                }
                // 自定义音源 / 自建服务器 / 其他域：不注入任何 Referer 或 Cookie
                HttpResponse<InputStream> r = Http.open(cur, h, 20000);
                int c = r.statusCode();
                if (c == 301 || c == 302 || c == 303 || c == 307 || c == 308) {
                    String loc = r.headers().firstValue("Location").orElse("");
                    r.body().close();
                    if (loc.isEmpty()) return r;
                    String next = new URI(cur).resolve(loc).toString();
                    // 跨到不可信域时，下一跳的 openFollow 会重新按 host 判定，凭据不会带过去
                    cur = next;
                    Log.d("STREAM", "重定向 " + c + " → " + Http.stripQuery(cur));
                    continue;
                }
                return r;
            }
            throw new IOException("重定向次数过多");
        }

        private static void copyHeaders(HttpResponse<InputStream> r, Headers oh) {
            for (Map.Entry<String, List<String>> e : r.headers().map().entrySet()) {
                String k = e.getKey();
                if (k == null || k.startsWith(":")) continue;
                if (k.equalsIgnoreCase("Transfer-Encoding") || k.equalsIgnoreCase("Connection")
                        || k.equalsIgnoreCase("Content-Encoding")) continue;
                if (k.equalsIgnoreCase("Content-Type") || k.equalsIgnoreCase("Content-Range")
                        || k.equalsIgnoreCase("Content-Length")) oh.set(k, e.getValue().get(0));
            }
            if (oh.getFirst("Content-Type") == null) oh.set("Content-Type", "application/octet-stream");
        }
        private static void fail(HttpExchange ex, int code, String msg) throws IOException {
            byte[] b = msg.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
            ex.sendResponseHeaders(code, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        }
        public static String guessType(String p) {
            String l = p.toLowerCase();
            if (l.endsWith(".mp3")) return "audio/mpeg";
            if (l.endsWith(".m4a") || l.endsWith(".mp4")) return "audio/mp4";
            if (l.endsWith(".flac")) return "audio/flac";
            if (l.endsWith(".wav")) return "audio/wav";
            if (l.endsWith(".ogg")) return "audio/ogg";
            if (l.endsWith(".webm")) return "video/webm";
            return "application/octet-stream";
        }
    }

    // ────────────────────────────── 响应工具 ──────────────────────────────

    public static void json(HttpExchange ex, int code, Object o) throws IOException {
        byte[] b = Json.stringify(o).getBytes(StandardCharsets.UTF_8);
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type", "application/json; charset=utf-8");
        h.set("Cache-Control", "no-store");
        ex.sendResponseHeaders(code, b.length);
        ex.getResponseBody().write(b);
        ex.close();
    }
    public static void text(HttpExchange ex, int code, String type, String s) throws IOException {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
        ex.sendResponseHeaders(code, b.length);
        ex.getResponseBody().write(b);
        ex.close();
    }
    public static void bytes(HttpExchange ex, int code, String type, byte[] b) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.sendResponseHeaders(code, b.length);
        ex.getResponseBody().write(b);
        ex.close();
    }
    public static String param(HttpExchange ex, String k) {
        String q = ex.getRequestURI().getRawQuery();
        if (q == null) return "";
        for (String kv : q.split("&")) {
            int i = kv.indexOf('=');
            String key = i < 0 ? kv : kv.substring(0, i);
            if (URLDecoder.decode(key, StandardCharsets.UTF_8).equals(k))
                return i < 0 ? "" : URLDecoder.decode(kv.substring(i + 1), StandardCharsets.UTF_8);
        }
        return "";
    }
    public static String body(HttpExchange ex) throws IOException {
        return new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }
    public static String nowStamp() { return new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date()); }
}
