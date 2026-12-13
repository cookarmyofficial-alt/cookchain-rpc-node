'use strict';
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const {spawn} = require('node:child_process');
const readline = require('node:readline/promises');
const E = require('./ethers.cjs');
const abi = require('./abi.json');
const rpc = 'https://rpc.cookscan.net/evm';
const contract = '0x34a8b10391cfe37b90be37755b9fa2a4dec184d9';
const chain = 20261001n;
const home = path.join(process.env.LOCALAPPDATA,'CookchainSolo','wallet');
const keyFile = path.join(home,'keys.json');
const roundsFile = path.join(home,'rounds.json');
const zeroTest = 'fc0059e1c7462fcbffd5a80e994369985d569740cb3817c8cfce37a32676b9c8';
const sleep = ms => new Promise(resolve=>setTimeout(resolve,ms));
function makeKeys(){
  const keys=crypto.generateKeyPairSync('ml-dsa-65');
  return {gas:E.Wallet.createRandom().privateKey,pq:keys.privateKey.export({format:'pem',type:'pkcs8'})};
}
async function run(){
  const worker=spawn(path.join(__dirname,'cook-randomx.exe'),[],{stdio:['pipe','pipe','inherit'],windowsHide:true});
  process.on('exit',()=>worker.kill());
  worker.on('error',err=>{console.error(err.message);process.exit(1);});
  const lines=readline.createInterface({input:worker.stdout})[Symbol.asyncIterator]();
  async function hash(bytes){
    worker.stdin.write(bytes.toString('hex')+'\n');
    const line=await lines.next();
    if(line.done||!/^[a-f0-9]{64}$/.test(line.value))throw Error('RandomX worker stopped.');
    return BigInt('0x'+line.value);
  }
  if(await hash(Buffer.alloc(32))!==BigInt('0x'+zeroTest))throw Error('RandomX self-test failed.');
  if(process.argv.includes('--self-test')){
    const k=crypto.createPrivateKey(makeKeys().pq);
    const msg=Buffer.alloc(32);
    if(!crypto.verify(null,msg,crypto.createPublicKey(k),crypto.sign(null,msg,k)))throw Error('Signature self-test failed.');
    console.log('RandomX mainnet vector and ML-DSA-65: OK');worker.stdin.end();return;
  }
  fs.mkdirSync(home,{recursive:true});
  if(!fs.existsSync(keyFile))fs.writeFileSync(keyFile,JSON.stringify(makeKeys()),{flag:'wx'});
  const keys=JSON.parse(fs.readFileSync(keyFile));
  const pq=crypto.createPrivateKey(keys.pq);
  const pub='0x'+crypto.createPublicKey(pq).export({format:'der',type:'spki'}).subarray(-1952).toString('hex');
  const provider=new E.JsonRpcProvider(rpc);
  if((await provider.getNetwork()).chainId!==chain||await provider.getCode(contract)==='0x')throw Error('Mainnet contract unavailable.');
  const signer=new E.Wallet(keys.gas,provider);
  const c=new E.Contract(contract,abi,signer);
  const ui=readline.createInterface({input:process.stdin,output:process.stdout});
  console.log('Cookchain Mainnet | RandomX | one CPU worker');
  const mode=(await ui.question('Press Enter for sponsored mining, or type SELF to pay your own fees: ')).trim().toUpperCase();
  if(!['','SELF'].includes(mode))throw Error('Unknown mode.');
  const sponsored=mode==='';
  const relay='https://zeven.zone/faucet/mainnet-mining-relay.php';
  if(sponsored){
    const status=await (await fetch(relay,{signal:AbortSignal.timeout(10000)})).json();
    if(status.chainId!==Number(chain)||status.contract?.toLowerCase()!==contract)throw Error('Unexpected sponsor configuration.');
    if(BigInt(status.balanceWei)===0n)throw Error('The sponsor needs COOK for gas. Your own wallet is not charged. Try again later.');
  }else console.log('Gas wallet: '+signer.address);
  console.log('Private backup directory: '+home);
  const beneficiary=E.getAddress((await ui.question('Public COOK reward address: ')).trim());
  if(beneficiary===E.ZeroAddress)throw Error('Invalid reward address.');
  console.log('Rewards: '+beneficiary+'\n'+(sponsored?'The relayer pays submission and settlement fees.':'Starting authorizes fees from your gas wallet.')+' Ctrl+C stops mining.');
  if((await ui.question('Type START to begin: ')).trim()!=='START'){ui.close();worker.stdin.end();provider.destroy();return;}
  ui.close();
  while(!sponsored && await provider.getBalance(signer.address)===0n){console.log('Waiting for mainnet COOK for gas at '+signer.address);await sleep(15000);}
  const target=await c.getFunction('target')(), span=Number(await c.ROUND_BLOCKS());
  let pending=fs.existsSync(roundsFile)?JSON.parse(fs.readFileSync(roundsFile)):[];
  function save(){fs.writeFileSync(roundsFile+'.tmp',JSON.stringify(pending));fs.renameSync(roundsFile+'.tmp',roundsFile);}
  // One anonymous signing identity per running instance. No wallet address is transmitted.
  const metricsKey=crypto.generateKeyPairSync('ed25519');
  const metricsId=metricsKey.publicKey.export({format:'der',type:'spki'}).subarray(-32).toString('hex');
  let measuredMs=0, measuredHashes=0, lastReport=0, warned=false;
  async function reportSpeed(count,ms){
    measuredHashes+=count;measuredMs+=ms;
    if(Date.now()-lastReport<20000)return;
    const milli=Math.round(measuredHashes*1000000/measuredMs),ts=Math.floor(Date.now()/1000);
    measuredHashes=0;measuredMs=0;lastReport=Date.now();
    const sig=crypto.sign(null,Buffer.from('cookchain-rate-v1:20261001:'+ts+':'+milli),metricsKey.privateKey).toString('hex');
    try{
      const response=await fetch('https://zeven.zone/faucet/mainnet-worker-rates.php',{method:'POST',headers:{'Content-Type':'application/json'},signal:AbortSignal.timeout(6000),body:JSON.stringify({chainId:20261001,milli,ts,id:metricsId,sig})});
      if(!response.ok)throw Error('HTTP '+response.status);
      warned=false;
    }catch(error){if(!warned)console.log('Explorer hashrate reporting unavailable:',error.message);warned=true;}
  }
  let nonce=crypto.randomBytes(8).readBigUInt64BE();
  for(;;){
    try{
      const height=await provider.getBlockNumber(),round=Math.floor(height/span);
      for(const saved of pending.filter(x=>!sponsored && height>(x.round+1)*span)){
        const w=await c.winners(saved.round);
        if(!w.claimed&&w.beneficiary.toLowerCase()===saved.beneficiary.toLowerCase()){
          const receipt=await (await c.settle(saved.round,{gasLimit:120000})).wait();
          console.log('Paid round',saved.round,receipt.hash);
        }
        pending=pending.filter(x=>x!==saved);save();
      }
      const anchor=await provider.getBlock(round*span-1);
      const buf=Buffer.alloc(256);
      Buffer.from(E.getBytes(E.AbiCoder.defaultAbiCoder().encode(['bytes32','uint256','address','uint256','bytes32','address','bytes32'],
        [E.id('Cookchain.RandomX.v1'),chain,contract,round,anchor.hash,beneficiary,E.keccak256(pub)]))).copy(buf);
      const started=Date.now();let count=0,best=1n<<256n,digest,winningNonce;
      do{
        buf.writeBigUInt64BE(nonce,248);
        const challenge=crypto.createHash('sha256').update(buf).digest(),score=await hash(challenge);
        if(score<best){best=score;digest=challenge;winningNonce=nonce;}
        nonce=BigInt.asUintN(64,nonce+1n);count++;
      }while(Date.now()-started<4000);
      void reportSpeed(count,Date.now()-started);
      console.log('Block',height,'round',round,(count*1000/(Date.now()-started)).toFixed(2)+' H/s');
      if(best>=target||Math.floor((await provider.getBlockNumber())/span)!==round)continue;
      const w=await c.winners(round);
      if(w.beneficiary===beneficiary||(w.beneficiary!==E.ZeroAddress&&BigInt(w.score)<=best))continue;
      if(!sponsored && !pending.some(x=>x.round===round&&x.beneficiary===beneficiary)){pending.push({round,beneficiary});save();}
      const signature=crypto.sign(null,digest,pq);
      if(sponsored){
        const response=await fetch(relay,{method:'POST',headers:{'Content-Type':'application/json'},signal:AbortSignal.timeout(20000),body:JSON.stringify({round,beneficiary,nonce:String(winningNonce),pub,signature:E.hexlify(signature)})});
        const data=await response.json();
        if(!response.ok||!/^0x[0-9a-f]{64}$/i.test(data.tx))throw Error(data.error||'Sponsor unavailable.');
        const sent=await provider.waitForTransaction(data.tx,1,40000);
        if(!sent || sent.status!==1)throw Error('Sponsored transaction not confirmed.');
        if(sent.to?.toLowerCase()!==contract || !sent.logs.some(log=>log.address.toLowerCase()===contract && log.topics[0]===c.interface.getEvent('Leading').topicHash && BigInt(log.topics[1])===BigInt(round) && BigInt(log.topics[2])===BigInt(beneficiary)))throw Error('Sponsored receipt does not match your submission.');
        console.log('Leading round',round,sent.hash);continue;
      }
      const receipt=await (await c.submit(round,beneficiary,winningNonce,pub,signature,{gasLimit:7500000})).wait();
      console.log('Leading round',round,receipt.hash);
    }catch(error){console.error(error.shortMessage||error.message);await sleep(5000);}
  }
}
run().catch(error=>{console.error(error.shortMessage||error.message);process.exit(1);});
