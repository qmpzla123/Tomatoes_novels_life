package com.tomato.lite.core;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Protocol helpers: device profile, registration body, TTEncrypt, content key and chapter decryption. */
public final class FqProto {
    private FqProto() {}

    static final String PACKAGE = "com.dragon.read";
    static final String VERSION_NAME = "6.1.7.32";
    static final String VERSION_CODE = "61732";
    static final String AID = "1967";
    static final String APP_NAME = "novelapp";
    static final String API_HOST = "api5-normal-sinfonlinea.fqnovel.com";
    static final String REGISTER_HOST = "log5-applog-lq.fqnovel.com";
    static final String REGISTER_PATH = "/service/2/device_register/";
    static final String PATH_SEARCH = "/reading/bookapi/search/tab/v";
    static final String PATH_BOOKMALL = "/reading/bookapi/bookmall/tab/v";
    static final String PATH_DIRECTORY = "/reading/bookapi/directory/all_items/v";
    static final String PATH_CHAPTER = "/reading/reader/full/v";
    static final String PATH_REGISTER_KEY = "/reading/crypt/registerkey";

    static final byte[] REGISTER_KEY = FqCrypto.unhex("ac25c67ddd8f38c1b37a2348828e222e");
    private static final byte[] TT_PREFIX = FqCrypto.unhex("3176c9b6d71579d7e82179c9e7cbde787b54d541bad3b15f2e8fed92293fa25a");
    private static final byte[] TT_CONST = FqCrypto.unhex("4dd4c2e6b83162090e52b3c7a6733ba41cb2462b829ab58a196b39db57177524f49baf7f08e8d68d26a72e37c1a95a2f1f05a51892aef2949732b62a38aadd58");

    public static final class Profile {
            public String cdid, openudid, clientudid, oaid, reqId;
            public String deviceId = "", installId = "", ttreq = "", storeRegion = "", storeRegionSrc = "";
            public String brand = "Xiaomi";
    public String model = "23127PN0CC";
    public String osVersion = "14";
    public String osApi = "34";
    public String build = "UKQ1.230804.001";
    public String resolution = "1200*2670";
    public String dpi = "460";
    public String channel = "xiaomi_1967_64";

        public String userAgent() {
            return PACKAGE + "/" + VERSION_CODE + " (Linux; U; Android " + osVersion + "; zh_CN; " + model
                    + "; Build/" + build + "; Cronet/TTNetVersion:8d40f833 2026-03-03 QuicVersion:21ac1950 2025-11-18)";
        }

        public boolean registered() {
            return deviceId != null && !deviceId.isEmpty() && !deviceId.equals("0")
                    && installId != null && !installId.isEmpty() && !installId.equals("0");
        }
    }

    private static final SecureRandom RND = new SecureRandom();

    public static String uuidV4() {
        byte[] b = new byte[16];
        RND.nextBytes(b);
        b[6] = (byte) ((b[6] & 0x0f) | 0x40);
        b[8] = (byte) ((b[8] & 0x3f) | 0x80);
        String h = FqCrypto.hex(b);
        return h.substring(0, 8) + "-" + h.substring(8, 12) + "-" + h.substring(12, 16) + "-"
                + h.substring(16, 20) + "-" + h.substring(20);
    }

    public static String randHex(int bytes) {
        byte[] b = new byte[bytes];
        RND.nextBytes(b);
        return FqCrypto.hex(b);
    }

    static Profile newProfile() {
        Profile p = new Profile();
        p.cdid = uuidV4();
        p.openudid = randHex(8);
        p.clientudid = uuidV4();
        p.oaid = uuidV4();
        p.reqId = uuidV4();
        return p;
    }

    static List<String[]> deviceQueryPairs(Profile p) {
        List<String[]> l = new ArrayList<>();
        l.add(new String[]{"iid", p.installId});
        l.add(new String[]{"device_id", p.deviceId});
        l.add(new String[]{"ac", "wifi"});
        l.add(new String[]{"channel", p.channel});
        l.add(new String[]{"aid", AID});
        l.add(new String[]{"app_name", APP_NAME});
        l.add(new String[]{"cdid", p.cdid});
        l.add(new String[]{"version_code", VERSION_CODE});
        l.add(new String[]{"version_name", VERSION_NAME});
        l.add(new String[]{"device_platform", "android"});
        l.add(new String[]{"os", "android"});
        l.add(new String[]{"ssmix", "a"});
        l.add(new String[]{"device_type", p.model});
        l.add(new String[]{"device_brand", p.brand});
        l.add(new String[]{"language", "zh"});
        l.add(new String[]{"os_api", p.osApi});
        l.add(new String[]{"os_version", p.osVersion});
        l.add(new String[]{"manifest_version_code", VERSION_CODE});
        l.add(new String[]{"resolution", p.resolution});
        l.add(new String[]{"dpi", p.dpi});
        l.add(new String[]{"update_version_code", VERSION_CODE});
        l.add(new String[]{"host_abi", "arm64-v8a"});
        l.add(new String[]{"dragon_device_type", "phone"});
        l.add(new String[]{"pv_player", VERSION_CODE});
        l.add(new String[]{"compliance_status", "0"});
        l.add(new String[]{"need_personal_recommend", "1"});
        l.add(new String[]{"player_so_load", "1"});
        l.add(new String[]{"is_android_pad_screen", "0"});
        l.add(new String[]{"openudid", p.openudid});
        return l;
    }

    static String jstr(String s) {
        if (s == null) return "null";
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case '"': sb.append("\\\""); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    /** Build the ordered ss_app_log registration plaintext. */
    static byte[] buildRegisterPlaintext(Profile p, long nowMillis) {
        String oaid = "{\"req_id\":" + jstr(p.reqId) + ",\"hw_id_version_code\":\"0\",\"take_ms\":\"6\","
                + "\"is_track_limited\":\"false\",\"query_times\":\"1\",\"id\":" + jstr(p.oaid)
                + ",\"time\":\"" + (nowMillis - 200) + "\"}";
        StringBuilder sb = new StringBuilder();
        sb.append("{\"magic_tag\":\"ss_app_log\",\"header\":{");
        kv(sb, "display_name", jstr("番茄免费小说"), true);
        kv(sb, "update_version_code", "61732", false);
        kv(sb, "manifest_version_code", "61732", false);
        kv(sb, "app_version_minor", jstr(VERSION_NAME), false);
        kv(sb, "aid", "1967", false);
        kv(sb, "channel", jstr(p.channel), false);
        kv(sb, "package", jstr(PACKAGE), false);
        kv(sb, "app_version", jstr(VERSION_NAME), false);
        kv(sb, "version_code", "61732", false);
        kv(sb, "os", jstr("Android"), false);
        kv(sb, "os_version", jstr(p.osVersion), false);
        kv(sb, "os_api", p.osApi, false);
        kv(sb, "device_model", jstr(p.model), false);
        kv(sb, "device_brand", jstr(p.brand), false);
        kv(sb, "device_manufacturer", jstr(p.brand), false);
        kv(sb, "cpu_abi", jstr("arm64-v8a"), false);
        kv(sb, "language", jstr("zh"), false);
        kv(sb, "timezone", "8", false);
        kv(sb, "access", jstr("wifi"), false);
        kv(sb, "region", jstr("CN"), false);
        kv(sb, "tz_name", jstr("Asia/Shanghai"), false);
        kv(sb, "tz_offset", "28800", false);
        kv(sb, "cdid", jstr(p.cdid), false);
        kv(sb, "openudid", jstr(p.openudid), false);
        kv(sb, "clientudid", jstr(p.clientudid), false);
        kv(sb, "ipv6_list", "[]", false);
        kv(sb, "sim_serial_number", "[]", false);
        kv(sb, "oaid", oaid, false);
        kv(sb, "oaid_may_support", "true", false);
        kv(sb, "req_id", jstr(p.reqId), false);
        kv(sb, "device_platform", jstr("android"), false);
        kv(sb, "guest_mode", "0", false);
        kv(sb, "is_system_app", "0", false);
        kv(sb, "sdk_flavor", jstr("china"), false);
        kv(sb, "device_id", jstr("0"), false);
        kv(sb, "install_id", jstr("0"), false);
        sb.append("},\"_gen_time\":").append(nowMillis).append('}');
        return FqCrypto.utf8Bytes(sb.toString());
    }

    private static void kv(StringBuilder sb, String k, String v, boolean first) {
        if (!first) sb.append(',');
        sb.append('"').append(k).append("\":").append(v);
    }

    static byte[] gzip(byte[] data) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            GZIPOutputStream gz = new GZIPOutputStream(bos);
            gz.write(data);
            gz.close();
            return bos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    static byte[] gunzip(byte[] data) {
        try {
            GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(data));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            return out.toByteArray();
        } catch (IOException e) {
            return data;
        }
    }

    static byte[] aesCbc(byte[] data, byte[] key, byte[] iv, int mode, boolean padding) {
        try {
            Cipher c = Cipher.getInstance("AES/CBC/" + (padding ? "PKCS5Padding" : "NoPadding"));
            c.init(mode, new SecretKeySpec(key, "AES"), new IvParameterSpec(iv));
            return c.doFinal(data);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /** TTEncrypt wrapper matching the APP registration body. Input is already gzipped ss_app_log. */
    static byte[] ttEncrypt(byte[] input) {
        byte[] prefixHash = FqCrypto.sha512(TT_PREFIX);
        byte[] keyIv = FqCrypto.sha512(FqCrypto.concat(prefixHash, TT_CONST));
        byte[] digest = FqCrypto.sha512(input);
        byte[] plain = FqCrypto.concat(digest, input);
        int pad = 16 - (plain.length % 16);
        byte[] padded = new byte[plain.length + pad];
        System.arraycopy(plain, 0, padded, 0, plain.length);
        for (int i = plain.length; i < padded.length; i++) padded[i] = (byte) pad;
        byte[] key = java.util.Arrays.copyOfRange(keyIv, 0, 16);
        byte[] iv = java.util.Arrays.copyOfRange(keyIv, 16, 32);
        byte[] enc = aesCbc(padded, key, iv, Cipher.ENCRYPT_MODE, false);
        return FqCrypto.concat(new byte[]{0x74, 0x63, 0x05, 0x10, 0x00, 0x00}, TT_PREFIX, enc);
    }

    static byte[] buildRegisterBody(Profile p, long nowMillis) {
        byte[] plain = buildRegisterPlaintext(p, nowMillis);
        return ttEncrypt(gzip(plain));
    }

    /** Build the encrypted registerkey content: base64( ascii-iv16 || AES-CBC(LE64(deviceId)||LE64(userId)) ). */
    static String buildRegisterKeyContent(String deviceId) {
        long dev;
        try { dev = Long.parseLong(deviceId); } catch (Exception e) { dev = 0; }
        byte[] plain = FqCrypto.concat(FqCrypto.le64(dev), FqCrypto.le64(0));
        String ivStr = uuidV4().substring(0, 16);
        byte[] iv = FqCrypto.utf8Bytes(ivStr);
        byte[] ct = aesCbc(plain, REGISTER_KEY, iv, Cipher.ENCRYPT_MODE, true);
        return FqCrypto.b64(FqCrypto.concat(iv, ct));
    }

    /** Decrypt the registerkey response key: base64(iv16 || AES-CBC(keyBytes)) -> uppercase hex of key. */
    static String decryptRegisteredKey(String keyB64) {
        byte[] raw = FqCrypto.unb64(keyB64);
        if (raw.length <= 16) throw new IllegalArgumentException("registerkey: key too short");
        byte[] iv = java.util.Arrays.copyOfRange(raw, 0, 16);
        byte[] ct = java.util.Arrays.copyOfRange(raw, 16, raw.length);
        byte[] plain = aesCbc(ct, REGISTER_KEY, iv, Cipher.DECRYPT_MODE, true);
        return FqCrypto.hexUpper(plain);
    }

    static byte[] hexKey(String contentKeyHex) {
        return FqCrypto.unhex(contentKeyHex);
    }

    /** Decrypt chapter content (base64 iv16 + AES-CBC(gzip?) markup) into plain XHTML markup. */
    static String decryptChapterContent(String contentB64, String contentKeyHex, int compressStatus) {
        byte[] raw = FqCrypto.unb64(contentB64);
        if (raw.length <= 16) throw new IllegalArgumentException("chapter: content too short");
        byte[] iv = java.util.Arrays.copyOfRange(raw, 0, 16);
        byte[] ct = java.util.Arrays.copyOfRange(raw, 16, raw.length);
        byte[] key = hexKey(contentKeyHex);
        byte[] plain = aesCbc(ct, key, iv, Cipher.DECRYPT_MODE, true);
        if (compressStatus == 1) {
            try { plain = gunzip(plain); } catch (Exception ignored) {}
        }
        return FqCrypto.utf8(plain);
    }

    private static final String[][] NAMED = {
            {"&amp;", "&"}, {"&lt;", "<"}, {"&gt;", ">"}, {"&quot;", "\""}, {"&apos;", "'"},
            {"&nbsp;", " "}, {"&ldquo;", "\u201c"}, {"&rdquo;", "\u201d"}, {"&lsquo;", "\u2018"},
            {"&rsquo;", "\u2019"}, {"&hellip;", "\u2026"}, {"&mdash;", "\u2014"}, {"&ndash;", "\u2013"},
            {"&middot;", "\u00b7"}};

    static String decodeEntities(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '&') {
                int semi = s.indexOf(';', i + 1);
                if (semi > i && semi - i <= 12) {
                    String ent = s.substring(i, semi + 1);
                    String rep = null;
                    for (String[] n : NAMED) if (n[0].equalsIgnoreCase(ent)) { rep = n[1]; break; }
                    if (rep == null && ent.length() > 2 && ent.charAt(1) == '#') {
                        try {
                            int cp = (ent.charAt(2) == 'x' || ent.charAt(2) == 'X')
                                    ? Integer.parseInt(ent.substring(3, ent.length() - 1), 16)
                                    : Integer.parseInt(ent.substring(2, ent.length() - 1));
                            if (cp > 0 && cp <= 0x10FFFF) rep = new String(Character.toChars(cp));
                        } catch (Exception ignored) {}
                    }
                    if (rep != null) {
                        sb.append(rep);
                        i = semi;
                        continue;
                    }
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    static String stripTags(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        boolean in = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '<') in = true;
            else if (c == '>') in = false;
            else if (!in) sb.append(c);
        }
        return sb.toString();
    }

    /** Flatten chapter markup into paragraphs (ported from openfanqie markupToText). */
    static List<String> markupToParagraphs(String markup) {
        List<String> paras = new ArrayList<>();
        if (markup == null) return paras;
        int pos = 0;
        while (true) {
            int p = indexOfIgnoreCase(markup, "<p", pos);
            if (p < 0) break;
            int gt = markup.indexOf('>', p);
            if (gt < 0) break;
            int close = indexOfIgnoreCase(markup, "</p>", gt);
            if (close < 0) break;
            String frag = markup.substring(gt + 1, close);
            String text = decodeEntities(stripTags(frag)).trim();
            if (!text.isEmpty()) paras.add(text);
            pos = close + 4;
        }
        if (paras.isEmpty()) {
            String text = decodeEntities(stripTags(markup)).trim();
            if (!text.isEmpty()) {
                for (String line : text.split("\\r?\\n")) {
                    String t = line.trim();
                    if (!t.isEmpty()) paras.add(t);
                }
            }
        }
        return paras;
    }

    private static int indexOfIgnoreCase(String s, String needle, int from) {
        int max = s.length() - needle.length();
        for (int i = Math.max(0, from); i <= max; i++) {
            if (s.regionMatches(true, i, needle, 0, needle.length())) return i;
        }
        return -1;
    }
}
