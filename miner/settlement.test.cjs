const {test}=require('node:test');
const assert=require('node:assert/strict');
const {settlementQueue}=require('./linux/miner.cjs');
function setup(){
  const w={claimed:false,beneficiary:'A'};
  const c={winners:async()=>w, settle:async()=>{w.calls++;return {hash:'tx'};}};
  w.calls=0;
  c.settle.staticCall=async()=>{};
  const rpc={getTransactionReceipt:async()=>null};
  return {c,w,rpc,step:settlementQueue(c,rpc,'a',{})};
}
test('already claimed or different winner',async()=>{
  const {step,w}=setup();
  w.claimed=true;assert.ok(await step(1,1));
  w.claimed=false;w.beneficiary='B';assert.ok(await step(2,1));
  assert.equal(w.calls,0);
});
test('60605 race after sending',async()=>{
  const {step,w,rpc}=setup();
  assert.equal(await step(60605,5),false);
  assert.equal(await step(60605,6),false);
  rpc.getTransactionReceipt=async()=>({status:0});
  w.claimed=true;
  assert.ok(await step(60605,7));
  assert.equal(w.calls,1);
});
test('preflight detects competing settlement',async()=>{
  const {step,w,c}=setup();
  c.settle.staticCall=async()=>{w.claimed=true;throw Error('revert');};
  assert.ok(await step(2,4));assert.equal(w.calls,0);
});
test('RPC error retains round and retries with backoff',async()=>{
  const {step,w,c,rpc}=setup();
  const read=c.winners;c.winners=async()=>{throw Error('timeout');};
  assert.equal(await step(1,4),false);
  c.winners=read;
  assert.equal(await step(1,8),false);assert.equal(w.calls,0);
  assert.equal(await step(1,14),false);assert.equal(w.calls,1);
  rpc.getTransactionReceipt=async()=>({status:1,hash:'tx'});
  assert.ok(await step(1,15));
});
