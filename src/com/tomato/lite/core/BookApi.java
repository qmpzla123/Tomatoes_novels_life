package com.tomato.lite.core;

/** Common source API used by the UI and the downloader (Fanqie official / fanqie-compatible / SFACG). */
public interface BookApi {
    Models.SearchResult search(String keyword, int offset, int count) throws Exception;

    Models.Catalog catalog(String bookId) throws Exception;

    FqClient.ChapterResult chapter(String bookId, String itemId) throws Exception;

    void slowDown();

    void speedUp();
}
