package com.tomato.lite.core;
import java.nio.charset.StandardCharsets;
public class FqDbg {
  public static void main(String[] a){
    String q="aid=8662&device_id=7100000000000011&ts=1700000000";
    byte[] qsm3=FqCrypto.sm3(FqCrypto.utf8Bytes(q));
    byte[] bmd5=FqCrypto.md5("{\"a\":1}".getBytes(StandardCharsets.UTF_8));
    System.out.println("qsm3 "+FqCrypto.hex(qsm3));
    System.out.println("bmd5 "+FqCrypto.hex(bmd5));
    System.out.println("f13 "+FqCrypto.hex(FqSign.hashF13(qsm3,bmd5,FqCrypto.le32(1700000000),1700000000)));
    // brute test: compute branch2 orders is 360 bytes; ivV0<<6
  }
}
