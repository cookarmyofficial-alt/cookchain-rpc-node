package org.hyperledger.besu.evm.precompile;

import org.apache.tuweni.bytes.Bytes;
import org.hyperledger.besu.evm.frame.MessageFrame;
import org.hyperledger.besu.evm.gascalculator.GasCalculator;

public final class RandomXPrecompile extends AbstractPrecompiledContract {
  static { System.load("/opt/besu/lib/libcookrandomx.so"); }

  public RandomXPrecompile(GasCalculator calculator) {
    super("COOK_TESTNET_RANDOMX_V1", calculator);
  }

  static synchronized native byte[] hash(byte[] input);

  public static void main(String[] args) {
    byte[] result = hash(new byte[32]);
    if (result.length != 32 || !java.util.Arrays.equals(result, hash(new byte[32])))
      throw new AssertionError("RandomX self-test failed");
    System.out.println("Cookchain RandomX zero challenge: " + java.util.HexFormat.of().formatHex(result));
  }

  @Override public long gasRequirement(Bytes input) { return 6000000L; }

  @Override public PrecompileContractResult computePrecompile(Bytes input, MessageFrame frame) {
    if (input.size() != 32) return PrecompileContractResult.success(Bytes.EMPTY);
    return PrecompileContractResult.success(Bytes.wrap(hash(input.toArray())));
  }
}

