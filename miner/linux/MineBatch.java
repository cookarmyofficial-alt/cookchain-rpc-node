package org.hyperledger.besu.evm.precompile;
import java.io.*;
import java.util.HexFormat;
import java.security.MessageDigest;
import java.nio.ByteBuffer;

// Each input line is the seven static ABI words preceding the uint256 nonce.
public final class MineBatch {
  public static void main(String[] args) throws Exception {
    var hex = HexFormat.of();
    var sha = MessageDigest.getInstance("SHA-256");
    var reader = new BufferedReader(new InputStreamReader(System.in));
    long nonce = new java.security.SecureRandom().nextLong();
    for (String line; (line=reader.readLine())!=null;) {
      var prefix=hex.parseHex(line);
      if(prefix.length!=224) throw new IllegalArgumentException("Invalid job");
      var buf=ByteBuffer.allocate(256);
      buf.put(prefix);
      long end=System.nanoTime()+4_000_000_000L, bestNonce=0;
      byte[] best=null, digest=null;
      int count=0;
      long start=System.nanoTime();
      do {
        buf.putLong(248,nonce);
        var challenge=sha.digest(buf.array());
        var score=RandomXPrecompile.hash(challenge);
        if(best==null || java.util.Arrays.compareUnsigned(score,best)<0) {
          best=score; digest=challenge; bestNonce=nonce;
        }
        nonce++; count++;
      } while(System.nanoTime()<end);
      System.out.println(Long.toUnsignedString(bestNonce)+" "+hex.formatHex(digest)+" "+hex.formatHex(best)+" "+(count*1e9/(System.nanoTime()-start)));
    }
  }
}
