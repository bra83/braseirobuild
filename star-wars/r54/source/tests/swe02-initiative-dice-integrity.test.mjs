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
