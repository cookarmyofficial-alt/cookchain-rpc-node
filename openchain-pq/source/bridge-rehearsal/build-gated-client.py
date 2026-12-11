"""Build the isolated, height-gated PQ/RandomX candidate from pinned Besu sources."""
import io
import subprocess
import tarfile
from pathlib import Path

here = Path(__file__).resolve().parent
repo = here.parent / "besu-hybrid-lab"
revision = "ee9c64c8ed031cba5c6bcdb502a79c03c3a467c4"
def source(name):
    path = "evm/src/main/java/org/hyperledger/besu/evm/" + name
    return subprocess.check_output(["git", "-C", str(repo), "show", revision + ":" + path]).decode()

registry = source("precompile/PrecompileContractRegistry.java")
needle = "  /** Instantiates a new Precompile contract registry. */"
assert registry.count(needle) == 1
registry = registry.replace(needle, """  private final Map<Address, PrecompiledContract> forkContracts = new HashMap<>(2);

  public void putAtCookFork(Address address, PrecompiledContract contract) {
    forkContracts.put(address, contract);
  }

  public PrecompiledContract getForBlock(Address address, long height) {
    PrecompiledContract forkContract = forkContracts.get(address);
    if (forkContract != null && height >= CookFork.HEIGHT) return forkContract;
    return get(address);
  }

  private static final class CookFork {
    private static final long HEIGHT = loadHeight();
    private static long loadHeight() {
      var registry = new java.util.Properties();
      try (var in = java.nio.file.Files.newInputStream(java.nio.file.Path.of("/config/validators.properties"))) {
        registry.load(in);
      } catch (java.io.IOException e) {
        throw new IllegalStateException("Missing Cookchain fork configuration", e);
      }
      long height = Long.parseLong(registry.getProperty("activation"));
      if (height <= 0) throw new IllegalArgumentException("Expected a positive Cookchain fork height");
      return height;
    }
  }

""" + needle)
processor = source("processor/MessageCallProcessor.java")
needle = "precompiles.get(frame.getContractAddress())"
assert processor.count(needle) == 1
processor = processor.replace(needle, "precompiles.getForBlock(frame.getContractAddress(), frame.getBlockValues().getNumber())")
mainnet = (here.parent / "client/MainnetPrecompiledContracts.java").read_text()
needle = 'registry.put(Address.fromHexString("0x0000000000000000000000000000000000000c01"), new CookCryptoPrecompiledContract(gasCalculator));'
assert mainnet.count(needle) == 1
mainnet = mainnet.replace(needle, needle.replace("registry.put","registry.putAtCookFork") + "\n    " + needle.replace("registry.put","registry.putAtCookFork").replace("0c01","0c02").replace("CookCryptoPrecompiledContract","RandomXPrecompile"))
files = {"MessageCallProcessor.java":processor,"PrecompileContractRegistry.java":registry,"MainnetPrecompiledContracts.java":mainnet,"Dockerfile":"""FROM cookchain-randomx:trial AS prior
FROM eclipse-temurin:25-jdk AS compile
COPY --from=prior /opt/besu/lib /besulib
WORKDIR /work
COPY *.java ./
RUN mkdir classes && javac -proc:none -cp '/besulib/*' -d classes *.java && jar --update --file /besulib/besu-evm-26.9.0.jar -C classes .
FROM prior
COPY --from=compile /besulib/besu-evm-26.9.0.jar /opt/besu/lib/
"""}
archive = io.BytesIO()
with tarfile.open(fileobj=archive,mode="w:gz") as tar:
    for name,value in files.items():
        data=value.encode(); info=tarfile.TarInfo(name); info.size=len(data)
        tar.addfile(info,io.BytesIO(data))
subprocess.run(["docker","build","-t","cookchain-pq:height-gated-v1","-"],input=archive.getvalue(),check=True)
