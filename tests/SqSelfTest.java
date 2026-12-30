package com.tomato.lite.core;

/** 书旗（shuqi）与 QQ阅读离线自测：协议黄金向量与解密码。 */
public final class SqSelfTest {
    public static void main(String[] args) throws Exception {
        // 书旗签名黄金向量（与 GodBook/fanqie-pure-reader 的 Rust 测试一致）
        SqClient.Dev dev = new SqClient.Dev(new String[]{
                "AAAAAAAAAAAAAAAAAAAAAA", "BBBBBBBBBBBBBBBBBBBBBBBBBBBB",
                "0011223344556677", "00112233445566778899aabbccddeeff00112233", "CCCCCCCCCCCCCCCCCCCCCC"});
        String enc = SqClient.enc18("8158804976", "1755900000000");
        check("sq enc18", enc, "000001755900000000");
        String pub = SqClient.publicStr("8158804976", enc, dev);
        check("sq public len", String.valueOf(pub.length()), "589");
        check("sq public head", pub.substring(0, 60), "soft_id=1&user_id=8158804976&userId=8158804976&ver=261013&su");
        check("sq public tail", pub.substring(pub.length() - 29), "&otdd=CCCCCCCCCCCCCCCCCCCCCC&");

        java.util.List<String[]> biz = new java.util.ArrayList<String[]>();
        biz.add(new String[]{"bookId", "34078"});
        SqClient.AppReq req = SqClient.appBody(biz, "8158804976", "1755900000000", dev);
        check("sq public header present", String.valueOf(req.headers.containsKey("x-sq-public")), "true");
        check("sq s-key", req.headers.get("x-sq-s-key"), "23011413");
        check("sq sv", req.headers.get("x-sq-sv"), "3.0");
        check("sq platform", req.headers.get("x-sq-req-platform"), "an");
        check("sq body prefix", req.body.substring(0, 5), "data=");

        // 书旗正文：ROT13 → base64 → 文本
        check("sq decode content", SqClient.decodeContent("44PN44PN5YdZ5bFw"), "　　二愣");
        check("sq uri encode", SqClient.uriEncode("a b+c"), "a%20b%2Bc");

        // QQ阅读书号前缀与客户端行为
        check("qq public id", QqClient.publicBookId("20868264"), "qq_20868264");
        check("qq raw id", QqClient.rawBookId("qq_20868264"), "20868264");
        check("qq is qq id", String.valueOf(QqClient.isQqBookId("qq_1")), "true");
        check("qq is not fanqie", String.valueOf(QqClient.isQqBookId("7682836637625093182")), "false");
        check("sq public id", SqClient.publicBookId("34078"), "sq_34078");
        check("sq raw id", SqClient.rawBookId("sq_34078"), "34078");

        // 版本比较
        check("version 1.2.2 > 1.2.1", String.valueOf(UpdateChecker.versionCode("v1.2.2") > UpdateChecker.versionCode("1.2.1")), "true");
        check("version 1.2.10 > 1.2.9", String.valueOf(UpdateChecker.versionCode("1.2.10") > UpdateChecker.versionCode("1.2.9")), "true");
        System.out.println("done");
    }

    static void check(String name, String got, String want) {
        if (want.equals(got)) System.out.println("PASS " + name);
        else System.out.println("FAIL " + name + "\n got " + got + "\nwant " + want);
    }
}
