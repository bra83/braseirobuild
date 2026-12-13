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

import { createCampaign } from '../app/src/main/assets/vtt/js/core/state.mjs';
import { LocalStorageRepository } from '../app/src/main/assets/vtt/js/core/storage.mjs';
import { GameController } from '../app/src/main/assets/vtt/js/core/controller.mjs';
import { createEoteCoreCharacter, EOTE_CAREERS } from '../app/src/main/assets/vtt/js/rules/eoteCharacterCreation.mjs';
function partyCharacter(name){
  const career=EOTE_CAREERS.smuggler;
  return createEoteCoreCharacter({name,speciesKey:'human',careerKey:'smuggler',specializationKey:'pilot',
    careerFreeSkills:career.skills.slice(0,4),specializationFreeSkills:career.specializations.pilot.skills.slice(0,2),
    speciesChoiceSkills:['atletismo','carisma'],motivation:'Proteger o grupo',obligationType:'Dívida',partySize:1});
}
test('controlador prepara iniciativa de três fichas reais, respeita modos e surpresa sem alterar campanha',()=>{
  const map=new Map(),repo=new LocalStorageRepository({getItem:k=>map.get(k)??null,setItem:(k,v)=>map.set(k,v),removeItem:k=>map.delete(k)});
  const state=createCampaign('Grupo');state.player.character=partyCharacter('Dante');repo.save(state);
  const game=new GameController(repo);
  const a=game.registerPartyCharacter({character:partyCharacter('Rin')});
  const b=game.registerPartyCharacter({character:partyCharacter('Tess')});
  const roster=structuredClone(game.state.player.roster);
  roster.entries.find(e=>e.id===a.id).controlMode='autonomous';
  roster.entries.find(e=>e.id===b.id).controlMode='audit';
  game.commit('PLAYER_ROSTER_UPDATED',{roster});
  const actorIds=[roster.activeCharacterId,a.id,b.id],snapshot=structuredClone(game.state),saved=map.get(repo.key);
  const result=game.preparePartyInitiative({actorIds,unawareActorIds:[b.id],rng:()=>0});
  assert.deepEqual(result.playerActorIds,actorIds);
  assert.deepEqual(result.rolls.map(x=>x.mode),['player','autonomous','audit']);
  assert.deepEqual(result.rolls.map(x=>x.skillKey),['frialdad','frialdad','alerta']);
  assert.deepEqual(result.entries.map(x=>x.label),['Dante','Rin','Tess']);
  assert.equal(result.slots.length,3);
  assert.throws(()=>game.preparePartyInitiative({actorIds:[a.id,b.id]}),/Inclua/);
  assert.throws(()=>game.preparePartyInitiative({actorIds,unawareActorIds:['missing']}),/pertencer/);
  assert.throws(()=>game.preparePartyInitiative({actorIds:[actorIds[0],'missing']}),/não encontrada/);
  assert.deepEqual(game.state,snapshot);assert.equal(map.get(repo.key),saved);
});

test('combate legado protege a ficha ativa e impede adicionar outro PJ durante o combate',()=>{
  const map=new Map(),repo=new LocalStorageRepository({getItem:k=>map.get(k)??null,setItem:(k,v)=>map.set(k,v),removeItem:k=>map.delete(k)});
  const state=createCampaign('Grupo');state.player.character=partyCharacter('Dante');repo.save(state);
  const game=new GameController(repo),other=game.registerPartyCharacter({character:partyCharacter('Rin')});
  game.beginCombat();
  const snapshot=structuredClone(game.state),saved=map.get(repo.key);
  assert.throws(()=>game.selectPartyCharacter(other.id),/Encerre o combate/);
  assert.throws(()=>game.registerPartyCharacter({character:partyCharacter('Tess')}),/Encerre o combate/);
  assert.deepEqual(game.state,snapshot);
  assert.equal(map.get(repo.key),saved);
  assert.equal(game.state.player.character.name,'Dante');
});
