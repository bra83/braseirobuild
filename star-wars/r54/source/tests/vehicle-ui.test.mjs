import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
const html=fs.readFileSync(new URL('../app/src/main/assets/vtt/index.html',import.meta.url),'utf8');
const js=fs.readFileSync(new URL('../app/src/main/assets/vtt/js/ui/app.mjs',import.meta.url),'utf8');

test('interface possui aba Nave em PT-BR com combate, dano e viagem',()=>{
  for(const text of ['data-view="vehicleView"','Nave','Acelerar +1','Manobras evasivas','Atacar nave inimiga','Controle de danos','Calcular rota hiperespacial']) assert.match(html,new RegExp(text.replace(/[+]/g,'\\+'),'i'));
});

test('interface de nave usa o motor persistente e não duplica regra em HTML estático',()=>{
  for(const call of ['game.addVehicle','game.beginVehicleCombat','game.useVehiclePilotManeuver','game.resolveVehicleAttack','game.vehicleDamageControl','game.plotHyperspaceCourse']) assert.match(js,new RegExp(call.replace('.','\\.')));
});

test('aba Nave real renderiza cartão de foto e ações mesmo sem imagem, sem depender de h2/h3',()=>{
  const shell=fs.readFileSync(new URL('../app/src/main/assets/vtt/r46/r46-shell.bundle.js',import.meta.url),'utf8');
  const source=shell.slice(shell.indexOf('function ShipPhotoCard('),shell.indexOf('function ShipScreen('));
  assert.ok(source.length>0);
  assert.match(shell,/!critical && vehicle\?\.active && \(0,jsx_runtime_1\.jsx\)\(ShipPhotoCard,\{vehicle\}\)/);
  const calls=[];
  const jsx=(type,props)=>({type,props});
  const react={useState:v=>[v,()=>{}],useEffect:()=>{}};
  const win={BraseiroShipPhoto:{snapshot:()=>({}),act:a=>{calls.push(a);return {ok:true}}}};
  const component=new Function('react_1','jsx_runtime_1','window','Card','button',source+';return ShipPhotoCard;')(react,{jsx,jsxs:jsx},win,'card',{});
  const tree=component({vehicle:{name:'Krayt Fang'}});
  const nodes=[];
  const walk=n=>{if(!n||typeof n!=='object')return;if(Array.isArray(n)){n.forEach(walk);return;}nodes.push(n);walk(n.props?.children)};
  walk(tree);
  assert.equal(tree.props['data-r54-ship-photo-card'],'1');
  const buttons=nodes.filter(n=>n.type==='button');
  assert.equal(buttons.length,3);
  buttons[0].props.onClick();buttons[1].props.onClick();buttons[2].props.onClick();
  assert.deepEqual(calls,['generate','generate','import']);
  win.BraseiroShipPhoto.snapshot=()=>({src:'test.webp',custom:true,label:'Foto'});
  nodes.length=0;walk(component({vehicle:{name:'Krayt Fang'}}));
  assert.ok(nodes.some(n=>n.type==='img'&&n.props.src==='test.webp'));
  nodes.find(n=>n.type==='button'&&n.props.children==='Restaurar imagem do modelo').props.onClick();
  assert.equal(calls.at(-1),'restore');
});


test('fichas isolam retratos por campanha e personagem ativo',()=>{
 const shell=fs.readFileSync(new URL('../app/src/main/assets/vtt/r46/r46-shell.bundle.js',import.meta.url),'utf8');
 const runtime=fs.readFileSync(new URL('../app/src/main/assets/vtt/r46/final-runtime.js',import.meta.url),'utf8');
 const src=runtime.slice(runtime.indexOf('function r54CharacterPhotoContext('),runtime.indexOf('function r54CharacterPortraitSrc('));
 let active='bix';const calls=[];const entries=[{id:'bix',character:{name:'Bix'}},{id:'dante',character:{name:'Dante Rook'}},{id:'rhonak',character:{name:'Rhonak'}}];
 const win={dispatchEvent(){},BraseiroNpcTokens:{getCharacterImageStatus:(c,id)=>JSON.stringify({ok:true,hasToken:true,url:id+'.png'}),getTokenStatus:()=>JSON.stringify({ok:true,hasToken:true,url:'old.png'}),openGeminiCharacterPrompt:(c,id,p)=>{calls.push([c,id,p]);return JSON.stringify({ok:true})},pickCharacterImage:(c,id)=>{calls.push([c,id]);return JSON.stringify({ok:true})}}};
 const api=new Function('window','currentState','safeParse','localStorage','Event',src+';return window.BraseiroCharacterPhoto;')(win,()=>({campaignId:'camp',player:{roster:{activeCharacterId:active,entries}}}),(v,d)=>{try{return JSON.parse(v)}catch{return d}}, {getItem:()=>null},class {});
 for(const e of entries){active=e.id;assert.equal(api.snapshot('camp',e.id).src,e.id+'.png');assert.equal(api.act('camp',e.id,'generate').ok,true);assert.equal(calls.at(-1)[1],e.id);assert.ok(calls.at(-1)[2].includes(e.character.name));assert.equal(api.act('camp',e.id,'import').ok,true);assert.equal(calls.at(-1)[1],e.id)}
 assert.equal(api.act('camp','bix','generate').ok,false);assert.equal(api.act('other','rhonak','import').ok,false);assert.ok(shell.includes('CharacterPhotoCard,{entry:selected,campaignId:model.campaignId'));
});
