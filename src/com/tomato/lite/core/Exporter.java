package com.tomato.lite.core;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Export downloaded chapters as TXT or EPUB. */
public final class Exporter {
    private Exporter() {}

    public static File exportTxt(BookStore store, Models.Catalog c, File outDir, int indentChars) throws IOException {
        File out = new File(outDir, BookStore.safeName(c.book.title) + ".txt");
        StringBuilder sb = new StringBuilder();
        sb.append(c.book.title).append('\n');
        if (!c.book.author.isEmpty()) sb.append("作者：").append(c.book.author).append('\n');
        if (!c.book.abstractText.isEmpty()) {
            sb.append("\n").append(c.book.abstractText).append("\n\n");
        }
        sb.append("\n");
        String lastVol = null;
        int n = 0;
        for (Models.Chapter ch : c.chapters) {
            String text = store.readChapter(ch, c.book.bookId);
            if (text == null) continue;
            if (ch.volumeName != null && !ch.volumeName.isEmpty() && !ch.volumeName.equals(lastVol)) {
                sb.append("\n=== ").append(ch.volumeName).append(" ===\n\n");
                lastVol = ch.volumeName;
            }
            sb.append(ch.title).append("\n\n");
            if (indentChars > 0) {
                String pad = indentOf(indentChars);
                for (String p : text.split("\n")) {
                    p = p.trim();
                    if (p.isEmpty()) continue;
                    sb.append(pad).append(p).append('\n');
                }
                sb.append('\n');
            } else {
                sb.append(text).append("\n\n");
            }
            n++;
        }
        FileOutputStream fos = new FileOutputStream(out);
        fos.write(sb.toString().getBytes("UTF-8"));
        fos.close();
        return out;
    }

    /** 更新时用：把 fromPos 起的新章节追到已有 TXT 文件末尾（没有该文件就整本导出）。 */
    public static File appendTxt(BookStore store, Models.Catalog c, File outDir, int indentChars, int fromPos) throws IOException {
        File out = new File(outDir, BookStore.safeName(c.book.title) + ".txt");
        if (!out.exists()) return exportTxt(store, c, outDir, indentChars);
        String old = BookStore.readText(out);
        StringBuilder sb = new StringBuilder(old);
        String lastVol = null;
        // 找旧文件里最后一个卷标题，避免卷名重复输出
        int p0 = 0;
        while (true) {
            int i0 = old.indexOf("=== ", p0);
            if (i0 < 0) break;
            int i1 = old.indexOf(" ===", i0 + 4);
            if (i1 < 0) break;
            lastVol = old.substring(i0 + 4, i1).trim();
            p0 = i1 + 4;
        }
        for (int i = fromPos; i < c.chapters.size(); i++) {
            Models.Chapter ch = c.chapters.get(i);
            String text = store.readChapter(ch, c.book.bookId);
            if (text == null) continue;
            if (ch.volumeName != null && !ch.volumeName.isEmpty() && !ch.volumeName.equals(lastVol)) {
                sb.append("\n=== ").append(ch.volumeName).append(" ===\n\n");
                lastVol = ch.volumeName;
            }
            sb.append(ch.title).append("\n\n");
            if (indentChars > 0) {
                String pad = indentOf(indentChars);
                for (String pg : text.split("\n")) {
                    pg = pg.trim();
                    if (pg.isEmpty()) continue;
                    sb.append(pad).append(pg).append('\n');
                }
                sb.append('\n');
            } else {
                sb.append(text).append("\n\n");
            }
        }
        BookStore.writeText(out, sb.toString());
        return out;
    }

    public static File exportEpub(BookStore store, Models.Catalog c, File outDir, int indentChars) throws IOException {
        File out = new File(outDir, BookStore.safeName(c.book.title) + ".epub");
        ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(out));
        // mimetype must be first and stored
        ZipEntry mt = new ZipEntry("mimetype");
        mt.setMethod(ZipEntry.STORED);
        byte[] mtb = "application/epub+zip".getBytes("UTF-8");
        mt.setSize(mtb.length);
        CRC32 crc = new CRC32();
        crc.update(mtb);
        mt.setCrc(crc.getValue());
        zip.putNextEntry(mt);
        zip.write(mtb);
        zip.closeEntry();

        StringBuilder manifest = new StringBuilder();
        StringBuilder spine = new StringBuilder();
        StringBuilder nav = new StringBuilder();
        int n = 0;
        for (Models.Chapter ch : c.chapters) {
            String text = store.readChapter(ch, c.book.bookId);
            if (text == null) continue;
            n++;
            String id = "ch" + String.format("%05d", n);
            String name = "OEBPS/" + id + ".xhtml";
            manifest.append("<item id=\"").append(id).append("\" href=\"").append(id)
                    .append(".xhtml\" media-type=\"application/xhtml+xml\"/>");
            spine.append("<itemref idref=\"").append(id).append("\"/>");
            StringBuilder x = new StringBuilder();
            x.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
                    .append("<!DOCTYPE html>\n<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><meta charset=\"utf-8\"/>")
                    .append("<title>").append(esc(ch.title)).append("</title></head><body>")
                    .append("<h2>").append(esc(ch.title)).append("</h2>");
            for (String p : text.split("\n")) {
                p = p.trim();
                if (!p.isEmpty()) x.append("<p style=\"text-indent: ").append(String.valueOf(indentChars)).append("em\">").append(esc(p)).append("</p>\n");
            }
            x.append("</body></html>");
            put(zip, name, x.toString().getBytes("UTF-8"));
        }
        String title = esc(c.book.title);
        String author = esc(c.book.author);
        StringBuilder opf = new StringBuilder();
        opf.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
                .append("<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\" unique-identifier=\"bookid\">")
                .append("<metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">")
                .append("<dc:identifier id=\"bookid\">").append(esc(c.book.bookId)).append("</dc:identifier>")
                .append("<dc:title>").append(title).append("</dc:title>")
                .append("<dc:language>zh-CN</dc:language>");
        if (!author.isEmpty()) opf.append("<dc:creator>").append(author).append("</dc:creator>");
        opf.append("<meta property=\"dcterms:modified\">").append(isoNow()).append("</meta>")
                .append("</metadata><manifest>")
                .append("<item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>")
                .append("<item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/>")
                .append(manifest)
                .append("</manifest><spine toc=\"ncx\">")
                .append(spine)
                .append("</spine></package>");
        put(zip, "OEBPS/content.opf", opf.toString().getBytes("UTF-8"));
        put(zip, "META-INF/container.xml", ("<?xml version=\"1.0\"?>\n<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">"
                + "<rootfiles><rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles></container>").getBytes("UTF-8"));
        StringBuilder navHtml = new StringBuilder();
        navHtml.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<!DOCTYPE html>\n<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\"><head><title>目录</title></head><body><nav epub:type=\"toc\"><ol>");
        int k = 0;
        for (Models.Chapter ch : c.chapters) {
            if (store.readChapter(ch, c.book.bookId) == null) continue;
            k++;
            navHtml.append("<li><a href=\"ch").append(String.format("%05d", k)).append(".xhtml\">").append(esc(ch.title)).append("</a></li>");
        }
        navHtml.append("</ol></nav></body></html>");
        put(zip, "OEBPS/nav.xhtml", navHtml.toString().getBytes("UTF-8"));
        StringBuilder ncx = new StringBuilder();
        ncx.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<ncx xmlns=\"http://www.daisy.org/z3986/2005/ncx/\" version=\"2005-1\"><head><meta name=\"dtb:uid\" content=\"").append(esc(c.book.bookId)).append("\"/></head><docTitle><text>").append(title).append("</text></docTitle><navMap>");
        k = 0;
        for (Models.Chapter ch : c.chapters) {
            if (store.readChapter(ch, c.book.bookId) == null) continue;
            k++;
            ncx.append("<navPoint id=\"np").append(k).append("\" playOrder=\"").append(k).append("\"><navLabel><text>").append(esc(ch.title)).append("</text></navLabel><content src=\"ch").append(String.format("%05d", k)).append(".xhtml\"/></navPoint>");
        }
        ncx.append("</navMap></ncx>");
        put(zip, "OEBPS/toc.ncx", ncx.toString().getBytes("UTF-8"));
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

    /** 首行缩进：全角空格。n<=0 不缩进。 */
    private static String indentOf(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append('\u3000');
        return sb.toString();
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String isoNow() {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'");
        f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        return f.format(new java.util.Date());
    }
}
