package com.novabeat.desktop;

import com.novabeat.desktop.Core.*;
import com.sun.net.httpserver.*;

import java.awt.Desktop;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** NovaBeat Linux：本地 JVM 服务 + 网页壳入口。只绑 127.0.0.1，不对外暴露。 */
public final class Main {

    private static final ExecutorService POOL = Executors.newFixedThreadPool(16);
    private static volatile Map<String, Object> STATE = Core.obj(
            "title", "", "artist", "", "playing", false, "positionMs", 0L, "durationMs", 0L);

    public static void main(String[] args) throws Exception {
        int port = 0;
        boolean browser = true;
        for (String arg : args) if ("--self-test".equals(arg)) System.exit(SelfTest.run());
        for (int i = 0; i < args.length; i++) {
            if ("--no-browser".equals(args[i])) browser = false;
            if ("--port".equals(args[i]) && i + 1 < args.length) port = Integer.parseInt(args[++i]);
            if ("--help".equals(args[i])) {
                System.out.println("NovaBeat Linux " + Core.VERSION);
                System.out.println("用法: novabeat [--port 18732] [--no-browser]");
                return;
            }
        }
        Log.init();
        Config.load();
        Sources.loadCustom();
        if (port == 0) port = Config.port();
        Log.i("BOOT", "启动 " + Core.VERSION + " port=" + port + " 日志=" + Log.path());

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/", Main::route);
        server.setExecutor(POOL);
        server.start();

        String url = "http://127.0.0.1:" + port + "/";
        System.out.println("\n  NovaBeat Linux " + Core.VERSION);
        System.out.println("  打开 " + url);
        System.out.println("  日志 " + Log.path());
        System.out.println("  按 Ctrl+C 退出\n");
        Log.i("BOOT", "服务就绪 " + url);

        if (browser) openBrowser(url);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.stop(0);
            POOL.shutdownNow();
            Log.i("BOOT", "已退出");
        }));
        Thread.currentThread().join();
    }

    private static void openBrowser(String url) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(new URI(url));
                return;
            }
        } catch (Exception ignored) {}
        // 无桌面会话时退回 xdg-open，常见于服务器 / 容器
        try { new ProcessBuilder("xdg-open", url).start(); } catch (Exception ignored) {}
    }

    // ── 路由 ──────────────────────────────────────────────────
    private static void route(HttpExchange ex) throws IOException {
        String p = ex.getRequestURI().getPath();
        String m = ex.getRequestMethod();
        try {
            if (p.equals("/") || p.isEmpty()) { asset(ex, "index.html"); return; }
            if (p.equals("/app.js")) { asset(ex, "app.js"); return; }
            if (p.equals("/style.css")) { asset(ex, "style.css"); return; }

            if (p.equals("/api/stream")) {
                String u = Core.param(ex, "u");
                if (u.isEmpty()) { Core.json(ex, 400, Core.obj("error", "缺少 u")); return; }
                StreamProxy.handle(ex, Http.unb64url(u));
                return;
            }
            if (p.equals("/api/health")) {
                Core.json(ex, 200, Core.obj("ok", true, "version", Core.VERSION,
                        "log", Log.path(), "java", System.getProperty("java.version"),
                        "consent", Config.consent()));
                return;
            }
            if (p.equals("/api/config")) {
                if ("POST".equals(m)) {
                    Object o = Json.parse(Core.body(ex));
                    for (Map.Entry<String, Object> e : Json.map(o).entrySet()) {
                        String k = e.getKey();
                        if (k.equals("port") || k.equals("consent") || k.equals("mpris")
                                || k.endsWith("Cookie") || k.equals("pluginsUrl")
                                || k.equals("serverUrl") || k.equals("serverUser")
                                || k.equals("serverPass") || k.equals("videoAspect")
                                || k.equals("localFolders") || k.equals("ncmEnabled")
                                || k.equals("ncmPath")) {
                            Config.set(k, e.getValue());
                            if (k.equals("ncmPath")) writeNcmPath(e.getValue());
                        }
                    }
                    Log.i("CONFIG", "设置已更新");
                }
                Core.json(ex, 200, Config.all());
                return;
            }
            if (p.equals("/api/sources")) {
                Core.json(ex, 200, Core.arr(
                        Core.obj("id", "local", "label", "本地音乐"),
                        Core.obj("id", "netease", "label", "网易云"),
                        Core.obj("id", "bili", "label", "哔哩哔哩"),
                        Core.obj("id", "custom", "label", "自定义音源"),
                        Core.obj("id", "server", "label", "自建服务器"),
                        Core.obj("id", "ncm", "label", "网易云 CLI"),
                        Core.obj("id", "plugin", "label", "插件（仅登记）")));
                return;
            }
            if (p.equals("/api/search")) { search(ex); return; }
            if (p.equals("/api/resolve")) { resolve(ex); return; }
            if (p.equals("/api/probe")) { probe(ex); return; }
            if (p.equals("/api/lyric")) { lyric(ex); return; }
            if (p.equals("/api/lyric/import")) { lyricImport(ex); return; }
            if (p.equals("/api/local")) { Core.json(ex, 200, Core.obj("tracks", Sources.local())); return; }
            if (p.equals("/api/bv")) {
                Core.json(ex, 200, Bili.expand(Core.param(ex, "input"))); return;
            }
            if (p.equals("/api/qr/generate")) { Core.json(ex, 200, Bili.qrGenerate()); return; }
            if (p.equals("/api/qr/poll")) { Core.json(ex, 200, Bili.qrPoll()); return; }
            if (p.equals("/api/custom/list")) { Core.json(ex, 200, Core.obj("sources", Sources.customList())); return; }
            if (p.equals("/api/custom/add")) { addCustom(ex); return; }
            if (p.equals("/api/custom/remove")) {
                Core.json(ex, 200, Sources.removeCustom(Core.param(ex, "name"))); return;
            }
            if (p.equals("/api/plugins/import")) { pluginImport(ex); return; }
            if (p.equals("/api/plugins/test")) { Core.json(ex, 200, Sources.pluginTest()); return; }
            if (p.equals("/api/download")) {
                Core.json(ex, 200, Sources.download(Json.map(Json.parse(Core.body(ex))))); return;
            }
            if (p.equals("/api/download/status")) {
                Map<String, Object> st = Sources.DL.get(Core.param(ex, "id"));
                Core.json(ex, 200, st == null ? Core.obj("state", "unknown") : st); return;
            }
            if (p.equals("/api/ncm/status")) { Core.json(ex, 200, NcmCli.status()); return; }
            if (p.equals("/api/ncm/recommend")) {
                int rounds = Integer.parseInt(defaultIf(Core.param(ex, "rounds"), "0"));
                Core.json(ex, 200, NcmCli.recommend(rounds)); return;
            }
            if (p.equals("/api/ncm/lyric")) {
                String raw = NcmCli.lyric(Core.param(ex, "songId"));
                Core.json(ex, 200, Core.obj("lines", Sources.parseLrc(raw), "raw", Sources.clean(raw))); return;
            }
            if (p.equals("/api/logs")) { Core.text(ex, 200, "text/plain", Log.tail(400)); return; }
            if (p.equals("/api/logs/export")) {
                String name = "NovaBeat-" + Core.VERSION + "-" + Core.nowStamp() + ".log";
                ex.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + name + "\"");
                Core.text(ex, 200, "text/plain", Log.tail(4000)); return;
            }
            if (p.equals("/api/state")) {
                if ("POST".equals(m)) {
                    STATE = Json.map(Json.parse(Core.body(ex)));
                    if (Boolean.TRUE.equals(STATE.get("playing")) && !Json.str(STATE.get("title")).isEmpty())
                        NcmCli.record(Json.str(STATE.get("title")), Json.str(STATE.get("artist")));
                    Core.json(ex, 200, STATE); return;
                }
                Core.json(ex, 200, STATE); return;
            }
            Core.json(ex, 404, Core.obj("error", "未知接口 " + p));
        } catch (Exception e) {
            Log.e("API", p + " 异常 " + e);
            try { Core.json(ex, 500, Core.obj("error", String.valueOf(e))); } catch (IOException ignored) {}
        }
    }

    private static void asset(HttpExchange ex, String name) throws IOException {
        // 开发时优先读同目录 web/，发布时读 jar 内资源
        Path f = Paths.get("web", name);
        byte[] b;
        if (Files.exists(f)) b = Files.readAllBytes(f);
        else {
            try (InputStream in = Main.class.getResourceAsStream("/web/" + name)) {
                if (in == null) { Core.text(ex, 404, "text/plain", "缺少资源 " + name); return; }
                b = in.readAllBytes();
            }
        }
        String type = name.endsWith(".js") ? "application/javascript"
                : name.endsWith(".css") ? "text/css" : "text/html";
        Core.bytes(ex, 200, type, b);
    }

    // ── 聚合搜索 ──────────────────────────────────────────────
    private static void search(HttpExchange ex) throws IOException {
        String q = Core.param(ex, "q").trim();
        String sel = Core.param(ex, "sources");
        if (sel.isEmpty()) sel = "local,netease,bili,custom,server";
        int page = Math.max(1, Integer.parseInt(defaultIf(Core.param(ex, "page"), "1")));
        long t0 = System.currentTimeMillis();
        if (q.isEmpty()) { Core.json(ex, 200, Core.obj("tracks", Sources.local(), "bySource", Core.obj(), "elapsedMs", 0)); return; }

        Set<String> want = new HashSet<>(Arrays.asList(sel.split(",")));
        List<Future<List<Object>>> fs = new ArrayList<>();
        List<String> names = new ArrayList<>();
        if (want.contains("netease")) { names.add("netease"); fs.add(POOL.submit(() -> Netease.search(q, 20))); }
        if (want.contains("bili")) { names.add("bili"); fs.add(POOL.submit(() -> Bili.search(q, page, 20))); }
        if (want.contains("custom")) { names.add("custom"); fs.add(POOL.submit(() -> Sources.customSearch(q))); }
        if (want.contains("server")) { names.add("server"); fs.add(POOL.submit(() -> Sources.serverSearch(q))); }
        if (want.contains("ncm")) { names.add("ncm"); fs.add(POOL.submit(() -> NcmCli.search(q))); }
        // 本地曲目按标题过滤，离线也能搜
        if (want.contains("local")) {
            names.add("local");
            fs.add(POOL.submit(() -> {
                List<Object> out = new ArrayList<>();
                for (Object t : Sources.local())
                    if (Json.atStr(t, "title").toLowerCase().contains(q.toLowerCase())) out.add(t);
                return out;
            }));
        }

        List<Object> all = new ArrayList<>();
        Map<String, Object> by = new LinkedHashMap<>();
        for (int i = 0; i < fs.size(); i++) {
            List<Object> got;
            try { got = fs.get(i).get(10, TimeUnit.SECONDS); }
            catch (Exception e) { got = new ArrayList<>(); Log.w("SEARCH", names.get(i) + " 超时 " + e); }
            by.put(names.get(i), got.size());
            all.addAll(got);
        }
        if (want.contains("plugin")) by.put("plugin", "未接运行时");
        long ms = System.currentTimeMillis() - t0;
        Log.i("SEARCH", "「" + q + "」→ " + all.size() + " 条 " + by + " " + ms + "ms");
        Core.json(ex, 200, Core.obj("tracks", all, "bySource", by, "elapsedMs", ms));
    }

    // ── 取流：返回本地代理地址，网页永远不直连 CDN ────────────────
    private static void resolve(HttpExchange ex) throws IOException {
        String src = Core.param(ex, "source");
        String raw = Core.param(ex, "id");
        String mode = defaultIf(Core.param(ex, "mode"), "audio");
        List<String> urls = new ArrayList<>();
        Map<String, Object> extra = new LinkedHashMap<>();

        switch (src) {
            case "bili": {
                Map<String, Object> s = Bili.streamSet(raw);
                List<Object> audio = Json.list(s.get("audio"));
                List<Object> combined = Json.list(s.get("combined"));
                List<Object> video = Json.list(s.get("video"));
                List<Object> pool = new ArrayList<>(audio);
                pool.addAll(combined);
                if ("video".equals(mode)) {
                    extra.put("videoUrls", proxied(Json.list(s.get("video"))));
                    extra.put("audioUrls", proxied(audio));
                    extra.put("combinedUrls", proxied(combined));
                    if (!combined.isEmpty()) pool = new ArrayList<>(combined);
                    else if (!video.isEmpty()) pool = new ArrayList<>(video);
                }
                for (Object o : pool) urls.add(String.valueOf(o));
                extra.put("hasVideo", !video.isEmpty() || !combined.isEmpty());
                extra.put("total", urls.size());
                break;
            }
            case "netease": urls.addAll(Netease.resolveUrls(raw)); break;
            case "ncm": {
                // CLI 只给元数据；播放复用已验证的网易云取流链路，不让 CLI 自己拉起播放器
                String title = Core.param(ex, "title"), artist = Core.param(ex, "artist");
                String numeric = raw.matches("\\d+") ? raw : "";
                if (numeric.isEmpty()) {
                    List<Object> cand = Netease.search((title + " " + artist).trim(), 10);
                    numeric = pickBestId(title, artist, cand);
                    Log.d("NCM", "反查播放 id「" + title + "」→ " + (numeric.isEmpty() ? "未匹配" : numeric));
                }
                if (!numeric.isEmpty()) urls.addAll(Netease.resolveUrls(numeric));
                extra.put("viaNeteaseId", numeric);
                break;
            }
            case "local": case "custom": case "server": case "file": urls.add(raw); break;
            default: Core.json(ex, 400, Core.obj("error", "未知音源 " + src)); return;
        }
        String preflight = Core.param(ex, "probe");
        if ("1".equals(preflight) && "bili".equals(src) && urls.size() > 1) {
            List<Object> objs = new ArrayList<>(urls);
            urls = Bili.probe(objs);
        }
        Log.i("RESOLVE", src + " " + raw + " → " + urls.size() + " 条可播候选");
        Map<String, Object> out = Core.obj(
                "ok", !urls.isEmpty(),
                "urls", proxied(new ArrayList<Object>(urls)),
                "source", src, "mode", mode);
        out.putAll(extra);
        Core.json(ex, 200, out);
    }
    private static List<Object> proxied(Collection<Object> urls) {
        List<Object> out = new ArrayList<>();
        for (Object o : urls) {
            String u = String.valueOf(o);
            if (u.isEmpty()) continue;
            out.add("/api/stream?u=" + Http.b64url(u));
        }
        return out;
    }
    private static void probe(HttpExchange ex) throws IOException {
        Object o = Json.parse(Core.body(ex));
        Core.json(ex, 200, Core.obj("urls", proxied(new ArrayList<Object>(Bili.probe(Json.list(Json.at(o, "urls")))))));
    }

    private static void lyric(HttpExchange ex) throws IOException {
        String src = Core.param(ex, "source"), id = Core.param(ex, "id");
        String raw = "netease".equals(src) ? Netease.lyric(id) : "";
        Core.json(ex, 200, Core.obj("lines", Sources.parseLrc(raw), "raw", Sources.clean(raw)));
    }
    private static void lyricImport(HttpExchange ex) throws IOException {
        Object o = Json.parse(Core.body(ex));
        String raw = Json.atStr(o, "raw");
        Core.json(ex, 200, Core.obj("lines", Sources.parseLrc(raw), "cleaned", Sources.clean(raw)));
    }
    private static void addCustom(HttpExchange ex) throws IOException {
        Object o = Json.parse(Core.body(ex));
        Core.json(ex, 200, Sources.addCustom(Json.atStr(o, "config")));
    }
    private static void pluginImport(HttpExchange ex) throws IOException {
        Object o = Json.parse(Core.body(ex));
        Core.json(ex, 200, Sources.pluginImport(Json.atStr(o, "url")));
    }
    /** CLI 曲目反查网易云数字 id：完全一致 > 曲名包含 > 字符 bigram 相似度。 */
    private static String pickBestId(String title, String artist, List<Object> cand) {
        double best = 0; String id = "";
        for (Object t : cand) {
            String ct = Json.atStr(t, "title"), ca = Json.atStr(t, "artist");
            double s = sim(title, ct);
            if (!artist.isEmpty() && !ca.isEmpty() && (ca.contains(artist) || artist.contains(ca))) s += 0.12;
            s = Math.min(1.0, s);
            if (s > best) { best = s; id = Json.atStr(t, "rawId"); }
        }
        return best >= 0.45 ? id : "";
    }
    private static double sim(String a, String b) {
        a = a.replaceAll("[【】\\[\\]()（）·:：,，\\s]", "").toLowerCase();
        b = b.replaceAll("[【】\\[\\]()（）·:：,，\\s]", "").toLowerCase();
        if (a.isEmpty() || b.isEmpty()) return 0;
        if (a.equals(b)) return 1.0;
        if (a.contains(b) || b.contains(a)) return 0.86;
        Set<String> x = new HashSet<>(), y = new HashSet<>();
        for (int i = 0; i + 1 < a.length(); i++) x.add(a.substring(i, i + 2));
        for (int i = 0; i + 1 < b.length(); i++) y.add(b.substring(i, i + 2));
        if (x.isEmpty() || y.isEmpty()) return a.equals(b) ? 1.0 : 0;
        Set<String> inter = new HashSet<>(x); inter.retainAll(y);
        Set<String> union = new HashSet<>(x); union.addAll(y);
        return (double) inter.size() / union.size();
    }
    private static void writeNcmPath(Object v) {
        try {
            Files.createDirectories(Core.CONFIG_DIR);
            Path f = Core.CONFIG_DIR.resolve("ncm-cli.path");
            String s = Json.str(v).trim();
            if (s.isEmpty()) Files.deleteIfExists(f);
            else Files.writeString(f, s, java.nio.charset.StandardCharsets.UTF_8);
        } catch (IOException e) { Log.w("NCM", "自定义路径写入失败 " + e); }
    }
    private static String defaultIf(String v, String d) { return v == null || v.isEmpty() ? d : v; }
}
