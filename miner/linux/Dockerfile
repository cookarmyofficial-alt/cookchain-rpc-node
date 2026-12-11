FROM hyperledger/besu:26.9.0 AS besu
FROM eclipse-temurin:25-jdk AS build
RUN apt-get update && apt-get install -y --no-install-recommends gcc libc6-dev librandomx-dev
COPY --from=besu /opt/besu/lib /besulib
WORKDIR /work
COPY *.java randomx.c ./
RUN mkdir classes && javac -proc:none -cp '/besulib/*' -d classes *.java && gcc -O2 -shared -fPIC -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" randomx.c -o libcookrandomx.so -lrandomx -Wl,-rpath,'$ORIGIN' && cp -L /usr/lib/x86_64-linux-gnu/librandomx.so.0 .
FROM node:22-bookworm-slim AS node
FROM besu
COPY --from=node /usr/local/bin/node /usr/local/bin/node
COPY --from=build /work/classes /miner/classes
COPY --from=build /work/libcookrandomx.so /work/librandomx.so.0 /opt/besu/lib/
WORKDIR /miner
COPY *.cjs abi.json ./
RUN java -cp '/miner/classes:/opt/besu/lib/*' org.hyperledger.besu.evm.precompile.RandomXPrecompile | grep -F fc0059e1c7462fcbffd5a80e994369985d569740cb3817c8cfce37a32676b9c8
ENTRYPOINT ["/usr/local/bin/node","/miner/miner.cjs"]
