package com.novabeat.desktop;

import com.novabeat.desktop.Core.*;

import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

/**
 * 本地库、声明式自定义音源、MusicFree 插件订阅、自建服务器、歌词清洗与下载。
 * 与 Android 版共用同一套规则与数据结构；Android 专属的 MediaStore / SAF / WebView 运行时
 * 在这里换成文件系统与本地 HTTP 代理。
 */
public final class Sources {
    private Sources() {}

    // ── 本地音频 ───────────────────────────────────────────────
    private static final Set<String> AUDIO_EXT = new HashSet<>(Arrays.asList(
            ".mp3", ".m4a", ".flac", ".wav", ".ogg", ".aac", ".opus", ".webm"));

    public static List<Object> local() {
        List<Object> out = new ArrayList<>();
        List<Path> roots = new ArrayList<>();
        roots.add(Core.HOME.resolve("Music"));
        for (String extra : Config.s("localFolders").split("\n")) {
            if (!extra.trim().isEmpty()) roots.add(Paths.get(extra.trim()));
        }
        for (Path root : roots) {
            if (!Files.isDirectory(root)) continue;
            try (java.util.stream.Stream<Path> s = Files.walk(root, 3)) {
                s.filter(Files::isRegularFile).filter(p -> AUDIO_EXT.contains(ext(p.toString())))
                        .sorted(Comparator.comparing(p -> p.getFileName().toString())).limit(500)
                        .forEach(p -> {
                            String name = p.getFileName().toString();
                            String base = name.substring(0, name.lastIndexOf('.'));
                            out.add(Core.obj(
                                    "id", "local_" + Http.md5(p.toString()),
                                    "rawId", p.toUri().toString(),
                                    "title", base,
                                    "artist", "本地文件",
                                    "album", root.getFileName().toString(),
                                    "cover", "",
                                    "durationMs", 0L,
                                    "source", "local",
                                    "url", p.toUri().toString()));
                        });
            } catch (IOException e) { Log.w("LOCAL", root + " 扫描失败 " + e); }
        }
        Log.i("LOCAL", "本地曲目 " + out.size() + " 首");
        return out;
    }
    private static String ext(String p) {
        int i = p.lastIndexOf('.');
        return i < 0 ? "" : p.substring(i).toLowerCase();
    }

    // ── 声明式自定义音源（真正可搜） ─────────────────────────────
    private static volatile List<Map<String, Object>> customs = new ArrayList<>();
    private static final Path CUSTOM_FILE = Core.DATA_DIR.resolve("custom_sources.json");

    public static synchronized void loadCustom() {
        try {
            if (Files.exists(CUSTOM_FILE))
                customs = toMaps(Json.parse(new String(Files.readAllBytes(CUSTOM_FILE), StandardCharsets.UTF_8)));
        } catch (Exception e) { Log.w("CUSTOM", "读取失败 " + e); }
    }
    private static List<Map<String, Object>> toMaps(Object o) {
        List<Map<String, Object>> l = new ArrayList<>();
        for (Object x : Json.list(o)) l.add(Json.map(x));
        return l;
    }
    public static synchronized Map<String, Object> addCustom(String raw) {
        String t = raw.trim();
        // .js 声明式配置：只做文本规范化，绝不执行第三方脚本
        if (looksLikeScript(t)) {
            String normalized = normalizeJsConfig(t);
            if (normalized == null) return Core.obj("ok", false, "error", "这是可执行 JS 脚本，本版只收声明式配置");
            t = normalized;
        }
        Object o = Json.parse(t);
        if (!(o instanceof Map) || Json.atStr(o, "search").isEmpty())
            return Core.obj("ok", false, "error", "配置无法解析：至少需要 search 字段");
        Map<String, Object> cfg = Json.map(o);
        cfg.putIfAbsent("name", "自定义音源");
        cfg.putIfAbsent("list", "data");
        cfg.putIfAbsent("fields", Core.obj("title", "name", "artist", "singer", "cover", "pic", "url", "url"));
        customs.add(cfg);
        saveCustom();
        Log.i("CUSTOM", "新增音源 " + cfg.get("name"));
        return Core.obj("ok", true, "name", cfg.get("name"), "count", customs.size());
    }
    public static synchronized Map<String, Object> removeCustom(String name) {
        customs.removeIf(c -> String.valueOf(c.get("name")).equals(name));
        saveCustom();
        return Core.obj("ok", true, "count", customs.size());
    }
    public static synchronized List<Object> customList() {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> c : customs)
            out.add(Core.obj("name", c.get("name"), "search", Http.stripQuery(Json.str(c.get("search")))));
        return out;
    }
    private static void saveCustom() {
        try {
            Files.createDirectories(Core.DATA_DIR);
            Files.write(CUSTOM_FILE, Json.stringify(customs).getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException e) { Log.w("CUSTOM", "保存失败 " + e); }
    }
    private static boolean looksLikeScript(String t) {
        return t.contains("function ") || t.contains("=>") || t.contains("require(")
                || t.contains("module.exports") || t.contains("export default")
                || t.contains("//") || t.contains("'");
    }
    private static String normalizeJsConfig(String t) {
        String s = t;
        // 字符串内的 //（如 https://）不能当注释剥掉
        s = s.replaceAll("(?m)^\\s*//.*$", "");
        s = s.replaceAll("/\\*(?s:.*?)\\*/", "");
        s = s.replaceFirst("(?s)^.*?(?:export\\s+default|module\\.exports\\s*=|const\\s+\\w+\\s*=|let\\s+\\w+\\s*=|var\\s+\\w+\\s*=)\\s*", "");
        s = s.replaceAll(",\\s*([}\\]])", "$1");
        s = s.replace('\'', '"');
        s = s.replaceAll("(?m)([{\\s,])([A-Za-z_$][\\w$]*)\\s*:", "$1\"$2\":");
        int st = s.indexOf('{'), en = s.lastIndexOf('}');
        if (st < 0 || en <= st) return null;
        return s.substring(st, en + 1);
    }

    public static List<Object> customSearch(String query) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> c : new ArrayList<>(customs)) {
            try {
                String url = Json.str(c.get("search"))
                        .replace("{query}", Http.enc(query))
                        .replace("{id}", Http.enc(query));
                LinkedHashMap<String, String> h = new LinkedHashMap<>();
                h.put("User-Agent", Core.UA_PC);
                String ref = Json.str(c.get("referer"));
                if (!ref.isEmpty()) h.put("Referer", ref);
                Http.Res r = Http.get(url, h, 8000);
                Object cur = r.json();
                for (String k : Json.str(c.get("list")).split("\\."))
                    cur = cur instanceof Map ? Json.at(cur, k) : null;
                Map<String, Object> f = Json.map(c.get("fields"));
                for (Object item : Json.list(cur)) {
                    String u = field(item, f, "url");
                    out.add(Core.obj(
                            "id", "custom_" + Http.md5(String.valueOf(c.get("name")) + field(item, f, "title")),
                            "rawId", u,
                            "title", field(item, f, "title"),
                            "artist", field(item, f, "artist").isEmpty() ? String.valueOf(c.get("name")) : field(item, f, "artist"),
                            "album", "", "cover", field(item, f, "cover"),
                            "durationMs", 0L, "source", "custom",
                            "url", u));
                }
                Log.d("CUSTOM", c.get("name") + " 命中 " + out.size() + " 条");
            } catch (Exception e) { Log.w("CUSTOM", c.get("name") + " 检索失败 " + e); }
        }
        return out;
    }
    private static String field(Object item, Map<String, Object> f, String key) {
        String path = Json.str(f.get(key));
        if (path.isEmpty()) return "";
        Object cur = item;
        for (String k : path.split("\\.")) cur = cur instanceof Map ? Json.at(cur, k) : null;
        return Json.str(cur);
    }

    // ── MusicFree 插件订阅 ─────────────────────────────────────
    private static final Path PLUGIN_CACHE = Core.DATA_DIR.resolve("plugins.json");
    public static Map<String, Object> pluginImport(String url) {
        if (!Config.consent()) return Core.obj("ok", false, "error", "请先阅读并同意权属声明");
        String u = url.trim().replaceAll("\\s+", "");
        if (u.isEmpty()) u = Config.s("pluginsUrl");
        Config.set("pluginsUrl", u);
        try {
            Http.Res r = Http.get(u, Collections.singletonMap("User-Agent", Core.UA_PC), 10000);
            if (r.code != 200) return Core.obj("ok", false, "error", "索引 HTTP " + r.code);
            Object o = r.json();
            List<Object> ps = Json.list(Json.at(o, "plugins"));
            if (ps.isEmpty()) return Core.obj("ok", false, "error", "索引里没有 plugins 数组");
            Files.createDirectories(Core.DATA_DIR);
            Files.write(PLUGIN_CACHE, r.body, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            Log.i("PLUGIN", "订阅导入 " + ps.size() + " 个插件");
            return Core.obj("ok", true, "count", ps.size(), "bytes", r.body.length,
                    "note", "插件已登记；Linux 版未接 JS 运行时，暂不执行插件检索（见 README 边界）");
        } catch (Exception e) {
            return Core.obj("ok", false, "error", String.valueOf(e));
        }
    }
    public static Map<String, Object> pluginTest() {
        List<Object> steps = new ArrayList<>();
        String u = Config.s("pluginsUrl").trim().replaceAll("\\s+", "");
        try {
            Http.Res idx = Http.get(u, Collections.singletonMap("User-Agent", Core.UA_PC), 10000);
            List<Object> ps = Json.list(Json.at(idx.json(), "plugins"));
            steps.add(Core.obj("name", "索引 HTTP", "ok", idx.code == 200, "detail", idx.code + " · " + ps.size() + " 个插件"));
            int ok = 0;
            for (int i = 0; i < Math.min(3, ps.size()); i++) {
                String pu = Json.atStr(ps.get(i), "url");
                try {
                    Http.Res r = Http.get(pu, Collections.singletonMap("User-Agent", Core.UA_PC), 8000);
                    if (r.code == 200 && r.body.length > 0) ok++;
                    steps.add(Core.obj("name", "下载 " + Json.atStr(ps.get(i), "name"), "ok", r.code == 200,
                            "detail", r.code + " · " + r.body.length + " B"));
                } catch (Exception e) {
                    steps.add(Core.obj("name", "下载 " + Json.atStr(ps.get(i), "name"), "ok", false, "detail", String.valueOf(e)));
                }
            }
            steps.add(Core.obj("name", "脚本运行时", "ok", false,
                    "detail", "未接入：本版不执行第三方 JS，插件仅登记与连通性测试"));
            steps.add(Core.obj("name", "search(\"热门\")", "ok", false,
                    "detail", "跳过：无插件运行时。请用「自定义音源」配置声明式 JSON 接口"));
            return Core.obj("steps", steps, "downloaded", ok);
        } catch (Exception e) {
            steps.add(Core.obj("name", "索引 HTTP", "ok", false, "detail", String.valueOf(e)));
            return Core.obj("steps", steps, "downloaded", 0);
        }
    }

    // ── 自建服务器（Subsonic REST） ─────────────────────────────
    public static List<Object> serverSearch(String query) {
        String base = Config.s("serverUrl").replaceAll("/+$", "");
        if (base.isEmpty()) return new ArrayList<>();
        String auth = "u=" + Http.enc(Config.s("serverUser"))
                + "&p=" + Http.enc(Config.s("serverPass"))
                + "&v=1.16.1&c=NovaBeatLinux&f=json";
        List<Object> out = new ArrayList<>();
        try {
            String url = base + "/rest/search3.view?" + auth + "&query=" + Http.enc(query) + "&songCount=30";
            Http.Res r = Http.get(url, new LinkedHashMap<>(), 8000);
            for (Object s : Json.list(Json.at(r.json(), "subsonic-response", "searchResult3", "song"))) {
                String id = Json.atStr(s, "id");
                String stream = base + "/rest/stream.view?" + auth + "&id=" + Http.enc(id);
                out.add(Core.obj("id", "server_" + id, "rawId", id,
                        "title", Json.atStr(s, "title"),
                        "artist", Json.atStr(s, "artist").isEmpty() ? "未知艺人" : Json.atStr(s, "artist"),
                        "album", Json.atStr(s, "album"), "cover", "",
                        "durationMs", Json.lng(Json.at(s, "duration")) * 1000L,
                        "source", "server", "url", stream));
            }
        } catch (Exception e) { Log.w("SERVER", "检索失败 " + e); }
        return out;
    }

    // ── 歌词清洗与解析（移植 LyricSanitizer） ──────────────────────
    private static final Pattern FULL_BRACKET = Pattern.compile("[【〖]([^】〗]*)[】〗]");
    private static boolean cjk(char c) {
        return (c >= 0x3400 && c <= 0x9FFF) || (c >= 0xF900 && c <= 0xFAFF)
                || c == '々' || c == '〆' || c == 'ヶ';
    }
    private static boolean kana(char c) {
        return (c >= 0x3040 && c <= 0x30FF) || (c >= 0x31F0 && c <= 0x31FF)
                || (c >= 0xFF66 && c <= 0xFF9D) || c == 'ー' || c == 'ゝ' || c == 'ゞ';
    }
    /** 只删「块内不含汉字与假名、且含拉丁字母」的全角括号块；半角 [...] 一律不动。 */
    public static String cleanLine(String line) {
        if (!line.contains("【") && !line.contains("〖")) return line;
        Matcher m = FULL_BRACKET.matcher(line);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String inner = m.group(1);
            boolean latin = false, cj = false;
            for (char c : inner.toCharArray()) {
                if (c < 128 && Character.isLetter(c)) latin = true;
                if (cjk(c) || kana(c)) cj = true;
            }
            m.appendReplacement(sb, Matcher.quoteReplacement((latin && !cj) ? "" : m.group()));
        }
        m.appendTail(sb);
        return sb.toString().replaceAll(" {2,}", " ").trim();
    }
    public static String clean(String raw) {
        StringBuilder b = new StringBuilder();
        for (String l : raw.split("\n", -1)) {
            if (b.length() > 0) b.append('\n');
            // 含 XML 标签的行原样跳过，避免破坏 TTML 结构
            b.append(l.contains("<") && l.contains(">") ? l : cleanLine(l));
        }
        return b.toString();
    }
    private static final Pattern LRC_TAG = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]");
    public static List<Object> parseLrc(String raw) {
        String text = clean(raw);
        List<Object> lines = new ArrayList<>();
        for (String l : text.split("\n")) {
            Matcher m = LRC_TAG.matcher(l);
            long first = -1;
            String body = "";
            int end = 0;
            while (m.find()) {
                long ms = Long.parseLong(m.group(1)) * 60_000L + Long.parseLong(m.group(2)) * 1000L;
                String frac = m.group(3);
                if (frac != null) ms += Long.parseLong(frac) * (frac.length() == 2 ? 10L : 1L);
                if (first < 0) first = ms;
                end = m.end();
            }
            if (first < 0) continue;
            body = l.substring(end).trim();
            if (!body.isEmpty()) lines.add(Core.obj("t", first, "text", body));
        }
        return lines;
    }

    // ── 下载（音频 / 视频 + 本地 mux） ───────────────────────────
    public static final Map<String, Map<String, Object>> DL = new ConcurrentHashMap<>();

    public static Map<String, Object> download(Map<String, Object> req) {
        String id = "dl_" + System.currentTimeMillis();
        String title = safe(Json.str(req.get("title")));
        String mode = Json.str(req.get("mode"));
        List<Object> urls = Json.list(req.get("urls"));
        Map<String, Object> st = new ConcurrentHashMap<>();
        st.put("id", id); st.put("state", "running"); st.put("percent", 0);
        st.put("detail", "准备中"); DL.put(id, st);
        new Thread(() -> {
            try {
                Files.createDirectories(Core.MUSIC_DIR);
                Files.createDirectories(Core.VIDEO_DIR);
                if ("video".equals(mode)) {
                    List<Object> vids = Json.list(req.get("videoUrls"));
                    List<Object> auds = Json.list(req.get("audioUrls"));
                    if (!vids.isEmpty() && !auds.isEmpty()) mux(id, st, title, vids, auds);
                    else saveOne(id, st, title, urls, Core.VIDEO_DIR, ".mp4");
                } else saveOne(id, st, title, urls, Core.MUSIC_DIR, ".mp3");
            } catch (Exception e) {
                st.put("state", "error"); st.put("detail", String.valueOf(e));
                Log.e("DOWNLOAD", "失败 " + e);
            }
        }, "novabeat-download").start();
        return Core.obj("ok", true, "id", id);
    }

    private static void saveOne(String id, Map<String, Object> st, String title,
                                List<Object> urls, Path dir, String defExt) {
        for (Object o : urls) {
            String u = String.valueOf(o);
            if (!u.startsWith("http")) continue;
            try {
                st.put("detail", "下载 " + Http.stripQuery(u));
                LinkedHashMap<String, String> h = new LinkedHashMap<>();
                h.put("User-Agent", Core.UA_PC);
                String host = hostOf(u);
                if (Http.trustedBili(host)) {
                    h.put("Referer", Core.BILI_REFERER);
                    String ck = Config.s("biliCookie");
                    if (!ck.isEmpty() && !host.endsWith("akamaized.net")) h.put("Cookie", ck);
                } else if (Http.is163(host)) {
                    h.put("Referer", "https://music.163.com/");
                    String ck = Config.s("neteaseCookie");
                    if (!ck.isEmpty()) h.put("Cookie", ck);
                }
                HttpResponseLike r = fetch(u, h);
                if (r.code != 200 && r.code != 206) {
                    Log.w("DOWNLOAD", "候选 " + r.code + " 换下一条 " + Http.stripQuery(u));
                    continue;
                }
                String ext = defExt;
                String ct = r.contentType.toLowerCase();
                if (ct.contains("flac")) ext = ".flac";
                else if (ct.contains("mp4") || ct.contains("m4a")) ext = ".m4a";
                else if (ct.contains("ogg")) ext = ".ogg";
                Path dest = dir.resolve(title + ext);
                try (OutputStream os = Files.newOutputStream(dest, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
                    byte[] buf = new byte[64 * 1024];
                    long total = r.length > 0 ? r.length : 1, done = 0;
                    int n;
                    while ((n = r.in.read(buf)) > 0) {
                        os.write(buf, 0, n);
                        done += n;
                        st.put("percent", (int) Math.min(99, done * 100 / total));
                    }
                }
                r.in.close();
                st.put("state", "done"); st.put("percent", 100);
                st.put("detail", dest.toString());
                Log.i("DOWNLOAD", "完成 " + dest + " (" + Files.size(dest) + " B)");
                return;
            } catch (Exception e) { Log.w("DOWNLOAD", "候选失败 " + e); }
        }
        st.put("state", "error");
        st.put("detail", "全部候选不可用（CDN 403 或需登录）");
    }

    /** dash 分离流：分别取 video/audio，用 ffmpeg -c copy 本地封装（不解码）。 */
    private static void mux(String id, Map<String, Object> st, String title,
                            List<Object> vids, List<Object> auds) {
        Path tmpV = null, tmpA = null;
        try {
            tmpV = grab(vids, ".m4v", st, "画面");
            tmpA = grab(auds, ".m4a", st, "音频");
            if (tmpV == null || tmpA == null) {
                st.put("state", "error"); st.put("detail", "画面或音频轨全部候选不可用");
                return;
            }
            if (!hasFfmpeg()) {
                Path v = Core.VIDEO_DIR.resolve(title + "-画面.m4v");
                Path a = Core.VIDEO_DIR.resolve(title + "-音频.m4a");
                Files.move(tmpV, v, StandardCopyOption.REPLACE_EXISTING);
                Files.move(tmpA, a, StandardCopyOption.REPLACE_EXISTING);
                st.put("state", "done"); st.put("percent", 100);
                st.put("detail", "未检测到 ffmpeg，已降级为两个文件：" + v.getFileName() + " / " + a.getFileName());
                Log.w("DOWNLOAD", "ffmpeg 缺失，降级为双文件");
                return;
            }
            Path out = Core.VIDEO_DIR.resolve(title + ".mp4");
            st.put("detail", "ffmpeg 本地封装中");
            Process p = new ProcessBuilder("ffmpeg", "-y", "-loglevel", "error",
                    "-i", tmpV.toString(), "-i", tmpA.toString(), "-c", "copy", out.toString())
                    .redirectErrorStream(true).start();
            String log = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            int rc = p.waitFor();
            if (rc == 0 && Files.size(out) > 0) {
                Files.deleteIfExists(tmpV); Files.deleteIfExists(tmpA);
                st.put("state", "done"); st.put("percent", 100); st.put("detail", out.toString());
                Log.i("DOWNLOAD", "视频封装完成 " + out);
            } else {
                st.put("state", "error"); st.put("detail", "ffmpeg 封装失败：" + log.trim());
            }
        } catch (Exception e) {
            st.put("state", "error"); st.put("detail", String.valueOf(e));
        } finally {
            try { if (tmpV != null) Files.deleteIfExists(tmpV); if (tmpA != null) Files.deleteIfExists(tmpA); } catch (IOException ignored) {}
        }
    }
    private static Path grab(List<Object> urls, String ext, Map<String, Object> st, String label) throws Exception {
        for (Object o : urls) {
            String u = String.valueOf(o);
            LinkedHashMap<String, String> h = new LinkedHashMap<>();
            h.put("User-Agent", Core.UA_PC); h.put("Referer", Core.BILI_REFERER);
            String ck = Config.s("biliCookie");
            if (!ck.isEmpty() && !u.contains("akamaized")) h.put("Cookie", ck);
            try {
                HttpResponseLike r = fetch(u, h);
                if (r.code != 200 && r.code != 206) { r.in.close(); continue; }
                Path f = Files.createTempFile("novabeat-" + label, ext);
                try (OutputStream os = Files.newOutputStream(f, StandardOpenOption.TRUNCATE_EXISTING)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = r.in.read(buf)) > 0) os.write(buf, 0, n);
                }
                r.in.close();
                return f;
            } catch (Exception ignored) {}
        }
        return null;
    }
    private static boolean hasFfmpeg() {
        try { return new ProcessBuilder("ffmpeg", "-version").start().waitFor() == 0; }
        catch (Exception e) { return false; }
    }
    private static String hostOf(String u) { try { return new URI(u).getHost(); } catch (Exception e) { return ""; } }
    private static String safe(String s) { return s.replaceAll("[/\\\\:*?\"<>|\\x00-\\x1f]", "_").trim(); }

    private static final class HttpResponseLike {
        int code; String contentType; long length; InputStream in;
    }
    private static HttpResponseLike fetch(String url, Map<String, String> h) throws Exception {
        java.net.http.HttpResponse<InputStream> r = Http.open(url, h, 30000);
        HttpResponseLike x = new HttpResponseLike();
        x.code = r.statusCode();
        x.contentType = r.headers().firstValue("Content-Type").orElse("");
        x.length = r.headers().firstValue("Content-Length").map(Long::parseLong).orElse(0L);
        x.in = r.body();
        return x;
    }
}
