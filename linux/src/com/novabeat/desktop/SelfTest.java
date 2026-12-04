package com.novabeat.desktop;

import com.novabeat.desktop.Core.*;
import java.util.*;

/** 纯逻辑自测：不联网，可随包复现。java -jar ... --self-test */
public final class SelfTest {
    private static int pass = 0, fail = 0;

    private static void check(String name, boolean ok, String detail) {
        System.out.println((ok ? "  PASS  " : "  FAIL  ") + name + (detail.isEmpty() ? "" : "  → " + detail));
        if (ok) pass++; else fail++;
    }

    public static int run() {
        System.out.println("NovaBeat Linux 自测 · " + Core.VERSION + "\n");

        // 1. JSON 往返
        String src = "{\"a\":[1,2.5,true,null,\"中\\n文\"],\"b\":{\"c\":\"值\"}}";
        Object o = Json.parse(src);
        check("JSON parse/stringify 往返", Json.atStr(o, "b", "c").equals("值")
                && Json.list(Json.at(o, "a")).size() == 5
                && Json.stringify(Json.parse(Json.stringify(o))).equals(Json.stringify(o)),
                "at(b.c)=" + Json.atStr(o, "b", "c"));
        check("JSON 数组下标", "2.5".equals(String.valueOf(Json.at(o, "a", 1))), "");

        // 2. LRC 清洗：用户实际反馈的例子
        String a = "若花怨蝶 你会怨着谁【RUO HUA YUAN DIE NI HUI YUAN ZHE SHEI】";
        check("清洗全角拉丁音译块", Sources.cleanLine(a).equals("若花怨蝶 你会怨着谁"), Sources.cleanLine(a));
        String b = "【副歌】兰亭序";
        check("保留【副歌】", Sources.cleanLine(b).equals(b), Sources.cleanLine(b));
        String c = "[00:12.34]若花怨蝶<00:13.00>你会怨";
        check("半角时间标签不动", Sources.clean(c).contains("[00:12.34]"), Sources.clean(c));
        String d = "<p begin=\"00:00\">词</p>";
        check("XML/TTML 行原样跳过", Sources.clean(d).equals(d), "");
        check("清洗幂等", Sources.cleanLine(Sources.cleanLine(a)).equals(Sources.cleanLine(a)), "");

        // 3. LRC 解析
        String lrc = "[00:00.00]第一句\n[00:12.34]第二句【LAN TING XU】\n[01:02.00]第三句";
        List<Object> lines = Sources.parseLrc(lrc);
        check("LRC 行解析", lines.size() == 3, lines.size() + " 行");
        check("LRC 时间戳", lines.size() == 3 && Json.lng(Json.at(lines.get(1), "t")) == 12340L,
                lines.size() > 1 ? String.valueOf(Json.at(lines.get(1), "t")) : "");
        check("LRC 正文已清洗", lines.size() > 1 && Json.atStr(lines.get(1), "text").equals("第二句"),
                lines.size() > 1 ? Json.atStr(lines.get(1), "text") : "");

        // 4. weapi 加密
        try {
            Map<String, String> w = Netease.weapi(Core.obj("ids", "[123]", "br", 320000L));
            String params = w.get("params"), sec = w.get("encSecKey");
            check("weapi params 为 Base64 且非空", params != null && params.length() > 40 && params.matches("[A-Za-z0-9+/=]+"), "");
            check("weapi encSecKey 为 256 位 hex", sec != null && sec.length() == 256 && sec.matches("[0-9a-f]+"),
                    sec == null ? "null" : sec.length() + " 字符");
        } catch (Exception e) { check("weapi 加密", false, String.valueOf(e)); }

        // 5. B站候选排序与 BV 识别
        List<String> urls = Arrays.asList(
                "https://xy183x247x185x31xy.mcdn.bilivideo.cn/a.m4s",
                "https://upos-sz-mirrorcos.bilivideo.com/b.m4s",
                "https://xy58x144x144x30xy.edge.mountaintoys.cn/c.m4s");
        List<String> ordered = Bili.prioritize(urls);
        check("upos 主站排到镜像前", ordered.get(0).contains("upos-"), ordered.get(0));
        check("BV 号正则", Bili.BV.matcher("BV1jF411m7jh").find(), "");

        // 5b. ncm-cli 输出双路解析（官方公开样例，不需要真装 CLI）
        String human = "1. 江南 - 林俊杰 [专辑: 第二天堂] 4:27\n"
                + "2. 江南 (Live) - 林俊杰 [专辑: 2006就是俊杰世界巡回演唱会] 4:28\n"
                + "无序号的杂讯行";
        List<Object> hm = NcmCli.parseHuman(human);
        check("ncm human 解析 2 行", hm.size() == 2, hm.size() + " 行");
        check("ncm human 曲名/艺人", hm.size() == 2 && Json.atStr(hm.get(0), "title").equals("江南")
                && Json.atStr(hm.get(0), "artist").equals("林俊杰"), hm.isEmpty() ? "" : Json.stringify(hm.get(0)));
        check("ncm human 专辑与时长", hm.size() == 2 && Json.atStr(hm.get(0), "album").equals("第二天堂")
                && Json.lng(Json.at(hm.get(0), "durationMs")) == 267000L,
                hm.isEmpty() ? "" : String.valueOf(Json.at(hm.get(0), "durationMs")));
        String js = "[{\"name\":\"兰亭序\",\"artists\":[{\"name\":\"周杰伦\"}],"
                + "\"album\":{\"name\":\"魔杰座\"},\"encryptedId\":\"BF1E\",\"originalId\":\"12345\",\"duration\":252}]";
        List<Object> jm = NcmCli.parseJson("提示: 正在检索\n" + js);
        check("ncm JSON 带前缀也能解析", jm.size() == 1, jm.size() + " 行");
        check("ncm JSON 字段映射", jm.size() == 1 && Json.atStr(jm.get(0), "artist").equals("周杰伦")
                && Json.atStr(jm.get(0), "ncmOriginalId").equals("12345")
                && Json.atStr(jm.get(0), "ncmEncryptedId").equals("BF1E"),
                jm.isEmpty() ? "" : Json.stringify(jm.get(0)));
        check("ncm 空输出不炸", NcmCli.parseHuman("").isEmpty() && NcmCli.parseJson("").isEmpty(), "");

        // 6. 工具
        check("md5", Http.md5("abc").equals("900150983cd24fb0d6963f7d28e17f72"), Http.md5("abc"));
        check("b64url 往返", "https://a/b?c=1".equals(Http.unb64url(Http.b64url("https://a/b?c=1"))), "");
        check("stripQuery 脱敏", Http.stripQuery("https://x.cn/a?token=secret").equals("https://x.cn/a"), "");
        check("媒体类型", "audio/flac".equals(StreamProxy.guessType("/a/b.flac")), "");
        check("可信域判定", Http.trustedBili("xy.mcdn.bilivideo.cn") && !Http.trustedBili("evil.example.com"), "");
        check("163 域判定", Http.is163("music.163.com") && !Http.is163("163.com.evil.test"), "");

        System.out.println("\n结果: " + pass + " 通过 / " + fail + " 失败");
        return fail == 0 ? 0 : 1;
    }
}
