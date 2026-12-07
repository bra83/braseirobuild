import test from 'node:test';
import assert from 'node:assert/strict';
import {nynNegotiate,nynRewardOptions,distributeNynReward,validateSWE02Social} from '../app/src/main/assets/vtt/js/adventure/swe02SocialP241.mjs';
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
