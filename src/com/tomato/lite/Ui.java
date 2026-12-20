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
    static final int BG = Color.parseColor("#F3F3F3");             // mica 窗底
    static final int LAYER = Color.parseColor("#FAFAFA");           // layer 填充
    static final int CARD = Color.parseColor("#FFFFFF");
    static final int STROKE = Color.parseColor("#E5E5E5");
    static final int STROKE_STRONG = Color.parseColor("#D6D6D6");
    static final int ACCENT = Color.parseColor("#0067C1");          // win11 accen 蓝
    static final int ACCENT_DARK = Color.parseColor("#0059A6");
    static final int ACCENT_LIGHT = Color.parseColor("#E8F2FB");
    static final int TEXT = Color.parseColor("#1B1B1B");
    static final int TEXT2 = Color.parseColor("#5F5F5F");
    static final int TEXT3 = Color.parseColor("#8B8B8B");
    static final int DANGER = Color.parseColor("#C42B1C");
    static final int SUCCESS = Color.parseColor("#0F7B0F");
    static final int DIV = Color.parseColor("#EDEDED");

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
