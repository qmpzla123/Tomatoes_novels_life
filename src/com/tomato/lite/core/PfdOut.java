package com.tomato.lite.core;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** 简易 PDF 生成：使用预定义中文字体 CIDFontType0（STSongStd-Light / UniaGB-UCS2-H）。 */
public final class PfdOut {
    private PfdOut() {}

    private static final char[] HEY = {'0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'a', 'b', 'c', 'd', 'e', 'f'};

    private static String hex4(int v) {
        StringBuilder sb = new StringBuilder();
        sb.append(HEY[(v >> 12) & 15]);
        sb.append(HEY[(v >> 8) & 15]);
        sb.append(HEY[(v >> 4) & 15]);
        sb.append(HEY[v & 15]);
        return sb.toString();
    }

    /** 文本转 UTF-16BE 十六进制（UniGB CMap 要的 Unicode 码）。 */
    private static String hexText(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) sb.append(hex4(s.charAt(i) & 0xFFFF));
        return sb.toString();
    }

    private static String pad10(int v) {
        String s = String.valueOf(v);
        StringBuilder sb = new StringBuilder();
        for (int i = s.length(); i < 10; i++) sb.append('0');
        sb.append(s);
        return sb.toString();
    }

    private static String fontDict() {
        StringBuilder sb = new StringBuilder();
        sb.append("<< /Type /Font /Subtype /Type0 /BaseFont /STSongStd-Light-UniGB-UCS2-H ");
        sb.append("/Encoding /UniGB-UCS2-H ");
        sb.append("/DescendantFonts [ /CIDFontType0 << ");
        sb.append("/Type /Font /Subtype /CIDFontType0 ");
        sb.append("/BaseFont /STSongStd-Light ");
        sb.append("/CIDSystemInfo << /Registry (Adobe) /Ordering (GB1) /Supplement 2 >> ");
        sb.append("/FontDescriptor << /Type /FontDescriptor /FontName /STSongStd-Light ");
        sb.append("/FontBBox [-25 -254 1000 880] /Ascent 752 /Descent -271 /CapHeight 737 ");
        sb.append("/ItalicAngle 0 /StemV 58 /Flags 6 ");
        sb.append("/Style << /Panose <000000000400000000000000> >> >> ");
        sb.append("/DW 1000 ");
        sb.append(">> ] >>");
        return sb.toString();
    }

    /** 把一段文字按宽度折行（每字符按 1 em 算）。 */
    private static void addWrapped(List<String> lines, List<Integer> sizes, String text, int size, int maxChars) {
        if (text == null) return;
        String t = text.replace("\r", "");
        String[] ps = t.split("\n");
        for (int i = 0; i < ps.length; i++) {
            String p = ps[i].trim();
            if (p.isEmpty()) continue;
            int from = 0;
            while (from < p.length()) {
                int to = Math.min(p.length(), from + Math.max(8, maxChars));
                lines.add(p.substring(from, to));
                sizes.add(size);
                from = to;
            }
        }
    }

    private static List<String> buildPages(BookStore store, Models.Catalog c, int indentChars) {
        List<String> texts = new ArrayList<String>();
        List<Integer> sizes = new ArrayList<Integer>();

        addWrapped(texts, sizes, c.book.title, 24, 22);
        if (c.book.author != null && !c.book.author.isEmpty()) addWrapped(texts, sizes, "作者：" + c.book.author, 12, 40);
        if (c.book.abstractText != null && !c.book.abstractText.isEmpty()) {
            addWrapped(texts, sizes, c.book.abstractText, 11, 42);
        }

        String pad = "";
        for (int i = 0; i < Math.max(0, indentChars); i++) pad = pad + "\u3000";

        String lastVol = null;
        int chapAdded = 0;
        for (int ci = 0; ci < c.chapters.size(); ci++) {
            Models.Chapter ch = c.chapters.get(ci);
            String body = store.readChapter(ch, c.book.bookId);
            if (body == null) continue;
            chapAdded++;
            if (ch.volumeName != null && !ch.volumeName.isEmpty() && !ch.volumeName.equals(lastVol)) {
                addWrapped(texts, sizes, "=== " + ch.volumeName + " ===", 14, 32);
                lastVol = ch.volumeName;
            }
            addWrapped(texts, sizes, ch.title, 16, 28);
            addWrapped(texts, sizes, " ", 8, 40);
            String[] ps = body.replace("\r", "").split("\n");
            for (int i = 0; i < ps.length; i++) {
                String p = ps[i].trim();
                if (p.isEmpty()) continue;
                addWrapped(texts, sizes, pad + p, 12, 39);
            }
            addWrapped(texts, sizes, " ", 8, 40);
        }

        List<String> pages = new ArrayList<String>();
        StringBuilder cur = new StringBuilder();
        int y = 790;
        boolean hasLine = false;
        for (int i = 0; i < texts.size(); i++) {
            int sz = sizes.get(i);
            int lh = (int) (sz * 1.55) + 2;
            if (y - lh < 56) {
                if (hasLine) {
                    pages.add(cur.toString());
                    cur = new StringBuilder();
                    y = 790;
                    hasLine = false;
                }
            }
            cur.append("BT /F1 ").append(String.valueOf(sz)).append(" Tf 1 0 0 1 60 ")
                    .append(String.valueOf(y)).append(" Tm <").append(hexText(texts.get(i))).append("> Tj ET\n");
            y -= lh;
            hasLine = true;
        }
        if (hasLine) pages.add(cur.toString());
        if (pages.isEmpty()) {
            pages.add("BT /F1 12 Tf 1 0 0 1 60 790 Tm <" + hexText(c.book.title) + "> Tj ET\n");
        }
        return pages;
    }

    public static File exportPdf(BookStore store, Models.Catalog c, File outDir, int indentChars) throws IOException {
        File out = new File(outDir, BookStore.safeName(c.book.title) + ".pdf");
        List<String> pages = buildPages(store, c, indentChars);
        int nPages = pages.size();

        List<String> objs = new ArrayList<String>();
        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < nPages; i++) {
            kids.append(String.valueOf(4 + i * 2)).append(" 0 R ");
        }
        objs.add("<< /Type /Catalog /Pages 2 0 R >>");                       // 1
        objs.add("<< /Type /Pages /Count " + nPages + " /Kids [" + kids + "] >>"); // 2
        objs.add(fontDict());                                                  // 3
        for (int i = 0; i < nPages; i++) {
            int contObj = 5 + i * 2;
            objs.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
                    + "/Resources << /Font << /F1 3 0 R >> >> /Contents " + contObj + " 0 R >>");
            String s = pages.get(i);
            objs.add("<< /Length " + s.getBytes("UTF-8").length + " >> stream\n" + s + "\nendstream");
        }

        StringBuilder pdf = new StringBuilder();
        pdf.append("%PDF-1.4\n");
        int n = objs.size();
        int[] offs = new int[n + 1];
        for (int i = 0; i < n; i++) {
            int num = i + 1;
            offs[num] = pdf.length();
            pdf.append(num).append(" 0 obj\n").append(objs.get(i - 0)).append("\nendobj\n");
        }
        int xref = pdf.length();
        pdf.append("xref\n0 ").append(String.valueOf(n + 1)).append("\n");
        pdf.append("0000000000 65535 f \n");
        for (int i = 1; i <= n; i++) {
            pdf.append(pad10(offs[i])).append(" 00000 n \n");
        }
        pdf.append("trailer\n<< /Size ").append(String.valueOf(n + 1)).append(" /Root 1 0 R >>\n");
        pdf.append("startxref\n").append(pad10(xref)).append("\n%%EOF\n");

        FileOutputStream fos = new FileOutputStream(out);
        fos.write(pdf.toString().getBytes("UTF-8"));
        fos.close();
        return out;
    }
}
