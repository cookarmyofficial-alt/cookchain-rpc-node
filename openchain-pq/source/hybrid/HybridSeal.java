package org.hyperledger.besu.consensus.common.bft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.Properties;
import org.apache.tuweni.bytes.Bytes;
import org.bouncycastle.crypto.params.*;
import org.bouncycastle.crypto.signers.MLDSASigner;
import org.hyperledger.besu.crypto.*;
import org.hyperledger.besu.datatypes.Address;
import org.hyperledger.besu.datatypes.Hash;
import org.hyperledger.besu.ethereum.core.Util;

/** Lab-only wire format: classical recoverable seal followed by a pure ML-DSA-65 signature. */
public final class HybridSeal extends SECPSignature {
  private static final Properties REGISTRY = load("/config/validators.properties");
  private static final Bytes DOMAIN = Bytes.fromHexString(REGISTRY.getProperty("domain"));
  private static final long ACTIVATION = Long.parseUnsignedLong(REGISTRY.getProperty("activation", "0"));
  private final SECPSignature classical;
  private final Bytes pq;

  private HybridSeal(SECPSignature classical, Bytes pq) {
    super(classical.getR(), classical.getS(), classical.getRecId());
    this.classical = classical;
    this.pq = pq;
  }
  private static Properties load(String path) {
    var properties = new Properties();
    try (var in = Files.newInputStream(Path.of(path))) { properties.load(in); }
    catch (IOException e) { throw new IllegalStateException("Missing lab configuration: "+path,e); }
    return properties;
  }
  private static class SigningKey {
    static final MLDSAPrivateKeyParameters KEY = new MLDSAPrivateKeyParameters(
        MLDSAParameters.ml_dsa_65, HexFormat.of().parseHex(load("/data/validator-pq.properties").getProperty("private")));
  }
  private static byte[] message(int role, Bytes digest, SECPSignature classical) {
    return Bytes.concatenate(DOMAIN, Bytes.of(role), digest, classical.encodedBytes()).toArray();
  }
  public static SECPSignature sign(SECPSignature classical, Bytes digest, int role, long height) {
    if(height < ACTIVATION) return classical;
    var signer = new MLDSASigner();
    signer.init(true, SigningKey.KEY);
    byte[] msg = message(role,digest,classical);
    signer.update(msg,0,msg.length);
    try { return new HybridSeal(classical,Bytes.wrap(signer.generateSignature())); }
    catch (org.bouncycastle.crypto.CryptoException e) { throw new IllegalStateException("Validator signing failed",e); }
  }
  public static SECPSignature decode(Bytes bytes) {
    if(bytes.size()==65) return SignatureAlgorithmFactory.getInstance().decodeSignature(bytes);
    if(bytes.size()!=65+3309) throw new IllegalArgumentException("Expected hybrid QBFT seal");
    return new HybridSeal(SignatureAlgorithmFactory.getInstance().decodeSignature(bytes.slice(0,65)),bytes.slice(65));
  }
  public static Address author(SECPSignature signature, Hash digest, int role, long height) {
    if(height < ACTIVATION) {
      if(signature instanceof HybridSeal) throw new IllegalArgumentException("Premature PQ seal");
      return Util.signatureToAddress(signature,digest);
    }
    if(!(signature instanceof HybridSeal seal)) throw new IllegalArgumentException("Missing PQ seal");
    var address = Util.signatureToAddress(seal.classical,digest);
    var key = REGISTRY.getProperty(address.toHexString().toLowerCase(java.util.Locale.ROOT));
    if(key==null) throw new IllegalArgumentException("Unregistered validator");
    var signer = new MLDSASigner();
    signer.init(false,new MLDSAPublicKeyParameters(MLDSAParameters.ml_dsa_65,HexFormat.of().parseHex(key)));
    byte[] msg = message(role,digest.getBytes(),seal.classical);
    signer.update(msg,0,msg.length);
    if(!signer.verifySignature(seal.pq.toArray())) throw new IllegalArgumentException("Invalid PQ validator seal");
    return address;
  }
  @Override public Bytes encodedBytes() { return Bytes.concatenate(classical.encodedBytes(),pq); }
}
