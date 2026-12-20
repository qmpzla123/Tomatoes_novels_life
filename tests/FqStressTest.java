package com.tomato.lite.core;

import java.io.File;

public class FqStressTest {
    public static void main(String[] a) throws Exception {
        String bookId = a.length > 0 ? a[0] : "7231424472606051384";
        int n = a.length > 1 ? Integer.parseInt(a[1]) : 100;
        int threads = a.length > 2 ? Integer.parseInt(a[2]) : 8;
        FqClient c = new FqClient(new FqClient.MemoryStore(), 30000);
        Models.Catalog cat = c.catalog(bookId);
        Models.Catalog sub = new Models.Catalog();
        sub.book = cat.book;
        for (int i = 0; i < Math.min(n, cat.chapters.size()); i++) sub.chapters.add(cat.chapters.get(i));
        BookStore store = new BookStore(new File("/tmp/tomato-stress-" + System.currentTimeMillis()));
        DownloadEngine eng = new DownloadEngine(c, store, new DownloadEngine.Listener() {
            public void onProgress(DownloadEngine.Progress p) {}
            public void onLog(String m, boolean err) { if (err) System.out.println("ERR " + m); }
        });
        DownloadEngine.Options opt = new DownloadEngine.Options();
        opt.threads = threads;
        long t0 = System.currentTimeMillis();
        DownloadEngine.Progress p = eng.download(sub, opt);
        System.out.println("book=" + cat.book.title + " done=" + p.done + " failed=" + p.failed + " total=" + p.total + " threads=" + threads + " ms=" + (System.currentTimeMillis() - t0));
        BookStore.deleteRecursive(store.root());
    }
}
