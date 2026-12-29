package com.tomato.lite.core;

import java.nio.file.Files;
import java.nio.file.Paths;

/** SFACG（菠萝包）离线自测：SFSecurity v2 签名向量与正文密文字典。 */
public final class SfSelfTest {
    public static void main(String[] args) throws Exception {
        String sig = SfClient.signV2("11111111-2222-3333-4444-555555555555", 1767000000000L,
                "910D166A-736E-3231-8B21-8D12DFD75F16");
        check("sfacg sign v2", sig, "84660A95292EB6647D4C4922E9E7A949");

        String[] candidates = {"assets/sfacg_dict.json", "../assets/sfacg_dict.json"};
        String json = null;
        for (String cd : candidates) {
            if (Files.exists(Paths.get(cd))) { json = new String(Files.readAllBytes(Paths.get(cd)), "UTF-8"); break; }
        }
        if (json == null) {
            System.out.println("SKIP dict (assets/sfacg_dict.json not found)");
        } else {
            SfDict.loadJson(json);
            check("sfacg dict ready", String.valueOf(SfDict.ready()), "true");
            // 字典里任何条目都应保持单字映射；抽查若干常见密文字
            String decoded = SfDict.decode("宦家");
            System.out.println("decoded sample: " + decoded);
            check("sfacg dict single char", String.valueOf(decoded.length()), "2");
        }
        // 书号前缀
        check("sf prefix", SfClient.publicBookId("567122"), "sf_567122");
        check("sf raw id", SfClient.rawBookId("sf_567122"), "567122");
        check("sf book id check", String.valueOf(SfClient.isSfBookId("sf_1")), "true");
        check("fanqie book id check", String.valueOf(SfClient.isSfBookId("7682836637625093182")), "false");
        System.out.println("done");
    }

    static void check(String name, String got, String want) {
        if (got.equals(want)) System.out.println("PASS " + name);
        else System.out.println("FAIL " + name + "\n got " + got + "\nwant " + want);
    }
}
