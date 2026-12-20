package com.tomato.lite.core;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class FqEngineTest {
    public static void main(String[] a) throws Exception {
        final FqClient c = new FqClient(new FqClient.MemoryStore(), 30000);
        Models.Catalog cat = c.catalog("7682836637625093182");
        System.out.println("catalog " + cat.book.title + " chapters=" + cat.chapters.size());
        // subset: first 24 chapters
        Models.Catalog sub = new Models.Catalog();
        sub.book = cat.book;
        sub.volumes.addAll(cat.volumes);
        for (int i = 0; i < 24 && i < cat.chapters.size(); i++) sub.chapters.add(cat.chapters.get(i));
        BookStore store = new BookStore(new File("/tmp/tomato-lite-test"));
        final int[] peeks = {0, 0};
        DownloadEngine eng = new DownloadEngine(c, store, new DownloadEngine.Listener() {
            public void onProgress(DownloadEngine.Progress p) {
                if (p.done != peeks[0] || p.finished) {
                    peeks[0] = p.done;
                    System.out.println("progress " + p.done + "/" + p.total + " failed=" + p.failed + " " + p.currentTitle);
                }
            }
            public void onLog(String m, boolean err) { if (err) System.out.println("ERR " + m); }
        });
        DownloadEngine.Options opt = new DownloadEngine.Options();
        opt.threads = 8;
        long t0 = System.currentTimeMillis();
        DownloadEngine.Progress p = eng.download(sub, opt);
        System.out.println("finished done=" + p.done + " failed=" + p.failed + " skipped=" + p.skipped + " ms=" + (System.currentTimeMillis() - t0));
        store.saveCatalog(sub);
        File txt = Exporter.exportTxt(store, sub, store.root());
        File epub = Exporter.exportEpub(store, sub, store.root());
        System.out.println("txt " + txt.length() + " epub " + epub.length());
        System.out.println("re-download skip test:");
        DownloadEngine.Progress p2 = eng.download(sub, new DownloadEngine.Options());
        System.out.println("done=" + p2.done + " skipped=" + p2.skipped + " failed=" + p2.failed);
    }
}
