# Cookchain RandomX solo miner

Cookchain Mainnet Â· Chain ID 20261001 Â· One CPU worker

## Windows x64

Download the [Windows installer](https://github.com/cookarmyofficial-alt/cookchain-rpc-node/releases/download/solo-miner-v1.1.1/Cookchain-Solo-Miner-Setup-x64-1.1.1.exe). Verify the SHA-256 against [SHA256SUMS](SHA256SUMS). Start **Cookchain Solo Miner**, press Enter for sponsored submissions, enter your public reward address, then type **START**. Press Ctrl+C to stop.

## Linux x86-64

Linux 1.1.2 keeps mining after a competing payout. Rebuild the image with the updated package and reuse your existing private data directory.

Download [the Linux Docker build package](cookchain-solo-v1.tar.gz). The unpacked sources are in [linux](linux/).

~~~sh
tar -xzf cookchain-solo-v1.tar.gz
docker build -t cookchain-solo:v1 .
install -d -m 700 "$PWD/data"
docker run --rm --network none --user "$(id -u):$(id -g)" -v "$PWD/data:/mining-data" --entrypoint node cookchain-solo:v1 /miner/gas-address.cjs
~~~

Fund the generated address with enough COOK to cover submission fees. Set BENEFICIARY to your public reward address before starting.

~~~sh
docker run --rm --cpus=1 --memory=2g --user "$(id -u):$(id -g)" -v "$PWD/data:/mining-data" -e COOK_CHAIN_ID=20261001 -e RPC=https://rpc.cookscan.net/evm -e CONTRACT=0x34a8b10391cfe37b90be37755b9fa2a4dec184d9 -e BENEFICIARY cookchain-solo:v1
~~~

Keep your local miner wallet private. QBFT validators finalize blocks. RandomX miners compete for the best eligible submission in each 32-block round.
