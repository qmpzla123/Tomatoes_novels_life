package com.tomato.lite.core;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Small crypto/hash/encoding helpers used by the signing layer. No Android dependencies. */
final class FqCrypto {
    private FqCrypto() {}

    static final char[] HEX_LOWER = "0123456789abcdef".toCharArray();
    static final char[] HEX_UPPER = "0123456789ABCDEF".toCharArray();
    static final char[] B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();

    static String hex(byte[] b) {
        char[] out = new char[b.length * 2];
        for (int i = 0; i < b.length; i++) {
            int v = b[i] & 0xFF;
            out[i * 2] = HEX_LOWER[v >>> 4];
            out[i * 2 + 1] = HEX_LOWER[v & 15];
        }
        return new String(out);
    }

    static String hexUpper(byte[] b) {
        char[] out = new char[b.length * 2];
        for (int i = 0; i < b.length; i++) {
            int v = b[i] & 0xFF;
            out[i * 2] = HEX_UPPER[v >>> 4];
            out[i * 2 + 1] = HEX_UPPER[v & 15];
        }
        return new String(out);
    }

    static byte[] unhex(String s) {
        int n = s.length() / 2;
        byte[] out = new byte[n];
        for (int i = 0; i < n; i++) {
            out[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    /** Constant-time-ish base64 encoding (standard alphabet, with padding). */
    static String b64(byte[] data) {
        StringBuilder sb = new StringBuilder((data.length + 2) / 3 * 4);
        int i = 0;
        while (i + 2 < data.length) {
            int v = ((data[i] & 0xFF) << 16) | ((data[i + 1] & 0xFF) << 8) | (data[i + 2] & 0xFF);
            sb.append(B64[(v >>> 18) & 63]).append(B64[(v >>> 12) & 63])
              .append(B64[(v >>> 6) & 63]).append(B64[v & 63]);
            i += 3;
        }
        if (i < data.length) {
            int v = (data[i] & 0xFF) << 16;
            boolean two = i + 1 < data.length;
            if (two) v |= (data[i + 1] & 0xFF) << 8;
            sb.append(B64[(v >>> 18) & 63]).append(B64[(v >>> 12) & 63]);
            sb.append(two ? B64[(v >>> 6) & 63] : '=').append('=');
        }
        return sb.toString();
    }

    static byte[] unb64(String s) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(s.length() * 3 / 4 + 3);
        int acc = 0, bits = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int v;
            if (c >= 'A' && c <= 'Z') v = c - 'A';
            else if (c >= 'a' && c <= 'z') v = c - 'a' + 26;
            else if (c >= '0' && c <= '9') v = c - '0' + 52;
            else if (c == '+') v = 62;
            else if (c == '/') v = 63;
            else if (c == '=') break;
            else continue;
            acc = (acc << 6) | v;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                out.write((acc >> bits) & 0xFF);
            }
        }
        return out.toByteArray();
    }

    static byte[] md5(byte[] data) {
        try {
            return MessageDigest.getInstance("MD5").digest(data);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static byte[] sha512(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-512").digest(data);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static byte[] sha1(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-1").digest(data);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static byte[] concat(byte[]... parts) {
        int n = 0;
        for (byte[] p : parts) n += p.length;
        byte[] out = new byte[n];
        int o = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, out, o, p.length);
            o += p.length;
        }
        return out;
    }

    static byte[] le32(int v) {
        return new byte[]{(byte) v, (byte) (v >>> 8), (byte) (v >>> 16), (byte) (v >>> 24)};
    }

    static byte[] le64(long v) {
        byte[] b = new byte[8];
        for (int i = 0; i < 8; i++) b[i] = (byte) (v >>> (8 * i));
        return b;
    }

    static byte[] be32(int v) {
        return new byte[]{(byte) (v >>> 24), (byte) (v >>> 16), (byte) (v >>> 8), (byte) v};
    }

    static int readLE32(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8) | ((b[off + 2] & 0xFF) << 16) | ((b[off + 3] & 0xFF) << 24);
    }

    static int readBE32(byte[] b, int off) {
        return ((b[off] & 0xFF) << 24) | ((b[off + 1] & 0xFF) << 16) | ((b[off + 2] & 0xFF) << 8) | (b[off + 3] & 0xFF);
    }

    static long readLE64(byte[] b, int off) {
        long v = 0;
        for (int i = 0; i < 8; i++) v |= (long) (b[off + i] & 0xFF) << (8 * i);
        return v;
    }

    static void writeLE32(byte[] b, int off, int v) {
        b[off] = (byte) v; b[off + 1] = (byte) (v >>> 8);
        b[off + 2] = (byte) (v >>> 16); b[off + 3] = (byte) (v >>> 24);
    }

    static void writeLE64(byte[] b, int off, long v) {
        for (int i = 0; i < 8; i++) b[off + i] = (byte) (v >>> (8 * i));
    }

    static void writeBE32(byte[] b, int off, int v) {
        b[off] = (byte) (v >>> 24); b[off + 1] = (byte) (v >>> 16);
        b[off + 2] = (byte) (v >>> 8); b[off + 3] = (byte) v;
    }

    static int rotl32(int x, int n) {
        n &= 31;
        return n == 0 ? x : (x << n) | (x >>> (32 - n));
    }

    static int rotr32(int x, int n) {
        n &= 31;
        return n == 0 ? x : (x >>> n) | (x << (32 - n));
    }

    static byte[] sm3(byte[] msg) {
        long bitLen = (long) msg.length * 8L;
        int padLen = (64 - ((msg.length + 9) % 64)) % 64;
        byte[] padded = new byte[msg.length + 1 + padLen + 8];
        System.arraycopy(msg, 0, padded, 0, msg.length);
        padded[msg.length] = (byte) 0x80;
        for (int i = 0; i < 8; i++) padded[padded.length - 1 - i] = (byte) (bitLen >>> (8 * i));
        int[] h = {0x7380166F, 0x4914B2B9, 0x172442D7, 0xDA8A0600,
                0xA96F30BC, 0x163138AA, 0xE38DEE4D, 0xB0FB0E4E};
        int[] w = new int[68];
        int[] wp = new int[64];
        for (int off = 0; off < padded.length; off += 64) {
            for (int i = 0; i < 16; i++) w[i] = readBE32(padded, off + i * 4);
            for (int j = 16; j < 68; j++) {
                int x = w[j - 16] ^ w[j - 9] ^ rotl32(w[j - 3], 15);
                w[j] = sm3P1(x) ^ rotl32(w[j - 13], 7) ^ w[j - 6];
            }
            for (int j = 0; j < 64; j++) wp[j] = w[j] ^ w[j + 4];
            int a = h[0], b = h[1], c = h[2], d = h[3], e = h[4], f = h[5], g = h[6], hh = h[7];
            for (int j = 0; j < 64; j++) {
                int tj = j < 16 ? 0x79CC4519 : 0x7A879D8A;
                int ss1 = rotl32(rotl32(a, 12) + e + rotl32(tj, j), 7);
                int ss2 = ss1 ^ rotl32(a, 12);
                int ff, gg;
                if (j < 16) { ff = a ^ b ^ c; gg = e ^ f ^ g; }
                else { ff = (a & b) | (a & c) | (b & c); gg = (e & f) | (~e & g); }
                int tt1 = ff + d + ss2 + wp[j];
                int tt2 = gg + hh + ss1 + w[j];
                d = c; c = rotl32(b, 9); b = a; a = tt1;
                hh = g; g = rotl32(f, 19); f = e; e = sm3P0(tt2);
            }
            h[0] ^= a; h[1] ^= b; h[2] ^= c; h[3] ^= d;
            h[4] ^= e; h[5] ^= f; h[6] ^= g; h[7] ^= hh;
        }
        byte[] out = new byte[32];
        for (int i = 0; i < 8; i++) writeBE32(out, i * 4, h[i]);
        return out;
    }

    private static int sm3P0(int x) { return x ^ rotl32(x, 9) ^ rotl32(x, 17); }
    private static int sm3P1(int x) { return x ^ rotl32(x, 15) ^ rotl32(x, 23); }

    static String utf8(byte[] b) { return new String(b, StandardCharsets.UTF_8); }
    static byte[] utf8Bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }
}
