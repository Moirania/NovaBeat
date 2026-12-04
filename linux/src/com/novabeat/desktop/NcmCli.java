package com.novabeat.desktop;

import com.novabeat.desktop.Core.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

/**
 * 网易云音乐官方 CLI（@music163/ncm-cli）适配层。
 *
 * 参考 https://github.com/NetEase/skills 的三层 CLI 思路：App 不重写一套音乐协议，
 * 而是把「本机已装好的 ncm-cli」当作可被任意语言 spawn 的原子工具，子进程 + stdout 解析。
 * 命令形态取自官方公开文档（music.163.com/st/ncmcli 与开放平台文档），不猜测私有接口：
 *   ncm-cli search song --keyword "…" [--output json]
 *   ncm-cli song lyric --songId …
 *   ncm-cli state / --version / --help / configure / login
 *
 * 三条硬边界：
 *  1. App 不内置、不索取、不代申请 appId / privateKey / API Key，凭证由用户在
 *     网易云音乐开放平台入驻后自行 `ncm-cli configure` / `ncm-cli login` 配置。
 *  2. 不调用 `ncm-cli play`：CLI 自己会拉起 mpv / 内置播放器，与网页 <audio> 抢输出。
 *     这里只取检索、歌词、状态、推荐词；播放仍复用 App 已验证的网易云取流链路。
 *  3. 不执行 `npx skills add`：那是给支持 skills 的 AI Agent 装技能包，不是 App 功能。
 *
 * 输出按「优先 --output json，失败降级 human 文本」双路解析，避免把 CLI 版本升级
 * 后的字段变化写死成协议。命令清单通过 --help 渐进发现，不枚举全部子命令。
 */
public final class NcmCli {
    private static final String BIN = "ncm-cli";
    private static final Path HISTORY = Core.DATA_DIR.resolve("history.jsonl");
    private static final Path BIN_OVERRIDE = Core.CONFIG_DIR.resolve("ncm-cli.path");

    private NcmCli() {}

    // ── 可执行文件探测 ──────────────────────────────────────────
    private static String bin() {
        try {
            if (Files.exists(BIN_OVERRIDE))
                return new String(Files.readAllBytes(BIN_OVERRIDE), StandardCharsets.UTF_8).trim();
        } catch (IOException ignored) {}
        String[] candidates = {
                BIN,
                "/usr/local/bin/ncm-cli", "/usr/bin/ncm-cli",
                System.getProperty("user.home") + "/.npm-global/bin/ncm-cli",
                System.getProperty("user.home") + "/.local/bin/ncm-cli",
                "/opt/yb/runtimes/node/24/bin/ncm-cli",
        };
        for (String c : candidates) {
            if (c.equals(BIN)) continue;
            if (new File(c).canExecute()) return c;
        }
        // PATH 上的交给 ProcessBuilder 自己解析
        return BIN;
    }

    /** 子进程调用：带超时、合并 stderr、绝不把命令行里的凭证写进日志。 */
    public static final class Result {
        public final int code; public final String out; public final String err; public final boolean timeout;
        Result(int c, String o, String e, boolean t) { code = c; out = o; err = e; timeout = t; }
    }
    public static Result exec(List<String> args, int timeoutMs) {
        List<String> cmd = new ArrayList<>();
        cmd.add(bin());
        cmd.addAll(args);
        Process p = null;
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.environment().put("NO_COLOR", "1");
            pb.environment().put("FORCE_COLOR", "0");
            pb.redirectErrorStream(false);
            p = pb.start();
            final Process fp = p;
            ExecutorService pool = Executors.newFixedThreadPool(2);
            Future<String> fo = pool.submit(() -> readAll(fp.getInputStream()));
            Future<String> fe = pool.submit(() -> readAll(fp.getErrorStream()));
            boolean done = p.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
            if (!done) {
                p.destroyForcibly();
                fo.cancel(true); fe.cancel(true); pool.shutdownNow();
                Log.w("NCM", "命令超时 " + timeoutMs + "ms: " + safeCmd(args));
                return new Result(-1, "", "", true);
            }
            String out, err;
            try { out = fo.get(1, TimeUnit.SECONDS); } catch (Exception e) { out = ""; }
            try { err = fe.get(1, TimeUnit.SECONDS); } catch (Exception e) { err = ""; }
            pool.shutdownNow();
            Log.d("NCM", safeCmd(args) + " → " + p.exitValue() + " out=" + out.length() + "B err=" + err.length() + "B");
            return new Result(p.exitValue(), out, err, false);
        } catch (IOException e) {
            Log.w("NCM", "无法启动 " + safeCmd(args) + ": " + e.getMessage());
            return new Result(-1, "", String.valueOf(e), false);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Result(-1, "", "interrupted", false);
        } finally { if (p != null) p.destroyForcibly(); }
    }
    private static String readAll(InputStream in) {
        try { return new String(in.readAllBytes(), StandardCharsets.UTF_8); } catch (IOException e) { return ""; }
    }
    private static String safeCmd(List<String> args) {
        StringBuilder b = new StringBuilder(BIN);
        for (String a : args) {
            b.append(' ');
            // 凭证类参数值一律脱敏
            b.append(a.replaceAll("(?i)((?:appId|privateKey|apiKey|token|cookie)=)[^\\s]+", "$1***"));
        }
        return b.toString();
    }

    // ── 状态检测 ────────────────────────────────────────────────
    public static Map<String, Object> status() {
        Result v = exec(Arrays.asList("--version"), 8000);
        boolean installed = v.code == 0 && !v.out.isBlank();
        Map<String, Object> out = Core.obj(
                "installed", installed,
                "version", installed ? v.out.trim().replaceAll("\\s+", " ") : "",
                "bin", bin(),
                "nodeRequired", ">=18.0.0");
        if (!installed) {
            out.put("state", "not_installed");
            out.put("message", "未检测到 ncm-cli。请在本机执行：npm install -g @music163/ncm-cli");
            out.put("commands", Arrays.asList(
                    "npm install -g @music163/ncm-cli",
                    "ncm-cli configure   # 开放平台入驻后配置 App ID / Private Key",
                    "ncm-cli login       # 用网易云 App 扫码授权",
                    "npx skills add https://github.com/NetEase/skills   # 给 AI Agent 装技能包，与 App 无关"));
            return out;
        }
        Result h = exec(Arrays.asList("--help"), 8000);
        List<Object> cmds = new ArrayList<>();
        // 渐进式发现：从 --help 里抽出顶层子命令，不把命令表写死
        Matcher m = Pattern.compile("(?m)^\\s{0,4}([a-z][a-z0-9-]{1,20})(?:\\s|,|$)").matcher(h.out);
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        while (m.find() && seen.size() < 24) seen.add(m.group(1));
        for (String s : seen) cmds.add(s);
        out.put("helpCommands", cmds);

        // 一次轻量试调用判断凭证/登录状态；不读取、不回显任何密钥
        Result probe = exec(Arrays.asList("search", "song", "--keyword", "测试", "--output", "json"), 9000);
        String all = (probe.out + " " + probe.err).toLowerCase();
        boolean needConfig = probe.code != 0 || all.contains("appid") || all.contains("privatekey")
                || all.contains("api key") || all.contains("apikey") || all.contains("configure")
                || all.contains("未配置") || all.contains("未登录") || all.contains("unauthorized")
                || probe.out.isBlank();
        out.put("state", needConfig ? "need_config" : "ready");
        out.put("message", needConfig
                ? "CLI 已安装，但试调用未成功：需要开放平台入驻并 ncm-cli configure / ncm-cli login。App 不代管凭证。"
                : "CLI 可用，检索走官方开放平台 API；播放仍由 App 自己的取流链路完成。");
        out.put("probeCode", probe.code);
        out.put("commands", Arrays.asList(
                "npm install -g @music163/ncm-cli",
                "ncm-cli configure   # 开放平台入驻后配置 App ID / Private Key",
                "ncm-cli login       # 用网易云 App 扫码授权",
                "npx skills add https://github.com/NetEase/skills   # 给 AI Agent 装技能包，与 App 无关"));
        return out;
    }

    // ── 检索 ────────────────────────────────────────────────────
    public static List<Object> search(String keyword) {
        // 优先 JSON；任何失败都降级到 human 文本解析
        Result j = exec(Arrays.asList("search", "song", "--keyword", keyword, "--output", "json"), 12000);
        List<Object> parsed = parseJson(j.out);
        if (!parsed.isEmpty()) return parsed;
        Result h = exec(Arrays.asList("search", "song", "--keyword", keyword), 12000);
        List<Object> human = parseHuman(h.out);
        if (!human.isEmpty()) return human;
        if (j.code != 0 || h.code != 0) {
            Log.w("NCM", "检索失败「" + keyword + "」code=" + h.code + " " + firstLine(h.err));
        }
        return new ArrayList<>();
    }

    /** 宽松 JSON 映射：CLI 输出可能带日志前缀，先截出首个 JSON 起始符。 */
    public static List<Object> parseJson(String raw) {
        if (raw == null || raw.isBlank()) return new ArrayList<>();
        int st = -1;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '[' || c == '{') { st = i; break; }
        }
        if (st < 0) return new ArrayList<>();
        Object o;
        try { o = Json.parse(raw.substring(st)); } catch (Exception e) {
            Log.w("NCM", "JSON 输出解析失败，降级 human: " + e.getMessage());
            return new ArrayList<>();
        }
        Object rows = o;
        if (o instanceof Map) {
            for (String k : Arrays.asList("songs", "data", "result", "list", "items", "results")) {
                Object c = Json.at(o, k);
                if (c instanceof List || c instanceof Map) { rows = c; break; }
            }
            if (rows instanceof Map)
                for (String k : Arrays.asList("songs", "list", "items", "data")) {
                    Object c = Json.at(rows, k);
                    if (c instanceof List) { rows = c; break; }
                }
        }
        List<Object> out = new ArrayList<>();
        for (Object r : Json.list(rows)) out.add(fromFields(r));
        return out;
    }

    private static Map<String, Object> fromFields(Object r) {
        String title = first(r, "name", "title", "songName", "song", "musicName");
        Object a = firstRaw(r, "artists", "artist", "singer", "author", "artistsName");
        String artist = flatten(a);
        Object albumObj = firstRaw(r, "albumName", "album.name", "album");
        String album = albumObj instanceof Map ? first(albumObj, "name", "title") : Json.str(albumObj);
        String enc = first(r, "encryptedId", "encryptId", "eid");
        String orig = first(r, "originalId", "songId", "id", "realId");
        long dur = Json.lng(firstRaw(r, "duration", "dt", "durationMs", "length"));
        return Core.obj(
                "id", "ncm_" + (enc.isEmpty() ? Http.md5(title + artist) : enc),
                "rawId", orig.isEmpty() ? (enc.isEmpty() ? "" : enc) : orig,
                "ncmEncryptedId", enc, "ncmOriginalId", orig,
                "title", title.isEmpty() ? "未知曲目" : title,
                "artist", artist.isEmpty() ? "未知艺人" : artist,
                "album", album, "cover", first(r, "picUrl", "cover", "album.picUrl", "albumPic", "coverUrl"),
                "durationMs", dur > 0 && dur < 10000 ? dur * 1000L : dur,
                "source", "ncm");
    }
    private static Object firstRaw(Object o, String... keys) {
        for (String k : keys) {
            Object cur = o;
            boolean ok = true;
            for (String part : k.split("\\.")) {
                if (!(cur instanceof Map)) { ok = false; break; }
                cur = Json.at(cur, part);
            }
            if (ok && cur != null && !String.valueOf(cur).isEmpty()) return cur;
        }
        return null;
    }
    private static String first(Object o, String... keys) { return Json.str(firstRaw(o, keys)); }
    private static String flatten(Object a) {
        if (a == null) return "";
        if (a instanceof List) {
            StringBuilder b = new StringBuilder();
            for (Object x : Json.list(a)) {
                String s = x instanceof Map ? first(x, "name", "artistName", "title") : Json.str(x);
                if (!s.isEmpty()) { if (b.length() > 0) b.append(" / "); b.append(s); }
            }
            return b.toString();
        }
        if (a instanceof Map) return first(a, "name", "artistName", "title");
        return Json.str(a);
    }

    /** human 样例：`1. 江南 - 林俊杰 [专辑: 第二天堂] 4:27`。 */
    private static final Pattern HUMAN = Pattern.compile(
            "^\\s*(\\d+)\\.\\s*(.+?)\\s+-\\s+(.+?)(?:\\s*\\[专辑:\\s*([^\\]]*)\\])?\\s*(?:(\\d{1,3}:\\d{2})\\s*)?$");
    public static List<Object> parseHuman(String raw) {
        List<Object> out = new ArrayList<>();
        if (raw == null) return out;
        for (String line : raw.split("\n")) {
            Matcher m = HUMAN.matcher(line);
            if (!m.find()) continue;
            String title = m.group(2).trim();
            String artist = m.group(3).trim();
            String album = m.group(4) == null ? "" : m.group(4).trim();
            String time = m.group(5);
            long dur = 0;
            if (time != null) {
                String[] p = time.split(":");
                try { dur = (Long.parseLong(p[0]) * 60L + Long.parseLong(p[1])) * 1000L; } catch (Exception ignored) {}
            }
            out.add(Core.obj(
                    "id", "ncm_" + Http.md5(title + artist),
                    "rawId", "", "ncmEncryptedId", "", "ncmOriginalId", "",
                    "title", title, "artist", artist, "album", album, "cover", "",
                    "durationMs", dur, "source", "ncm"));
        }
        return out;
    }

    // ── 歌词（CLI 输出就是 LRC 文本） ─────────────────────────────
    public static String lyric(String songId) {
        if (songId == null || songId.isEmpty()) return "";
        Result r = exec(Arrays.asList("song", "lyric", "--songId", songId), 10000);
        if (r.code != 0 || r.out.isBlank()) { Log.w("NCM", "歌词失败 " + firstLine(r.err)); return ""; }
        return r.out;
    }

    // ── 本机最近播放 → 轻量推荐（借鉴 skills 的「偏好分析 + 多关键词并行」） ──
    /** 明确标注：本地频次启发式，不是模型判断；不读取红心歌单、不上传任何数据。 */
    public static synchronized void record(String title, String artist) {
        if (title == null || title.isBlank()) return;
        try {
            Files.createDirectories(Core.DATA_DIR);
            String line = Json.stringify(Core.obj("t", System.currentTimeMillis(),
                    "title", title, "artist", artist)) + "\n";
            Files.writeString(HISTORY, line, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            // 只留最近 200 条
            List<String> all = Files.readAllLines(HISTORY, StandardCharsets.UTF_8);
            if (all.size() > 200) Files.write(HISTORY, all.subList(all.size() - 200, all.size()), StandardCharsets.UTF_8);
        } catch (IOException e) { Log.w("NCM", "历史写入失败 " + e); }
    }
    private static List<Object> history() {
        try {
            List<String> all = Files.readAllLines(HISTORY, StandardCharsets.UTF_8);
            List<Object> out = new ArrayList<>();
            for (String l : all) { Object o = Json.parse(l); if (o instanceof Map) out.add(o); }
            return out;
        } catch (IOException e) { return new ArrayList<>(); }
    }
    /** 2~4 个关键词并行、去重，对应 skills 里「制定多维度搜索策略」的思路。 */
    public static Map<String, Object> recommend(int rounds) {
        List<Object> hist = history();
        Map<String, Integer> freq = new LinkedHashMap<>();
        for (Object h : hist) {
            String a = Json.atStr(h, "artist");
            if (!a.isEmpty() && !a.equals("未知艺人")) freq.merge(a, 1, Integer::sum);
        }
        boolean coldStart = hist.isEmpty();
        final List<String> words = new ArrayList<>();
        freq.entrySet().stream().sorted((x, y) -> Integer.compare(y.getValue(), x.getValue()))
                .limit(3).forEach(e -> words.add(e.getKey()));
        if (words.isEmpty()) words.addAll(Arrays.asList("华语流行", "轻音乐", "周杰伦"));
        final List<String> keywords = new ArrayList<>(words.subList(0, Math.min(4, Math.max(2, words.size()))));

        ExecutorService pool = Executors.newFixedThreadPool(Math.min(4, keywords.size()));
        List<Future<List<Object>>> fs = new ArrayList<>();
        for (String w : keywords) fs.add(pool.submit(() -> search(w)));
        List<Object> tracks = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Set<String> recent = new HashSet<>();
        for (Object h : hist) recent.add(Json.atStr(h, "title") + "|" + Json.atStr(h, "artist"));
        for (Future<List<Object>> f : fs) {
            try {
                for (Object t : f.get(14, TimeUnit.SECONDS)) {
                    String k = Json.atStr(t, "title") + "|" + Json.atStr(t, "artist");
                    if (seen.add(k) && !recent.contains(k)) tracks.add(t);
                }
            } catch (Exception e) { Log.w("NCM", "推荐关键词超时 " + e); }
        }
        pool.shutdownNow();
        // 轮换：按 rounds 偏移，让「换一批」真的换一批
        int shift = Math.abs(rounds) % Math.max(1, tracks.size());
        Collections.rotate(tracks, shift);
        if (tracks.size() > 30) tracks = new ArrayList<>(tracks.subList(0, 30));
        Log.i("NCM", "本地启发式推荐 " + tracks.size() + " 条，关键词 " + keywords);
        return Core.obj(
                "tracks", tracks,
                "keywords", keywords,
                "reason", coldStart ? "冷启动：暂无播放历史，先用通用关键词试推" : "因为你常听 " + String.join("、", keywords),
                "method", coldStart
                        ? "冷启动兜底关键词 + 多关键词并行检索 + 去重；非模型偏好分析"
                        : "本机最近播放的艺人频次 + 多关键词并行检索 + 去重；非模型偏好分析",
                "coldStart", coldStart);
    }

    private static String firstLine(String s) {
        if (s == null || s.isEmpty()) return "";
        String l = s.split("\n")[0].trim();
        return l.length() > 160 ? l.substring(0, 160) : l;
    }
}
