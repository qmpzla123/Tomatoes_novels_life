package com.tomato.lite.core;

import java.util.ArrayList;
import java.util.List;

/** Plain data models shared by the downloader and UI. */
public final class Models {
    private Models() {}

    public static final class Book {
        public String bookId = "", title = "", author = "", abstractText = "", category = "",
                coverUrl = "", lastChapterTitle = "", status = "unknown", source = "";
        public long wordCount = 0, readCount = 0;
        public double score = 0;
        public boolean finished;

        public String categoryLine() {
            String c = category == null ? "" : category;
            return c.isEmpty() ? "未分类" : c;
        }
    }

    public static final class Chapter {
        public String itemId = "", title = "", volumeName = "";
        public int index = 0;
        public long wordNumber = 0;
        public String contentMd5 = "", version = "";
        /** 是否为需要订阅/付费才能读取的章节（菠萝包 VIP 章节）。 */
        public boolean vip = false;
    }

    public static final class Catalog {
        public Book book;
        public final List<Chapter> chapters = new ArrayList<>();
        public final List<String> volumes = new ArrayList<>();
        // 下载记录（library 里的明文记录文件 library/<bookId>_<书名>.txt）
        public String lastVolume = "";
        public String lastChapter = "";
        public String lastItemId = "";
        public int downLoaded = 0;
        public long markedAt = 0;
    }

    public static final class SearchResult {
        public final List<Book> books = new ArrayList<>();
        public long total = 0;
    }
}
