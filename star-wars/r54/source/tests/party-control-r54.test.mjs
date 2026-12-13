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
const code=bundle.slice(start,end)+'\n;globalThis.api={savePartyControl,requestPartyOpinions,partySceneKey};';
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
  let payload=null;
  const window={BraseiroGameBridge:{_controllerForExistingCampaign:()=>({ok:true,data:new GameController(repo)})}};
  const sandbox={window,structuredClone,URL,AbortController,setTimeout,clearTimeout,fetch:async(_url,init)=>{
    payload=JSON.parse(init.body);
    return {ok:true,json:async()=>({proposal:{suggestedActions:response,worldOperations:[{type:'ignored'}]}})};
  }};
  vm.runInNewContext(code,sandbox);
  return {api:sandbox.api,repo,storage,first,second,setResponse:v=>{response=v},getPayload:()=>payload};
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
