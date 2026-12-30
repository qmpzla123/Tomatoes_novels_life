package com.tomato.lite.core;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * QQ阅读（book.qq.com）网页接口客户端。
 *
 * 接口与取正文思路来自开源项目：
 * - aquamarine5/QQBookExporter（PC 网页 book-detail 的 chapters 接口 + book-read 正文）
 * - greenfinchgreen-gif/qqread-dl（booksearch/query、book/detail、book/detail/chapters、book/read）
 *
 * 书籍编号加 {@link #ID_PREFIX} 前缀，与番茄 / 菠萝包书库分开存放。
 */
public final class QqClient implements BookApi {
    public static final String SOURCE = "qq";
    public static final String ID_PREFIX = "qq_";
    public static final String BASE = "https://book.qq.com/api/";
    private static final String UA = "Mozilla/5.0 (Linux; Android 14; V2238A Build/BP2A.250605.031.A3; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/138.0.7204.179 Mobile Safari/537.36";

    public static final class QqException extends Exception {
        public QqException(String message) { super(message); }
    }

    private final String cookie;
    private int minIntervalMs = 100;
    private long lastRequestAt;
    private final Object lock = new Object();

    public QqClient(String cookie) {
        this.cookie = cookie == null ? "" : cookie.trim();
    }

    public static boolean isQqBookId(String id) {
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

    private static String q(String s) {
        try { return java.net.URLEncoder.encode(s == null ? "" : s, "UTF-8"); }
        catch (Exception e) { return ""; }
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

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    public void slowDown() { minIntervalMs = Math.min(2000, Math.max(100, (int) (minIntervalMs * 1.6))); }
    public void speedUp() { minIntervalMs = Math.max(80, (int) (minIntervalMs * 0.9)); }

    private String rawGet(String path, String query) throws QqException {
        pace();
        String url = BASE + path + (query == null || query.isEmpty() ? "" : "?" + query);
        Map<String, String> h = new LinkedHashMap<String, String>();
        h.put("Accept", "application/json");
        h.put("User-Agent", UA);
        h.put("Referer", "https://book.qq.com/");
        if (cookie != null && !cookie.isEmpty()) h.put("Cookie", cookie);
        FqHttp.Resp r;
        try {
            r = FqHttp.request("GET", url, h, null, 20000);
        } catch (IOException e) {
            throw new QqException("网络错误: " + e.getMessage());
        }
        Map<String, Object> root;
        try {
            root = J.obj(J.parse(r.text()));
        } catch (Exception e) {
            throw new QqException("QQ阅读返回不是 JSON（HTTP " + r.code + "）");
        }
        long code = J.num(root.get("code"));
        if (code != 0) {
            String msg = J.str(root.get("msg"));
            if (msg.isEmpty()) msg = J.str(root.get("message"));
            throw new QqException("QQ阅读接口错误" + (msg.isEmpty() ? ("（code " + code + "）") : ("：" + msg)));
        }
        return r.text();
    }

    private Map<String, Object> api(String path, String query) throws QqException {
        return J.obj(J.parse(rawGet(path, query)));
    }

    @Override
    public Models.SearchResult search(String keyword, int offset, int count) throws Exception {
        int size = Math.max(1, Math.min(20, count));
        int page = Math.max(1, offset / size + 1);
        Map<String, Object> root = api("booksearch/query",
                "keyWord=" + q(keyword) + "&pageNo=" + page + "&pageSize=" + size);
        Map<String, Object> data = J.obj(root.get("data"));
        Models.SearchResult out = new Models.SearchResult();
        out.total = J.num(data.get("totals"));
        for (Object o : J.arr(data.get("bookList"))) {
            Map<String, Object> m = J.obj(o);
            String bid = J.str(m.get("bid"));
            if (bid.isEmpty() || bid.equals("0")) continue;
            Models.Book b = new Models.Book();
            b.bookId = publicBookId(bid);
            b.source = SOURCE;
            b.title = first(J.str(m.get("title")), "未命名作品");
            b.author = first(J.str(m.get("author")), "未知作者");
            b.abstractText = J.str(m.get("intro"));
            String cat2 = J.str(m.get("category2Name"));
            String cat3 = J.str(m.get("category3Name"));
            b.category = cat2.isEmpty() ? cat3 : (cat3.isEmpty() ? cat2 : cat2 + " · " + cat3);
            b.wordCount = J.num(m.get("totalWords"));
            b.finished = J.num(m.get("finished")) == 1 || J.bool(m.get("finished"));
            out.books.add(b);
        }
        return out;
    }

    @Override
    public Models.Catalog catalog(String bookId) throws Exception {
        String id = rawBookId(bookId);
        if (id.isEmpty()) throw new QqException("QQ阅读书号为空");
        Map<String, Object> detailRoot = api("book/detail", "bid=" + q(id));
        Map<String, Object> d = J.obj(detailRoot.get("data"));
        Models.Catalog c = new Models.Catalog();
        Models.Book b = new Models.Book();
        b.bookId = publicBookId(id);
        b.source = SOURCE;
        b.title = first(J.str(d.get("title")), "未命名作品");
        b.author = first(J.str(d.get("author")), "未知作者");
        b.abstractText = J.str(d.get("intro"));
        String cat2 = J.str(d.get("category2Name"));
        String cat3 = J.str(d.get("category3Name"));
        b.category = cat2.isEmpty() ? cat3 : (cat3.isEmpty() ? cat2 : cat2 + " · " + cat3);
        b.wordCount = J.num(d.get("totalWords"));
        b.score = numD(d.get("score"));
        b.finished = J.num(d.get("finished")) == 1 || J.bool(d.get("finished"));
        b.coverUrl = J.str(d.get("cover"));
        c.book = b;

        Map<String, Object> chRoot = api("book/detail/chapters", "bid=" + q(id));
        int idx = 0;
        for (Object o : J.arr(chRoot.get("data"))) {
            Map<String, Object> m = J.obj(o);
            String cid = J.str(m.get("cid"));
            if (cid.isEmpty() || cid.equals("0")) continue;
            Models.Chapter ch = new Models.Chapter();
            ch.itemId = cid;
            ch.title = first(J.str(m.get("chapterName")), "未命名章节");
            ch.index = idx++;
            ch.vip = J.num(m.get("free")) == 0 && J.num(m.get("purchased")) == 0;
            c.chapters.add(ch);
        }
        if (!c.chapters.isEmpty()) b.lastChapterTitle = c.chapters.get(c.chapters.size() - 1).title;
        return c;
    }

    @Override
    public FqClient.ChapterResult chapter(String bookId, String itemId) throws Exception {
        String bid = rawBookId(bookId);
        String cid = itemId == null ? "" : itemId.trim();
        if (cid.isEmpty()) throw new QqException("章节号为空");
        Map<String, Object> readRoot = api("book/read", "bid=" + q(bid) + "&cid=" + q(cid));
        Map<String, Object> d = J.obj(readRoot.get("data"));
        String content = J.str(d.get("content"));
        long vipFlag = J.num(d.get("chapterVipFlag"));
        long auth = J.num(d.get("authStatus"));
        boolean enc = J.bool(d.get("encrypt"));
        boolean fontEnc = J.bool(d.get("fontEncrypt"));
        if (content.isEmpty() || (vipFlag == 1 && auth == 0)) {
            if (vipFlag == 1 || auth == 0) {
                throw new QqException(cookie == null || cookie.isEmpty()
                        ? "QQ阅读 VIP 章节需购买后登录账号阅读：请到 设置 → 官方api与第三方api启用 → 推荐第三方 API 里粘贴 QQ阅读 Cookie"
                        : "QQ阅读账号没有该章的阅读权限（未购买/未登录或 Cookie 已失效）");
            }
            throw new QqException("QQ阅读未返回章节正文");
        }
        if (enc || fontEnc) {
            throw new QqException("QQ阅读该章启用了加密正文/字体反爬，当前版本不支持解密");
        }
        String text = cleanup(content);
        FqClient.ChapterResult r = new FqClient.ChapterResult();
        r.itemId = cid;
        r.title = first(J.str(d.get("chapterTitle")), itemId);
        r.cryptStatus = 0;
        String[] lines = text.split("\\n", -1);
        StringBuilder sb = new StringBuilder();
        for (String ln : lines) {
            String p = ln.trim();
            if (p.isEmpty()) continue;
            r.paragraphs.add(p);
            if (sb.length() > 0) sb.append('\n');
            sb.append(p);
        }
        if (r.paragraphs.isEmpty()) throw new QqException("QQ阅读章节正文为空");
        r.text = sb.toString();
        return r;
    }

    private static String cleanup(String s) {
        if (s == null) return "";
        String t = s.replace("\r\n", "\n").replace('\r', '\n').replace('\u00a0', ' ');
        t = t.replaceAll("(?i)<br\\s*/?>", "\n");
        t = t.replaceAll("(?s)\\[img=[^\\]]*\\].*?\\[/img\\]", "");
        t = t.replaceAll("<[^>]+>", "");
        t = t.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"");
        return t;
    }

    private static double numD(Object o) {
        if (o instanceof Number) return ((Number) o).doubleValue();
        try { return Double.parseDouble(J.str(o).trim()); } catch (Exception e) { return 0; }
    }

    private static String first(String a, String def) {
        return a == null || a.trim().isEmpty() ? def : a.trim();
    }
}
