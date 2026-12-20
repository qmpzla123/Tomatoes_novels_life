package com.tomato.lite.core;
import java.nio.charset.StandardCharsets;
public class FqDbg2 {
  public static void main(String[] a) throws Exception {
    FqSign.Entropy e = new FqSign.Entropy();
    e.EnvLaunch = 103; e.EnvPID = 11691; e.NowSecs = 1700000000; e.MessageRandom = 1273073252;
    e.Random = (int) 2378451149L; e.PackedRandom = (int) 2253366658L;
    byte[] body = "{\"a\":1}".getBytes(StandardCharsets.UTF_8);
    byte[] device = FqSign.deviceProto("7100000000000011");
    System.out.println("deviceProto len " + device.length + " " + FqCrypto.hex(java.util.Arrays.copyOf(device, Math.min(40,device.length))));
  }
}
