FROM hyperledger/besu:26.9.0 AS original
FROM eclipse-temurin:25-jdk AS compiler
WORKDIR /build
COPY --from=original /opt/besu/lib/ /build/lib/
COPY client/*.java /build/src/
RUN mkdir classes && javac -cp '/build/lib/*' -d classes /build/src/*.java \
 && jar --update --file /build/lib/besu-evm-26.9.0.jar -C classes . \
 && java -cp '/build/lib/*' org.hyperledger.besu.evm.precompile.CookCryptoTool selftest
FROM hyperledger/besu:26.9.0
COPY --from=compiler /build/lib/besu-evm-26.9.0.jar /opt/besu/lib/besu-evm-26.9.0.jar
LABEL org.cookchain.purpose="isolated-crypto-agility-testnet-only" org.cookchain.precompile="0x0000000000000000000000000000000000000c01"
