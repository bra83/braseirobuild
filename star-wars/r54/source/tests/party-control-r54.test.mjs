import test from 'node:test';
import assert from 'node:assert/strict';
import vm from 'node:vm';
import { readFileSync } from 'node:fs';
import { createCampaign } from '../app/src/main/assets/vtt/js/core/state.mjs';
import { LocalStorageRepository } from '../app/src/main/assets/vtt/js/core/storage.mjs';
import { GameController } from '../app/src/main/assets/vtt/js/core/controller.mjs';
import { createEoteCoreCharacter, EOTE_CAREERS } from '../app/src/main/assets/vtt/js/rules/eoteCharacterCreation.mjs';

const bundle=readFileSync(new URL('../app/src/main/assets/vtt/r46/r46-shell.bundle.js',import.meta.url),'utf8');
const start=bundle.indexOf('const PARTY_CONTROL_LABELS='),end=bundle.indexOf('function SceneScreen(props)',start);
assert.ok(start>=0&&end>start);
const code=bundle.slice(start,end)+'\n;globalThis.api={savePartyControl,requestPartyOpinions,partySceneKey,executePartyAction,planPartyAction,partyActionBlockReason};';
function character(name){
  const career=EOTE_CAREERS.smuggler;
  return createEoteCoreCharacter({name,speciesKey:'human',careerKey:'smuggler',specializationKey:'pilot',
    careerFreeSkills:career.skills.slice(0,4),specializationFreeSkills:career.specializations.pilot.skills.slice(0,2),
    speciesChoiceSkills:['atletismo','carisma'],motivation:'Proteger o grupo',obligationType:'Dívida',partySize:1});
}
function fixture(){
  const map=new Map(),storage={getItem:k=>map.get(k)??null,setItem:(k,v)=>map.set(k,v),removeItem:k=>map.delete(k)};
  const repo=new LocalStorageRepository(storage);
  const state=createCampaign('Grupo');state.player.character=character('Dante');
  state.settings.masterProvider='http';state.settings.masterEndpoint='https://example.invalid/master';repo.save(state);
  const game=new GameController(repo);
  const first=game.registerPartyCharacter({character:character('Rin')});
  const second=game.registerPartyCharacter({character:character('Tess')});
  let response=['P1: Vamos examinar a nave.','P2: Precisamos falar com o piloto.'];
  let payload=null;let suggestedCheck=null;
  const window={dispatchEvent(){},BraseiroGameBridge:{_controllerForExistingCampaign:()=>({ok:true,data:new GameController(repo)})}};
  const sandbox={window,Event:class{constructor(type){this.type=type;}},structuredClone,URL,AbortController,setTimeout,clearTimeout,fetch:async(_url,init)=>{
    payload=JSON.parse(init.body);
    return {ok:true,json:async()=>({proposal:{suggestedActions:response,suggestedCheck,worldOperations:[{type:'ignored'}]}})};
  }};
  vm.runInNewContext(code,sandbox);
  return {api:sandbox.api,repo,storage,first,second,setResponse:v=>{response=v},getPayload:()=>payload,setCheck:v=>{suggestedCheck=v}};
}
test('modos por ficha persistem sem trocar a ficha ativa e rejeitam valores inválidos',()=>{
  const f=fixture(),a=f.api;
  a.savePartyControl(f.first.id,'autonomous');a.savePartyControl(f.second.id,'audit');
  const state=f.repo.load();
  assert.equal(state.player.character.name,'Dante');
  assert.equal(state.player.roster.entries.find(e=>e.id===f.first.id).controlMode,'autonomous');
  assert.equal(state.player.roster.entries.find(e=>e.id===f.second.id).controlMode,'audit');
  assert.equal(state.player.roster.entries.length,3);
  const before=f.storage.getItem(f.repo.key);
  assert.throws(()=>a.savePartyControl(f.first.id,'invalid'),/Modo inválido/);
  assert.throws(()=>a.savePartyControl('missing','player'),/Personagem não encontrado/);
  assert.equal(f.storage.getItem(f.repo.key),before);
});
test('consulta individual usa fichas completas e não aplica operações devolvidas pelo provedor',async()=>{
  const f=fixture();
  f.api.savePartyControl(f.first.id,'autonomous');f.api.savePartyControl(f.second.id,'audit');
  const before=f.storage.getItem(f.repo.key),result=await f.api.requestPartyOpinions();
  assert.equal(result.opinions.length,2);
  assert.equal(result.opinions[0].name,'Rin');assert.equal(result.opinions[1].mode,'audit');
  assert.equal(f.getPayload().context.partyConsultation[0].sheet.name,'Rin');
  assert.equal(f.storage.getItem(f.repo.key),before);
  f.setResponse(['P1: primeira','P1: repetida']);
  await assert.rejects(f.api.requestPartyOpinions(),/duplicada/);
  assert.equal(f.storage.getItem(f.repo.key),before);
});

test('autonomia resolve perícia real e restaura a ficha ativa; rejeita replay',async()=>{
  const f=fixture(),a=f.api;
  a.savePartyControl(f.first.id,'autonomous');
  f.setResponse(['Examino a nave']);f.setCheck({skillKey:'mecanica',difficulty:2});
  const plan=await a.planPartyAction(f.first.id);
  const receipt=a.executePartyAction(plan);
  assert.equal(receipt.name,'Rin');assert.equal(typeof receipt.check.success,'boolean');
  const saved=f.repo.load();
  assert.equal(saved.player.character.name,'Dante');assert.equal(saved.player.roster.entries.length,3);
  assert.equal(saved.player.roster.entries.find(e=>e.id===f.first.id).lastPartyAction.skillKey,'mecanica');
  const before=f.storage.getItem(f.repo.key);
  assert.throws(()=>a.executePartyAction(plan),/cena mudou/);
  assert.equal(f.storage.getItem(f.repo.key),before);
});
test('auditoria bloqueia ação não aprovada e permite edição antes de rolar',async()=>{
  const f=fixture(),a=f.api;
  a.savePartyControl(f.second.id,'audit');
  f.setResponse(['Converso com o piloto']);f.setCheck({skillKey:'carisma',difficulty:2});
  const plan=await a.planPartyAction(f.second.id),before=f.storage.getItem(f.repo.key);
  assert.throws(()=>a.executePartyAction(plan),/Aprovação explícita/);
  assert.throws(()=>a.executePartyAction({...plan,difficulty:9},{approved:true}),/Dificuldade inválida/);
  assert.equal(f.storage.getItem(f.repo.key),before);
  const receipt=a.executePartyAction({...plan,text:'Peço informações ao piloto',difficulty:3},{approved:true});
  assert.equal(receipt.approved,true);assert.equal(receipt.difficulty,3);assert.equal(receipt.text,'Peço informações ao piloto');
  assert.equal(f.repo.load().player.character.name,'Dante');
});

test('propostas são invalidadas pela troca de ficha ativa e mudança do contexto mesmo sem novo relógio',()=>{
  const f=fixture(),a=f.api,state=f.repo.load(),key=a.partySceneKey(state);
  const changed=structuredClone(state);
  changed.player.roster.activeCharacterId=f.first.id;
  assert.notEqual(a.partySceneKey(changed),key);
  const combat=structuredClone(state);combat.combat.active=true;
  assert.notEqual(a.partySceneKey(combat),key);
  assert.match(a.partyActionBlockReason(combat),/combate/);
  const adventure=structuredClone(state);
  adventure.world={...adventure.world,publishedAdventure:{status:'ACTIVE'}};
  assert.notEqual(a.partySceneKey(adventure),key);
  assert.match(a.partyActionBlockReason(adventure),/canônicas/);
  const imported=structuredClone(state);imported.importedAdventure={active:true};
  assert.notEqual(a.partySceneKey(imported),key);
  assert.match(a.partyActionBlockReason(imported),/canônicas/);
  const pending=structuredClone(state);pending.master={...pending.master,pendingEncounter:{}};
  assert.match(a.partyActionBlockReason(pending),/pendente/);
  assert.equal(a.partyActionBlockReason(state),null);
});
test('intenção estruturada inválida é recusada sem alterar o estado da campanha',async()=>{
  const f=fixture(),a=f.api;
  a.savePartyControl(f.first.id,'autonomous');
  f.setResponse([{text:'Examino a nave'}]);f.setCheck({skillKey:'mecanica',difficulty:2});
  const before=f.storage.getItem(f.repo.key);
  await assert.rejects(a.planPartyAction(f.first.id),/Intenção inválida/);
  assert.equal(f.storage.getItem(f.repo.key),before);
});
