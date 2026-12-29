package com.tomato.lite.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/** Minimal HTTP wrapper around HttpURLConnection with gzip handling. */
final class FqHttp {
    static final class Resp {
        int code;
        byte[] body;
        final List<String> setCookie = new ArrayList<String>();
        String text() { return FqCrypto.utf8(body == null ? new byte[0] : body); }
    }

    static Resp request(String method, String url, Map<String, String> headers, byte[] body, int timeoutMs) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(Math.min(timeoutMs, 15000));
        c.setReadTimeout(timeoutMs);
        c.setInstanceFollowRedirects(true);
        c.setUseCaches(false);
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                String k = e.getKey();
                String v = e.getValue();
                if (k == null || v == null || v.isEmpty()) continue;
                if (k.equalsIgnoreCase("Accept-Encoding")) continue;
                c.setRequestProperty(k, v);
            }
        }
        c.setRequestProperty("Accept-Encoding", "gzip");
        if (body != null) {
            c.setDoOutput(true);
            if (c.getRequestProperty("Content-Type") == null) {
                c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            }
            OutputStream os = c.getOutputStream();
            os.write(body);
            os.close();
        }
        Resp r = new Resp();
        r.code = c.getResponseCode();
        try {
            Map<String, List<String>> hf = c.getHeaderFields();
            if (hf != null) {
                for (Map.Entry<String, List<String>> e : hf.entrySet()) {
                    if (e.getKey() != null && e.getKey().equalsIgnoreCase("set-cookie") && e.getValue() != null) {
                        r.setCookie.addAll(e.getValue());
                    }
                }
            }
        } catch (Exception e) { }
        InputStream in;
        try {
            in = r.code >= 400 ? c.getErrorStream() : c.getInputStream();
        } catch (IOException e) {
            in = null;
        }
        if (in != null) {
            String enc = c.getContentEncoding();
            if (enc != null && enc.toLowerCase().contains("gzip")) {
                in = new GZIPInputStream(in);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            r.body = out.toByteArray();
        } else {
            r.body = new byte[0];
        }
        c.disconnect();
        return r;
    }
}
