import test from 'node:test';
import assert from 'node:assert/strict';
import { createCombatState,startCombat,spendAction } from '../app/src/main/assets/vtt/js/rules/combat.mjs';
import { setupEncounter,currentSlot,availableActorsForCurrentSlot,assignCurrentSlot,completeCurrentSlot,skipCurrentSlot } from '../app/src/main/assets/vtt/js/rules/encounter.mjs';
import { createAdversary } from '../app/src/main/assets/vtt/js/rules/adversaries.mjs';
const ids=['pc:one','pc:two','pc:three'];
function fixture(){
  const npc=createAdversary('imperial_soldier',{count:1,range:'Médio'});
  const entries=[...ids.map((id,i)=>({id,side:'player',successes:6-i,advantages:0,triumphs:0})),{id:npc.id,side:'npc',successes:1,advantages:0,triumphs:0}];
  return {entries,adversaries:[npc],playerActorId:ids[0],playerActorIds:ids};
}
test('três PJs usam três posições flexíveis, cada um apenas uma vez por assalto',()=>{
  const f=fixture();let c=setupEncounter(startCombat(createCombatState()),f);
  for(const id of [ids[2],ids[0],ids[1]]){
    assert.equal(currentSlot(c).side,'player');
    assert.ok(availableActorsForCurrentSlot(c).includes(id));
    c=assignCurrentSlot(c,id);
    assert.equal(c.playerTurn.actionUsed,false);
    assert.throws(()=>assignCurrentSlot(c,id),/já foi atribuída/);
    c=spendAction(c,'Ação do PJ');c=completeCurrentSlot(c,id);
    assert.ok(!c.encounter.actedActorIds.filter(x=>x===id).slice(1).length);
  }
  assert.equal(currentSlot(c).side,'npc');
  const npc=f.adversaries[0].id;
  c=assignCurrentSlot(c,npc);c=completeCurrentSlot(c,npc);
  assert.equal(c.round,2);assert.deepEqual(availableActorsForCurrentSlot(c),ids);
});
test('iniciativa de grupo rejeita IDs duplicados, slot inexistente e conclusão sem atribuição',()=>{
  const f=fixture(),c=startCombat(createCombatState());
  assert.throws(()=>setupEncounter(c,{...f,playerActorIds:[ids[0],ids[0],ids[2]]}),/inválidos/);
  assert.throws(()=>setupEncounter(c,{...f,playerActorIds:ids.slice(0,2)}),/não corresponde/);
  const started=setupEncounter(c,f);
  assert.throws(()=>completeCurrentSlot(started,ids[0]),/precisa ser atribuída/);
  const assigned=assignCurrentSlot(started,ids[0]);
  assert.throws(()=>completeCurrentSlot(assigned,ids[1]),/precisa ser atribuída/);
});
test('iniciativa legada permanece compatível com um PJ',()=>{
  const f=fixture();
  const entries=[{...f.entries[0],id:'player'},f.entries.at(-1)];
  let c=setupEncounter(startCombat(createCombatState()),{entries,adversaries:f.adversaries});
  assert.deepEqual(availableActorsForCurrentSlot(c),['player']);
  c=assignCurrentSlot(c,'player');c=completeCurrentSlot(c,'player');
  assert.equal(currentSlot(c).side,'npc');
});

test('posições de grupo não podem ser consumidas por ator nulo ou descartadas depois de atribuídas',()=>{
  const f=fixture(),c=setupEncounter(startCombat(createCombatState()),f);
  assert.throws(()=>completeCurrentSlot(c,null),/precisa ser atribuída/);
  assert.throws(()=>completeCurrentSlot(c,undefined),/precisa ser atribuída/);
  const assigned=assignCurrentSlot(c,ids[0]),snapshot=structuredClone(assigned);
  assert.throws(()=>skipCurrentSlot(assigned),/já atribuída/);
  assert.deepEqual(assigned,snapshot);
  const done=completeCurrentSlot(assigned,ids[0]);
  assert.equal(done.encounter.cursor,1);
  assert.deepEqual(done.encounter.actedActorIds,[ids[0]]);
});
