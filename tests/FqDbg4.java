package com.tomato.lite.core;
public class FqDbg4 {
  public static void main(String[] a){
    byte[] sbox = FqSign.sbox();
    System.out.println("sbox len " + sbox.length + " first " + FqCrypto.hex(java.util.Arrays.copyOf(sbox,8)));
    System.out.println("key " + FqConst.MEDUSA_AES_KEY_HEX + " iv " + FqConst.MEDUSA_AES_IV_HEX);
  }
}
