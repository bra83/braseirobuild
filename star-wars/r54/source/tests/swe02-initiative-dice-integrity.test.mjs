import test from 'node:test';
import assert from 'node:assert/strict';
import {rollSWE02VehicleInitiative,validateSWE02VehicleInitiative} from '../app/src/main/assets/vtt/js/adventure/swe02VehicleInitiative.mjs';
const roster={entries:[{id:'pc-one',character:{name:'Piloto',characteristics:{presencia:3,voluntad:2},skills:{frialdad:1,vigilancia:1}}}]};
function fixture(){return {active:true,round:1,publishedVehicleContext:{id:'swe02-thwheek-p239'},swe02Initiative:rollSWE02VehicleInitiative(roster,{rng:()=>.7})}}
test('SWE02 initiative validates actual faces through three JSON reloads',()=>{
  let c=fixture();for(let i=0;i<3;i++){c=JSON.parse(JSON.stringify(c));assert.equal(validateSWE02VehicleInitiative(c,roster),true)}
});
test('SWE02 initiative rejects forged slots, pool, face, symbols and totals',()=>{
  for(const mutate of [
    s=>s.successes+=20,
    s=>s.check.faces[0].index=99,
    s=>s.check.faces[0].face={success:99},
    s=>s.check.raw.success+=1,
    s=>s.check.netAdvantage+=1,
    s=>s.check.pool.boost=1,
    s=>s.check.faces.pop(),
    s=>s.check.success=!s.check.success
  ]){const c=fixture();mutate(c.swe02Initiative.slots.find(s=>s.side==='player'));assert.throws(()=>validateSWE02VehicleInitiative(c,roster),/prova de dados/)}
});
test('SWE02 legacy active encounters without initiative still load',()=>{const c=fixture();delete c.swe02Initiative;assert.equal(validateSWE02VehicleInitiative(c,roster),true)});

test('SWE02 rejects invalid rounds and receipts from future rounds or slots',()=>{
  for(const round of [0,-1,1.5,Infinity]){const c=fixture();c.round=c.swe02Initiative.round=round;c.swe02Initiative.completedRounds=round-1;assert.throws(()=>validateSWE02VehicleInitiative(c,roster),/iniciativa veicular/)}
  for(const [round,slotIndex] of [[2,0],[1,1]]){const c=fixture();c.swe02Initiative.actionReceipts.push({round,slotIndex,actorId:c.swe02Initiative.slots[slotIndex].actorId,kind:'action'});assert.throws(()=>validateSWE02VehicleInitiative(c,roster),/recibo de ação/)}
  const c=fixture();c.swe02Initiative.actionReceipts.push({round:1,slotIndex:0,actorId:c.swe02Initiative.slots[0].actorId,kind:'action'});assert.equal(validateSWE02VehicleInitiative(c,roster),true);
});
test('SWE02 reserves NPC identity against roster collisions',()=>{const bad=structuredClone(roster);bad.entries[0].id='swe02-thwheek';assert.throws(()=>rollSWE02VehicleInitiative(bad),/ficha de PC válida e única/)});

test('SWE02 rejects malformed participant IDs and invalid NPC skill',()=>{
  for(const id of [42,'',' ',' pc-one ']){const bad=structuredClone(roster);bad.entries[0].id=id;assert.throws(()=>rollSWE02VehicleInitiative(bad),/ficha de PC válida/);}
  const c=fixture();c.swe02Initiative.slots.find(s=>s.side==='npc').skill='vigilance';assert.throws(()=>validateSWE02VehicleInitiative(c,roster),/identidade de participante/);
  const bad=fixture();bad.swe02Initiative.slots[0]=null;assert.throws(()=>validateSWE02VehicleInitiative(bad,roster),/iniciativa veicular|slot de iniciativa/);
});
test('SWE02 rejects receipts in reverse chronology, allows several actions in same slot',()=>{
  const c=fixture(),i=c.swe02Initiative;i.index=1;
  const receipt=(slotIndex,kind='action')=>({round:1,slotIndex,actorId:i.slots[slotIndex].actorId,kind});
  i.actionReceipts=[receipt(0),receipt(0,'maneuver'),receipt(1)];assert.equal(validateSWE02VehicleInitiative(c,roster),true);
  i.actionReceipts.reverse();assert.throws(()=>validateSWE02VehicleInitiative(c,roster),/ordem cronológica/);
});
test('SWE02 roster validation rejects NPC identity and duplicate player IDs',()=>{
  const c=fixture();const wrong=structuredClone(roster);wrong.entries[0].id='swe02-thwheek';assert.throws(()=>validateSWE02VehicleInitiative(c,wrong),/roster de PCs/);
  const two=structuredClone(roster);two.entries.push({...structuredClone(two.entries[0]),id:'pc-two'});c.swe02Initiative=rollSWE02VehicleInitiative(two,{rng:()=>.7});two.entries[1].id='pc-one';assert.throws(()=>validateSWE02VehicleInitiative(c,two),/roster de PCs/);
});

test('SWE02 new encounters cannot silently lose mandatory initiative',()=>{
 const c=fixture();c.publishedVehicleContext.initiativeRequired=true;
 assert.equal(validateSWE02VehicleInitiative(c,roster),true);
 delete c.swe02Initiative;
 assert.throws(()=>validateSWE02VehicleInitiative(JSON.parse(JSON.stringify(c)),roster),/obrigatória ausente/);
});
test('SWE02 rejects forged initiative source authority',()=>{
 const c=fixture();c.swe02Initiative.source= {...c.swe02Initiative.source,authority:'FORGED'};
 assert.throws(()=>validateSWE02VehicleInitiative(c,roster),/iniciativa veicular/);
});
