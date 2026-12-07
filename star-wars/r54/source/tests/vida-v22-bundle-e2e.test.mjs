import test from 'node:test';import assert from 'node:assert/strict';import fs from 'node:fs';
const asset=name=>fs.readFileSync(new URL('../app/src/main/assets/vtt/'+name,import.meta.url),'utf8');
test('Bundle real: duas aventuras, NPC persistente morto, três restaurações e perfil AoR',()=>{
 const storage=new Map(),localStorage={getItem:k=>storage.get(k)??null,setItem:(k,v)=>storage.set(k,String(v)),removeItem:k=>storage.delete(k)},fake={localStorage,console,dispatchEvent:()=>true};
 const execute=src=>new Function('window','globalThis','structuredClone','console',src)(fake,fake,structuredClone,console);
 execute(asset('vida-v22-star-wars-aor.js'));execute(asset('vida-v22-star-wars-eote.js'));execute(asset('js/core/uiBridge.bundle.js'));
 assert.equal(fake.__BRASEIRO_ENGINE_BUNDLE__.ok,true);const b=fake.BraseiroGameBridge;const ok=res=>{assert.equal(res.ok,true,res.message);return res.data};
 ok(b.initializeCampaign());ok(b.setCampaignMode('MIXED'));ok(b.generateRandomCharacter({name:'Teste',motivation:'Explorar a galáxia'},{createSnapshot:false}));ok(b.configureVidaV22({enabled:true,origin:'AOR'}));assert.equal(ok(b.vidaV22Status()).profile,'star-wars-aor');
 const pkg={schema:'braseiro.adventure/v1',id:'first',system:'star-wars-aor',worldId:'w1',title:'Primeira',start:{locationId:'l1'},story:{premise:'Teste',background:'Reservado'},locations:[{id:'l1',name:'Local',persistentId:'sharedloc'}],npcs:[{id:'n1',name:'Fulano',locationId:'l1',persistentId:'sharednpc'},{id:'n2',name:'Fulano',locationId:'l1'}],secrets:[{id:'s1',visibility:'gm_only',truth:'SEGREDO_UNICO'}]};
 ok(b.previewImportedAdventure(JSON.stringify(pkg)));assert.equal(ok(b.importedAdventureStatus()),null);ok(b.importAdventureJson(JSON.stringify(pkg)));ok(b.startImportedAdventure());let s=ok(b.readState()),npc=Object.values(s.world.npcs).find(x=>x.id.includes('sharednpc'));assert.ok(npc);assert.ok(!JSON.stringify(ok(b.importedAdventureStatus())).includes('SEGREDO_UNICO'));
 npc.status='dead';b.repository.save(s);ok(b.archiveImportedAdventure());const next={...pkg,id:'second',title:'Segunda',locations:[{id:'l2',name:'Local alterado',persistentId:'sharedloc'}],start:{locationId:'l2'},npcs:[{id:'n3',name:'Fulano reaparecido',locationId:'l2',persistentId:'sharednpc'}]};
 ok(b.importAdventureJson(JSON.stringify(next)));ok(b.startImportedAdventure());s=ok(b.readState());assert.equal(s.world.npcs[npc.id].status,'dead');assert.equal(s.world.npcs[npc.id].name,'Fulano');assert.equal(s.importedAdventure.archived[0].id,'first');const backup=ok(b.exportCampaignBackup());
 for(let i=0;i<3;i++){ok(b.importCampaignBackup(backup.json,{createSnapshot:false}));assert.equal(ok(b.readState()).world.npcs[npc.id].status,'dead');assert.equal(ok(b.vidaV22Status()).enabled,true)}
});
