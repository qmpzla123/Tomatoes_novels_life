package com.tomato.lite.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 菠萝包轻小说（SFACG）App API 客户端。
 *
 * 接口与签名来自三个开源项目：
 * - Mios-dream/SFNovel-ReaderProject（SFSecurity v2 签名、设备登记、正文密文字典）
 * - LanBaiCode/auto-novel（搜索 / 详情 / 目录 / 正文路径）
 * - Oevani/Sfacg_Downloader（接口字段与登录流程）
 *
 * 书籍编号统一加 {@link #ID_PREFIX} 前缀，与番茄书库分开存放。
 */
public final class SfClient implements BookApi {
    public static final String SOURCE = "sfacg";
    public static final String ID_PREFIX = "sf_";
    public static final String DEFAULT_BASE = "https://api.sfacg.com";
    public static final String VERSION = "5.2.84";
    /** 社区公开的匿名设备令牌；用它可免登录读取免费章节（VIP 章节仍需账号） */
    public static final String DEFAULT_DEVICE_ID = "910D166A-736E-3231-8B21-8D12DFD75F16";
    private static final String SALT = "lPQDb9AKO7$LjkPG";
    private static final String AUTH = "Basic YW5kcm9pZHVzZXI6MWEjJDUxLXl0Njk7KkFjdkBxeHE=";
    private static final String ORIGIN_UA = "Dalvik/2.1.0 (Linux; U; Android 16; V2238A Build/BP2A.250605.031.A3)";
    private static final String WEBVIEW_UA = "Mozilla/5.0 (Linux; Android 16; V2238A Build/BP2A.250605.031.A3; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/138.0.7204.179 Mobile Safari/537.36";

    public static final class SfException extends Exception {
        public final int code;
        public final int errorCode;
        public SfException(String message, int code, int errorCode) {
            super(message);
            this.code = code;
            this.errorCode = errorCode;
        }
    }

    private final String base;
    private String cookie;
    private final String deviceId;
    private int minIntervalMs = 80;
    private long lastRequestAt;
    private boolean registered = false;
    private boolean registerTried = false;
    private final Object lock = new Object();

    public SfClient(String base, String cookie, String deviceId) {
        String b = base == null ? "" : base.trim();
        if (b.isEmpty()) b = DEFAULT_BASE;
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        if (!b.startsWith("http://") && !b.startsWith("https://")) b = "https://" + b;
        this.base = b;
        this.cookie = cookie == null ? "" : cookie.trim();
        String d = deviceId == null ? "" : deviceId.trim().toUpperCase();
        if (d.length() != 36) d = FqProto.uuidV4().toUpperCase();
        this.deviceId = d;
    }

    public static boolean isSfBase(String base) {
        if (base == null) return false;
        return base.toLowerCase().contains("sfacg.com");
    }

    public static boolean isSfBookId(String id) {
        return id != null && id.trim().startsWith(ID_PREFIX);
    }

    /** 把对外的 sf_ 前缀书号还原成 SF 数字书号。 */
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

    /** 计算 SFSecurity v2 签名（101 字符变换后 MD5 大写）。测试用可见。 */
    public static String signV2(String nonce, long timestampMs, String deviceId) {
        String n = nonce.toUpperCase();
        String d = deviceId.toUpperCase();
        String repeated = n + n + n + n;
        byte[] rb = repeated.getBytes(StandardCharsets.US_ASCII);
        int[] sizes = {13, 16, 36, 36};
        ByteArrayOutputStream mask = new ByteArrayOutputStream(101);
        for (int i = 0; i < sizes.length; i++) {
            int start = rb[i + 1] % 36;
            mask.write(rb, start, sizes[i]);
        }
        byte[] mb = mask.toByteArray();
        String source = timestampMs + SALT + d + n;
        byte[] sb = source.getBytes(StandardCharsets.US_ASCII);
        int len = Math.min(101, Math.min(sb.length, mb.length));
        byte[] mixed = new byte[len];
        for (int i = 0; i < len; i++) {
            mixed[i] = (byte) (((sb[i] & 0xFF) + (mb[i] & 0xFF)) / 2);
        }
        if (len < 101) {
            byte[] full = new byte[101];
            System.arraycopy(mixed, 0, full, 0, len);
            mixed = full;
        }
        byte[] reordered = new byte[101];
        int p = 0;
        for (int i = 65; i < 101; i++) reordered[p++] = mixed[i];
        for (int i = 0; i < 13; i++) reordered[p++] = mixed[i];
        for (int i = 29; i < 65; i++) reordered[p++] = mixed[i];
        for (int i = 13; i < 29; i++) reordered[p++] = mixed[i];
        for (int i = 0; i < 101; i++) {
            int c = reordered[i] & 0xFF;
            if (c < '0') {
                c += 12;
                if (c > '9') c += 7;
            } else if ((c > '9' && c < 'A') || (c > 'Z' && c < 'a')) {
                c += 19;
            }
            reordered[i] = (byte) c;
        }
        return FqCrypto.hexUpper(FqCrypto.md5(reordered));
    }

    private void pace() {
        long wait;
        synchronized (lock) {
            long now = System.currentTimeMillis();
            wait = minIntervalMs - (now - lastRequestAt);
        }
        if (wait > 0) sleep(wait);
        synchronized (lock) { lastRequestAt = System.currentTimeMillis(); }
    }

    public void slowDown() { minIntervalMs = Math.min(2000, Math.max(80, (int) (minIntervalMs * 1.6))); }
    public void speedUp() { minIntervalMs = Math.max(60, (int) (minIntervalMs * 0.9)); }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    private String userAgent() {
        return "boluobao/" + VERSION + "(android;36)/VIVO/" + deviceId.toLowerCase() + "/VIVO";
    }

    private Map<String, String> headers(boolean includeCookie) {
        Map<String, String> h = new LinkedHashMap<String, String>();
        String nonce = FqProto.uuidV4().toUpperCase();
        long ts = System.currentTimeMillis();
        String sign = signV2(nonce, ts, deviceId);
        h.put("Authorization", AUTH);
        h.put("Accept", "application/vnd.sfacg.api+json;version=1");
        h.put("Accept-Charset", "UTF-8");
        h.put("User-Agent", userAgent());
        h.put("SFSecurity", "nonce=" + nonce + "&timestamp=" + ts + "&devicetoken=" + deviceId + "&sign=" + sign);
        if (includeCookie && cookie != null && !cookie.isEmpty()) h.put("Cookie", cookie);
        return h;
    }

    private FqHttp.Resp send(String method, String path, String query, String jsonBody, boolean includeCookie) throws IOException {
        pace();
        String url = base + path + (query == null || query.isEmpty() ? "" : "?" + query);
        Map<String, String> h = headers(includeCookie);
        if (jsonBody != null) h.put("Content-Type", "application/json; charset=UTF-8");
        byte[] body = jsonBody == null ? null : jsonBody.getBytes(StandardCharsets.UTF_8);
        return FqHttp.request(method, url, h, body, 20000);
    }

    /** 发请求并拆出 data；401/507 时先做设备登记再重试一次。 */
    private Map<String, Object> api(String method, String path, String query, String jsonBody) throws SfException {
        for (int attempt = 0; attempt < 2; attempt++) {
            FqHttp.Resp r;
            try {
                r = send(method, path, query, jsonBody, true);
            } catch (IOException e) {
                throw new SfException("网络错误: " + e.getMessage(), -1, -1);
            }
            Map<String, Object> root;
            try {
                root = J.obj(J.parse(r.text()));
            } catch (Exception e) {
                throw new SfException("菠萝包返回不是 JSON（HTTP " + r.code + "）", r.code, -1);
            }
            Map<String, Object> st = J.obj(root.get("status"));
            int httpCode = (int) J.num(st.get("httpCode"));
            int errCode = (int) J.num(st.get("errorCode"));
            String msg = J.str(st.get("msg"));
            boolean hasCookie = cookie != null && !cookie.isEmpty();
            // 417 = 签名/nonce 失效，换一组签名重试
            if (httpCode == 417 && attempt == 0) continue;
            if (httpCode == 401 || r.code == 401) {
                // 507 = 本设备未在该账号下登记：登录后自动登记一次再重试
                if (errCode == 507 && hasCookie && !registerTried) {
                    registerTried = true;
                    try {
                        registerDevice();
                        registered = true;
                        continue;
                    } catch (Exception e) {
                        Dbg.log("sfacg device register fail " + e.getMessage());
                    }
                }
                if (errCode == 644) {
                    throw new SfException("菠萝包 VIP 章节需登录购买后才能阅读（login 后仍 644 表示未购买/未订阅）", 401, errCode);
                }
                if (errCode == 507) {
                    throw new SfException("菠萝包设备未登记：请先在「推荐第三方 API」里登录菠萝包账号（登录后自动登记本机）", 401, errCode);
                }
                throw new SfException(!hasCookie
                        ? "菠萝包正文需要登录：请在设置 → 官方api与第三方api启用 → 推荐第三方 API 里登录菠萝包账号"
                        : "菠萝包登录已失效：" + (msg.isEmpty() ? "请重新登录" : msg), 401, errCode);
            }
            if (httpCode == 403) {
                throw new SfException("菠萝包没有权限读取该章节（可能未订阅/需购买）："
                        + (msg.isEmpty() ? "403" : msg), 403, errCode);
            }
            if (httpCode != 200) {
                throw new SfException((msg.isEmpty() ? ("菠萝包接口错误 HTTP " + (httpCode == 0 ? r.code : httpCode))
                        : msg) + "（" + (errCode != 0 ? "errorCode " + errCode : "httpCode " + httpCode) + "）",
                        httpCode == 0 ? r.code : httpCode, errCode);
            }
            return J.obj(root.get("data"));
        }
        throw new SfException("菠萝包请求失败", -1, -1);
    }

    /** 用 Cookie 读取账号编号并把当前设备登记到账号（部分正文接口要求）。 */
    private void registerDevice() throws SfException {
        Map<String, Object> user = api("GET", "/user", "expand=welfareCoin", null);
        long accountId = J.num(user.get("accountId"));
        if (accountId <= 0) throw new SfException("菠萝包账号信息无效，请重新登录", 401, -1);
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("originUa", ORIGIN_UA);
        body.put("accountId", accountId);
        body.put("package", "com.sfacg");
        body.put("webViewUA", WEBVIEW_UA);
        body.put("abi", "arm64-v8a");
        body.put("deviceId", deviceId);
        body.put("version", VERSION);
        api("POST", "/user/androiddeviceinfos", null, J.stringify(body));
        Map<String, Object> conv = new LinkedHashMap<String, Object>();
        conv.put("originUA", ORIGIN_UA);
        conv.put("webViewUA", WEBVIEW_UA);
        conv.put("action", "active");
        try {
            api("POST", "/user/androiddeviceinfos/conversions", null, J.stringify(conv));
        } catch (Exception e) {
            Dbg.log("sfacg conversion fail " + e.getMessage());
        }
    }

    /** 账号密码登录，返回可直接保存的 Cookie 字符串。 */
    public static String login(String base, String deviceId, String username, String password) throws SfException {
        SfClient c = new SfClient(base, "", deviceId);
        // 与官方 App 一致：登录前先做一次冷启动设备登记（accountId=0）
        try {
            Map<String, Object> dev = new LinkedHashMap<String, Object>();
            dev.put("originUa", ORIGIN_UA);
            dev.put("accountId", 0);
            dev.put("package", "com.sfacg");
            dev.put("webViewUA", WEBVIEW_UA);
            dev.put("abi", "arm64-v8a");
            dev.put("deviceId", c.deviceId);
            dev.put("version", VERSION);
            dev.put("pushInfo", java.util.Collections.singletonList(java.util.Collections.singletonMap("channelName", "umeng")));
            c.send("POST", "/user/androiddeviceinfos", null, J.stringify(dev), false);
        } catch (Exception e) {
            Dbg.log("sfacg pre-login device register fail " + e.getMessage());
        }
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("username", username);
        body.put("password", password);
        body.put("shuMeiId", "");
        FqHttp.Resp r;
        try {
            r = c.send("POST", "/sessions", null, J.stringify(body), false);
        } catch (IOException e) {
            throw new SfException("登录网络错误: " + e.getMessage(), -1, -1);
        }
        Map<String, Object> root;
        try { root = J.obj(J.parse(r.text())); }
        catch (Exception e) { throw new SfException("登录返回不是 JSON（HTTP " + r.code + "）", r.code, -1); }
        Map<String, Object> st = J.obj(root.get("status"));
        int httpCode = (int) J.num(st.get("httpCode"));
        if (httpCode != 200) {
            String msg = J.str(st.get("msg"));
            throw new SfException("登录失败：" + (msg.isEmpty() ? ("HTTP " + r.code) : msg), httpCode == 0 ? r.code : httpCode,
                    (int) J.num(st.get("errorCode")));
        }
        StringBuilder ck = new StringBuilder();
        for (String line : r.setCookie) {
            if (line == null) continue;
            String first = line.split(";", 2)[0].trim();
            int eq = first.indexOf('=');
            if (eq <= 0) continue;
            String name = first.substring(0, eq).trim();
            if (name.equals(".SFCommunity") || name.equals("session_APP")) {
                if (ck.length() > 0) ck.append("; ");
                ck.append(first);
            }
        }
        if (ck.length() == 0) throw new SfException("登录成功但未返回会话 Cookie，请检查账号或改用 Cookie 方式", -1, -1);
        c.cookie = ck.toString();
        try { c.registerDevice(); c.registered = true; } catch (Exception e) { Dbg.log("sfacg post-login register fail " + e.getMessage()); }
        Dbg.log("sfacg login ok cookieLen=" + ck.length());
        return ck.toString();
    }

    private static String q(String s) {
        try { return java.net.URLEncoder.encode(s == null ? "" : s, "UTF-8"); }
        catch (Exception e) { return ""; }
    }

    @Override
    public Models.SearchResult search(String keyword, int offset, int count) throws Exception {
        int page = Math.max(0, offset / Math.max(1, count));
        int size = Math.max(1, Math.min(20, count));
        String query = "page=" + page + "&q=" + q(keyword) + "&size=" + size
                + "&sort=hot&searchType=0&expand=" + q("intro,typeName,latestChapter");
        Map<String, Object> data = api("GET", "/search/novels/result/new", query, null);
        Models.SearchResult out = new Models.SearchResult();
        List<Object> novels = J.arr(data.get("novels"));
        for (Object o : novels) {
            Map<String, Object> n = J.obj(o);
            Models.Book b = novelBook(n, true);
            if (b != null) out.books.add(b);
        }
        out.total = out.books.size();
        return out;
    }

    private Models.Book novelBook(Map<String, Object> n, boolean fromSearch) {
        String nid = J.str(n.get("novelId"));
        if (nid.isEmpty() || nid.equals("0")) return null;
        Models.Book b = new Models.Book();
        b.bookId = publicBookId(nid);
        b.source = SOURCE;
        b.title = first(J.str(n.get("novelName")), "未命名作品");
        b.author = first(J.str(n.get("authorName")), "未知作者");
        Map<String, Object> ex = J.obj(n.get("expand"));
        String cover = J.str(ex.get("bigNovelCover"));
        if (cover.isEmpty()) cover = J.str(n.get("novelCover"));
        if (cover.isEmpty()) cover = J.str(n.get("bigNovelCover"));
        b.coverUrl = cover;
        b.abstractText = J.str(ex.get("intro"));
        if (b.abstractText.isEmpty()) b.abstractText = J.str(n.get("intro"));
        String cat = J.str(ex.get("typeName"));
        if (cat.isEmpty()) cat = J.str(n.get("typeName"));
        b.category = cat;
        b.wordCount = J.num(n.get("charCount"));
        b.readCount = J.num(n.get("viewTimes"));
        b.score = numD(n.get("point"));
        b.finished = J.bool(n.get("isFinish"));
        Object lc = ex.get("latestChapter");
        if (lc instanceof Map) b.lastChapterTitle = J.str(J.obj(lc).get("title"));
        return b;
    }

    private static double numD(Object o) {
        if (o instanceof Number) return ((Number) o).doubleValue();
        try { return Double.parseDouble(J.str(o).trim()); } catch (Exception e) { return 0; }
    }

    private static String first(String a, String def) {
        return a == null || a.trim().isEmpty() ? def : a.trim();
    }

    @Override
    public Models.Catalog catalog(String bookId) throws Exception {
        String id = rawBookId(bookId);
        if (id.isEmpty()) throw new SfException("菠萝包书号为空", -1, -1);
        Map<String, Object> d = api("GET", "/novels/" + id,
                "expand=" + q("bigNovelCover,intro,typeName,sysTags,latestChapter,bigBgBanner"), null);
        Models.Catalog c = new Models.Catalog();
        Models.Book b = novelBook(d, false);
        if (b == null) {
            b = new Models.Book();
            b.bookId = publicBookId(id);
            b.source = SOURCE;
        }
        b.bookId = publicBookId(id);
        b.source = SOURCE;
        c.book = b;
        Map<String, Object> dd = api("GET", "/novels/" + id + "/dirs", "expand=originNeedFireMoney", null);
        List<Object> vols = J.arr(dd.get("volumeList"));
        if (vols.isEmpty()) vols = J.arr(dd.get("volumes"));
        String lastVol = null;
        int idx = 0;
        for (Object vo : vols) {
            Map<String, Object> v = J.obj(vo);
            String volName = first(J.str(v.get("title")), "未命名分卷");
            for (Object co : J.arr(v.get("chapterList"))) {
                Map<String, Object> cm = J.obj(co);
                String cid = J.str(cm.get("chapId"));
                if (cid.isEmpty()) continue;
                Models.Chapter ch = new Models.Chapter();
                ch.itemId = cid;
                ch.title = first(J.str(cm.get("title")), first(J.str(cm.get("ntitle")), "未命名章节"));
                ch.volumeName = volName;
                ch.index = idx++;
                ch.wordNumber = J.num(cm.get("charCount"));
                ch.vip = J.bool(cm.get("isVip")) && J.num(cm.get("needFireMoney")) > 0;
                if (lastVol == null || !lastVol.equals(volName)) {
                    c.volumes.add(volName);
                    lastVol = volName;
                }
                c.chapters.add(ch);
            }
        }
        if (!c.chapters.isEmpty()) b.lastChapterTitle = c.chapters.get(c.chapters.size() - 1).title;
        return c;
    }

    @Override
    public FqClient.ChapterResult chapter(String bookId, String itemId) throws Exception {
        String cid = itemId == null ? "" : itemId.trim();
        if (cid.isEmpty()) throw new SfException("章节号为空", -1, -1);
        Map<String, Object> d = api("GET", "/Chaps/" + cid, "expand=" + q("content,isContentEncrypted"), null);
        Map<String, Object> ex = J.obj(d.get("expand"));
        String content = J.str(ex.get("content"));
        if (content.isEmpty()) content = J.str(d.get("content"));
        boolean encrypted = J.bool(ex.get("isContentEncrypted")) || J.bool(d.get("isContentEncrypted"));
        if (content.isEmpty()) throw new SfException("菠萝包未返回章节正文（可能需登录或未订阅）", -1, -1);
        String text = encrypted ? SfDict.decode(content) : content;
        text = cleanup(text);
        FqClient.ChapterResult r = new FqClient.ChapterResult();
        r.itemId = cid;
        r.title = first(J.str(d.get("title")), first(J.str(d.get("ntitle")), itemId));
        r.keyVersion = 0;
        r.cryptStatus = encrypted ? 2 : 0;
        String[] lines = text.split("\\n", -1);
        StringBuilder sb = new StringBuilder();
        for (String ln : lines) {
            String p = ln.trim();
            if (p.isEmpty()) continue;
            r.paragraphs.add(p);
            if (sb.length() > 0) sb.append('\n');
            sb.append(p);
        }
        if (r.paragraphs.isEmpty()) {
            throw new SfException(content.trim().isEmpty() ? "菠萝包章节正文为空" : "本章为插图/图片内容，纯文本无法保存", -1, -1);
        }
        r.text = sb.toString();
        return r;
    }

    /** 统一换行、去 NBSP、去掉 [img=...] 标记（纯文本导出无法带图）。 */
    private static String cleanup(String s) {
        if (s == null) return "";
        String t = s.replace("\r\n", "\n").replace('\r', '\n').replace('\u00a0', ' ');
        t = t.replaceAll("(?s)\\[img=[^\\]]*\\].*?\\[/img\\]", "");
        t = t.replaceAll("(?i)<br\\s*/?>", "\n");
        t = t.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"");
        return t;
    }
}
