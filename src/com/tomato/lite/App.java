package com.tomato.lite;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;

import com.tomato.lite.core.BookStore;
import com.tomato.lite.core.Dbg;
import com.tomato.lite.core.FqClient;
import com.tomato.lite.core.FqProto;
import com.tomato.lite.core.J;

import java.io.File;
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
        Dbg.init(this);
        Dbg.log("App.onCreate");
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

    public FqClient newClient() {
        FqClient c = new FqClient(profileStore, 20000);
        try {
            String mode = prefs.getString("apiMode", "fanqie");
            if ("third".equals(mode)) {
                String apiBase = prefs.getString("apiBase", "");
                String apiToken = prefs.getString("apiToken", "");
                if (apiBase != null && !apiBase.trim().isEmpty()) {
                    c.setApiBase(apiBase.trim(), apiToken == null ? "" : apiToken.trim());
                }
            }
        } catch (Exception e) { /* 配置坏了就继续用番茄官方 API */ }
        return c;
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

    /** 用户自定义的保存路径；留空则用默认导出目录。 */
    public File saveDir() {
        try {
            String s = prefs.getString("saveDir", "");
            if (s != null && !s.trim().isEmpty()) {
                File d = new File(s.trim());
                if (!d.exists()) d.mkdirs();
                if (d.isDirectory()) return d;
            }
        } catch (Exception e) { }
        return exportDir(this);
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
}
