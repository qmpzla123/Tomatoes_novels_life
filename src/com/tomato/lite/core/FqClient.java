package com.tomato.lite.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Fanqie APP gateway client: device registration, search, catalog, chapters. */
public final class FqClient implements BookApi {
    public static final class ApiException extends Exception {
        public final int code;
        public final String body;
        public ApiException(String message, int code, String body) {
            super(message);
            this.code = code;
            this.body = body == null ? "" : body;
        }
    }

    public interface ProfileStore {
        FqProto.Profile load();
        void save(FqProto.Profile p);
    }

    public static final class MemoryStore implements ProfileStore {
        private FqProto.Profile p;
        public synchronized FqProto.Profile load() { return p; }
        public synchronized void save(FqProto.Profile p2) { this.p = p2; }
    }

    private final ProfileStore store;
    private final int timeoutMs;
    private final Object lock = new Object();
    private FqProto.Profile profile;
    private String contentKey;          // uppercase hex
    private int contentKeyVersion;
    private long lastRequestAt;
    private volatile long minIntervalMs = 60;
    private volatile String apiBase = "";
    private volatile String apiToken = "";

    public FqClient(ProfileStore store, int timeoutMs) {
        this.store = store;
        this.timeoutMs = timeoutMs;
    }

    public FqProto.Profile profile() {
        synchronized (lock) {
            if (profile == null) {
                profile = store.load();
                if (profile == null) profile = FqProto.newProfile();
            }
            return profile;
        }
    }

    private void persist() {
        store.save(profile);
    }

    /** Drop the current anonymous device and content key so the next request re-registers. */
    public void resetGuest() {
        synchronized (lock) {
            FqProto.Profile p = profile();
            // 匿名装置被风控时换一套全新身份（同重新安装），不只是清 deviceId
            p.cdid = FqProto.uuidV4();
            p.openudid = FqProto.randHex(8);
            p.clientudid = FqProto.uuidV4();
            p.oaid = FqProto.uuidV4();
            p.reqId = FqProto.uuidV4();
            p.deviceId = "";
            p.installId = "";
            p.ttreq = "";
            p.storeRegion = "";
            p.storeRegionSrc = "";
            contentKey = null;
            contentKeyVersion = 0;
            persist();
        }
    }

    private static boolean isRecoverable(ApiException e) {
        // 所有失败都自动重试（最多 MAX_RETRIES 次）；明确的 4xx 客户端错误（除 408/429）不重试。
        if (e.code >= 400 && e.code < 500) return e.code == 408 || e.code == 429;
        return true;
    }

    /**
     * Retry wrapper: empty responses are usually throttle, not a dead device. Back off first,
     * then rotate the anonymous device at most once per failing call.
     */
    private interface Call { Map<String, Object> run() throws ApiException; }

    public static final int MAX_RETRIES = 5;

    private Map<String, Object> withRecovery(Call call) throws ApiException {
        ApiException last = null;
        for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
            try {
                return call.run();
            } catch (ApiException e) {
                last = e;
                if (!isRecoverable(e)) throw e;
                if (attempt < MAX_RETRIES) {
                    sleepMs(600 + 500L * attempt);
                    if (attempt == 3) {
                        synchronized (lock) {
                            resetGuest();
                        }
                    }
                    continue;
                }
            }
        }
        throw last == null ? new ApiException("请求失败", -1, "") : last;
    }

    /** 第三方 API：自定义接口地址（与番茄接口同路径）与可选 Token；base 留空时回到番茄官方。 */
    public void setApiBase(String base, String token) {
        synchronized (lock) {
            apiBase = base == null ? "" : base.trim();
            apiToken = token == null ? "" : token.trim();
        }
    }

    private String joinBase(String base, String path) {
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        if (!base.startsWith("https://") && !base.startsWith("http://")) base = "https://" + base;
        return base + path;
    }

    private String apiUrl(String path) {
        String base = apiBase;
        if (base == null || base.isEmpty()) return "https://" + FqProto.API_HOST + path;
        return joinBase(base, path);
    }

    private String registerUrl(String path) {
        String base = apiBase;
        if (base == null || base.isEmpty()) return "https://" + FqProto.REGISTER_HOST + path;
        return joinBase(base, path);
    }

    // ---------- registration ----------
    private String ensureGuest() throws ApiException {
        synchronized (lock) {
            FqProto.Profile p = profile();
            if (p.registered()) return p.deviceId;
            long now = System.currentTimeMillis();
            byte[] body = FqProto.buildRegisterBody(p, now);
            String url = registerUrl(FqProto.REGISTER_PATH)
                    + "?req_id=" + p.reqId + "&tt_data=a";
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("User-Agent", p.userAgent());
            headers.put("Content-Type", "application/octet-stream;tt-data=a");
            headers.put("log-encode-type", "gzip");
            headers.put("sdk-version", "2");
            headers.put("passport-sdk-version", "5051452");
            headers.put("x-vc-bdturing-sdk-version", "4.0.3.cn");
            headers.put("x-ss-dp", FqProto.AID);
            headers.put("X-SS-STUB", FqCrypto.hexUpper(FqCrypto.md5(body)));
            FqHttp.Resp r;
            try {
                r = FqHttp.request("POST", url, headers, body, timeoutMs);
            } catch (IOException e) {
                throw new ApiException("设备注册网络错误: " + e.getMessage(), -1, "");
            }
            String rtext = r.text();
            Dbg.log("REGISTER code=" + r.code + " len=" + rtext.length()
                    + (rtext.isEmpty() ? "" : " head=" + rtext.substring(0, Math.min(160, rtext.length()))));
            if (r.code < 200 || r.code >= 300) {
                throw new ApiException("设备注册 HTTP " + r.code, r.code, rtext);
            }
            Map<String, Object> json = J.obj(J.parse(rtext));
            String dev = J.str(json.get("device_id_str"));
            if (dev.isEmpty()) dev = J.str(json.get("device_id"));
            String iid = J.str(json.get("install_id_str"));
            if (iid.isEmpty()) iid = J.str(json.get("install_id"));
            if (dev.isEmpty() || dev.equals("0") || iid.isEmpty() || iid.equals("0")) {
                throw new ApiException("匿名注册未返回 device_id/install_id", -1, r.text());
            }
            p.deviceId = dev;
            p.installId = iid;
            persist();
            return dev;
        }
    }

    private Map<String, String> baseHeaders(FqProto.Profile p) {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("User-Agent", p.userAgent());
        h.put("x-ss-dp", FqProto.AID);
        h.put("lc", "101");
        StringBuilder ck = new StringBuilder();
        ck.append("store-region=").append(p.storeRegion == null ? "" : p.storeRegion);
        ck.append("; store-region-src=").append(p.storeRegionSrc == null ? "" : p.storeRegionSrc);
        ck.append("; install_id=").append(p.installId == null ? "" : p.installId);
        if (p.ttreq != null && !p.ttreq.isEmpty()) ck.append("; ttreq=").append(p.ttreq);
        h.put("Cookie", ck.toString());
        if (apiToken != null && !apiToken.isEmpty()) h.put("X-API-Token", apiToken);
        return h;
    }

    private Map<String, Object> getData(final String path, final List<String[]> extra) throws ApiException {
        return withRecovery(new Call() {
            public Map<String, Object> run() throws ApiException { return getDataOnce(path, extra); }
        });
    }

    private void pace() {
        long wait;
        synchronized (lock) {
            long now = System.currentTimeMillis();
            wait = minIntervalMs - (now - lastRequestAt);
            if (wait < 0) wait = 0;
        }
        if (wait > 0) sleepMs(wait);
        synchronized (lock) {
            lastRequestAt = System.currentTimeMillis();
        }
    }

    /** Increase spacing between requests when the server starts throttling. */
    public void slowDown() {
        minIntervalMs = Math.min(1500, Math.max(60, (long) (minIntervalMs * 1.6)));
    }

    public void speedUp() {
        minIntervalMs = Math.max(40, (long) (minIntervalMs * 0.9));
    }

    private static void sleepMs(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    private Map<String, Object> getDataOnce(String path, List<String[]> extra) throws ApiException {
        String deviceId = ensureGuest();
        pace();
        FqProto.Profile p = profile();
        long ticket = System.currentTimeMillis();
        List<String[]> pairs = new ArrayList<>(FqProto.deviceQueryPairs(p));
        if (extra != null) pairs.addAll(extra);
        FqSign.Signed signed = FqSign.signRequest(path, pairs, ticket, deviceId, FqProto.VERSION_NAME, null, null);
        String url = apiUrl(path) + "?" + signed.query;
        Map<String, String> headers = baseHeaders(p);
        headers.putAll(signed.headers);
        headers.put("x-reading-request", ticket + "-" + (int) (Math.random() * Integer.MAX_VALUE));
        FqHttp.Resp r;
        try {
            r = FqHttp.request("GET", url, headers, null, timeoutMs);
        } catch (IOException e) {
            throw new ApiException("网络错误: " + e.getMessage(), -1, "");
        }
        if (r.code < 200 || r.code >= 300) throw new ApiException("HTTP " + r.code, r.code, r.text());
        String text = r.text();
        Dbg.log("GET " + path + " code=" + r.code + " len=" + text.length() + " dev=" + deviceId
                + (text.isEmpty() ? "" : " head=" + text.substring(0, Math.min(80, text.length()))));
        if (text.isEmpty()) throw new ApiException("服务器返回空响应（设备可能被风控）", -1, "");
        Object parsed = J.parse(text);
        Map<String, Object> json = J.obj(parsed);
        if (!(parsed instanceof Map)) throw new ApiException("响应不是 JSON", -1, text);
        long code = J.num(json.get("code"));
        if (json.containsKey("code") && code != 0) {
            throw new ApiException(J.str(json.get("message")).isEmpty() ? "请求失败" : J.str(json.get("message")), (int) code, text);
        }
        Object data = json.get("data");
        return J.obj(data);
    }

    private Map<String, Object> getRoot(String path, List<String[]> extra) throws ApiException {
        Map<String, Object> wrapper = getRawRoot(path, extra);
        Object data = wrapper.get("data");
        return data instanceof Map ? J.obj(data) : wrapper;
    }

    private Map<String, Object> getRawRoot(final String path, final List<String[]> extra) throws ApiException {
        return withRecovery(new Call() {
            public Map<String, Object> run() throws ApiException { return getRawRootOnce(path, extra); }
        });
    }

    private Map<String, Object> getRawRootOnce(String path, List<String[]> extra) throws ApiException {
        String deviceId = ensureGuest();
        pace();
        FqProto.Profile p = profile();
        long ticket = System.currentTimeMillis();
        List<String[]> pairs = new ArrayList<>(FqProto.deviceQueryPairs(p));
        if (extra != null) pairs.addAll(extra);
        FqSign.Signed signed = FqSign.signRequest(path, pairs, ticket, deviceId, FqProto.VERSION_NAME, null, null);
        String url = apiUrl(path) + "?" + signed.query;
        Map<String, String> headers = baseHeaders(p);
        headers.putAll(signed.headers);
        headers.put("x-reading-request", ticket + "-" + (int) (Math.random() * Integer.MAX_VALUE));
        FqHttp.Resp r;
        try {
            r = FqHttp.request("GET", url, headers, null, timeoutMs);
        } catch (IOException e) {
            throw new ApiException("网络错误: " + e.getMessage(), -1, "");
        }
        if (r.code < 200 || r.code >= 300) throw new ApiException("HTTP " + r.code, r.code, r.text());
        String text = r.text();
        Dbg.log("GET " + path + " code=" + r.code + " len=" + text.length() + " dev=" + deviceId
                + (text.isEmpty() ? "" : " head=" + text.substring(0, Math.min(80, text.length()))));
        if (text.isEmpty()) throw new ApiException("服务器返回空响应（设备可能被风控）", -1, "");
        Object parsed = J.parse(text);
        if (!(parsed instanceof Map)) throw new ApiException("响应不是 JSON", -1, text);
        Map<String, Object> json = J.obj(parsed);
        long code = J.num(json.get("code"));
        if (json.containsKey("code") && code != 0) {
            throw new ApiException(J.str(json.get("message")).isEmpty() ? "请求失败" : J.str(json.get("message")), (int) code, text);
        }
        return json;
    }

    private Map<String, Object> postData(final String path, final List<String[]> extra, final Map<String, Object> bodyObj) throws ApiException {
        return withRecovery(new Call() {
            public Map<String, Object> run() throws ApiException { return postDataOnce(path, extra, bodyObj); }
        });
    }

    private Map<String, Object> postDataOnce(String path, List<String[]> extra, Map<String, Object> bodyObj) throws ApiException {
        String deviceId = ensureGuest();
        pace();
        FqProto.Profile p = profile();
        long ticket = System.currentTimeMillis();
        byte[] body = FqCrypto.utf8Bytes(J.stringify(bodyObj));
        List<String[]> pairs = new ArrayList<>(FqProto.deviceQueryPairs(p));
        if (extra != null) pairs.addAll(extra);
        FqSign.Signed signed = FqSign.signRequest(path, pairs, ticket, deviceId, FqProto.VERSION_NAME, body, null);
        String url = apiUrl(path) + "?" + signed.query;
        Map<String, String> headers = baseHeaders(p);
        headers.putAll(signed.headers);
        headers.put("x-reading-request", ticket + "-" + (int) (Math.random() * Integer.MAX_VALUE));
        headers.put("Content-Type", "application/json; charset=UTF-8");
        FqHttp.Resp r;
        try {
            r = FqHttp.request("POST", url, headers, body, timeoutMs);
        } catch (IOException e) {
            throw new ApiException("网络错误: " + e.getMessage(), -1, "");
        }
        if (r.code < 200 || r.code >= 300) throw new ApiException("HTTP " + r.code, r.code, r.text());
        String text = r.text();
        Dbg.log("POST " + path + " code=" + r.code + " len=" + text.length() + " dev=" + deviceId
                + (text.isEmpty() ? "" : " head=" + text.substring(0, Math.min(80, text.length()))));
        if (text.isEmpty()) throw new ApiException("服务器返回空响应", -1, "");
        Object parsed = J.parse(text);
        if (!(parsed instanceof Map)) throw new ApiException("响应不是 JSON", -1, text);
        Map<String, Object> json = J.obj(parsed);
        long code = J.num(json.get("code"));
        if (json.containsKey("code") && code != 0) {
            throw new ApiException(J.str(json.get("message")).isEmpty() ? "请求失败" : J.str(json.get("message")), (int) code, text);
        }
        return J.obj(json.get("data"));
    }

    // ---------- APIs ----------
    public Models.SearchResult search(String keyword, int offset, int count) throws ApiException {
        Models.SearchResult out = new Models.SearchResult();
        List<String[]> extra = new ArrayList<>();
        extra.add(new String[]{"query", keyword});
        extra.add(new String[]{"offset", String.valueOf(offset)});
        extra.add(new String[]{"count", String.valueOf(count)});
        extra.add(new String[]{"tab_type", "1"});
        extra.add(new String[]{"search_source", "1"});
        extra.add(new String[]{"tab_name", "feed"});
        extra.add(new String[]{"user_is_login", "0"});
        Map<String, Object> data = getRawRoot(FqProto.PATH_SEARCH, extra);
        List<Object> tabs = J.arr(data.get("search_tabs"));
        for (Object tabObj : tabs) {
            Map<String, Object> tab = J.obj(tabObj);
            if (J.num(tab.get("tab_type")) != 1) continue;
            Par.collectBooks(tab.get("data"), out.books);
            out.total = Math.max(out.total, J.num(tab.get("total")));
        }
        if (out.books.isEmpty() && !tabs.isEmpty()) {
            Par.collectBooks(J.obj(tabs.get(0)).get("data"), out.books);
        }
        return out;
    }

    public List<Models.Book> bookmall(int tabType, int offset, int tabIndex) throws ApiException {
        List<String[]> extra = new ArrayList<>();
        extra.add(new String[]{"tab_type", String.valueOf(tabType)});
        extra.add(new String[]{"offset", String.valueOf(offset)});
        extra.add(new String[]{"tab_index", String.valueOf(tabIndex)});
        extra.add(new String[]{"client_req_type", "3"});
        Map<String, Object> data = getData(FqProto.PATH_BOOKMALL, extra);
        List<Object> items = J.arr(data.get("tab_item"));
        List<Models.Book> books = new ArrayList<>();
        for (Object t : items) Par.collectBooks(J.obj(t).get("cell_data"), books);
        return books;
    }

    public Models.Catalog catalog(String bookId) throws ApiException {
        List<String[]> extra = new ArrayList<>();
        extra.add(new String[]{"book_id", bookId});
        extra.add(new String[]{"need_book_info", "1"});
        extra.add(new String[]{"tab_type", "0"});
        Map<String, Object> data = getData(FqProto.PATH_DIRECTORY, extra);
        Models.Catalog c = new Models.Catalog();
        c.book = Par.book(J.obj(data.get("book_info")));
        if (c.book.bookId.isEmpty()) c.book.bookId = bookId;
        List<Object> items = J.arr(data.get("item_data_list"));
        int idx = 0;
        String lastVol = null;
        for (Object it : items) {
            Map<String, Object> m = J.obj(it);
            Models.Chapter ch = new Models.Chapter();
            ch.itemId = J.str(m.get("item_id"));
            ch.title = J.str(m.get("title")).trim();
            ch.volumeName = J.str(m.get("volume_name"));
            ch.wordNumber = J.num(m.get("chapter_word_number"));
            ch.contentMd5 = J.str(m.get("content_md5"));
            ch.version = J.str(m.get("version"));
            ch.index = idx++;
            if (ch.itemId.isEmpty()) continue;
            if (!ch.volumeName.isEmpty() && !ch.volumeName.equals(lastVol)) {
                c.volumes.add(ch.volumeName);
                lastVol = ch.volumeName;
            }
            c.chapters.add(ch);
        }
        return c;
    }

    private String ensureKey(int version) throws ApiException {
        synchronized (lock) {
            if (contentKey != null && (version == 0 || contentKeyVersion == version)) return contentKey;
        }
        // Server treats keyver as "the version the client already has"; register with 0 first,
        // and only pass a concrete version if 0 is rejected.
        try {
            return registerKey(0);
        } catch (ApiException e) {
            if (version != 0 && (e.getMessage() == null || !e.getMessage().contains("keyver"))) {
                return registerKey(version);
            }
            if (version != 0) return registerKey(version);
            throw e;
        }
    }

    private String registerKey(int keyver) throws ApiException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("content", FqProto.buildRegisterKeyContent(profile().deviceId));
        body.put("keyver", keyver);
        Map<String, Object> data = postData(FqProto.PATH_REGISTER_KEY, null, body);
        String key = J.str(data.get("key"));
        if (key.isEmpty()) throw new ApiException("registerkey 未返回 key", -1, "");
        String hex = FqProto.decryptRegisteredKey(key);
        synchronized (lock) {
            contentKey = hex;
            contentKeyVersion = (int) J.num(data.get("keyver"));
        }
        return hex;
    }

    public static final class ChapterResult {
        public String itemId, title, text;
        public final List<String> paragraphs = new ArrayList<>();
        public int keyVersion, cryptStatus;
    }

    public ChapterResult chapter(String bookId, String itemId) throws ApiException {
        List<String[]> extra = new ArrayList<>();
        extra.add(new String[]{"book_id", bookId});
        extra.add(new String[]{"item_id", itemId});
        Map<String, Object> data = getData(FqProto.PATH_CHAPTER, extra);
        int crypt = (int) J.num(data.get("crypt_status"));
        if (crypt == 2) {
            ensureKey((int) J.num(data.get("key_version")));
            data = getData(FqProto.PATH_CHAPTER, extra);
            crypt = (int) J.num(data.get("crypt_status"));
        }
        int version = (int) J.num(data.get("key_version"));
        String key = ensureKey(version);
        int compress = (int) J.num(data.get("compress_status"));
        String content = J.str(data.get("content"));
        if (content.isEmpty() || content.equals("Invalid")) {
            throw new ApiException("章节正文未返回（可能需要解密密钥或受限）", -1, J.stringify(data));
        }
        String markup = FqProto.decryptChapterContent(content, key, compress);
        ChapterResult r = new ChapterResult();
        r.itemId = itemId;
        r.title = J.str(data.get("title")).trim();
        r.keyVersion = version;
        r.cryptStatus = crypt;
        r.paragraphs.addAll(FqProto.markupToParagraphs(markup));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < r.paragraphs.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(r.paragraphs.get(i));
        }
        r.text = sb.toString();
        return r;
    }

    public String deviceId() {
        return profile().deviceId;
    }
}
