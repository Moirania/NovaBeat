package com.novabeat.desktop;

import com.novabeat.desktop.Core.*;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

/**
 * 哔哩哔哩音源。逐文件移植 NovaBeat Android 侧已验证的逻辑
 * （其中请求头与候选排序源自 NeriPlayer，GPL-3.0-or-later，见 NOTICE.md）：
 * WBI 签名、匿名 buvid 指纹、扫码登录、BV 分 P、收藏夹、四档 playurl、
 * 收齐 backup、upos 主站优先、AVC 编码优先、403 降档与并发预检。
 * Cookie 只存本机，不内置账号，不提供绕过付费/DRM/地区限制的能力。
 */
public final class Bili {
    public static final String API = "https://api.bilibili.com";
    public static final Pattern BV = Pattern.compile("BV[0-9A-Za-z]{10}");
    private static final int[] MIXIN = {
            46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
            27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
            37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
            22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52
    };
    private static volatile String mixinKey = "";
    private static volatile long mixinAt = 0L;
    private static volatile String anonymousCookie = "";

    private Bili() {}

    public static Map<String, String> headers(String cookie) {
        LinkedHashMap<String, String> h = new LinkedHashMap<>();
        h.put("Referer", "https://www.bilibili.com/");
        h.put("Origin", "https://www.bilibili.com");
        h.put("User-Agent", Core.UA_PC);
        h.put("Accept", "application/json, text/plain, */*");
        StringBuilder ck = new StringBuilder();
        if (cookie != null && !cookie.isEmpty()) ck.append(cookie);
        if (!anonymousCookie.isEmpty()) {
            if (ck.length() > 0) ck.append("; ");
            ck.append(anonymousCookie);
        }
        if (ck.length() > 0) h.put("Cookie", ck.toString());
        return h;
    }
    private static Map<String, String> headers() { return headers(Config.s("biliCookie")); }

    private static void ensureFingerprint() {
        if (!anonymousCookie.isEmpty()) return;
        try {
            Http.Res r = Http.get(API + "/x/frontend/finger/spi", headers(""), 6000);
            Object d = Json.at(r.json(), "data");
            List<String> parts = new ArrayList<>();
            String b3 = Json.atStr(d, "b_3"), b4 = Json.atStr(d, "b_4");
            if (!b3.isEmpty()) parts.add("buvid3=" + b3);
            if (!b4.isEmpty()) parts.add("buvid4=" + b4);
            parts.add("b_nut=" + System.currentTimeMillis() / 1000);
            parts.add("_uuid=" + UUID.randomUUID());
            anonymousCookie = String.join("; ", parts);
            Log.d("BILI", "匿名指纹就位");
        } catch (Exception e) { Log.w("BILI", "指纹获取失败 " + e); }
    }

    private static String mixin() {
        if (!mixinKey.isEmpty() && System.currentTimeMillis() - mixinAt < 600_000L) return mixinKey;
        try {
            Http.Res r = Http.get(API + "/x/web-interface/nav", headers(""), 6000);
            Object wbi = Json.at(r.json(), "data", "wbi_img");
            String img = Json.atStr(wbi, "img_url"), sub = Json.atStr(wbi, "sub_url");
            if (!img.isEmpty() && !sub.isEmpty()) {
                img = img.substring(img.lastIndexOf('/') + 1).replaceFirst("\\..*$", "");
                sub = sub.substring(sub.lastIndexOf('/') + 1).replaceFirst("\\..*$", "");
                String raw = img + sub;
                StringBuilder b = new StringBuilder();
                for (int i = 0; i < 32; i++) {
                    int k = MIXIN[i];
                    b.append(k < raw.length() ? raw.charAt(k) : '0');
                }
                mixinKey = b.toString();
                mixinAt = System.currentTimeMillis();
            }
        } catch (Exception e) { Log.w("BILI", "WBI key 失败 " + e); }
        return mixinKey;
    }

    /** 参数按 key 排序 → urlencode → md5(query + mixinKey)。 */
    private static String sign(String path, Map<String, String> params) {
        TreeMap<String, String> sorted = new TreeMap<>(params);
        StringBuilder q = new StringBuilder();
        for (Map.Entry<String, String> e : sorted.entrySet()) {
            if (q.length() > 0) q.append('&');
            q.append(e.getKey()).append('=').append(Http.enc(e.getValue()));
        }
        String key = mixin();
        if (key.isEmpty()) return API + path + "?" + q;
        return API + path + "?" + q + "&w_rid=" + Http.md5(q + key);
    }

    // ── 扫码登录 ──────────────────────────────────────────────

    private static final Map<String, String> QR = new ConcurrentHashMap<>();
    public static Map<String, Object> qrGenerate() {
        try {
            Http.Res r = Http.get(API + "/x/passport-login/web/qrcode/generate", headers(""), 8000);
            Object d = Json.at(r.json(), "data");
            String key = Json.atStr(d, "qrcode_key"), url = Json.atStr(d, "url");
            if (r.code != 200 || key.isEmpty() || url.isEmpty()) {
                String why = "HTTP " + r.code + " / 网络不可达或接口返回为空";
                Log.w("BILI", "扫码生成失败 " + why);
                return Core.obj("ok", false, "error", "二维码生成失败：" + why);
            }
            QR.put("key", key);
            String qrText = "";
            try {
                // Linux 上 qrencode 常已预装；没有就退回链接文本，不引第三方二维码库
                Process p = new ProcessBuilder("qrencode", "-t", "ANSIUTF8", "-m", "1", url).start();
                qrText = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                p.waitFor(2, java.util.concurrent.TimeUnit.SECONDS);
            } catch (Exception ignored) {}
            Log.i("BILI", "扫码登录已生成" + (qrText.isEmpty() ? "（无 qrencode，仅链接）" : "（终端二维码）"));
            return Core.obj("ok", true, "key", key, "url", url, "qrText", qrText);
        } catch (Exception e) {
            return Core.obj("ok", false, "error", String.valueOf(e));
        }
    }
    public static Map<String, Object> qrPoll() {
        String key = QR.getOrDefault("key", "");
        if (key.isEmpty()) return Core.obj("status", "no_session");
        try {
            String u = API + "/x/passport-login/web/qrcode/poll?qrcode_key=" + Http.enc(key);
            Http.Res r = Http.get(u, headers(""), 8000);
            Object d = Json.at(r.json(), "data");
            long code = Json.lng(Json.at(d, "code"));
            String status;
            if (code == 0) {
                // 从 Set-Cookie 抽出 SESSDATA / bili_jct 等，只存本机
                StringBuilder ck = new StringBuilder();
                for (String sc : r.headers.getOrDefault("Set-Cookie", Collections.emptyList())) {
                    String pair = sc.split(";", 2)[0].trim();
                    if (!pair.isEmpty()) { if (ck.length() > 0) ck.append("; "); ck.append(pair); }
                }
                String merged = mergeCookie(Config.s("biliCookie"), ck.toString());
                if (!merged.isEmpty()) Config.set("biliCookie", merged);
                status = "success";
                Log.i("BILI", "扫码登录成功，Cookie 已写本机");
            } else if (code == 86038) status = "expired";
            else if (code == 86090) status = "scanned";
            else status = "waiting";
            return Core.obj("status", status, "code", code, "message", Json.atStr(d, "message"));
        } catch (Exception e) {
            return Core.obj("status", "error", "error", String.valueOf(e));
        }
    }
    private static String mergeCookie(String old, String extra) {
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        for (String src : Arrays.asList(old, extra)) {
            for (String kv : src.split(";")) {
                int i = kv.indexOf('=');
                if (i > 0) m.put(kv.substring(0, i).trim(), kv.substring(i + 1).trim());
            }
        }
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : m.entrySet()) {
            if (b.length() > 0) b.append("; ");
            b.append(e.getKey()).append('=').append(e.getValue());
        }
        return b.toString();
    }

    // ── 搜索 / 稿件 / 收藏夹 ─────────────────────────────────────

    private static List<Object> toTracks(Object arr) {
        List<Object> out = new ArrayList<>();
        for (Object o : Json.list(arr)) {
            String bvid = Json.atStr(o, "bvid");
            if (bvid.isEmpty()) {
                String arc = Json.atStr(o, "arcurl");
                bvid = arc.contains("/") ? arc.substring(arc.lastIndexOf('/') + 1) : "";
            }
            if (bvid.isEmpty()) continue;
            String title = Json.atStr(o, "title").replaceAll("<[^>]*>", "");
            String pic = Json.atStr(o, "pic");
            if (pic.startsWith("//")) pic = "https:" + pic;
            else if (pic.startsWith("http:")) pic = "https:" + pic.substring(5);
            out.add(Core.obj(
                    "id", "bili_" + bvid,
                    "rawId", bvid,
                    "title", title,
                    "artist", Json.atStr(o, "author").isEmpty() ? "哔哩哔哩" : Json.atStr(o, "author"),
                    "album", "", "cover", pic,
                    "durationMs", 0L, "source", "bili"));
        }
        return out;
    }

    public static List<Object> search(String keyword, int page, int size) {
        ensureFingerprint();
        try {
            LinkedHashMap<String, String> p = new LinkedHashMap<>();
            p.put("keyword", keyword); p.put("search_type", "video");
            p.put("page", String.valueOf(page)); p.put("page_size", String.valueOf(size));
            p.put("wts", String.valueOf(System.currentTimeMillis() / 1000));
            Http.Res r = Http.get(sign("/x/web-interface/wbi/search/type", p), headers(), 8000);
            Object res = Json.at(r.json(), "data", "result");
            if (res == null) res = Json.at(r.json(), "result");
            List<Object> t = toTracks(res);
            if (!t.isEmpty()) { Log.d("BILI", "WBI 搜索 " + keyword + " → " + t.size() + " 条"); return t; }
            Log.w("BILI", "WBI 搜索无结果 HTTP " + r.code + " code=" + Json.atStr(r.json(), "code"));
        } catch (Exception e) { Log.w("BILI", "WBI 搜索失败，回退旧端点 " + e); }
        try {
            String u = API + "/x/web-interface/search/type?search_type=video&keyword="
                    + Http.enc(keyword) + "&page=" + page;
            Http.Res r = Http.get(u, headers(), 8000);
            List<Object> t = toTracks(Json.at(r.json(), "data", "result"));
            Log.w("BILI", "旧端点搜索 HTTP " + r.code + " → " + t.size() + " 条");
            return t;
        } catch (Exception e) {
            Log.w("BILI", "旧端点搜索也失败 " + e);
            return new ArrayList<>();
        }
    }

    /** BV / 收藏夹链接 → 展开全部分 P。 */
    public static Map<String, Object> expand(String input) {
        ensureFingerprint();
        String t = input.trim();
        Matcher bv = BV.matcher(t);
        String mediaId = "";
        Matcher fav = Pattern.compile("(?:fid=|media_id=)(\\d+)").matcher(t);
        if (fav.find()) mediaId = fav.group(1);
        else if (!bv.find() && t.matches("\\d{6,}")) mediaId = t;

        List<String> bvids = new ArrayList<>();
        if (!mediaId.isEmpty()) {
            try {
                String u = API + "/x/v3/fav/resource/list?media_id=" + Http.enc(mediaId)
                        + "&pn=1&ps=40&order=mtime&type=0";
                for (Object m : Json.list(Json.at(Http.get(u, headers(), 8000).json(), "data", "medias"))) {
                    String b = Json.atStr(m, "bvid");
                    if (!b.isEmpty()) bvids.add(b);
                }
                Log.i("BILI", "收藏夹 " + mediaId + " 展开 " + bvids.size() + " 个稿件");
            } catch (Exception e) { Log.w("BILI", "收藏夹失败 " + e); }
        } else {
            bv = BV.matcher(t);
            while (bv.find()) if (!bvids.contains(bv.group())) bvids.add(bv.group());
        }

        List<Object> tracks = new ArrayList<>();
        for (String b : bvids) {
            try {
                Object d = Json.at(Http.get(API + "/x/web-interface/view?bvid=" + b, headers(), 8000).json(), "data");
                String cover = Json.atStr(d, "pic").replaceFirst("^//", "https://");
                String title = Json.atStr(d, "title"), up = Json.atStr(d, "owner", "name");
                List<Object> pages = Json.list(Json.at(d, "pages"));
                if (pages.isEmpty()) {
                    tracks.add(Core.obj("id", "bili_" + b, "rawId", b,
                            "title", title, "artist", up.isEmpty() ? "哔哩哔哩" : up,
                            "album", "", "cover", cover, "durationMs", 0L, "source", "bili"));
                    continue;
                }
                int i = 0;
                for (Object pg : pages) {
                    i++;
                    long cid = Json.lng(Json.at(pg, "cid"));
                    String part = Json.atStr(pg, "part");
                    tracks.add(Core.obj(
                            "id", "bili_" + b + "|" + cid, "rawId", b + "|" + cid,
                            "title", pages.size() > 1 ? title + " · P" + i + " " + part : title,
                            "artist", up.isEmpty() ? "哔哩哔哩" : up,
                            "album", "", "cover", cover,
                            "durationMs", Json.lng(Json.at(pg, "duration")) * 1000L,
                            "source", "bili", "cid", cid));
                }
                Log.i("BILI", b + " 展开 " + pages.size() + " 个分 P");
            } catch (Exception e) { Log.w("BILI", "view " + b + " 失败 " + e); }
        }
        return Core.obj("tracks", tracks, "count", tracks.size());
    }

    // ── 取流 ──────────────────────────────────────────────────

    private static List<String> collectUrls(Object o) {
        List<String> out = new ArrayList<>();
        String base = Json.atStr(o, "baseUrl");
        if (base.isEmpty()) base = Json.atStr(o, "url");
        if (base.startsWith("http")) out.add(base);
        for (Object b : Json.list(Json.at(o, "backupUrl"))) {
            String s = String.valueOf(b);
            if (s.startsWith("http")) out.add(s);
        }
        for (Object b : Json.list(Json.at(o, "backup_url"))) {
            String s = String.valueOf(b);
            if (s.startsWith("http")) out.add(s);
        }
        return out;
    }

    /** 上游同款排序：upos-* 主站 3 → bilivideo 2 → mountaintoys 镜像 1 → 其他 0。 */
    public static List<String> prioritize(List<String> urls) {
        List<String> dedup = new ArrayList<>(new LinkedHashSet<>(urls));
        List<int[]> score = new ArrayList<>();
        for (int i = 0; i < dedup.size(); i++) score.add(new int[]{score(dedup.get(i)), i});
        score.sort((a, b) -> a[0] != b[0] ? Integer.compare(b[0], a[0]) : Integer.compare(a[1], b[1]));
        List<String> out = new ArrayList<>();
        for (int[] s : score) out.add(dedup.get(s[1]));
        return out;
    }
    private static int score(String url) {
        String host = "";
        try { host = new URI(url).getHost().toLowerCase(); } catch (Exception ignored) {}
        boolean bv = host.endsWith("bilivideo.com") || host.endsWith("bilivideo.cn");
        if (host.startsWith("upos-") && bv) return 3;
        if (bv) return 2;
        if (host.endsWith("mountaintoys.cn")) return 1;
        return 0;
    }

    private static Object playurl(String bvid, long cid, int fnval, int fourk, int qn) {
        LinkedHashMap<String, String> p = new LinkedHashMap<>();
        p.put("bvid", bvid); p.put("cid", String.valueOf(cid));
        p.put("fnval", String.valueOf(fnval)); p.put("fnver", "0");
        p.put("fourk", String.valueOf(fourk)); p.put("qn", String.valueOf(qn));
        p.put("wts", String.valueOf(System.currentTimeMillis() / 1000));
        try {
            String signed = sign("/x/player/wbi/playurl", p);
            Http.Res r = Http.get(signed, headers(), 8000);
            if (Json.lng(Json.at(r.json(), "code")) == 0 && Json.at(r.json(), "data") != null) return Json.at(r.json(), "data");
        } catch (Exception e) { Log.w("BILI", "WBI playurl 失败 " + e); }
        try {
            TreeMap<String, String> sorted = new TreeMap<>(p);
            StringBuilder q = new StringBuilder();
            for (Map.Entry<String, String> e : sorted.entrySet()) {
                if (q.length() > 0) q.append('&');
                q.append(e.getKey()).append('=').append(Http.enc(e.getValue()));
            }
            return Json.at(Http.get(API + "/x/player/playurl?" + q, headers(), 8000).json(), "data");
        } catch (Exception e) {
            Log.w("BILI", "playurl 旧端点失败 " + e);
            return null;
        }
    }

    /** 一条稿件的全部可用直链，按 视频 / 音频 / 合并流 分组。 */
    public static Map<String, Object> streamSet(String rawId) {
        ensureFingerprint();
        String[] sp = rawId.split("\\|", 2);
        String bvid = sp[0];
        long cid = sp.length > 1 ? parseLong(sp[1]) : 0L;
        if (cid == 0) {
            try { cid = Json.lng(Json.at(Http.get(API + "/x/web-interface/view?bvid=" + bvid, headers(), 8000).json(), "data", "cid")); }
            catch (Exception e) { Log.w("BILI", "view cid 失败 " + e); }
        }
        if (cid == 0) return Core.obj("video", new ArrayList<>(), "audio", new ArrayList<>(), "combined", new ArrayList<>());

        List<String> combined = new ArrayList<>(), audio = new ArrayList<>();
        List<Map<String, Object>> videoEntries = new ArrayList<>();
        int[][] tiers = {{16, 1, 127}, {16, 0, 80}, {0, 0, 64}, {0, 0, 16}};
        for (int[] t : tiers) {
            Object d = playurl(bvid, cid, t[0], t[1], t[2]);
            if (d == null) continue;
            for (Object du : Json.list(Json.at(d, "durl"))) combined.addAll(collectUrls(du));
            Object dash = Json.at(d, "dash");
            for (Object v : Json.list(Json.at(dash, "video"))) {
                videoEntries.add(Core.obj("codec", Json.atStr(v, "codecs"), "urls", collectUrls(v)));
            }
            for (Object a : Json.list(Json.at(dash, "audio"))) audio.addAll(collectUrls(a));
            Log.d("BILI", "档位 fnval=" + t[0] + " qn=" + t[2] + " → durl=" + combined.size()
                    + " video=" + videoEntries.size() + " audio=" + audio.size());
            if (combined.size() >= 2 || (videoEntries.size() >= 2 && audio.size() >= 2)) break;
        }
        // AVC(H.264) 优先；HEVC / AV1 留作候选，部分设备硬解不支持会黑屏。
        videoEntries.sort((a, b) -> Integer.compare(codecScore(String.valueOf(b.get("codec"))), codecScore(String.valueOf(a.get("codec")))));
        List<String> video = new ArrayList<>();
        for (Map<String, Object> e : videoEntries)
            for (Object u : Json.list(e.get("urls"))) video.add(String.valueOf(u));
        return Core.obj(
                "video", prioritize(video),
                "audio", prioritize(audio),
                "combined", prioritize(combined),
                "cid", cid, "bvid", bvid);
    }
    private static int codecScore(String c) {
        String l = c.toLowerCase();
        if (l.contains("avc")) return 3;
        if (l.contains("hev") || l.contains("hvc")) return 2;
        if (l.contains("av01") || l.contains("av1")) return 1;
        return 2;
    }
    private static long parseLong(String s) { try { return Long.parseLong(s); } catch (Exception e) { return 0L; } }

    /** 并发 Range 预检：只留 200/206 的直链，403 的镜像不再进播放队列。 */
    public static List<String> probe(List<Object> urls) {
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(6, Math.max(1, urls.size())));
        List<Future<String>> fs = new ArrayList<>();
        for (Object o : urls) {
            String u = String.valueOf(o);
            fs.add(pool.submit(() -> {
                try {
                    LinkedHashMap<String, String> h = new LinkedHashMap<>();
                    h.put("User-Agent", Core.UA_PC);
                    h.put("Referer", Core.BILI_REFERER);
                    h.put("Range", "bytes=0-1023");
                    String ck = Config.s("biliCookie");
                    if (!ck.isEmpty() && !u.contains("akamaized")) h.put("Cookie", ck);
                    Http.Res r = Http.request("GET", u, h, null, 4000, true);
                    if (r.code == 200 || r.code == 206) return u;
                } catch (Exception ignored) {}
                return "";
            }));
        }
        List<String> ok = new ArrayList<>();
        for (Future<String> f : fs) {
            try { String v = f.get(5, TimeUnit.SECONDS); if (!v.isEmpty()) ok.add(v); } catch (Exception ignored) {}
        }
        pool.shutdownNow();
        Log.i("BILI", "直链预检 " + ok.size() + "/" + urls.size() + " 可用");
        return ok;
    }
}
