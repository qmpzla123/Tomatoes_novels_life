package com.tomato.lite.core;

import android.content.Context;
import java.io.File;

/** 轻量调试日志：写到下载目录里的 tomato-debug.txt，方便排查（失败静默）。 */
public final class Dbg {
    private static Context ctx;
    private static File logFile;
    private static final Object lock = new Object();

    private Dbg() {}

    public static void init(Context c) { ctx = c; }

    private static File pick() {
        if (logFile != null) return logFile;
        try {
            File f = new File("/sdcard/Download/DSH-Go/tomato-debug.txt");
            logFile = f;
            return f;
        } catch (Exception e) { }
        try {
            if (ctx != null) {
                File d = ctx.getExternalFilesDir(null);
                if (d != null) {
                    logFile = new File(d, "tomato-debug.txt");
                    return logFile;
                }
            }
        } catch (Exception e) { }
        return null;
    }

    /** 过滤掉会让 UTF-8 编码出问题的字符。 */
    private static String safe(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        int n = s.length();
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            if (c == '\n' || c == '\t' || (c >= 0x20 && c < 0xD800) || (c >= 0xE000 && c < 0xFF00)) sb.append(c);
            else sb.append('?');
        }
        return sb.toString();
    }

    public static void log(String msg) {
        synchronized (lock) {
            try {
                File f = pick();
                if (f == null) return;
                String old = "";
                try {
                    if (f.exists()) old = BookStore.readText(f);
                } catch (Exception e) { }
                if (old.length() > 40000) old = old.substring(old.length() - 12000);
                String line = safe(System.currentTimeMillis() + " " + msg) + "\n";
                String all = old + line;
                // 先写临时文件再换名，避免写失败把日志截空
                boolean ok = false;
                try {
                    File tmp = new File(f.getAbsolutePath() + ".tmp");
                    BookStore.writeText(tmp, all);
                    ok = tmp.renameTo(f);
                } catch (Exception e) { }
                if (!ok) {
                    try { BookStore.writeText(f, all); } catch (Exception e) { }
                }
            } catch (Exception e) { }
        }
    }
}
