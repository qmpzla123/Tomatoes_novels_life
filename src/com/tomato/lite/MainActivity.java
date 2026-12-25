package com.tomato.lite;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.tomato.lite.core.BookStore;
import com.tomato.lite.core.Dbg;
import com.tomato.lite.core.DownloadEngine;
import com.tomato.lite.core.Exporter;
import com.tomato.lite.core.Formats;
import com.tomato.lite.core.FqClient;
import com.tomato.lite.core.Models;

import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private App app;
    private final ExecutorService io = Executors.newCachedThreadPool();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private LinearLayout tabsRow, content;
    private int tab = 0; // 0 library, 1 search, 2 settings
    private TextView[] tabViews = new TextView[3];
    private View[] tabLines = new View[3];
    private boolean busy = false;
    private volatile boolean updating = false;
    private TextView updateStatus;

    private static final int PERMISSON_REQUEST_CODE = 1001;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        app = App.get();
        buildFrame();
        showTab(0);
        requestStartPermissions();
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
        TextView tile = Ui.text(this, "番", 16, 0xFFFFFFFF, true);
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

        content = Ui.col(this);
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout scrollBody = Ui.col(this);
        scrollBody.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 24));
        scrollBody.addView(content);
        sv.addView(scrollBody);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
    }

    private void showTab(int idx) {
        tab = idx;
        for (int i = 0; i < 3; i++) {
            tabViews[i].setTextColor(i == idx ? Ui.TEXT : Ui.TEXT2);
            tabLines[i].setBackgroundColor(i == idx ? Ui.ACCENT : Ui.BG);
        }
        content.removeAllViews();
        if (idx == 0) renderLibrary();
        else if (idx == 1) renderSearch();
        else renderSettings();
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
            TextView meta = Ui.caption(this, c.book.author + " · " + c.book.categoryLine() + " · " + stat);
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
        updating = true;
        if (updateStatus != null) updateStatus.setText("正在检查《" + local.book.title + "》的更新…");
        io.execute(new Runnable() {
            public void run() {
                try {
                    final FqClient client = app.newClient();
                    final Models.Catalog remote = client.catalog(local.book.bookId);
                    final Models.Catalog merged = BookStore.mergeForUpdate(local, remote);
                    final int markPos = BookStore.markPosition(merged);
                    final int total = merged.chapters.size();
                    final int added = markPos < 0 ? total : Math.max(0, total - (markPos + 1));
                    final Models.Catalog todo = new Models.Catalog();
                    todo.book = merged.book;
                    for (int k = 0; k < total; k++) {
                        if (markPos >= 0 && k <= markPos) continue;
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
                    final boolean needyFail = p != null && p.failed > 0;
                    String exported = "";
                    if (!todo.chapters.isEmpty() && !needyFail) {
                        final int ind = app.prefs.getBool("indentOn", true) ? Math.max(0, app.prefs.getInt("indentChars", 2)) : 0;
                        final File outDir = app.saveDir();
                        int mask2 = Formats.normalizeMask(app.prefs.getInt("fmtMask", Formats.TXT));
                        StringBuilder nb = new StringBuilder();
                        for (int fi = 0; fi < 5; fi++) {
                            int fbit = Formats.bitOf(fi);
                            if ((mask2 & fbit) == 0) continue;
                            File f = Formats.export(fbit, app.store, merged, outDir, ind, markPos + 1);
                            if (nb.length() > 0) nb.append("、");
                            nb.append(f.getName());
                        }
                        exported = nb.toString();
                        if (total > 0) {
                            Models.Chapter last = merged.chapters.get(total - 1);
                            merged.lastVolume = last.volumeName;
                            merged.lastChapter = last.title;
                            merged.lastItemId = last.itemId;
                            merged.downLoaded = total;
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
                            } else if (needyFail) {
                                msg = "《" + local.book.title + "》有 " + p.failed + " 章没下成（重试 5 次后仍失败），稍后可再点更新";
                            } else {
                                msg = "《" + local.book.title + "》更新：新增 " + added + " 章，已导出：" + exp;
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
    private void renderSearch() {
        LinearLayout bar = Ui.row(this);
        final EditText input = new EditText(this);
        input.setHint("书名 / 作者");
        input.setTextSize(14);
        input.setSingleLine(true);
        input.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        input.setBackgroundResource(R.drawable.input_bg);
        bar.addView(input, new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1));
        Button go = new Button(this);
        go.setText("搜索");
        go.setAllCaps(false);
        go.setTextSize(14);
        go.setTextColor(0xFFFFFFFF);
        go.setBackgroundResource(R.drawable.btn_primary);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(Ui.dp(this, 76), Ui.dp(this, 44));
        glp.setMargins(Ui.dp(this, 8), 0, 0, 0);
        go.setLayoutParams(glp);
        go.setMinWidth(0); go.setMinimumWidth(0); go.setPadding(0, 0, 0, 0);
        bar.addView(go);
        content.addView(bar);

        LinearLayout direct = Ui.row(this);
        direct.setPadding(0, Ui.dp(this, 8), 0, 0);
        TextView hint = Ui.caption(this, "也可以直接按书号下载：");
        direct.addView(hint);
        final EditText bid = new EditText(this);
        bid.setHint("book_id");
        bid.setTextSize(13);
        bid.setSingleLine(true);
        bid.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        bid.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
        bid.setBackgroundResource(R.drawable.input_bg);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1);
        blp.setMargins(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
        direct.addView(bid, blp);
        final Button go2 = new Button(this);
        go2.setText("打开");
        go2.setAllCaps(false);
        go2.setTextSize(13);
        go2.setTextColor(Ui.ACCENT);
        go2.setBackgroundResource(R.drawable.btn_subtle);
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
                io.execute(new Runnable() {
                    public void run() {
                        try {
                            final Models.SearchResult sr = app.newClient().search(q, 0, 20);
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
        String meta = b.author + " · " + b.categoryLine() + (b.wordCount > 0 ? " · " + Ui.human(b.wordCount) + "字" : "") + (b.finished ? " · 完结" : "");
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
    private void renderSettings() {
        final LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.setMargins(0, Ui.dp(this, 10), 0, 0);

        // ---- 基础设置与格式 ----
        LinearLayout cBase = Ui.card(this);
        cBase.setLayoutParams(cardLp);
        cBase.addView(Ui.h2(this, "基础设置与格式"));
        TextView bd1 = Ui.caption(this, "导出排版：首行缩进开关与缩进字数（导出 TXT / EPUB / PDF / DOCX 时生效）。");
        bd1.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 6));
        cBase.addView(bd1);
        final boolean indOn = app.prefs.getBool("indentOn", true);
        final int indNow = Math.max(1, Math.min(8, app.prefs.getInt("indentChars", 2)));
        LinearLayout indRow = Ui.row(this);
        TextView indLab = Ui.text(this, (indOn ? "首行缩进：开" : "首行缩进：关"), 14, Ui.TEXT, false);
        indLab.setPadding(0, 0, Ui.dp(this, 8), 0);
        indRow.addView(indLab);
        Button indMinus = smallButton("−", false);
        indMinus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            app.prefs.putInt("indentChars", Math.max(1, app.prefs.getInt("indentChars", 2) - 1));
            content.removeAllViews();
            renderSettings();
        } });
        Button indPlus = smallButton("+", false);
        indPlus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            app.prefs.putInt("indentChars", Math.min(8, app.prefs.getInt("indentChars", 2) + 1));
            content.removeAllViews();
            renderSettings();
        } });
        indRow.addView(indMinus);
        indRow.addView(Ui.text(this, indNow + " 格", 14, Ui.TEXT, true));
        indRow.addView(indPlus);
        Button indToggle = smallButton(indOn ? "关闭" : "开启", false);
        indToggle.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            app.prefs.putBool("indentOn", !indOn);
            content.removeAllViews();
            renderSettings();
        } });
        indRow.addView(indToggle);
        cBase.addView(indRow);
        content.addView(cBase);

        // ---- 导出格式（单选，至少一个；单独一栏） ----
        LinearLayout cFmt = Ui.card(this);
        cFmt.setLayoutParams(cardLp);
        cFmt.addView(Ui.h2(this, "导出格式"));
        TextView fd1 = Ui.caption(this, "下载完成后自动导出的格式。单选：只能且至少选一个；点其他格式会直接切过去。");
        fd1.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 8));
        cFmt.addView(fd1);
        final int fmtMask = Formats.normalizeMask(app.prefs.getInt("fmtMask", Formats.TXT));
        if (fmtMask != app.prefs.getInt("fmtMask", Formats.TXT)) app.prefs.putInt("fmtMask", fmtMask);
        final int[] sel = new int[]{fmtMask};
        for (int fi = 0; fi < 5; fi++) {
            final int fidx = fi;
            final int fbit = Formats.bitOf(fi);
            final boolean on = (sel[0] & fbit) != 0;
            LinearLayout fr = Ui.row(this);
            fr.setPadding(Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 2), Ui.dp(this, 8));
            TextView fmk = Ui.text(this, on ? "●" : "○", 16, on ? Ui.ACCENT : Ui.TEXT3, true);
            fr.addView(fmk);
            LinearLayout fcol = Ui.col(this);
            fcol.addView(Ui.text(this, Formats.NAMES[fi], 15, Ui.TEXT, true));
            fcol.addView(Ui.caption(this, Formats.DISCS[fi]));
            fr.addView(fcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            fr.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                // 单选：只有当前不是这一项时才切换（保证始终恰好一个）
                if ((app.prefs.getInt("fmtMask", Formats.TXT) & fbit) == 0) {
                    app.prefs.putInt("fmtMask", Formats.singleMask(fidx));
                    Dbg.log("select fmt " + Formats.NAMES[fidx] + " -> " + app.prefs.getInt("fmtMask", Formats.TXT));
                    content.removeAllViews();
                    renderSettings();
                }
            } });
            cFmt.addView(fr);
            if (fi < 4) cFmt.addView(Ui.divider(this));
        }
        cFmt.addView(Ui.divider(this));
        TextView fdNote = Ui.caption(this, "当前选择：" + Formats.NAMES[0]);
        for (int fi = 0; fi < 5; fi++) {
            if ((sel[0] & Formats.bitOf(fi)) != 0) { fdNote.setText("当前选择：" + Formats.NAMES[fi]); break; }
        }
        fdNote.setPadding(0, Ui.dp(this, 6), 0, 0);
        cFmt.addView(fdNote);
        content.addView(cFmt);

        LinearLayout c1 = Ui.card(this);
        c1.setLayoutParams(cardLp);
        LinearLayout row = Ui.row(this);
        LinearLayout c1l = Ui.col(this);
        c1l.addView(Ui.h2(this, "并行下载线程"));
        TextView d1 = Ui.caption(this, "默认 8，最高 64；越多越快，也越易触发风控");
        d1.setPadding(0, Ui.dp(this, 2), 0, 0);
        c1l.addView(d1);
        row.addView(c1l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final int[] threads = {app.prefs.getInt("threads", DownloadEngine.DEFAULT_THREADS)};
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

        // ---- 保存路径 ----
        LinearLayout cPath = Ui.card(this);
        cPath.setLayoutParams(cardLp);
        cPath.addView(Ui.h2(this, "保存路径"));
        TextView pd1 = Ui.caption(this, "导出的 TXT / EPUB 保存到这个目录。留空 = 默认导出目录。");
        pd1.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 6));
        cPath.addView(pd1);
        String curPath = app.prefs.getString("saveDir", "");
        String shownPath = (curPath == null || curPath.trim().isEmpty())
                ? App.exportDir(this).getAbsolutePath() + "（默认）" : curPath.trim();
        TextView pd2 = Ui.caption(this, "当前：" + shownPath);
        pd2.setPadding(0, 0, 0, Ui.dp(this, 6));
        cPath.addView(pd2);
        LinearLayout pRow = Ui.row(this);
        final EditText pathInput = new EditText(this);
        pathInput.setHint("输入新的保存路径，留空 = 默认");
        pathInput.setTextSize(13);
        pathInput.setSingleLine(true);
        pathInput.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
        pathInput.setBackgroundResource(R.drawable.input_bg);
        pRow.addView(pathInput, new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1));
        Button savePathBtn = smallButton("保存路径", true);
        savePathBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            String v2 = pathInput.getText().toString().trim();
            Dbg.log("click savePath text=[" + v2 + "]");
            app.prefs.putString("saveDir", v2);
            Dbg.log("saveDir now=[" + app.prefs.getString("saveDir", "") + "]");
            Toast.makeText(MainActivity.this, v2.isEmpty() ? "已恢复默认保存路径" : "保存路径已保存", Toast.LENGTH_SHORT).show();
            content.removeAllViews();
            renderSettings();
        } });
        pRow.addView(savePathBtn);
        cPath.addView(pRow);
        Button presetPathBtn = smallButton("用 Download/DSH-Go", false);
        presetPathBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            app.prefs.putString("saveDir", "/sdcard/Download/DSH-Go");
            Dbg.log("preset saveDir=/sdcard/Download/DSH-Go");
            Toast.makeText(MainActivity.this, "保存路径已设为 /sdcard/Download/DSH-Go", Toast.LENGTH_SHORT).show();
            content.removeAllViews();
            renderSettings();
        } });
        cPath.addView(presetPathBtn);
        content.addView(cPath);

        // ---- API 自定义 ----
        LinearLayout cApi = Ui.card(this);
        cApi.setLayoutParams(cardLp);
        cApi.addView(Ui.h2(this, "API 自定义"));
        final String apiMode = app.prefs.getString("apiMode", "fanqie");
        final boolean third = "third".equals(apiMode);
        TextView ad1 = Ui.caption(this, third ? "当前：第三方 API" : "当前：番茄官方 API");
        ad1.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 6));
        cApi.addView(ad1);
        LinearLayout apiRow = Ui.row(this);
        Button bFan = smallButton("用番茄官方 API", false);
        bFan.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            app.prefs.putString("apiMode", "fanqie");
            content.removeAllViews();
            renderSettings();
        } });
        Button bThird = smallButton("用第三方 API", false);
        bThird.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            app.prefs.putString("apiMode", "third");
            content.removeAllViews();
            renderSettings();
        } });
        apiRow.addView(bFan);
        apiRow.addView(bThird);
        cApi.addView(apiRow);
        if (third) {
            TextView ad2 = Ui.caption(this, "第三方 API 需兼容番茄同一套接口路径（/reading/...），地址填域名前缀即可。");
            ad2.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 4));
            cApi.addView(ad2);
            LinearLayout bRow = Ui.row(this);
            final EditText baseInput = new EditText(this);
            baseInput.setHint("API 地址，如 https://api.example.com");
            baseInput.setTextSize(13);
            baseInput.setSingleLine(true);
            baseInput.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
            baseInput.setBackgroundResource(R.drawable.input_bg);
            bRow.addView(baseInput, new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1));
            cApi.addView(bRow);
            LinearLayout tRow = Ui.row(this);
            final EditText tokenInput = new EditText(this);
            tokenInput.setHint("Token（可选）");
            tokenInput.setTextSize(13);
            tokenInput.setSingleLine(true);
            tokenInput.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
            tokenInput.setBackgroundResource(R.drawable.input_bg);
            tRow.addView(tokenInput, new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1));
            cApi.addView(tRow);
            String curBase = app.prefs.getString("apiBase", "");
            TextView ad3 = Ui.caption(this, "已存地址：" + (curBase == null || curBase.isEmpty() ? "（未填）" : curBase));
            ad3.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
            cApi.addView(ad3);
            Button saveApiBtn = smallButton("保存 API 设置", true);
            saveApiBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                String b2 = baseInput.getText().toString().trim();
                String t2 = tokenInput.getText().toString().trim();
                app.prefs.putString("apiBase", b2);
                app.prefs.putString("apiToken", t2);
                Toast.makeText(MainActivity.this, b2.isEmpty() ? "API 地址为空，仍走番茄官方 API" : "第三方 API 已保存", Toast.LENGTH_SHORT).show();
                content.removeAllViews();
                renderSettings();
            } });
            cApi.addView(saveApiBtn);
        }
        content.addView(cApi);

        // ---- 下载完成后自动导出并清理分章 ----
        LinearLayout cCache = Ui.card(this);
        cCache.setLayoutParams(cardLp);
        cCache.addView(Ui.h2(this, "下载完成后自动导出并清理分章"));
        final boolean autoCleanCh = app.prefs.getBool("autoCleanChapters", true);
        TextView cd1 = Ui.caption(this, autoCleanCh
                ? "已开启：每次下载完成后，自动导出 TXT 到保存路径，然后删掉这本书在 library/<书号>/chapters 下的分章文件（book.json 和导出文件不动）"
                : "已关闭：下载完成后保留 library 里的分章文件");
        cd1.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 6));
        cCache.addView(cd1);
        Button cBtn = smallButton(autoCleanCh ? "关闭自动清理分章" : "开启自动清理分章", false);
        cBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            app.prefs.putBool("autoCleanChapters", !autoCleanCh);
            content.removeAllViews();
            renderSettings();
        } });
        cCache.addView(cBtn);
        content.addView(cCache);

        LinearLayout c2 = Ui.card(this);
        c2.setLayoutParams(cardLp);
        c2.addView(Ui.h2(this, "说明"));
        TextView t = Ui.body(this, "• 本工具只用于下载小说和导出，不提供在线阅读。\n• 默认不下载封面、不下载评论。\n• 导出目录：默认应用私有 exports 目录，可在「保存路径」里改。\n• 每本下载过的书在 library 里只留一份明文记录（<书号>_<书名>.txt，记已下载到哪卷哪章），不含正文。\n• 章节内容来自番茄 APP 网关；加载 / 搜索 / 下载失败会自动重试，最多 5 次，全部失败会弹通知。");
        t.setPadding(0, Ui.dp(this, 6), 0, 0);
        c2.addView(t);
        content.addView(c2);

        LinearLayout c3 = Ui.card(this);
        c3.setLayoutParams(cardLp);
        c3.addView(Ui.h2(this, "存储"));
        TextView dir = Ui.caption(this, app.store.root().getAbsolutePath());
        dir.setPadding(0, Ui.dp(this, 4), 0, 0);
        c3.addView(dir);
        content.addView(c3);
    }

    private Button primaryButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(0xFFFFFFFF);
        b.setBackgroundResource(R.drawable.btn_primary);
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
        b.setTextColor(primary ? 0xFFFFFFFF : Ui.TEXT);
        b.setBackgroundResource(primary ? R.drawable.btn_primary : R.drawable.btn_subtle);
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
    }
}
