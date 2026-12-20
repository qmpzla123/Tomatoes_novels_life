package com.tomato.lite.core;
import java.util.Arrays;
public class FqDbg3 {
  public static void main(String[] a) {
    byte[] data = new byte[64]; Arrays.fill(data, (byte)0x11);
    System.out.println("java " + FqCrypto.hex(FqSign.encryptMedusa(data, 1700000000)));
    byte[] d2 = new byte[32];
    System.out.println("java2 " + FqCrypto.hex(FqSign.encryptMedusa(d2, 123)));
  }
}
