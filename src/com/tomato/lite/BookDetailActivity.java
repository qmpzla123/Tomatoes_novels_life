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

import com.tomato.lite.core.BookStore;
import com.tomato.lite.core.Dbg;
import com.tomato.lite.core.DownloadEngine;
import com.tomato.lite.core.Exporter;
import com.tomato.lite.core.FqClient;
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

    private TextView statusTitle, statusSub, progressText;
    private ProgressBar bar;
    private Button downloadBtn, cancelBtn, txtBtn, epubBtn, updateBtn;
    private LinearLayout chapterBox;
    private BookStore store;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        app = App.get();
        store = app.store;
        final String bookId = getIntent().getStringExtra(EXTRA_BOOK_ID);
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Ui.BG);
        root.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 24));

        TextView back = Ui.text(this, "‹ 返回", 14, Ui.ACCENT, true);
        back.setPadding(0, Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4));
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        root.addView(back);

        TextView title = Ui.title(this, "加载中…");
        title.setPadding(0, Ui.dp(this, 6), 0, 0);
        root.addView(title);
        titleView = title;

        statusTitle = Ui.caption(this, "");
        root.addView(statusTitle);

        LinearLayout info = Ui.card(this);
        info.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(Ui.space(this, Ui.dp(this, 8)));
        root.addView(info);
        infoBox = info;

        progressText = Ui.caption(this, "");
        root.addView(progressText);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(0);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 8));
        blp.setMargins(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        bar.setLayoutParams(blp);
        root.addView(bar);

        LinearLayout row = Ui.row(this);
        downloadBtn = btn("开始下载", true);
        downloadBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { startDownload(bookId); } });
        cancelBtn = btn("取消", false);
        cancelBtn.setEnabled(false);
        cancelBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (engine != null) engine.cancel(); } });
        txtBtn = btn("导出 TXT", false);
        txtBtn.setEnabled(false);
        txtBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { export(true); } });
        epubBtn = btn("导出 EPUB", false);
        epubBtn.setEnabled(false);
        epubBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { export(false); } });
        updateBtn = btn("检查更新", false);
        updateBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { loadCatalog(bookId, true); } });
        row.addView(downloadBtn); row.addView(cancelBtn); row.addView(txtBtn); row.addView(epubBtn); row.addView(updateBtn);
        root.addView(Ui.space(this, Ui.dp(this, 8)));
        root.addView(row);

        TextView summaryLabel = Ui.h2(this, "目录");
        summaryLabel.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 4));
        root.addView(summaryLabel);
        chapterBox = Ui.col(this);
        root.addView(chapterBox);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.addView(root);
        setContentView(sv);

        loadCatalog(bookId);
    }

    private TextView titleView;
    private LinearLayout infoBox;

    private Button btn(String text, boolean primary) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(13);
        b.setTextColor(primary ? 0xFFFFFFFF : Ui.TEXT);
        b.setBackgroundResource(primary ? R.drawable.btn_primary : R.drawable.btn_subtle);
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
                try {
                    final FqClient c = app.newClient();
                    final Models.Catalog remote = c.catalog(bookId);
                    // 更新：只把作者新加的章节接到后面，本地旧章节（和已下载的文件）保持不动。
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
                    ui.post(new Runnable() { public void run() {
                        if (catalog == null) {
                            titleView.setText("加载失败");
                            statusTitle.setText(e.getMessage());
                        }
                        Toasting("加载失败（已重试 5 次）：" + e.getMessage());
                    } });
                }
            }
        });
    }

    private void Toasting(final String msg) {
        Toast.makeText(BookDetailActivity.this, msg, Toast.LENGTH_LONG).show();
    }

    private void render() {
        final Models.Catalog c = catalog;
        titleView.setText(c.book.title);
        String meta = c.book.author + " · " + c.book.categoryLine() + " · " + c.book.wordCount + " 字 · " + (c.book.finished ? "完结" : "连载");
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
        final int markPos = BookStore.markPosition(c);
        int have = store.downloadedCount(c);
        if (markPos >= 0) have = Math.max(have, Math.min(total, markPos + 1));
        progressText.setText("已下载 " + have + "/" + total + " 章"
                + (markPos >= 0 ? " · 到「" + c.lastVolume + " · " + c.lastChapter + "」" : "")
                + " · 并行线程 " + app.prefs.getInt("threads", DownloadEngine.DEFAULT_THREADS));
        bar.setProgress(total == 0 ? 0 : (int) (have * 100.0 / total));
        downloadBtn.setEnabled(!running);
        txtBtn.setEnabled(!running);
        epubBtn.setEnabled(!running);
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
            TextView tag = Ui.caption(this, has ? "已缓存" : "未下载");
            tag.setTextColor(has ? Ui.SUCCESS : Ui.TEXT3);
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
        if (catalog.chapters.isEmpty()) { Toasting("目录还没加载好，稍后再试"); return; }
        running = true;
        final Models.Catalog c = catalog;
        final int markPos = BookStore.markPosition(c);
        final Models.Catalog dl = new Models.Catalog();
        dl.book = c.book;
        for (int i = 0; i < c.chapters.size(); i++) {
            if (markPos >= 0 && i <= markPos) continue;
            dl.chapters.add(c.chapters.get(i));
        }
        final int threads = DownloadEngine.clampThreads(app.prefs.getInt("threads", DownloadEngine.DEFAULT_THREADS));
        downloadBtn.setEnabled(false);
        cancelBtn.setEnabled(true);
        txtBtn.setEnabled(false);
        epubBtn.setEnabled(false);
        updateBtn.setEnabled(false);
        final FqClient client = app.newClient();
        engine = new DownloadEngine(client, store, new DownloadEngine.Listener() {
            public void onProgress(final DownloadEngine.Progress p) {
                if (p.finished) Dbg.log("ui sees finished done=" + p.done + " failed=" + p.failed);
                ui.post(new Runnable() { public void run() {
                    bar.setProgress(p.total == 0 ? 0 : (int) (p.done * 100.0 / p.total));
                    progressText.setText(p.running
                            ? ("正在下载 " + p.done + "/" + p.total + " · 失败 " + p.failed + " · 线程 " + threads)
                            : (p.cancelled ? "已取消" : "下载完成") + " " + p.done + "/" + p.total + " · 失败 " + p.failed);
                    if (p.finished) {
                        running = false;
                        downloadBtn.setEnabled(true);
                        cancelBtn.setEnabled(false);
                        txtBtn.setEnabled(true);
                        epubBtn.setEnabled(true);
                        updateBtn.setEnabled(true);
                        if (!p.cancelled) {
                            if (p.failed > 0) {
                                Toasting("有 " + p.failed + " 章下载失败（已重试 5 次），稍后可再点下载补全");
                                render();
                            } else if (app.prefs.getBool("autoCleanChapters", true)) {
                                // 下载完成后：自动导出 TXT → 清理这本书的分章（library/<bookId>/chapters）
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
                // Only surface errors; detailed per-chapter log is unnecessary noise for a download-only tool.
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

    /** 下载完成后：自动导出 TXT（更新时只追加新章），更新 library 明文记录，并清掉分章。 */
    private void autoExportAndClean(final Models.Catalog c, final int fromPos) {
        final int ind = app.prefs.getBool("indentOn", true) ? Math.max(0, app.prefs.getInt("indentChars", 2)) : 0;
        io.execute(new Runnable() { public void run() {
            try {
                final File outDir = app.saveDir();
                final File f = fromPos > 0 ? Exporter.appendTxt(store, c, outDir, ind, fromPos)
                        : Exporter.exportTxt(store, c, outDir, ind);
                final int cleaned = store.downloadedCount(c);
                final int total = c.chapters.size();
                if (total > 0) {
                    Models.Chapter last = c.chapters.get(total - 1);
                    c.lastVolume = last.volumeName;
                    c.lastChapter = last.title;
                    c.lastItemId = last.itemId;
                    c.downLoaded = total;
                    c.markedAt = System.currentTimeMillis();
                }
                store.saveRecord(c); // 写 library/<bookId>_<书名>.txt 明文记录，并删书目录（分章 + book.json）
                Dbg.log("auto export+clean file=" + f.getAbsolutePath() + " cleaned=" + cleaned + " total=" + total);
                ui.post(new Runnable() { public void run() {
                    Toasting("下载完成，已导出 TXT 并记录（到「" + c.lastVolume + " · " + c.lastChapter + "」）：" + f.getAbsolutePath());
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

    /** 删掉 library/<bookId>/chapters 下的分章文件（别的都不动）。 */
    private int deleteChapterFiles(String bookId) {
        int n = 0;
        try {
            File d = new File(new File(store.root(), bookId), "chapters");
            if (d.exists() && d.isDirectory()) {
                File[] cs = d.listFiles();
                if (cs != null) n = cs.length;
                BookStore.deleteRecursive(d);
            }
        } catch (Exception e) { }
        return n;
    }

    private void export(final boolean txt) {
        final Models.Catalog c = catalog;
        Dbg.log("click export txt=" + txt + " catalog=" + (c == null ? -1 : c.chapters.size()));
        if (c == null) { Toasting("目录还没加载好"); return; }
        final int have = store.downloadedCount(c);
        if (have <= 0) { Toasting("还没有已下载的章节，先点「开始下载」"); return; }
        final int ind = app.prefs.getBool("indentOn", true) ? Math.max(0, app.prefs.getInt("indentChars", 2)) : 0;
        io.execute(new Runnable() {
            public void run() {
                try {
                    final File outDir = app.saveDir();
                    final File f = txt ? Exporter.exportTxt(store, c, outDir, ind) : Exporter.exportEpub(store, c, outDir, ind);
                    Dbg.log("export ok " + f.getAbsolutePath());
                    ui.post(new Runnable() { public void run() { Toasting("已导出：" + f.getAbsolutePath()); } });
                } catch (final Exception e) {
                    Dbg.log("export fail " + e.getMessage());
                    ui.post(new Runnable() { public void run() { Toasting("导出失败：" + e.getMessage()); } });
                }
            }
        });
    }
}
