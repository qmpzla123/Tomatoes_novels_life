package com.tomato.lite.core;

import java.util.List;
import java.util.Map;

/** Parsers converting raw API JSON into Models. */
final class Par {
    private Par() {}

    static Models.Book book(Map<String, Object> raw) {
        Models.Book b = new Models.Book();
        if (raw == null) return b;
        b.bookId = first(raw, "book_id", "bookId", "id");
        b.title = first(raw, "book_name", "original_book_name", "bookName", "title");
        b.author = first(raw, "author", "author_name");
        String abs = J.str(raw.get("book_abstract_v2"));
        if (abs.isEmpty()) abs = J.str(raw.get("abstract"));
        if (abs.isEmpty()) abs = J.str(raw.get("description"));
        b.abstractText = abs;
        b.category = first(raw, "category", "category_name");
        if (b.category.isEmpty()) b.category = categoryFromV2(raw.get("categoryV2"));
        b.coverUrl = first(raw, "thumb_url", "expand_thumb_url", "thumbUri", "thumb_url_hd");
        b.wordCount = J.num(raw.get("word_number"));
        if (b.wordCount == 0) b.wordCount = J.num(raw.get("wordNumber"));
        b.readCount = J.num(raw.get("read_count"));
        if (b.readCount == 0) b.readCount = J.num(raw.get("readCount"));
        b.score = J.num(raw.get("score"));
        b.lastChapterTitle = first(raw, "last_chapter_title", "lastChapterTitle");
        String cs = J.str(raw.get("creation_status"));
        if (cs.isEmpty()) cs = J.str(raw.get("creationStatus"));
        // observed: creation_status 0 = finished, 1 = ongoing
        b.finished = "0".equals(cs);
        if (cs.isEmpty()) {
            String st = J.str(raw.get("status"));
            b.finished = "2".equals(st) || "finished".equalsIgnoreCase(st);
        }
        return b;
    }

    static String categoryFromV2(Object v) {
        if (v instanceof List) {
            List<Object> l = J.arr(v);
            if (!l.isEmpty()) return J.str(J.obj(l.get(0)).get("Name"));
        }
        return "";
    }

    static String first(Map<String, Object> raw, String... keys) {
        for (String k : keys) {
            String v = J.str(raw.get(k));
            if (!v.isEmpty()) return v;
        }
        return "";
    }

    static Models.Book findBookInCell(Object node) {
        // Depth-first search for the first object that looks like a book (has book_id and book_name).
        if (node instanceof Map) {
            Map<String, Object> m = J.obj(node);
            if (m.containsKey("book_id") && (m.containsKey("book_name") || m.containsKey("original_book_name"))) {
                return book(m);
            }
            for (Object v : m.values()) {
                Models.Book b = findBookInCell(v);
                if (b != null) return b;
            }
        } else if (node instanceof List) {
            for (Object v : (List<?>) node) {
                Models.Book b = findBookInCell(v);
                if (b != null) return b;
            }
        }
        return null;
    }

    static void collectBooks(Object node, List<Models.Book> out) {
        if (node instanceof Map) {
            Map<String, Object> m = J.obj(node);
            if (m.containsKey("book_id") && (m.containsKey("book_name") || m.containsKey("original_book_name"))) {
                out.add(book(m));
                return;
            }
            for (Object v : m.values()) collectBooks(v, out);
        } else if (node instanceof List) {
            for (Object v : (List<?>) node) collectBooks(v, out);
        }
    }
}
