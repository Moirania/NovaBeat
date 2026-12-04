package com.novabeat.desktop;

import com.novabeat.desktop.Core.*;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.*;

/**
 * 网易云音源：官方 music.163.com 接口。
 * 加解密逐行移植自 NeriPlayer 的 NeteaseCrypto（GPL-3.0-or-later，见 NOTICE.md），
 * 仅把 org.json 换成本工程的 Json，其余算法与常量一致。
 * 不内置账号、密钥或任何破解方案；VIP / 下架曲目直链为空属正常。
 */
public final class Netease {
    public static final String BASE = "https://music.163.com";
    private static final String BASE62 = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final String PRESET_KEY = "0CoJUm6Qyw8W8jud";
    private static final String IV = "0102030405060708";
    private static final String PUBLIC_KEY_PEM =
            "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDgtQn2JZ34ZC28NWYpAUd98iZ37BUrX/aKzmFb" +
            "t7clFSs6sXqHauqKWqdtLkF2KexO40H1YTX8z2lSgBBOAxLsvaklV8k4cBFK9snQXE9/DDaFt6Rr7iVZ" +
            "MldczhC0JNgTz+SHXT6CBHuX3e9SdB1Ua44oncaTWz7OBGLbCiK45wIDAQAB";
    private static final SecureRandom RND = new SecureRandom();

    private Netease() {}

    private static String randomKey() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 16; i++) b.append(BASE62.charAt(RND.nextInt(BASE62.length())));
        return b.toString();
    }
    private static String aes(String text, String key) throws Exception {
        Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "AES"),
                new IvParameterSpec(IV.getBytes(StandardCharsets.UTF_8)));
        return Base64.getEncoder().encodeToString(c.doFinal(text.getBytes(StandardCharsets.UTF_8)));
    }
    private static String rsaEncrypt(String text) throws Exception {
        byte[] der = Base64.getDecoder().decode(PUBLIC_KEY_PEM);
        RSAPublicKey pub = (RSAPublicKey) KeyFactory.getInstance("RSA")
                .generatePublic(new X509EncodedKeySpec(der));
        BigInteger m = new BigInteger(1, text.getBytes(StandardCharsets.UTF_8));
        BigInteger r = m.modPow(pub.getPublicExponent(), pub.getModulus());
        int size = (pub.getModulus().bitLength() + 7) / 8;
        byte[] raw = r.toByteArray();
        if (raw.length > size) raw = Arrays.copyOfRange(raw, raw.length - size, raw.length);
        else if (raw.length < size) {
            byte[] pad = new byte[size];
            System.arraycopy(raw, 0, pad, size - raw.length, raw.length);
            raw = pad;
        }
        StringBuilder b = new StringBuilder();
        for (byte x : raw) b.append(String.format("%02x", x));
        return b.toString();
    }
    /** 返回 params / encSecKey 两个表单字段。 */
    public static Map<String, String> weapi(Map<String, Object> payload) throws Exception {
        String json = Json.stringify(payload);
        String secret = randomKey();
        String params = aes(aes(json, PRESET_KEY), secret);
        String enc = rsaEncrypt(new StringBuilder(secret).reverse().toString());
        LinkedHashMap<String, String> out = new LinkedHashMap<>();
        out.put("params", params);
        out.put("encSecKey", enc);
        return out;
    }

    public static Map<String, String> headers() {
        LinkedHashMap<String, String> h = new LinkedHashMap<>();
        h.put("Referer", BASE + "/");
        h.put("User-Agent", Core.UA_PC);
        h.put("Accept", "application/json, text/plain, */*");
        String ck = Config.s("neteaseCookie");
        if (!ck.isEmpty()) h.put("Cookie", ck);
        return h;
    }

    public static List<Object> search(String keyword, int limit) {
        try {
            String url = BASE + "/api/search/get/web?s=" + Http.enc(keyword)
                    + "&type=1&limit=" + limit + "&offset=0";
            Http.Res r = Http.get(url, headers(), 8000);
            if (r.code != 200) {
                Log.w("NETEASE", "搜索 HTTP " + r.code + "，网络不可达或接口拒绝");
                return new ArrayList<>();
            }
            Log.d("NETEASE", "search " + keyword + " → " + r.code);
            List<Object> songs = Json.list(Json.at(r.json(), "result", "songs"));
            List<Object> out = new ArrayList<>();
            for (Object s : songs) {
                String artist = "";
                StringBuilder ab = new StringBuilder();
                for (Object a : Json.list(Json.at(s, "artists"))) {
                    if (ab.length() > 0) ab.append(" / ");
                    ab.append(Json.atStr(a, "name"));
                }
                artist = ab.toString();
                Object album = Json.at(s, "album");
                if (album == null) album = Json.at(s, "al");
                String cover = "";
                for (Object c : Arrays.asList(Json.atStr(album, "picUrl"), Json.atStr(album, "img1v1Url"), Json.atStr(s, "picUrl"))) {
                    String v = String.valueOf(c);
                    if (v.startsWith("//")) { cover = "https:" + v; break; }
                    if (v.startsWith("http")) { cover = v.replaceFirst("^http:", "https:"); break; }
                }
                long id = Json.lng(Json.at(s, "id"));
                if (id == 0) continue;
                out.add(Core.obj(
                        "id", "netease_" + id,
                        "rawId", String.valueOf(id),
                        "title", Json.atStr(s, "name"),
                        "artist", artist.isEmpty() ? "未知艺人" : artist,
                        "album", Json.atStr(album, "name"),
                        "cover", cover,
                        "durationMs", Json.lng(Json.at(s, "duration")),
                        "source", "netease"));
            }
            return out;
        } catch (Exception e) {
            Log.w("NETEASE", "search 失败 " + e);
            return new ArrayList<>();
        }
    }

    /** 双通道并行取首个有效直链：/api/song/url 与 /weapi/song/enhance/player/url。 */
    public static List<String> resolveUrls(String rawId) {
        List<String> a = urlsVia(BASE + "/api/song/url?id=" + rawId + "&br=320000", null);
        List<String> b = new ArrayList<>();
        try {
            Map<String, String> enc = weapi(Core.obj("ids", "[" + rawId + "]", "br", 320000L));
            String form = "params=" + Http.enc(enc.get("params")) + "&encSecKey=" + Http.enc(enc.get("encSecKey"));
            b = urlsVia(BASE + "/weapi/song/enhance/player/url?csrf_token=", form);
        } catch (Exception e) { Log.w("NETEASE", "weapi 加密失败 " + e); }
        LinkedHashSet<String> all = new LinkedHashSet<>(a);
        all.addAll(b);
        return new ArrayList<>(all);
    }

    private static List<String> urlsVia(String url, String form) {
        try {
            Http.Res r = form == null ? Http.get(url, headers(), 6000)
                    : Http.postForm(url, headers(), form, 6000);
            if (r.code != 200) return new ArrayList<>();
            LinkedHashSet<String> out = new LinkedHashSet<>();
            for (Object d : Json.list(Json.at(r.json(), "data"))) {
                String u = Json.atStr(d, "url");
                if (u.startsWith("http")) out.add(u.replaceFirst("^http:", "https:"));
            }
            return new ArrayList<>(out);
        } catch (Exception e) {
            Log.w("NETEASE", "取流失败 " + Http.stripQuery(url) + " " + e);
            return new ArrayList<>();
        }
    }

    public static String lyric(String rawId) {
        try {
            Http.Res r = Http.get(BASE + "/api/song/lyric?id=" + rawId + "&lv=1&kv=1&tv=-1", headers(), 8000);
            return Json.atStr(r.json(), "lrc", "lyric");
        } catch (Exception e) {
            Log.w("NETEASE", "歌词失败 " + e);
            return "";
        }
    }
}
