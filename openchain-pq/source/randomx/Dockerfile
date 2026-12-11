FROM cookchain-hybrid-qbft:height-v2 AS hybrid
FROM eclipse-temurin:25-jdk AS build
RUN apt-get update && apt-get install -y --no-install-recommends gcc librandomx-dev
COPY --from=hybrid /opt/besu/lib /besulib
RUN apt-get install -y --no-install-recommends libc6-dev
WORKDIR /work
COPY randomx/RandomXPrecompile.java randomx/randomx.c client/MainnetPrecompiledContracts.java ./
RUN sed -i '/new CookCryptoPrecompiledContract(gasCalculator)/a\    registry.put(Address.fromHexString("0x0000000000000000000000000000000000000c02"), new RandomXPrecompile(gasCalculator));' MainnetPrecompiledContracts.java && mkdir classes && javac -proc:none -cp '/besulib/*' -d classes *.java && jar --update --file /besulib/besu-evm-26.9.0.jar -C classes . && gcc -O2 -shared -fPIC -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" randomx.c -o libcookrandomx.so -L/usr/lib/x86_64-linux-gnu -lrandomx -Wl,-rpath,'$ORIGIN' && cp -L /usr/lib/x86_64-linux-gnu/librandomx.so.0 librandomx.so.0
FROM hybrid
COPY --from=build /besulib/besu-evm-26.9.0.jar /work/libcookrandomx.so /work/librandomx.so.0 /opt/besu/lib/
RUN java -cp '/opt/besu/lib/*' org.hyperledger.besu.evm.precompile.RandomXPrecompile

