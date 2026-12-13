/* SPDX-License-Identifier: Apache-2.0 */
package org.hyperledger.besu.evm.precompile;

import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Properties;
import java.io.*;
import org.bouncycastle.crypto.*;
import org.bouncycastle.crypto.params.*;
import org.bouncycastle.crypto.generators.ECKeyPairGenerator;
import org.bouncycastle.crypto.signers.*;
import org.bouncycastle.crypto.digests.SHA256Digest;
import org.bouncycastle.util.BigIntegers;
import org.bouncycastle.crypto.generators.MLDSAKeyPairGenerator;
import org.bouncycastle.crypto.generators.SLHDSAKeyPairGenerator;

/** Local test-key utility. Private keys never go to RPC or stdout. */
public final class CookCryptoTool {
  static final SecureRandom RNG=new SecureRandom();static final HexFormat HEX=HexFormat.of();
  static byte[][] generate(int id){
    if(id==5){var ec=generate(1);var pq=generate(2);return new byte[][]{join(ec[0],pq[0]),join(ec[1],pq[1])};}
    AsymmetricCipherKeyPair pair;
    if(id==1){var gen=new ECKeyPairGenerator();gen.init(new ECKeyGenerationParameters(CookCryptoVerifier.ecDomain(),RNG));pair=gen.generateKeyPair();return new byte[][]{((ECPublicKeyParameters)pair.getPublic()).getQ().getEncoded(true),BigIntegers.asUnsignedByteArray(32,((ECPrivateKeyParameters)pair.getPrivate()).getD())};}
    if(id==2||id==3){var gen=new MLDSAKeyPairGenerator();gen.init(new MLDSAKeyGenerationParameters(RNG,id==2?MLDSAParameters.ml_dsa_65:MLDSAParameters.ml_dsa_87));pair=gen.generateKeyPair();return new byte[][]{((MLDSAPublicKeyParameters)pair.getPublic()).getEncoded(),((MLDSAPrivateKeyParameters)pair.getPrivate()).getEncoded()};}
    if(id==4){var gen=new SLHDSAKeyPairGenerator();gen.init(new SLHDSAKeyGenerationParameters(RNG,SLHDSAParameters.sha2_128s));pair=gen.generateKeyPair();return new byte[][]{((SLHDSAPublicKeyParameters)pair.getPublic()).getEncoded(),((SLHDSAPrivateKeyParameters)pair.getPrivate()).getEncoded()};}
    throw new IllegalArgumentException("Unknown algorithm");
  }
  static byte[] join(byte[] a,byte[] b){var out=java.util.Arrays.copyOf(a,a.length+b.length);System.arraycopy(b,0,out,a.length,b.length);return out;}
  static byte[] sign(int id,byte[] secret,byte[] msg) throws Exception {
    if(msg.length!=32)throw new IllegalArgumentException("32-byte digest required");
    if(id==5)return join(sign(1,java.util.Arrays.copyOfRange(secret,0,32),msg),sign(2,java.util.Arrays.copyOfRange(secret,32,secret.length),msg));
    if(id==1){var d=CookCryptoVerifier.ecDomain();var signer=new ECDSASigner(new HMacDSAKCalculator(new SHA256Digest()));signer.init(true,new ECPrivateKeyParameters(new java.math.BigInteger(1,secret),d));var rs=signer.generateSignature(msg);if(rs[1].compareTo(d.getN().shiftRight(1))>0)rs[1]=d.getN().subtract(rs[1]);return join(BigIntegers.asUnsignedByteArray(32,rs[0]),BigIntegers.asUnsignedByteArray(32,rs[1]));}
    if(id==2||id==3){var signer=new MLDSASigner();signer.init(true,new ParametersWithRandom(new MLDSAPrivateKeyParameters(id==2?MLDSAParameters.ml_dsa_65:MLDSAParameters.ml_dsa_87,secret),RNG));signer.update(msg,0,msg.length);return signer.generateSignature();}
    if(id==4){var signer=new SLHDSASigner();signer.init(true,new ParametersWithRandom(new SLHDSAPrivateKeyParameters(SLHDSAParameters.sha2_128s,secret),RNG));return signer.generateSignature(msg);}
    throw new IllegalArgumentException("Unknown algorithm");
  }
  public static void main(String[] args)throws Exception{
    if(args[0].equals("selftest")){
      for(int id=1;id<=5;id++){var keys=generate(id);byte[] msg=new byte[32];RNG.nextBytes(msg);var sig=sign(id,keys[1],msg);if(!CookCryptoVerifier.verify(id,keys[0],sig,msg))throw new AssertionError("Valid signature rejected: "+id);msg[0]^=1;if(CookCryptoVerifier.verify(id,keys[0],sig,msg))throw new AssertionError("Wrong message accepted");msg[0]^=1;sig[0]^=1;if(CookCryptoVerifier.verify(id,keys[0],sig,msg))throw new AssertionError("Wrong signature accepted");System.out.println("PASS algorithm="+id+" public="+keys[0].length+" signature="+sig.length);}
      return;
    }
    if(args[0].equals("generate")){
      int id=Integer.parseInt(args[1]);var k=generate(id);var p=new Properties();p.setProperty("algorithm",String.valueOf(id));p.setProperty("public",HEX.formatHex(k[0]));p.setProperty("private",HEX.formatHex(k[1]));var target=Path.of(args[2]);Files.createFile(target,PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));try(var out=Files.newOutputStream(target)){p.store(out,"TESTNET ONLY; do not reuse for mainnet");}System.out.println(HEX.formatHex(k[0]));return;
    }
    if(args[0].equals("sign")){var p=new Properties();try(var in=Files.newInputStream(Path.of(args[1]))){p.load(in);}System.out.println(HEX.formatHex(sign(Integer.parseInt(p.getProperty("algorithm")),HEX.parseHex(p.getProperty("private")),HEX.parseHex(args[2].replaceFirst("^0x","")))));return;}
    throw new IllegalArgumentException("selftest | generate id keyfile | sign keyfile digest");
  }
}
