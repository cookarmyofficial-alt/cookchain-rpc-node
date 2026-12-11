/* SPDX-License-Identifier: Apache-2.0 */
package org.hyperledger.besu.evm.precompile;

import java.math.BigInteger;
import java.util.Arrays;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECPublicKeyParameters;
import org.bouncycastle.crypto.signers.ECDSASigner;
import org.bouncycastle.crypto.ec.CustomNamedCurves;
import org.bouncycastle.crypto.params.MLDSAParameters;
import org.bouncycastle.crypto.params.MLDSAPublicKeyParameters;
import org.bouncycastle.crypto.params.SLHDSAParameters;
import org.bouncycastle.crypto.params.SLHDSAPublicKeyParameters;
import org.bouncycastle.crypto.signers.MLDSASigner;
import org.bouncycastle.crypto.signers.SLHDSASigner;

/** Fixed, versioned laboratory profiles. No mutable algorithm administrator. */
public final class CookCryptoVerifier {
  private CookCryptoVerifier() {}
  public static int publicLength(int id) {
    return switch(id) {case 1 -> 33; case 2 -> 1952; case 3 -> 2592; case 4 -> 32; case 5 -> 1985; default -> -1;};
  }
  public static int signatureLength(int id) {
    return switch(id) {case 1 -> 64; case 2 -> 3309; case 3 -> 4627; case 4 -> 7856; case 5 -> 3373; default -> -1;};
  }
  public static ECDomainParameters ecDomain() {
    var p=CustomNamedCurves.getByName("secp256k1");
    return new ECDomainParameters(p.getCurve(),p.getG(),p.getN(),p.getH());
  }
  public static boolean verify(int id,byte[] pub,byte[] sig,byte[] message) {
    if(message.length!=32||pub.length!=publicLength(id)||sig.length!=signatureLength(id)) return false;
    try {
      switch(id) {
        case 1: {
          var d=ecDomain();
          var r=new BigInteger(1,Arrays.copyOfRange(sig,0,32));
          var s=new BigInteger(1,Arrays.copyOfRange(sig,32,64));
          if(r.signum()<=0||r.compareTo(d.getN())>=0||s.signum()<=0||s.compareTo(d.getN().shiftRight(1))>0)return false;
          var point=d.getCurve().decodePoint(pub);
          if(point.isInfinity()||!point.isValid())return false;
          var signer=new ECDSASigner();signer.init(false,new ECPublicKeyParameters(point,d));
          return signer.verifySignature(message,r,s);
        }
        case 2: case 3: {
          var signer=new MLDSASigner();
          signer.init(false,new MLDSAPublicKeyParameters(id==2?MLDSAParameters.ml_dsa_65:MLDSAParameters.ml_dsa_87,pub));
          signer.update(message,0,message.length);
          return signer.verifySignature(sig);
        }
        case 4: {
          var signer=new SLHDSASigner();signer.init(false,new SLHDSAPublicKeyParameters(SLHDSAParameters.sha2_128s,pub));
          return signer.verifySignature(message,sig);
        }
        case 5:
          return verify(1,Arrays.copyOfRange(pub,0,33),Arrays.copyOfRange(sig,0,64),message)
              && verify(2,Arrays.copyOfRange(pub,33,pub.length),Arrays.copyOfRange(sig,64,sig.length),message);
        default:return false;
      }
    }catch(RuntimeException invalid){return false;}
  }
}
