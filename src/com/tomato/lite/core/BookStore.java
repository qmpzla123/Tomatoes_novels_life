package com.tomato.lite.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** File-backed book library: metadata, downloaded chapters, exports. */
public final class BookStore {
    private final File root;

    public BookStore(File root) {
        this.root = root;
        if (!root.exists()) root.mkdirs();
    }

    public File root() { return root; }

    public static String safeName(String name) {
        if (name == null) return "book";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < name.length() && sb.length() < 60; i++) {
            char c = name.charAt(i);
            if (c == '/' || c == '\\' || c == ':' || c == '*' || c == '?' || c == '"' || c == '<' || c == '>'
                    || c == '|' || c < 0x20) continue;
            sb.append(c);
        }
        String s = sb.toString().trim();
        return s.isEmpty() ? "book" : s;
    }

    public File bookDir(String bookId) {
        File f = new File(root, bookId);
        if (!f.exists()) f.mkdirs();
        return f;
    }

    public File chaptersDir(String bookId) {
        File f = new File(bookDir(bookId), "chapters");
        if (!f.exists()) f.mkdirs();
        return f;
    }

    public File chapterFile(String bookId, int index, String itemId) {
        return new File(chaptersDir(bookId), String.format("%05d_%s.txt", index + 1, itemId));
    }

    public boolean hasChapter(String bookId, int index, String itemId) {
        File f = chapterFile(bookId, index, itemId);
        return f.exists() && f.length() > 0;
    }

    public void writeChapter(String bookId, int index, String itemId, String title, String text) throws IOException {
        File f = chapterFile(bookId, index, itemId);
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        try {
            out.write(text.getBytes("UTF-8"));
        } finally {
            out.close();
        }
        if (!tmp.renameTo(f)) {
            // fallback: overwrite
            FileOutputStream o2 = new FileOutputStream(f);
            FileInputStream in = new FileInputStream(tmp);
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0) o2.write(b, 0, n);
            in.close(); o2.close(); tmp.delete();
        }
    }

    public String readChapter(Models.Chapter ch, String bookId) {
        File f = chapterFile(bookId, ch.index, ch.itemId);
        if (!f.exists()) return null;
        try {
            FileInputStream in = new FileInputStream(f);
            byte[] b = new byte[(int) f.length()];
            int off = 0, n;
            while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
            in.close();
            return new String(b, 0, off, "UTF-8");
        } catch (IOException e) {
            return null;
        }
    }

    public int downloadedCount(Models.Catalog c) {
        if (c == null) return 0;
        int n = 0;
        for (Models.Chapter ch : c.chapters) if (hasChapter(c.book.bookId, ch.index, ch.itemId)) n++;
        return n;
    }

    // ---------- meta ----------
    public void saveCatalog(Models.Catalog c) {
        Map<String, Object> m = new LinkedHashMap<>();
        Models.Book b = c.book;
        m.put("bookId", b.bookId);
        m.put("title", b.title);
        m.put("author", b.author);
        m.put("abstract", b.abstractText);
        m.put("category", b.category);
        m.put("coverUrl", b.coverUrl);
        m.put("wordCount", b.wordCount);
        m.put("readCount", b.readCount);
        m.put("score", b.score);
        m.put("finished", b.finished);
        m.put("lastChapterTitle", b.lastChapterTitle);
        m.put("source", b.source);
        m.put("volumes", c.volumes);
        List<Object> chs = new ArrayList<>();
        for (Models.Chapter ch : c.chapters) {
            Map<String, Object> cm = new LinkedHashMap<>();
            cm.put("itemId", ch.itemId);
            cm.put("title", ch.title);
            cm.put("volumeName", ch.volumeName);
            cm.put("index", ch.index);
            cm.put("wordNumber", ch.wordNumber);
            cm.put("contentMd5", ch.contentMd5);
            cm.put("version", ch.version);
            cm.put("vip", ch.vip);
            chs.add(cm);
        }
        m.put("chapters", chs);
        m.put("updatedAt", System.currentTimeMillis());
        writeText(new File(bookDir(b.bookId), "book.json"), J.stringify(m));
    }

    public Models.Catalog loadCatalog(String bookId) {
        File f = new File(root, bookId + "/book.json");
        if (!f.exists()) {
            // 找 library/<bookId>_xxx.txt 明文记录
            File[] fs = root.listFiles();
            if (fs != null) {
                for (File g : fs) {
                    if (g.isDirectory()) continue;
                    String nm = g.getName();
                    if (nm.startsWith(bookId + "_") && nm.endsWith(".txt")) return loadRecord(g);
                }
            }
            return null;
        }
        try {
            String text = readText(f);
            Map<String, Object> m = J.obj(J.parse(text));
            Models.Catalog c = new Models.Catalog();
            Models.Book b = new Models.Book();
            b.bookId = J.str(m.get("bookId"));
            b.title = J.str(m.get("title"));
            b.author = J.str(m.get("author"));
            b.abstractText = J.str(m.get("abstract"));
            b.category = J.str(m.get("category"));
            b.coverUrl = J.str(m.get("coverUrl"));
            b.wordCount = J.num(m.get("wordCount"));
            b.readCount = J.num(m.get("readCount"));
            b.score = J.num(m.get("score"));
            b.finished = J.bool(m.get("finished"));
            b.lastChapterTitle = J.str(m.get("lastChapterTitle"));
            b.source = J.str(m.get("source"));
            c.book = b;
            for (Object v : J.arr(m.get("volumes"))) c.volumes.add(J.str(v));
            for (Object v : J.arr(m.get("chapters"))) {
                Map<String, Object> cm = J.obj(v);
                Models.Chapter ch = new Models.Chapter();
                ch.itemId = J.str(cm.get("itemId"));
                ch.title = J.str(cm.get("title"));
                ch.volumeName = J.str(cm.get("volumeName"));
                ch.index = (int) J.num(cm.get("index"));
                ch.wordNumber = J.num(cm.get("wordNumber"));
                ch.contentMd5 = J.str(cm.get("contentMd5"));
                ch.version = J.str(cm.get("version"));
                ch.vip = J.bool(cm.get("vip"));
                c.chapters.add(ch);
            }
            return c;
        } catch (Exception e) {
            return null;
        }
    }

    // ---------- 明文下载记录（library/<bookId>_<书名>.txt） ----------

    public static String recordFileName(String bookId, String title) {
        return bookId + "_" + safeName(title) + ".txt";
    }

    public File recordFile(Models.Catalog c) {
        return new File(root, recordFileName(c.book.bookId, c.book.title));
    }

    /** 写这本书的明文下载记录（不含任何正文），并删掉老的书目录（分章 + book.json）。 */
    public void saveRecord(Models.Catalog c) {
        Models.Book b = c.book;
        StringBuilder sb = new StringBuilder();
        sb.append("书号：").append(b.bookId).append('\n');
        sb.append("书名：").append(b.title).append('\n');
        sb.append("作者：").append(b.author).append('\n');
        sb.append("已下载章数：").append(c.downLoaded).append('\n');
        sb.append("已下载到卷：").append(c.lastVolume == null ? "" : c.lastVolume).append('\n');
        sb.append("已下载到章：").append(c.lastChapter == null ? "" : c.lastChapter).append('\n');
        sb.append("章节ID：").append(c.lastItemId == null ? "" : c.lastItemId).append('\n');
        sb.append("来源：").append(b.source == null ? "" : b.source).append('\n');
        sb.append("最后下载：").append(c.markedAt).append('\n');
        writeText(recordFile(c), sb.toString());
        // library 里这本书只留这份明文记录：删掉书目录（分章与 book.json）
        deleteRecursive(new File(root, b.bookId));
    }

    public Models.Catalog loadRecord(File f) {
        try {
            String text = readText(f);
            Models.Catalog c = new Models.Catalog();
            Models.Book b = new Models.Book();
            c.book = b;
            String nm = f.getName();
            if (nm.endsWith(".txt")) b.title = nm.substring(0, nm.length() - 4);
            String[] lines = text.split("\n");
            for (String ln : lines) {
                int p = ln.indexOf("：");
                if (p <= 0) continue;
                String k = ln.substring(0, p).trim();
                String v = ln.substring(p + 1).trim();
                if (k.equals("书号")) b.bookId = v;
                else if (k.equals("书名")) b.title = v;
                else if (k.equals("作者")) b.author = v;
                else if (k.equals("已下载章数")) c.downLoaded = (int) J.num(v);
                else if (k.equals("已下载到卷")) c.lastVolume = v;
                else if (k.equals("已下载到章")) c.lastChapter = v;
                else if (k.equals("章节ID")) c.lastItemId = v;
                else if (k.equals("来源")) b.source = v;
                else if (k.equals("最后下载")) c.markedAt = J.num(v);
            }
            if (b.bookId.isEmpty()) return null;
            return c;
        } catch (Exception e) {
            return null;
        }
    }

    /** 目录里最后一个「已有分章文件」的位置（按文件实际存在算，找不到返回 -1）。 */
    public int lastDownloadedPos(Models.Catalog c) {
        if (c == null) return -1;
        for (int i = c.chapters.size() - 1; i >= 0; i--) {
            Models.Chapter ch = c.chapters.get(i);
            if (hasChapter(c.book.bookId, ch.index, ch.itemId)) return i;
        }
        return -1;
    }

    /** 记录里「已下载到」的章节在目录列表中的位置（找不到返回 -1）。 */
    public static int markPosition(Models.Catalog c) {
        if (c == null || c.lastItemId == null || c.lastItemId.isEmpty()) return -1;
        for (int i = 0; i < c.chapters.size(); i++) {
            if (c.lastItemId.equals(c.chapters.get(i).itemId)) return i;
        }
        if (c.lastChapter != null && !c.lastChapter.isEmpty()) {
            for (int i = c.chapters.size() - 1; i >= 0; i--) {
                if (c.lastChapter.equals(c.chapters.get(i).title)) return i;
            }
        }
        return -1;
    }

    /** 更新用：把远端新增加的章节接到本地目录后面。本地已有的章节（含已下载文件与序号）原样不动。 */
    public static Models.Catalog mergeForUpdate(Models.Catalog local, Models.Catalog remote) {
        if (local == null) return remote;
        if (remote == null) return local;
        Models.Catalog out = new Models.Catalog();
        out.book = remote.book != null ? remote.book : local.book;
        if (out.book != null && (out.book.source == null || out.book.source.isEmpty())
                && local.book != null && local.book.source != null) {
            out.book.source = local.book.source;
        }
        out.lastVolume = local.lastVolume;
        out.lastChapter = local.lastChapter;
        out.lastItemId = local.lastItemId;
        out.downLoaded = local.downLoaded;
        out.markedAt = local.markedAt;
        if (out.book.bookId == null || out.book.bookId.isEmpty()) out.book.bookId = local.book.bookId;
        Map<String, Object> seen = new LinkedHashMap<>();
        for (Models.Chapter ch : local.chapters) {
            out.chapters.add(ch);
            seen.put(ch.itemId, "1");
            if (ch.volumeName != null && !ch.volumeName.isEmpty()
                    && (out.volumes.isEmpty() || !out.volumes.get(out.volumes.size() - 1).equals(ch.volumeName)))
                out.volumes.add(ch.volumeName);
        }
        if (remote.chapters != null) {
            for (Models.Chapter r : remote.chapters) {
                if (r.itemId == null || r.itemId.isEmpty()) continue;
                if (seen.containsKey(r.itemId)) continue;
                Models.Chapter ch = new Models.Chapter();
                ch.itemId = r.itemId;
                ch.title = r.title;
                ch.volumeName = r.volumeName;
                ch.wordNumber = r.wordNumber;
                ch.contentMd5 = r.contentMd5;
                ch.version = r.version;
                ch.vip = r.vip;
                ch.index = out.chapters.size();
                out.chapters.add(ch);
                seen.put(ch.itemId, "1");
                if (ch.volumeName != null && !ch.volumeName.isEmpty()
                        && (out.volumes.isEmpty() || !out.volumes.get(out.volumes.size() - 1).equals(ch.volumeName)))
                    out.volumes.add(ch.volumeName);
            }
        }
        return out;
    }

    public List<Models.Catalog> listBooks() {
        List<Models.Catalog> out = new ArrayList<>();
        File[] dirs = root.listFiles();
        if (dirs == null) return out;
        for (File d : dirs) {
            if (d.isDirectory()) {
                Models.Catalog c = loadCatalog(d.getName());
                if (c != null) out.add(c);
            } else if (d.getName().endsWith(".txt")) {
                Models.Catalog c = loadRecord(d);
                if (c != null) out.add(c);
            }
        }
        Collections.sort(out, new Comparator<Models.Catalog>() {
            public int compare(Models.Catalog a, Models.Catalog b) {
                return Long.compare(touchOf(b), touchOf(a));
            }
        });
        return out;
    }

    private long touchOf(Models.Catalog c) {
        try {
            if (c.markedAt > 0) return c.markedAt;
            File f = recordFile(c);
            if (f.exists()) return f.lastModified();
            File g = new File(root, c.book.bookId + "/book.json");
            return g.exists() ? g.lastModified() : 0;
        } catch (Exception e) { return 0; }
    }

    public void deleteBook(String bookId) {
        deleteRecursive(new File(root, bookId));
    }

    public static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] cs = f.listFiles();
            if (cs != null) for (File c : cs) deleteRecursive(c);
        }
        f.delete();
    }

    static String readText(File f) throws IOException {
        FileInputStream in = new FileInputStream(f);
        byte[] b = new byte[(int) f.length()];
        int off = 0, n;
        while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
        in.close();
        return new String(b, 0, off, "UTF-8");
    }

    static void writeText(File f, String s) {
        try {
            File parent = f.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            OutputStream out = new FileOutputStream(f);
            out.write(s.getBytes("UTF-8"));
            out.close();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
