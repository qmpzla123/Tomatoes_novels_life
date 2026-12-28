package com.tomato.lite.core;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** 统一导出格式：TXT / EPUB / PDF / DOCX / 散装（每章一个 txt）。 */
public final class Formats {
    public static final int TXT = 1;
    public static final int EPUB = 2;
    public static final int PDF = 4;
    public static final int DOCX = 8;
    public static final int LOOSE = 16;
    public static final int ALL = 31;

    public static final String[] NAMES = {"TXT", "EPUB", "PDF", "DOCX", "散装"};
    public static final String[] DISCS = {
        "纯文本 .txt（更新时追加新章）",
        "电子书 .epub",
        "PDF 文档",
        "Word .docx",
        "每章一个 .txt（文件夹）"
    };
    public static final int[] BITS = {1, 2, 4, 8, 16};

    private Formats() {}

    /** 默认书名/文件名模式：0 小说ID+小说名+作者；1 小说ID；2 小说名+作者名；3 小说名（默认，旧行为）。 */
    public static final String[] NAME_MODES = {"小说ID+小说名+作者", "小说ID", "小说名+作者名", "小说名"};
    private static volatile int nameMode = 3;

    public static void setNameMode(int mode) { nameMode = Math.max(0, Math.min(3, mode)); }
    public static int nameMode() { return nameMode; }

    /** 导出文件/文件夹使用的基础文件名（随「默认书名」设置变化）。 */
    public static String bookBase(Models.Catalog c) {
        return bookBaseFor(c, nameMode);
    }

    /** 指定模式下的文件名（不改全局设置；供设置页预览用）。 */
    public static String bookBaseFor(Models.Catalog c, int mode) {
        Models.Book b = c == null ? null : c.book;
        if (b == null) return "book";
        String id = b.bookId == null ? "" : b.bookId;
        String t = BookStore.safeName(b.title);
        String a = BookStore.safeName(b.author == null ? "" : b.author);
        int m = Math.max(0, Math.min(3, mode));
        if (m == 1) return BookStore.safeName(id.isEmpty() ? t : id);
        if (m == 2) return BookStore.safeName(t + (a.isEmpty() ? "" : " " + a));
        if (m == 0) return BookStore.safeName((id.isEmpty() ? "" : id + " ") + t + (a.isEmpty() ? "" : " " + a));
        return t;
    }

    public static int bitOf(int idx) { return BITS[idx]; }

    /** 单选语义的归一化：掩码里只保留第一个选中的格式；一个都没有时回落为 TXT。 */
    public static int normalizeMask(int mask) {
        for (int i = 0; i < BITS.length; i++) {
            if ((mask & BITS[i]) != 0) return BITS[i];
        }
        return TXT;
    }

    /** 第 idx 个格式的单选位（只保留这一位）。 */
    public static int singleMask(int idx) { return BITS[idx]; }

    private static Models.Catalog subCatalog(Models.Catalog c, int fromPos, String suffix) {
        Models.Catalog s2 = new Models.Catalog();
        s2.book = new Models.Book();
        Models.Book b = c.book;
        Models.Book nb = s2.book;
        nb.bookId = b.bookId;
        nb.title = b.title + suffix;
        nb.author = b.author;
        nb.abstractText = b.abstractText;
        nb.category = b.category;
        nb.wordCount = b.wordCount;
        nb.finished = b.finished;
        for (int i = Math.max(0, fromPos); i < c.chapters.size(); i++) s2.chapters.add(c.chapters.get(i));
        return s2;
    }

    /** 导出一个格式。fromPos>0 表示「更新」增量：TXT 追加，其余格式另起带后缀的新文件。 */
    public static File export(int bit, BookStore store, Models.Catalog c, File outDir, int ind, int fromPos) throws IOException {
        if (bit == TXT) {
            return fromPos > 0 ? Exporter.appendTxt(store, c, outDir, ind, fromPos)
                    : Exporter.exportTxt(store, c, outDir, ind);
        }
        String suffix = fromPos > 0 ? "（续 第" + String.valueOf(fromPos + 1) + "章起）" : "";
        Models.Catalog cc = fromPos > 0 ? subCatalog(c, fromPos, suffix) : c;
        if (bit == EPUB) return Exporter.exportEpub(store, cc, outDir, ind);
        if (bit == PDF) return PfdOut.exportPdf(store, cc, outDir, ind);
        if (bit == DOCX) return DocxOut.exportDocx(store, cc, outDir, ind);
        if (bit == LOOSE) return exportLoose(store, cc, outDir, ind);
        throw new IOException("未知格式");
    }

    /** 散装：每章一个 txt 文件，放 outDir/&lt;书名&gt;/ 下。 */
    public static File exportLoose(BookStore store, Models.Catalog c, File outDir, int ind) throws IOException {
        File d = new File(outDir, bookBase(c));
        if (!d.exists()) d.mkdirs();
        String pad = "";
        for (int i = 0; i < Math.max(0, ind); i++) pad = pad + "\u3000";
        for (int ci = 0; ci < c.chapters.size(); ci++) {
            Models.Chapter ch = c.chapters.get(ci);
            String body = store.readChapter(ch, c.book.bookId);
            if (body == null) continue;
            StringBuilder sb = new StringBuilder();
            sb.append(ch.title).append("\n\n");
            String[] ps = body.replace("\r", "").split("\n");
            for (int i = 0; i < ps.length; i++) {
                String p = ps[i].trim();
                if (p.isEmpty()) continue;
                sb.append(pad).append(p).append('\n');
            }
            String nm = String.format("%04d %s.txt", ci + 1, BookStore.safeName(ch.title));
            BookStore.writeText(new File(d, nm), sb.toString());
        }
        return d;
    }
}
