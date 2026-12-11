const E = require('./ethers.cjs');
const fs = require('node:fs');
const {spawn,execFileSync} = require('node:child_process');
const readline = require('node:readline');
const abi = require('./abi.json');
const {RPC, CONTRACT, BENEFICIARY} = process.env;
const dir='/mining-data';
process.umask(0o077);
const java=['-Xmx96m','-cp','/miner/classes:/opt/besu/lib/*'];
const tool='org.hyperledger.besu.evm.precompile.CookCryptoTool';
function keyop(...args){return execFileSync('java',[...java,tool,...args],{encoding:'utf8'}).trim();}
async function main(){
  const provider=new E.JsonRpcProvider(RPC);
  const chainId = BigInt(process.env.COOK_CHAIN_ID || '2026120401');
  if (![2026120401n,20261001n].includes(chainId) || (await provider.getNetwork()).chainId !== chainId) throw Error('Wrong chain');
  if (chainId === 20261001n && (await provider.getCode(CONTRACT)) === '0x') throw Error('Mainnet mining contract missing');
  const signerFile=dir+'/signer';
  if(!fs.existsSync(signerFile)) fs.writeFileSync(signerFile,E.Wallet.createRandom().privateKey,{flag:'wx'});
  const signer=new E.Wallet(fs.readFileSync(signerFile,'utf8'),provider);
  const c=new E.Contract(CONTRACT,abi,signer);
  const target=await c.getFunction('target')(), span=Number(await c.ROUND_BLOCKS());
  const key=dir+'/pq.properties';
  if(!fs.existsSync(key)) keyop('generate','2',key);
  const pub='0x'+fs.readFileSync(key,'utf8').match(/^public=([a-f0-9]+)$/m)[1];
  const pendingFile=dir+'/rounds.json';
  let pending=fs.existsSync(pendingFile)?JSON.parse(fs.readFileSync(pendingFile)):[];
  function save(){fs.writeFileSync(pendingFile+'.new',JSON.stringify(pending));fs.renameSync(pendingFile+'.new',pendingFile);}
  const child=spawn('java',[...java,'org.hyperledger.besu.evm.precompile.MineBatch'],{stdio:['pipe','pipe','inherit']});
  const lines=readline.createInterface({input:child.stdout})[Symbol.asyncIterator]();
  const gas = chainId === 2026120401n ? {gasPrice:0n,type:0} : {};
  for(;;){
    const height=await provider.getBlockNumber(),round=Math.floor(height/span);
    for(const n of pending.filter(n=>n<round && (chainId !== 20261001n || height > (n+1)*span))){
      const w=await c.winners(n);
      if(!w.claimed && w.beneficiary.toLowerCase()===BENEFICIARY.toLowerCase()){
        const receipt=await (await c.settle(n,{...gas,gasLimit:120000})).wait();
        console.log('Paid round',n,'to',BENEFICIARY,'tx',receipt.hash);
      }
      pending=pending.filter(i=>i!==n);save();
    }
    const anchor=await provider.getBlock(round*span-1);
    const prefix=E.AbiCoder.defaultAbiCoder().encode(['bytes32','uint256','address','uint256','bytes32','address','bytes32'],
      [E.id('Cookchain.RandomX.v1'),chainId,CONTRACT,round,anchor.hash,BENEFICIARY,E.keccak256(pub)]);
    child.stdin.write(prefix.slice(2)+'\n');
    const line=await lines.next();if(line.done)throw Error('Hash worker exited');
    const [nonce,digest,score,rate]=line.value.split(' ');
    console.log('height',height,'round',round,Number(rate).toFixed(2)+' H/s');
    if(BigInt('0x'+score)>=target || Math.floor((await provider.getBlockNumber())/span)!==round)continue;
    const winner=await c.winners(round);
    if(winner.beneficiary===BENEFICIARY || (winner.beneficiary!==E.ZeroAddress && BigInt(winner.score)<=BigInt('0x'+score)))continue;
    const sig='0x'+keyop('sign',key,digest);
    if(!pending.includes(round)){pending.push(round);save();}
    try{
      const receipt=await(await c.submit(round,BENEFICIARY,nonce,pub,sig,{...gas,gasLimit:7500000})).wait();
      console.log('Leading round',round,'tx',receipt.hash);
    }catch(error){console.error('Submission',round,error.shortMessage||error.message);}
  }
}
main().catch(e=>{console.error(e.shortMessage||e.message);process.exit(1);});



