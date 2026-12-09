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
// Keep exact serialized equality and report first differing field.
const same=(a,b,label)=>{
 const aa=JSON.stringify(a),bb=JSON.stringify(b);
 if(aa===bb)return;
 function diff(x,y,at='root'){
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
// B14: an exact retry is idempotent, but changing a rule-bearing option
// with the same action ID must be rejected without changing the campaign.
ok(b.startPublishedAdventureSession('under-black-sun',{}),'receipt test start');
const receiptCheck=options=>b.resolvePublishedAdventureCheck(0,{
 adventureId:'under-black-sun',actionId:'b14-check-1',rng:()=>0.99,...options
});
ok(receiptCheck({}),'first receipt');
const receiptState=ok(b.readState(),'receipt state');
const retry=ok(receiptCheck({repairReductionMinutes:null,aidingLowhhrick:false,knowledgeSkillKey:null}),'default retry');
assert.equal(retry.duplicate,true);
for(const options of [{repairReductionMinutes:10},{aidingLowhhrick:true},{knowledgeSkillKey:'conhecimento_submundo'}]){
 const rejected=receiptCheck(options);
 assert.equal(rejected.ok,false);
 assert.match(rejected.message,/reutilizado com comando diferente/);
 same(ok(b.readState(),'receipt rejection state'),receiptState,'changed receipt option');
}
console.log('PASS B14 exact retry and three altered command options rejected');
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
// Legacy Mask checkpoints must migrate consistently even when the wall clock changes.
const legacyMask=JSON.parse(ok(b.exportCampaignBackup(),'legacy mask export').json);
const factionIds=['mpq.fac.veiled_sorority','mpq.fac.zann_consortium'];
for(const id of factionIds){
 assert.ok(legacyMask.world.factions[id].updatedAt,'new faction timestamp '+id);
 delete legacyMask.world.factions[id].updatedAt;
}
const legacyRaw=JSON.stringify(legacyMask);
const legacyExpected=legacyMask.world.publishedAdventure.startedAt;
ok(b.importCampaignBackup(legacyRaw,{createSnapshot:false}),'legacy mask import');
const legacyBefore=ok(b.readState(),'legacy mask state');
for(const id of factionIds)assert.equal(legacyBefore.world.factions[id].updatedAt,legacyExpected);
ok(b.importCampaignBackup(legacyRaw,{createSnapshot:false}),'legacy mask reimport');
same(ok(b.readState(),'legacy mask reloaded'),legacyBefore,'legacy mask deterministic migration');
console.log('PASS legacy Mask faction timestamps and repeated backup migration');
// Pirate Queen must expose executable rule checks, not just prose.
const maskModule=w.__testRequire('js/adventure/maskOfThePirateQueen.mjs');
const skillKeys=w.__testRequire('js/rules/character.mjs').SKILLS;
let maskChecks=0;
for(const nodeId of Object.keys(maskModule.MASK_OF_THE_PIRATE_QUEEN.nodes)){
 const checks=maskModule.currentMaskOfThePirateQueenChecks({publishedAdventure:{id:'mask-of-the-pirate-queen',status:'ACTIVE',currentNodeId:nodeId}});
 for(const c of checks){assert.ok(skillKeys[c.skillKey],nodeId+' unmapped '+c.skill);assert.ok([2,3].includes(c.pool.difficulty));maskChecks++;}
}
assert.equal(maskChecks,27);
ok(b.importCampaignBackup(backup.json,{createSnapshot:false}),'mask check reset');
ok(b.startPublishedAdventureSession('mask-of-the-pirate-queen',{}),'mask check start');
const maskCheck=ok(b.resolvePublishedAdventureCheck(0,{adventureId:'mask-of-the-pirate-queen',rng:()=>0.3}),'mask executable check');
assert.ok(maskCheck.check.faces.length>0);
console.log('PASS 27 Pirate Queen checks mapped and opening check executed');

// A failed final encounter may be retried without granting a victory or payment.
for(const failure of ['players_retreat','ended']){
 for(const ending of ['join-sorority','side-porel','side-venlana','reject-both']){
  let world=maskModule.startMaskOfThePirateQueen({}).world;
  let steps=0;
  while(world.publishedAdventure.currentNodeId!=='flagship-showdown'){
   assert.ok(steps++<40,'Mask route loop');
   const node=maskModule.maskOfThePirateQueenStatus(world).node;
   world=maskModule.advanceMaskOfThePirateQueen(world,node.choices[0].id).world;
  }
  const encounterId='pirate-queen-duel';
  world=maskModule.markMaskOfThePirateQueenEncounterActive(world,encounterId);
  world=maskModule.recordMaskOfThePirateQueenEncounterOutcome(world,{encounterId,outcome:failure}).world;
  world=JSON.parse(JSON.stringify(world));
  assert.equal(maskModule.currentMaskOfThePirateQueenEncounter(world).available,true);
  assert.deepEqual(maskModule.maskOfThePirateQueenStatus(world).node.choices,[]);
  assert.throws(()=>maskModule.advanceMaskOfThePirateQueen(world,'capture-noira'),/Escolha inválida/);
  assert.throws(()=>maskModule.markMaskOfThePirateQueenRewardsApplied(world,{credits:100}),/conclusão/);
  world=maskModule.markMaskOfThePirateQueenEncounterActive(world,encounterId);
  world=maskModule.recordMaskOfThePirateQueenEncounterOutcome(world,{encounterId,outcome:ending==='join-sorority'?'negotiated':'adversaries_defeated'}).world;
  assert.equal(world.publishedAdventure.encounterHistory.length,2);
  assert.equal(maskModule.currentMaskOfThePirateQueenEncounter(world).available,false);
  if(ending!=='join-sorority') world=maskModule.advanceMaskOfThePirateQueen(world,'capture-noira').world;
  world=maskModule.advanceMaskOfThePirateQueen(world,ending).world;
  assert.equal(world.publishedAdventure.status,'COMPLETED');
  assert.equal(world.publishedAdventure.rewardsApplied,false);
  world=maskModule.markMaskOfThePirateQueenRewardsApplied(world,{credits:0});
  assert.throws(()=>maskModule.markMaskOfThePirateQueenRewardsApplied(world,{credits:100}),/já aplicada/);
 }
}
console.log('PASS eight Mask retreat/retry/ending paths and duplicate reward rejection');

console.log('LIMIT: openings are not completed campaigns; remote AI, Android audio and physical interaction require separate evidence.');
