const fs=require('node:fs'), {Wallet}=require('./ethers.cjs');
const file='/mining-data/signer';
try{fs.writeFileSync(file,Wallet.createRandom().privateKey,{flag:'wx',mode:0o600});}
catch(e){if(e.code!=='EEXIST')throw e;}
console.log(new Wallet(fs.readFileSync(file,'utf8')).address);
