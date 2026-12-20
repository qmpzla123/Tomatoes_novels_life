package com.tomato.lite.core;
public class FqDbg5 {
  public static void main(String[] a){
    int word = 1700000000 & 3;
    int[] keys = FqSign.expandAES(FqCrypto.unhex(FqConst.MEDUSA_AES_KEY_HEX), word);
    StringBuilder sb=new StringBuilder();
    for(int i=0;i<16;i+=4){ for(int j=0;j<4;j++){ sb.append(String.format("%02x",keys[(i/4)*4+ (i/4<0?0:0)+j])); } }
    System.out.println("word "+word);
    for(int r=0;r<12;r+=4){ for(int i=0;i<4;i++){ StringBuilder row=new StringBuilder(); for(int j=0;j<4;j++) row.append(String.format("%02x", keys[r*4+i*4+j])); System.out.print(row+" "); } System.out.println(); }
    byte[] in = new byte[16]; java.util.Arrays.fill(in,(byte)0x11);
    System.out.println("block "+FqCrypto.hex(FqSign.block(FqSign.newAesV3(FqCrypto.unhex(FqConst.MEDUSA_AES_KEY_HEX),1700000000), in)));
  }
}
