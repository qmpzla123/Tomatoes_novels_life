package com.tomato.lite.core;

import java.util.HashMap;
import java.util.Map;

/** SFACG 正文单字替换密文字典（来自开源项目 SFNovel-ReaderProject 的分析）。 */
public final class SfDict {
    private static volatile Map<String, String> map = new HashMap<String, String>();

    private SfDict() {}

    public static void loadJson(String json) {
        try {
            Map<String, Object> m = J.obj(J.parse(json));
            Map<String, String> out = new HashMap<String, String>();
            for (Map.Entry<String, Object> e : m.entrySet()) {
                String v = J.str(e.getValue());
                if (e.getKey() != null && e.getKey().length() == 1 && v.length() == 1) {
                    out.put(e.getKey(), v);
                }
            }
            if (!out.isEmpty()) map = out;
            Dbg.log("sfacg dict loaded=" + out.size());
        } catch (Exception e) {
            Dbg.log("sfacg dict load fail " + e.getMessage());
        }
    }

    public static boolean ready() { return !map.isEmpty(); }

    /** 把密文字符逐字映射成明文；字典里没有的字符原样保留。 */
    public static String decode(String text) {
        if (text == null || text.isEmpty()) return "";
        Map<String, String> m = map;
        if (m.isEmpty()) return text;
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            String c = String.valueOf(text.charAt(i));
            String v = m.get(c);
            sb.append(v == null ? c : v);
        }
        return sb.toString();
    }
}
