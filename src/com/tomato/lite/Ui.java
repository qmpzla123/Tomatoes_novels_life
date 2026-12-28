package com.tomato.lite;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Fluent (Win11) 风格：Mica 底色、圆角卡片、Accent 蓝、Pivot 下划线、细描边。 */
final class Ui {
    private Ui() {}

    // ---- Fluent 2 / Win11 light tokens ----
    static int BG = Color.parseColor("#F3F3F3");             // mica 窗底
    static int LAYER = Color.parseColor("#FAFAFA");           // layer 填充
    static int CARD = Color.parseColor("#FFFFFF");
    static int STROKE = Color.parseColor("#E5E5E5");
    static int STROKE_STRONG = Color.parseColor("#D6D6D6");
    static int ACCENT = Color.parseColor("#0067C1");          // win11 accent 蓝
    static int ACCENT_DARK = Color.parseColor("#0059A6");
    static int ACCENT_LIGHT = Color.parseColor("#E8F2FB");
    static int TEXT = Color.parseColor("#1B1B1B");
    static int TEXT2 = Color.parseColor("#5F5F5F");
    static int TEXT3 = Color.parseColor("#8B8B8B");
    static int DANGER = Color.parseColor("#C42B1C");
    static int SUCCESS = Color.parseColor("#0F7B0F");
    static int DIV = Color.parseColor("#EDEDED");

    static boolean dark = false;
    static String accentKey = "blue";
    /** 强调色按钮上的文字颜色（深色主题的浅蓝 accent 上要用深色字）。 */
    static int ON_ACCENT = 0xFFFFFFFF;

    /** 外观主题：浅色（Win11 Light）/ 深色（Win11 Dark）。 */
    static void applyTheme(boolean isDark) {
        applyTheme(isDark, accentKey);
    }

    /** 按设置里的 theme（light / dark / system）算出当前是否使用深色。 */
    static boolean resolveDark(Context c, String mode) {
        if ("dark".equals(mode)) return true;
        if ("light".equals(mode)) return false;
        try {
            int ui = c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
            return ui == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        } catch (Exception e) {
            return false;
        }
    }

    static void applyTheme(boolean isDark, String accent) {
        dark = isDark;
        accentKey = accent == null || accent.isEmpty() ? "blue" : accent;
        if (isDark) {
            BG = Color.parseColor("#1C1C1C");
            LAYER = Color.parseColor("#252525");
            CARD = Color.parseColor("#2B2B2B");
            STROKE = Color.parseColor("#3A3A3A");
            STROKE_STRONG = Color.parseColor("#4A4A4A");
            TEXT = Color.parseColor("#FFFFFF");
            TEXT2 = Color.parseColor("#C8C8C8");
            TEXT3 = Color.parseColor("#9A9A9A");
            DANGER = Color.parseColor("#FF6B5E");
            SUCCESS = Color.parseColor("#6CCB6C");
            DIV = Color.parseColor("#3A3A3A");
            ON_ACCENT = Color.parseColor("#0A1B26");
            if ("teal".equals(accentKey)) {
                ACCENT = Color.parseColor("#3DDAD7"); ACCENT_DARK = Color.parseColor("#66E3E0"); ACCENT_LIGHT = Color.parseColor("#17383A");
            } else if ("green".equals(accentKey)) {
                ACCENT = Color.parseColor("#6CCB6C"); ACCENT_DARK = Color.parseColor("#8CD98C"); ACCENT_LIGHT = Color.parseColor("#1B331B");
            } else if ("purple".equals(accentKey)) {
                ACCENT = Color.parseColor("#B48DE0"); ACCENT_DARK = Color.parseColor("#C6A6EA"); ACCENT_LIGHT = Color.parseColor("#2E2540");
            } else if ("orange".equals(accentKey)) {
                ACCENT = Color.parseColor("#FFA35C"); ACCENT_DARK = Color.parseColor("#FFB77A"); ACCENT_LIGHT = Color.parseColor("#3A2A1C");
            } else if ("red".equals(accentKey)) {
                ACCENT = Color.parseColor("#FF6B5E"); ACCENT_DARK = Color.parseColor("#FF8A7F"); ACCENT_LIGHT = Color.parseColor("#3A1E1B");
            } else {
                ACCENT = Color.parseColor("#4CC2FF"); ACCENT_DARK = Color.parseColor("#6CCBFF"); ACCENT_LIGHT = Color.parseColor("#1E3346");
            }
        } else {
            BG = Color.parseColor("#F3F3F3");
            LAYER = Color.parseColor("#FAFAFA");
            CARD = Color.parseColor("#FFFFFF");
            STROKE = Color.parseColor("#E5E5E5");
            STROKE_STRONG = Color.parseColor("#D6D6D6");
            TEXT = Color.parseColor("#1B1B1B");
            TEXT2 = Color.parseColor("#5F5F5F");
            TEXT3 = Color.parseColor("#8B8B8B");
            DANGER = Color.parseColor("#C42B1C");
            SUCCESS = Color.parseColor("#0F7B0F");
            DIV = Color.parseColor("#EDEDED");
            ON_ACCENT = 0xFFFFFFFF;
            if ("teal".equals(accentKey)) {
                ACCENT = Color.parseColor("#038387"); ACCENT_DARK = Color.parseColor("#026B6E"); ACCENT_LIGHT = Color.parseColor("#E0F2F2");
            } else if ("green".equals(accentKey)) {
                ACCENT = Color.parseColor("#107C10"); ACCENT_DARK = Color.parseColor("#0C650C"); ACCENT_LIGHT = Color.parseColor("#E4F2E4");
            } else if ("purple".equals(accentKey)) {
                ACCENT = Color.parseColor("#8764B8"); ACCENT_DARK = Color.parseColor("#6F50A0"); ACCENT_LIGHT = Color.parseColor("#F0EAF8");
            } else if ("orange".equals(accentKey)) {
                ACCENT = Color.parseColor("#CA5010"); ACCENT_DARK = Color.parseColor("#A8420C"); ACCENT_LIGHT = Color.parseColor("#FBEADF");
            } else if ("red".equals(accentKey)) {
                ACCENT = Color.parseColor("#C42B1C"); ACCENT_DARK = Color.parseColor("#A32216"); ACCENT_LIGHT = Color.parseColor("#FBE5E3");
            } else {
                ACCENT = Color.parseColor("#0067C1"); ACCENT_DARK = Color.parseColor("#0059A6"); ACCENT_LIGHT = Color.parseColor("#E8F2FB");
            }
        }
    }

    /** 主/次按钮背景（跟着主题走，替代静态 drawable，深色下不会白底黑字）。 */
    static GradientDrawable btnBg(Context c, boolean primary) {
        if (primary) return round(ACCENT, 4, c);
        return roundStroke(dark ? Color.parseColor("#2D2D2D") : Color.parseColor("#FFFFFF"),
                dark ? Color.parseColor("#4A4A4A") : Color.parseColor("#D1D1D1"), 4, c);
    }

    static GradientDrawable inputBg(Context c) {
        return roundStroke(dark ? Color.parseColor("#1F1F1F") : Color.parseColor("#FFFFFF"),
                dark ? Color.parseColor("#4A4A4A") : Color.parseColor("#D1D1D1"), 4, c);
    }

    /** Fluent 风格开关（不带文字，随主题着色）。 */
    static android.widget.Switch switchWidget(Context c, boolean checked,
            android.widget.CompoundButton.OnCheckedChangeListener l) {
        android.widget.Switch s = new android.widget.Switch(c);
        s.setChecked(checked);
        try {
            int[][] states = new int[][]{{android.R.attr.state_checked}, new int[]{}};
            s.setThumbTintList(new android.content.res.ColorStateList(states, new int[]{ACCENT, TEXT3}));
            s.setTrackTintList(new android.content.res.ColorStateList(states, new int[]{ACCENT_LIGHT, STROKE_STRONG}));
        } catch (Throwable t) { }
        if (l != null) s.setOnCheckedChangeListener(l);
        return s;
    }

    /** 状态栏 / 导航栏跟随主题。 */
    static void styleWindow(android.app.Activity a) {
        try {
            a.getWindow().setStatusBarColor(BG);
            a.getWindow().setNavigationBarColor(BG);
            View decor = a.getWindow().getDecorView();
            int flags = decor.getSystemUiVisibility();
            if (dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            decor.setSystemUiVisibility(flags);
        } catch (Exception e) { }
    }

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static int sp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, c.getResources().getDisplayMetrics()));
    }

    static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static GradientDrawable round(int color, float radiusDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    static GradientDrawable roundStroke(int color, int stroke, float radiusDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(dp(c, 1), stroke);
        return g;
    }

    static TextView text(Context c, String s, float spSize, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, spSize);
        t.setTextColor(color);
        t.setLineSpacing(0f, 1.2f);
        if (bold) t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        return t;
    }

    /** Title：24 sp。 */
    static TextView title(Context c, String s) {
        return text(c, s, 24, TEXT, true);
    }

    /** Subtitle / card 标题：16 sp。 */
    static TextView h2(Context c, String s) {
        return text(c, s, 16, TEXT, true);
    }

    static TextView body(Context c, String s) {
        return text(c, s, 14, TEXT, false);
    }

    static TextView caption(Context c, String s) {
        return text(c, s, 12, TEXT2, false);
    }

    /** Fluent 卡片：白底、8dp 圆角、1px 描边、16dp 内边距。 */
    static LinearLayout card(Context c) {
        LinearLayout l = col(c);
        l.setBackground(roundStroke(CARD, STROKE, 8, c));
        int p = dp(c, 16);
        l.setPadding(p, dp(c, 14), p, dp(c, 14));
        return l;
    }

    /** Fluent layer 卡片：浅灰填充、不留描边。 */
    static LinearLayout layer(Context c) {
        LinearLayout l = col(c);
        l.setBackground(round(LAYER, 8, c));
        int p = dp(c, 16);
        l.setPadding(p, dp(c, 14), p, dp(c, 14));
        return l;
    }

    /** Fluent "InfoBar"（提示条）：淡 accen 底 + 细描边。 */
    static LinearLayout infoBar(Context c) {
        LinearLayout l = col(c);
        l.setBackground(roundStroke(ACCENT_LIGHT, STROKE, 4, c));
        int p = dp(c, 12);
        l.setPadding(p, dp(c, 10), p, dp(c, 10));
        return l;
    }

    static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    static LinearLayout.LayoutParams lpMargins(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(l, t, r, b);
        return p;
    }

    static View space(Context c, int h) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
        return v;
    }

    static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(DIV);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.5f)));
        v.setLayoutParams(p);
        return v;
    }

    static void margin(LinearLayout.LayoutParams p, Context c, float l, float t, float r, float b) {
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
    }

    /** Fluent-style "InfoBar" pill。 */
    static TextView pill(Context c, String s, int bg, int fg) {
        TextView t = text(c, s, 11, fg, true);
        t.setPadding(dp(c, 8), dp(c, 3), dp(c, 8), dp(c, 3));
        t.setBackground(round(bg, 10, c));
        return t;
    }

    static String human(long n) {
        if (n >= 100000000L) return String.format("%.1f亿", n / 100000000.0);
        if (n >= 10000L) return String.format("%.1f万", n / 10000.0);
        return String.valueOf(n);
    }

    static String duration(long ms) {
        if (ms < 1000) return ms + " ms";
        long s = ms / 1000;
        if (s < 60) return s + " 秒";
        return (s / 60) + " 分 " + (s % 60) + " 秒";
    }
}
