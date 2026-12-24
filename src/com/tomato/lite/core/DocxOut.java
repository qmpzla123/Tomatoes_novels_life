package com.tomato.lite.core;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** DOCX（OOXML / Wordprocessing）导出：包体取自有效 docx 样板，正文按段落写出。 */
public final class DocxOut {
    private DocxOut() {}

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String para(String text, int szHalf) {
        return "<w:p><w:r><w:rPr><w:lang w:eastAsia=\"zh-CN\"/><w:sz w:val=\""
                + String.valueOf(szHalf) + "\"/></w:rPr><w:t>" + esc(text) + "</w:t></w:r></w:p>";
    }

    private static String blank() {
        return "<w:p/>";
    }

    private static String pageBreak() {
        return "<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>";
    }

    public static File exportDocx(BookStore store, Models.Catalog c, File outDir, int indentChars) throws IOException {
        File out = new File(outDir, BookStore.safeName(c.book.title) + ".docx");

        StringBuilder doc = new StringBuilder();
        doc.append(DocxWrap.DOC_HEAD);
        doc.append("<w:body>");
        doc.append(para(c.book.title, 48));
        if (c.book.author != null && !c.book.author.isEmpty()) doc.append(para("作者：" + c.book.author, 24));
        if (c.book.abstractText != null && !c.book.abstractText.isEmpty()) {
            String[] ps = c.book.abstractText.replace("\r", "").split("\n");
            for (int i = 0; i < ps.length; i++) {
                String p = ps[i].trim();
                if (p.isEmpty()) continue;
                doc.append(para(p, 22));
            }
        }
        String pad = "";
        for (int i = 0; i < Math.max(0, indentChars); i++) pad = pad + "\u3000";

        String lastVol = null;
        boolean firstChap = true;
        for (int ci = 0; ci < c.chapters.size(); ci++) {
            Models.Chapter ch = c.chapters.get(ci);
            String body = store.readChapter(ch, c.book.bookId);
            if (body == null) continue;
            if (!firstChap) doc.append(pageBreak());
            firstChap = false;
            if (ch.volumeName != null && !ch.volumeName.isEmpty() && !ch.volumeName.equals(lastVol)) {
                doc.append(para("=== " + ch.volumeName + " ===", 28));
                lastVol = ch.volumeName;
            }
            doc.append(para(ch.title, 32));
            doc.append(blank());
            String[] ps = body.replace("\r", "").split("\n");
            for (int i = 0; i < ps.length; i++) {
                String p = ps[i].trim();
                if (p.isEmpty()) continue;
                doc.append(para(pad + p, 24));
            }
        }
        doc.append(DocxWrap.DOC_TAIL);

        ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(out));
        for (int i = 0; i < DocxParts.count(); i++) {
            put(zip, DocxParts.NAMES[i], DocxParts.part(i).getBytes("UTF-8"));
        }
        put(zip, "word/document.xml", doc.toString().getBytes("UTF-8"));
        zip.close();
        return out;
    }

    private static void put(ZipOutputStream zip, String name, byte[] data) throws IOException {
        ZipEntry e = new ZipEntry(name);
        e.setMethod(ZipEntry.DEFLATED);
        zip.putNextEntry(e);
        zip.write(data);
        zip.closeEntry();
    }
}
