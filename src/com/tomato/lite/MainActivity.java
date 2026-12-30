package com.tomato.lite;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.text.Editable;
import android.text.TextWatcher;

import com.tomato.lite.core.BookApi;
import com.tomato.lite.core.BookStore;
import com.tomato.lite.core.Dbg;
import com.tomato.lite.core.DownloadEngine;
import com.tomato.lite.core.Exporter;
import com.tomato.lite.core.Formats;
import com.tomato.lite.core.FqClient;
import com.tomato.lite.core.Models;
import com.tomato.lite.core.QqClient;
import com.tomato.lite.core.SfClient;
import com.tomato.lite.core.SqClient;
import com.tomato.lite.core.UpdateChecker;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private App app;
    private final ExecutorService io = Executors.newCachedThreadPool();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private LinearLayout tabsRow, content, homeContent, settingsHost, settingsLeft, settingsContent;
    private FrameLayout bodyHost;
    private ScrollView mainScroll, settingsScroll;
    private int tab = 0; // 0 library, 1 search, 2 settings
    private int settingsTab = 0; // 0 基础 1 网络 2 API 3 依赖 4 外观 5 关于
    private boolean settingsHostBuilt = false;
    private final ImageView[] settingsIcons = new ImageView[6];
    private final TextView[] settingsLabels = new TextView[6];
    private final LinearLayout[] settingsTabViews = new LinearLayout[6];
    private TextView[] tabViews = new TextView[3];
    private View[] tabLines = new View[3];
    private boolean busy = false;
    private volatile boolean updating = false;
    private TextView updateStatus;
    private String[][] depsResult;
    private boolean depsLoading = false;
    private long depsCheckedAt = 0;

    private static final int PERMISSON_REQUEST_CODE = 1001;
    private static final int REQUEST_FOLDER_TREE = 4201;

    private static final String[] SETTINGS_FULL = {
            "基础设置与格式", "网络与资源调度", "官方api与第三方api启用", "补齐依赖文件", "外观", "关于"
    };
    private static final String[] SETTINGS_TAB_LABEL = {
            "基础设置\n与格式", "网络与\n资源调度", "官方api\n与第三方\napi启用", "补齐依赖\n文件", "外观", "关于"
    };
    private static final int[] SETTINGS_ICONS = {
            R.drawable.ic_basic, R.drawable.ic_net, R.drawable.ic_api, R.drawable.ic_deps, R.drawable.ic_theme, R.drawable.ic_about
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        app = App.get();
        try {
            Ui.applyTheme(Ui.resolveDark(this, app.prefs.getString("theme", "light")), app.prefs.getString("accent", "blue"));
            Formats.setNameMode(app.prefs.getInt("nameMode", 3));
        } catch (Exception e) { }
        settingsTab = Math.max(0, Math.min(5, app.prefs.getInt("settingsTab", 0)));
        buildFrame();
        int startTab = 0;
        if (savedInstanceState != null) {
            startTab = savedInstanceState.getInt("tab", 0);
            settingsTab = Math.max(0, Math.min(5, savedInstanceState.getInt("settingsTab", settingsTab)));
        } else {
            int restore = app.prefs.getInt("restoreTab", -1);
            if (restore >= 0) {
                startTab = restore;
                settingsTab = Math.max(0, Math.min(5, app.prefs.getInt("restoreSettingsTab", settingsTab)));
            }
        }
        // 切主题时记下的位置只消费一次，避免下次冷启动还停在上次的设置页
        app.prefs.putInt("restoreTab", -1);
        app.prefs.putInt("restoreSettingsTab", -1);
        showTab(startTab);
        requestStartPermissions();
        Ui.styleWindow(this);
        try { autoCheckUpdate(); } catch (Exception e) { }
    }

    /** 打开应用时申请系统权限：访问手机存储 + 网络访问。 */
    private void requestStartPermissions() {
        try {
            requestPermissions(new String[]{
                    "android.permission.WRITE_EXTERNAL_STORAGE",
                    "android.permission.READ_EXTERNAL_STORAGE",
                    "android.permission.INTERNET"
            }, PERMISSON_REQUEST_CODE);
        } catch (Exception e) { }
    }

    private void buildFrame() {
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Ui.BG);

        // Fluent 标题栏：accent 圆角图标块 + 标题 + 副标题
        LinearLayout header = Ui.row(this);
        header.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 6));
        TextView tile = Ui.text(this, "番", 16, Ui.ON_ACCENT, true);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        tile.setBackground(Ui.round(Ui.ACCENT, 8, this));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40));
        tlp.setMargins(0, 0, Ui.dp(this, 12), 0);
        header.addView(tile, tlp);
        LinearLayout hcol = Ui.col(this);
        hcol.addView(Ui.text(this, "番茄下载器", 20, Ui.TEXT, true));
        hcol.addView(Ui.caption(this, "下载 · 导出 TXT / EPUB"));
        header.addView(hcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        root.addView(header);

        // Fluent Pivot 导航：文字 + 选中下划线
        tabsRow = Ui.row(this);
        tabsRow.setPadding(Ui.dp(this, 12), Ui.dp(this, 2), Ui.dp(this, 12), 0);
        String[] names = {"书库", "搜索", "设置"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            LinearLayout tabCol = Ui.col(this);
            tabCol.setGravity(Gravity.CENTER);
            TextView t = Ui.text(this, names[i], 15, Ui.TEXT2, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 4));
            t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showTab(idx); } });
            final View line = new View(this);
            line.setBackgroundColor(Ui.BG);
            line.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(2, Ui.dp(this, 2))));
            tabCol.addView(t);
            tabCol.addView(line);
            tabCol.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showTab(idx); } });
            tabsRow.addView(tabCol, new LinearLayout.LayoutParams(Ui.dp(this, 72), ViewGroup.LayoutParams.WRAP_CONTENT));
            tabViews[i] = t;
            tabLines[i] = line;
        }
        root.addView(tabsRow);

        mainScroll = new ScrollView(this);
        mainScroll.setFillViewport(true);
        homeContent = Ui.col(this);
        LinearLayout scrollBody = Ui.col(this);
        scrollBody.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 24));
        scrollBody.addView(homeContent);
        mainScroll.addView(scrollBody);
        content = homeContent;
        bodyHost = new FrameLayout(this);
        root.addView(bodyHost, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
    }

    private void showTab(int idx) {
        tab = idx;
        for (int i = 0; i < 3; i++) {
            tabViews[i].setTextColor(i == idx ? Ui.TEXT : Ui.TEXT2);
            tabLines[i].setBackgroundColor(i == idx ? Ui.ACCENT : Ui.BG);
        }
        if (bodyHost == null) return;
        bodyHost.removeAllViews();
        if (idx == 0 || idx == 1) {
            content = homeContent;
            content.removeAllViews();
            bodyHost.addView(mainScroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            if (idx == 0) renderLibrary(); else renderSearch();
        } else {
            buildSettingsHost();
            bodyHost.addView(settingsHost, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            content = settingsContent;
            highlightSettingsTabs();
            content.removeAllViews();
            renderSettings();
        }
    }

    /** 设置页外框：左侧竖排选项卡 + 右侧滚动内容。 */
    private void buildSettingsHost() {
        if (settingsHostBuilt) return;
        settingsHostBuilt = true;
        settingsHost = Ui.row(this);
        settingsHost.setBackgroundColor(Ui.BG);

        settingsLeft = Ui.col(this);
        settingsLeft.setBackgroundColor(Ui.LAYER);
        settingsLeft.setPadding(Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10));
        for (int i = 0; i < 6; i++) {
            final int si = i;
            LinearLayout t = Ui.col(this);
            t.setGravity(Gravity.CENTER);
            t.setPadding(Ui.dp(this, 3), Ui.dp(this, 10), Ui.dp(this, 3), Ui.dp(this, 10));
            ImageView iv = new ImageView(this);
            iv.setImageResource(SETTINGS_ICONS[i]);
            int isz = Ui.dp(this, 24);
            t.addView(iv, new LinearLayout.LayoutParams(isz, isz));
            TextView lb = Ui.text(this, SETTINGS_TAB_LABEL[i], 11, Ui.TEXT2, false);
            lb.setGravity(Gravity.CENTER);
            lb.setLineSpacing(0f, 1.15f);
            lb.setPadding(0, Ui.dp(this, 5), 0, 0);
            t.addView(lb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { selectSettingsTab(si); }
            });
            t.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    try {
                        Vibrator vb = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                        if (vb != null && vb.hasVibrator()) vb.vibrate(30);
                    } catch (Exception e) { }
                    final ImageView ic = settingsIcons[si];
                    ic.animate().cancel();
                    ic.setScaleX(1f); ic.setScaleY(1f);
                    ic.animate().scaleX(1.38f).scaleY(1.38f).setDuration(110)
                            .withEndAction(new Runnable() {
                                public void run() {
                                    ic.animate().scaleX(1f).scaleY(1f).setDuration(160).start();
                                }
                            }).start();
                    Toast.makeText(MainActivity.this, SETTINGS_FULL[si], Toast.LENGTH_SHORT).show();
                    Dbg.log("settings tab long-press " + si);
                    return true;
                }
            });
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.setMargins(0, 0, 0, Ui.dp(this, 4));
            settingsLeft.addView(t, tlp);
            settingsIcons[i] = iv;
            settingsLabels[i] = lb;
            settingsTabViews[i] = t;
        }
        ScrollView leftScroll = new ScrollView(this);
        leftScroll.setFillViewport(true);
        leftScroll.setVerticalScrollBarEnabled(false);
        leftScroll.setBackgroundColor(Ui.LAYER);
        leftScroll.addView(settingsLeft, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        settingsHost.addView(leftScroll, new LinearLayout.LayoutParams(Ui.dp(this, 82), ViewGroup.LayoutParams.MATCH_PARENT));

        settingsScroll = new ScrollView(this);
        settingsScroll.setFillViewport(true);
        settingsContent = Ui.col(this);
        settingsContent.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 28));
        settingsScroll.addView(settingsContent);
        settingsHost.addView(settingsScroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
    }

    private void selectSettingsTab(int idx) {
        settingsTab = Math.max(0, Math.min(5, idx));
        app.prefs.putInt("settingsTab", settingsTab);
        content = settingsContent;
        content.removeAllViews();
        highlightSettingsTabs();
        renderSettings();
    }

    private void highlightSettingsTabs() {
        for (int i = 0; i < 6; i++) {
            boolean on = i == settingsTab;
            if (settingsIcons[i] != null) settingsIcons[i].setColorFilter(on ? Ui.ACCENT : Ui.TEXT2);
            if (settingsLabels[i] != null) {
                settingsLabels[i].setTextColor(on ? Ui.TEXT : Ui.TEXT2);
                settingsLabels[i].setTypeface(android.graphics.Typeface.create("sans-serif", on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL));
            }
            if (settingsTabViews[i] != null) {
                if (on) settingsTabViews[i].setBackground(Ui.round(Ui.ACCENT_LIGHT, 8, this));
                else settingsTabViews[i].setBackground(null);
            }
        }
    }

    // ---------- Library ----------
    private void renderLibrary() {
        final List<Models.Catalog> books = app.store.listBooks();
        if (books.isEmpty()) {
            LinearLayout card = Ui.card(this);
            card.addView(Ui.h2(this, "书库还是空的"));
            TextView t = Ui.body(this, "去「搜索」里找一本书，或者在详情页粘贴书号下载。下载后会保存在本机，可导出 TXT / EPUB。");
            t.setPadding(0, Ui.dp(this, 6), 0, 0);
            card.addView(t);
            Button b = primaryButton("去搜索");
            b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showTab(1); } });
            card.addView(Ui.space(this, Ui.dp(this, 8)));
            card.addView(b);
            content.addView(card);
            return;
        }
        updateStatus = Ui.caption(this, updating ? "正在更新…" : "");
        updateStatus.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 6));
        if (!updating) updateStatus.setText("点书卡上的「更新」只补作者新增加的章节，已下载的旧章节不动。");
        content.addView(updateStatus);
        for (final Models.Catalog c : books) {
            int have = app.store.downloadedCount(c);
            String stat;
            if (c.downLoaded > 0 && c.chapters.isEmpty()) {
                stat = "已下载 " + c.downLoaded + " 章"
                        + (c.lastChapter == null || c.lastChapter.isEmpty() ? "" : " · 到「" + c.lastVolume + " · " + c.lastChapter + "」");
            } else {
                stat = "已缓存 " + have + "/" + c.chapters.size() + " 章";
            }
            LinearLayout card = Ui.card(this);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.setMargins(0, Ui.dp(this, 4), 0, Ui.dp(this, 8));
            card.setLayoutParams(clp);
            LinearLayout top = Ui.row(this);
            LinearLayout left = Ui.col(this);
            TextView name = Ui.h2(this, c.book.title);
            name.setSingleLine(true);
            left.addView(name);
            TextView meta = Ui.caption(this, sourceLabel(c.book.bookId) + c.book.author + " · " + c.book.categoryLine() + " · " + stat);
            left.addView(meta);
            top.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView update = Ui.text(this, "更新", 13, Ui.ACCENT, true);
            update.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), 0, Ui.dp(this, 4));
            update.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { checkUpdate(c); } });
            top.addView(update);
            TextView open = Ui.text(this, "打开 ›", 13, Ui.ACCENT, true);
            open.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), 0, Ui.dp(this, 4));
            top.addView(open);
            card.addView(top);
            card.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Intent i = new Intent(MainActivity.this, BookDetailActivity.class);
                    i.putExtra(BookDetailActivity.EXTRA_BOOK_ID, c.book.bookId);
                    startActivity(i);
                }
            });
            content.addView(card);
        }
    }

    /** 更新一本书：拉远端目录 → 按 library 记录只补记录之后的新章 → 追加 TXT → 更新记录。 */
    private void checkUpdate(final Models.Catalog local) {
        if (updating) {
            Toast.makeText(this, "正在更新中，请稍候…", Toast.LENGTH_SHORT).show();
            return;
        }
        if (SfClient.isSfBookId(local.book.bookId) && !app.sfOn()) {
            Toast.makeText(this, "菠萝包书源已关闭，请到设置 → 推荐第三方 API 打开后再更新", Toast.LENGTH_LONG).show();
            return;
        }
        if (QqClient.isQqBookId(local.book.bookId) && !app.qqOn()) {
            Toast.makeText(this, "QQ阅读书源已关闭，请到设置 → 推荐第三方 API 打开后再更新", Toast.LENGTH_LONG).show();
            return;
        }
        if (SqClient.isSqBookId(local.book.bookId) && !app.sqOn()) {
            Toast.makeText(this, "书旗书源已关闭，请到设置 → 推荐第三方 API 打开后再更新", Toast.LENGTH_LONG).show();
            return;
        }
        updating = true;
        if (updateStatus != null) updateStatus.setText("正在检查《" + local.book.title + "》的更新…");
        io.execute(new Runnable() {
            public void run() {
                try {
                    final BookApi client = app.clientForBook(local.book.bookId);
                    final Models.Catalog remote = client.catalog(local.book.bookId);
                    final Models.Catalog merged = BookStore.mergeForUpdate(local, remote);
                    final int markPos = BookStore.markPosition(merged);
                    final int total = merged.chapters.size();
                    final int added = markPos < 0 ? total : Math.max(0, total - (markPos + 1));
                    final Models.Catalog todo = new Models.Catalog();
                    todo.book = merged.book;
                    for (int k = 0; k < total; k++) {
                        if (markPos >= 0 && k <= markPos) continue;
                        if (merged.chapters.get(k).vip) continue;
                        todo.chapters.add(merged.chapters.get(k));
                    }
                    DownloadEngine.Options opt = new DownloadEngine.Options();
                    opt.threads = DownloadEngine.clampThreads(app.prefs.getInt("threads", DownloadEngine.DEFAULT_THREADS));
                    opt.retries = DownloadEngine.DEFAULT_RETRIES;
                    DownloadEngine eng = new DownloadEngine(client, app.store, new DownloadEngine.Listener() {
                        public void onProgress(DownloadEngine.Progress p) { }
                        public void onLog(String message, boolean error) { }
                    });
                    final DownloadEngine.Progress p = todo.chapters.isEmpty() ? null : eng.download(todo, opt);
                    final boolean needyFail = p != null && (p.failed > 0 || p.cancelled);
                    final int todoCount = todo.chapters.size();
                    String exported = "";
                    if (!todo.chapters.isEmpty() && !needyFail) {
                        Formats.setNameMode(app.prefs.getInt("nameMode", 3));
                        final int ind = app.prefs.getBool("indentOn", true) ? Math.max(0, app.prefs.getInt("indentChars", 2)) : 0;
                        final File outDir = app.saveDir();
                        int mask2 = Formats.normalizeMask(app.prefs.getInt("fmtMask", Formats.TXT));
                        StringBuilder nb = new StringBuilder();
                        String syncErr = "";
                        for (int fi = 0; fi < 5; fi++) {
                            int fbit = Formats.bitOf(fi);
                            if ((mask2 & fbit) == 0) continue;
                            File f = Formats.export(fbit, app.store, merged, outDir, ind, markPos + 1);
                            if (nb.length() > 0) nb.append("、");
                            nb.append(f.getName());
                            if (app.hasSaf()) {
                                try { app.syncToSaf(f); }
                                catch (Exception se) { syncErr = "；同步到系统文件夹失败：" + se.getMessage(); Dbg.log("update saf sync fail " + se.getMessage()); }
                            }
                        }
                        exported = nb.toString() + syncErr;
                        int lastPos = app.store.lastDownloadedPos(merged);
                        if (lastPos >= 0) {
                            Models.Chapter last = merged.chapters.get(lastPos);
                            merged.lastVolume = last.volumeName;
                            merged.lastChapter = last.title;
                            merged.lastItemId = last.itemId;
                            merged.downLoaded = app.store.downloadedCount(merged);
                            merged.markedAt = System.currentTimeMillis();
                        }
                        app.store.saveRecord(merged);
                    }
                    final String exp = exported;
                    ui.post(new Runnable() {
                        public void run() {
                            updating = false;
                            String msg;
                            if (added <= 0) {
                                msg = "《" + local.book.title + "》已是最新（没有新增章节）";
                            } else if (todoCount == 0) {
                                msg = "《" + local.book.title + "》新增 " + added + " 章，均为 VIP/需订阅章节，已跳过";
                            } else if (needyFail) {
                                msg = "《" + local.book.title + "》更新中断：新增 " + added + " 章中含有未能读取的章节（失败/需登录/被取消），稍后可再点更新";
                            } else {
                                msg = "《" + local.book.title + "》更新：新增 " + added + " 章（本次读取 " + todoCount + " 章），已导出：" + exp;
                            }
                            content.removeAllViews();
                            renderLibrary();
                            if (updateStatus != null) updateStatus.setText(msg);
                            Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
                        }
                    });
                } catch (final Exception e) {
                    ui.post(new Runnable() {
                        public void run() {
                            updating = false;
                            String msg = "更新失败（已重试 5 次）：" + e.getMessage();
                            content.removeAllViews();
                            renderLibrary();
                            if (updateStatus != null) updateStatus.setText(msg);
                            Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        });
    }

    // ---------- Search ----------
    private ArrayAdapter<String> spinnerAdapter(final List<String> names) {
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, names) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView t = (TextView) (convertView instanceof TextView ? convertView : new TextView(MainActivity.this));
                t.setText(getItem(position));
                t.setTextSize(13);
                t.setTextColor(Ui.TEXT);
                t.setSingleLine(true);
                t.setPadding(Ui.dp(MainActivity.this, 8), Ui.dp(MainActivity.this, 4), Ui.dp(MainActivity.this, 8), Ui.dp(MainActivity.this, 4));
                return t;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView t = (TextView) (convertView instanceof TextView ? convertView : new TextView(MainActivity.this));
                t.setText(getItem(position));
                t.setTextSize(14);
                t.setTextColor(Ui.TEXT);
                t.setBackgroundColor(Ui.CARD);
                t.setPadding(Ui.dp(MainActivity.this, 14), Ui.dp(MainActivity.this, 12), Ui.dp(MainActivity.this, 14), Ui.dp(MainActivity.this, 12));
                return t;
            }
        };
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return ad;
    }

    private void renderSearch() {
        final boolean thirdOn = app.prefs.getBool("thirdApiOn", false);
        final boolean sfOn = app.sfOn();
        final boolean qqOn = app.qqOn();
        final boolean sqOn = app.sqOn();
        final boolean officialOn = app.prefs.getBool("officialApiOn", true);
        final List<String[]> ps = app.providers();
        final List<String> pnames = new ArrayList<String>();
        final List<Integer> pidx = new ArrayList<Integer>();
        if (thirdOn) {
            for (int i = 0; i < ps.size(); i++) {
                if (ps.get(i)[1] != null && !ps.get(i)[1].trim().isEmpty()) {
                    pnames.add(ps.get(i)[0]);
                    pidx.add(i);
                }
            }
        }
        if (sfOn) {
            pnames.add("推荐：菠萝包轻小说");
            pidx.add(App.SF_PROVIDER);
        }
        if (app.qqOn()) {
            pnames.add("推荐：QQ阅读");
            pidx.add(App.QQ_PROVIDER);
        }
        if (app.sqOn()) {
            pnames.add("推荐：书旗小说");
            pidx.add(App.SQ_PROVIDER);
        }
        final boolean thirdUsable = !pnames.isEmpty();
        final boolean[] useThird = {thirdUsable && app.useThirdNow()};
        if (!officialOn && thirdUsable) useThird[0] = true;
        final int[] providerSel = {app.prefs.getInt("apiProvider", 0)};
        if (providerSel[0] == App.SF_PROVIDER && !sfOn) providerSel[0] = 0;
        if (providerSel[0] == App.QQ_PROVIDER && !app.qqOn()) providerSel[0] = 0;
        if (providerSel[0] == App.SQ_PROVIDER && !app.sqOn()) providerSel[0] = 0;
        boolean selOk = false;
        for (int k = 0; k < pidx.size(); k++) if (pidx.get(k) == providerSel[0]) { selOk = true; break; }
        if (!selOk) providerSel[0] = pidx.isEmpty() ? 0 : pidx.get(0);

        // 搜索来源：官方 API / 第三方 API（可同时启用，这里只是本次搜索选择走哪边）
        LinearLayout srcCard = Ui.card(this);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.setMargins(0, 0, 0, Ui.dp(this, 8));
        srcCard.setLayoutParams(clp);
        srcCard.addView(Ui.h2(this, "搜索来源"));
        TextView srcHint = Ui.caption(this, "切换搜索使用的 API 来源；下载与更新按书自动选择来源（番茄走番茄接口，菠萝包/QQ阅读/书旗按书号前缀各走各的）。");
        srcHint.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 6));
        srcCard.addView(srcHint);
        LinearLayout srcRow = Ui.row(this);
        final Button bOfficial = smallButton("官方 API", true);
        final Button bThird = smallButton("第三方 API", false);
        srcRow.addView(bOfficial);
        srcRow.addView(bThird);
        srcCard.addView(srcRow);
        final LinearLayout pRow = Ui.row(this);
        pRow.setPadding(0, Ui.dp(this, 6), 0, 0);
        final Spinner sp = new Spinner(this);
        sp.setBackground(Ui.inputBg(this));
        sp.setPadding(Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2));
        final ArrayAdapter<String> spAd = spinnerAdapter(pnames);
        sp.setAdapter(spAd);
        int selPos = 0;
        for (int k = 0; k < pidx.size(); k++) if (pidx.get(k) == providerSel[0]) { selPos = k; break; }
        sp.setSelection(selPos);
        providerSel[0] = pidx.isEmpty() ? 0 : pidx.get(selPos);
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < pidx.size()) {
                    providerSel[0] = pidx.get(position);
                    app.prefs.putInt("apiProvider", providerSel[0]);
                }
            }
            public void onNothingSelected(AdapterView<?> parent) { }
        });
        if (!pnames.isEmpty()) {
            pRow.addView(sp, new LinearLayout.LayoutParams(0, Ui.dp(this, 42), 1));
        } else {
            pRow.addView(Ui.caption(this, "还没有可用的第三方 API：可在设置里启用「推荐第三方 API（菠萝包）」或添加其他第三方"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        srcCard.addView(pRow);
        final TextView srcNow = Ui.caption(this, "");
        srcNow.setPadding(0, Ui.dp(this, 6), 0, 0);
        srcCard.addView(srcNow);
        content.addView(srcCard);

        final Runnable refreshSrc = new Runnable() {
            public void run() {
                bOfficial.setBackground(Ui.btnBg(MainActivity.this, !useThird[0]));
                bOfficial.setTextColor(!useThird[0] ? Ui.ON_ACCENT : Ui.TEXT);
                bOfficial.setEnabled(officialOn);
                bOfficial.setAlpha(officialOn ? 1f : 0.45f);
                bThird.setBackground(Ui.btnBg(MainActivity.this, useThird[0]));
                bThird.setTextColor(useThird[0] ? Ui.ON_ACCENT : Ui.TEXT);
                bThird.setEnabled(thirdUsable);
                bThird.setAlpha(thirdUsable ? 1f : 0.45f);
                pRow.setVisibility(useThird[0] && !pnames.isEmpty() ? View.VISIBLE : View.GONE);
                String pn = pnames.isEmpty() ? "" : pnames.get(0);
                for (int k = 0; k < pidx.size(); k++) if (pidx.get(k) == providerSel[0]) pn = pnames.get(k);
                srcNow.setText(useThird[0] ? ("本次搜索：" + pn)
                        : (officialOn ? "本次搜索：番茄官方 API" : "官方 API 已在设置里关闭，无法选择官方搜索"));
            }
        };
        refreshSrc.run();
        bOfficial.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (!officialOn) {
                Toast.makeText(MainActivity.this, "官方 API 在设置里已关闭，请到「官方api与第三方api启用」里重新打开", Toast.LENGTH_LONG).show();
                return;
            }
            useThird[0] = false;
            app.prefs.putBool("useThird", false);
            refreshSrc.run();
        } });
        bThird.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (!thirdUsable) {
                Toast.makeText(MainActivity.this, "还没有可用的第三方 API，请到设置里启用推荐第三方或添加地址", Toast.LENGTH_LONG).show();
                return;
            }
            useThird[0] = true;
            app.prefs.putBool("useThird", true);
            refreshSrc.run();
        } });

        LinearLayout bar = Ui.row(this);
        final EditText input = new EditText(this);
        input.setHint("书名 / 作者");
        input.setTextSize(14);
        input.setSingleLine(true);
        input.setTextColor(Ui.TEXT);
        input.setHintTextColor(Ui.TEXT3);
        input.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        input.setBackground(Ui.inputBg(this));
        bar.addView(input, new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1));
        Button go = new Button(this);
        go.setText("搜索");
        go.setAllCaps(false);
        go.setTextSize(14);
        go.setTextColor(Ui.ON_ACCENT);
        go.setBackground(Ui.btnBg(this, true));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(Ui.dp(this, 76), Ui.dp(this, 44));
        glp.setMargins(Ui.dp(this, 8), 0, 0, 0);
        go.setLayoutParams(glp);
        go.setMinWidth(0); go.setMinimumWidth(0); go.setPadding(0, 0, 0, 0);
        bar.addView(go);
        content.addView(bar);

        LinearLayout direct = Ui.row(this);
        direct.setPadding(0, Ui.dp(this, 8), 0, 0);
        TextView hint = Ui.caption(this, "也可以直接按书号下载（番茄书号；sf_ 菠萝包、qq_ QQ阅读、sq_ 书旗）：");
        direct.addView(hint);
        final EditText bid = new EditText(this);
        bid.setHint("book_id / sf_12345 / qq_12345 / sq_12345");
        bid.setTextSize(13);
        bid.setSingleLine(true);
        bid.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        bid.setTextColor(Ui.TEXT);
        bid.setHintTextColor(Ui.TEXT3);
        bid.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
        bid.setBackground(Ui.inputBg(this));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1);
        blp.setMargins(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
        direct.addView(bid, blp);
        final Button go2 = new Button(this);
        go2.setText("打开");
        go2.setAllCaps(false);
        go2.setTextSize(13);
        go2.setTextColor(Ui.ACCENT);
        go2.setBackground(Ui.btnBg(this, false));
        LinearLayout.LayoutParams g2 = new LinearLayout.LayoutParams(Ui.dp(this, 60), Ui.dp(this, 40));
        go2.setLayoutParams(g2);
        go2.setMinWidth(0); go2.setMinimumWidth(0); go2.setPadding(0, 0, 0, 0);
        direct.addView(go2);
        content.addView(direct);
        go2.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String id = bid.getText().toString().trim();
                if (id.isEmpty()) return;
                Intent i = new Intent(MainActivity.this, BookDetailActivity.class);
                i.putExtra(BookDetailActivity.EXTRA_BOOK_ID, id);
                startActivity(i);
            }
        });

        final LinearLayout results = Ui.col(this);
        results.setPadding(0, Ui.dp(this, 10), 0, 0);
        content.addView(results);

        go.setOnClickListener(new View.OnClickListener() {
            public void onClick(final View v) {
                final String q = input.getText().toString().trim();
                if (q.isEmpty() || busy) return;
                busy = true;
                go.setEnabled(false);
                results.removeAllViews();
                results.addView(Ui.caption(MainActivity.this, "搜索中…"));
                final boolean useThirdNow = useThird[0];
                final int pidxNow = providerSel[0];
                io.execute(new Runnable() {
                    public void run() {
                        try {
                            BookApi client = useThirdNow ? app.newClientFor(true, pidxNow) : app.newClientFor(false, 0);
                            final Models.SearchResult sr = client.search(q, 0, 20);
                            for (Models.Book sb : sr.books) if (sb.source == null || sb.source.isEmpty()) sb.source = "fanqie";
                            ui.post(new Runnable() { public void run() {
                                busy = false; go.setEnabled(true);
                                results.removeAllViews();
                                if (sr.books.isEmpty()) results.addView(Ui.caption(MainActivity.this, "没有找到相关书籍"));
                                for (final Models.Book b : sr.books) results.addView(bookCard(b));
                            } });
                        } catch (final Exception e) {
                            ui.post(new Runnable() { public void run() {
                                busy = false; go.setEnabled(true);
                                results.removeAllViews();
                                results.addView(Ui.caption(MainActivity.this, "搜索失败：" + e.getMessage()));
                                Toast.makeText(MainActivity.this, "搜索失败（已重试 5 次）：" + e.getMessage(), Toast.LENGTH_LONG).show();
                            } });
                        }
                    }
                });
            }
        });
    }

    private LinearLayout bookCard(final Models.Book b) {
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, Ui.dp(this, 8));
        card.setLayoutParams(lp);
        card.addView(Ui.h2(this, b.title));
        String meta = sourceLabel(b.bookId) + b.author + " · " + b.categoryLine() + (b.wordCount > 0 ? " · " + Ui.human(b.wordCount) + "字" : "") + (b.finished ? " · 完结" : "");
        card.addView(Ui.caption(this, meta));
        if (b.abstractText != null && !b.abstractText.isEmpty()) {
            TextView a = Ui.caption(this, b.abstractText.length() > 90 ? b.abstractText.substring(0, 90) + "…" : b.abstractText);
            a.setPadding(0, Ui.dp(this, 4), 0, 0);
            card.addView(a);
        }
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 8), 0, 0);
        Button dl = smallButton("查看下载", true);
        dl.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, BookDetailActivity.class);
                i.putExtra(BookDetailActivity.EXTRA_BOOK_ID, b.bookId);
                startActivity(i);
            }
        });
        row.addView(dl);
        card.addView(row);
        return card;
    }

    // ---------- Settings ----------
    /** 按当前 settingsTab 渲染对应的一栏（左侧选项卡选哪栏，右侧就画哪栏）。 */
    private void renderSettings() {
        content.removeAllViews();
        switch (settingsTab) {
            case 0: renderSettingsBasic(); break;
            case 1: renderSettingsNetwork(); break;
            case 2: renderSettingsApi(); break;
            case 3: renderSettingsDeps(); break;
            case 4: renderSettingsAppearance(); break;
            default: renderSettingsAbout(); break;
        }
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 10), 0, 0);
        return lp;
    }

    private AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(this, Ui.dark
                ? android.R.style.Theme_Material_Dialog_Alert : android.R.style.Theme_Material_Light_Dialog_Alert);
    }

    private void rerenderSettings() {
        content.removeAllViews();
        renderSettings();
    }

    // ---- 0. 基础设置与格式 ----
    private void renderSettingsBasic() {
        LinearLayout.LayoutParams cardLp = cardLp();

        // 保存路径
        LinearLayout cPath = Ui.card(this);
        cPath.setLayoutParams(cardLp);
        cPath.addView(Ui.h2(this, "保存路径"));
        TextView pd1 = Ui.caption(this, "导出的 TXT / EPUB / PDF / DOCX 保存到这里。默认路径：\n" + App.exportDir(this).getAbsolutePath());
        pd1.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 6));
        cPath.addView(pd1);
        final boolean saf = app.hasSaf();
        String curPath = app.prefs.getString("saveDir", "");
        String shownPath;
        boolean prefUnwritable = false;
        if (saf) shownPath = "系统文件夹「" + app.safDirName() + "」（导出后自动同步进该文件夹）";
        else if (curPath == null || curPath.trim().isEmpty()) shownPath = "默认（" + App.exportDir(this).getAbsolutePath() + "）";
        else {
            File pd = new File(curPath.trim());
            if (pd.isDirectory() && App.canWrite(pd)) shownPath = curPath.trim();
            else { shownPath = "默认（" + App.exportDir(this).getAbsolutePath() + "）"; prefUnwritable = true; }
        }
        TextView pd2 = Ui.caption(this, "当前：" + shownPath + (prefUnwritable ? "\n（自定义的路径不可写，已回退默认目录；可用「选择文件夹」授权一个文件夹）" : ""));
        pd2.setPadding(0, 0, 0, Ui.dp(this, 6));
        cPath.addView(pd2);
        LinearLayout pRow = Ui.row(this);
        final EditText pathInput = new EditText(this);
        pathInput.setHint("输入新的保存路径");
        pathInput.setTextSize(13);
        pathInput.setSingleLine(true);
        pathInput.setTextColor(Ui.TEXT);
        pathInput.setHintTextColor(Ui.TEXT3);
        pathInput.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
        pathInput.setBackground(Ui.inputBg(this));
        if (!saf && curPath != null && !curPath.trim().isEmpty()) pathInput.setText(curPath.trim());
        pRow.addView(pathInput, new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1));
        Button savePathBtn = smallButton("保存路径", true);
        savePathBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            String v2 = pathInput.getText().toString().trim();
            Dbg.log("click savePath text=[" + v2 + "]");
            if (v2.isEmpty()) {
                app.prefs.putString("saveDir", "");
                if (app.hasSaf()) app.clearSaf();
                Toast.makeText(MainActivity.this, "已恢复默认保存路径：" + App.exportDir(MainActivity.this).getAbsolutePath(), Toast.LENGTH_LONG).show();
            } else {
                File nd = new File(v2);
                if (!nd.exists()) nd.mkdirs();
                if (!nd.isDirectory()) {
                    Toast.makeText(MainActivity.this, "这个路径不是文件夹，未保存", Toast.LENGTH_LONG).show();
                    return;
                }
                if (!App.canWrite(nd)) {
                    Toast.makeText(MainActivity.this, "这个文件夹不可写，请换一个或点「选择文件夹」", Toast.LENGTH_LONG).show();
                    return;
                }
                app.prefs.putString("saveDir", v2);
                if (app.hasSaf()) app.clearSaf();
                Toast.makeText(MainActivity.this, "保存路径已保存", Toast.LENGTH_SHORT).show();
            }
            rerenderSettings();
        } });
        pRow.addView(savePathBtn);
        cPath.addView(pRow);
        LinearLayout pRow2 = Ui.row(this);
        pRow2.setPadding(0, Ui.dp(this, 8), 0, 0);
        Button defaultPathBtn = smallButton("恢复默认路径", false);
        defaultPathBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            app.prefs.putString("saveDir", "");
            if (app.hasSaf()) app.clearSaf();
            Dbg.log("restore default saveDir");
            Toast.makeText(MainActivity.this, "已恢复默认路径：" + App.exportDir(MainActivity.this).getAbsolutePath(), Toast.LENGTH_LONG).show();
            rerenderSettings();
        } });
        pRow2.addView(defaultPathBtn);
        Button pickFolderBtn = smallButton("选择文件夹", false);
        pickFolderBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            try {
                Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                startActivityForResult(it, REQUEST_FOLDER_TREE);
            } catch (Exception e) {
                Toast.makeText(MainActivity.this, "系统文件选择器不可用：" + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        } });
        pRow2.addView(pickFolderBtn);
        if (saf) {
            Button clearSafBtn = smallButton("取消系统文件夹", false);
            clearSafBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                app.clearSaf();
                rerenderSettings();
            } });
            pRow2.addView(clearSafBtn);
        }
        cPath.addView(pRow2);
        content.addView(cPath);

        // 导出格式（单选）
        LinearLayout cFmt = Ui.card(this);
        cFmt.setLayoutParams(cardLp);
        cFmt.addView(Ui.h2(this, "导出格式"));
        TextView fd1 = Ui.caption(this, "下载完成后自动导出的格式。单选：只能且至少选一个；点其他格式会直接切过去。");
        fd1.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 8));
        cFmt.addView(fd1);
        final int fmtMask = Formats.normalizeMask(app.prefs.getInt("fmtMask", Formats.TXT));
        if (fmtMask != app.prefs.getInt("fmtMask", Formats.TXT)) app.prefs.putInt("fmtMask", fmtMask);
        for (int fi = 0; fi < 5; fi++) {
            final int fidx = fi;
            final int fbit = Formats.bitOf(fi);
            final boolean on = (fmtMask & fbit) != 0;
            LinearLayout fr = Ui.row(this);
            fr.setPadding(Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 2), Ui.dp(this, 8));
            TextView fmk = Ui.text(this, on ? "●" : "○", 16, on ? Ui.ACCENT : Ui.TEXT3, true);
            fr.addView(fmk);
            LinearLayout fcol = Ui.col(this);
            fcol.addView(Ui.text(this, Formats.NAMES[fi], 15, Ui.TEXT, true));
            fcol.addView(Ui.caption(this, Formats.DISCS[fi]));
            fr.addView(fcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            fr.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                if ((app.prefs.getInt("fmtMask", Formats.TXT) & fbit) == 0) {
                    app.prefs.putInt("fmtMask", Formats.singleMask(fidx));
                    Dbg.log("select fmt " + Formats.NAMES[fidx] + " -> " + app.prefs.getInt("fmtMask", Formats.TXT));
                    rerenderSettings();
                }
            } });
            cFmt.addView(fr);
            if (fi < 4) cFmt.addView(Ui.divider(this));
        }
        TextView fdNote = Ui.caption(this, "当前选择：" + Formats.NAMES[0]);
        for (int fi = 0; fi < 5; fi++) {
            if ((fmtMask & Formats.bitOf(fi)) != 0) { fdNote.setText("当前选择：" + Formats.NAMES[fi]); break; }
        }
        fdNote.setPadding(0, Ui.dp(this, 6), 0, 0);
        cFmt.addView(fdNote);
        content.addView(cFmt);

        // 首行缩进
        LinearLayout cInd = Ui.card(this);
        cInd.setLayoutParams(cardLp);
        cInd.addView(Ui.h2(this, "首行缩进"));
        final boolean indOn = app.prefs.getBool("indentOn", true);
        final int indNow = Math.max(1, Math.min(8, app.prefs.getInt("indentChars", 2)));
        LinearLayout indHead = Ui.row(this);
        indHead.setPadding(0, Ui.dp(this, 4), 0, 0);
        LinearLayout indTxt = Ui.col(this);
        indTxt.addView(Ui.body(this, "导出正文时每段开头缩进"));
        indTxt.addView(Ui.caption(this, "TXT / EPUB / PDF / DOCX 都生效"));
        indHead.addView(indTxt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final Switch indSw = Ui.switchWidget(this, indOn, null);
        final boolean[] indGuard = {false};
        indSw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean v) {
                if (indGuard[0]) return;
                app.prefs.putBool("indentOn", v);
                rerenderSettings();
            }
        });
        indHead.addView(indSw);
        indHead.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { indSw.performClick(); } });
        cInd.addView(indHead);
        if (indOn) {
            LinearLayout indRow = Ui.row(this);
            indRow.setPadding(0, Ui.dp(this, 8), 0, 0);
            Button indMinus = smallButton("−", false);
            indMinus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                app.prefs.putInt("indentChars", Math.max(1, app.prefs.getInt("indentChars", 2) - 1));
                rerenderSettings();
            } });
            Button indPlus = smallButton("+", false);
            indPlus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                app.prefs.putInt("indentChars", Math.min(8, app.prefs.getInt("indentChars", 2) + 1));
                rerenderSettings();
            } });
            indRow.addView(indMinus);
            TextView val = Ui.text(this, indNow + " 格", 15, Ui.TEXT, true);
            val.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
            indRow.addView(val);
            indRow.addView(indPlus);
            cInd.addView(indRow);
        }
        content.addView(cInd);

        // 默认书名
        LinearLayout cName = Ui.card(this);
        cName.setLayoutParams(cardLp);
        cName.addView(Ui.h2(this, "默认书名"));
        TextView nd = Ui.caption(this, "导出文件与「散装」文件夹用哪种名字。");
        nd.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 8));
        cName.addView(nd);
        final int nameMode = Math.max(0, Math.min(3, app.prefs.getInt("nameMode", 3)));
        for (int mi = 0; mi < Formats.NAME_MODES.length; mi++) {
            final int midx = mi;
            final boolean on = midx == nameMode;
            LinearLayout nr = Ui.row(this);
            nr.setPadding(Ui.dp(this, 2), Ui.dp(this, 9), Ui.dp(this, 2), Ui.dp(this, 9));
            nr.addView(Ui.text(this, on ? "●" : "○", 16, on ? Ui.ACCENT : Ui.TEXT3, true));
            LinearLayout ncol = Ui.col(this);
            ncol.addView(Ui.text(this, Formats.NAME_MODES[mi], 15, Ui.TEXT, true));
            ncol.addView(Ui.caption(this, "示例：" + exampleName(mi)));
            nr.addView(ncol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            nr.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                app.prefs.putInt("nameMode", midx);
                Formats.setNameMode(midx);
                Dbg.log("select nameMode " + midx);
                rerenderSettings();
            } });
            cName.addView(nr);
            if (mi < Formats.NAME_MODES.length - 1) cName.addView(Ui.divider(this));
        }
        content.addView(cName);

        // 自动清理缓存
        LinearLayout cCache = Ui.card(this);
        cCache.setLayoutParams(cardLp);
        cCache.addView(Ui.h2(this, "自动清理缓存"));
        final boolean autoCleanCh = app.prefs.getBool("autoCleanChapters", true);
        LinearLayout acHead = Ui.row(this);
        acHead.setPadding(0, Ui.dp(this, 4), 0, 0);
        LinearLayout acCol = Ui.col(this);
        acCol.addView(Ui.body(this, "下载完成后自动清理分章缓存"));
        acCol.addView(Ui.caption(this, autoCleanCh
                ? "已开启：先自动导出，再删掉 library/<书号>/chapters 下的分章文件（book.json 与导出文件不动）"
                : "已关闭：保留 library 里的分章文件"));
        acHead.addView(acCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Switch acSw = Ui.switchWidget(this, autoCleanCh, null);
        acSw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean v) {
                app.prefs.putBool("autoCleanChapters", v);
                rerenderSettings();
            }
        });
        acHead.addView(acSw);
        acHead.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { acSw.performClick(); } });
        cCache.addView(acHead);
        LinearLayout cacheRow = Ui.row(this);
        cacheRow.setPadding(0, Ui.dp(this, 8), 0, 0);
        final TextView cacheInfo = Ui.caption(this, "临时缓存：" + Ui.human(app.cacheBytes() / 1024) + " KB");
        cacheRow.addView(cacheInfo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button clearCacheBtn = smallButton("立即清理缓存", false);
        clearCacheBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            final int n = app.clearCache();
            Toast.makeText(MainActivity.this, "已清理 " + n + " 项缓存", Toast.LENGTH_SHORT).show();
            rerenderSettings();
        } });
        cacheRow.addView(clearCacheBtn);
        cCache.addView(cacheRow);
        content.addView(cCache);
    }

    private String exampleName(int mode) {
        Models.Catalog c = new Models.Catalog();
        Models.Book b = new Models.Book();
        b.bookId = "7123456789";
        b.title = "示例书名";
        b.author = "示例作者";
        c.book = b;
        return Formats.bookBaseFor(c, mode) + ".txt";
    }

    // ---- 1. 网络与资源调度 ----
    private void renderSettingsNetwork() {
        LinearLayout.LayoutParams cardLp = cardLp();
        LinearLayout c1 = Ui.card(this);
        c1.setLayoutParams(cardLp);
        c1.addView(Ui.h2(this, "并行下载线程"));
        TextView d1 = Ui.caption(this, "默认 8，最高 64；越多越快，也越易触发风控。改完对下一次下载生效。");
        d1.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 6));
        c1.addView(d1);
        LinearLayout row = Ui.row(this);
        final int[] threads = {app.prefs.getInt("threads", DownloadEngine.DEFAULT_THREADS)};
        if (threads[0] < 1) threads[0] = DownloadEngine.DEFAULT_THREADS;
        if (threads[0] > DownloadEngine.MAX_THREADS) threads[0] = DownloadEngine.MAX_THREADS;
        final TextView val = Ui.text(this, threads[0] + " 线程", 15, Ui.TEXT, true);
        val.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        Button minus = smallButton("−", false);
        Button plus = smallButton("+", false);
        minus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            threads[0] = Math.max(1, threads[0] - (threads[0] > 16 ? 4 : 1));
            val.setText(threads[0] + " 线程"); app.prefs.putInt("threads", threads[0]);
        } });
        plus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            threads[0] = Math.min(DownloadEngine.MAX_THREADS, threads[0] + (threads[0] >= 16 ? 4 : 1));
            val.setText(threads[0] + " 线程"); app.prefs.putInt("threads", threads[0]);
        } });
        row.addView(minus);
        row.addView(val);
        row.addView(plus);
        c1.addView(row);
        content.addView(c1);

        LinearLayout c2 = Ui.card(this);
        c2.setLayoutParams(cardLp);
        c2.addView(Ui.h2(this, "调度说明"));
        TextView t = Ui.body(this, "• 下载引擎按线程数并发抓取章节，失败自动重试，最多 5 次。\n• 线程数过高更容易被网关限流，建议 4–16。\n• 搜索与目录请求不受线程数影响。");
        t.setPadding(0, Ui.dp(this, 6), 0, 0);
        c2.addView(t);
        content.addView(c2);
    }

    // ---- 2. 官方 API 与第三方 API ----
    private void renderSettingsApi() {
        LinearLayout.LayoutParams cardLp = cardLp();
        final boolean officialOn = app.prefs.getBool("officialApiOn", true);
        final boolean thirdOn = app.prefs.getBool("thirdApiOn", false);
        final List<String[]> ps = app.providers();
        int selIdx = app.prefs.getInt("apiProvider", 0);
        if (selIdx < 0 || selIdx >= ps.size()) selIdx = 0;

        LinearLayout cSwi = Ui.card(this);
        cSwi.setLayoutParams(cardLp);
        cSwi.addView(Ui.h2(this, "API 启用"));
        TextView swd = Ui.caption(this, "两个开关相互独立，可以同时开启。下载与更新默认走番茄官方 API；官方 API 始终可用。");
        swd.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 6));
        cSwi.addView(swd);

        LinearLayout offRow = Ui.row(this);
        offRow.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        LinearLayout offCol = Ui.col(this);
        offCol.addView(Ui.text(this, "番茄官方 API", 15, Ui.TEXT, true));
        offCol.addView(Ui.caption(this, officialOn ? "已启用（推荐保持开启）" : "已关闭：只有第三方 API 可用时才会走第三方"));
        offRow.addView(offCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final Switch swOff = Ui.switchWidget(this, officialOn, null);
        final boolean[] offGuard = {false};
        swOff.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean v) {
                if (offGuard[0]) return;
                if (!v && !app.hasUsableProvider()) {
                    offGuard[0] = true;
                    b.setChecked(true);
                    offGuard[0] = false;
                    dialog().setTitle("官方 API 不能关闭")
                            .setMessage("还没有可用的番茄兼容第三方 API（需打开第三方开关并至少填一个地址；「推荐第三方 API」菠萝包与番茄接口不兼容，不能替代）。\n关闭官方 API 后将无法搜索和下载番茄书，所以这次保持不变。")
                            .setPositiveButton("知道了", null).show();
                    return;
                }
                app.prefs.putBool("officialApiOn", v);
                Dbg.log("officialApiOn=" + v);
                rerenderSettings();
            }
        });
        offRow.addView(swOff);
        offRow.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { swOff.performClick(); } });
        cSwi.addView(offRow);
        cSwi.addView(Ui.divider(this));

        LinearLayout thirdRow = Ui.row(this);
        thirdRow.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        LinearLayout thirdCol = Ui.col(this);
        thirdCol.addView(Ui.text(this, "第三方 API", 15, Ui.TEXT, true));
        thirdCol.addView(Ui.caption(this, thirdOn ? "已启用" : "已关闭"));
        thirdRow.addView(thirdCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final Switch swThird = Ui.switchWidget(this, thirdOn, null);
        final boolean[] thirdGuard = {false};
        swThird.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean v) {
                if (thirdGuard[0]) return;
                if (!v && !app.prefs.getBool("officialApiOn", true)) {
                    thirdGuard[0] = true;
                    b.setChecked(true);
                    thirdGuard[0] = false;
                    dialog().setTitle("不能关闭第三方 API")
                            .setMessage("官方 API 已关闭，番茄书需要至少一个可用的第三方 API。请先重新打开官方 API。")
                            .setPositiveButton("知道了", null).show();
                    return;
                }
                if (v) {
                    dialog().setTitle("启用第三方 API？")
                            .setMessage("第三方 API 不是番茄官方服务，地址和令牌由你自行填写与负责。\n请只使用来源可信的接口；官方 API 会保持可用，不会因此失效。")
                            .setPositiveButton("启用", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    app.prefs.putBool("thirdApiOn", true);
                                    Dbg.log("thirdApiOn=true");
                                    rerenderSettings();
                                }
                            })
                            .setNegativeButton("取消", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    thirdGuard[0] = true;
                                    swThird.setChecked(false);
                                    thirdGuard[0] = false;
                                }
                            }).show();
                } else {
                    app.prefs.putBool("thirdApiOn", false);
                    Dbg.log("thirdApiOn=false");
                    rerenderSettings();
                }
            }
        });
        thirdRow.addView(swThird);
        thirdRow.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { swThird.performClick(); } });
        cSwi.addView(thirdRow);
        content.addView(cSwi);

        // 推荐第三方 API（菠萝包轻小说 / QQ阅读 / 书旗小说）
        LinearLayout sfHead = Ui.card(this);
        sfHead.setLayoutParams(cardLp);
        sfHead.addView(Ui.h2(this, "推荐第三方 API"));
        TextView sfHeadCap = Ui.caption(this, "以下书源来自社区开源项目整理的接口（非官方开放接口），与上面的番茄兼容第三方相互独立；书号各自加前缀（sf_ / qq_ / sq_），互不混用。");
        sfHeadCap.setPadding(0, Ui.dp(this, 4), 0, 0);
        sfHead.addView(sfHeadCap);
        content.addView(sfHead);
        content.addView(buildSfRecommendedCard(cardLp));
        content.addView(buildQqRecommendedCard(cardLp));
        content.addView(buildSqRecommendedCard(cardLp));

        // 第三方 API 列表
        LinearLayout cList = Ui.card(this);
        cList.setLayoutParams(cardLp);
        cList.addView(Ui.h2(this, "第三方 API 列表"));
        TextView ld = Ui.caption(this, "需兼容番茄同一套接口路径（/reading/...），地址填域名前缀即可。");
        ld.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 8));
        cList.addView(ld);
        if (!thirdOn) {
            TextView hint = Ui.caption(this, "第三方 API 未启用：上面的开关打开后，列表与搜索页的第三方选项才可使用。");
            hint.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
            cList.addView(hint);
        }
        if (ps.isEmpty()) {
            TextView none = Ui.caption(this, "还没有第三方 API，点下面「添加第三方 API」新建一条。");
            none.setPadding(0, 0, 0, Ui.dp(this, 6));
            cList.addView(none);
        }
        for (int i = 0; i < ps.size(); i++) {
            final int idx = i;
            final String[] pr = ps.get(i);
            final boolean selected = thirdOn && idx == selIdx;
            LinearLayout row = Ui.row(this);
            row.setPadding(Ui.dp(this, 2), Ui.dp(this, 9), Ui.dp(this, 2), Ui.dp(this, 9));
            TextView mk = Ui.text(this, selected ? "●" : "○", 16, selected ? Ui.ACCENT : Ui.TEXT3, true);
            row.addView(mk);
            LinearLayout col = Ui.col(this);
            col.addView(Ui.text(this, pr[0] + (selected ? "（当前）" : ""), 15, Ui.TEXT, true));
            col.addView(Ui.caption(this, pr[1] + (pr[2] != null && !pr[2].isEmpty() ? "  ·  已填令牌" : "  ·  无令牌")));
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                if (!app.prefs.getBool("thirdApiOn", false)) {
                    Toast.makeText(MainActivity.this, "请先打开第三方 API 开关", Toast.LENGTH_SHORT).show();
                    return;
                }
                app.prefs.putInt("apiProvider", idx);
                rerenderSettings();
            } });
            TextView edit = Ui.text(this, "编辑", 13, Ui.ACCENT, true);
            edit.setPadding(Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
            edit.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { editProviderDialog(idx, ps); } });
            row.addView(edit);
            TextView del = Ui.text(this, "删除", 13, Ui.DANGER, true);
            del.setPadding(Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 2), Ui.dp(this, 4));
            del.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                dialog().setTitle("删除第三方 API")
                        .setMessage("删除「" + ps.get(idx)[0] + "」？")
                        .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                List<String[]> list = app.providers();
                                if (idx >= 0 && idx < list.size()) list.remove(idx);
                                app.saveProviders(list);
                                int cur = app.prefs.getInt("apiProvider", 0);
                                if (cur >= list.size()) cur = Math.max(0, list.size() - 1);
                                app.prefs.putInt("apiProvider", cur);
                                boolean stillUsable = false;
                                for (int k = 0; k < list.size(); k++) {
                                    if (list.get(k)[1] != null && !list.get(k)[1].trim().isEmpty()) stillUsable = true;
                                }
                                if (!stillUsable && !app.prefs.getBool("officialApiOn", true)) {
                                    app.prefs.putBool("officialApiOn", true);
                                    Toast.makeText(MainActivity.this, "已没有可用的第三方 API，已自动重新开启官方 API", Toast.LENGTH_LONG).show();
                                }
                                rerenderSettings();
                            }
                        })
                        .setNegativeButton("取消", null).show();
            } });
            row.addView(del);
            cList.addView(row);
            if (i < ps.size() - 1) cList.addView(Ui.divider(this));
        }
        Button addBtn = smallButton("添加第三方 API", true);
        LinearLayout addRow = Ui.row(this);
        addRow.setPadding(0, Ui.dp(this, 8), 0, 0);
        addRow.addView(addBtn);
        addBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { editProviderDialog(-1, ps); } });
        cList.addView(addRow);
        content.addView(cList);

        LinearLayout cNote = Ui.card(this);
        cNote.setLayoutParams(cardLp);
        cNote.addView(Ui.h2(this, "说明"));
        TextView t = Ui.body(this, "• 下载与更新默认始终走番茄官方 API；关闭官方 API 需要先有可用的第三方 API。\n• 搜索页可切换本次搜索用「官方 / 第三方」并选择具体某个第三方 API。\n• 推荐第三方（菠萝包 / QQ阅读 / 书旗）的书按书号前缀自动走各自书源，其余书仍走番茄路径，互不干扰。\n• 配置损坏或第三方地址为空时会自动回退番茄官方 API，不会导致下不了书。");
        t.setPadding(0, Ui.dp(this, 6), 0, 0);
        cNote.addView(t);
        content.addView(cNote);
    }

    /** 「推荐第三方 API」区域：菠萝包轻小说（SFACG）开关、登录状态与登录入口。 */
    private LinearLayout buildSfRecommendedCard(LinearLayout.LayoutParams cardLp) {
        final boolean sfOn = app.sfOn();
        final boolean logged = app.sfLoggedIn();
        LinearLayout card = Ui.card(this);
        card.setLayoutParams(cardLp);
        LinearLayout head = Ui.row(this);
        LinearLayout hcol = Ui.col(this);
        hcol.addView(Ui.h2(this, "菠萝包轻小说（推荐第三方 · 可选）"));
        hcol.addView(Ui.caption(this, "来自开源项目整理的 App 接口（SFACG）：免费章节可直接读，VIP 章节需已购买账号。"));
        head.addView(hcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        head.addView(Ui.pill(this, sfOn ? "已启用" : "未启用",
                sfOn ? Ui.ACCENT_LIGHT : Ui.LAYER, sfOn ? Ui.ACCENT : Ui.TEXT2));
        card.addView(head);

        LinearLayout sfRow = Ui.row(this);
        sfRow.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 8));
        LinearLayout sfcol = Ui.col(this);
        sfcol.addView(Ui.text(this, "菠萝包轻小说（SFACG）", 15, Ui.TEXT, true));
        sfcol.addView(Ui.caption(this, "免费章节可直接读；VIP/需订阅章节需要已购买该章的菠萝包账号，未购买的会自动跳过。"));
        sfRow.addView(sfcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final Switch swSf = Ui.switchWidget(this, sfOn, null);
        final boolean[] sfGuard = {false};
        swSf.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, final boolean v) {
                if (sfGuard[0]) return;
                if (v) {
                    dialog().setTitle("启用推荐第三方 API？")
                            .setMessage("菠萝包轻小说是非官方的第三方书源（由开源项目逆向的 App 接口适配而来）。\n"
                                    + "• 仅用于读取你有权限访问的公开/已订阅章节，不提供付费章节解锁；未订阅章节会返回 403。\n"
                                    + "• 免费章节可直接读取；VIP 章节需要登录已购买的账号（不会绕过付费）。\n"
                                    + "• 使用第三方接口可能触发账号风控，是否使用由你自行判断。\n"
                                    + "• 番茄官方 API 不受影响。")
                            .setPositiveButton("启用", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    app.prefs.putBool("sfOn", true);
                                    Dbg.log("sfOn=true");
                                    rerenderSettings();
                                }
                            })
                            .setNegativeButton("取消", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    sfGuard[0] = true;
                                    swSf.setChecked(false);
                                    sfGuard[0] = false;
                                }
                            }).show();
                } else {
                    app.prefs.putBool("sfOn", false);
                    if (app.prefs.getInt("apiProvider", 0) == App.SF_PROVIDER) app.prefs.putInt("apiProvider", 0);
                    Dbg.log("sfOn=false");
                    rerenderSettings();
                }
            }
        });
        sfRow.addView(swSf);
        sfRow.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { swSf.performClick(); } });
        card.addView(sfRow);
        card.addView(Ui.divider(this));

        LinearLayout statusRow = Ui.row(this);
        statusRow.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 4));
        statusRow.addView(Ui.caption(this, "登录状态："));
        statusRow.addView(Ui.pill(this, logged ? "已保存 Cookie" : "未登录",
                logged ? Ui.ACCENT_LIGHT : Ui.LAYER, logged ? Ui.SUCCESS : Ui.TEXT2));
        if (logged) {
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cLp.setMargins(Ui.dp(this, 8), 0, 0, 0);
            card.addView(statusRow);
            TextView clear = Ui.text(this, "退出登录", 13, Ui.DANGER, true);
            clear.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), 0, Ui.dp(this, 4));
            clear.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                dialog().setTitle("退出菠萝包登录")
                        .setMessage("清除本机保存的菠萝包 Cookie？清掉后正文需要重新登录才能读取。")
                        .setPositiveButton("清除", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                app.prefs.putString("sfCookie", "");
                                rerenderSettings();
                            }
                        }).setNegativeButton("取消", null).show();
            } });
            statusRow.addView(clear);
        } else {
            card.addView(statusRow);
        }

        LinearLayout btnRow = Ui.row(this);
        btnRow.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 2));
        Button loginBtn = smallButton("登录菠萝包账号", true);
        loginBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { sfLoginDialog(); } });
        Button cookieBtn = smallButton("粘贴 Cookie", false);
        cookieBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { sfCookieDialog(); } });
        btnRow.addView(loginBtn);
        btnRow.addView(cookieBtn);
        card.addView(btnRow);

        TextView tips = Ui.caption(this, "登录只用于读取你已购买的 VIP 章节；免费章节无需登录。Cookie 仅保存在本机，不会上传到任何服务器。");
        tips.setPadding(0, Ui.dp(this, 6), 0, 0);
        card.addView(tips);
        return card;
    }

    /** 推荐第三方 API：QQ阅读（免费书直读，VIP 需购买 + 粘贴 Cookie）。 */
    private LinearLayout buildQqRecommendedCard(LinearLayout.LayoutParams cardLp) {
        final boolean on = app.qqOn();
        final boolean logged = app.qqLoggedIn();
        LinearLayout card = Ui.card(this);
        card.setLayoutParams(cardLp);
        LinearLayout head = Ui.row(this);
        LinearLayout hcol = Ui.col(this);
        hcol.addView(Ui.h2(this, "QQ阅读（推荐第三方 · 可选）"));
        hcol.addView(Ui.caption(this, "来自开源项目的网页接口；免费章节可直接读，VIP 章节需已购买并填写 Cookie。"));
        head.addView(hcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        head.addView(Ui.pill(this, on ? "已启用" : "未启用",
                on ? Ui.ACCENT_LIGHT : Ui.LAYER, on ? Ui.ACCENT : Ui.TEXT2));
        card.addView(head);

        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 6));
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, "QQ阅读（book.qq.com）", 15, Ui.TEXT, true));
        col.addView(Ui.caption(this, "搜索 / 详情 / 目录 / 免费章正文可直接用；付费章不绕过购买。"));
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final Switch sw = Ui.switchWidget(this, on, null);
        final boolean[] guard = {false};
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, final boolean v) {
                if (guard[0]) return;
                if (v) {
                    dialog().setTitle("启用 QQ阅读书源？")
                            .setMessage("QQ阅读来自开源项目整理的网页接口（非腾讯官方开放接口）。\n"
                                    + "• 免费章节可直接读取；VIP 章节需要你自己购买过并登录的 Cookie，本应用不提供购买或破解。\n"
                                    + "• 账号可能受平台风控影响，Cookie 只保存在本机。\n"
                                    + "• 番茄官方 API 不受影响，书号用 qq_ 前缀与番茄书库隔离。")
                            .setPositiveButton("启用", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    app.prefs.putBool("qqOn", true);
                                    Dbg.log("qqOn=true");
                                    rerenderSettings();
                                }
                            })
                            .setNegativeButton("取消", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    guard[0] = true; sw.setChecked(false); guard[0] = false;
                                }
                            }).show();
                } else {
                    app.prefs.putBool("qqOn", false);
                    if (app.prefs.getInt("apiProvider", 0) == App.QQ_PROVIDER) app.prefs.putInt("apiProvider", 0);
                    rerenderSettings();
                }
            }
        });
        row.addView(sw);
        row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { sw.performClick(); } });
        card.addView(row);
        card.addView(Ui.divider(this));

        LinearLayout stRow = Ui.row(this);
        stRow.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 4));
        stRow.addView(Ui.caption(this, "Cookie："));
        stRow.addView(Ui.pill(this, logged ? "已保存" : "未填写",
                logged ? Ui.ACCENT_LIGHT : Ui.LAYER, logged ? Ui.SUCCESS : Ui.TEXT2));
        if (logged) {
            TextView clear = Ui.text(this, "清除", 13, Ui.DANGER, true);
            clear.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), 0, Ui.dp(this, 4));
            clear.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                dialog().setTitle("清除 QQ阅读 Cookie")
                        .setMessage("清除后只能读取免费章节，确定？")
                        .setPositiveButton("清除", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                app.prefs.putString("qqCookie", "");
                                rerenderSettings();
                            }
                        }).setNegativeButton("取消", null).show();
            } });
            stRow.addView(clear);
        }
        card.addView(stRow);

        LinearLayout btnRow = Ui.row(this);
        btnRow.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 2));
        Button ckBtn = smallButton(logged ? "更新 Cookie" : "粘贴 Cookie", true);
        ckBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { pasteCookieDialog("qq"); } });
        btnRow.addView(ckBtn);
        card.addView(btnRow);

        TextView tips = Ui.caption(this, "获取方式：用浏览器或抓包工具登录 book.qq.com 后，复制完整 Cookie（含 fuid 等字段）粘贴进来。Cookie 仅保存在本机。"
                + (on ? "" : "\n（未启用时该条目不会出现在搜索页的来源下拉里）"));
        tips.setPadding(0, Ui.dp(this, 4), 0, 0);
        card.addView(tips);
        return card;
    }

    /** 推荐第三方 API：书旗小说（可匿名读取全部章节正文）。 */
    private LinearLayout buildSqRecommendedCard(LinearLayout.LayoutParams cardLp) {
        final boolean on = app.sqOn();
        LinearLayout card = Ui.card(this);
        card.setLayoutParams(cardLp);
        LinearLayout head = Ui.row(this);
        LinearLayout hcol = Ui.col(this);
        hcol.addView(Ui.h2(this, "书旗小说（推荐第三方 · 可选）"));
        hcol.addView(Ui.caption(this, "来自开源项目的接口（搜索 / 详情 / 目录 / 正文），可匿名读取，无需登录。"));
        head.addView(hcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        head.addView(Ui.pill(this, on ? "已启用" : "未启用",
                on ? Ui.ACCENT_LIGHT : Ui.LAYER, on ? Ui.ACCENT : Ui.TEXT2));
        card.addView(head);

        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 6));
        LinearLayout col = Ui.col(this);
        col.addView(Ui.text(this, "书旗小说（shuqi.com）", 15, Ui.TEXT, true));
        col.addView(Ui.caption(this, "搜索、目录、正文直接读取；书籍编号用 sq_ 前缀。"));
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final Switch sw = Ui.switchWidget(this, on, null);
        final boolean[] guard = {false};
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, final boolean v) {
                if (guard[0]) return;
                if (v) {
                    dialog().setTitle("启用书旗小说书源？")
                            .setMessage("书旗小说来自开源项目整理的非官方接口。\n"
                                    + "• 搜索 / 目录 / 正文可直接读取（是否可读以服务端返回为准，本应用不绕过任何付费限制）。\n"
                                    + "• 接口可能随时变动或被风控，属于第三方书源风险，请自行判断。\n"
                                    + "• 番茄官方 API 不受影响，书号用 sq_ 前缀与番茄书库隔离。")
                            .setPositiveButton("启用", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    app.prefs.putBool("shuqiOn", true);
                                    Dbg.log("shuqiOn=true");
                                    rerenderSettings();
                                }
                            })
                            .setNegativeButton("取消", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    guard[0] = true; sw.setChecked(false); guard[0] = false;
                                }
                            }).show();
                } else {
                    app.prefs.putBool("shuqiOn", false);
                    if (app.prefs.getInt("apiProvider", 0) == App.SQ_PROVIDER) app.prefs.putInt("apiProvider", 0);
                    rerenderSettings();
                }
            }
        });
        row.addView(sw);
        row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { sw.performClick(); } });
        card.addView(row);
        TextView tips = Ui.caption(this, "说明：书旗接口有加密签名与 CDN 直取两条路，本应用已按开源实现移植；若某章被跳过会提示原因。");
        tips.setPadding(0, Ui.dp(this, 2), 0, 0);
        card.addView(tips);
        return card;
    }

    /** 粘贴第三方来源的 Cookie（sf / qq / sq）。 */
    private void pasteCookieDialog(final String kind) {
        String title, hint, key;
        if ("qq".equals(kind)) {
            title = "粘贴 QQ阅读 Cookie";
            hint = "uin=…; skey=…; fuid=…（完整 Cookie）";
            key = "qqCookie";
        } else {
            title = "粘贴书旗 Cookie";
            hint = "Cookie 字符串";
            key = "shuqiCookie";
        }
        LinearLayout box = Ui.col(this);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 6), Ui.dp(this, 20), 0);
        final EditText ckInput = inputField(hint);
        ckInput.setSingleLine(false);
        ckInput.setMinLines(3);
        ckInput.setGravity(Gravity.TOP);
        box.addView(ckInput, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 96)));
        final AlertDialog.Builder b = dialog();
        b.setTitle(title);
        b.setMessage("完整 Cookie 仅保存在本机，用于读取你有权限访问的内容。");
        b.setView(box);
        b.setPositiveButton("保存", null);
        b.setNegativeButton("取消", null);
        final AlertDialog dlg = b.create();
        final String fk = key;
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            public void onShow(DialogInterface d) {
                ((AlertDialog) d).getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        String ck = ckInput.getText().toString().trim().replace("\n", "").replace("\r", "");
                        if (ck.isEmpty()) {
                            Toast.makeText(MainActivity.this, "Cookie 不能为空", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        app.prefs.putString(fk, ck);
                        Dbg.log(fk + " saved len=" + ck.length());
                        dlg.dismiss();
                        rerenderSettings();
                    }
                });
            }
        });
        dlg.show();
    }

    // ---------- 关于 ----------
    private void renderSettingsAbout() {
        LinearLayout.LayoutParams cardLp = cardLp();
        String version = "";
        int vc = 0;
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            version = pi.versionName;
            vc = pi.versionCode;
        } catch (Exception e) { }

        LinearLayout c1 = Ui.card(this);
        c1.setLayoutParams(cardLp);
        c1.addView(Ui.h2(this, "番茄下载器 TomatoLite"));
        c1.addView(Ui.caption(this, "版本 " + version + "（" + vc + "） · 仅供学习参考，不可商用"));
        TextView desc = Ui.body(this, "一个给 Android 手机用的下载与导出工具：番茄小说 + 推荐第三方书源（菠萝包轻小说 / QQ阅读 / 书旗小说），"
                + "支持导出 TXT / EPUB / PDF / DOCX，下载记录按书号分源存放。");
        desc.setPadding(0, Ui.dp(this, 6), 0, 0);
        c1.addView(desc);
        LinearLayout linkRow = Ui.row(this);
        linkRow.setPadding(0, Ui.dp(this, 8), 0, 0);
        Button repo = smallButton("GitHub 仓库", true);
        repo.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openUrl(UpdateChecker.REPO_URL); } });
        Button rel = smallButton("Releases", false);
        rel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openUrl(UpdateChecker.RELEASES_URL); } });
        linkRow.addView(repo);
        linkRow.addView(rel);
        c1.addView(linkRow);
        content.addView(c1);

        LinearLayout c2 = Ui.card(this);
        c2.setLayoutParams(cardLp);
        c2.addView(Ui.h2(this, "检查更新"));
        final boolean auto = app.prefs.getBool("autoCheckUpdate", true);
        LinearLayout autoRow = Ui.row(this);
        autoRow.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        autoRow.addView(Ui.text(this, "启动时自动检查更新", 14, Ui.TEXT, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final Switch swAuto = Ui.switchWidget(this, auto, null);
        swAuto.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean v) {
                app.prefs.putBool("autoCheckUpdate", v);
            }
        });
        autoRow.addView(swAuto);
        c2.addView(autoRow);
        c2.addView(Ui.divider(this));
        LinearLayout checkRow = Ui.row(this);
        checkRow.setPadding(0, Ui.dp(this, 8), 0, 0);
        Button check = smallButton("检查更新", true);
        checkRow.addView(check);
        final TextView status = Ui.caption(this, "上次检查："
                + (app.prefs.getLong("lastUpdateCheck", 0) > 0 ? fmtTime(app.prefs.getLong("lastUpdateCheck", 0)) : "从未检查"));
        checkRow.addView(status, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        c2.addView(checkRow);
        check.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { checkUpdate(true); } });
        TextView upNote = Ui.caption(this, "更新来自 GitHub Releases（" + UpdateChecker.REPO + "），只查询不改动任何本地数据；安装包不放在仓库里。");
        upNote.setPadding(0, Ui.dp(this, 6), 0, 0);
        c2.addView(upNote);
        content.addView(c2);

        LinearLayout c3 = Ui.card(this);
        c3.setLayoutParams(cardLp);
        c3.addView(Ui.h2(this, "声明"));
        TextView decl = Ui.body(this, "• 本应用仅供学习与技术研究，不可商用；下载的内容版权归原作者与平台所有，请勿传播。\n"
                + "• 内置书源只读取公开或你有权限访问的内容，不提供付费章节解锁/破解；VIP 章节需你自己已购买并登录。\n"
                + "• 「推荐第三方 API」（菠萝包轻小说 / QQ阅读 / 书旗小说）来自社区开源项目整理的接口，非各平台官方开放接口；"
                + "使用第三方接口可能受平台风控或接口变动影响，是否使用由你自行判断并承担风险。\n"
                + "• 第三方接口的 Cookie 仅保存在本机，应用不会上传到任何服务器；可通过对应按钮随时清除。\n"
                + "• 番茄官方 API 默认开启，保证番茄书可直接下载；关闭官方 API 时需保留至少一个可用的第三方书源。");
        decl.setPadding(0, Ui.dp(this, 6), 0, 0);
        c3.addView(decl);
        content.addView(c3);

        LinearLayout c4 = Ui.card(this);
        c4.setLayoutParams(cardLp);
        c4.addView(Ui.h2(this, "开源致谢与许可"));
        TextView thanks = Ui.body(this, "接口研究与协议参考（各自按其仓库许可）：\n"
                + "• Sfacg_Downloader / auto-novel / SFNovel-ReaderProject（菠萝包 SFACG）\n"
                + "• aquamarine5/QQBookExporter、epodak/QQBookExporter、greenfinchgreen-gif/qqread-dl（QQ阅读）\n"
                + "• ch6vip/novel-sound、GodBook/fanqie-pure-reader（书旗小说）\n"
                + "• 番茄相关协议研究来自社区公开资料\n"
                + "本应用代码按仓库 LICENSE 开源，第三方项目代码不随本应用分发（仅借鉴协议/接口思路与常量表）。");
        thanks.setPadding(0, Ui.dp(this, 6), 0, 0);
        c4.addView(thanks);
        content.addView(c4);
    }

    /** 按书号前缀给出书源标签（用于书库/搜索结果的书卡）。 */
    private String sourceLabel(String bookId) {
        if (SfClient.isSfBookId(bookId)) return "菠萝包 · ";
        if (QqClient.isQqBookId(bookId)) return "QQ阅读 · ";
        if (SqClient.isSqBookId(bookId)) return "书旗 · ";
        return "";
    }

    private String fmtTime(long ms) {
        try {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA);
            return f.format(new java.util.Date(ms));
        } catch (Exception e) { return ""; }
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, "无法打开浏览器：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /** 检查更新（manual=true 时无论有没有新版本都提示结果）。 */
    private void checkUpdate(final boolean manual) {
        final long now = System.currentTimeMillis();
        if (manual) toast("正在检查更新…");
        io.execute(new Runnable() {
            public void run() {
                try {
                    final UpdateChecker.Info info = UpdateChecker.latest();
                    app.prefs.putLong("lastUpdateCheck", now);
                    final String cur = currentVersionName();
                    final boolean newer = UpdateChecker.versionCode(info.tag) > UpdateChecker.versionCode(cur);
                    ui.post(new Runnable() { public void run() {
                        if (tab == 2 && settingsTab == 5) rerenderSettings();
                        if (newer) {
                            dialog().setTitle("发现新版本 " + info.tag)
                                    .setMessage((info.name.isEmpty() ? "" : info.name + "\n\n")
                                            + trimBody(info.body, 600)
                                            + "\n\n当前版本：" + cur + " → 新版本：" + info.tag)
                                    .setPositiveButton("打开下载页", new DialogInterface.OnClickListener() {
                                        public void onClick(DialogInterface d, int w) {
                                            openUrl(info.url.isEmpty() ? UpdateChecker.RELEASES_URL : info.url);
                                        }
                                    })
                                    .setNegativeButton("稍后", null).show();
                        } else if (manual) {
                            dialog().setTitle("已是最新版本")
                                    .setMessage("当前版本 " + cur + "，GitHub 上最新为 " + (info.tag.isEmpty() ? "未知" : info.tag) + "。")
                                    .setPositiveButton("知道了", null).show();
                        }
                    } });
                } catch (final Exception e) {
                    Dbg.log("checkUpdate fail " + e.getMessage());
                    if (manual) ui.post(new Runnable() { public void run() {
                        dialog().setTitle("检查更新失败").setMessage(String.valueOf(e.getMessage()))
                                .setPositiveButton("知道了", null).show();
                    } });
                }
            }
        });
    }

    private String trimBody(String s, int max) {
        if (s == null) return "";
        String t = s.replace("\r\n", "\n").trim();
        return t.length() <= max ? t : t.substring(0, max) + "…";
    }

    private String currentVersionName() {
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return pi.versionName == null ? "" : pi.versionName;
        } catch (Exception e) { return ""; }
    }

    /** 启动时静默检查一次更新（24 小时内不重复，可在关于里关闭）。 */
    private void autoCheckUpdate() {
        if (!app.prefs.getBool("autoCheckUpdate", true)) return;
        long last = app.prefs.getLong("lastUpdateCheck", 0);
        if (System.currentTimeMillis() - last < 24L * 3600 * 1000) return;
        checkUpdate(false);
    }

    /** 菠萝包账号密码登录（在后台线程请求，成功后保存 Cookie）。 */
    private void sfLoginDialog() {
        LinearLayout box = Ui.col(this);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 6), Ui.dp(this, 20), 0);
        final EditText userInput = inputField("菠萝包账号 / 手机号");
        box.addView(userInput, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44)));
        final EditText passInput = inputField("密码");
        passInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44));
        plp.setMargins(0, Ui.dp(this, 8), 0, 0);
        box.addView(passInput, plp);
        final AlertDialog.Builder b = dialog();
        b.setTitle("登录菠萝包账号");
        b.setMessage("仅用于获取正文读取所需的会话 Cookie，只保存在本机。");
        b.setView(box);
        b.setPositiveButton("登录", null);
        b.setNegativeButton("取消", null);
        final AlertDialog dlg = b.create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            public void onShow(DialogInterface d) {
                ((AlertDialog) d).getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        final String u = userInput.getText().toString().trim();
                        final String pw = passInput.getText().toString();
                        if (u.isEmpty() || pw.isEmpty()) {
                            Toast.makeText(MainActivity.this, "账号和密码都要填", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        dlg.dismiss();
                        toast("正在登录菠萝包…");
                        io.execute(new Runnable() {
                            public void run() {
                                try {
                                    final String ck = SfClient.login(SfClient.DEFAULT_BASE, app.sfDeviceId(), u, pw);
                                    app.prefs.putString("sfCookie", ck);
                                    Dbg.log("sfCookie saved len=" + ck.length());
                                    ui.post(new Runnable() { public void run() {
                                        Toast.makeText(MainActivity.this, "菠萝包登录成功", Toast.LENGTH_LONG).show();
                                        rerenderSettings();
                                    } });
                                } catch (final Exception e) {
                                    Dbg.log("sf login fail " + e.getMessage());
                                    ui.post(new Runnable() { public void run() {
                                        dialog().setTitle("登录失败").setMessage(String.valueOf(e.getMessage()))
                                                .setPositiveButton("知道了", null).show();
                                    } });
                                }
                            }
                        });
                    }
                });
            }
        });
        dlg.show();
    }

    /** 手动粘贴从浏览器 / 官方 App 抓到的 Cookie（需含 session_APP）。 */
    private void sfCookieDialog() {
        LinearLayout box = Ui.col(this);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 6), Ui.dp(this, 20), 0);
        final EditText ckInput = inputField(".SFCommunity=…; session_APP=…");
        ckInput.setSingleLine(false);
        ckInput.setMinLines(3);
        ckInput.setGravity(Gravity.TOP);
        box.addView(ckInput, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 96)));
        final AlertDialog.Builder b = dialog();
        b.setTitle("粘贴菠萝包 Cookie");
        b.setMessage("需要包含 session_APP（一般也包含 .SFCommunity），只保存在本机。");
        b.setView(box);
        b.setPositiveButton("保存", null);
        b.setNegativeButton("取消", null);
        final AlertDialog dlg = b.create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            public void onShow(DialogInterface d) {
                ((AlertDialog) d).getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        String ck = ckInput.getText().toString().trim().replace("\n", "").replace("\r", "");
                        if (ck.isEmpty()) {
                            Toast.makeText(MainActivity.this, "Cookie 不能为空", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (!ck.contains("session_APP")) {
                            toast("提示：这段 Cookie 里没有 session_APP，正文接口可能仍会提示未登录");
                        }
                        app.prefs.putString("sfCookie", ck);
                        Dbg.log("sfCookie pasted len=" + ck.length());
                        dlg.dismiss();
                        rerenderSettings();
                    }
                });
            }
        });
        dlg.show();
    }

    private EditText inputField(String hint) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setSingleLine(true);
        et.setTextSize(14);
        et.setTextColor(Ui.TEXT);
        et.setHintTextColor(Ui.TEXT3);
        et.setBackground(Ui.inputBg(this));
        et.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
        return et;
    }

    private void toast(String s) {
        Toast.makeText(MainActivity.this, s, Toast.LENGTH_SHORT).show();
    }

    /** 添加（idx=-1）或编辑一条第三方 API。 */
    private void editProviderDialog(final int idx, final List<String[]> ps) {
        final boolean isNew = idx < 0;
        String[] cur = isNew ? new String[]{"", "", "", ""} : ps.get(idx);
        LinearLayout box = Ui.col(this);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 6), Ui.dp(this, 20), 0);
        final EditText nameInput = new EditText(this);
        nameInput.setHint("名称（如：我的中转）");
        nameInput.setText(cur[0]);
        nameInput.setSingleLine(true);
        nameInput.setTextSize(14);
        nameInput.setTextColor(Ui.TEXT);
        nameInput.setHintTextColor(Ui.TEXT3);
        nameInput.setBackground(Ui.inputBg(this));
        nameInput.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
        box.addView(nameInput, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44)));
        final EditText baseInput = new EditText(this);
        baseInput.setHint("API 地址，如 https://api.example.com");
        baseInput.setText(cur[1]);
        baseInput.setSingleLine(true);
        baseInput.setTextSize(14);
        baseInput.setTextColor(Ui.TEXT);
        baseInput.setHintTextColor(Ui.TEXT3);
        baseInput.setBackground(Ui.inputBg(this));
        baseInput.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44));
        blp.setMargins(0, Ui.dp(this, 8), 0, 0);
        box.addView(baseInput, blp);
        final EditText tokenInput = new EditText(this);
        tokenInput.setHint("Token（可选）");
        tokenInput.setText(cur[2]);
        tokenInput.setSingleLine(true);
        tokenInput.setTextSize(14);
        tokenInput.setTextColor(Ui.TEXT);
        tokenInput.setHintTextColor(Ui.TEXT3);
        tokenInput.setBackground(Ui.inputBg(this));
        tokenInput.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44));
        tlp.setMargins(0, Ui.dp(this, 8), 0, 0);
        box.addView(tokenInput, tlp);
        final AlertDialog.Builder b = dialog();
        b.setTitle(isNew ? "添加第三方 API" : "编辑第三方 API");
        b.setView(box);
        b.setPositiveButton("保存", null);
        b.setNegativeButton("取消", null);
        final AlertDialog dlg = b.create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            public void onShow(DialogInterface d) {
                ((AlertDialog) d).getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        String name = nameInput.getText().toString().trim();
                        String base = baseInput.getText().toString().trim();
                        String token = tokenInput.getText().toString().trim();
                        if (base.isEmpty()) {
                            Toast.makeText(MainActivity.this, "API 地址不能为空", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (name.isEmpty()) name = "第三方 " + ((idx < 0 ? ps.size() : idx) + 1);
                        List<String[]> list = app.providers();
                        if (idx >= 0 && idx < list.size()) {
                            String id = list.get(idx).length > 3 ? list.get(idx)[3] : ("p" + idx);
                            list.set(idx, new String[]{name, base, token, id});
                        } else {
                            list.add(new String[]{name, base, token, "p" + System.currentTimeMillis()});
                            app.prefs.putInt("apiProvider", list.size() - 1);
                        }
                        app.saveProviders(list);
                        Dbg.log("provider saved: " + name + " base=" + base);
                        dlg.dismiss();
                        rerenderSettings();
                    }
                });
            }
        });
        dlg.show();
    }

    // ---- 3. 补齐依赖文件 ----
    private void renderSettingsDeps() {
        LinearLayout.LayoutParams cardLp = cardLp();
        LinearLayout cIntro = Ui.card(this);
        cIntro.setLayoutParams(cardLp);
        cIntro.addView(Ui.h2(this, "补齐依赖文件"));
        TextView it = Ui.body(this, "检查设备里是否能调用 Java、Python、Node.js、Git、BusyBox。\n• 本应用下载与导出不需要这些工具，这里按需补全，供其他脚本/工作流使用。\n• 检测是真实执行一次 `--version`；只有真的能运行才会标「已安装 / 已补全」。");
        it.setPadding(0, Ui.dp(this, 6), 0, 0);
        cIntro.addView(it);
        content.addView(cIntro);

        if (depsResult == null) {
            if (!depsLoading) {
                depsLoading = true;
                LinearLayout cLoad = Ui.card(this);
                cLoad.setLayoutParams(cardLp);
                cLoad.addView(Ui.h2(this, "正在检测…"));
                cLoad.addView(Ui.caption(this, "依次试跑各工具，最长约 20 秒。"));
                content.addView(cLoad);
                io.execute(new Runnable() {
                    public void run() {
                        final String[][] r = toRows(Deps.check(MainActivity.this));
                        depsLoading = false;
                        depsCheckedAt = System.currentTimeMillis();
                        ui.post(new Runnable() {
                            public void run() {
                                depsResult = r;
                                if (tab == 2 && settingsTab == 3) rerenderSettings();
                            }
                        });
                    }
                });
            } else {
                LinearLayout cLoad = Ui.card(this);
                cLoad.setLayoutParams(cardLp);
                cLoad.addView(Ui.h2(this, "正在检测…"));
                cLoad.addView(Ui.caption(this, "依次试跑各工具，最长约 20 秒。"));
                content.addView(cLoad);
            }
            return;
        }

        for (int i = 0; i < depsResult.length; i++) {
            final String id = depsResult[i][0];
            final String name = depsResult[i][1];
            final boolean ok = "1".equals(depsResult[i][2]);
            final boolean found = "1".equals(depsResult[i][3]);
            final String path = depsResult[i][4];
            final String version = depsResult[i][5];
            LinearLayout c = Ui.card(this);
            c.setLayoutParams(cardLp);
            LinearLayout head = Ui.row(this);
            LinearLayout col = Ui.col(this);
            col.addView(Ui.text(this, name, 16, Ui.TEXT, true));
            if (ok) {
                col.addView(Ui.caption(this, "已安装" + (version.isEmpty() ? "" : " · " + version)));
                TextView pth = Ui.caption(this, path);
                pth.setTextColor(Ui.TEXT3);
                col.addView(pth);
            } else if (found) {
                col.addView(Ui.caption(this, "找到文件但无法运行：" + version));
                TextView pth = Ui.caption(this, path);
                pth.setTextColor(Ui.TEXT3);
                col.addView(pth);
            } else {
                col.addView(Ui.caption(this, "未检测到"));
            }
            head.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView badge = Ui.pill(this, ok ? "已就绪" : "缺失", ok ? Ui.ACCENT_LIGHT : Ui.STROKE, ok ? Ui.ACCENT : Ui.TEXT2);
            head.addView(badge);
            c.addView(head);
            LinearLayout btns = Ui.row(this);
            btns.setPadding(0, Ui.dp(this, 8), 0, 0);
            if (!ok) {
                Button fix = smallButton("busybox".equals(id) ? "一键补全 BusyBox" : "安装方法 / 补全", true);
                fix.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                    if ("busybox".equals(id)) installBusyboxNow(); else toolHelpDialog(name, id);
                } });
                btns.addView(fix);
            }
            Button reBtn = smallButton("重新检测", false);
            reBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                depsResult = null;
                rerenderSettings();
            } });
            btns.addView(reBtn);
            c.addView(btns);
            content.addView(c);
        }

        LinearLayout cNote = Ui.card(this);
        cNote.setLayoutParams(cardLp);
        cNote.addView(Ui.h2(this, "怎么补齐？"));
        String abi = "";
        try {
            String[] abis = android.os.Build.SUPPORTED_ABIS;
            if (abis != null && abis.length > 0) abi = abis[0];
        } catch (Exception e) { }
        String abiNote = "arm64-v8a".equals(abi)
                ? "• 本机 CPU 架构：" + abi + "，与自带 BusyBox 匹配。"
                : "• 本机 CPU 架构：" + (abi.isEmpty() ? "未知" : abi) + "；自带 BusyBox 是 64 位 ARM（arm64-v8a）版本，试跑不通过时会如实显示「找到文件但无法运行」。";
        TextView t = Ui.body(this, "• BusyBox：APK 自带，点「一键补全 BusyBox」会释放到应用私有目录并立刻试跑；只有试跑成功才算补全。\n• Java / Python / Node.js / Git：Android 系统本身不带这些运行时，需在 Termux 等终端环境里安装。点对应按钮会打开 Termux 并复制安装命令；没有 Termux 时会给出下载入口。\n• Termux 里装的工具只在 Termux 内可用，本应用的检测看不到它们——这是 Android 的隔离限制，不是检测失败。\n" + abiNote);
        t.setPadding(0, Ui.dp(this, 6), 0, 0);
        cNote.addView(t);
        content.addView(cNote);
    }

    private String[][] toRows(Deps.Item[] items) {
        String[][] r = new String[items.length][6];
        for (int i = 0; i < items.length; i++) {
            Deps.Item it = items[i];
            r[i][0] = Deps.IDS[i];
            r[i][1] = Deps.DISPLAY[i];
            r[i][2] = it.ok ? "1" : "0";
            r[i][3] = it.found ? "1" : "0";
            r[i][4] = it.path == null ? "" : it.path;
            r[i][5] = it.version == null ? "" : it.version;
        }
        return r;
    }

    /** BusyBox 一键补全：释放资产 → chmod +x → 立刻试跑 → 如实报告。 */
    private void installBusyboxNow() {
        Toast.makeText(this, "正在释放 BusyBox…", Toast.LENGTH_SHORT).show();
        io.execute(new Runnable() {
            public void run() {
                String msg;
                boolean ok = false;
                try {
                    File out = Deps.installBusybox(MainActivity.this);
                    String r = Deps.probe(out, new String[]{});
                    ok = r.startsWith("OK");
                    msg = ok ? "BusyBox 已补全：" + r.substring(3).trim() : "已释放到应用私有目录，但系统不允许运行：" + r;
                    Dbg.log("busybox install ok=" + ok + " " + r);
                } catch (Throwable e) {
                    msg = "BusyBox 补全失败：" + e.getMessage();
                    Dbg.log("busybox install err " + e.getMessage());
                }
                final String fmsg = msg;
                final boolean fok = ok;
                ui.post(new Runnable() { public void run() {
                    Toast.makeText(MainActivity.this, fmsg, Toast.LENGTH_LONG).show();
                    depsResult = null;
                    if (tab == 2 && settingsTab == 3) rerenderSettings();
                } });
            }
        });
    }

    /** Java/Python/Node/Git 的补全：引导到 Termux（本机隔离，应用无法直接读出它们的文件）。 */
    private void toolHelpDialog(final String name, final String id) {
        String pkg = "python";
        if ("java".equals(id)) pkg = "openjdk-17";
        else if ("node".equals(id)) pkg = "nodejs";
        else if ("git".equals(id)) pkg = "git";
        final String cmd = "pkg update -y && pkg install -y " + pkg;
        boolean hasTermux = false;
        try {
            hasTermux = getPackageManager().getLaunchIntentForPackage("com.termux") != null;
        } catch (Exception e) { }
        String msg;
        if ("python".equals(id)) {
            msg = "Python 需要完整的运行时与标准库，Android 系统不带，本应用也无法安全地自带一份。\n\n推荐方式：在 Termux 里执行\n" + cmd + "\n\n装完后在 Termux 内使用 python3。本应用的检测看不到 Termux 的内部环境。";
        } else {
            msg = name + " 需要完整的运行时/工具链，Android 系统不带。\n\n推荐方式：在 Termux 里执行\n" + cmd + "\n\n装完后在 Termux 内使用。本应用只能检测系统可执行文件，看不到 Termux 内部环境。";
        }
        new AlertDialog.Builder(this, Ui.dark ? android.R.style.Theme_Material_Dialog_Alert : android.R.style.Theme_Material_Light_Dialog_Alert)
                .setTitle("补全 " + name)
                .setMessage(msg)
                .setPositiveButton(hasTermux ? "打开 Termux 并复制命令" : "获取 Termux", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        copyText(cmd);
                        boolean has = false;
                        try { has = getPackageManager().getLaunchIntentForPackage("com.termux") != null; } catch (Exception e) { }
                        if (has) {
                            try {
                                Intent i = getPackageManager().getLaunchIntentForPackage("com.termux");
                                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                startActivity(i);
                            } catch (Exception e) { }
                            Toast.makeText(MainActivity.this, "已复制命令，到 Termux 里粘贴执行", Toast.LENGTH_LONG).show();
                        } else {
                            try {
                                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/termux/termux-app/releases/latest"));
                                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                startActivity(i);
                            } catch (Exception e) {
                                Toast.makeText(MainActivity.this, "无法打开浏览器，请手动搜索 Termux", Toast.LENGTH_LONG).show();
                            }
                        }
                    }
                })
                .setNegativeButton("知道了", null).show();
    }

    private void copyText(String s) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("termux", s));
        } catch (Exception e) { }
    }

    // ---- 4. 外观 ----
    private void renderSettingsAppearance() {
        LinearLayout.LayoutParams cardLp = cardLp();
        String mode = app.prefs.getString("theme", "light");
        if (!"dark".equals(mode) && !"light".equals(mode) && !"system".equals(mode)) mode = "light";

        LinearLayout cTheme = Ui.card(this);
        cTheme.setLayoutParams(cardLp);
        cTheme.addView(Ui.h2(this, "主题"));
        TextView td = Ui.caption(this, "浅色 / 深色 / 跟随系统。切换后整个界面立即生效。");
        td.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 8));
        cTheme.addView(td);
        String[] modes = {"浅色", "深色", "跟随系统"};
        String[] keys = {"light", "dark", "system"};
        for (int i = 0; i < modes.length; i++) {
            final String key = keys[i];
            final boolean on = mode.equals(key);
            LinearLayout r = Ui.row(this);
            r.setPadding(Ui.dp(this, 2), Ui.dp(this, 10), Ui.dp(this, 2), Ui.dp(this, 10));
            r.addView(Ui.text(this, on ? "●" : "○", 16, on ? Ui.ACCENT : Ui.TEXT3, true));
            r.addView(Ui.text(this, modes[i], 15, Ui.TEXT, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            if (on) r.addView(Ui.pill(this, "当前", Ui.ACCENT_LIGHT, Ui.ACCENT));
            r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                app.prefs.putString("theme", key);
                applyThemeAndRecreate();
            } });
            cTheme.addView(r);
            if (i < modes.length - 1) cTheme.addView(Ui.divider(this));
        }
        content.addView(cTheme);

        LinearLayout cAccent = Ui.card(this);
        cAccent.setLayoutParams(cardLp);
        cAccent.addView(Ui.h2(this, "强调色"));
        TextView ad = Ui.caption(this, "按钮、选中项与图标的高亮颜色。");
        ad.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 8));
        cAccent.addView(ad);
        String[] colors = {"蓝色", "青色", "绿色", "紫色", "橙色", "红色"};
        String[] colorKeys = {"blue", "teal", "green", "purple", "orange", "red"};
        String[] hexes = {"#0067C1", "#038387", "#107C10", "#8764B8", "#CA5010", "#C42B1C"};
        String curAccent = app.prefs.getString("accent", "blue");
        LinearLayout swRow = Ui.row(this);
        for (int i = 0; i < colorKeys.length; i++) {
            final String ck = colorKeys[i];
            final boolean on = ck.equals(curAccent);
            View dot = new View(this);
            dot.setBackground(Ui.round(Color.parseColor(hexes[i]), 16, this));
            if (on) {
                dot.setBackground(Ui.roundStroke(Color.parseColor(hexes[i]), Ui.TEXT, 16, this));
            }
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36));
            dlp.setMargins(0, 0, Ui.dp(this, 10), 0);
            dot.setLayoutParams(dlp);
            final String label = colors[i];
            dot.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                app.prefs.putString("accent", ck);
                Toast.makeText(MainActivity.this, "强调色：" + label, Toast.LENGTH_SHORT).show();
                applyThemeAndRecreate();
            } });
            swRow.addView(dot);
        }
        cAccent.addView(swRow);
        content.addView(cAccent);

        LinearLayout cAbout = Ui.card(this);
        cAbout.setLayoutParams(cardLp);
        cAbout.addView(Ui.h2(this, "界面说明"));
        TextView t = Ui.body(this, "• 外观延续 Win11 Fluent 风格：圆角卡片、细描边、Accent 高亮。\n• 长按左侧任意设置选项卡，会震动并放大该图标。");
        t.setPadding(0, Ui.dp(this, 6), 0, 0);
        cAbout.addView(t);
        content.addView(cAbout);
    }

    private void applyThemeAndRecreate() {
        try {
            Ui.applyTheme(Ui.resolveDark(this, app.prefs.getString("theme", "light")), app.prefs.getString("accent", "blue"));
        } catch (Exception e) { }
        app.prefs.putInt("restoreTab", tab);
        app.prefs.putInt("restoreSettingsTab", settingsTab);
        try {
            recreate();
        } catch (Exception e) {
            Ui.styleWindow(this);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_FOLDER_TREE) return;
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri tree = data.getData();
        Dbg.log("folder tree picked " + tree);
        try {
            getContentResolver().takePersistableUriPermission(tree,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Exception e) {
            Dbg.log("takePersistableUriPermission fail " + e.getMessage());
        }
        String name = "";
        try { name = Saf.displayName(getContentResolver(), tree); } catch (Exception e) { }
        String path = null;
        try { path = Saf.pathFromTree(tree); } catch (Exception e) { }
        boolean writable = false;
        if (path != null && !path.trim().isEmpty()) {
            try {
                File d = new File(path.trim());
                if (!d.exists()) d.mkdirs();
                File probe = new File(d, ".tomato_write_test");
                writable = d.isDirectory() && probe.createNewFile();
                if (writable) probe.delete();
            } catch (Exception e) {
                writable = false;
            }
            if (!writable) path = null;
        }
        if (path != null && !path.trim().isEmpty()) {
            // 能换算成普通路径且确实可写：直接当保存路径用，不用镜像
            app.clearSaf();
            app.prefs.putString("saveDir", path.trim());
            Toast.makeText(this, "保存路径已设为 " + path, Toast.LENGTH_LONG).show();
        } else {
            app.prefs.putString("safTreeUri", tree.toString());
            app.prefs.putString("safDirName", name == null || name.isEmpty() ? "所选文件夹" : name);
            app.prefs.putString("saveDir", "");
            app.prefs.putBool("safActive", true);
            Toast.makeText(this, "已选择系统文件夹「" + (name == null || name.isEmpty() ? "所选文件夹" : name) + "」，导出后自动同步", Toast.LENGTH_LONG).show();
        }
        rerenderSettings();
    }

    private Button primaryButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(Ui.ON_ACCENT);
        b.setBackground(Ui.btnBg(this, true));
        b.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        b.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(this, 36)));
        b.setMinWidth(0); b.setMinimumWidth(0);
        return b;
    }

    private Button smallButton(String text, boolean primary) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(13);
        b.setTextColor(primary ? Ui.ON_ACCENT : Ui.TEXT);
        b.setBackground(Ui.btnBg(this, primary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(this, 32));
        lp.setMargins(Ui.dp(this, 2), 0, Ui.dp(this, 6), 0);
        b.setLayoutParams(lp);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
        return b;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (tab == 0) { content.removeAllViews(); renderLibrary(); }
        else if (tab == 2) { rerenderSettings(); }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab", tab);
        outState.putInt("settingsTab", settingsTab);
    }
}
