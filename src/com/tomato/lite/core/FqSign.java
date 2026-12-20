package com.tomato.lite.core;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** APP gateway request signing (Gorgon/Helios/Medusa/Argus/Ladon), ported from the MIT openfanqie SDK. */
final class FqSign {
    private FqSign() {}

    static final class Entropy {
        int EnvLaunch, EnvPID;
        long NowSecs;
        int MessageRandom, Random, PackedRandom, GorgonRandom, HeliosRandom;
    }

    static final class Signed {
        String query;
        Map<String, String> headers = new LinkedHashMap<>();
    }

    private static final SecureRandom RND = new SecureRandom();
    private static volatile byte[] SBOX;
    private static volatile byte[] BRANCH2_ORDERS;
    private static volatile int[] BRANCH2_SV;

    static byte[] sbox() {
        byte[] s = SBOX;
        if (s == null) {
            s = FqCrypto.unb64(FqConst.SBOX_B64);
            SBOX = s;
        }
        return s;
    }

    static byte[] branch2Orders() {
        byte[] s = BRANCH2_ORDERS;
        if (s == null) {
            s = FqCrypto.unhex(FqConst.BRANCH2_ORDERS_HEX);
            BRANCH2_ORDERS = s;
        }
        return s;
    }

    static int[] branch2SV() {
        int[] s = BRANCH2_SV;
        if (s == null) {
            s = FqConst.BRANCH2_SV;
            BRANCH2_SV = s;
        }
        return s;
    }

    // ---------- prim ----------
    static long ror64(long v, int n) {
        n &= 63;
        if (n == 0) return v;
        return (v >>> n) | (v << (64 - n));
    }

    static long rol64(long v, int n) {
        n &= 63;
        if (n == 0) return v;
        return (v << n) | (v >>> (64 - n));
    }

    static int bitReverse(int value) {
        int result = 0;
        for (int i = 0; i < 8; i++) result = ((result << 1) | ((value >> i) & 1)) & 0xff;
        return result;
    }

    static int getIV(int iv, byte[] data) {
        int value = iv;
        for (int i = 0; i < data.length; i++) {
            int b = data[i] & 0xff;
            if ((i & 1) == 0) {
                value = (value >>> 4) ^ value ^ (value << 6) ^ b;
            } else {
                int inner = (value >>> 7) ^ value ^ (b | (value << 12));
                value = ~inner;
            }
        }
        return value;
    }

    static int sumMD5(byte[] data) {
        int check = 0x20220420;
        for (int i = 0; i < 12; i++) {
            int temp;
            int b = data[i] & 0xff;
            if ((i & 1) == 0) {
                temp = (check >>> 3) ^ check;
                check = b ^ (check << 7);
            } else {
                temp = (check >>> 5) ^ check;
                check = ~(b | (check << 11));
            }
            check = check ^ temp;
        }
        return (check | 4) ^ 0x01000000;
    }

    // ---------- gorgon ----------
    static String xGorgon(String query, byte[] body, boolean hasBody, int khronos, int random) {
        byte[] queryMd5 = FqCrypto.md5(FqCrypto.utf8Bytes(query));
        byte[] bodyMd5 = hasBody && body != null ? FqCrypto.md5(body) : new byte[16];
        byte[] input = new byte[20];
        System.arraycopy(queryMd5, 0, input, 0, 4);
        System.arraycopy(bodyMd5, 0, input, 4, 4);
        FqCrypto.writeLE32(input, 12, FqConst.GORGON_SDK_VERSION);
        FqCrypto.writeBE32(input, 16, khronos);
        int r = random;
        byte[] key = new byte[]{(byte) 0x4a, 0x40, 0x16, (byte) (r >>> 8), 0x47, 0x6c, 0x01, (byte) r};
        byte[] out = rc4Gorgon(input, key);
        int n = out.length;
        for (int i = 0; i < n; i++) {
            int value = out[i] & 0xff;
            int swapped = ((value >> 4) | (value << 4)) & 0xff;
            int next = i + 1 < n ? (out[i + 1] & 0xff) : (out[0] & 0xff);
            out[i] = (byte) (~(bitReverse(next ^ swapped) ^ 20) & 0xff);
        }
        byte[] result = new byte[6 + n];
        result[0] = (byte) 0x84; result[1] = 0x04;
        result[2] = (byte) r; result[3] = (byte) (r >>> 8);
        result[4] = 0x40; result[5] = 0x01;
        System.arraycopy(out, 0, result, 6, n);
        return FqCrypto.hex(result);
    }

    static byte[] rc4Gorgon(byte[] data, byte[] key) {
        int[] s = new int[256];
        for (int i = 0; i < 256; i++) s[i] = i;
        int j = 0;
        for (int i = 0; i < 256; i++) {
            j = (j + s[i] + (key[i % key.length] & 0xff)) & 255;
            s[i] = s[j];
        }
        byte[] out = new byte[data.length];
        int i = 0; j = 0;
        for (int n = 0; n < data.length; n++) {
            i++;
            int x = s[i & 255];
            j += x;
            int y = s[j & 255];
            s[i & 255] = y;
            out[n] = (byte) (data[n] ^ s[(y + y) & 255]);
        }
        return out;
    }

    // ---------- helios ----------
    static long[] diffuse(long[] words) {
        long[] table = new long[36];
        int t = 0;
        table[t++] = words[0];
        long b0 = words[0];
        long b8 = words[1];
        long[] queue = new long[34 + 34];
        int qh = 0, qt = 0;
        queue[qt++] = words[2];
        queue[qt++] = words[3];
        for (int i = 0; i < 34; i++) {
            long x8 = (ror64(b8, 8) + b0) ^ (i & 0xffffffffL);
            queue[qt++] = x8;
            x8 ^= ror64(b0, 61);
            table[t++] = x8;
            b0 = x8;
            b8 = queue[qh++];
        }
        long[] out = new long[36];
        System.arraycopy(table, 0, out, 0, 36);
        return out;
    }

    static byte[] heliosPad(int khronos) {
        byte[] text = FqCrypto.utf8Bytes((khronos & 0xffffffffL) + "-" + FqConst.CHANNEL_ID + "-" + FqConst.APP_ID);
        int fill = 16 - (text.length % 16);
        int size = (int) Math.floor((text.length + 1 + 15) / 16) * 16;
        byte[] out = new byte[size];
        for (int i = 0; i < size; i++) out[i] = (byte) fill;
        System.arraycopy(text, 0, out, 0, text.length);
        return out;
    }

    static String assembleHelios(int khronos, int random) {
        int r = random;
        byte[] seed = FqCrypto.concat(FqCrypto.le32(r), FqCrypto.utf8Bytes(FqConst.APP_ID));
        byte[] digest = FqCrypto.md5(seed);
        byte[] ascii = FqCrypto.utf8Bytes(FqCrypto.hex(digest));
        long[] words = new long[4];
        for (int i = 0; i < 4; i++) words[i] = FqCrypto.readLE64(ascii, i * 8);
        long[] table = diffuse(words);
        byte[] padded = heliosPad(khronos);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(FqCrypto.le32(r), 0, 4);
        for (int off = 0; off < padded.length; off += 16) {
            long a = FqCrypto.readLE64(padded, off);
            long b = FqCrypto.readLE64(padded, off + 8);
            for (int i = 0; i < 34; i++) {
                long t = table[i];
                b = t ^ (a + ror64(b, 8));
                a = b ^ ror64(a, 61);
            }
            byte[] ab = new byte[16];
            FqCrypto.writeLE64(ab, 0, a);
            FqCrypto.writeLE64(ab, 8, b);
            out.write(ab, 0, 16);
        }
        return FqCrypto.b64(out.toByteArray());
    }

    // ---------- protobuf writer ----------
    static final class Pb {
        final ByteArrayOutputStream buf = new ByteArrayOutputStream();
        void raw(int v) { buf.write(v & 0xff); }
        void varint(long value) {
            long v = value;
            while ((v & ~0x7fL) != 0) { raw((int) ((v & 0x7f) | 0x80)); v >>>= 7; }
            raw((int) v);
        }
        void key(int field, int wire) { varint(((long) field << 3) | wire); }
        void varintField(int field, long value) { key(field, 0); varint(value); }
        void sintField(int field, long value) { key(field, 0); varint(zigzag(value)); }
        void fixed32(int field, int value) { key(field, 5); byte[] b = FqCrypto.le32(value); buf.write(b, 0, 4); }
        void floatField(int field, float value) { key(field, 5); int bits = Float.floatToRawIntBits(value); byte[] b = FqCrypto.le32(bits); buf.write(b, 0, 4); }
        void bytes(int field, byte[] data) {
            if (data == null || data.length == 0) return;
            key(field, 2); varint(data.length); buf.write(data, 0, data.length);
        }
        void string(int field, String s) { bytes(field, FqCrypto.utf8Bytes(s)); }
        byte[] toBytes() { return buf.toByteArray(); }
    }
    static long zigzag(long v) { return (v << 1) ^ (v >> 63); }
    static void pbSint(Pb pb, int f, long v) { pb.varintField(f, zigzag(v)); }
    static void pbBytes(Pb pb, int f, byte[] d) { pb.bytes(f, d); }
    static void pbStr(Pb pb, int f, String s) { pb.string(f, s); }

    // ---------- medusa ----------
    static byte[] xmxor(byte[] data, byte[] key) {
        int n = data.length;
        byte[] encoded = new byte[n];
        for (int i = 0; i < n; i++) {
            int at = (i * 4) & 28;
            int d0 = key[at] & 0xff, d1 = key[at + 1] & 0xff;
            int d2 = ((((data[i] & 0xff) << 4) | ((data[i] & 0xff) >> 4)) & 0xff);
            d2 = (d2 + d0) & 0xff;
            d2 = ((~d2) & 0xff) ^ d1;
            d2 = ((d2 << 3) | (d2 >> 5)) & 0xff;
            d2 = (d2 + d1) & 0xff;
            d2 ^= d0;
            encoded[n - i - 1] = (byte) ((~d2) & 0xff);
        }
        int last = (encoded[n - 1] & 0xff) ^ (encoded[n - 2] & 0xff);
        int first = encoded[0] & 0xff;
        encoded[0] = (byte) (((~last) + first) & 0xff);
        encoded[1] = (byte) ((((encoded[0] & 0xff) ^ (encoded[n - 1] & 0xff) ^ 254) + (encoded[1] & 0xff)) & 0xff);
        int shifted = (((encoded[1] & 0xff) << 3) | ((encoded[1] & 0xff) >> 5)) & 0xff;
        int fix2 = ((last - first) ^ (shifted ^ 2)) & 0xff;
        encoded[2] = (byte) (((encoded[2] & 0xff) + fix2) & 0xff);
        for (int i = 0; i < n - 4; i++) {
            int sh = (((encoded[i + 2] & 0xff) << 3) | ((encoded[i + 2] & 0xff) >> 5)) & 0xff;
            int temp = sh ^ (encoded[i + 1] & 0xff) ^ ((i + 3) & 0xff);
            encoded[i + 3] = (byte) (((~temp) + (encoded[i + 3] & 0xff)) & 0xff);
        }
        encoded[n - 1] ^= encoded[n - 2];
        int sum = 0;
        for (int i = 1; i < n; i++) sum += encoded[i] & 0xff;
        encoded[0] = (byte) (((encoded[0] & 0xff) ^ (encoded[1] & 0xff)) + (sum & 0xff) & 0xff);
        return encoded;
    }

    static final class KeyHash { byte[] hash; byte[] seed; }

    static KeyHash keyHash(byte[] signKey, int random) {
        int r = random;
        byte[] hash = FqCrypto.sm3(FqCrypto.concat(signKey, FqCrypto.le32(r), signKey));
        int d1 = (r >>> 16) & 255;
        int d2 = (d1 << 11) | (r >>> 24);
        d2 = d2 ^ (d1 >>> 5);
        d2 = d2 ^ d1;
        d2 = ~d2;
        KeyHash kh = new KeyHash();
        kh.hash = hash;
        kh.seed = FqCrypto.le32(d2);
        return kh;
    }

    static byte[] deviceProto(String deviceID) {
        Pb pb = new Pb();
        pb.sintField(1, 1);
        pb.sintField(2, 2);
        pb.string(3, FqConst.APP_ID);
        pb.string(4, deviceID);
        pb.string(5, "Ai6svO3PyrwDOUSmO6ZcResxu");
        pb.string(6, "!noperm!");
        pb.sintField(7, -888888);
        pb.sintField(8, -888888);
        pb.sintField(9, 3);
        pb.sintField(10, -888888);
        pb.string(11, "!notset!");
        pb.string(12, "Asia/Shanghai,8");
        pb.string(13, "zh_CN");
        pb.sintField(14, 4);
        pb.floatField(16, 255.24993896484375f);
        pb.floatField(17, 35.58599090576172f);
        pb.floatField(18, 3.467449188232422f);
        pb.floatField(19, 3.467449188232422f);
        pb.floatField(20, 255.1754913330078f);
        pb.floatField(21, 42.17544174194336f);
        pb.string(22, "16");
        pb.sintField(23, 41);
        pb.sintField(24, 36);
        pb.sintField(25, 1728388016635L);
        pb.sintField(26, 1728388016635L);
        pb.sintField(27, 1728388016635L);
        pb.sintField(28, 1728388016637L);
        pb.sintField(29, -1);
        pb.string(30, "25053RT47C");
        pb.string(31, "Redmi");
        pb.string(32, "25053RT47C");
        pb.string(33, "25053RT47C");
        pb.string(34, "Xiaomi");
        pb.string(35, "Redmi");
        pb.string(36, "Redmi");
        pb.sintField(38, 31);
        return pb.toBytes();
    }

    static String assembleMedusa(String rawURL, byte[] body, boolean hasBody, int khronos,
                                 String deviceID, String versionName, Entropy e) {
        byte[] bodyMd5 = hasBody && body != null ? FqCrypto.md5(body) : new byte[16];
        int q = rawURL.indexOf('?');
        String queryRaw = q >= 0 ? rawURL.substring(q + 1) : "";
        byte[] querySm3 = FqCrypto.sm3(FqCrypto.utf8Bytes(queryRaw));
        byte[] ts = FqCrypto.le32(khronos);
        byte[] queryBodyTS = hashF13(querySm3, bodyMd5, ts, khronos);
        int check = (((querySm3[0] & 63) << 14) | 0x18000001 | ((queryBodyTS[0] & 63) << 8));

        Pb nested = new Pb();
        nested.sintField(1, 111); nested.sintField(2, 10);
        nested.sintField(3, 694367); nested.sintField(5, 586952199);

        Pb nested13 = new Pb();
        nested13.sintField(1, e.NowSecs); nested13.sintField(2, -2); nested13.sintField(4, 200);

        Pb env = new Pb();
        env.sintField(1, e.EnvLaunch);
        env.sintField(2, 146331399);
        env.sintField(3, 146331396);
        env.sintField(5, 7);
        env.string(6, "v04.06.04.03-bugfix");
        env.sintField(7, e.EnvPID);
        env.bytes(12, deviceProto(deviceID));
        env.bytes(13, nested13.toBytes());
        env.string(14, versionName);

        byte[] queryHash = FqCrypto.sm3(FqCrypto.concat(FqCrypto.utf8Bytes(queryRaw), bodyMd5, FqCrypto.utf8Bytes("none")));
        byte[] fixed1 = FqCrypto.unhex("f7e85ffad7d7dc3bd62ac87057cf6118");
        byte[] fixed2 = FqCrypto.unhex("4001000000000000");
        Pb message = new Pb();
        message.bytes(1, fixed1);
        message.sintField(2, 3);
        message.sintField(3, e.MessageRandom & 0xffffffffL);
        message.string(4, FqConst.APP_ID);
        message.string(5, deviceID);
        message.string(6, FqConst.CHANNEL_ID);
        message.string(7, versionName);
        message.string(8, "v04.06.04-ml-android");
        message.sintField(9, 67503104);
        message.bytes(10, fixed2);
        message.sintField(12, khronos & 0xffffffffL);
        message.bytes(13, queryBodyTS);
        message.bytes(14, java.util.Arrays.copyOf(querySm3, 6));
        message.bytes(15, nested.toBytes());
        message.string(16, "AXYQOS6n2m60x1fVZHIrH3iol");
        message.sintField(17, khronos & 0xffffffffL);
        message.bytes(19, queryHash);
        message.string(20, "none");
        message.sintField(21, 312);
        message.bytes(23, env.toBytes());
        message.string(24, "{\"cmr\":16777216,\"cmr2\":16777216,\"un_h\":1879194040,\"vpn\":0,\"kd\":0,\"fkd\":3672518972,\"pd\":-1872573247,\"dyn\":\"\",\"do\":0,\"tk\":true}");

        KeyHash kh = keyHash(FqCrypto.unhex(FqConst.MEDUSA_SIGN_KEY_HEX), e.Random);
        byte[] transformed = FqCrypto.concat(fixed2, xmxor(message.toBytes(), kh.hash));
        for (int i = 0, j = transformed.length - 1; i < j; i++, j--) {
            byte t = transformed[i]; transformed[i] = transformed[j]; transformed[j] = t;
        }
        for (int i = 0; i < transformed.length; i++) transformed[i] ^= kh.seed[(~i) & 3];

        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        packed.write(0x35);
        byte[] l1 = FqCrypto.le32(e.PackedRandom);
        packed.write(l1, 0, 4);
        byte[] l2 = FqCrypto.le32(check);
        packed.write(l2, 0, 4);
        packed.write(transformed, 0, transformed.length);
        packed.write((e.Random >>> 16) & 255);
        packed.write((e.Random >>> 24) & 255);

        byte[] encrypted = encryptMedusa(packed.toByteArray(), khronos);
        byte[] version = FqCrypto.unhex("03000000f7e85ffad7d7dc3bd62ac87057cf6118");
        byte[] prefix = new byte[20];
        for (int i = 0; i < 5; i++) {
            int v = FqCrypto.readLE32(version, i * 4);
            byte[] lv = FqCrypto.le32(v ^ khronos);
            System.arraycopy(lv, 0, prefix, i * 4, 4);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(prefix, 0, 20);
        out.write(e.Random & 255);
        out.write((e.Random >>> 8) & 255);
        out.write(0);
        out.write(1);
        out.write(encrypted, 0, encrypted.length);
        return FqCrypto.b64(out.toByteArray());
    }

    // ---------- medusa AES ----------
    private static final int[][] AES_CON2 = {{1, 0, 2, 3}, {2, 0, 3, 1}, {0, 1, 3, 2}, {1, 0, 2, 3}};
    private static final int[][] AES_ORDER = {
            {0, 9, 14, 11, 4, 13, 2, 7, 8, 1, 6, 15, 12, 5, 10, 3},
            {0, 9, 14, 15, 4, 13, 2, 7, 8, 1, 6, 3, 12, 5, 10, 11},
            {0, 9, 14, 7, 4, 13, 2, 11, 8, 1, 6, 3, 12, 5, 10, 15},
            {0, 9, 14, 11, 4, 13, 2, 7, 8, 1, 6, 15, 12, 5, 10, 3}};
    private static final int[] AES_INIT_WORD = {0xca025ddc, 0x823dc546, 0xc9420583, 0xc298225f};

    static byte[] xorBytes(byte[] a, byte[] b) {
        byte[] out = new byte[a.length];
        for (int i = 0; i < out.length; i++) out[i] = (byte) (a[i] ^ b[i % b.length]);
        return out;
    }

    static int[] expandAES(byte[] key, int word) {
        int init = AES_INIT_WORD[word];
        byte[] all = sbox();
        int boxOff = word * 256;
        byte[] le = FqCrypto.le32(init);
        byte[] initial = new byte[16];
        for (int i = 0; i < 4; i++) System.arraycopy(le, 0, initial, i * 4, 4);
        byte[] expanded = new byte[48];
        for (int i = 0; i < 16; i++) expanded[i] = (byte) (initial[i] ^ key[i]);
        int rounds = 8;
        for (int i = 4; i < 12; i++) {
            int at = 4 * (i - 1);
            int a = expanded[at] & 255, b = expanded[at + 1] & 255, c = expanded[at + 2] & 255, d = expanded[at + 3] & 255;
            if ((i & 3) == 0) {
                int t = ((init >>> (rounds & 24)) ^ (all[boxOff + b] & 255)) & 255;
                b = all[boxOff + c] & 255;
                c = all[boxOff + d] & 255;
                d = all[boxOff + a] & 255;
                a = t;
            }
            rounds = rounds + 2;
            expanded[at + 4] = (byte) (a ^ expanded[at - 12]);
            expanded[at + 5] = (byte) (b ^ expanded[at - 11]);
            expanded[at + 6] = (byte) (c ^ expanded[at - 10]);
            expanded[at + 7] = (byte) (d ^ expanded[at - 9]);
        }
        int[] keys = new int[48];
        for (int i = 0; i < 48; i++) keys[i] = expanded[i] & 255;
        return keys;
    }

    static final class Aes {
        byte[] box; int[] con2; int[] order; int[] keys;
    }

    static void addCon(int[][] state, int[] keys, int keyOff, int[] con2) {
        for (int i = 0; i < 4; i++)
            for (int j = 0; j < 4; j++) state[i][j] ^= keys[keyOff + i * 4 + con2[j]];
    }

    static void sub(Aes a, int[][] state) {
        for (int i = 0; i < 4; i++)
            for (int j = 0; j < 4; j++) state[i][j] = a.box[state[i][j]] & 255;
        int[][] old = new int[4][4];
        for (int i = 0; i < 4; i++) old[i] = state[i].clone();
        for (int i = 0; i < 4; i++) state[i] = old[a.con2[i]].clone();
    }

    static void shift(Aes a, int[][] state) {
        int[] flat = new int[16];
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) flat[i * 4 + j] = state[i][j];
        for (int i = 0; i < 16; i++) state[i / 4][i % 4] = flat[a.order[i]];
    }

    static void shiftCon(int[][] state, int[] con2) {
        int[][] old = new int[4][4];
        for (int i = 0; i < 4; i++) old[i] = state[i].clone();
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) state[i][j] = old[i][con2[j]];
    }

    static int xt(int x) {
        int v = (x << 1) & 0xff;
        if ((x & 128) != 0) v ^= 0x1b;
        return v;
    }

    static void mixColumns(int[][] state) {
        for (int i = 0; i < 4; i++) {
            int t = state[0][i] ^ state[1][i] ^ state[2][i] ^ state[3][i];
            int u = state[0][i];
            state[0][i] ^= t ^ xt(state[0][i] ^ state[1][i]);
            state[1][i] ^= t ^ xt(state[1][i] ^ state[2][i]);
            state[2][i] ^= t ^ xt(state[2][i] ^ state[3][i]);
            state[3][i] ^= t ^ xt(state[3][i] ^ u);
        }
    }

    static byte[] block(Aes a, byte[] value) {
        int[][] state = new int[4][4];
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) state[i][j] = value[i * 4 + j] & 255;
        addCon(state, a.keys, 0, a.con2);
        for (int i = 1; i < 3; i++) {
            sub(a, state);
            shift(a, state);
            if (i == 1) { shiftCon(state, a.con2); mixColumns(state); }
            addCon(state, a.keys, i * 16, a.con2);
        }
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) state[i][j] ^= a.keys[16 + i * 4 + j];
        byte[] out = new byte[16];
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) out[i * 4 + j] = (byte) state[i][j];
        return out;
    }

    static Aes newAesV3(byte[] key, int khronos) {
        int word = khronos & 3;
        byte[] all = sbox();
        Aes a = new Aes();
        a.box = java.util.Arrays.copyOfRange(all, word * 256, word * 256 + 256);
        a.con2 = AES_CON2[word];
        a.order = AES_ORDER[word];
        a.keys = expandAES(key, word);
        return a;
    }

    static byte[] aesEncrypt(byte[] data, byte[] iv, int khronos) {
        byte[] source = data.clone();
        byte[] plaintext = new byte[32];
        for (int i = 0; i < 31; i++) {
            int at = i * 8;
            if (at >= source.length) break;
            int n0 = (source[at] >> 4) & 2;
            int s1 = at + 1 < source.length ? source[at + 1] & 0xff : 0;
            int s2 = at + 2 < source.length ? source[at + 2] & 0xff : 0;
            int s3 = at + 3 < source.length ? source[at + 3] & 0xff : 0;
            int s4 = at + 4 < source.length ? source[at + 4] & 0xff : 0;
            int s5 = at + 5 < source.length ? source[at + 5] & 0xff : 0;
            int s6 = at + 6 < source.length ? source[at + 6] & 0xff : 0;
            int s7 = at + 7 < source.length ? source[at + 7] & 0xff : 0;
            int n1 = n0 | (s1 & 64);
            int n2 = n1 | ((s2 >> 2) & 1);
            int n3 = n2 | (((s3 << 3) & 0xff) & 128);
            int n4 = n3 | ((s4 >> 1) & 4);
            int n5 = n4 | (((s5 << 3) & 0xff) & 16);
            int n6 = n5 | (((s6 << 5) & 0xff) & 32);
            plaintext[i] = (byte) (n6 | ((s7 >> 4) & 8));
        }
        plaintext[31] = 1;
        Aes aes = newAesV3(FqCrypto.unhex(FqConst.MEDUSA_AES_KEY_HEX), khronos);
        byte[] previous = iv.clone();
        byte[] blockBytes = new byte[32];
        for (int off = 0; off < 32; off += 16) {
            byte[] chunk = java.util.Arrays.copyOfRange(plaintext, off, off + 16);
            byte[] value = block(aes, xorBytes(chunk, previous));
            System.arraycopy(value, 0, blockBytes, off, 16);
            previous = value;
        }
        byte[] out = source;
        for (int i = 0; i < 31; i++) {
            int at = i * 8;
            if (at + 7 >= out.length) break;
            int k = blockBytes[i] & 255;
            out[at] = (byte) ((out[at] & 0xdf) | ((k << 4) & 32));
            out[at + 1] = (byte) ((out[at + 1] & 0xbf) | (k & 64));
            out[at + 2] = (byte) ((out[at + 2] & 0xfb) | ((k << 2) & 4));
            out[at + 3] = (byte) ((out[at + 3] & 0xef) | ((k >> 3) & 16));
            out[at + 4] = (byte) ((out[at + 4] & 0xf7) | (((k + k) & 0xff) & 8));
            out[at + 5] = (byte) ((out[at + 5] & 0xfd) | ((k >> 3) & 2));
            out[at + 6] = (byte) ((out[at + 6] & 0xfe) | ((k >> 5) & 1));
            out[at + 7] = (byte) ((out[at + 7] & 0x7f) | ((k << 4) & 128));
        }
        byte[] result = new byte[source.length + 1];
        result[0] = blockBytes[31];
        System.arraycopy(out, 0, result, 1, out.length);
        return result;
    }

    static byte[] encryptMedusa(byte[] data, int khronos) {
        return aesEncrypt(data, FqCrypto.unhex(FqConst.MEDUSA_AES_IV_HEX), khronos);
    }

    // ---------- f13 hash ----------
    static int branchOf(byte[] query, byte[] bodyMd5, byte[] ts) {
        int iv = getIV(0x20230928, query);
        iv = getIV(iv, bodyMd5);
        iv = getIV(iv, ts);
        int low = iv & 15;
        return low - (((low * 171) >>> 9) * 3);
    }

    static int[] expandWords(byte[] data) {
        int n = data.length / 4;
        int[] di = new int[112 + n + 16];
        for (int off = 0; off + 4 <= data.length; off += 4) di[off / 4] = FqCrypto.readBE32(data, off);
        int di0 = di[0];
        int count = n;
        for (int i = 0; i < 112; i++) {
            int di1 = di[i + 1];
            int di14 = di[i + 14];
            int r1 = FqCrypto.rotl32(di1, 14) ^ FqCrypto.rotl32(di1, 25) ^ (di1 >>> 3);
            int r2 = FqCrypto.rotl32(di14, 13) ^ FqCrypto.rotl32(di14, 15) ^ (di14 >>> 10);
            di[count++] = di0 + di[i + 9] + r1 + r2;
            di0 = di1;
        }
        return java.util.Arrays.copyOf(di, count);
    }

    static int[] mixRounds(int[] init, int[] rounds, int[] di, int[] tt, int ivV1) {
        int[] state = init.clone();
        int limit = rounds[0];
        for (int i = 0; i < limit; i++) {
            int base = ivV1 + i;
            int w = di[base & 127];
            int n1 = (((state[rounds[3]] ^ state[rounds[4]]) & state[rounds[1]]) ^ state[rounds[3]]);
            int n2 = FqCrypto.rotl32(state[rounds[1]], 26) ^ FqCrypto.rotl32(state[rounds[1]], 21) ^ FqCrypto.rotl32(state[rounds[1]], 7);
            int n4 = w + n1 + n2 + tt[base & 63] + state[rounds[5]];
            int n5 = FqCrypto.rotl32(state[rounds[2]], 30) ^ FqCrypto.rotl32(state[rounds[2]], 19) ^ FqCrypto.rotl32(state[rounds[2]], 10);
            int n6 = ((state[rounds[2]] & state[rounds[6]]) | ((state[rounds[2]] | state[rounds[6]]) & state[rounds[7]]));
            int n7 = n5 + n6;
            int old = state[rounds[9]];
            int last = state[state.length - 1];
            System.arraycopy(state, 0, state, 1, state.length - 1);
            state[0] = last;
            state[rounds[10]] = n7 + n4;
            state[rounds[8]] = old + n4;
        }
        return state;
    }

    static byte[] branch0F13(byte[] querySm3, byte[] bodyMd5, byte[] ts, int khronos, int ivV0) {
        int ivV1 = FqConst.BRANCH0_IV[Math.min(ivV0, FqConst.BRANCH0_IV.length - 1)];
        int countV1 = (ivV1 + khronos + 1) & 255;
        int countV2 = ivV1 + khronos;
        int[] tt = new int[FqConst.BRANCH0_TT.length];
        for (int i = 0; i < tt.length; i++) tt[i] = FqCrypto.rotr32(FqConst.BRANCH0_TT[i], countV1);
        int n0 = (countV2 + 2) & 7;
        int[] seed = {0xfa, 0x45, 0x61, 0xd7};
        byte[] pad = new byte[seed.length];
        for (int i = 0; i < seed.length; i++) {
            int combined = seed[i] | (seed[i] << 8);
            pad[i] = (byte) ((combined >> n0) & 255);
        }
        byte[] data = FqCrypto.concat(querySm3, bodyMd5, ts, pad, FqCrypto.unhex("00000000000001a0"));
        int[] di = expandWords(data);
        int[] init = new int[FqConst.BRANCH0_INIT.length];
        for (int i = 0; i < init.length; i++) init[i] = FqCrypto.rotr32(FqConst.BRANCH0_INIT[i], countV2 & 31);
        int[] d = mixRounds(init, FqConst.BRANCH0_ROUNDS[ivV0], di, tt, ivV1);
        byte[] ret = new byte[32];
        for (int i = 0; i < 8; i++) FqCrypto.writeBE32(ret, i * 4, d[i] + init[i]);
        for (int i = 0; i < 16; i++) ret[i] ^= ret[16 + i];
        byte[] out = new byte[20];
        System.arraycopy(ret, 0, out, 0, 16);
        byte[] sum = FqCrypto.le32(sumMD5(java.util.Arrays.copyOf(ret, 16)));
        System.arraycopy(sum, 0, out, 16, 4);
        return out;
    }

    static int md5V3Step(int kind, int a, int b, int c, int d, int m, int shift, int constant) {
        int f;
        if (kind == 0) f = (b & c) | (~b & d);
        else if (kind == 1) f = (b & d) | (c & ~d);
        else if (kind == 2) f = b ^ c ^ d;
        else f = c ^ (b | ~d);
        return b + FqCrypto.rotl32(a + f + m + constant, shift);
    }

    static byte[] md5SumV3(byte[] message, int countV2, byte[] orders, int countV1) {
        int[] sv = new int[64];
        for (int i = 0; i < 64; i++) sv[i] = FqCrypto.rotr32(branch2SV()[i], countV1);
        int[] start = {
                FqCrypto.rotr32(0x79e0f2fb, countV2),
                FqCrypto.rotr32(0xc8b52570, countV2),
                FqCrypto.rotr32(0xebc2f8cd, countV2),
                FqCrypto.rotr32(0x7c104d93, countV2)};
        int endCount = (countV2 + 6) & 255;
        int[] end = {
                FqCrypto.rotr32(0x19be4866, endCount),
                FqCrypto.rotr32(0xe85986b4, endCount),
                FqCrypto.rotr32(0xe19b326e, endCount),
                FqCrypto.rotr32(0x71d1d7d4, endCount)};
        int[] m = new int[16];
        for (int i = 0; i < 16; i++) m[i] = FqCrypto.readLE32(message, i * 4);
        int a = start[0], b = start[1], c = start[2], d = start[3];
        int[][] phases = {
                {7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22},
                {5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20},
                {4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23},
                {6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21}};
        for (int kind = 0; kind < 4; kind++) {
            int[] shifts = phases[kind];
            int offset = kind * 16;
            for (int i = 0; i < 16; i++) {
                int phase = i & 3;
                int w = m[orders[offset + i] & 255];
                int k = sv[offset + i];
                if (phase == 0) a = md5V3Step(kind, a, b, c, d, w, shifts[i], k);
                else if (phase == 1) d = md5V3Step(kind, d, a, b, c, w, shifts[i], k);
                else if (phase == 2) c = md5V3Step(kind, c, d, a, b, w, shifts[i], k);
                else b = md5V3Step(kind, b, c, d, a, w, shifts[i], k);
            }
        }
        byte[] words = FqCrypto.concat(
                FqCrypto.le32((start[0] + a) ^ end[0]),
                FqCrypto.le32((start[1] + b) ^ end[1]),
                FqCrypto.le32((start[2] + c) ^ end[2]),
                FqCrypto.le32((start[3] + d) ^ end[3]));
        return FqCrypto.concat(words, FqCrypto.le32(sumMD5(words)));
    }

    static byte[] branch2F13(int iv, byte[] querySm3, byte[] bodyMd5, byte[] ts, int khronos) {
        int v = (iv & 13) * 86;
        int ivV0 = (((v >>> 15) & 255) + ((v >>> 8) & 255));
        int[] n1s = {0x8980f29b, 0xeb549c7f, 0xb08726db, 0xd40cb5e6, 0xe8f559e4};
        int n1 = n1s[Math.min(ivV0, n1s.length - 1)];
        int countV1 = (n1 + khronos + 1) & 255;
        int countV2 = n1 + khronos;
        int shift = (countV2 + 5) & 7;
        int[] seed = {0x84, 0x96, 0x77, 0x9d, 0xd4, 0x15, 0x0b, 0xf8};
        byte[] pad = new byte[seed.length];
        for (int i = 0; i < seed.length; i++) {
            int combined = seed[i] | (seed[i] << 8);
            pad[i] = (byte) ((combined >> shift) & 255);
        }
        byte[] input = FqCrypto.concat(querySm3, bodyMd5, ts, pad, FqCrypto.unhex("a0010000"));
        byte[] all = branch2Orders();
        int begin = ivV0 << 6;
        byte[] orders = java.util.Arrays.copyOfRange(all, begin, begin + 64);
        return md5SumV3(input, countV2, orders, countV1);
    }

    static byte[] hashF13(byte[] querySm3, byte[] bodyMd5, byte[] ts, int khronos) {
        int iv = getIV(0x20230928, querySm3);
        iv = getIV(iv, bodyMd5);
        iv = getIV(iv, ts);
        int low = iv & 15;
        int ivV0 = (low * 171) >>> 9;
        int branch = low - ivV0 * 3;
        if (branch == 2) return branch2F13(iv, querySm3, bodyMd5, ts, khronos);
        if (branch != 0) {
            byte[] summed = FqCrypto.concat(querySm3, bodyMd5);
            return FqCrypto.concat(java.util.Arrays.copyOfRange(querySm3, 0, 16), bodyMd5, FqCrypto.le32(sumMD5(summed)));
        }
        return branch0F13(querySm3, bodyMd5, ts, khronos, ivV0);
    }

    // ---------- request signing ----------
    static Entropy drawEntropy(long nowMillis) {
        byte[] buf = new byte[16];
        RND.nextBytes(buf);
        Entropy e = new Entropy();
        long n = FqCrypto.readLE64(buf, 0);
        e.EnvLaunch = 100 + (int) Long.remainderUnsigned(n, 21);
        e.EnvPID = 10001 + ((buf[8] & 0xff) | ((buf[9] & 0xff) << 8)) % 2000;
        e.NowSecs = nowMillis / 1000;
        e.MessageRandom = FqCrypto.readLE32(buf, 0);
        e.Random = FqCrypto.readLE32(buf, 4);
        e.PackedRandom = FqCrypto.readLE32(buf, 8);
        e.GorgonRandom = (buf[12] & 0xff) | ((buf[13] & 0xff) << 8);
        e.HeliosRandom = FqCrypto.readLE32(buf, 12);
        return e;
    }

    static String encodeComponent(String s) {
        byte[] bytes = FqCrypto.utf8Bytes(s);
        StringBuilder out = new StringBuilder();
        for (byte b : bytes) {
            int c = b & 0xff;
            boolean alpha = (c >= 0x41 && c <= 0x5a) || (c >= 0x61 && c <= 0x7a) || (c >= 0x30 && c <= 0x39);
            String unreserved = "-_.!~*'()";
            if (alpha || (c < 128 && unreserved.indexOf((char) c) >= 0)) out.append((char) c);
            else out.append('%').append(FqCrypto.HEX_UPPER[(c >>> 4) & 15]).append(FqCrypto.HEX_UPPER[c & 15]);
        }
        return out.toString();
    }

    static String encodeQuery(List<String[]> pairs) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pairs.size(); i++) {
            if (i > 0) sb.append('&');
            sb.append(encodeComponent(pairs.get(i)[0])).append('=').append(encodeComponent(pairs.get(i)[1]));
        }
        return sb.toString();
    }

    static Signed signRequest(String path, List<String[]> pairs, long nowMillis, String deviceID,
                              String versionName, byte[] body, Entropy entropy) {
        Entropy e = entropy != null ? entropy : drawEntropy(nowMillis);
        boolean hasBody = body != null;
        byte[] bodyMd5 = hasBody ? FqCrypto.md5(body) : new byte[16];
        long base = nowMillis;
        String query = "";
        long ticket = 0;
        int khronos = 0;
        for (long offset = 0; offset < 32; offset++) {
            ticket = base + offset;
            khronos = (int) (ticket / 1000L);
            List<String[]> withTicket = new ArrayList<>(pairs.size() + 2);
            withTicket.addAll(pairs);
            withTicket.add(new String[]{"ts", Long.toString(khronos & 0xffffffffL)});
            withTicket.add(new String[]{"_rticket", Long.toString(ticket)});
            query = encodeQuery(withTicket);
            byte[] sum = FqCrypto.sm3(FqCrypto.utf8Bytes(query));
            if (branchOf(sum, bodyMd5, FqCrypto.le32(khronos)) != 1) break;
        }
        if (e.NowSecs == 0) e.NowSecs = khronos & 0xffffffffL;
        String rawURL = "https://reading.snssdk.com" + path + "?" + query;
        Signed s = new Signed();
        s.query = query;
        s.headers.put("Accept", "application/json; charset=utf-8,application/x-protobuf");
        s.headers.put("x-xs-from-web", "0");
        s.headers.put("x-ss-req-ticket", Long.toString(ticket));
        s.headers.put("x-tt-request-tag", "t=0;n=0");
        s.headers.put("sdk-version", "2");
        s.headers.put("passport-sdk-version", "50561");
        s.headers.put("x-vc-bdturing-sdk-version", "3.7.2.cn");
        s.headers.put("x-khronos", Integer.toString(khronos));
        s.headers.put("x-ladon", FqCrypto.b64(FqCrypto.be32(khronos)));
        s.headers.put("x-argus", FqCrypto.b64(FqCrypto.le32(khronos)));
        s.headers.put("x-gorgon", xGorgon(query, body, hasBody, khronos, e.GorgonRandom));
        s.headers.put("x-helios", assembleHelios(khronos, e.HeliosRandom));
        s.headers.put("x-medusa", assembleMedusa(rawURL, body, hasBody, khronos, deviceID, versionName, e));
        if (hasBody) {
            s.headers.put("Content-Type", "application/json; charset=UTF-8");
            s.headers.put("x-ss-stub", FqCrypto.hexUpper(bodyMd5));
        }
        return s;
    }
}
