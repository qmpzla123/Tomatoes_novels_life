package com.tomato.lite;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.tomato.lite.core.BookApi;
import com.tomato.lite.core.BookStore;
import com.tomato.lite.core.Dbg;
import com.tomato.lite.core.DownloadEngine;
import com.tomato.lite.core.Exporter;
import com.tomato.lite.core.Formats;
import com.tomato.lite.core.FqClient;
import com.tomato.lite.core.SfClient;
import com.tomato.lite.core.QqClient;
import com.tomato.lite.core.SqClient;
import com.tomato.lite.core.Models;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BookDetailActivity extends Activity {
    public static final String EXTRA_BOOK_ID = "bookId";
    private App app;
    private ExecutorService io = Executors.newSingleThreadExecutor();
    private Handler ui = new Handler(Looper.getMainLooper());
    private Models.Catalog catalog;
    private DownloadEngine engine;
    private volatile boolean running;
    private String bookId = "";
    private boolean exportOpen = false;

    private TextView statusTitle, progressText;
    private ProgressBar bar;
    private Button downloadBtn, cancelBtn, exportBtn, updateBtn;
    private LinearLayout chapterBox, content;
    private BookStore store;
    private TextView titleView;
    private LinearLayout infoBox;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        app = App.get();
        try {
            Ui.applyTheme(Ui.resolveDark(this, app.prefs.getString("theme", "light")), app.prefs.getString("accent", "blue"));
            Formats.setNameMode(app.prefs.getInt("nameMode", 3));
        } catch (Exception e) { }
        store = app.store;
        bookId = getIntent().getStringExtra(EXTRA_BOOK_ID);

        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Ui.BG);
        content = Ui.col(this);
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout scrollBody = Ui.col(this);
        scrollBody.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 24));
        scrollBody.addView(content);
        sv.addView(scrollBody);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);

        fillUi();
        loadCatalog(bookId);
        Ui.styleWindow(this);
    }

    /** 重建整页内容（导出菜单折叠时也走这里，用 removeAllViews 的稳妥模式）。 */
    private void fillUi() {
        content.removeAllViews();

        TextView back = Ui.text(this, "‹ 返回", 14, Ui.ACCENT, true);
        back.setPadding(0, Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4));
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        content.addView(back);

        titleView = Ui.title(this, catalog == null ? "加载中…" : catalog.book.title);
        titleView.setPadding(0, Ui.dp(this, 6), 0, 0);
        content.addView(titleView);

        statusTitle = Ui.caption(this, "");
        content.addView(statusTitle);

        infoBox = Ui.card(this);
        infoBox.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(Ui.space(this, Ui.dp(this, 8)));
        content.addView(infoBox);

        progressText = Ui.caption(this, "");
        content.addView(progressText);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(0);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 8));
        blp.setMargins(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        bar.setLayoutParams(blp);
        content.addView(bar);

        LinearLayout row = Ui.row(this);
        downloadBtn = btn("开始下载", true);
        downloadBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { startDownload(bookId); } });
        cancelBtn = btn("取消", false);
        cancelBtn.setEnabled(false);
        cancelBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (engine != null) engine.cancel(); } });
        exportBtn = btn(exportOpen ? "导出 ▲" : "导出 ▼", false);
        exportBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            exportOpen = !exportOpen;
            Dbg.log("toggle export menu open=" + exportOpen);
            fillUi();
        } });
        updateBtn = btn("检查更新", false);
        updateBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { loadCatalog(bookId, true); } });
        row.addView(downloadBtn); row.addView(cancelBtn); row.addView(exportBtn); row.addView(updateBtn);
        content.addView(Ui.space(this, Ui.dp(this, 8)));
        content.addView(row);

        if (exportOpen) content.addView(buildExportMenu());

        TextView summaryLabel = Ui.h2(this, "目录");
        summaryLabel.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 4));
        content.addView(summaryLabel);
        chapterBox = Ui.col(this);
        content.addView(chapterBox);

        if (catalog != null) render();
    }

    /** 折叠的导出菜单：TXT / EPUB / PDF / DOCX / 散装。 */
    private LinearLayout buildExportMenu() {
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.setMargins(0, Ui.dp(this, 8), 0, 0);
        card.setLayoutParams(clp);
        card.addView(Ui.caption(this, "导出格式（点一项导出一份）"));
        for (int i = 0; i < 5; i++) {
            final int bit = Formats.bitOf(i);
            LinearLayout rr = Ui.row(this);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.setMargins(0, 0, 0, 0);
            rr.setLayoutParams(rlp);
            rr.setPadding(Ui.dp(this, 2), Ui.dp(this, 10), Ui.dp(this, 2), Ui.dp(this, 10));
            TextView nm = Ui.text(this, Formats.NAMES[i] + "  ›", 15, Ui.ACCENT, true);
            rr.addView(nm);
            TextView ds = Ui.caption(this, Formats.DISCS[i]);
            ds.setPadding(Ui.dp(this, 10), 0, 0, 0);
            rr.addView(ds);
            rr.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { exportFormat(bit); } });
            card.addView(rr);
            if (i < 4) card.addView(Ui.divider(this));
        }
        return card;
    }

    private Button btn(String text, boolean primary) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(13);
        b.setTextColor(primary ? Ui.ON_ACCENT : Ui.TEXT);
        b.setBackground(Ui.btnBg(this, primary));
        b.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1);
        lp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
        b.setLayoutParams(lp);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        return b;
    }

    private void loadCatalog(final String bookId) { loadCatalog(bookId, false); }

    private void loadCatalog(final String bookId, final boolean showMsg) {
        io.execute(new Runnable() {
            public void run() {
                final Models.Catalog local = store.loadCatalog(bookId);
                Dbg.log("loadCatalog local=" + (local == null ? -1 : local.chapters.size()) + " book=" + bookId);
                if (local != null) {
                    ui.post(new Runnable() { public void run() { catalog = local; render(); } });
                }
                String offMsg = sourceOffMessage(bookId);
                if (offMsg != null) {
                    if (local == null) {
                        ui.post(new Runnable() { public void run() {
                            titleView.setText("书源已关闭");
                            statusTitle.setText(offMsg);
                        } });
                    }
                    return;
                }
                try {
                    final BookApi c = app.clientForBook(bookId);
                    final Models.Catalog remote = c.catalog(bookId);
                    final Models.Catalog merged = BookStore.mergeForUpdate(local, remote);
                    final int mp = BookStore.markPosition(merged);
                    final int tt = merged.chapters.size();
                    final int added = mp < 0 ? tt : Math.max(0, tt - (mp + 1));
                    Dbg.log("loadCatalog remote ok chapters=" + tt + " markPos=" + mp + " added=" + added);
                    ui.post(new Runnable() { public void run() {
                        catalog = merged; render();
                        if (showMsg) {
                            if (added > 0) Toasting("发现新章节 " + added + " 个，已加入目录");
                            else Toasting("没有新章节（已是最新）");
                        }
                    } });
                } catch (final Exception e) {
                    Dbg.log("loadCatalog fail " + e.getMessage());
                    final String msg;
                    String off = sourceOffMessage(bookId);
                    if (off != null) {
                        msg = off;
                    } else {
                        msg = "加载失败（已重试 5 次）：" + e.getMessage();
                    }
                    ui.post(new Runnable() { public void run() {
                        if (catalog == null) {
                            titleView.setText("加载失败");
                            statusTitle.setText(msg);
                        }
                        Toasting(msg);
                    } });
                }
            }
        });
    }

    private String sourceLabel(String bookId) {
        if (SfClient.isSfBookId(bookId)) return "菠萝包 · ";
        if (QqClient.isQqBookId(bookId)) return "QQ阅读 · ";
        if (SqClient.isSqBookId(bookId)) return "书旗 · ";
        return "";
    }

    /** 书源被关掉时给出提示；未关掉返回 null。 */
    private String sourceOffMessage(String bookId) {
        if (SfClient.isSfBookId(bookId) && !app.sfOn()) return "菠萝包书源已关闭，请到设置 → 推荐第三方 API 打开";
        if (QqClient.isQqBookId(bookId) && !app.qqOn()) return "QQ阅读书源已关闭，请到设置 → 推荐第三方 API 打开";
        if (SqClient.isSqBookId(bookId) && !app.sqOn()) return "书旗书源已关闭，请到设置 → 推荐第三方 API 打开";
        return null;
    }

    private void Toasting(final String msg) {
        Toast.makeText(BookDetailActivity.this, msg, Toast.LENGTH_LONG).show();
    }

    private void render() {
        final Models.Catalog c = catalog;
        titleView.setText(c.book.title);
        String src = sourceLabel(c.book.bookId);
        String meta = src + c.book.author + " · " + c.book.categoryLine() + " · " + c.book.wordCount + " 字 · " + (c.book.finished ? "完结" : "连载");
        statusTitle.setText(meta);
        infoBox.removeAllViews();
        infoBox.addView(Ui.h2(this, c.book.title));
        TextView a = Ui.caption(this, "作者：" + c.book.author + "   状态：" + (c.book.finished ? "已完结" : "连载中"));
        infoBox.addView(a);
        TextView w = Ui.caption(this, "字数：" + c.book.wordCount + "   评分：" + c.book.score + "   章节：" + c.chapters.size());
        infoBox.addView(w);
        TextView abs = Ui.body(this, c.book.abstractText);
        abs.setPadding(0, Ui.dp(this, 6), 0, 0);
        infoBox.addView(abs);

        final int total = c.chapters.size();
        int vipCount = 0;
        for (Models.Chapter cc : c.chapters) if (cc.vip) vipCount++;
        final int readable = total - vipCount;
        final int markPos = BookStore.markPosition(c);
        int have = store.downloadedCount(c);
        if (markPos >= 0) have = Math.max(have, Math.min(total, markPos + 1));
        progressText.setText("已下载 " + have + "/" + total + " 章"
                + (vipCount > 0 ? "（其中 VIP/需订阅 " + vipCount + " 章，纯文本不可下载）" : "")
                + (markPos >= 0 ? " · 到「" + c.lastVolume + " · " + c.lastChapter + "」" : "")
                + " · 并行线程 " + app.prefs.getInt("threads", DownloadEngine.DEFAULT_THREADS));
        bar.setProgress(readable <= 0 ? 100 : (int) (Math.min(have, readable) * 100.0 / readable));
        downloadBtn.setEnabled(!running);
        exportBtn.setEnabled(!running);
        updateBtn.setEnabled(!running);

        chapterBox.removeAllViews();
        int shown = 0;
        for (int ci = 0; ci < c.chapters.size(); ci++) {
            if (shown >= 80) break;
            shown++;
            final Models.Chapter ch = c.chapters.get(ci);
            boolean has = store.hasChapter(c.book.bookId, ch.index, ch.itemId) || (markPos >= 0 && ci <= markPos);
            LinearLayout row = Ui.row(this);
            TextView t = Ui.body(this, ch.title);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView tag;
            if (ch.vip) {
                tag = Ui.caption(this, "VIP · 需订阅");
                tag.setTextColor(Ui.DANGER);
            } else {
                tag = Ui.caption(this, has ? "已缓存" : "未下载");
                tag.setTextColor(has ? Ui.SUCCESS : Ui.TEXT3);
            }
            row.addView(t);
            row.addView(tag);
            int p = Ui.dp(this, 4);
            row.setPadding(0, p, 0, p);
            chapterBox.addView(row);
        }
        if (total > shown) {
            chapterBox.addView(Ui.caption(this, "…… 共 " + total + " 章"));
        }
    }

    private void startDownload(final String bookId) {
        Dbg.log("click download running=" + running + " catalog=" + (catalog == null ? -1 : catalog.chapters.size()));
        if (running || catalog == null) return;
        String offMsg = sourceOffMessage(bookId);
        if (offMsg != null) {
            Toasting(offMsg);
            return;
        }
        if (catalog.chapters.isEmpty()) { Toasting("目录还没加载好，稍后再试"); return; }
        running = true;
        final Models.Catalog c = catalog;
        final int markPos = BookStore.markPosition(c);
        final Models.Catalog dl = new Models.Catalog();
        dl.book = c.book;
        int vipSkipped = 0;
        for (int i = 0; i < c.chapters.size(); i++) {
            if (markPos >= 0 && i <= markPos) continue;
            if (c.chapters.get(i).vip) { vipSkipped++; continue; }
            dl.chapters.add(c.chapters.get(i));
        }
        if (dl.chapters.isEmpty() && vipSkipped > 0) {
            Toasting("这本书剩下的章节都是 VIP/需订阅章节，纯文本下载不可用");
            running = false;
            return;
        }
        final int threads = DownloadEngine.clampThreads(app.prefs.getInt("threads", DownloadEngine.DEFAULT_THREADS));
        downloadBtn.setEnabled(false);
        cancelBtn.setEnabled(true);
        exportBtn.setEnabled(false);
        updateBtn.setEnabled(false);
        final BookApi client = app.clientForBook(bookId);
        engine = new DownloadEngine(client, store, new DownloadEngine.Listener() {
            public void onProgress(final DownloadEngine.Progress p) {
                if (p.finished) Dbg.log("ui sees finished done=" + p.done + " failed=" + p.failed);
                ui.post(new Runnable() { public void run() {
                    bar.setProgress(p.total == 0 ? 0 : (int) (p.done * 100.0 / p.total));
                    progressText.setText(p.running
                            ? ("正在下载 " + p.done + "/" + p.total + " · 失败 " + p.failed + " · 线程 " + threads)
                            : (p.cancelled ? "已中断（被取消或需要登录）" : "下载完成") + " " + p.done + "/" + p.total + " · 失败 " + p.failed);
                    if (p.finished) {
                        running = false;
                        downloadBtn.setEnabled(true);
                        cancelBtn.setEnabled(false);
                        exportBtn.setEnabled(true);
                        updateBtn.setEnabled(true);
                        if (!p.cancelled) {
                            if (p.failed > 0) {
                                Toasting("有 " + p.failed + " 章下载失败（已重试 5 次），稍后可再点下载补全");
                                render();
                            } else if (app.prefs.getBool("autoCleanChapters", true)) {
                                autoExportAndClean(c, markPos + 1);
                            } else {
                                Toasting("下载完成：" + p.done + "/" + p.total + " 章");
                                render();
                            }
                        } else {
                            render();
                        }
                    }
                } });
            }
            public void onLog(final String message, final boolean error) {
                if (error) ui.post(new Runnable() { public void run() { statusTitle.setText(message); } });
            }
        });
        final DownloadEngine.Options opt = new DownloadEngine.Options();
        opt.threads = threads;
        opt.retries = DownloadEngine.DEFAULT_RETRIES;
        Dbg.log("scheduling download threads=" + threads);
        io.execute(new Runnable() { public void run() {
            Dbg.log("io run begin todo=" + dl.chapters.size() + " markPos=" + markPos);
            engine.download(dl, opt);
            Dbg.log("io run end");
        } });
    }

    /** 下载完成后：按「基础设置与格式」勾选的格式自动导出（更新时增量），写明文记录并清掉分章。 */
    private void autoExportAndClean(final Models.Catalog c, final int fromPos) {
        final int ind = app.prefs.getBool("indentOn", true) ? Math.max(0, app.prefs.getInt("indentChars", 2)) : 0;
        io.execute(new Runnable() { public void run() {
            try {
                Formats.setNameMode(app.prefs.getInt("nameMode", 3));
                final File outDir = app.saveDir();
                int mask = Formats.normalizeMask(app.prefs.getInt("fmtMask", Formats.TXT));
                StringBuilder names = new StringBuilder();
                String syncErr = null;
                for (int i = 0; i < 5; i++) {
                    int bit = Formats.bitOf(i);
                    if ((mask & bit) == 0) continue;
                    File f = Formats.export(bit, store, c, outDir, ind, fromPos);
                    if (names.length() > 0) names.append("、");
                    names.append(f.getName());
                    if (app.hasSaf()) {
                        try { app.syncToSaf(f); }
                        catch (Exception se) { syncErr = se.getMessage(); Dbg.log("auto export saf sync fail " + se.getMessage()); }
                    }
                }
                final int total = c.chapters.size();
                int lastPos = store.lastDownloadedPos(c);
                if (lastPos >= 0) {
                    Models.Chapter last = c.chapters.get(lastPos);
                    c.lastVolume = last.volumeName;
                    c.lastChapter = last.title;
                    c.lastItemId = last.itemId;
                    c.downLoaded = store.downloadedCount(c);
                    c.markedAt = System.currentTimeMillis();
                }
                store.saveRecord(c);
                Dbg.log("auto export+clean names=" + names + " total=" + total + " mask=" + mask);
                final String where = app.hasSaf() ? ("系统文件夹「" + app.safDirName() + "」") : outDir.getAbsolutePath();
                final String ferr = syncErr;
                ui.post(new Runnable() { public void run() {
                    Toasting("下载完成，已导出：" + names + "（到「" + c.lastVolume + " · " + c.lastChapter + "」）"
                            + "\n位置：" + where + (ferr == null ? "" : "\n同步到系统文件夹失败：" + ferr));
                    render();
                } });
            } catch (final Exception e) {
                Dbg.log("auto export fail " + e.getMessage());
                ui.post(new Runnable() { public void run() {
                    Toasting("下载完成，但自动导出失败：" + e.getMessage());
                    render();
                } });
            }
        } });
    }

    /** 导出菜单里点一项：导出该格式。 */
    private void exportFormat(final int bit) {
        final Models.Catalog c = catalog;
        Dbg.log("click export bit=" + bit + " catalog=" + (c == null ? -1 : c.chapters.size()));
        if (c == null) { Toasting("目录还没加载好"); return; }
        final int have = store.downloadedCount(c);
        if (have <= 0) { Toasting("没有已下载的分章：可在设置里关闭「自动清理分章」后重新下载，或先点「开始下载」"); return; }
        final int ind = app.prefs.getBool("indentOn", true) ? Math.max(0, app.prefs.getInt("indentChars", 2)) : 0;
        io.execute(new Runnable() {
            public void run() {
                try {
                    Formats.setNameMode(app.prefs.getInt("nameMode", 3));
                    final File outDir = app.saveDir();
                    final File f = Formats.export(bit, store, c, outDir, ind, 0);
                    String where = f.getAbsolutePath();
                    String syncErr = null;
                    if (app.hasSaf()) {
                        try {
                            app.syncToSaf(f);
                            where = "系统文件夹「" + app.safDirName() + "」/" + f.getName();
                        } catch (Exception se) {
                            syncErr = se.getMessage();
                            where = f.getAbsolutePath() + "（同步到系统文件夹失败：" + syncErr + "）";
                            Dbg.log("export saf sync fail " + se.getMessage());
                        }
                    }
                    final String fwhere = where;
                    Dbg.log("export ok " + f.getAbsolutePath());
                    ui.post(new Runnable() { public void run() { Toasting("已导出：" + fwhere); } });
                } catch (final Exception e) {
                    Dbg.log("export fail " + e.getMessage());
                    ui.post(new Runnable() { public void run() { Toasting("导出失败：" + e.getMessage()); } });
                }
            }
        });
    }
}
