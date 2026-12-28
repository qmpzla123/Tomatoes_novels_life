package com.tomato.lite;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** SAF（系统文件夹选择器）桥接：URI → 路径换算、把导出结果写入所选文件夹。 */
final class Saf {
    private Saf() {}

    /** 仅当所选文件夹在「内部存储 (primary)」或 raw 路径上时能换成普通路径。 */
    static String pathFromTree(Uri tree) {
        if (tree == null) return null;
        String id;
        try {
            id = DocumentsContract.getTreeDocumentId(tree);
        } catch (Exception e) {
            return null;
        }
        if (id == null) return null;
        try {
            if (id.startsWith("primary:")) {
                String rel = id.substring("primary:".length());
                if (rel.startsWith("/")) rel = rel.substring(1);
                String base = Environment.getExternalStorageDirectory().getAbsolutePath();
                return rel.isEmpty() ? base : (base + "/" + rel);
            }
            if (id.startsWith("raw:")) {
                String p = id.substring(4);
                return p.startsWith("/") ? p : null;
            }
        } catch (Exception e) { }
        return null;
    }

    /** 所选文件夹的显示名（默认「文件夹」）。 */
    static String displayName(ContentResolver cr, Uri tree) {
        if (tree == null) return "";
        Cursor cur = null;
        try {
            String rootId = DocumentsContract.getTreeDocumentId(tree);
            Uri doc = DocumentsContract.buildDocumentUriUsingTree(tree, rootId);
            cur = cr.query(doc, new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null);
            if (cur != null && cur.moveToFirst()) {
                String n = cur.getString(0);
                if (n != null && !n.isEmpty()) return n;
            }
        } catch (Exception e) {
        } finally {
            if (cur != null) cur.close();
        }
        try {
            String id = DocumentsContract.getTreeDocumentId(tree);
            int p = id == null ? -1 : id.lastIndexOf(':');
            if (p >= 0 && p + 1 < id.length()) return id.substring(p + 1);
        } catch (Exception e) { }
        return "所选文件夹";
    }

    /** 把 sourceDir 下的内容（文件/子目录）写入所选 SAF 文件夹根目录；同名文件覆盖。 */
    static void copyIntoTree(ContentResolver cr, Uri tree, File sourceDir) throws IOException {
        if (tree == null || sourceDir == null || !sourceDir.isDirectory()) throw new IOException("所选文件夹不可用");
        String rootId = DocumentsContract.getTreeDocumentId(tree);
        File[] cs = sourceDir.listFiles();
        if (cs == null) return;
        for (File c : cs) copyNode(cr, tree, rootId, c);
    }

    /** 把单个文件或文件夹（递归）写入选中的 SAF 文件夹根目录。 */
    static void copyEntryIntoTree(ContentResolver cr, Uri tree, File src) throws IOException {
        if (tree == null || src == null || !src.exists()) throw new IOException("所选文件夹或导出文件不可用");
        String rootId = DocumentsContract.getTreeDocumentId(tree);
        copyNode(cr, tree, rootId, src);
    }

    private static void copyNode(ContentResolver cr, Uri tree, String parentDocId, File src) throws IOException {
        String name = src.getName();
        String existing = findChild(cr, tree, parentDocId, name);
        if (src.isDirectory()) {
            String dirId;
            if (existing != null) {
                dirId = existing;
            } else {
                Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, parentDocId);
                Uri created = DocumentsContract.createDocument(cr, parent, DocumentsContract.Document.MIME_TYPE_DIR, name);
                if (created == null) throw new IOException("无法创建文件夹：" + name);
                dirId = DocumentsContract.getDocumentId(created);
            }
            File[] cs = src.listFiles();
            if (cs != null) for (File c : cs) copyNode(cr, tree, dirId, c);
            return;
        }
        String docId = existing;
        if (docId == null) {
            Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, parentDocId);
            Uri created = DocumentsContract.createDocument(cr, parent, "application/octet-stream", name);
            if (created == null) throw new IOException("无法创建文件：" + name);
            docId = DocumentsContract.getDocumentId(created);
        }
        Uri docUri = DocumentsContract.buildDocumentUriUsingTree(tree, docId);
        InputStream in = new FileInputStream(src);
        OutputStream out = null;
        try {
            out = cr.openOutputStream(docUri, "wt");
            if (out == null) throw new IOException("无法写入：" + name);
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
        } finally {
            try { in.close(); } catch (Exception e) { }
            if (out != null) try { out.close(); } catch (Exception e) { }
        }
    }

    private static String findChild(ContentResolver cr, Uri tree, String parentDocId, String name) {
        Cursor cur = null;
        try {
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocId);
            cur = cr.query(children, new String[]{
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME
            }, null, null, null);
            while (cur != null && cur.moveToNext()) {
                if (name.equals(cur.getString(1))) return cur.getString(0);
            }
        } catch (Exception e) {
        } finally {
            if (cur != null) cur.close();
        }
        return null;
    }
}
