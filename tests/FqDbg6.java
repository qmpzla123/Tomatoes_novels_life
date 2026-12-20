package com.tomato.lite.core;
import java.util.*;
public class FqDbg6 {
  public static void main(String[] a) throws Exception {
    FqClient c = new FqClient(new FqClient.MemoryStore(), 30000);
    try {
      Models.SearchResult sr = c.search("诡秘之主", 0, 10);
      System.out.println("books=" + sr.books.size() + " total=" + sr.total);
    } catch (Exception e) { System.out.println("ERR " + e.getMessage()); }
  }
}
