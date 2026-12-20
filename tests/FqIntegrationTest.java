package com.tomato.lite.core;

/** CLI integration test for the Java core. Usage: FqIntegrationTest <bookId> [chapters] */
public final class FqIntegrationTest {
    public static void main(String[] args) throws Exception {
        String bookId = args.length > 0 ? args[0] : "7231424472606051384";
        int n = args.length > 1 ? Integer.parseInt(args[1]) : 3;
        FqClient c = new FqClient(new FqClient.MemoryStore(), 30000);
        System.out.println("device " + c.deviceId());
        long t0 = System.currentTimeMillis();
        Models.Catalog cat = c.catalog(bookId);
        System.out.println("catalog: " + cat.book.title + " / " + cat.book.author + " / chapters=" + cat.chapters.size()
                + " / words=" + cat.book.wordCount + " / finished=" + cat.book.finished + " (" + (System.currentTimeMillis() - t0) + "ms)");
        System.out.println("abstract: " + cat.book.abstractText.substring(0, Math.min(80, cat.book.abstractText.length())));
        t0 = System.currentTimeMillis();
        Models.SearchResult sr = c.search("惹金枝", 0, 10);
        System.out.println("search books=" + sr.books.size() + " (" + (System.currentTimeMillis() - t0) + "ms)");
        for (int i = 0; i < Math.min(3, sr.books.size()); i++) {
            Models.Book b = sr.books.get(i);
            System.out.println("  " + b.bookId + " | " + b.title + " | " + b.author);
        }
        for (int i = 0; i < Math.min(n, cat.chapters.size()); i++) {
            Models.Chapter ch = cat.chapters.get(i);
            t0 = System.currentTimeMillis();
            FqClient.ChapterResult r = c.chapter(bookId, ch.itemId);
            System.out.println("chapter " + ch.index + " [" + r.title + "] paras=" + r.paragraphs.size()
                    + " chars=" + r.text.length() + " (" + (System.currentTimeMillis() - t0) + "ms)");
            System.out.println("   " + r.text.substring(0, Math.min(60, r.text.length())).replace('\n', ' '));
        }
    }
}
