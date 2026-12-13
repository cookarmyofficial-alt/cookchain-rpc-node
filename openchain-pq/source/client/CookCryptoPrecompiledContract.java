/* SPDX-License-Identifier: Apache-2.0 */
package org.hyperledger.besu.evm.precompile;

import java.util.Arrays;
import org.hyperledger.besu.evm.frame.MessageFrame;
import org.hyperledger.besu.evm.gascalculator.GasCalculator;
import org.apache.tuweni.bytes.Bytes;

/** TESTNET ONLY, address 0x0000000000000000000000000000000000000c01.
 * Wire v1: CCA1 | id:u8 | publicLength:u16be | signatureLength:u16be |
 * message:bytes32 | publicKey | signature. Reject malformed or unknown profiles.
 */
public final class CookCryptoPrecompiledContract extends AbstractPrecompiledContract {
  public CookCryptoPrecompiledContract(GasCalculator gasCalculator){super("COOK_CRYPTO_V1_TESTNET",gasCalculator);}
  @Override public long gasRequirement(Bytes input){
    int id=input.size()>4?Byte.toUnsignedInt(input.get(4)):0;
    // Conservative provisional lab pricing. Must be benchmarked before production.
    return (switch(id){case 1 -> 30000L;case 2 -> 150000L;case 3 -> 200000L;case 4 -> 800000L;case 5 -> 180000L;default -> 1000000L;})+16L*input.size();
  }
  @Override public PrecompileContractResult computePrecompile(Bytes input,MessageFrame frame){
    boolean valid=false;
    if(input.size()>=41&&input.size()<=12000){
      byte[] raw=input.toArrayUnsafe();
      int id=Byte.toUnsignedInt(raw[4]),pk=(Byte.toUnsignedInt(raw[5])<<8)|Byte.toUnsignedInt(raw[6]),sg=(Byte.toUnsignedInt(raw[7])<<8)|Byte.toUnsignedInt(raw[8]);
      if(raw[0]==0x43&&raw[1]==0x43&&raw[2]==0x41&&raw[3]==0x31&&pk==CookCryptoVerifier.publicLength(id)&&sg==CookCryptoVerifier.signatureLength(id)&&raw.length==41+pk+sg){
        valid=CookCryptoVerifier.verify(id,Arrays.copyOfRange(raw,41,41+pk),Arrays.copyOfRange(raw,41+pk,raw.length),Arrays.copyOfRange(raw,9,41));
      }
    }
    byte[] result=new byte[32];if(valid)result[31]=1;
    return PrecompileContractResult.success(Bytes.wrap(result));
  }
}
