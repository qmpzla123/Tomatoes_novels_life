package com.tomato.lite.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 书旗小说（shuqireader.com）接口客户端。
 *
 * 协议来自开源项目 ch6vip/novel-sound（前端）与 GodBook/fanqie-pure-reader
 * 的 rust/src/upstream/shuqi、rust/src/endpoints/shuqi（书旗搜索/详情/目录/正文）。
 *
 * 书籍编号加 {@link #ID_PREFIX} 前缀，与番茄 / 菠萝包 / QQ阅读书库分开存放。
 */
public final class SqClient implements BookApi {
    public static final String SOURCE = "shuqi";
    public static final String ID_PREFIX = "sq_";
    public static final String HOST = "https://ocean.shuqireader.com";
    private static final String UA = "okhttp/3.12.13";
    private static final String SKEY = "467694bd8912441cae8498b3c7e4282c";
    private static final String SQ_SV = "1.0";
    private static final String APP_USER_ID = "8158804976";
    private static final String CI_UID = "8000000";
    private static final String PATH_SEARCH = "/sqan/render/render/search/native_v3";
    private static final String PATH_TITLEPAGE = "/sqan/sqapi/bff/api/v1/reader/titlepage";
    private static final String PATH_CHAPTERINFO = "/sqan/sqapi/bff/api/v1/reader/chapterinfo";
    private static final String BROWSER_UA = "okhttp/3.12.13";

    private static final String KS_B64 = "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";

    private static final String[][] PUB = {
            {"soft_id", "1"}, {"user_id", APP_USER_ID}, {"userId", APP_USER_ID},
            {"ver", "261013"}, {"subVer", "sqrelease"}, {"appVer", "12.7.0.268"},
            {"theme", "day"}, {"platform", "an"}, {"placeid", "1069"}, {"sdk", "32"},
            {"cpu", "x86_64"}, {"pkg_cpu", "arm64-v8a"}, {"wh", "900x1600"}, {"msv", "3"},
            {"vc", "5d73"}, {"mod", "BVL-AN16"}, {"manufacturer", "HONOR"}, {"brand", "HONOR"},
            {"net_type", "wifi"}, {"net_type_str", "wifi"}, {"first_placeid", "src1069"},
            {"aak", "a3a840"}, {"utype", "pre_vip"}, {"net", "4"}, {"net_env", "4"},
            {"permissionType", "0"}, {"personalized", "1"}, {"contentRecom", "1"},
            {"scene_code", ""}, {"rom", "12"}, {"sqUniqDeviceId", ""}, {"utdid", ""},
            {"sn", ""}, {"umidtoken", ""}, {"otdd", ""}
    };
    private static final String[] PUB_ORDER = {
            "soft_id", "user_id", "userId", "ver", "subVer", "appVer", "theme", "platform",
            "placeid", "sdk", "cpu", "pkg_cpu", "wh", "msv", "enc", "vc", "mod", "manufacturer",
            "brand", "net_type", "net_type_str", "first_placeid", "aak", "utype", "net", "net_env",
            "permissionType", "personalized", "contentRecom", "scene_code", "rom",
            "sqUniqDeviceId", "utdid", "sn", "umidtoken", "otdd"
    };
    private static final String[] NO_SIGN = {
            "sign", "key", "_public", "_reqid", "_beta", "_", "X", "XNEBULAXMLHTTPREQUEST", "callbackUrl"
    };
    private static final String[] DEV_KEYS = {"sqUniqDeviceId", "utdid", "sn", "umidtoken", "otdd"};

    public static final class SqException extends Exception {
        public SqException(String message) { super(message); }
    }

    /** 设备身份 5 字段（一次性随机，进程内共用）。 */
    static final class Dev {
        final String[] values;
        Dev(String[] v) { this.values = v; }
        static Dev random() {
            return new Dev(new String[]{alnum(22), alnum(28), hex(8), hex(20), alnum(22)});
        }
    }

    private static volatile Dev dev;

    private static Dev device() {
        Dev d = dev;
        if (d == null) {
            synchronized (SqClient.class) {
                if (dev == null) dev = Dev.random();
                d = dev;
            }
        }
        return d;
    }

    private static final String ALNUM = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final String HEX = "0123456789abcdef";

    private static String alnum(int n) {
        java.util.Random r = new java.util.Random();
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) sb.append(ALNUM.charAt(r.nextInt(ALNUM.length())));
        return sb.toString();
    }

    private static String hex(int bytes) {
        java.util.Random r = new java.util.Random();
        StringBuilder sb = new StringBuilder(bytes * 2);
        for (int i = 0; i < bytes * 2; i++) sb.append(HEX.charAt(r.nextInt(16)));
        return sb.toString();
    }

    private static volatile byte[] keystream;

    private static byte[] keystream() {
        byte[] ks = keystream;
        if (ks == null) {
            synchronized (SqClient.class) {
                if (keystream == null) keystream = FqCrypto.unb64(KS_B64);
                ks = keystream;
            }
        }
        return ks;
    }

    private int minIntervalMs = 120;
    private long lastRequestAt;
    private final Object lock = new Object();

    public SqClient() {}

    public static boolean isSqBookId(String id) {
        return id != null && id.trim().startsWith(ID_PREFIX);
    }

    public static String rawBookId(String id) {
        if (id == null) return "";
        String s = id.trim();
        if (s.startsWith(ID_PREFIX)) s = s.substring(ID_PREFIX.length());
        return s;
    }

    public static String publicBookId(Object id) {
        String s = J.str(id).trim();
        if (s.isEmpty()) return "";
        return s.startsWith(ID_PREFIX) ? s : ID_PREFIX + s;
    }

    // ---------- 协议：编码、签名、请求体 ----------

    /** JS encodeURIComponent 等价实现（保留 A-Za-z0-9 - _ . ! ~ * ' ( )）。 */
    static String uriEncode(String s) {
        if (s == null) return "";
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        StringBuilder sb = new StringBuilder(b.length + 8);
        for (int i = 0; i < b.length; i++) {
            int c = b[i] & 0xFF;
            boolean keep = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '_' || c == '.' || c == '!' || c == '~' || c == '*' || c == '\'' || c == '(' || c == ')';
            if (keep) {
                sb.append((char) c);
            } else {
                sb.append('%').append(Character.toUpperCase(Character.forDigit((c >> 4) & 15, 16)))
                        .append(Character.toUpperCase(Character.forDigit(c & 15, 16)));
            }
        }
        return sb.toString();
    }

    private static String publicEnc(String s) {
        return uriEncode(s).replace("+", "%20").replace("*", "%2A").replace("%7E", "~");
    }

    /** 明文签名：剔除黑名单 → 补 sqSv → 按键名升序拼 k=enc(v)& → 末尾 skey=盐 → md5 小写。 */
    static String sign(List<String[]> pairs, String skey) {
        List<String[]> items = new ArrayList<String[]>();
        boolean hasSqSv = false;
        for (String[] p : pairs) {
            boolean skip = false;
            for (String n : NO_SIGN) if (n.equals(p[0])) { skip = true; break; }
            if (skip) continue;
            if ("sqSv".equals(p[0])) hasSqSv = true;
            items.add(new String[]{p[0], p[1]});
        }
        if (!hasSqSv) items.add(new String[]{"sqSv", SQ_SV});
        Collections.sort(items, new java.util.Comparator<String[]>() {
            public int compare(String[] a, String[] b) { return a[0].compareTo(b[0]); }
        });
        StringBuilder raw = new StringBuilder();
        for (String[] p : items) raw.append(p[0]).append('=').append(uriEncode(p[1])).append('&');
        raw.append("skey=").append(skey);
        return FqCrypto.hex(FqCrypto.md5(raw.toString().getBytes(StandardCharsets.UTF_8)));
    }

    /** enc 参数：时间戳按下标 [1][3][5][8][6] 取 5 位作 key，key*uid 取末 5 位再拼 13 位时间戳。 */
    static String enc18(String uid, String ts) {
        String t = ts == null ? "" : ts;
        while (t.length() < 13) t = "2" + t;
        if (t.length() > 13) t = t.substring(0, 13);
        long uidN = 0;
        try { uidN = Long.parseLong(uid); } catch (Exception e) { uidN = 0; }
        if (uidN == 0) uidN = 24697;
        int[] idx = {1, 3, 5, 8, 6};
        StringBuilder keyS = new StringBuilder();
        for (int i : idx) keyS.append(i < t.length() ? t.charAt(i) : '0');
        long key = 0;
        try { key = Long.parseLong(keyS.toString()); } catch (Exception e) { key = 0; }
        long product = key == 0 ? 12347L * uidN : key * uidN;
        String p = Long.toString(product);
        String tail = p.length() <= 5 ? p : p.substring(p.length() - 5);
        return tail + t;
    }

    private static String xorB64(byte[] plain) throws SqException {
        byte[] ks = keystream();
        if (ks == null || ks.length == 0) throw new SqException("书旗 keystream 解码失败");
        if (plain.length > ks.length) throw new SqException("书旗请求过长（" + plain.length + " > " + ks.length + "）");
        byte[] out = new byte[plain.length];
        for (int i = 0; i < plain.length; i++) out[i] = (byte) (plain[i] ^ ks[i]);
        return FqCrypto.b64(out);
    }

    /** x-sq-public 明文：公参 + 设备身份 + 覆盖字段，按 PUB_ORDER 拼 k=enc(v)&（platform=2）。 */
    static String publicStr(String uid, String enc, Dev dev) {
        Map<String, String> m = new LinkedHashMap<String, String>();
        for (String[] p : PUB) m.put(p[0], p[1]);
        for (int i = 0; i < DEV_KEYS.length; i++) m.put(DEV_KEYS[i], dev.values[i]);
        m.put("user_id", uid);
        m.put("userId", uid);
        m.put("platform", "2");
        m.put("enc", enc);
        StringBuilder sb = new StringBuilder();
        for (String k : PUB_ORDER) {
            String v = m.containsKey(k) ? m.get(k) : "";
            sb.append(k).append('=').append(publicEnc(v)).append('&');
        }
        return sb.toString();
    }

    static final class AppReq {
        String body;
        final Map<String, String> headers = new LinkedHashMap<String, String>();
    }

    static AppReq appBody(List<String[]> biz, String uid, String ts, Dev dev) throws SqException {
        String enc = enc18(uid, ts);
        Map<String, String> m = new LinkedHashMap<String, String>();
        for (String[] p : PUB) m.put(p[0], p[1]);
        for (int i = 0; i < DEV_KEYS.length; i++) m.put(DEV_KEYS[i], dev.values[i]);
        m.put("user_id", uid);
        m.put("userId", uid);
        m.put("platform", "an");
        m.put("enc", enc);
        m.put("timestamp", ts);
        for (String[] p : biz) m.put(p[0], p[1]);
        m.put("isTeenMode", "0");
        m.put("sqSv", SQ_SV);
        List<String[]> pairs = new ArrayList<String[]>();
        for (Map.Entry<String, String> e : m.entrySet()) pairs.add(new String[]{e.getKey(), e.getValue()});
        String sig = sign(pairs, SKEY);
        m.put("sign", sig);
        m.put("key", "sq_app_gateway");
        // 与参考实现一致：JSON 键按字典序输出
        TreeMap<String, String> sorted = new TreeMap<String, String>(m);
        StringBuilder json = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, String> e : sorted.entrySet()) {
            if (!first) json.append(',');
            first = false;
            json.append(J.quote(e.getKey())).append(':').append(J.quote(e.getValue()));
        }
        json.append('}');
        String cipher = xorB64(json.toString().getBytes(StandardCharsets.UTF_8));
        String pub = publicStr(uid, enc, dev);
        String pubCipher = xorB64(pub.getBytes(StandardCharsets.UTF_8));
        AppReq req = new AppReq();
        req.body = "data=" + uriEncode(cipher);
        req.headers.put("Content-Type", "application/x-www-form-urlencoded");
        req.headers.put("User-Agent", UA);
        req.headers.put("x-sq-req-platform", "an");
        req.headers.put("x-sq-s-key", "23011413");
        req.headers.put("x-sq-sv", "3.0");
        req.headers.put("x-sq-public", pubCipher);
        req.headers.put("x-sq-req-encrypt", "sdk");
        req.headers.put("x-sq-req-encrypt-param", "x-sq-public");
        req.headers.put("x-sq-api-encrypt", "1");
        return req;
    }

    // ---------- HTTP ----------

    private void pace() {
        long wait;
        synchronized (lock) {
            long now = System.currentTimeMillis();
            wait = minIntervalMs - (now - lastRequestAt);
        }
        if (wait > 0) sleep(wait);
        synchronized (lock) { lastRequestAt = System.currentTimeMillis(); }
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    public void slowDown() { minIntervalMs = Math.min(2000, Math.max(120, (int) (minIntervalMs * 1.6))); }
    public void speedUp() { minIntervalMs = Math.max(100, (int) (minIntervalMs * 0.9)); }

    private Map<String, Object> postEnc(String path, List<String[]> biz, String uid) throws SqException {
        pace();
        AppReq req = appBody(biz, uid, Long.toString(System.currentTimeMillis()), device());
        FqHttp.Resp r;
        try {
            r = FqHttp.request("POST", HOST + path, req.headers, req.body.getBytes(StandardCharsets.UTF_8), 20000);
        } catch (IOException e) {
            throw new SqException("网络错误: " + e.getMessage());
        }
        Map<String, Object> root;
        try {
            root = J.obj(J.parse(r.text()));
        } catch (Exception e) {
            throw new SqException("书旗返回不是 JSON（HTTP " + r.code + "）");
        }
        Object st = root.get("status");
        long httpCode = -1;
        if (st instanceof Number) httpCode = ((Number) st).longValue();
        else if (st != null) {
            try { httpCode = Long.parseLong(J.str(st)); } catch (Exception e) { httpCode = -1; }
        }
        if (httpCode != 200 && httpCode != -1) {
            String msg = J.str(root.get("message"));
            throw new SqException("书旗接口错误：HTTP " + httpCode + (msg.isEmpty() ? "" : " · " + msg));
        }
        if (r.code != 200) throw new SqException("书旗接口 HTTP " + r.code);
        return root;
    }

    private static String getText(String url, String ua, int timeoutMs) throws IOException {
        Map<String, String> h = new LinkedHashMap<String, String>();
        h.put("User-Agent", ua);
        FqHttp.Resp r = FqHttp.request("GET", url, h, null, timeoutMs);
        if (r.code != 200) throw new IOException("HTTP " + r.code);
        return r.text();
    }

    // ---------- 工具 ----------

    private static String first(String a, String def) {
        return a == null || a.trim().isEmpty() ? def : a.trim();
    }

    private static String textOf(Map<String, Object> m, String... keys) {
        for (String k : keys) {
            Object v = m.get(k);
            if (v == null) continue;
            String s = J.str(v).trim();
            if (!s.isEmpty()) return s;
        }
        return "";
    }

    private static long numOf(Map<String, Object> m, String... keys) {
        for (String k : keys) {
            Object v = m.get(k);
            if (v == null) continue;
            if (v instanceof Number) return ((Number) v).longValue();
            try { return Long.parseLong(J.str(v).trim()); } catch (Exception e) { }
        }
        return 0;
    }

    private static String stripTags(String s) {
        if (s == null) return "";
        String t = s.replaceAll("<[^>]+>", "");
        t = t.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">");
        return t;
    }

    private static String plain(String s) {
        return stripTags(s).replaceAll("\\s+", " ").trim();
    }

    private static String tagStr(Map<String, Object> m) {
        Object t = m.get("tagList");
        if (t == null) t = m.get("tags");
        if (t == null) t = m.get("tag");
        StringBuilder sb = new StringBuilder();
        if (t instanceof List) {
            for (Object o : (List<?>) t) {
                String v;
                if (o instanceof String) v = plain((String) o);
                else if (o instanceof Map) v = plain(textOf(J.obj(o), "tagName", "name"));
                else v = "";
                if (!v.isEmpty()) {
                    if (sb.length() > 0) sb.append(',');
                    sb.append(v);
                }
            }
        }
        return sb.toString();
    }

    private static String statusOf(Map<String, Object> m) {
        String raw = textOf(m, "serialState", "state", "bookStatus");
        if (raw.isEmpty()) return "";
        return "2".equals(raw) ? "完结" : "连载";
    }

    private static boolean finishedOf(Map<String, Object> m) {
        String raw = textOf(m, "serialState", "state", "bookStatus");
        return "2".equals(raw);
    }

    private static List<Object> listOf(Object o) {
        return J.arr(o);
    }

    private static Map<String, Object> objOf(Object o) {
        return J.obj(o);
    }

    private Models.Book fromTitlepage(Map<String, Object> b, String fallbackId) {
        Models.Book out = new Models.Book();
        out.bookId = publicBookId(textOf(b, "bookId").isEmpty() ? fallbackId : textOf(b, "bookId"));
        out.source = SOURCE;
        out.title = first(plain(textOf(b, "bookName", "title")), "未命名作品");
        out.author = first(plain(textOf(b, "authorName", "author")), "未知作者");
        out.abstractText = plain(textOf(b, "desc", "briefIntro", "intro", "recIntro"));
        String cat = plain(textOf(b, "className", "categoryName", "secCateName"));
        String tags = tagStr(b);
        if (cat.isEmpty()) cat = tags;
        else if (!tags.isEmpty()) cat = cat + " · " + tags;
        out.category = cat;
        out.coverUrl = textOf(b, "imgUrl", "coverUrl", "cover");
        out.wordCount = numOf(b, "wordCount");
        out.finished = finishedOf(b);
        String lc = plain(textOf(b, "latestChapterName", "finalChapterName"));
        if (lc.isEmpty()) {
            Object o = b.get("lastChapter");
            if (o == null) o = b.get("latestChapter");
            if (o == null) o = b.get("firstChapter");
            if (o instanceof Map) lc = plain(textOf(J.obj(o), "chapterName", "title", "name"));
        }
        out.lastChapterTitle = lc;
        return out;
    }

    // ---------- BookApi ----------

    @Override
    public Models.SearchResult search(String keyword, int offset, int count) throws Exception {
        String key = keyword == null ? "" : keyword.trim();
        Models.SearchResult out = new Models.SearchResult();
        if (key.isEmpty()) return out;
        List<String[]> biz = new ArrayList<String[]>();
        biz.add(new String[]{"page", "searchResultV3"});
        biz.add(new String[]{"query", key});
        biz.add(new String[]{"timestamp", Long.toString(System.currentTimeMillis())});
        Map<String, Object> root = postEnc(PATH_SEARCH, biz, APP_USER_ID);
        Object data = root.get("data");
        List<Object> found = new ArrayList<Object>();
        walkBooks(data, 0, found);
        Map<String, Models.Book> uniq = new LinkedHashMap<String, Models.Book>();
        for (Object o : found) {
            Map<String, Object> m = J.obj(o);
            String bid = textOf(m, "bookId", "id", "bid");
            if (bid.isEmpty()) continue;
            Models.Book b = searchItem(m, bid);
            String dedup = b.title + "|" + b.author;
            if (uniq.containsKey(dedup)) continue;
            uniq.put(dedup, b);
        }
        out.books.addAll(uniq.values());
        out.total = out.books.size();
        return out;
    }

    private void walkBooks(Object v, int depth, List<Object> out) {
        if (depth > 8 || v == null) return;
        if (v instanceof List) {
            for (Object o : (List<?>) v) walkBooks(o, depth + 1, out);
            return;
        }
        if (!(v instanceof Map)) return;
        Map<String, Object> m = J.obj(v);
        String bid = textOf(m, "bookId", "id", "bid");
        String name = textOf(m, "bookName", "title");
        boolean bookish = m.containsKey("desc") || m.containsKey("tags") || m.containsKey("tagList")
                || !textOf(m, "authorName", "author", "imgUrl", "cover", "coverUrl", "wordCount", "briefIntro").isEmpty();
        if (!bid.isEmpty() && !name.isEmpty() && bookish) {
            out.add(m);
            return;
        }
        for (Object o : m.values()) walkBooks(o, depth + 1, out);
    }

    private Models.Book searchItem(Map<String, Object> m, String bid) {
        Models.Book b = new Models.Book();
        b.bookId = publicBookId(bid);
        b.source = SOURCE;
        b.title = first(plain(textOf(m, "bookName", "title")), "未命名作品");
        b.author = first(plain(textOf(m, "authorName", "author")), "未知作者");
        b.coverUrl = textOf(m, "imgUrl", "cover", "coverUrl");
        b.abstractText = plain(textOf(m, "briefIntro", "intro", "desc", "recommendReason"));
        b.wordCount = numOf(m, "wordCount", "words");
        b.finished = finishedOf(m);
        String cat = plain(textOf(m, "categoryName", "category", "first_category_name"));
        String tags = tagStr(m);
        if (cat.isEmpty()) cat = tags;
        else if (!tags.isEmpty()) cat = cat + " · " + tags;
        b.category = cat;
        String lc = plain(textOf(m, "latestChapterName", "lastChapter"));
        if (lc.isEmpty()) {
            Object l = m.get("latest_chapter");
            if (l instanceof Map) lc = plain(textOf(J.obj(l), "cname", "chapterName"));
        }
        b.lastChapterTitle = lc;
        return b;
    }

    @Override
    public Models.Catalog catalog(String bookId) throws Exception {
        String bid = rawBookId(bookId);
        if (bid.isEmpty()) throw new SqException("书旗书号为空");
        List<String[]> biz = new ArrayList<String[]>();
        biz.add(new String[]{"bookId", bid});
        Map<String, Object> root = postEnc(PATH_TITLEPAGE, biz, APP_USER_ID);
        Map<String, Object> data = J.obj(root.get("data"));
        Map<String, Object> info = J.obj(data.get("bookInfo"));
        if (info.isEmpty()) throw new SqException("书旗未返回书籍信息（可能已下架）");
        Models.Catalog c = new Models.Catalog();
        c.book = fromTitlepage(info, bid);

        boolean gotToc = false;
        try {
            String html = getText("https://www.shuqi.com/chapter?bid=" + bid, BROWSER_UA, 20000);
            if (html.contains("cid=")) {
                Pattern p = Pattern.compile("href=\"[^\"]*?reader\\?bid=(\\d+)&(?:amp;)?cid=(\\d+)\"[^>]*>(.*?)</a>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
                Matcher mm = p.matcher(html);
                java.util.Set<String> seen = new java.util.HashSet<String>();
                int idx = 0;
                while (mm.find()) {
                    String cid = mm.group(2);
                    if (!seen.add(cid)) continue;
                    String inner = mm.group(3);
                    // 书旗接口对带 VIP 标记的章节同样返回全文（已实测），这里不按 VIP 跳过
                    boolean vip = false;
                    String t = inner.replaceAll("(?is)<i[^>]*>.*?</i>", " ");
                    t = stripTags(t).replaceAll("\\s+", " ").trim();
                    t = t.replaceAll("^\\d+[.、]\\s*", "").trim();
                    if (t.isEmpty()) continue;
                    Models.Chapter ch = new Models.Chapter();
                    ch.itemId = cid;
                    ch.title = t;
                    ch.index = idx++;
                    ch.vip = vip;
                    c.chapters.add(ch);
                    if (c.chapters.size() > 20000) throw new SqException("书旗目录超过 20000 章上限");
                }
                gotToc = c.chapters.size() > 0;
            }
        } catch (Exception e) {
            Dbg.log("shuqi h5 toc fail " + e.getMessage());
        }
        if (!gotToc) {
            // 回退：chapterinfo 取首章 id + 总章数递推
            List<String[]> probe = new ArrayList<String[]>();
            probe.add(new String[]{"bookId", bid});
            Map<String, Object> pr = postEnc(PATH_CHAPTERINFO, probe, CI_UID);
            Map<String, Object> ch = J.obj(J.obj(pr.get("data")).get("chapter"));
            long base = numOf(ch, "chapterId");
            long total = numOf(info, "chapterTotalNum");
            if (base == 0) throw new SqException("书旗目录取不到首章");
            if (total <= 0) throw new SqException("书旗目录缺少总章数");
            if (total > 20000) throw new SqException("书旗目录超过 20000 章上限");
            String firstName = plain(textOf(ch, "name"));
            for (int i = 0; i < total; i++) {
                Models.Chapter cc = new Models.Chapter();
                cc.itemId = Long.toString(base + i);
                cc.title = i == 0 ? (firstName.isEmpty() ? "第1章" : firstName) : ("第" + (i + 1) + "章");
                cc.index = i;
                c.chapters.add(cc);
            }
        }
        if (!c.chapters.isEmpty()) c.book.lastChapterTitle = c.chapters.get(c.chapters.size() - 1).title;
        return c;
    }

    @Override
    public FqClient.ChapterResult chapter(String bookId, String itemId) throws Exception {
        String bid = rawBookId(bookId);
        String cid = itemId == null ? "" : itemId.trim();
        if (bid.isEmpty() || cid.isEmpty()) throw new SqException("书旗书号或章节号为空");
        String text = null;
        int path = 0;
        // ① 免签 CDN：2 host × 2 flag（只走 https，Android 9+ 默认禁明文）
        String[] hosts = {"https://c1.shuqireader.com", "https://c2.shuqireader.com"};
        String[] flags = {"3111111111", "2111111111"};
        String lastErr = "未取得正文";
        // 偶发空响应：整条链再试一轮
        for (int round = 0; round < 2 && text == null; round++) {
            if (round > 0) sleep(400);
            for (String host : hosts) {
                for (String flag : flags) {
                    String url = host + "/httpserver/filecache/get_book_content_" + bid + "_" + cid + "_" + flag + "_0_0.html";
                    try {
                        String body = getText(url, UA, 7000);
                        String t = parseCdn(body);
                        if (t != null && !t.trim().isEmpty()) { text = t; path = 1; break; }
                        lastErr = "CDN 返回空内容";
                    } catch (Exception e) {
                        lastErr = "CDN " + e.getMessage();
                    }
                }
                if (text != null) break;
            }
            // ② chapterinfo 兜底：ROT13 → base64 → HTML
            if (text == null) {
                try {
                    List<String[]> biz = new ArrayList<String[]>();
                    biz.add(new String[]{"bookId", bid});
                    biz.add(new String[]{"chapterId", cid});
                    Map<String, Object> root = postEnc(PATH_CHAPTERINFO, biz, CI_UID);
                    Map<String, Object> ch = J.obj(J.obj(root.get("data")).get("chapter"));
                    String enc = textOf(ch, "content");
                    if (!enc.isEmpty()) {
                        String d = decodeContent(enc);
                        if (d != null && !d.trim().isEmpty()) { text = d; path = 2; }
                        else lastErr = "chapterinfo 解密后为空";
                    } else {
                        lastErr = "chapterinfo 未返回正文（可能需登录或已下架）";
                    }
                } catch (Exception e) {
                    lastErr = "chapterinfo " + e.getMessage();
                }
            }
        }
        if (text == null || text.trim().isEmpty()) throw new SqException("书旗章节正文获取失败：" + lastErr);
        text = cleanup(text);
        FqClient.ChapterResult r = new FqClient.ChapterResult();
        r.itemId = cid;
        r.title = "";
        r.cryptStatus = path == 1 ? 0 : 2;
        String[] lines = text.split("\\n", -1);
        StringBuilder sb = new StringBuilder();
        for (String ln : lines) {
            String p = ln.trim();
            if (p.isEmpty()) continue;
            r.paragraphs.add(p);
            if (sb.length() > 0) sb.append('\n');
            sb.append(p);
        }
        if (r.paragraphs.isEmpty()) throw new SqException("书旗章节正文为空");
        r.text = sb.toString();
        return r;
    }

    /** 免签 CDN JSONP：[{...content...}] 的 content 转纯文本。 */
    private static String parseCdn(String body) {
        if (body == null) return null;
        String inner = body;
        int i = body.indexOf('(');
        if (i > 0) {
            inner = body.substring(i + 1);
            int j = inner.lastIndexOf(')');
            if (j > 0) inner = inner.substring(0, j);
        }
        Object parsed;
        try { parsed = J.parse(inner.trim()); } catch (Exception e) { return null; }
        Object first = null;
        if (parsed instanceof List) {
            List<Object> arr = J.arr(parsed);
            if (!arr.isEmpty()) first = arr.get(0);
        }
        if (!(first instanceof Map)) return null;
        String content = J.str(J.obj(first).get("content"));
        if (content.isEmpty()) return null;
        String t = content.replaceAll("(?i)<br\\s*/?>", "\n");
        t = stripTags(t);
        return t;
    }

    /** chapterinfo 正文：ROT13 → 去空白 → base64 → utf8 → <br> 换行 → 去标签。 */
    static String decodeContent(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 'a' && c <= 'z') c = (char) (((c - 'a' + 13) % 26) + 'a');
            else if (c >= 'A' && c <= 'Z') c = (char) (((c - 'A' + 13) % 26) + 'A');
            sb.append(c);
        }
        String rotated = sb.toString();
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < rotated.length(); i++) {
            char c = rotated.charAt(i);
            if (!Character.isWhitespace(c)) clean.append(c);
        }
        byte[] bytes = FqCrypto.unb64(clean.toString());
        String text;
        if (bytes != null && bytes.length > 0) {
            try { text = new String(bytes, StandardCharsets.UTF_8); }
            catch (Exception e) { text = rotated; }
        } else {
            text = rotated;
        }
        text = text.replaceAll("(?i)<br\\s*/?>", "\n");
        return stripTags(text);
    }

    private static String cleanup(String s) {
        String t = s.replace("\u00a0", " ").replace("\r\n", "\n").replace('\r', '\n');
        t = t.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">");
        return t;
    }
}
