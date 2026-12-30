package com.tomato.lite;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;

import com.tomato.lite.core.BookApi;
import com.tomato.lite.core.BookStore;
import com.tomato.lite.core.Dbg;
import com.tomato.lite.core.Formats;
import com.tomato.lite.core.FqClient;
import com.tomato.lite.core.FqProto;
import com.tomato.lite.core.J;
import com.tomato.lite.core.QqClient;
import com.tomato.lite.core.SfClient;
import com.tomato.lite.core.SqClient;
import com.tomato.lite.core.SfDict;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class App extends Application {
    private static App INSTANCE;
    public FqClient client;
    public BookStore store;
    public Prefs prefs;
    public FqClient.ProfileStore profileStore;

    public static App get() { return INSTANCE; }

    @Override
    public void onCreate() {
        super.onCreate();
        INSTANCE = this;
        prefs = new Prefs(this);
        try {
            Ui.applyTheme(Ui.resolveDark(this, prefs.getString("theme", "light")), prefs.getString("accent", "blue"));
            Formats.setNameMode(prefs.getInt("nameMode", 3));
        } catch (Exception e) { }
        Dbg.init(this);
        Dbg.log("App.onCreate");
        loadSfDict();
        store = new BookStore(storeDir(this));
        profileStore = new FqClient.ProfileStore() {
            public FqProto.Profile load() {
                String s = prefs.getString("profile", "");
                if (s.isEmpty()) return null;
                try {
                    Map<String, Object> m = J.obj(J.parse(s));
                    FqProto.Profile p = new FqProto.Profile();
                    p.cdid = str(m, "cdid", null);
                    p.openudid = str(m, "openudid", null);
                    p.clientudid = str(m, "clientudid", null);
                    p.oaid = str(m, "oaid", null);
                    p.reqId = str(m, "reqId", null);
                    if (p.cdid == null) p.cdid = FqProto.uuidV4();
                    if (p.openudid == null) p.openudid = FqProto.randHex(8);
                    if (p.clientudid == null) p.clientudid = FqProto.uuidV4();
                    if (p.oaid == null) p.oaid = FqProto.uuidV4();
                    if (p.reqId == null) p.reqId = FqProto.uuidV4();
                    p.deviceId = J.str(m.get("deviceId"));
                    p.installId = J.str(m.get("installId"));
                    p.ttreq = J.str(m.get("ttreq"));
                    p.storeRegion = J.str(m.get("storeRegion"));
                    p.storeRegionSrc = J.str(m.get("storeRegionSrc"));
                    return p;
                } catch (Exception e) {
                    return null;
                }
            }
            public void save(FqProto.Profile p) {
                StringBuilder sb = new StringBuilder();
                sb.append("{\"cdid\":").append(J.quote(p.cdid));
                sb.append(",\"openudid\":").append(J.quote(p.openudid));
                sb.append(",\"clientudid\":").append(J.quote(p.clientudid));
                sb.append(",\"oaid\":").append(J.quote(p.oaid));
                sb.append(",\"reqId\":").append(J.quote(p.reqId));
                sb.append(",\"deviceId\":").append(J.quote(p.deviceId));
                sb.append(",\"installId\":").append(J.quote(p.installId));
                sb.append(",\"ttreq\":").append(J.quote(p.ttreq));
                sb.append(",\"storeRegion\":").append(J.quote(p.storeRegion));
                sb.append(",\"storeRegionSrc\":").append(J.quote(p.storeRegionSrc));
                sb.append('}');
                prefs.putString("profile", sb.toString());
            }
        };
        client = new FqClient(profileStore, 20000);
    }

    /** 启动时把 APK 里自带的菠萝包正文密文字典读进内存。 */
    private void loadSfDict() {
        InputStream in = null;
        try {
            in = getAssets().open("sfacg_dict.json");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            SfDict.loadJson(new String(bo.toByteArray(), "UTF-8"));
        } catch (Exception e) {
            Dbg.log("sfacg dict load fail: " + e.getMessage());
        } finally {
            if (in != null) try { in.close(); } catch (Exception e) { }
        }
    }

    /** 是否至少有一个「已填地址」的第三方 API（第三方开关也须打开）；推荐第三方 API（菠萝包）启用也算。 */
    public boolean hasUsableProvider() {
        try {
            if (!prefs.getBool("thirdApiOn", false)) return false;
            return anyCustomProvider();
        } catch (Exception e) { }
        return false;
    }

    /** 搜索页默认选谁：官方被关且第三方可用 → 第三方；否则官方。 */
    public boolean useThirdNow() {
        try {
            boolean usable = sfOn() || qqOn() || sqOn() || (prefs.getBool("thirdApiOn", false) && anyCustomProvider());
            if (!usable) return false;
            boolean officialOn = prefs.getBool("officialApiOn", true);
            if (!officialOn) return true;
            return prefs.getBool("useThird", false);
        } catch (Exception e) { return false; }
    }

    /** 是否有填了地址的自定义番茄兼容第三方。 */
    private boolean anyCustomProvider() {
        List<String[]> ps = providers();
        for (String[] p : ps) {
            if (p != null && p.length > 1 && p[1] != null && !p[1].trim().isEmpty()) return true;
        }
        return false;
    }

    /** 推荐第三方 API（菠萝包轻小说 / SFACG）是否启用。 */
    public boolean sfOn() {
        try { return prefs.getBool("sfOn", false); } catch (Exception e) { return false; }
    }

    /** 菠萝包是否已保存登录 Cookie。 */
    public boolean sfLoggedIn() {
        try {
            String c = prefs.getString("sfCookie", "");
            return c != null && !c.trim().isEmpty();
        } catch (Exception e) { return false; }
    }

    /** 菠萝包设备号（大小写统一为大写 UUID）：默认社区公开令牌，免费章节可免登录。 */
    public String sfDeviceId() {
        String d = prefs.getString("sfDeviceId", "");
        if (d == null || d.trim().length() != 36) {
            d = SfClient.DEFAULT_DEVICE_ID;
        }
        return d.trim().toUpperCase();
    }

    /** 菠萝包客户端（搜索/目录/正文）。 */
    public SfClient newSfClient() {
        return new SfClient(SfClient.DEFAULT_BASE, prefs.getString("sfCookie", ""), sfDeviceId());
    }

    /** 推荐第三方：QQ阅读是否启用。 */
    public boolean qqOn() {
        try { return prefs.getBool("qqOn", false); } catch (Exception e) { return false; }
    }

    /** 推荐第三方：QQ阅读是否已保存 Cookie。 */
    public boolean qqLoggedIn() {
        try {
            String c = prefs.getString("qqCookie", "");
            return c != null && !c.trim().isEmpty();
        } catch (Exception e) { return false; }
    }

    public QqClient newQqClient() {
        return new QqClient(prefs.getString("qqCookie", ""));
    }

    /** 推荐第三方：书旗小说是否启用。 */
    public boolean sqOn() {
        try { return prefs.getBool("shuqiOn", false); } catch (Exception e) { return false; }
    }

    public SqClient newSqClient() {
        return new SqClient();
    }

    /**
     * 目录/下载/更新用的客户端：只要官方 API 开关是开的，一律走番茄官方 API（保证下载永远可用）；
     * 只有用户关掉官方 API 且有可用第三方时才走第三方，其余情况回退官方。
     */
    public BookApi newClient() {
        boolean third = false;
        int sel = 0;
        try {
            third = !prefs.getBool("officialApiOn", true) && hasUsableProvider();
            sel = prefs.getInt("apiProvider", 0);
            if (third && (sel == SF_PROVIDER || sel == QQ_PROVIDER || sel == SQ_PROVIDER)) {
                // 下载番茄书时不走菠萝包：用第一条可用的番茄兼容第三方，没有就回退官方
                List<String[]> ps = providers();
                int pick = -1;
                for (int i = 0; i < ps.size(); i++) {
                    if (ps.get(i)[1] != null && !ps.get(i)[1].trim().isEmpty()) { pick = i; break; }
                }
                if (pick < 0) third = false;
                else sel = pick;
            }
        } catch (Exception e) { }
        BookApi c = newClientFor(third, sel);
        Dbg.log("newClient third=" + third + " sel=" + sel + " (downloads)");
        return c;
    }

    /** 按书的来源选客户端：sf_ 菠萝包 / qq_ QQ阅读 / sq_ 书旗，其余走番茄路径。 */
    public BookApi clientForBook(String bookId) {
        if (SfClient.isSfBookId(bookId)) return newSfClient();
        if (QqClient.isQqBookId(bookId)) return newQqClient();
        if (SqClient.isSqBookId(bookId)) return newSqClient();
        return newClient();
    }

    /** 按指定来源建客户端；third 为 true 但第三方未启用/无有效地址时会回退番茄官方 API。 */
    public BookApi newClientFor(boolean third, int providerSel) {
        if (third && providerSel == SF_PROVIDER && sfOn()) {
            return newSfClient();
        }
        if (third && providerSel == QQ_PROVIDER && qqOn()) {
            return newQqClient();
        }
        if (third && providerSel == SQ_PROVIDER && sqOn()) {
            return newSqClient();
        }
        FqClient c = new FqClient(profileStore, 20000);
        try {
            if (third && prefs.getBool("thirdApiOn", false)) {
                List<String[]> ps = providers();
                int sel = providerSel;
                if (sel < 0 || sel >= ps.size()) sel = prefs.getInt("apiProvider", 0);
                if (sel >= 0 && sel < ps.size()) {
                    String base = ps.get(sel)[1];
                    String token = ps.get(sel)[2];
                    if (base != null && !base.trim().isEmpty()) {
                        c.setApiBase(base.trim(), token == null ? "" : token.trim());
                    }
                }
            }
        } catch (Exception e) { /* 配置坏了就继续用番茄官方 API */ }
        return c;
    }

    /** 第三方 API 下拉里「推荐：菠萝包轻小说」的保留编号。 */
    public static final int SF_PROVIDER = -2;
    /** 推荐第三方：QQ阅读的保留编号。 */
    public static final int QQ_PROVIDER = -3;
    /** 推荐第三方：书旗小说的保留编号。 */
    public static final int SQ_PROVIDER = -4;

    /** 是否存在「已启用且填了地址」的第三方 API。 */
    public boolean thirdApiUsable() { return hasUsableProvider(); }

    /** 第三方 API 列表：每项 {name, base, token}（JSON 存在 prefs 的 apiProviders）。 */
    public List<String[]> providers() {
        List<String[]> out = new ArrayList<>();
        try {
            String raw = prefs.getString("apiProviders", "");
            if (raw != null && !raw.trim().isEmpty()) {
                List<Object> arr = J.arr(J.parse(raw));
                for (Object o : arr) {
                    Map<String, Object> m = J.obj(o);
                    String id = J.str(m.get("id"));
                    String base = J.str(m.get("base"));
                    String tok = J.str(m.get("token"));
                    String nm = J.str(m.get("name"));
                    if (nm.isEmpty()) nm = id.isEmpty() ? ("第三方 " + (out.size() + 1)) : id;
                    out.add(new String[]{nm, base, tok, id});
                }
            }
        } catch (Exception e) { }
        // 兼容旧版单条 apiBase/apiToken
        try {
            if (out.isEmpty()) {
                String b = prefs.getString("apiBase", "");
                String t = prefs.getString("apiToken", "");
                if (b != null && !b.trim().isEmpty()) {
                    out.add(new String[]{"旧版第三方 API", b.trim(), t == null ? "" : t.trim(), "legacy"});
                }
            }
        } catch (Exception e) { }
        return out;
    }

    public void saveProviders(List<String[]> ps) {
        List<Object> arr = new ArrayList<>();
        for (int i = 0; i < ps.size(); i++) {
            String[] p = ps.get(i);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.length > 3 && p[3] != null && !p[3].isEmpty() ? p[3] : ("p" + i));
            m.put("name", p[0] == null ? "" : p[0]);
            m.put("base", p[1] == null ? "" : p[1]);
            m.put("token", p[2] == null ? "" : p[2]);
            arr.add(m);
        }
        prefs.putString("apiProviders", J.stringify(arr));
    }

    private static String str(Map<String, Object> m, String k, String def) {
        String v = J.str(m.get(k));
        return v.isEmpty() ? def : v;
    }

    public static File storeDir(Context c) {
        File base = c.getExternalFilesDir(null);
        if (base == null) base = new File(c.getFilesDir(), "books");
        return new File(base, "library");
    }

    public static File exportDir(Context c) {
        File base = c.getExternalFilesDir(null);
        if (base == null) base = c.getFilesDir();
        File d = new File(base, "exports");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** 用户自定义的保存路径；留空或不可写则用默认导出目录。选了系统文件夹时用私有镜像目录，导出后同步过去。 */
    public File saveDir() {
        if (hasSaf()) return exportDir(this);
        try {
            String s = prefs.getString("saveDir", "");
            if (s != null && !s.trim().isEmpty()) {
                File d = new File(s.trim());
                if (!d.exists()) d.mkdirs();
                if (d.isDirectory() && canWrite(d)) return d;
                Dbg.log("saveDir not writable, fallback default: " + s.trim());
            }
        } catch (Exception e) { }
        return exportDir(this);
    }

    /** 目录是否真的可写（写一个探针文件再删掉）。 */
    public static boolean canWrite(File d) {
        if (d == null || !d.isDirectory()) return false;
        File probe = new File(d, ".tomato_write_test");
        try {
            if (probe.exists()) probe.delete();
            boolean ok = probe.createNewFile();
            if (ok) probe.delete();
            return ok;
        } catch (Exception e) {
            return false;
        }
    }

    public boolean hasSaf() {
        try {
            String u = prefs.getString("safTreeUri", "");
            return u != null && !u.trim().isEmpty();
        } catch (Exception e) { return false; }
    }

    public String safDirName() {
        String n = prefs.getString("safDirName", "");
        return n == null || n.isEmpty() ? "所选文件夹" : n;
    }

    /** 把刚导出的文件/文件夹同步进用户用系统选择器选的文件夹。 */
    public void syncToSaf(File f) throws IOException {
        if (!hasSaf() || f == null) return;
        Saf.copyEntryIntoTree(getContentResolver(), Uri.parse(prefs.getString("safTreeUri", "")), f);
    }

    /** 给用户看的导出位置说明。 */
    public String exportedLabel(File f) {
        if (f == null) return "";
        if (hasSaf()) return "「" + safDirName() + "」/" + f.getName();
        return f.getAbsolutePath();
    }

    /** 当前导出位置的一句话描述（用于批量导出的提示）。 */
    public String exportLocationText() {
        if (hasSaf()) return "系统文件夹「" + safDirName() + "」";
        try { return saveDir().getAbsolutePath(); } catch (Exception e) { return exportDir(this).getAbsolutePath(); }
    }

    /** 清除系统文件夹（SAF）选择并释放授权。 */
    public void clearSaf() {
        try {
            String u = prefs.getString("safTreeUri", "");
            if (u != null && !u.trim().isEmpty()) {
                try {
                    getContentResolver().releasePersistableUriPermission(Uri.parse(u),
                            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                } catch (Exception e) { }
            }
        } catch (Exception e) { }
        prefs.putString("safTreeUri", "");
        prefs.putString("safDirName", "");
        prefs.putBool("safActive", false);
    }

    /** 缓存目录当前占用字节数。 */
    public long cacheBytes() {
        long n = 0;
        try {
            n += dirBytes(getCacheDir());
            n += dirBytes(getExternalCacheDir());
        } catch (Exception e) { }
        return n;
    }

    private static long dirBytes(File d) {
        if (d == null || !d.exists()) return 0;
        if (d.isFile()) return d.length();
        long n = 0;
        File[] cs = d.listFiles();
        if (cs != null) for (File c : cs) n += dirBytes(c);
        return n;
    }

    /** 只清理缓存目录里的内容，不碰别的任何东西。 */
    public int clearCache() {
        int n = 0;
        try {
            File[] dirs = new File[]{getCacheDir(), getExternalCacheDir()};
            for (File d : dirs) {
                if (d == null || !d.exists() || !d.isDirectory()) continue;
                File[] cs = d.listFiles();
                if (cs == null) continue;
                for (File c : cs) {
                    if (c.isDirectory()) BookStore.deleteRecursive(c);
                    else c.delete();
                    n++;
                }
            }
        } catch (Exception e) { }
        return n;
    }
}

class Prefs {
    private final SharedPreferences sp;
    Prefs(Context c) { sp = c.getSharedPreferences("tomato_lite", Context.MODE_PRIVATE); }
    String getString(String k, String def) { return sp.getString(k, def); }
    void putString(String k, String v) { sp.edit().putString(k, v).apply(); }
    int getInt(String k, int def) { return sp.getInt(k, def); }
    void putInt(String k, int v) { sp.edit().putInt(k, v).apply(); }
    boolean getBool(String k, boolean def) { return sp.getBoolean(k, def); }
    void putBool(String k, boolean v) { sp.edit().putBoolean(k, v).apply(); }
    long getLong(String k, long def) { return sp.getLong(k, def); }
    void putLong(String k, long v) { sp.edit().putLong(k, v).apply(); }
}
