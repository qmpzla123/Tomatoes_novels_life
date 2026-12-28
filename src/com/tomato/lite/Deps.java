package com.tomato.lite;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** 「补齐依赖文件」用的工具探测与安装（只认真实可执行的结果，不谎报成功）。 */
final class Deps {
    private Deps() {}

    static final String[] DISPLAY = {"Java", "Python", "Node.js", "Git", "BusyBox"};
    static final String[] IDS = {"java", "python", "node", "git", "busybox"};
    static final String[][] BIN_NAMES = {
            {"java"}, {"python3", "python"}, {"node", "nodejs"}, {"git"}, {"busybox"}
    };
    static final String[] TERMUX_PKG = {"openjdk-17", "python", "nodejs", "git", ""};
    static final String[][] VER_ARGS = {
            {"-version"}, {"--version"}, {"--version"}, {"--version"}, {}
    };

    static final class Item {
        public boolean found = false;
        public boolean ok = false;
        public String path = "";
        public String version = "";
    }

    static File binDir(Context c) {
        File d = new File(c.getFilesDir(), "bin");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** 检测顺序：系统目录 → 应用私有 bin → 环境 PATH → Termux 私有目录（通常不可见）。 */
    static Item[] check(Context c) {
        Item[] out = new Item[DISPLAY.length];
        for (int i = 0; i < out.length; i++) {
            Item it = new Item();
            String p = find(c, BIN_NAMES[i]);
            if (p != null) {
                it.found = true;
                it.path = p;
                String r = probe(new File(p), VER_ARGS[i]);
                if (r.startsWith("OK")) {
                    it.ok = true;
                    it.version = r.length() > 3 ? r.substring(3).trim() : "";
                } else {
                    it.version = r;
                }
            }
            out[i] = it;
        }
        return out;
    }

    static String find(Context c, String[] names) {
        List<String> dirs = new ArrayList<String>();
        add(dirs, "/system/bin");
        add(dirs, "/system/xbin");
        add(dirs, "/vendor/bin");
        add(dirs, "/product/bin");
        add(dirs, "/sbin");
        add(dirs, "/usr/bin");
        add(dirs, "/usr/local/bin");
        add(dirs, "/bin");
        try {
            String p = System.getenv("PATH");
            if (p != null) {
                String[] ps = p.split(":");
                for (int i = 0; i < ps.length; i++) add(dirs, ps[i]);
            }
        } catch (Exception e) { }
        try { add(dirs, binDir(c).getAbsolutePath()); } catch (Exception e) { }
        try {
            File e = c.getExternalFilesDir(null);
            if (e != null) add(dirs, new File(e, "bin").getAbsolutePath());
        } catch (Exception e) { }
        try { add(dirs, c.getApplicationInfo().nativeLibraryDir); } catch (Throwable t) { }
        add(dirs, "/data/data/com.termux/files/usr/bin");
        add(dirs, "/data/user/0/com.termux/files/usr/bin");
        for (int i = 0; i < dirs.size(); i++) {
            for (int j = 0; j < names.length; j++) {
                try {
                    File f = new File(dirs.get(i), names[j]);
                    if (f.exists() && f.isFile()) return f.getAbsolutePath();
                } catch (Exception e) { }
            }
        }
        return null;
    }

    private static void add(List<String> l, String d) {
        if (d != null && !d.isEmpty() && !l.contains(d)) l.add(d);
    }

    /** 真跑一次（带 4 秒超时）：返回 "OK: 版本行" 或 "ERR: 原因"。 */
    static String probe(final File bin, String[] args) {
        Process p = null;
        try {
            List<String> cmd = new ArrayList<String>();
            cmd.add(bin.getAbsolutePath());
            if (args != null) for (int i = 0; i < args.length; i++) cmd.add(args[i]);
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            p = pb.start();
            final InputStream in = p.getInputStream();
            final StringBuilder sb = new StringBuilder();
            Thread th = new Thread(new Runnable() {
                public void run() {
                    try {
                        byte[] b = new byte[512];
                        int n;
                        while ((n = in.read(b)) > 0) {
                            if (sb.length() < 600) sb.append(new String(b, 0, n, "UTF-8"));
                            if (sb.length() >= 600) break;
                        }
                    } catch (Exception ignored) { }
                }
            });
            th.setDaemon(true);
            th.start();
            boolean done = false;
            int code = -1;
            long deadline = System.currentTimeMillis() + 4000;
            while (System.currentTimeMillis() < deadline) {
                try {
                    code = p.exitValue();
                    done = true;
                    break;
                } catch (Exception e) {
                    try { Thread.sleep(40); } catch (Exception ie) { break; }
                }
            }
            if (!done) {
                try { p.destroy(); } catch (Exception e) { }
                try { th.join(300); } catch (Exception e) { }
                return "ERR: 运行超时（4 秒）";
            }
            try { th.join(500); } catch (Exception e) { }
            String s = sb.toString().replace("\r", "").trim();
            int nl = s.indexOf('\n');
            String first = nl > 0 ? s.substring(0, nl) : s;
            if (first.length() > 160) first = first.substring(0, 160) + "…";
            if (code == 0) return "OK: " + first;
            return "ERR(" + code + "): " + first;
        } catch (Throwable e) {
            if (p != null) try { p.destroy(); } catch (Exception ie) { }
            String m = e.getMessage();
            return "ERR: " + (m == null ? e.getClass().getSimpleName() : m);
        }
    }

    /** 把随 APK 打包的 BusyBox 释放到应用私有 bin 目录（随后会被真实试跑来验证）。 */
    static File installBusybox(Context c) throws IOException {
        File out = new File(binDir(c), "busybox");
        InputStream in = c.getAssets().open("busybox");
        FileOutputStream fos = new FileOutputStream(out);
        try {
            byte[] buf = new byte[32768];
            int n;
            while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
            fos.flush();
        } finally {
            try { in.close(); } catch (Exception e) { }
            try { fos.close(); } catch (Exception e) { }
        }
        try { out.setExecutable(true, false); } catch (Exception e) { }
        try { out.setReadable(true, false); } catch (Exception e) { }
        return out;
    }
}
