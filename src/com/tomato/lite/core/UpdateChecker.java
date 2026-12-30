package com.tomato.lite.core;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/** 检查 GitHub Releases 上是否有新版本（只读 GET，无需 token）。 */
public final class UpdateChecker {
    public static final String REPO = "qmpzla123/Tomatoes_novels_life";
    public static final String REPO_URL = "https://github.com/" + REPO;
    public static final String RELEASES_URL = REPO_URL + "/releases";

    public static final class Info {
        public String tag = "", name = "", body = "", url = "", apkUrl = "", publishedAt = "";
    }

    private UpdateChecker() {}

    public static Info latest() throws Exception {
        String url = "https://api.github.com/repos/" + REPO + "/releases/latest";
        Map<String, String> h = new LinkedHashMap<String, String>();
        h.put("Accept", "application/vnd.github+json");
        h.put("User-Agent", "TomatoLite-UpdateCheck");
        FqHttp.Resp r;
        try {
            r = FqHttp.request("GET", url, h, null, 15000);
        } catch (IOException e) {
            throw new Exception("网络错误: " + e.getMessage());
        }
        if (r.code != 200) {
            if (r.code == 404) throw new Exception("仓库还没有发布 Release");
            throw new Exception("GitHub 返回 HTTP " + r.code + (r.code == 403 ? "（可能被限流，稍后再试）" : ""));
        }
        Map<String, Object> root;
        try {
            root = J.obj(J.parse(r.text()));
        } catch (Exception e) {
            throw new Exception("更新信息不是 JSON");
        }
        Info info = new Info();
        info.tag = J.str(root.get("tag_name")).trim();
        info.name = J.str(root.get("name")).trim();
        info.body = J.str(root.get("body"));
        info.url = J.str(root.get("html_url"));
        info.publishedAt = J.str(root.get("published_at"));
        for (Object o : J.arr(root.get("assets"))) {
            Map<String, Object> a = J.obj(o);
            String nm = J.str(a.get("name"));
            if (nm.toLowerCase().endsWith(".apk")) {
                info.apkUrl = J.str(a.get("browser_download_url"));
                break;
            }
        }
        return info;
    }

    /** 从版本名解析数字（1.2.1 → 10201），便于比较。 */
    public static int versionCode(String v) {
        if (v == null) return 0;
        String s = v.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        String[] parts = s.split("[.\\-+]");
        int out = 0;
        for (int i = 0; i < 3 && i < parts.length; i++) {
            int n = 0;
            try { n = Integer.parseInt(parts[i].replaceAll("[^0-9]", "")); } catch (Exception e) { n = 0; }
            out = out * 100 + n;
        }
        return out;
    }
}
