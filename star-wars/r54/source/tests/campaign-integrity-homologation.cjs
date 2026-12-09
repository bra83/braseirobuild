'use strict';
// Exercita o bundle efetivamente empacotado no Android. Não substitui a homologação física.
const fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const bundle=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/vtt/js/core/uiBridge.bundle.js'),'utf8');
const anchor='try{const m=req("js/core/uiBridge.mjs");';
assert.ok(bundle.includes(anchor),'Bundle loader mudou: atualizar adaptador de testes');
const data=new Map();
const storage={getItem:k=>data.get(k)??null,setItem:(k,v)=>data.set(k,String(v)),removeItem:k=>data.delete(k)};
const w={localStorage:storage,structuredClone,console,setTimeout,clearTimeout};w.window=w;
// Run in the same JS realm as structuredClone and test inputs, as Android WebView does.
new Function('window','globalThis','localStorage','structuredClone','console',bundle.replace(anchor,'g.__testRequire=req;'+anchor))(w,w,storage,structuredClone,console);
assert.equal(w.__BRASEIRO_ENGINE_BUNDLE__.ok,true);
const b=w.BraseiroGameBridge;
const ok=(r,label)=>{assert.equal(r.ok,true,label+': '+(r.message||''));return r.data};
// Keep exact serialized equality; report the first differing field without truncating a full campaign.
const same=(a,b,label)=>{
 const aa=JSON.stringify(a),bb=JSON.stringify(b);
 if(aa===bb)return;
 function diff(x,y,at='
const rules=w.__testRequire('js/rules/narrativeDice.mjs');
let seed=42;
const rng=()=>((seed=(Math.imul(1664525,seed)+1013904223)>>>0)/4294967296);
const types=['ability','proficiency','difficulty','challenge','boost','setback'];
for(let i=0;i<100000;i++){
 const pool=Object.fromEntries(types.map(k=>[k,Math.floor(rng()*6)])),r=rules.rollPool(pool,rng);
 const raw={success:0,failure:0,advantage:0,threat:0,triumph:0,despair:0};
 for(const f of r.faces){same(f.face,rules.diceFacesForTests[f.type][f.index],'face');for(const [k,n] of Object.entries(f.face))raw[k]+=n}
 assert.equal(r.netSuccess,raw.success+raw.triumph-raw.failure-raw.despair);
 assert.equal(r.netAdvantage,raw.advantage-raw.threat);assert.equal(r.success,r.netSuccess>0);
 assert.equal(r.triumph,raw.triumph);assert.equal(r.despair,raw.despair);
}
console.log('PASS 100000 deterministic narrative rolls');
// Mock native transport, not physics. Real geometry is exercised by the JVM suite.
let nativeCalls=0;
w.BraseiroDice={simulate(raw){
 nativeCalls++;const pool=JSON.parse(raw);
 const faces=types.flatMap(type=>Array.from({length:pool[type]},()=>({type,index:rules.diceFacesForTests[type].length-1})));
 return JSON.stringify({ok:true,seed:'-194012341231',physicsSteps:410,faces});
}};
const nativeRoll=rules.rollPool(Object.fromEntries(types.map(t=>[t,1])));
assert.equal(nativeCalls,1);assert.equal(nativeRoll.physical.seed,'-194012341231');
assert.equal(nativeRoll.faces.length,6);assert.equal(nativeRoll.triumph,1);assert.equal(nativeRoll.despair,1);
rules.rollPool({ability:1},()=>0);assert.equal(nativeCalls,1);
w.BraseiroDice.simulate=()=>JSON.stringify({ok:true,seed:'5',faces:[{type:'challenge',index:0}]});
assert.throws(()=>rules.rollPool({ability:1}),/Recibo físico inválido/);
delete w.BraseiroDice;
console.log('PASS native bridge routing, signed seed, injected RNG and invalid receipt rejection');

ok(b.initializeCampaign(),'campaign');
ok(b.generateRandomCharacter({name:'Auditoria',motivation:'Proteger o grupo',rng},{createSnapshot:false}),'character');
ok(b.initializeLivingSandbox({startingPoint:'Coruscant — Setor 943',regionLabel:'Coruscant'}),'world');
ok(b.startSandboxSession({}),'sandbox');
const initial=ok(b.readState(),'read'),backup=ok(b.exportCampaignBackup(),'backup');
for(let i=0;i<1000;i++){
 const snap=ok(b.createSnapshot('cycle '+i),'snapshot');ok(b.restoreSnapshot(snap.id),'restore');
 same(ok(b.readState(),'read'),initial,'restore '+i);
}
assert.equal(b.importCampaignBackup('{broken',{createSnapshot:false}).ok,false);
same(ok(b.readState(),'read'),initial,'invalid backup must not mutate save');
console.log('PASS 1000 snapshot restores and malformed backup rejection');
const ids=['under-black-sun','beyond-the-rim','long-arm-of-the-hutt','jewel-of-yavin','mask-of-the-pirate-queen'];
for(const id of ids){
 ok(b.importCampaignBackup(backup.json,{createSnapshot:false}),'reset');
 ok(b.startPublishedAdventureSession(id,{}),'start '+id);
 const status=ok(b.publishedAdventureStatus(id),'status '+id);
 assert.equal(status.active,true);assert.ok(status.node.id);
 const checkpoint=ok(b.exportCampaignBackup(),'checkpoint '+id);
 const before=ok(b.readState(),'state '+id);
 ok(b.importCampaignBackup(checkpoint.json,{createSnapshot:false}),'restore '+id);
 same(ok(b.readState(),'state after reload'),before,'campaign persistence '+id);
 assert.equal(ok(b.publishedAdventureStatus(id),'after restore').node.id,status.node.id);
 console.log('PASS offline opening and save reload '+id+' / '+status.node.id);
}
console.log('LIMIT: openings are not completed campaigns; remote AI, Android audio and physical interaction require separate evidence.');
){
  if(Object.is(x,y))return null;
  if(x===null||y===null||typeof x!=='object'||typeof y!=='object')return {path:at,actual:x,expected:y};
  const kx=Object.keys(x),ky=Object.keys(y);
  if(JSON.stringify(kx)!==JSON.stringify(ky))return {path:at,actualKeys:kx,expectedKeys:ky};
  for(const k of kx){const d=diff(x[k],y[k],at+'.'+k);if(d)return d;}
  return null;
 }
 const d=diff(a,b);
 let i=0;while(i<aa.length&&i<bb.length&&aa[i]===bb[i])i++;
 assert.fail(label+' | '+JSON.stringify(d??{offset:i,actual:aa.slice(Math.max(0,i-80),i+120),expected:bb.slice(Math.max(0,i-80),i+120)}));
};
const rules=w.__testRequire('js/rules/narrativeDice.mjs');
let seed=42;
const rng=()=>((seed=(Math.imul(1664525,seed)+1013904223)>>>0)/4294967296);
const types=['ability','proficiency','difficulty','challenge','boost','setback'];
for(let i=0;i<100000;i++){
 const pool=Object.fromEntries(types.map(k=>[k,Math.floor(rng()*6)])),r=rules.rollPool(pool,rng);
 const raw={success:0,failure:0,advantage:0,threat:0,triumph:0,despair:0};
 for(const f of r.faces){same(f.face,rules.diceFacesForTests[f.type][f.index],'face');for(const [k,n] of Object.entries(f.face))raw[k]+=n}
 assert.equal(r.netSuccess,raw.success+raw.triumph-raw.failure-raw.despair);
 assert.equal(r.netAdvantage,raw.advantage-raw.threat);assert.equal(r.success,r.netSuccess>0);
 assert.equal(r.triumph,raw.triumph);assert.equal(r.despair,raw.despair);
}
console.log('PASS 100000 deterministic narrative rolls');
// Mock native transport, not physics. Real geometry is exercised by the JVM suite.
let nativeCalls=0;
w.BraseiroDice={simulate(raw){
 nativeCalls++;const pool=JSON.parse(raw);
 const faces=types.flatMap(type=>Array.from({length:pool[type]},()=>({type,index:rules.diceFacesForTests[type].length-1})));
 return JSON.stringify({ok:true,seed:'-194012341231',physicsSteps:410,faces});
}};
const nativeRoll=rules.rollPool(Object.fromEntries(types.map(t=>[t,1])));
assert.equal(nativeCalls,1);assert.equal(nativeRoll.physical.seed,'-194012341231');
assert.equal(nativeRoll.faces.length,6);assert.equal(nativeRoll.triumph,1);assert.equal(nativeRoll.despair,1);
rules.rollPool({ability:1},()=>0);assert.equal(nativeCalls,1);
w.BraseiroDice.simulate=()=>JSON.stringify({ok:true,seed:'5',faces:[{type:'challenge',index:0}]});
assert.throws(()=>rules.rollPool({ability:1}),/Recibo físico inválido/);
delete w.BraseiroDice;
console.log('PASS native bridge routing, signed seed, injected RNG and invalid receipt rejection');

ok(b.initializeCampaign(),'campaign');
ok(b.generateRandomCharacter({name:'Auditoria',motivation:'Proteger o grupo',rng},{createSnapshot:false}),'character');
ok(b.initializeLivingSandbox({startingPoint:'Coruscant — Setor 943',regionLabel:'Coruscant'}),'world');
ok(b.startSandboxSession({}),'sandbox');
const initial=ok(b.readState(),'read'),backup=ok(b.exportCampaignBackup(),'backup');
for(let i=0;i<1000;i++){
 const snap=ok(b.createSnapshot('cycle '+i),'snapshot');ok(b.restoreSnapshot(snap.id),'restore');
 same(ok(b.readState(),'read'),initial,'restore '+i);
}
assert.equal(b.importCampaignBackup('{broken',{createSnapshot:false}).ok,false);
same(ok(b.readState(),'read'),initial,'invalid backup must not mutate save');
console.log('PASS 1000 snapshot restores and malformed backup rejection');
const ids=['under-black-sun','beyond-the-rim','long-arm-of-the-hutt','jewel-of-yavin','mask-of-the-pirate-queen'];
for(const id of ids){
 ok(b.importCampaignBackup(backup.json,{createSnapshot:false}),'reset');
 ok(b.startPublishedAdventureSession(id,{}),'start '+id);
 const status=ok(b.publishedAdventureStatus(id),'status '+id);
 assert.equal(status.active,true);assert.ok(status.node.id);
 const checkpoint=ok(b.exportCampaignBackup(),'checkpoint '+id);
 const before=ok(b.readState(),'state '+id);
 ok(b.importCampaignBackup(checkpoint.json,{createSnapshot:false}),'restore '+id);
 same(ok(b.readState(),'state after reload'),before,'campaign persistence '+id);
 assert.equal(ok(b.publishedAdventureStatus(id),'after restore').node.id,status.node.id);
 console.log('PASS offline opening and save reload '+id+' / '+status.node.id);
}
console.log('LIMIT: openings are not completed campaigns; remote AI, Android audio and physical interaction require separate evidence.');
