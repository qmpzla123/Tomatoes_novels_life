package com.tomato.lite.core;

import java.nio.charset.StandardCharsets;
import java.util.*;

/** Self-test mirroring openfanqie selftest.mjs vectors. */
public final class FqSelfTest {
    public static void main(String[] args) {
        String query = "iid=7100000000000012&device_id=7100000000000011&ac=wifi&channel=update_64&aid=8662&app_name=novelread&version_code=71332&version_name=7.1.3.32&device_platform=android&os=android&ssmix=a&device_type=25053RT47C&device_brand=Redmi&language=zh&os_api=36&os_version=16&manifest_version_code=71332&resolution=1280*2772&dpi=520&update_version_code=71332&host_abi=arm64-v8a&dragon_device_type=phone&pv_player=71332&compliance_status=0&need_personal_recommend=1&player_so_load=1&is_android_pad_screen=0&ts=1700000000&_rticket=1700000000123";
        check("sm3", FqCrypto.hex(FqCrypto.sm3("abc".getBytes(StandardCharsets.UTF_8))), "66c7f0f462eeedd9d1f2d46bdc10e4e24167c4875cf2f7a2297da02b8f4ba8e0");
        check("xGorgon", FqSign.xGorgon(query, "{\"a\":1}".getBytes(StandardCharsets.UTF_8), true, 1700000000, 0x1234), "84043412400154ed198c3230d5ff1364e71df6105a46126993c0");
        check("assembleHelios", FqSign.assembleHelios(1700000000, 2028160147), "k0TjeHB0e6z7jKrzVEdc7AgJOvAJLAmCsz9hNH7m/p6kqBmX");
        FqSign.KeyHash kh = FqSign.keyHash(FqCrypto.unhex(FqConst.MEDUSA_SIGN_KEY_HEX), (int) 2378451149L);
        check("keyHash", FqCrypto.hex(kh.hash), "1b35023431b99a949ab7b70fc50a30216076492a6229d102a7a33fa3a1104170");
        check("keyHash.seed", FqCrypto.hex(kh.seed), "b0dff9ff");
        check("xmxor", FqCrypto.hex(FqSign.xmxor("0123456789abcdefghij".getBytes(StandardCharsets.UTF_8), kh.hash)), "5c69c37694106e8cbdb2e074619a1dda6c5a5a65");
        FqSign.Entropy e = new FqSign.Entropy();
        e.EnvLaunch = 103; e.EnvPID = 11691; e.NowSecs = 1700000000; e.MessageRandom = 1273073252;
        e.Random = (int) 2378451149L; e.PackedRandom = (int) 2253366658L;
        String want = "A/FTZfcZDJ/XJo9e1tubFVc+Mn3NSAAB4RWCpV+GAdaPOPbQwn0PhjBQM141diJtmyl2T/a/e9l/Ua76GAD7lVE8iO8JVM+r9GQqz4WMG82NmcW/ekCvP4DJjlf1JJA/hmAEqCjVlwTOnncyVKltrET+VgsiLXNjIiiYYC68mY2TlAoueYJlX0nN8o7fk6HZ+6oGDv9RWXiMsG691qofqdqd2w5QM3xh62u/JorQba4j6RuSXO5hZGFld7jtZwsyeEBzSRqwfepE1kpos/70xf+pOSW7JwWi1y4iGxXYB+2D98AbwiSBUMnhsk7dpEFETYaA3UzmhImgsRbIsTz7MrqlXXXjH8N/ejexnTi4Wde8IrOVNYTFKBjMlzKNgHOXFS7fjkwbq8KIWMInETK+CuiYyPPnv/KwZ1S3ImbmH7/WTQ+mIMnv6LxKIlcm080eWvXYhS00Tqcb/ywQaQzDm1eBAxc1SgDLnzwzLAPLrmDI4rDLqaAWcL6yhsqXydzBShsdZOwreQE9pHzhm3Kaw1ZdV/FLHMqIKnuGoGOOAv19acvxPext43+ckznl5fV5pIj1txHIxcgg8/fQMx0xYM9ubLBnL3lZr+x7226u1kUngjM/IFDSCsVcs3QRzyjAGo+2SWLa8Sicyiq1QsQB5Xw0KWMNlA7lA8dRmxrs2ANytt9GeELT6TZqAWwwoCRbae6aXm+j2qgybmCrmffHBE3gZWgQ8pTjpWWRedesWrwwfioLmyWqRmZRl9TgaWiJpFQZwLFz9WnDhbk8/rFeQjtPH+/my02pcdEXl2Onwwg7/iS5nhWwmKn/k378VIdufE0rFeIAKs9npH8SwAuxaT0GEiWv0AZuXppB6clslZlunKcJHHZK2g/UtbSWEodVLcYPhnFt7cZe46GeFxdSUxNb26BpkjTtwLQGqVFFlFqGb5ijjxz6BVEBpXbZVpLW0+OKFDlfKj166UTiQdk4GfWp28mwvGYFiVqlBDGw//nfsP/4n8SN";
        String got = FqSign.assembleMedusa("https://api5-normal-sinfonlineb.fqnovel.com/x/v1?aid=8662&device_id=7100000000000011&ts=1700000000", "{\"a\":1}".getBytes(StandardCharsets.UTF_8), true, 1700000000, "7100000000000011", "7.1.3.32", e);
        check("assembleMedusa", got, want);
        System.out.println("done");
    }
    static void check(String name, String got, String want) {
        if (got.equals(want)) System.out.println("PASS " + name);
        else { System.out.println("FAIL " + name + "\n got " + got + "\nwant " + want); }
    }
}
