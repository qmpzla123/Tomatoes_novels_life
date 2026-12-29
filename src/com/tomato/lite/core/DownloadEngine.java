package com.tomato.lite.core;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Multi-threaded chapter downloader with retries, progress callbacks and cancellation. */
public final class DownloadEngine {
    public static final int DEFAULT_THREADS = 8;
    public static final int MAX_THREADS = 64;
    public static final int DEFAULT_RETRIES = 0;

    public interface Listener {
        void onProgress(Progress p);
        void onLog(String message, boolean error);
    }

    public static final class Progress {
        public int total, done, failed, skipped;
        public boolean running, cancelled, finished;
        public String currentTitle = "";
        public long startedAt, finishedAt;
    }

    public static final class Options {
        public int threads = DEFAULT_THREADS;
        public int retries = DEFAULT_RETRIES;
        public boolean skipExisting = true;
    }

    private volatile boolean cancel = false;
    private final BookApi client;
    private final BookStore store;
    private final Listener listener;

    public DownloadEngine(BookApi client, BookStore store, Listener listener) {
        this.client = client;
        this.store = store;
        this.listener = listener;
    }

    public void cancel() { cancel = true; }

    public static int clampThreads(int v) {
        if (v < 1) return 1;
        return Math.min(v, MAX_THREADS);
    }

    /** 下载尚未落盘的章节。FqClient 层每请求最多重试 5 次；这里 retries 是额外的整章重试。 */
    public Progress download(final Models.Catalog catalog, Options opt) {
        final String bookId = catalog.book.bookId;
        final Progress prog = new Progress();
        prog.total = catalog.chapters.size();
        prog.running = true;
        prog.startedAt = System.currentTimeMillis();
        int threads = clampThreads(opt == null ? DEFAULT_THREADS : Math.max(1, opt.threads));
        int retries = opt == null ? DEFAULT_RETRIES : Math.max(0, opt.retries);
        final boolean skipExisting = opt == null || opt.skipExisting;
        final List<Models.Chapter> todo = new ArrayList<>();
        for (Models.Chapter ch : catalog.chapters) {
            if (skipExisting && store.hasChapter(bookId, ch.index, ch.itemId)) prog.skipped++;
            else todo.add(ch);
        }
        prog.done = prog.skipped;
        Dbg.log("download begin book=" + bookId + " total=" + prog.total + " todo=" + todo.size()
                + " skipped=" + prog.skipped + " threads=" + threads + " retries=" + retries);
        listener.onProgress(snapshot(prog));
        final AtomicInteger cursor = new AtomicInteger();
        final AtomicInteger done = new AtomicInteger();
        final AtomicInteger failed = new AtomicInteger();
        final AtomicBoolean cancelled = new AtomicBoolean();
        final AtomicBoolean cancelAll = new AtomicBoolean();
        final AtomicBoolean failFast = new AtomicBoolean();
        if (!todo.isEmpty()) {
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            Dbg.log("pool created");
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                final int tt = t;
                tasks.add(new Callable<Void>() {
                    public Void call() {
                        Dbg.log("worker " + tt + " start");
                        try {
                            while (true) {
                                if (cancel || cancelAll.get()) { cancelled.set(cancel); break; }
                                int i = cursor.getAndIncrement();
                                if (i >= todo.size()) break;
                                Models.Chapter ch = todo.get(i);
                                boolean ok = false;
                                boolean imageOnly = false;
                                String lastErr = "";
                                int emptyHits = 0;
                                for (int attempt = 0; attempt <= retries && !ok; attempt++) {
                                    if (cancel || cancelAll.get()) { cancelled.set(cancel); break; }
                                    try {
                                        FqClient.ChapterResult r = client.chapter(bookId, ch.itemId);
                                        if (r.text == null || r.text.isEmpty()) throw new IllegalStateException("空正文");
                                        store.writeChapter(bookId, ch.index, ch.itemId, ch.title, r.text);
                                        ok = true;
                                    } catch (Exception e) {
                                        lastErr = e.getMessage() == null ? e.toString() : e.getMessage();
                                        if (lastErr.contains("插图") || lastErr.contains("图片内容")) {
                                            // 插图页/纯图片章节：没有可保存的文本，不计失败
                                            imageOnly = true;
                                            break;
                                        }
                                        if (lastErr.contains("需要登录") || lastErr.contains("登录已失效")) {
                                            // 登录问题对所有章节都存在：直接停下，避免整本逐章失败
                                            failFast.set(true);
                                            cancelAll.set(true);
                                            listener.onLog("需要登录菠萝包账号：已停止下载", true);
                                            break;
                                        }
                                        if (lastErr.contains("空响应") || lastErr.contains("风控")) {
                                            emptyHits++;
                                            client.slowDown();
                                        }
                                        if (attempt < retries) sleep(Math.min(4000, 400 * (attempt + 1)));
                                    }
                                }
                                if (ok || imageOnly) {
                                    if (ok && emptyHits == 0) client.speedUp();
                                    int d = done.incrementAndGet();
                                    if (d == 1 || d % 25 == 0) Dbg.log("progress " + (d + prog.skipped) + "/" + prog.total);
                                    listener.onLog("[" + (d + prog.skipped) + "/" + prog.total + "] " + ch.title
                                            + (imageOnly ? "（插图页，跳过）" : ""), false);
                                } else if (!cancel) {
                                    failed.incrementAndGet();
                                    Dbg.log("chapter fail [" + ch.index + "] " + ch.title + " : " + lastErr);
                                    listener.onLog("失败: " + ch.title + " — " + lastErr, true);
                                }
                                synchronized (prog) {
                                    prog.done = done.get() + prog.skipped;
                                    prog.failed = failed.get();
                                    prog.currentTitle = ch.title;
                                }
                                listener.onProgress(snapshot(prog));
                            }
                        } catch (Exception e) {
                            Dbg.log("worker " + tt + " EX " + e);
                        }
                        Dbg.log("worker " + tt + " exit");
                        return null;
                    }
                });
            }
            try {
                pool.invokeAll(tasks);
                Dbg.log("invokeAll returned");
            } catch (InterruptedException e) {
                cancel = true;
                Thread.currentThread().interrupt();
                Dbg.log("invokeAll interrupted");
            } finally {
                pool.shutdownNow();
            }
        }
        synchronized (prog) {
            prog.running = false;
            prog.cancelled = cancelled.get() || cancel;
            prog.done = done.get() + prog.skipped;
            prog.failed = failed.get();
            prog.finishedAt = System.currentTimeMillis();
            prog.finished = true;
        }
        Dbg.log("download end done=" + prog.done + " failed=" + prog.failed + " ms=" + (prog.finishedAt - prog.startedAt));
        listener.onProgress(snapshot(prog));
        return snapshot(prog);
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    private static Progress snapshot(Progress p) {
        Progress s = new Progress();
        synchronized (p) {
            s.total = p.total; s.done = p.done; s.failed = p.failed; s.skipped = p.skipped;
            s.running = p.running; s.cancelled = p.cancelled; s.finished = p.finished;
            s.currentTitle = p.currentTitle; s.startedAt = p.startedAt; s.finishedAt = p.finishedAt;
        }
        return s;
    }
}
