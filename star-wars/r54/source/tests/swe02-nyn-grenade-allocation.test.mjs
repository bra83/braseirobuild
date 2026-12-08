import test from 'node:test';
import assert from 'node:assert/strict';
import {nynNegotiate,nynRewardOptions,distributeNynReward,declineNynRewards,bribeNewMeenThug,validateSWE02Social} from '../app/src/main/assets/vtt/js/adventure/swe02SocialP241.mjs';
const pc=id=>({id,name:id,characteristics:{presencia:3},skills:{carisma:1},armor:[],weapons:[]});
function fixture(){
 const pcs=['one','two','three','four'].map(pc);
 const roster={entries:pcs.map(character=>({id:character.id,character}))};
 const world={publishedAdventure:{id:'long-arm-of-the-hutt',status:'ACTIVE',currentNodeId:'nabat-contact',flags:{}}};
 const faces=[.95,.15,.98,0,0];let i=0;
 const result=nynNegotiate(world,pcs[0],{rng:()=>faces[i++]});
 assert.deepEqual(result.receipt.grants,{grenadeClaim:true,armor:true,rifleClaim:true,defective:false});
 return {world:result.world,roster,pcs};
}
test('SWE02 p.14: all four PCs may independently choose the same grenade type',()=>{
 let {world,roster,pcs}=fixture();
 for(const character of pcs){
  const options=nynRewardOptions(world,roster).items;
  assert.equal(options.filter(x=>x.characterId===character.id&&['frag_grenade','stun_grenade'].includes(x.itemId)).length,2);
  const result=distributeNynReward(world,character,{characterId:character.id,itemId:'frag_grenade'});
  world=JSON.parse(JSON.stringify(result.world));
  assert.equal(result.character.weapons.filter(x=>x.ownedAssetId==='swe02-nyn:frag_grenade:'+character.id).length,1);
  assert.equal(validateSWE02Social(world.publishedAdventure),true);
  assert.throws(()=>distributeNynReward(world,result.character,{characterId:character.id,itemId:'stun_grenade'}),/já distribuído/);
 }
 assert.equal(nynRewardOptions(world,roster).items.filter(x=>['frag_grenade','stun_grenade'].includes(x.itemId)).length,0);
});
test('SWE02 p.14: mixed grenade choices survive save reload while armor and rifle remain unique',()=>{
 let {world,roster,pcs}=fixture();
 for(const [i,character] of pcs.entries()){
  world=distributeNynReward(world,character,{characterId:character.id,itemId:i%2?'stun_grenade':'frag_grenade'}).world;
 }
 for(const itemId of ['padded_armor','blaster_rifle']){
  world=distributeNynReward(world,pcs[0],{characterId:pcs[0].id,itemId}).world;
  assert.throws(()=>distributeNynReward(world,pcs[1],{characterId:pcs[1].id,itemId}),/já distribuído/);
 }
 for(let i=0;i<3;i++){world=JSON.parse(JSON.stringify(world));assert.equal(validateSWE02Social(world.publishedAdventure),true);}
 assert.equal(nynRewardOptions(world,roster).items.length,0);
});

test('SWE02: declining rewards closes negotiation before and after reload',()=>{
 const character=pc('one');
 const world={publishedAdventure:{id:'long-arm-of-the-hutt',status:'ACTIVE',currentNodeId:'nabat-contact',flags:{}}};
 const declined=declineNynRewards(world).world;
 for(const state of [declined,JSON.parse(JSON.stringify(declined))]){
  assert.equal(validateSWE02Social(state.publishedAdventure),true);
  assert.throws(()=>nynNegotiate(state,character,{rng:()=>{throw Error('RNG must not be called');}}),/já foi concluída/);
  assert.throws(()=>declineNynRewards(state),/já foi concluída/);
  assert.equal(nynRewardOptions(state,{entries:[{id:character.id,character}]}).items.length,0);
 }
});
test('SWE02: reward receipt must retain its canonical owned asset identity',()=>{
 const {world,pcs}=fixture();
 const result=distributeNynReward(world,pcs[0],{characterId:pcs[0].id,itemId:'frag_grenade'});
 const p=result.world.publishedAdventure;
 assert.equal(validateSWE02Social(p),true);
 const corrupted=JSON.parse(JSON.stringify(p));
 corrupted.socialReceipts.find(r=>r.type==='NYN_GEAR_DISTRIBUTION').ownedAssetId='unrelated-asset';
 assert.throws(()=>validateSWE02Social(corrupted),/distribuição de equipamento inválida/);
});

test('SWE02: social reward receipt cannot precede its negotiation or lose the negotiator identity',()=>{
 const {world,pcs}=fixture();
 const p=distributeNynReward(world,pcs[0],{characterId:pcs[0].id,itemId:'frag_grenade'}).world.publishedAdventure;
 const reordered=structuredClone(p);reordered.socialReceipts.reverse();
 assert.throws(()=>validateSWE02Social(reordered),/distribuição de equipamento inválida/);
 for(const key of ['', ' ', null]){
  const corrupted=structuredClone(p);corrupted.socialReceipts.find(r=>r.type==='NYN_NEGOTIATION').characterKey=key;
  assert.throws(()=>validateSWE02Social(corrupted),/negociação de Nyn inválida/);
 }
 assert.equal(validateSWE02Social(p),true);
});
test('SWE02: New Meen bribe requires an identifiable actor before dice or debit',()=>{
 const world={publishedAdventure:{id:'long-arm-of-the-hutt',status:'ACTIVE',currentNodeId:'drombb-cantina',flags:{confirmedPartySize:4}}};
 const character={id:'',name:'',credits:500,characteristics:{presencia:3},skills:{negociacion:1}};
 const before=structuredClone(world);
 assert.throws(()=>bribeNewMeenThug(world,character,{rng:()=>{throw Error('RNG must not be called');}}),/personagem sem identidade/);
 assert.equal(character.credits,500);assert.deepEqual(world,before);
 const result=bribeNewMeenThug(world,{...character,id:'pc1'},{rng:()=>0});
 assert.equal(validateSWE02Social(result.world.publishedAdventure),true);
 const corrupted=structuredClone(result.world.publishedAdventure);
 corrupted.socialReceipts[0].characterKey=' ';
 assert.throws(()=>validateSWE02Social(corrupted),/suborno adulterado/);
});
