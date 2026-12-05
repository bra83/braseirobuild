'use strict';
const C=Cypher,N=Numenera,KEY='braseiro.cypher.save.v1',app=document.querySelector('#app'),tabs=document.querySelector('#tabs');
const labels={potencia:'Potência',velocidade:'Velocidade',intelecto:'Intelecto'};
const modes={jogador:'Eu controlo',mestre:'Mestre controla',curadoria:'Mestre propõe, eu decido'};
const uid=()=>crypto.randomUUID?.()||Date.now().toString(36)+Math.random().toString(36).slice(2);
const esc=value=>String(value??'').replace(/[<>&"']/g,c=>({'<':'&lt;','>':'&gt;','&':'&amp;','"':'&quot;',"'":'&#39;'}[c]));
const clone=value=>JSON.parse(JSON.stringify(value));
const status=msg=>{document.querySelector('#message').textContent=msg;window.AndroidTable?.status?.(String(msg))};
const btn=(id,label,off=false,cls='')=>'<button data-act="'+id+'" class="'+cls+'" '+(off?'disabled':'')+'>'+esc(label)+'</button>';
const option=(v,label,current)=>'<option value="'+esc(v)+'" '+(v===current?'selected':'')+'>'+esc(label)+'</option>';
const field=(id,label,body)=>'<label>'+label+'<select id="'+id+'">'+body+'</select></label>';
// A RC13/14 aceita apenas saves, slots e o prefixo atlas no AndroidStore.
// Namespace reservado sem barra: imageKey() sempre contém campanha/atlas.
const nativeParityKeys=Object.freeze({
 'braseiro.numenera.tts.v1':'braseiro.atlas.image.v1.__numenera_parity_tts_v1',
 'braseiro.numenera.image-destination.v1':'braseiro.atlas.image.v1.__numenera_parity_destination_v1',
 'braseiro.numenera.image-inbox.v1':'braseiro.atlas.image.v1.__numenera_parity_inbox_v1'
});
const nativeStorageKey=key=>Object.hasOwn(nativeParityKeys,key)?nativeParityKeys[key]:key;
// Android files are authoritative after first successful migration. Browser retains its testable storage adapter.
const storage={
 getItem(key){if(!window.AndroidStore)return localStorage.getItem(key);const native=AndroidStore.read(nativeStorageKey(key));if(native)return native;let legacy=null;try{legacy=localStorage.getItem(key)}catch(_){}if(legacy!==null){if(!AndroidStore.write(nativeStorageKey(key),legacy))throw Error('Não foi possível migrar os dados privados.');try{localStorage.removeItem(key)}catch(_){}}return legacy},
 setItem(key,value){if(!window.AndroidStore){localStorage.setItem(key,value);return}if(!AndroidStore.write(nativeStorageKey(key),String(value)))throw Error('Não foi possível gravar os dados privados; confira o espaço disponível.');try{localStorage.removeItem(key)}catch(_){}},
 removeItem(key){if(window.AndroidStore){if(!AndroidStore.remove(nativeStorageKey(key)))throw Error('Não foi possível remover os dados privados.');try{localStorage.removeItem(key)}catch(_){}return}localStorage.removeItem(key)}
};
let s=null,tab=window.AndroidTable?'Aventura':'Cena',pick='0,0',selected='',busy=false,apiKey='',generation=0,tabHistory=[],atlasPackage=null;
try{const raw=storage.getItem(KEY);if(raw)s=C.validate(JSON.parse(raw))}catch(err){status('Falha ao abrir campanha. Importe seu backup.')}
function initial(){return {pos:'0,0',hours:16,miles:0,zoom:1,profile:'Imersivo',rate:1,volume:0,auto:false,voice:'',model:'gemini-2.5-flash',side:'oeste',chat:[],visited:['0,0'],story:{},line:'',proposal:null}}
function world(state=s){return state.world??(state.world=initial())}
function livingHeroes(state=s){return state.heroes.filter(h=>state.present.includes(h.id)&&C.damageStage(h)<3)}
function hero(){return livingHeroes().find(h=>h.id===selected)||livingHeroes()[0]}
function expeditionMembers(state=s){const ids=state.heroes.filter(h=>C.damageStage(h)<3).map(h=>h.id);if(!ids.length)throw Error('Nenhum herói vivo para iniciar uma expedição. Importe ou crie uma ficha no Grupo.');return ids}
function action(id=uid()){const h=hero();if(!h)throw Error('Não há herói vivo presente. Abra as fichas do Grupo.');return N.action(s,id,h.id)}
function commit(n){const validated=C.validate(n);validateLiving(validated.world);AtlasCore.validateWorld(validated.world);saveCampaignSlot(validated);storage.setItem(KEY,JSON.stringify(validated));s=validated;generation++;render()}
function npc(w,state=s){return MasterKernel.presentNpcs(state,w).map(n=>n.name).join(', ')}
function time(w){const m=Math.floor(w.hours*60+1e-6),day=Math.floor(m/1680)+1,h=Math.floor(m%1680/60),min=m%60;return 'Dia '+day+' · '+String(h).padStart(2,'0')+'h'+(min?String(min).padStart(2,'0'):'')}
function weather(w){return AtlasCore.conditions(mapFor(w),w).weather}
function ambientProfile(w){const map=mapFor(w),h=map.get(w.pos),c=AtlasCore.conditions(map,w);return SoundLibrary.profile(h.terrain,c.weather,c.period,h.pois?.map(p=>p.kind).join(' ')||'')}
const importedMaps=new WeakMap();
function mapFor(w){if(!w.atlasData)return atlas;let m=importedMaps.get(w.atlasData);if(!m){m=AtlasCore.load(w.atlasData);importedMaps.set(w.atlasData,m)}return AtlasCore.applyTerrain(m,w.terrainOverrides,w.pos)}
function validateLiving(w){MasterKernel.validateSceneRoster(w);LivingWorld.validateEconomy(w?.economy);if(w?.quests){if(!Array.isArray(w.quests)||w.quests.length>100||new Set(w.quests.map(q=>q.id)).size!==w.quests.length||w.quests.some(q=>!q||typeof q.id!=='string'||typeof q.title!=='string'||!q.title.trim()||q.title.length>100||typeof q.objective!=='string'||!q.objective.trim()||q.objective.length>500||typeof q.done!=='boolean'||(q.location!==undefined&&(typeof q.location!=='string'||q.location.length>300))||(q.notes!==undefined&&(!Array.isArray(q.notes)||q.notes.length>20||q.notes.some(x=>typeof x!=='string'||!x.trim()||x.length>500)))))throw Error('Missões secundárias inválidas.');}if(!w?.atlasData)return;if(!w.living)w.living=LivingWorld.start(w.hours);const regionMap=mapFor(w);LivingWorld.validate(w.living,regionMap);if(bundledRegion(w.atlasData.id))w.living=LivingWorld.populateExpedition(w.living,regionMap,w.pos);if(w.living.clock!==w.hours)throw Error('Relógio do Mundo Vivo incompatível.')}
function worldContext(w){const ctx=LivingWorld.context(w.living,w.pos);const eco=LivingWorld.localEconomy(s,w,C.allCatalogGear()||[]);return {...ctx,localResources:{scrapRemaining:eco.node.remaining},merchant:{name:eco.merchant.name,stock:eco.merchant.stock.map(({nome,quantity,price})=>({nome,quantity,price}))},quests:(w.quests||[]).map(({title,objective,done,location,notes})=>({title,objective,done,location,notes:notes?.slice(-3)}))}}
function npcTokens(w){return MasterKernel.presentNpcs(s,w).map(n=>token({nome:n.name,portrait:n.portrait,id:n.id},'npc')).join('')}
function place(w,state=s){
 if(w.atlasData)return mapFor(w).get(w.pos).name;
 const kind=MasterKernel.adventureKind(state,w);
 if(kind==='nave-semeadora')return Adventures.getAdventure('nave-semeadora').scenes[state.scene]?.name||'Druissi';
 if(kind==='sandbox-baluarte')return 'Estradas do Baluarte';
 if(kind&&kind!=='ponte'&&kind!=='unknown'){const sc=Adventures.getAdventure(kind)?.scenes?.[state.scene];if(sc)return sc.name;}
 return atlas.get(w.pos).name+(w.pos==='0,0'?' · margem '+w.side:'');
}
function intro(w,state=s){
 if(w.atlasData){let h=mapFor(w).get(w.pos),tLabel=h.terrain==='local cartografado (bioma a revisar)'?'local cartografado':h.terrain;return 'Vocês estão em '+h.name+' · '+tLabel+'. '+(h.intro||'Que direção desejam explorar?')}
 const kind=MasterKernel.adventureKind(state,w);
 if(kind==='nave-semeadora')return Adventures.getAdventure('nave-semeadora').scenes[state.scene]?.intro||Adventures.getAdventure('nave-semeadora').hook;
 if(kind==='sandbox-baluarte')return Adventures.getAdventure('sandbox-baluarte').hook;
 if(kind&&kind!=='ponte'&&kind!=='unknown'){const adv=Adventures.getAdventure(kind);return adv?.scenes?.[state.scene]?.intro||adv?.hook||'';}
 if(w.pos==='0,0'&&w.side==='oeste')return 'Iria agarra sua manga e aponta para o homem de luz sob o arco. “É meu irmão. Hoje cedo ele levou uma bobina até a estação. Por que a ponte está mostrando a volta dele?”';
 return atlas.get(w.pos).intro;
}
function available(w){
 if(globalThis.MasterKernel)return MasterKernel.suggestActions(s,w,hero()?.id).map(c=>[c.actionId,c.label]);
 if(w.atlasData)return [['survey','Reconhecer o terreno']];if(w.pos==='0,0')return [...(npc(w)?[['ask','Perguntar quem atravessou']]:[]),['inspect','Examinar o emissor'],['cross','Cruzar a ponte'],...(w.story.discovered&&s.resources.emissor>0?[['collect','Recolher a cifra revelada']]:[]),...(npc(w)&&w.story.rescued&&!w.story.closed?[['finish','Contar a Iria onde está Teren']]:[])];
 if(w.pos==='1,0')return w.story.rescued?[['ask','Conversar com Teren']]:[['rescue','Abrir a comporta'],['listen','Ouvir as batidas']];
 return [...(npc(w)?[['ask','Pedir orientação a Sela']]:[]),['survey','Reconhecer o terreno']];
}
function creationForm(prefix){
 const typeField=field(prefix+'-type','Tipo',Object.keys(C.typePools).map(x=>option(x,x,'Jack')).join(''));
 const fociOpts=option('','Manual / livre','')+(globalThis.RulesCatalog?RulesCatalog.FOCI.map(f=>option(f.id,f.name,'')).join(''):'');
 const gear=C.allCatalogGear(),opts=(list)=>option('','Escolher','')+list.map(x=>option(x.id,x.nome||x.name,'')).join('');
 const extra='<label><input type="checkbox" id="'+prefix+'-strict"> Criação clássica completa (obrigatória para Glint e Seeker)</label><div id="'+prefix+'-extended" hidden><p>Escolha duas capacidades e o equipamento inicial conforme o tipo. Cifras e esquisitice devem ser aprovadas pelo mestre.</p>'+field(prefix+'-type-ab2','Segunda capacidade inicial','')+field(prefix+'-social1','Perícia social 1',C.interactionSkills.map(x=>option(x,x,'persuasao')).join(''))+field(prefix+'-social2','Perícia social 2',C.interactionSkills.map(x=>option(x,x,'engano')).join(''))+field(prefix+'-startweapon1','Primeira arma',opts(gear.filter(x=>x.tipo==='arma')))+field(prefix+'-startweapon2','Segunda arma ou escudo, conforme o tipo',opts(gear.filter(x=>x.tipo==='escudo'||x.tipo==='arma')))+field(prefix+'-startarmor','Armadura inicial',opts(gear.filter(x=>x.tipo==='armadura'&&['leve','media'].includes(x.category))))+[1,2,3].map(i=>field(prefix+'-startcypher'+i,'Cifra '+i+' (ocúltica vale 2)',opts(gear.filter(x=>x.tipo==='cifra')))).join('')+field(prefix+'-startoddity','Esquisitice',opts(gear.filter(x=>RulesCatalog.ODDITIES.some(y=>y.id===x.id))))+'<p>Se escolher Perícias de Conhecimento, Físicas ou Investigativas, indique duas opções distintas.</p><label>Perícias de Conhecimento (separe por ;)<input id="'+prefix+'-knowledge-skills" placeholder="história; geografia"></label><label>Perícias Físicas (separe por ;)<input id="'+prefix+'-physical-skills" placeholder="equilíbrio; escalar"></label><label>Perícias Investigativas (separe por ;)<input id="'+prefix+'-investigative-skills" placeholder="identificar numenera; percepção"></label></div>';
 const t1Opts=option('','Manual / nenhuma','')+(globalThis.RulesCatalog?RulesCatalog.TYPES.Jack.filter(a=>a.tier===1).map(a=>option(a.id,a.name,'')).join(''):'');
 return '<details><summary>Personalizar ficha clássica</summary>'+typeField+'<label>Descritor livre (sem efeitos automáticos)<input id="'+prefix+'-desc" maxlength="80"></label>'+field(prefix+'-official-desc','Descritor clássico (aplicar efeitos)',option('','Manual','')+Object.keys(C.descriptors).map(x=>option(x,x,'')).join(''))+'<label>Áreas de conhecimento para Erudito (3) ou Inteligente (1)<input id="'+prefix+'-knowledge" maxlength="240" placeholder="história; geografia; numenera"></label>'+field(prefix+'-official-focus','Foco clássico (aplica habilidades por grau)',fociOpts)+'<label>Foco manual (se não escolher acima)<input id="'+prefix+'-focus" maxlength="100"></label>'+field(prefix+'-type-ab','Capacidade inicial de Tipo (Grau 1)',t1Opts)+extra+'<p class="muted">Bases: Glaive 11/10/7 · Nano 7/9/12 · Jack 10/10/10 · Glint 8/9/11 · Seeker 9/10/9. Distribua 6 pontos adicionais.</p>'+C.stats.map(k=>'<label>'+labels[k]+'<input type="number" id="'+prefix+'-'+k+'" min="0" max="6" value="2"></label>').join('')+field(prefix+'-edge','Margem (Jack)',C.stats.map(k=>option(k,labels[k],'intelecto')).join(''))+'<label>Perícia inicial (Glaive: equilíbrio, escalar, saltar ou nadar; Jack: escolha livre; Nano: numenera)<input id="'+prefix+'-skill" maxlength="80"></label><label>Habilidades adicionais (separe por ponto e vírgula)<input id="'+prefix+'-abilities" maxlength="200"></label><p class="muted">O descritor e foco clássicos aplicam benefícios e capacidades por grau; vínculos e cifras iniciais podem ser ajustados pelo Mestre.</p></details>';
}
function readCreation(prefix,name,id,control){
 const v=k=>get(prefix+'-'+k)?.value||'';
 const extraAbs=v('abilities').split(';').map(x=>x.trim()).filter(Boolean);
 if(v('type-ab'))extraAbs.unshift(v('type-ab'));const extended=['Glint','Seeker'].includes(v('type'))||!!get(prefix+'-strict')?.checked;if(extended){extraAbs.splice(0,extraAbs.length,v('type-ab'),v('type-ab2'));}
 return C.createClassHero({id,nome:name,tipo:v('type'),descritor:v('desc').trim(),foco:v('official-focus')||v('focus').trim(),controle:control,points:Object.fromEntries(C.stats.map(k=>[k,Number(v(k))])),margem:v('edge'),skill:v('skill').trim(),abilities:extended?extraAbs:[...new Set(extraAbs)].slice(0,2),interaction:[v('social1'),v('social2')],typeSkillChoices:{'seeker-pericias-de-conhecimento':v('knowledge-skills').split(';').map(x=>x.trim()).filter(Boolean),'seeker-pericias-fisicas':v('physical-skills').split(';').map(x=>x.trim()).filter(Boolean),'seeker-pericias-investigativas':v('investigative-skills').split(';').map(x=>x.trim()).filter(Boolean)},startingGear:extended?{weapons:[v('startweapon1'),...(['Glaive','Jack','Seeker'].includes(v('type'))?[v('startweapon2')]:[])],armor:v('startarmor'),cyphers:[1,2,3].map(i=>v('startcypher'+i)).filter(Boolean),oddity:v('startoddity')}:null,officialDescriptor:v('official-desc'),knowledge:v('knowledge').split(';').map(x=>x.trim()).filter(Boolean)});
}
const CAMPAIGNS_KEY='braseiro.cypher.campaigns.v1';
const campaignSlots=CampaignSlots.create(storage);
function loadCampaignSlots(){return campaignSlots.metadata()}
function saveCampaignSlot(state){campaignSlots.save(state)}
function bundledRegions(){return globalThis.BRASEIRO_PRELOADED_ATLAS?.regions||[]}
function bundledRegion(id){return bundledRegions().find(r=>r.atlas.id===id)}
function bundledImage(w){const r=bundledRegion(w.atlasData?.id),meta=w.atlasData?.imageCalibration;if(!r||!meta||r.atlas.imageCalibration.sha256!==meta.sha256)return null;return {data:r.dataUrl,cal:AtlasCore.calibrate(meta.a,meta.b,meta.width,meta.height,meta.source,meta.c||null),bundled:true}}
function opening(){
 const built=bundledRegions(),preferred=built.length?'atlas-builtin-0':'ponte';
 const advOpts=built.map((r,i)=>option('atlas-builtin-'+i,r.atlas.name+' · atlas incluído',preferred)).join('')+(globalThis.Adventures?Adventures.CATALOG.map(a=>option(a.id,a.title+(a.kind==='demo'?' · demonstração':a.kind==='sandbox'?' · exploração':' · '+esc(a.edition||'Clássico')),preferred)).join(''):'');
 let slots=[];let slotError='';try{slots=Object.values(loadCampaignSlots())}catch(e){slotError='<p role="alert">Não foi possível ler a lista de campanhas: '+esc(e.message)+'. Seus arquivos não foram apagados. Restaure um backup se necessário.</p>'}
 const savedHtml=slots.length?'<section><h2>Campanhas salvas</h2>'+slots.map(c=>'<article class="row"><span><strong>'+esc(c.mission)+'</strong> · '+esc(c.hero||'Grupo')+'</span> '+btn('camp-load-'+c.id,'Abrir',false,'primary')+' '+btn('camp-del-'+c.id,'Arquivar')+'</article>').join('')+'</section>':'';
 return slotError+savedHtml+'<section><div class="eyebrow">Nono Mundo · Cypher System</div><h1>Nova campanha</h1>'+(advOpts?field('adventure-pick','Aventura ou região',advOpts):'')+'<label>Nome do herói<input id="name" maxlength="60" placeholder="Explorador"></label>'+creationForm('new')+'<div class="row">'+btn('start-custom','Iniciar com minha ficha',false,'primary')+' '+btn('start','Usar ficha de demonstração')+'</div></section><section><h2>Restaurar campanha</h2>'+backupImport()+'</section>';
}
function backupImport(){return '<label>Arquivo JSON de backup<input type="file" id="backup" accept=".json,application/json"></label>'}
function token(h,kind='hero'){return '<span class="token '+kind+(kind==='hero'&&h.id===selected?' focused':'')+'" data-token-id="'+esc(h.id||'')+'">'+(h.portrait?'<img alt="" src="'+esc(h.portrait)+'">':'<i>'+esc(h.nome[0])+'</i>')+'<span>'+esc(h.nome)+'</span></span>'}
function sceneRosterPanel(w){const locked=busy||!!s.pending||!!s.combat?.active||!!w.recoveryDraft||!!w.intrusionDraft;const present=MasterKernel.presentNpcs(s,w);return '<section><h2>NPCs e tokens da cena</h2><p class="muted">'+esc(place(w))+' · '+present.length+' presentes</p>'+present.map(n=>'<article>'+token({nome:n.name,portrait:n.portrait,id:n.id},'npc')+'<p>'+esc(n.role)+'</p><label>Retrato do NPC<input type="file" data-npc-portrait="'+esc(n.id)+'" accept="image/png,image/jpeg,image/webp" '+(locked?'disabled':'')+'></label>'+btn('npc-portrait-clear-'+n.id,'Remover retrato',locked||!w.npcPortraits?.[n.id])+(n.id.startsWith('scene-npc-')?btn('npc-scene-hide-'+n.id,'Saiu da cena',locked):'')+'</article>').join('')+'<details><summary>Cadastrar NPC para esta cena</summary><label>Nome<input id="scene-npc-name" maxlength="100"></label><label>Função<input id="scene-npc-role" maxlength="100"></label><label>Descrição<textarea id="scene-npc-desc" maxlength="500"></textarea></label>'+btn('npc-scene-add','Cadastrar e colocar na cena',locked)+'</details>'+ (w.sceneNpcs||[]).filter(n=>!n.active&&n.location===MasterKernel.sceneKey(s,w)).map(n=>'<p>'+esc(n.name)+' · ausente '+btn('npc-scene-show-'+n.id,'Retornou à cena',locked)+'</p>').join('')+'</section>'}
function rosterLock(){if(busy||s.pending||s.combat?.active||world().recoveryDraft||world().intrusionDraft)throw Error('Conclua a decisão pendente antes de alterar presenças.')}
async function cropPortrait(file){if(!['image/png','image/jpeg','image/webp'].includes(file.type)||file.size>12*1024*1024)throw Error('Use PNG, JPEG ou WebP de até 12 MB.');const bmp=await createImageBitmap(file),canvas=document.createElement('canvas');canvas.width=canvas.height=192;const size=Math.min(bmp.width,bmp.height);canvas.getContext('2d').drawImage(bmp,(bmp.width-size)/2,(bmp.height-size)/2,size,size,0,0,192,192);bmp.close();return canvas.toDataURL('image/jpeg',.85)}

let mediaDraft=null;
function scopedSceneKey(state=s,w=world(state)){return MasterKernel.sceneKey(state,w)}
function currentSceneArt(w,state=s){return w.sceneImagesScoped?.[scopedSceneKey(state,w)]||null}
function setSceneArt(w,state,data){w.sceneImageScopeVersion=1;w.sceneImagesScoped??={};w.sceneImagesScoped[scopedSceneKey(state,w)]=data;}
function migrateSceneArt(state){const w=world(state);if(w.sceneImageScopeVersion===1)return false;w.sceneImageScopeVersion=1;const legacy=w.sceneImages?.[state.scene];if(legacy&&!currentSceneArt(w,state)){setSceneArt(w,state,legacy);delete w.sceneImages[state.scene]}return true;}
async function compressScene(data){const file=await(await fetch(data)).blob();if(!['image/png','image/jpeg','image/webp'].includes(file.type)||file.size>12*1024*1024)throw Error('Imagem inválida ou acima de 12 MB.');const bmp=await createImageBitmap(file);try{const f=Math.min(1,1920/Math.max(bmp.width,bmp.height));const canvas=document.createElement('canvas');canvas.width=Math.max(1,Math.round(bmp.width*f));canvas.height=Math.max(1,Math.round(bmp.height*f));const ctx=canvas.getContext('2d');ctx.fillStyle='#101820';ctx.fillRect(0,0,canvas.width,canvas.height);ctx.drawImage(bmp,0,0,canvas.width,canvas.height);return canvas.toDataURL('image/jpeg',.86)}finally{bmp.close()}}
function currentMediaDraft(){return !!mediaDraft&&s&&mediaDraft.campaign===s.id&&mediaDraft.sceneKey===scopedSceneKey()}

function sceneMediaPanel(w){
 const cur=currentSceneArt(w);
 const draft=mediaDraft?.kind==='scene'&&currentMediaDraft()?mediaDraft:null;
 return (cur?'<img class="scene-art" alt="Arte da cena atual" src="'+esc(cur)+'">':'')+'<details class="scene-art-controls"'+(draft?' open':'')+'><summary>'+ (cur?'Alterar arte da cena':'Gerar ou importar arte da cena')+'</summary>'+(draft?'<div class="preview"><p><strong>Prévia (aguardando confirmação):</strong></p><img alt="Prévia da cena" style="width:100%;max-height:200px;object-fit:cover;border-radius:8px" src="'+esc(draft.dataUrl)+'"><div class="row">'+btn('media-confirm-scene','Confirmar imagem')+' '+btn('media-discard','Descartar')+'</div></div>':'')+'<div class="row">'+btn('scene-gen','Gerar imagem da cena',busy)+' '+(window.AndroidMedia?btn('scene-import-android','Importar da galeria'):'<label>Importar imagem<input type="file" id="scene-import-file" accept="image/png,image/jpeg,image/webp"></label>')+'</div></details>';
}
function scenePools(h){return '<div class="scene-status" aria-label="Reservas do herói">'+C.stats.map(k=>{const p=h.reservas[k];return '<div class="scene-pool"><span>'+esc(labels[k])+'</span><strong>'+p.atual+'/'+p.max+'</strong><meter min="0" max="'+p.max+'" value="'+p.atual+'"></meter></div>'}).join('')+'</div>'}
function scene(w){const h=hero(),p=s.pending;if(!h)return '<section><h1>Grupo sem heróis ativos</h1><p>As fichas e o diário continuam salvos. Importe ou adicione um herói vivo para continuar.</p><div class="row">'+btn('tab-Grupo','Abrir fichas',false,'primary')+' '+btn('camp-exit','Trocar campanha')+'</div></section>';
 return '<section class="scene"><div class="eyebrow">'+esc(time(w)+' · '+weather(w))+'</div><h1>'+esc(place(w))+'</h1><div class="tokens">'+s.heroes.filter(x=>s.present.includes(x.id)).filter(x=>C.damageStage(x)<3).map(x=>token(x)).join('') +npcTokens(w)+'</div>'+sceneMediaPanel(w)+scenePools(h)+'<p id="result">'+esc(liveNarration||w.line||intro(w))+'</p>'+ '<div class="scene-tools">'+(activeMasterRequest?btn('master-cancel','Cancelar resposta')+' ':'')+btn('master-renarrate','Narrar com Gemini',busy||!!p||!hasConfiguredKey())+' '+btn('voice','Ouvir Mestre')+' '+btn('silence','Parar voz')+' '+btn(window.AndroidTable?'tab-Áudio':'tab-Mestre','Configurar áudio')+'</div></section>'+
 '<section class="turn-panel"><div class="turn-heading"><h2>'+esc(p?'Teste pendente':'Sua vez, '+(h?.nome||'viajante'))+'</h2><small>'+esc(h.tipo)+' · Grau '+h.grau+'</small></div>'+
 (p?'<p>'+esc(p.description)+' · '+labels[p.task.stat]+'</p><div class="stats">Dificuldade '+p.quote.base+' → '+p.quote.dificuldade+' · Alvo '+p.quote.alvo+(p.quote.recursos?' · Apoio de companheiro −1 passo':'')+'</div><label>Esforço<select id="effort">'+Array.from({length:s.heroes.find(x=>x.id===p.actor).esforco+1},(_,i)=>option(String(i),i,String(p.task.esforco))).join('')+'</select></label><p class="muted">Margem '+p.quote.margem+' · Saldo previsto '+p.quote.saldo+'</p><div class="row">'+btn('roll','Gastar '+p.quote.custo+' e rolar',false,'primary')+' '+btn('cancel','Cancelar')+'</div>':
 '<div class="action-input"><textarea id="free" aria-label="Ação livre" rows="2" placeholder="O que você faz ou diz?">'+esc(masterDraft)+'</textarea>'+btn('act','Agir',busy,'primary')+'</div><div class="row">'+btn('dictate','Ditar ação')+'</div><h3>Ações sugeridas</h3><div class="actions">'+available(w).map(([a,b])=>btn(a,b,busy)).join('')+'</div>')+'</section>'+
 (s.heroes.length>1?'<section><details class="companion-panel"'+(w.proposal?' open':'')+'><summary>Companheiros · '+(s.present.length-1)+' presentes</summary>'+btn('opinions','O que os companheiros acham?',!!p)+(w.proposal?'<p>'+esc(w.proposal.text)+'</p><div class="row">'+btn('approve','Aceitar proposta',!!p)+' '+btn('reject','Recusar proposta',!!p)+'</div>':'')+'</details></section>':'')}
let mapDraft=null;
function imageKey(w,campaignId=s.id){return 'braseiro.atlas.image.v1.'+encodeURIComponent(campaignId)+'/'+encodeURIComponent(w.atlasData.id)}
function mapImage(w){try{const a=JSON.parse(storage.getItem(imageKey(w))||'null');return a&&/^data:image\/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+$/.test(a.data)&&a.cal&&Number.isFinite(a.cal.width)&&Number.isFinite(a.cal.height)&&a.cal.source?a:bundledImage(w)}catch(_){return bundledImage(w)}}
function controlInputs(prefix,label,defaultHex){return '<fieldset><legend>'+label+'</legend><label>Hex q,r<input id="'+prefix+'-hex" value="'+esc(defaultHex)+'"></label><label>X em pixels<input id="'+prefix+'-x" type="number" min="0"></label><label>Y em pixels<input id="'+prefix+'-y" type="number" min="0"></label></fieldset>'}
function mapImagePanel(w,img){let draft=mapDraft?.key===imageKey(w)?mapDraft:null;return '<section><h2>Mapa de referência privado</h2><p class="muted">Importe PNG, JPEG ou WebP (até 6 MB) e calibre dois centros ou um 3º ponto.</p><label>Imagem local<input type="file" id="atlas-image" accept="image/png,image/jpeg,image/webp"></label>'+(draft?'<p>'+draft.width+' × '+draft.height+' px</p><img alt="Prévia cartográfica" style="width:100%;height:auto" src="'+esc(draft.data)+'"><label>Fonte e página<input id="cal-source" maxlength="300" placeholder="Volume, página, edição"></label>'+controlInputs('cal-a','Centro A',w.pos)+controlInputs('cal-b','Centro B',AtlasCore.neighbors(mapFor(w),w.pos)[0]||'')+controlInputs('cal-c','3º Ponto de verificação (opcional)','')+btn('atlas-calibrate','Calibrar e salvar imagem',false,'primary'):'')+(img?'<p class="muted">Calibração local: '+esc(img.cal.source)+' · '+img.cal.pixelsPer25Miles.toFixed(2)+' px / 25 milhas'+(img.cal.residualMiles!==undefined?' · resíduo '+img.cal.residualMiles+' mi':'')+'</p>'+btn('atlas-image-remove','Remover imagem local'):'')+'<p class="muted"><small>O backup JSON inclui a imagem cartográfica atual e as regiões arquivadas necessárias para os pontos de retomada preservados.</small></p></section>'}
let atlasSearch='';
function atlasDestinationField(map,w){const small=map.size<=150,entries=small?[...map].filter(([k])=>AtlasCore.fogVisible(map,w,k)):AtlasCore.searchDestinations(map,w,atlasSearch,100);if(!entries.some(([k])=>k===pick))entries.unshift([pick,map.get(pick)]);return (small?'':'<label>Buscar local ou hex<input id="atlas-search" value="'+esc(atlasSearch)+'" placeholder="Cidade ou q,r"></label><div class="row">'+btn('atlas-search-run','Buscar destino')+'</div><p class="muted"><small>Até 100 resultados. Digite o nome ou a coordenada para localizar outros hexes.</small></p>')+field('atlas-destination','Selecionar destino',entries.map(([k,v])=>option(k,k+' · '+v.name,pick)).join(''))}
function importedAtlasPage(w){
 const map=mapFor(w);if(!map.has(pick))pick=w.pos;
 if(w.fogOfWar&&!AtlasCore.fogVisible(map,w,pick))pick=w.pos;const h=map.get(pick),here=map.get(w.pos),route=AtlasCore.route(map,w.pos,pick),radius=4/Math.max(.25,w.zoom||1);
 const img=mapImage(w),cal=img?.cal||{x:0,y:0,c:60,d:0,pixelsPer25Miles:60};const focus=w.fogOfWar?here:h,origin=AtlasCore.project(focus.q,focus.r,cal),extent=radius*cal.pixelsPer25Miles*1.1;
 const nodes=[...map].filter(([k,v])=>AtlasCore.dist(focus,v)<=Math.ceil(radius*1.5)+1&&AtlasCore.fogVisible(map,w,k));
 const points=nodes.map(([k,v])=>{let p=AtlasCore.project(v.q,v.r,cal),polygon=AtlasCore.polygon(v.q,v.r,cal).map(p=>p.x+','+p.y).join(' '),font=cal.pixelsPer25Miles*.18;return '<g tabindex="0" role="button" data-hex="'+esc(k)+'" aria-label="'+esc(v.name)+'"><title>'+esc(v.name)+'</title><polygon points="'+polygon+'" fill="'+(colors[v.terrain]||'#45544d')+'" fill-opacity="'+(img?(w.visited.includes(k)?0.12:0.40):v.passable?1:.45)+'" stroke="'+(k===pick?'#ffe1a1':k===w.pos?'#c7ffdf':'#273c37')+'" stroke-width="'+(k===pick||k===w.pos?cal.pixelsPer25Miles*.05:cal.pixelsPer25Miles*.015)+'"/><text x="'+p.x+'" y="'+p.y+'" style="font-size:'+font+'px;pointer-events:none">'+esc(k===w.pos?'◆':w.visited.includes(k)?'✓':AtlasCore.visiblePois(v,w).length?'•':'')+'</text><text x="'+p.x+'" y="'+(p.y+font*1.4)+'" style="font-size:'+font+'px;pointer-events:none">'+esc(k)+'</text></g>'}).join('');
 const clip=w.fogOfWar?'<defs><clipPath id="visible-atlas-hexes">'+nodes.map(([,v])=>'<polygon points="'+AtlasCore.polygon(v.q,v.r,cal).map(p=>p.x+','+p.y).join(' ')+'"/>').join('')+'</clipPath></defs>':'';
 const backdrop=img?clip+'<image href="'+esc(img.data)+'" x="0" y="0" width="'+cal.width+'" height="'+cal.height+'"'+(w.fogOfWar?' clip-path="url(#visible-atlas-hexes)"':'')+'/>':'';
 const climate=AtlasCore.conditions(map,w);
 const pois=AtlasCore.visiblePois(h,w,pick===w.pos).map(p=>'<article><strong>'+esc(p.name)+'</strong><p class="muted">'+esc(p.kind)+' · '+esc(p.source)+'</p>'+((w.discoveredPois||[]).includes(p.id)?'<p>Descoberto.</p>':pick===w.pos?btn('poi-'+encodeURIComponent(p.id),'Registrar descoberta',!!s.pending):'<p class="muted">Visite o hex para explorar.</p>')+'</article>').join('');
 const locked=!!s.pending||!!s.combat?.active||!!w.recoveryDraft||!!w.intrusionDraft;
 return '<section><div class="eyebrow">Atlas · '+esc(climate.period+' · '+climate.weather)+' · 25 mi/hex</div><h1>'+esc(w.atlasData.name)+'</h1><svg class="atlas" viewBox="'+[origin.x-extent,origin.y-extent,extent*2,extent*2].join(' ')+'">'+backdrop+points+'</svg><div class="row">'+btn('zoomout','Reduzir',w.zoom<=.25)+btn('zoomin','Ampliar',w.zoom>=4)+btn('atlas-center','Centralizar grupo')+btn('atlas-toggle-fog',w.fogOfWar?'Névoa: Ligada':'Névoa: Desligada')+'</div>'+atlasDestinationField(map,w)+'<h2>'+esc(h.name)+'</h2><p>Hex '+esc(pick)+' · '+esc(h.terrain)+' · '+(h.passable?'transitável':'bloqueado')+'</p><p class="stats">'+(route?route.miles+' milhas · '+route.hours+' h · '+esc(route.path.join(' → ')):'Sem rota conhecida')+'</p>'+btn('travel',route&&route.path.length>1?'Avançar um hex · '+map.get(route.path[1]).hours+' h':'Sem deslocamento',locked||!route||route.path.length<2,'primary')+'<h3>POIs neste hex</h3>'+(pois||'<p class="muted">Nenhum POI cadastrado.</p>')+'<p class="muted">'+w.miles+' milhas percorridas · '+w.visited.length+' hex visitados</p><details><summary>Dados da região e calibração</summary><p class="muted">'+esc(w.atlasData.provenance||'Dados importados: origem e precisão dependem de verificação.')+'</p><p class="muted">'+(img?'Imagem local calibrada · '+esc(cal.source):'Grade esquemática; importe uma imagem para calibrar.')+'</p></details></section>'+terrainPanel(w,h,locked)+mapImagePanel(w,img)+atlasImportPanel();
}
function terrainPanel(w,h,locked){const original=w.atlasData.hexes.find(x=>x.q===h.q&&x.r===h.r);return '<section><details><summary>Revisão cartográfica do Mestre</summary><p>Hex '+esc(pick)+' · origem: '+esc(original.terrain)+' · '+original.hours+' h. Revisões locais não alteram o mapa original.</p><label>Bioma<input id="hex-terrain" maxlength="80" value="'+esc(h.terrain)+'"></label><label>Horas por 25 milhas<input id="hex-hours" type="number" min="0.25" max="240" step="0.25" value="'+h.hours+'"></label><label><input id="hex-passable" type="checkbox" '+(h.passable?'checked':'')+'> Transitável</label><label>Fonte ou decisão da mesa<input id="hex-source" maxlength="300" value="'+esc(h.terrainSource||'')+'" placeholder="Livro, página ou decisão explícita"></label>'+btn('atlas-terrain-save','Salvar revisão do hex',locked)+btn('atlas-terrain-reset','Restaurar dados originais',locked||!w.terrainOverrides?.[pick])+'</details></section>'}
function atlasImportPanel(){const saved=Object.entries(s?.atlasArchive||{}).filter(([,e])=>e.region&&!sameAtlas(world().atlasData,atlasReference(e.atlas)));return '<section><h2>Atlas do Nono Mundo</h2>'+(saved.length?'<h3>Regiões visitadas</h3>'+saved.map(([key,e])=>'<article><strong>'+esc(e.atlas.name)+'</strong><p>Última posição: '+esc(e.region.pos)+'</p>'+btn('atlas-return-'+key,'Retornar à região')+'</article>').join(''):'')+ (bundledRegions().length?'<p>Regiões incluídas no APK · prontas para jogar</p>'+bundledRegions().map((r,i)=>'<article><strong>'+esc(r.atlas.name)+'</strong><p>'+r.atlas.hexes.length+' hexágonos de 25 milhas</p>'+btn('atlas-builtin-'+i,'Explorar região')+'</article>').join(''):'<p>Esta compilação pública não inclui imagens licenciadas.</p>')+'<p>Importe o pacote privado com dados, imagem e calibração já unidos, ou um JSON regional. A expedição mantém as fichas e o diário.</p><label>Pacote ou região<input type="file" id="atlas-import" accept=".json,application/json"></label>'+(atlasPackage?'<h3>Regiões conferidas</h3>'+atlasPackage.regions.map((r,i)=>'<article><strong>'+esc(r.atlas.name)+'</strong><p>'+r.atlas.hexes.length+' hexágonos · imagem calibrada</p>'+btn('atlas-pack-'+i,'Iniciar nesta região')+'</article>').join(''):'')+'</section>'}
async function readAtlasPackage(raw){
 if(!raw||raw.format!=='braseiro-atlas-pack-v1'||!Array.isArray(raw.regions)||!raw.regions.length||raw.regions.length>8)throw Error('Pacote cartográfico inválido.');
 const regions=[];for(const r of raw.regions){
  const map=AtlasCore.load(r.atlas),meta=r.atlas.imageCalibration;
  if(!map.get(r.atlas.start)?.passable||!meta||!/^data:image\/(?:jpeg|png|webp);base64,[A-Za-z0-9+/=]+$/.test(r.dataUrl||'')||r.dataUrl.length>8*1024*1024)throw Error('Região ou imagem inválida.');
  const blob=await (await fetch(r.dataUrl)).blob();
  if(!crypto.subtle)throw Error('Verificação SHA-256 indisponível neste aparelho.');
  const digest=Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',await blob.arrayBuffer()))).map(x=>x.toString(16).padStart(2,'0')).join('');
  if(digest!==meta.sha256)throw Error('Imagem não corresponde à referência: '+r.atlas.name);
  const bmp=await createImageBitmap(blob);const width=bmp.width,height=bmp.height;bmp.close();
  if(width!==meta.width||height!==meta.height)throw Error('Dimensões da imagem incompatíveis.');
  const cal=AtlasCore.calibrate(meta.a,meta.b,width,height,meta.source,meta.c||null);
  regions.push({atlas:r.atlas,dataUrl:r.dataUrl,cal});
 }
 return {regions};
}
function expeditionPreferences(old){
 return {...initial(),hours:old.hours,auto:old.auto,rate:old.rate,volume:old.volume,voice:old.voice,profile:old.profile,model:old.model,allowModelFallback:!!old.allowModelFallback,stream:old.stream,theme:old.theme,castVoices:clone(old.castVoices||{}),geminiCastVoices:clone(old.geminiCastVoices||{}),dicePalette:old.dicePalette,diceMaterial:old.diceMaterial,diceSound:old.diceSound,quests:clone(old.quests||[]),economy:clone(old.economy||{})};
}
function saveRegionalState(n){
 const old=s?.world;if(!old?.atlasData||s.id!==n.id)return;
 if(old.living?.pending.length)throw Error('Resolva o encontro antes de deixar a região.');
 const ref=atlasReference(old.atlasData),img=mapImage(old);
 n.atlasArchive??={};
 if(!n.atlasArchive[ref.edition]&&Object.keys(n.atlasArchive).length>=18)throw Error('Limite de 18 regiões arquivadas. Exporte sua campanha antes de iniciar outra região.');
 n.atlasArchive[ref.edition]={atlas:old.atlasData,...(img&&!img.bundled?{image:img}:{}),region:{pos:old.pos,visited:clone(old.visited),discoveredPois:clone(old.discoveredPois||[]),miles:old.miles,hours:old.hours,living:clone(old.living),terrainOverrides:clone(old.terrainOverrides||{}),fogOfWar:!!old.fogOfWar,scene:s.scene,mission:s.mission,side:old.side||'oeste',sceneImageScopeVersion:1,sceneImagesScoped:clone(old.sceneImagesScoped||{}),sceneNpcs:clone(old.sceneNpcs||[]),npcPortraits:clone(old.npcPortraits||{}),story:clone(old.story||{}),resources:clone(s.resources),flags:clone(s.flags),line:old.line||''}};
}
async function startAtlas(raw,img=null){
 if(!s||s.pending||s.combat?.active||world().recoveryDraft||world().intrusionDraft||busy||world().living?.pending.length)throw Error('Resolva as decisões e encontros pendentes.');
 if(raw.id==='baluarte-oficial-privado'){raw.name='Amostra do Baluarte · 10 hex não calibrados';raw.provenance='Coordenadas de demonstração, não cartografia oficial.'}
 const map=AtlasCore.load(raw),start=raw.start||[...map].find(([,h])=>h.passable)?.[0],entry=AtlasCore.enter(raw,start);entry.hours=world().hours;entry.living=LivingWorld.start(entry.hours);
 if(!confirm('Iniciar expedição em '+raw.name+' com as mesmas fichas?'))return;
 let old=world();
 const same=old.atlasData&&sameAtlas(old.atlasData,atlasReference(raw));
 let n=same?clone(s):C.newMission(s,'atlas-'+uid(),'atlas-inicio',expeditionMembers());
 if(!same)n.world={...expeditionPreferences(old),...entry};
 if(same){n.world.atlasData=entry.atlasData;}
 else {saveRegionalState(n);const saved=n.atlasArchive?.[atlasReference(raw).edition];if(saved?.region){const reg=clone(saved.region);if(reg.hours>old.hours)throw Error('Esta região pertence a uma linha temporal posterior.');const adjusted=AtlasCore.applyTerrain(map,reg.terrainOverrides,reg.pos);reg.living=LivingWorld.advance(reg.living,adjusted,old.hours,null).state;const {scene,mission,resources,flags,...regional}=reg;Object.assign(n.world,regional,{hours:old.hours});n.scene=scene;if(mission)n.mission=mission;if(resources)n.resources=resources;if(flags)n.flags=flags;if(!img&&saved.image)storage.setItem(imageKey(n.world,n.id),JSON.stringify(saved.image));}}
 const destination=n.world.pos;
 archiveDepartingAtlas(n);if(img)storage.setItem(imageKey(n.world,n.id),JSON.stringify({data:img.dataUrl,cal:img.cal}));
 pick=destination;if(tab!=='Atlas')tab='Cena';atlasPackage=null;const resumed=!!n.world.line;let r=C.note(n,N.action(n,uid()),resumed?'Retomada da expedição':'Nova expedição cartográfica');if(resumed){publish(r.state,n.world.line,{silent:true});status('Expedição retomada; cena e imagens preservadas.');}else await publishScene(r.state,intro(n.world,n),{intent:'Abertura da expedição',opening:true});
}
function mapPage(w){if(w.atlasData)return importedAtlasPage(w);const h=atlas.get(pick)||atlas.get(w.pos),d=distance(atlas.get(w.pos),h);
 return '<section><div class="eyebrow">Atlas regional</div><h1>Vale dos Ecos</h1><div class="atlas-key"><span>◆ Grupo</span><span>1 hex · 25 milhas</span></div>'+hexMap(w,pick)+'<div class="row">'+btn('zoomout','Reduzir',w.zoom<=1)+btn('zoomin','Ampliar',w.zoom>=2)+'</div><h2>'+esc(h.name)+'</h2><p>'+esc(h.terrain)+' · '+d*25+' milhas em linha hexagonal · '+(w.visited.includes(pick)?'explorado':'inexplorado')+'</p>'+btn('travel',d===0?'Grupo neste hex':d===1?'Viajar 25 milhas · 8h':'Selecione um hex vizinho',d!==1||!!s.pending,'primary')+'<p><small>'+esc(place(w))+' · '+w.miles+' milhas percorridas</small></p></section>'+atlasImportPanel()}
function recoveryPanel(h){
 const w=world(),q=C.recoveryQuote(h),draft=w.recoveryDraft;
 const c=s.combat?.active?s.combat:null;const locked=!!s.pending||!!c&&(c.order[c.index]!==h.id||q.acoes!==1||!!c.pendingSpecial||C.damageStage(h)>=2)||C.damageStage(h)===3||!s.present.includes(h.id)||!!w.intrusionDraft;
 if(draft&&draft.actor===h.id){
  return '<div class="entry"><h3>Distribuir recuperação</h3><p>D6 '+draft.die+' + grau '+h.grau+(C.riskEffect(h,world().hours).diePenalty?' − 1 (mal-estar)':'')+' = '+(Math.max(0,draft.die-C.riskEffect(h,world().hours).diePenalty+h.grau+(h.recoveryBonus||0)))+' pontos. Distribua '+Math.min(Math.max(0,draft.die-C.riskEffect(h,world().hours).diePenalty+h.grau+(h.recoveryBonus||0)),Object.values(q.deficits).reduce((a,b)=>a+b,0))+' pontos.</p>'+C.stats.map(k=>'<label>'+labels[k]+' (faltam '+q.deficits[k]+')<input id="rec-'+k+'" type="number" min="0" max="'+q.deficits[k]+'" value="0"></label>').join('')+btn('recover-confirm','Confirmar recuperação',locked)+'</div>';
 }
 return '<p>Recuperação '+q.etapa+'/4 · '+(q.acoes?'1 ação':q.minutos+' min')+'</p>'+btn('recover-start-'+h.id,'Descansar e rolar d6',locked||!!draft||!Object.values(q.deficits).some(Boolean));
}
function intrusionPanel(w){
 const p=w.intrusionDraft;
 if(p){const actor=s.heroes.find(h=>h.id===p.actor);return '<section><h2>Intrusão do Mestre · decisão pendente</h2><p>'+esc(p.reason)+'</p><p>Personagem: '+esc(actor.nome)+'</p>'+field('xp-recipient','Compartilhar 1 XP com',s.heroes.filter(h=>h.id!==actor.id).map(h=>option(h.id,h.nome,'')).join(''))+btn('intrusion-accept','Aceitar e distribuir 2 XP',s.heroes.length<2)+' '+btn('intrusion-refuse','Recusar (1 XP)',actor.xp<1)+'</section>';}
 return '<section><h2>Intrusão do Mestre · adjudicação manual</h2><label>Complicação<textarea id="intrusion-reason" rows="2" maxlength="500" placeholder="Descreva a complicação oferecida pelo Mestre"></textarea></label>'+btn('intrusion-offer','Registrar oferta',!!s.pending||!!w.recoveryDraft||!hero()||s.heroes.length<2)+(s.heroes.length<2?'<p>Adicione outro personagem para distribuir o XP da intrusão.</p>':'')+'</section>';
}
let physicalRollPending=false,xpDecisionPending=false;
async function rollPhysical(sides,actorId=hero()?.id){if(physicalRollPending)throw Error('Rolagem em andamento.');const before=s,revision=generation;physicalRollPending=true;try{const value=await PhysicalDice.roll(sides,{palette:world().dicePalette||'cobre',material:world().diceMaterial||'metal',sound:world().diceSound!==false,actorName:s?.heroes.find(h=>h.id===actorId)?.nome||''});if(s!==before||generation!==revision)throw Error('A cena mudou; resultado descartado.');return value}finally{physicalRollPending=false}}
const die20=()=>rollPhysical(20);
// Pure engine preview on a cloned state: never persists or draws random numbers.
function xpChoice(best,eligible,sides=20,prefer='higher'){
 if(!eligible.length)return Promise.resolve(null);
 const d=document.createElement('dialog');d.style.cssText='width:min(90vw,400px);max-height:80vh;overflow:auto;background:var(--surface,#19242a);color:var(--ink,#eee);border:1px solid var(--edge,#8b8260);border-radius:12px;padding:16px';
 const h=document.createElement('h2');h.textContent='Resultado do d'+sides+': '+best;d.append(h);
 const p=document.createElement('p');p.textContent='Confirme o resultado ou gaste 1 XP para rolar novamente. Será mantido o '+(prefer==='lower'?'menor':'maior')+' valor.';d.append(p);
 return new Promise(resolve=>{
  let done=false;
  const finish=id=>{if(done)return;done=true;d.remove();resolve(id)};
  function add(label,id){const b=document.createElement('button');b.type='button';b.textContent=label;b.style.cssText='display:block;width:100%;margin:8px 0;padding:12px';b.onclick=()=>finish(id);d.append(b)}
  add('Manter '+best,null);
  for(const h of eligible)add('Repetir com 1 XP de '+h.nome+' ('+h.xp+' disponíveis)',h.id);
  d.addEventListener('cancel',e=>{e.preventDefault();finish(null)});
  d.addEventListener('close',()=>finish(null));
  document.body.append(d);
  try{d.showModal()}catch(e){d.remove();const h=eligible[0];resolve(confirm('D'+sides+' '+best+'. Gastar 1 XP de '+h.nome+' para repetir?')?h.id:null)}
 });
}
async function choosePhysical(sides=20,actor=hero().id,available=s,prefer='higher'){
 const base=s,rev=generation;
 const stable=()=>{if(s!==base||generation!==rev)throw Error('A cena mudou; rolagem descartada.')};
 const first=await rollPhysical(sides,actor);stable();let keptFaces=PhysicalDice.lastResult?.physicalFaces||[];
 const attempts=[];let selection=XpRoll.select(available,first,attempts,sides,prefer);
 while(prefer==='lower'?selection.best>1:selection.best<sides){
  const eligible=XpRoll.eligible(available,selection.spent).map(h=>({...h,xp:h.xp-(Object.hasOwn(selection.spent,h.id)?selection.spent[h.id]:0)})).sort((a,b)=>Number(b.id===actor)-Number(a.id===actor));
  if(!eligible.length)break;
  let payer;xpDecisionPending=true;
  try{payer=await xpChoice(selection.best,eligible,sides,prefer)}finally{xpDecisionPending=false}
  stable();if(!payer)break;
  let die;try{die=await rollPhysical(sides,actor)}catch(err){stable();status('Repetição cancelada; o resultado anterior permanece.');continue}
  stable();if(prefer==='lower'?die<selection.best:die>selection.best)keptFaces=PhysicalDice.lastResult?.physicalFaces||[];attempts.push({payer,die});selection=XpRoll.select(available,first,attempts,sides,prefer);
 }
 stable();return {...selection,physicalFaces:keptFaces};
}
async function physicalAction(execute){
 const base=s,preview=execute(1);if(preview.event.die===null)return preview;
 if(preview.reused)throw Error('Ação já confirmada.');
 const selection=await choosePhysical(20,preview.event.actor);return XpRoll.settle(base,execute(selection.best),selection);
}
async function physicalInitiative(){const base=s,available=clone(base),entries=[],selections=[];for(const h of base.heroes.filter(h=>base.present.includes(h.id)&&C.damageStage(h)<3)){
 const selection=await choosePhysical(20,h.id,available);entries.push([h.id,selection.best]);selections.push({actor:h.id,selection});for(const [id,cost] of Object.entries(selection.spent))available.heroes.find(x=>x.id===id).xp-=cost;
 }return {initiative:Object.fromEntries(entries),selections};}
let combatDraftFoes=[];
function tacticalSvg(c){
 if(!c.positions||!c.tactical2d)return '';
 const pts=Object.values(c.positions).filter(p=>p&&typeof p==='object');
 const xs=pts.map(p=>p.x),ys=pts.map(p=>p.y);
 const minX=Math.min(-6,...xs)-6,maxX=Math.max(12,...xs)+6,minY=Math.min(-6,...ys)-6,maxY=Math.max(9,...ys)+6;
 const w=Math.max(18,maxX-minX),h=Math.max(12,maxY-minY);
 const heroes=s.heroes.filter(x=>s.present.includes(x.id)&&C.damageStage(x)<3).map(x=>{const p=c.positions[x.id];return p?'<g><circle cx="'+p.x+'" cy="'+p.y+'" r="1.1" fill="#4aa878" stroke="#e9fff4" stroke-width="0.2"/>'+(MasterKernel.validPortrait(x.portrait)?'<defs><clipPath id="clip-'+esc(x.id)+'"><circle cx="'+p.x+'" cy="'+p.y+'" r="1"/></clipPath></defs><image href="'+esc(x.portrait)+'" x="'+(p.x-1)+'" y="'+(p.y-1)+'" width="2" height="2" clip-path="url(#clip-'+esc(x.id)+')" />':'')+'<text x="'+p.x+'" y="'+(p.y-1.4)+'" font-size="1.2" fill="#e9fff4" text-anchor="middle">'+esc(x.nome.slice(0,8))+'</text></g>':''}).join('');
 const foes=c.foes.filter(f=>f.hp>0).map(f=>{const p=c.positions[f.id];return p?'<g><circle cx="'+p.x+'" cy="'+p.y+'" r="1.1" fill="#c7524a" stroke="#fff0ef" stroke-width="0.2"/><text x="'+p.x+'" y="'+(p.y+2.2)+'" font-size="1.2" fill="#ffd9d6" text-anchor="middle">'+esc(f.name.slice(0,10))+' ('+f.hp+')</text></g>':''}).join('');
 return '<svg viewBox="'+minX+' '+minY+' '+w+' '+h+'" style="width:100%;max-height:220px;background:#101916;border:1px solid #273c37;border-radius:8px;margin:8px 0" role="img" aria-label="Mapa tático 2D (metros)">'+heroes+foes+'</svg>';
}
function posLabel(p){return typeof p==='object'?'('+p.x+', '+p.y+') m':p+' m'}
function combatPage(){
 const c=s.combat,w=world(),blocked=!!s.pending||!!w.recoveryDraft||!!w.intrusionDraft;
 if(!c?.active){
  const bestiaryOpts=globalThis.RulesCatalog?RulesCatalog.CREATURES.map(cr=>option(cr.id,cr.name+' · Nv '+cr.level+' · Vit '+cr.hp+' · Arm '+cr.armor,'')).join(''):'';
  const queued=combatDraftFoes.length?'<h3>Adversários escalados ('+combatDraftFoes.length+')</h3>'+combatDraftFoes.map((f,idx)=>'<p>'+esc(f.name)+' · Nv '+f.level+' · Vit '+f.maxHp+' · Arm '+f.armor+' '+btn('combat-rem-foe-'+idx,'Remover')+'</p>').join(''):'';
  return '<section><h1>Combate</h1><p>Encontro multiadversário · escolha do Bestiário Clássico (Cap. 15–16) ou cadastre manualmente.</p>'+(bestiaryOpts?field('combat-bestiary','Bestiário Clássico',bestiaryOpts)+btn('combat-add-bestiary','Adicionar criatura ao encontro'):'')+queued+'<details open><summary>Adversário manual</summary><label>Nome<input id="foe-name" value="Sentinela de exemplo" maxlength="80"></label><label>Nível<input id="foe-level" type="number" min="1" max="10" value="2"></label><label>Vitalidade<input id="foe-hp" type="number" min="1" value="6"></label><label>Armadura<input id="foe-armor" type="number" min="0" value="0"></label><label>Dano<input id="foe-damage" type="number" min="0" value="2"></label>'+field('foe-defense','Defesa exigida',C.stats.map(k=>option(k,labels[k],'velocidade')).join(''))+'<label>Posição inicial do adversário<input id="foe-position" type="number" value="0" min="-1000" max="1000"></label>'+field('foe-range','Alcance do adversário',['imediata','curta','longa'].map(v=>option(v,v,'imediata')).join(''))+btn('combat-add-manual','Adicionar à lista')+'</details><label><input id="combat-tactical" type="checkbox"> Usar posições táticas 1D (metros)</label><label><input id="combat-tactical-2d" type="checkbox"> Usar mapa tático 2D (3m/15m/30m)</label>'+btn('combat-start','Iniciar encontro e rolar iniciativa',blocked||!hero())+(c?'<p>Último encontro encerrado.</p>':'')+'</section>';
 }
 if(w.recoveryDraft){const recovering=s.heroes.find(h=>h.id===w.recoveryDraft.actor);return '<section><h1>Recuperação em combate</h1>'+recoveryPanel(recovering)+'</section>'}
 if(c.pendingSpecial){const p=c.pendingSpecial,f=c.foes.find(x=>x.id===p.foeId);return '<section><h1>Escolha do efeito especial</h1><p>'+esc(f.name)+' · D20 '+p.die+' · efeito conquistado no ataque.</p>'+btn('combat-eff-atordoar','Atordoar',blocked)+btn('combat-eff-empurrar','Empurrar',blocked||!c.positions)+btn('combat-eff-desarmar','Desarmar',blocked)+btn('combat-eff-dano-extra','Preferir dano adicional',blocked)+btn('combat-eff-narrativo','Registrar efeito narrativo',blocked)+'</section>'}
 const turn=c.order[c.index],isEnemy=turn==='inimigos',h=s.heroes.find(x=>x.id===turn),eqW=h?.equippedWeapon?C.weaponCatalog.find(g=>g.id===h.equippedWeapon):null,targets=c.foes.filter(f=>f.hp>0&&(!isEnemy||!c.actedFoes.includes(f.id))),living=s.heroes.filter(x=>s.present.includes(x.id)&&C.damageStage(x)<3);
 const eff=Array.from({length:7},(_,i)=>option(String(i),i,'0')).join('');
 const controls=field('combat-training','Treinamento',(isEnemy?option('auto','Pela ficha (automático)','auto'):'')+[[-1,'Inapto'],[0,'Normal'],[1,'Treinado'],[2,'Especializado']].map(([v,l])=>option(String(v),l,isEnemy?'auto':'0')).join(''))+field('combat-assets','Recursos auxiliares',[0,1,2].map(v=>option(String(v),v,'0')).join(''))+field('combat-effort','Esforço para reduzir dificuldade',eff);
 const moveHtml=c.positions?(c.tactical2d?'<label>Deslocamento X (m)<input id="combat-dx" type="number" value="3" min="-30" max="30"></label><label>Deslocamento Y (m)<input id="combat-dy" type="number" value="0" min="-30" max="30"></label>'+btn(isEnemy?'combat-enemy-move':'combat-move',isEnemy?'Mover adversário (2D)':'Mover herói (2D)',blocked):'<label>Deslocamento em metros<input id="combat-meters" type="number" value="'+(isEnemy?-3:3)+'" min="-30" max="30"></label>'+btn(isEnemy?'combat-enemy-move':'combat-move',isEnemy?'Mover adversário':'Mover herói',blocked)):'';
 return '<section><h1>Combate · rodada '+c.round+'</h1><p>Vez: '+esc(isEnemy?'Adversários':h.nome)+'</p><p>Iniciativa: '+c.order.map(k=>esc(k==='inimigos'?'Adversários':s.heroes.find(x=>x.id===k).nome)+' '+(k==='inimigos'?'':c.initiative[k])).join(' → ')+'</p>'+tacticalSvg(c)+c.foes.map(f=>'<article><h3>'+esc(f.name)+'</h3><p>Nível '+f.level+' · Vitalidade '+f.hp+'/'+f.maxHp+' · Armadura '+f.armor+(c.positions?' · posição '+posLabel(c.positions[f.id]):'')+(f.effects?.dazed?' · Atordoado':'')+(f.effects?.disarmed?' · Desarmado':'')+'</p></article>').join('')+living.map(x=>'<p>'+esc(x.nome)+' · '+C.damageStates[C.damageStage(x)]+' · '+C.stats.map(k=>labels[k]+' '+x.reservas[k].atual).join(' · ')+(c.positions?' · posição '+posLabel(c.positions[x.id]):'')+'</p>').join('')+'</section><section>'+field('combat-foe','Adversário',targets.map(f=>option(f.id,f.name,'')).join(''))+(isEnemy?field('combat-hero','Herói alvo',living.map(x=>option(x.id,x.nome,'')).join(''))+controls+btn('combat-defense','Rolar defesa',blocked)+moveHtml:field('combat-stat','Estatística',['potencia','velocidade'].map(k=>option(k,labels[k],'potencia')).join(''))+field('combat-weapon','Arma',[['desarmado','Desarmado (pela ficha)'],['leve','Leve (2)'],['media','Média (4)'],['pesada','Pesada (6)']].map(([v,l])=>option(v,l,eqW?.weaponClass||'media')).join(''))+(h.equippedWeapon?'<label><input id="combat-equipped" type="checkbox" checked> Usar '+esc(eqW?.nome||'arma equipada')+' (classe, alcance e munição automáticos)</label><label><input id="combat-manual-weapon" type="checkbox"> Confirmar seleção manual (ignorar arma equipada)</label>':'')+field('combat-range','Alcance da arma',['imediata','curta','longa'].map(v=>option(v,v,eqW?.range||'imediata')).join(''))+'<label><input id="combat-special" type="checkbox"> Em 19/20, escolher efeito especial em vez de dano adicional</label>'+controls+field('combat-damage-effort','Esforço para dano',eff)+btn('combat-attack','Rolar ataque',blocked||C.damageStage(h)>=2)+' '+btn('combat-pass','Passar turno',blocked)+(eqW?.capacity?btn('combat-reload','Recarregar arma',blocked):'')+moveHtml+'<div class="entry"><strong>Capacidades adquiridas</strong>'+C.ownedAbilities(h).filter(ab=>ab.kind==='acao').map(ab=>'<p>'+esc(ab.name)+' · '+esc(ab.summary||'')+' '+btn('use-ability-'+h.id+'~'+ab.id,C.abilityMode(ab)==='manual'?'Adjudicar uso':'Usar',blocked||C.damageStage(h)>=2)+'</p>').join('')+'</div>'+combatItems(h,blocked)+'<details><summary>Recuperação no turno</summary>'+recoveryPanel(h)+'</details><div class="row">'+btn('combat-negotiate','Negociar',blocked)+btn('combat-flee','Recuar',blocked)+'</div>')+btn('combat-end','Encerrar encontro por adjudicação',blocked)+'</section>';
}
function combatItems(h,blocked){const items=h.inventario.filter(i=>['cifra','artefato'].includes(i.tipo));if(!items.length)return '';return '<details><summary>Cifras e artefatos · '+items.length+'</summary><p>Ativar consome a ação deste turno. Efeitos de referência exigem adjudicação.</p>'+items.map(i=>{const periodic=i.tipo==='artefato'&&['daily','addition'].includes(C.artifactUseQuote(h,i.id).cadence);return '<div class="row"><span>'+esc(i.nome)+' × '+i.quantidade+'</span>'+btn((i.tipo==='cifra'?'use-':'use-art-')+h.id+'~'+i.id,periodic?'Avaliar fora do combate':'Ativar',blocked||periodic||C.damageStage(h)>=2)+'</div>'}).join('')+'</details>'}
function checkItemActor(h){if(!s.present.includes(h.id)||C.damageStage(h)>=2)throw Error('Herói indisponível para ativar item.');if(s.combat?.active&&s.combat.order[s.combat.index]!==h.id)throw Error('Não é a vez deste herói.');}
function gearPanel(h){
 const p=C.armorProfile(h),locked=!!s.pending||!!s.combat?.active||!!world().recoveryDraft||!!world().intrusionDraft||!s.present.includes(h.id)||C.damageStage(h)===3;
 const owned=h.inventario.filter(i=>i.tipo==='armadura'&&C.gearCatalog.some(g=>g.id===i.id));
 const shields=h.inventario.filter(i=>i.tipo==='escudo');
 const cyph=C.cypherRiskQuote(s,h),loss=C.cypherLossQuote(s,h),consequence=C.cypherConsequenceQuote(s,h),condition=C.riskEffect(h,world().hours);
 const conditionPanel=condition.active.length?'<p>Condição por cifras: dificuldade +'+condition.steps+' · penalidade nos dados '+condition.diePenalty+' · término em '+condition.active.map(x=>Math.max(0,x.until-world().hours).toFixed(1)+' h').join(', ')+'</p>':'';
 const consequencePanel=consequence?'<p><strong>Consequência pendente: '+esc(consequence.band.replaceAll('-',' '))+'</strong></p>'+(!consequence.valid?'<p>Inventário divergente; não será alterado.</p>':(['reacao','explosao'].includes(consequence.band)?consequence.entries.map(i=>'<label>'+esc(i.nome)+'<input type="number" id="riskloss-'+h.id+'-'+i.id+'" min="0" max="'+i.quantidade+'" value="0"></label>').join(''):'')+(consequence.band==='explosao'?'<p>Selecione apenas aliados a até 3 m:</p>'+s.heroes.filter(x=>x.id!==h.id&&s.present.includes(x.id)&&C.damageStage(x)<3).map(x=>'<label><input type="checkbox" id="risknear-'+h.id+'-'+x.id+'"> '+esc(x.nome)+'</label>').join(''):'')+(consequence.band==='consciencia'?'<label>Nome do dispositivo<input id="riskname-'+h.id+'" maxlength="120"></label><label>Poderes e personalidade<textarea id="riskeffect-'+h.id+'" maxlength="2000"></textarea></label>':'')+(consequence.dice?'<p>Rolar '+consequence.dice+'d6 para determinar a duração.</p>':'')+btn('cypher-consequence-'+h.id,'Confirmar consequência',locked)) : '';
 const lossPanel=loss?'<p><strong>Perda de cifras pendente · '+loss.count+' objeto(s)</strong></p>'+(!loss.valid?'<p>Inventário divergente: restaure a ficha anterior à perda; nenhuma remoção automática.</p>':loss.entries.map(i=>'<label>'+esc(i.nome)+' (até '+i.quantidade+')<input type="number" min="0" max="'+i.quantidade+'" id="loss-'+h.id+'-'+i.id+'" value="'+(loss.band==='perda-total'?i.quantidade:0)+'"></label>').join('')+btn('cypher-loss-'+h.id,'Confirmar perda de cifras',locked)) : '';
 const risk=cyph.overloaded?'<p>Risco diário: +'+cyph.modifier+' no d100. '+(cyph.checked?'Avaliado neste dia.':'Avaliação pendente.')+'</p>'+(!cyph.checked&&!cyph.unknown&&!loss&&!consequence?'<label>Ajuste de estabilidade (opcional, do mestre)<input type="number" id="riskadjust-'+h.id+'" min="'+(-20*cyph.excess)+'" max="0" step="10" value="0"></label>'+btn('cypher-risk-'+h.id,'Avaliar risco diário (d100)',locked):''):'';
 const classification=h.inventario.filter(i=>i.tipo==='cifra'&&!C.cypherKind(i)).map(i=>'<p>'+esc(i.nome)+' · tipo não identificado (contagem provisória)</p>'+btn('cypher-class-'+h.id+'~'+i.id+'~anoetica','Anoética',locked)+btn('cypher-class-'+h.id+'~'+i.id+'~ocultica','Ocúltica',locked)).join('');
 const catalogList=C.allCatalogGear();
 return '<details><summary>Equipamentos · Armadura '+p.total+(h.equippedShield?' · Escudo (+1 Vel def)':'')+'</summary><p>Vestida: '+esc(p.item||'nenhuma')+' · custo '+p.hour+' Potência/h · redução '+p.speed+' Velocidade. · Cifras: '+cyph.count+'/'+cyph.limit+(cyph.overloaded?' (SOBRECARGA!)':'')+' · '+cyph.items+' objeto(s)'+(cyph.unknown?' · '+cyph.unknown+' sem classificação':'')+'</p>'+conditionPanel+consequencePanel+lossPanel+risk+classification+field('gear-buy-'+h.id,'Equipamento e Tecnologia (catálogo)',catalogList.map(g=>option(g.id,(g.nome||g.name)+(g.quantity?' × '+g.quantity:'')+' · '+(g.price||0)+' shins','')).join(''))+btn('buy-gear-'+h.id,'Comprar',locked||h.shins===undefined)+btn('grant-gear-'+h.id,'Receber por adjudicação',locked)+field('gear-equip-'+h.id,'Vestir ou remover armadura',option('','Sem armadura',h.equippedArmor||'')+owned.map(i=>option(i.id,i.nome,h.equippedArmor||'')).join(''))+btn('equip-gear-'+h.id,'Aplicar armadura',locked)+field('shield-equip-'+h.id,'Escudo',option('','Sem escudo',h.equippedShield||'')+shields.map(i=>option(i.id,i.nome,h.equippedShield||'')).join(''))+btn('equip-shield-'+h.id,'Equipar escudo',locked)+field('weapon-equip-'+h.id,'Arma equipada',option('','Sem arma registrada',h.equippedWeapon||'')+h.inventario.filter(i=>i.tipo==='arma').map(i=>option(i.id,i.nome,h.equippedWeapon||'')).join(''))+btn('equip-weapon-'+h.id,'Equipar arma',locked)+(C.weaponCatalog.find(g=>g.id===h.equippedWeapon)?.capacity?btn('reload-weapon-'+h.id,'Recarregar fora de combate',locked):'')+(h.tipo==='Jack'&&h.creationStatus==='base'?'<p>Perícia flexível: '+esc(h.flexSkill?.day===Math.floor(world().hours/28)?h.flexSkill.name:'não escolhida hoje')+'</p><label>Tarefa diária<input id="flex-'+h.id+'" maxlength="80"></label>'+btn('flex-skill-'+h.id,'Escolher perícia do dia',locked||h.flexSkill?.day===Math.floor(world().hours/28)):'')+'</details>';
}
function progressPanel(h){
 const locked=!!s.pending||!!s.combat?.active||!!world().recoveryDraft||!!world().intrusionDraft||!s.present.includes(h.id)||C.damageStage(h)===3;
 const used=h.advancements||[];
 const kinds={reservas:'Reservas +4',margem:'Margem +1',esforco:'Esforço +1',pericia:'Treinamento', 'reducao-armadura':'Reduzir custo armadura', 'bonus-recuperacao':'Bônus recuperação +2', 'nova-capacidade':'Nova capacidade'};
 const available=C.advancementKinds.filter(k=>!used.includes(k));
 const focusObj=h.officialFocus&&globalThis.RulesCatalog?RulesCatalog.findFocus(h.officialFocus):null;
 const focusAbs=C.ownedAbilities(h).filter(ab=>ab.focusId);
 const typeAbs=C.ownedAbilities(h).filter(ab=>ab.tipo);
 const tierPanel=(['Glint','Seeker'].includes(h.tipo)||h.startingGearConfirmed)&&used.length===3&&h.grau<6?'<p>Ao alcançar o grau '+(h.grau+1)+', escolha a nova capacidade:</p>'+field('tier-new-'+h.id,'Nova capacidade do grau',option('','Escolher','')+C.tierOptions(h,h.grau+1).map(a=>option(a.id,a.name+' (grau '+a.tier+')','')).join(''))+field('tier-old-'+h.id,'Substituir capacidade anterior (opcional)',option('','Manter todas','')+typeAbs.filter(a=>!h.typeSkillChoices?.[a.id]).map(a=>option(a.id,a.name,'' )).join(''))+field('tier-replace-'+h.id,'Substituição de grau anterior',option('','Sem substituição','')+C.tierOptions(h,h.grau).map(a=>option(a.id,a.name+' (grau '+a.tier+')','')).join(''))+(h.tipo==='Jack'?'<label>Perícia adicional do Jack<input id="tier-skill-'+h.id+'"></label>':'')+['knowledge','physical','investigative'].map((k,i)=>'<label>'+['Perícias de Conhecimento','Perícias Físicas','Perícias Investigativas'][i]+' (separadas por ;)<input id="tier-skills-'+k+'-'+h.id+'"></label>').join(''):'';
 return '<details><summary>Ficha, capacidades e progressão · '+used.length+'/4</summary><p>Margens: '+C.stats.map(k=>labels[k]+' '+h.reservas[k].margem).join(' · ')+' · Esforço '+h.esforco+'</p><p>Shins: '+(h.shins??'não registrado')+' · Limite de cifras: '+(h.cypherLimit??'não registrado')+'</p><p>Perícias: '+esc(Object.entries(h.skills||{}).map(([k,v])=>k+' ('+({1:'treinado',2:'especializado','-1':'inapto',0:'normal'}[v])+')').join(', ')||'Não registradas')+'</p><p>Descritor: '+esc(h.descriptorApplied?h.descriptorApplied+' (efeitos aplicados) · '+h.descriptorManual:h.descritor||'não definido')+'</p><p>Foco: '+esc(focusObj?focusObj.name+' ('+focusObj.source+')':h.foco||'não definido')+'</p><p>Características: '+esc((h.typeFeatures||[]).join(' · '))+'</p>'+(focusAbs.length||typeAbs.length?'<div><strong>Capacidades disponíveis (Grau '+h.grau+'):</strong>'+[...focusAbs,...typeAbs].map(ab=>'<p>'+esc(ab.name)+' ('+(ab.costAmount?ab.costAmount+' '+ab.costStat:'facilitador')+') — '+esc(ab.summary||'')+' '+(ab.kind==='acao'?btn('use-ability-'+h.id+'~'+ab.id,C.abilityMode(ab)==='manual'?'Adjudicar uso':'Usar',locked):'<small>Facilitador · consultar efeito</small>')+'</p>').join('')+'</div>':'<p>Habilidades: '+esc((h.abilities||[]).join(' · ')||'Não registradas')+'</p>')+'<p>Benefícios adquiridos: '+esc(used.map(k=>kinds[k]).join(', ')||'nenhum')+'</p>'+tierPanel+field('adv-kind-'+h.id,'Benefício (4 XP)',available.map(k=>option(k,kinds[k],'')).join(''))+C.stats.map((k,i)=>'<label>Reservas +4 · '+labels[k]+'<input type="number" id="adv-'+h.id+'-'+k+'" min="0" max="4" value="'+(i===0?4:0)+'"></label>').join('')+field('adv-edge-'+h.id,'Aumentar Margem',C.stats.map(k=>option(k,labels[k],'intelecto')).join(''))+'<label>Perícia para treinamento<input id="adv-skill-'+h.id+'" maxlength="80"></label>'+field('adv-ability-'+h.id,'Nova capacidade (para o benefício Nova capacidade)',option('','Escolher capacidade','')+C.tierOptions(h,h.grau).map(a=>option(a.id,a.name+' (grau '+a.tier+')','')).join(''))+btn('advance-'+h.id,'Adquirir benefício',locked||h.xp<4||h.grau>=6)+' '+btn('export-hero-'+h.id,'Exportar ficha')+'</details>';
}
function party(){
 const others=s.heroes.filter(x=>s.present.includes(x.id));
 return '<section><h1>Grupo</h1>'+s.heroes.map(h=>{
  const peers=others.filter(x=>x.id!==h.id);
  const transferHtml=(peers.length&&h.inventario.length)?'<details><summary>Transferir item</summary>'+field('tr-to-'+h.id,'Destinatário',peers.map(p=>option(p.id,p.nome,'')).join(''))+field('tr-item-'+h.id,'Item',h.inventario.map(i=>option(i.id,i.nome+' (×'+i.quantidade+')','')).join(''))+btn('transfer-item-'+h.id,'Transferir 1 unidade',!!s.pending||!!s.combat?.active)+'</details>':'';
  return '<article><div class="hero-header">'+token(h)+'<small class="muted">'+esc(s.present.includes(h.id)?'Presente':'Ausente · ficha preservada')+'</small></div><p class="hero-meta">'+esc([h.descritor,h.tipo,h.foco].filter(Boolean).join(' · '))+' · Grau '+h.grau+' · XP '+h.xp+' · '+C.damageStates[C.damageStage(h)]+'</p>'+scenePools(h)+progressPanel(h)+gearPanel(h)+recoveryPanel(h)+field('mode-'+h.id,'Controle',C.modes.map(m=>option(m,modes[m],h.controle)).join(''))+'<label>Retrato<input type="file" data-portrait="'+esc(h.id)+'" accept="image/*"></label><div class="row">'+(window.AndroidMedia?btn('hero-portrait-import-'+h.id,'Importar da galeria',busy):'')+btn('hero-portrait-gen-'+h.id,'Gerar retrato',busy)+'</div><div class="row">'+btn('select-'+h.id,selected===h.id?'Em foco':'Assumir foco',!!s.pending||!s.present.includes(h.id),selected===h.id?'primary':'')+' '+btn('hero-presence-'+h.id,s.present.includes(h.id)?'Saiu da cena':'Retornou à cena',!!s.pending||!!s.combat?.active||selected===h.id||C.damageStage(h)>=3)+'</div><h3>Mochila</h3>'+ (h.inventario.map(i=>'<div class="row"><span>'+esc(i.nome)+' × '+i.quantidade+'</span> '+(i.tipo==='cifra'?btn('use-'+h.id+'~'+i.id,'Usar',!!s.pending||!s.present.includes(h.id)):i.tipo==='artefato'?btn('use-art-'+h.id+'~'+i.id,'Ativar',!!s.pending||!s.present.includes(h.id)):'')+'</div>').join('')||'<p class="muted">Vazia.</p>')+transferHtml+'</article>';
 }).join('')+'<h3>Novo companheiro</h3><label>Nome do companheiro<input id="companion" maxlength="60" placeholder="Nome"></label>'+creationForm('comp')+'<div class="row">'+btn('add','Adicionar companheiro',!!s.pending||!!s.combat?.active,'primary')+'</div><label>Importar ficha JSON<input id="hero-import" type="file" accept=".json,application/json"></label></section>';
}
function economyAndWorkshopPanel(w,locked){
 const h=hero();if(!h)return '';
 const eco=LivingWorld.localEconomy(s,w,C.allCatalogGear()||[]),buyOpts=eco.merchant.stock.map(g=>option(g.id,g.nome+' · '+g.price+' shins (×'+g.quantity+')','')).join('');
 const sellOpts=h.inventario.map(i=>option(i.id,i.nome+' (×'+i.quantidade+')','')).join('');
 const salvageOpts=h.inventario.filter(i=>['equipamento','arma','armadura','escudo'].includes(i.tipo)&&![h.equippedArmor,h.equippedWeapon,h.equippedShield].includes(i.id)&&h.loadedAmmo?.[i.id]===undefined).map(i=>option(i.id,i.nome,'')).join('');
 const hasComp=h.inventario.some(i=>i.id==='comp-sucata'&&i.quantidade>0);
 return '<section><h2>Comércio, Coleta e Oficina</h2><p>Shins de '+esc(h.nome)+': '+(h.shins??0)+' · Mercador: '+eco.merchant.shins+' shins · Sucata disponível: '+eco.node.remaining+' · Data: '+esc(LivingWorld.formatNinthWorldDate(w.hours))+'</p>'+field('trade-buy-id','Comprar suprimento',buyOpts)+btn('trade-buy','Comprar no mercado',locked||h.shins===undefined||!eco.merchant.stock.length)+(sellOpts?field('trade-sell-id','Vender item (1 shin)',sellOpts)+btn('trade-sell','Vender 1 unidade',locked):'')+'<div class="row">'+btn('world-forage','Coletar componentes locais',locked||!eco.node.remaining)+(salvageOpts?field('salvage-id','Equipamento para desmontar',salvageOpts)+btn('workshop-salvage','Desmontar equipamento',locked):'')+btn('workshop-craft','Oficina: Fabricar Tochas (1 sucata)',locked||!hasComp)+'</div></section>';
}
function livingPage(w){
 const locked=!!s.pending||!!s.combat?.active||!!w.recoveryDraft||!!w.intrusionDraft||busy;
 if(!w.atlasData)return sceneRosterPanel(w)+'<section><h1>Mundo Vivo</h1><p>'+esc(LivingWorld.formatNinthWorldDate(w.hours))+' · Importe uma região na aba Atlas para agenda regional e deslocamento de PNJs.</p>'+btn('map','Abrir atlas')+'</section>'+economyAndWorkshopPanel(w,locked);
 const l=w.living||LivingWorld.start(w.hours),m=mapFor(w),ctx=worldContext(w);
 const hexOptions=m.size<=150?Array.from(m,([k,h])=>option(k,k+' · '+h.name,w.pos)).join(''):'';
 const hexField=(id,label)=>hexOptions?field(id,label,hexOptions):'<label>'+esc(label)+' (q,r)<input id="'+id+'" maxlength="30" value="'+esc(w.pos)+'" placeholder="73,-24"></label>';
 const factionOptions=option('','Nenhuma','')+l.factions.map(f=>option(f.id,f.name,'')).join('');
 const npcOptions=option('','Selecione','')+l.npcs.map(n=>option(n.id,n.name,'')).join('');
 const local=ctx.npcs.map(n=>'<article><strong>'+esc(n.name)+'</strong> · '+esc(n.role)+'<p>'+esc(n.description)+'</p></article>').join('');
 const encounters=ctx.encounters.map(e=>'<article><strong>'+esc(e.title)+'</strong><p>'+esc(e.description)+'</p>'+btn('world-resolve-'+e.id,'Registrar desfecho',locked)+'</article>').join('');
 const history=ctx.events.map(e=>'<p>'+esc(e.title)+' · '+esc(e.outcome)+'</p>').join('');
 const eventKinds={rumor:'Boato',meeting:'Reunião',move:'Deslocamento de NPC',faction:'Mudança de influência',encounter:'Encontro',notice:'Acontecimento'};
 const agenda=l.agenda.slice().sort((a,b)=>a.at-b.at).map(e=>'<article><strong>'+esc(e.title)+'</strong><p>'+esc(e.kind)+' · '+esc(e.hex)+' · hora '+e.at+'</p>'+btn('world-cancel-'+e.id,'Cancelar agendamento',locked)+'</article>').join('');
 const factions=l.factions.map(f=>'<p>'+esc(f.name)+' · influência '+f.influence+' · '+esc(f.goal)+'</p>').join('');
 return '<section><h1>Mundo Vivo</h1><p>'+esc(LivingWorld.formatNinthWorldDate(w.hours)+' · '+weather(w)+' · '+place(w))+'</p><h2>Presentes neste hex</h2>'+(local||'<p>Nenhum NPC cadastrado presente.</p>')+'<h2>Encontros pendentes</h2>'+(encounters||'<p>Nenhum encontro local.</p>')+'<h2>Acontecimentos conhecidos</h2>'+(history||'<p>Nenhum registro local.</p>')+'<div class="row">'+btn('world-wait-1','Aguardar 1h',locked||l.pending.length>0)+btn('world-wait-6','Aguardar 6h',locked||l.pending.length>0)+btn('world-gen-encounter','Gerar encontro de bioma',locked||l.pending.length>0)+'</div></section>'+
 economyAndWorkshopPanel(w,locked)+sceneRosterPanel(w)+
 '<section><details><summary>Controles do Mestre · NPCs, facções e agenda</summary><p>Informações de bastidores; não são narradas automaticamente.</p><h2>Facções</h2>'+btn('world-load-factions','Carregar 6 facções canônicas (Cap. 14)',locked)+factions+'<label>Nome<input id="wf-name" maxlength="100"></label><label>Objetivo<textarea id="wf-goal" maxlength="500"></textarea></label>'+btn('world-faction','Cadastrar facção',locked)+'<h2>NPCs</h2><label>Nome<input id="wn-name" maxlength="100"></label><label>Papel<input id="wn-role" maxlength="100"></label><label>Descrição<textarea id="wn-desc" maxlength="500"></textarea></label>'+hexField('wn-hex','Local inicial')+field('wn-faction','Facção',factionOptions)+btn('world-npc','Cadastrar NPC',locked)+'<h2>Agenda regional</h2>'+agenda+field('we-kind','Tipo',Object.entries(eventKinds).map(([k,v])=>option(k,v,'notice')).join(''))+'<label>Horas a partir de agora<input id="we-delay" type="number" min="0.1" max="720" step="0.1" value="1"></label>'+hexField('we-hex','Local do evento')+'<label>Título<input id="we-title" maxlength="140"></label><label>Descrição<textarea id="we-desc" maxlength="600"></textarea></label>'+field('we-public','Visibilidade',option('yes','Público','yes')+option('no','Reservado ao Mestre','yes'))+field('we-npc','NPC (somente deslocamento)',npcOptions)+hexField('we-dest','Destino (somente deslocamento)')+field('we-faction','Facção (somente influência)',factionOptions)+'<label>Variação da influência<input id="we-delta" type="number" min="-3" max="3" value="1"></label>'+btn('world-event','Agendar acontecimento',locked)+'</details></section>';
}
let journalQuery='';
function journal(w){
 const q=journalQuery.trim().toLowerCase();
 const list=s.events.slice().reverse().filter(x=>!q||[x.text,x.description,x.nome,x.mission,x.where,x.scene].some(f=>String(f||'').toLowerCase().includes(q)));
 return '<section><details><summary>Despensa e inventário do grupo</summary>'+s.heroes.map(h=>'<article><strong>'+esc(h.nome)+'</strong> · '+h.shins+' shins'+h.inventario.map(i=>'<p>'+esc(i.nome)+' × '+i.quantidade+'</p>').join('')+'</article>').join('')+'</details></section><section><h1>Diário</h1><label>Buscar no diário<input id="journal-query" value="'+esc(journalQuery)+'" placeholder="filtrar por cena, NPC, item…"></label><div class="row">'+btn('journal-search','Filtrar')+' '+btn('journal-export-md','Exportar Markdown')+' '+btn('journal-export-txt','Exportar TXT')+'</div>'+list.map(x=>'<div class="entry"><small>'+esc([x.mission,x.where||x.scene,s.heroes.find(h=>h.id===x.actor)?.nome].join(' · '))+'</small><p>'+esc(x.text||x.description||x.nome)+(x.kind==='teste'?' · d20 '+(x.die??'automático')+' · custo '+x.cost:'')+'</p>'+(s.checkpoints?.[x.id]?btn('resume-'+x.id,'Retomar daqui',!!s.pending):'')+'</div>').join('')+'</section>';
}
function nextAdventureOptions(){return (globalThis.Adventures?Adventures.CATALOG.map(a=>option(a.id,a.title+(a.kind==='demo'?' (demonstração)':''),a.id==='ponte'?'ponte':'')):[]).join('')+bundledRegions().map((r,i)=>option('atlas-builtin-'+i,r.atlas.name,'')).join('')}
function hasConfiguredKey(){return Boolean(apiKey||window.AndroidGemini?.hasApiKey?.())}
function settingsPage(w){ const presetOpts=[['','Personalizado (digite abaixo)'],['gemini-3.8-flash','Gemini 3.8 Low (streaming SSE)'],['gemini-3.5-flash','Gemini 3.5 Flash'],['gemini-2.5-flash','Gemini 2.5 Flash']].map(([v,l])=>option(v,l,v===w.model?v:'')).join('');
 const keyStored=!!window.AndroidGemini?.hasApiKey?.();
 const keyPlaceholder=apiKey?'Chave em uso nesta sessão':keyStored?'Chave protegida salva no aparelho':'Opcional para ações livres e conversa';
 const diag=lastMasterDiagnostic;
 const diagHtml=diag?'<div class="entry"><small>Diagnóstico: origem='+esc(diag.origin)+' · pedido='+esc(diag.requestedModel||'-')+' · aceito='+esc(diag.acceptedModel||'-')+' · rota='+esc(diag.route||'-')+' · HTTP '+esc(diag.httpStatus??'-')+' · '+esc(diag.contentType||'-')+' · 1º trecho '+esc(diag.firstChunkMs??'-')+' ms / total '+esc(diag.totalMs??'-')+' ms · fim='+esc(diag.outcome||'-')+' · destino='+esc(diag.destination||'-')+(diag.error?' · erro: '+esc(diag.error):'')+'</small></div>':'';
 const nativeLogHtml=window.AndroidGemini?.getDiagnosticsTail?'<details><summary>Log de transporte Android (sem chave)</summary><pre style="white-space:pre-wrap;font-size:11px;max-height:220px;overflow:auto">'+esc(AndroidGemini.getDiagnosticsTail()||'Sem registros recentes.')+'</pre></details>':'';
 return '<section><h1>Mestre</h1>'+field('profile','Perfil de narração',['Imersivo','Direto'].map(x=>option(x,x,w.profile)).join(''))+field('model-preset','Configuração rápida de modelo',presetOpts)+'<label>Modelo Gemini<input id="model" value="'+esc(w.model)+'"></label><label><input id="stream-sse" type="checkbox"'+(w.stream!==false?' checked':'')+'> Streaming SSE em tempo real</label><label><input id="model-fallback" type="checkbox"'+(w.allowModelFallback?' checked':'')+'> Permitir fallback automático (3.5/2.5) apenas se o modelo escolhido falhar</label><label>Chave Gemini ('+(hasConfiguredKey()?'configurada':'ausente')+')<input type="password" id="key" autocomplete="off" placeholder="'+esc(keyPlaceholder)+'"></label><div class="row">'+btn('connect','Aplicar modelo e chave',false,'primary')+' '+btn('clear-key','Remover chave',!hasConfiguredKey())+'</div>'+(lastStreamMetrics?'<p class="muted"><small>Última chamada: '+esc(lastStreamMetrics.model)+' · thinking='+esc(lastStreamMetrics.thinkingLevel)+' · 1º trecho '+lastStreamMetrics.firstChunkMs+' ms / total '+lastStreamMetrics.totalMs+' ms</small></p>':'')+diagHtml+nativeLogHtml+'</section>'+appearancePage(w)+'<section><h2>Campanha</h2>'+field('next-adventure','Nova expedição com as mesmas fichas',nextAdventureOptions())+'<div class="row">'+btn('next','Iniciar expedição',!!s.pending||!!s.combat?.active)+' '+btn('camp-exit','Trocar campanha')+' '+btn('export','Exportar backup')+'</div>'+backupImport()+'</section>';}
function masterChat(w){return '<section><h2>Chat com o Mestre</h2>'+w.chat.slice(-12).map(x=>'<div class="entry"><small>'+esc(x.role)+'</small><p>'+esc(x.text)+'</p></div>').join('')+'<textarea id="question" aria-label="Pergunta" placeholder="Como funciona o Esforço?"></textarea><div class="row">'+btn('chat','Perguntar',busy,'primary')+'</div></section>'+intrusionPanel(w);}
function diceSettings(w){return '<section><h2>Dados manuais</h2><p class="muted">Rolagens físicas registradas no diário sem gastar reservas automaticamente.</p>'+field('dice-palette','Cor dos dados',['cobre','âmbar','marfim','rubi','esmeralda','safira','violeta','cinza'].map(x=>option(x,x,w.dicePalette||'cobre')).join(''))+field('dice-material','Material dos dados',['metal','pedra','obsidiana','cristal','vidro','osso','marfim','madeira','couro'].map(x=>option(x,x,w.diceMaterial||'metal')).join(''))+field('dice-sound','Som dos dados',[option('on','Ligado',w.diceSound===false?'off':'on'),option('off','Desligado',w.diceSound===false?'off':'on')].join(''))+'<div class="row">'+btn('dice-d20','Rolar d20',!!s.pending,'primary')+' '+btn('dice-d6','Rolar d6',!!s.pending)+' '+btn('dice-d100','Rolar d100',!!s.pending)+'</div></section>';}
function appearancePage(w){return '<section><h2>Aparência da mesa</h2>'+field('table-theme','Tema visual',option('default','Numenera original',w.theme||'default')+BraseiroThemes.palettes.map(p=>option(p.mode,p.code+' · '+p.name,w.theme)).join(''))+'<div class="theme-swatches">'+(BraseiroThemes.palettes.find(p=>p.mode===w.theme)?.colors||['#0d171e','#172630','#e1ba79','#eaeef1']).map(c=>'<span style="background:'+c+'" title="'+c+'"></span>').join('')+'</div></section>';}
function audioPage(w){ const engines=window.AndroidVoice?.getEngines?JSON.parse(AndroidVoice.getEngines()||'[]'):[];
 const activeEng=window.AndroidVoice?.getActiveEngine?AndroidVoice.getActiveEngine():'';
 const androidVoices=window.AndroidVoice?.getVoices?JSON.parse(AndroidVoice.getVoices()||'[]'):[];
 const voiceOpts=option('','Português do sistema',w.voice)+(androidVoices.length?androidVoices.map(v=>option(v,v,w.voice)).join(''):(window.speechSynthesis?.getVoices()||[]).map(v=>option(v.name,v.name,w.voice)).join(''));
return '<section><h2>Áudio e Voz (TTS)</h2>'+(window.AndroidVoice?.getVoiceStatus?'<p id="tts-status">'+esc(AndroidVoice.getVoiceStatus())+'</p>':'')+btn('tts-sample','Testar voz')+field('auto','Leitura após cada ação',[option('off','Desligada',w.auto?'on':'off'),option('on','Ligada',w.auto?'on':'off')].join(''))+(engines.length?field('tts-engine','Motor TTS Android / Kokoro',engines.map(e=>option(e.packageName,e.label+(e.kokoro?' ★':''),activeEng)).join(''))+btn('apply-tts-engine','Aplicar motor TTS'):'')+field('voice','Voz TTS / navegador',voiceOpts)+'<label>Velocidade da voz<input id="rate" type="range" min=".6" max="1.6" step=".1" value="'+w.rate+'"></label><label>Volume do ambiente<input type="range" id="volume" min="0" max="100" value="'+w.volume+'"></label>'+btn('sample','Ouvir ambiente')+' '+btn('ambient-stop','Parar ambiente')+'<h3>Biblioteca sonora original</h3><p>'+Object.keys(SoundLibrary.catalog).length+' referências do D&D · '+SoundLibrary.bundled().length+' gravações incluídas. Gravações adicionais podem ser importadas.</p><label>Importar gravações<input id="audio-files" type="file" multiple accept="audio/*,.m4a,.flac,.ogg,.wav,.mp3"></label><label>Buscar gravação local<input id="audio-query" placeholder="Nome ou tag"></label><div id="audio-results"></div>'+btn('audio-refresh','Buscar / atualizar biblioteca')+'</section>'+recordedAudio()+castVoicePanel(w,androidVoices.length?androidVoices:(window.speechSynthesis?.getVoices()||[]).map(v=>v.name));}
function desk(w){return settingsPage(w)+masterChat(w)+diceSettings(w)+audioPage(w);}
let ruleQuery='';
function rulesPage(){const entries=ruleQuery.trim()?RulesLibrary.search(ruleQuery,20):RulesLibrary.entries;return '<section><h1>Manuais</h1><p>Resumo local em português · Numenera clássico. Consulte a obra para detalhes.</p><label>Pesquisar regra<input id="rules-query" value="'+esc(ruleQuery)+'" placeholder="armadura, Esforço, cifra…"></label>'+btn('rules-search','Pesquisar')+'<p>'+entries.length+' verbete(s)</p>'+entries.map(e=>'<details><summary>'+esc(e.title)+'</summary><p>'+esc(e.summary)+'</p><small>'+esc(RulesLibrary.cite(e))+'</small></details>').join('')+'</section>'}
function render(){const theme=s?world().theme:'default';BraseiroThemes.apply(theme);if(window.AndroidTable&&window.Tabletop){const c=BraseiroThemes.colors(theme);AndroidTable.palette?.(JSON.stringify([c.bg,c.surface,c.control,c.gold,c.ink,c.dim,'#b65353','#55966a',c.bg,c.bg,c.edge,c.control,c.edge,c.dim]));const name=s?(Tabletop.aliases[tab]||tab):'Aventura';if(s&&!s.present.includes(selected))selected=s.present[0];try{app.innerHTML=s?(Tabletop.screens[name]||scene)(world()):opening();AndroidTable.screen(name,!!s);document.documentElement.classList.add('native-table');return}catch(err){document.documentElement.classList.remove('native-table');status('Falha ao abrir '+name+': '+err.message);tabs.innerHTML=['Aventura','Cena','Atlas','Grupo','Diário','Mestre'].map(t=>btn('tab-'+t,t)).join('');app.innerHTML='<section><h2>Não foi possível abrir esta tela</h2><p>'+esc(err.message)+'</p>'+btn('tab-Cena','Voltar à sessão')+' '+btn('tab-Aventura','Abrir aventura')+(s?btn('export','Exportar backup'):'')+'</section>';return}}
 tabs.innerHTML=s?['Cena','Combate','Atlas','Mundo Vivo','Grupo','Diário','Manuais','Mestre'].map(t=>btn('tab-'+t,t,false,t===tab?'on':'')).join(''):'';if(!s){app.innerHTML=opening();return}
 if(!livingHeroes().some(h=>h.id===selected))selected=livingHeroes()[0]?.id||'';const w=world();app.innerHTML=({Cena:scene,Combate:combatPage,Atlas:mapPage,'Mundo Vivo':livingPage,Grupo:party,'Diário':journal,Manuais:rulesPage,Mestre:desk,...window.Tabletop?.screens}[tab]||scene)(w)}

// A checkpoint must identify the exact atlas edition, not merely its region ID.
function atlasReference(a){
 const raw=JSON.stringify(a);let x=2166136261,y=0x9e3779b9;
 for(let i=0;i<raw.length;i++){const c=raw.charCodeAt(i);x=Math.imul(x^c,16777619);y=Math.imul(y^c,2246822519)}
 return {id:a.id,sha256:a.imageCalibration?.sha256||null,edition:raw.length.toString(36)+'-'+(x>>>0).toString(16)+'-'+(y>>>0).toString(16)};
}
function sameAtlas(a,ref){return !!a&&a.id===ref.id&&(a.imageCalibration?.sha256||null)===ref.sha256&&(!ref.edition||atlasReference(a).edition===ref.edition)}
function archiveDepartingAtlas(n){
 const old=s?.world?.atlasData,next=n.world?.atlasData;if(!old||s.id!==n.id||next&&JSON.stringify(old)===JSON.stringify(next))return;
 const ref=atlasReference(old),bundled=bundledRegions().some(r=>sameAtlas(r.atlas,ref));
 const checkpoints=Object.values(n.checkpoints||{}).filter(p=>p.world?.atlasRef&&sameAtlas(old,p.world.atlasRef));
 if(!checkpoints.length)return;
 for(const p of checkpoints)p.world.atlasRef=ref;
 const img=mapImage(s.world);if(!bundled||img&&!img.bundled){n.atlasArchive??={};if(!n.atlasArchive[ref.edition])n.atlasArchive[ref.edition]={atlas:old,...(img&&!img.bundled?{image:img}:{})}}
}
function pruneAtlasArchive(n){
 if(!n.atlasArchive)return;const refs=new Set(Object.values(n.checkpoints||{}).map(p=>p.world?.atlasRef?.edition).filter(Boolean));
 for(const key of Object.keys(n.atlasArchive))if(!refs.has(key)&&!n.atlasArchive[key].region)delete n.atlasArchive[key];
 if(!Object.keys(n.atlasArchive).length)delete n.atlasArchive;
}
function validateAtlasArchive(n){
 if(n.atlasArchive===undefined)return;
 const a=n.atlasArchive;if(!a||typeof a!=='object'||Array.isArray(a)||Object.keys(a).length>18)throw Error('Arquivo regional inválido.');
 for(const [key,entry] of Object.entries(a)){if(!entry?.atlas||atlasReference(entry.atlas).edition!==key)throw Error('Edição arquivada incompatível.');AtlasCore.load(entry.atlas);if(entry.image)validateBackupImage(entry.image);if(entry.region){const r=entry.region,w={...r,atlasData:entry.atlas};AtlasCore.validateWorld(w);validateLiving(w);if(r.living.pending.length||typeof r.scene!=='string'||!r.scene||(r.mission!==undefined&&!/^[a-zA-Z0-9_-]{1,100}$/.test(r.mission)))throw Error('Região arquivada inválida.');}}
}
function validateBackupImage(img){
 if(!/^data:image\/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+$/.test(img.data||'')||img.data.length>8*1024*1024||!img.cal||!Number.isInteger(img.cal.width)||!Number.isInteger(img.cal.height)||img.cal.width<=0||img.cal.height<=0||img.cal.width>12000||img.cal.height>12000||![img.cal.x,img.cal.y,img.cal.c,img.cal.d,img.cal.pixelsPer25Miles].every(Number.isFinite)||Math.hypot(img.cal.c,img.cal.d)<1||typeof img.cal.source!=='string')throw Error('Imagem cartográfica do backup inválida.');
}
function checkpoint(n){
 archiveDepartingAtlas(n);
 const {events,checkpoints,atlasArchive,...state}=n;
 const snap=clone(state);if(snap.world?.atlasData){snap.world.atlasRef=atlasReference(snap.world.atlasData);delete snap.world.atlasData}
 n.checkpoints={...(checkpoints||{}),[events.at(-1).id]:snap};
 const ids=Object.keys(n.checkpoints);while(ids.length>18||ids.length>1&&JSON.stringify(n.checkpoints).length>(n.world?.atlasData?650000:1800000))delete n.checkpoints[ids.shift()];
 pruneAtlasArchive(n);
}
function publish(n,line,{silent=false}={}){const xi=n.events.at(-1)?.xpInitiative;if(xi)line+=' · Iniciativa: '+xi.filter(x=>x.attempts.length).map(x=>x.actor+' '+x.first+' → '+x.best).join('; ')+'.';const xp=n.events.at(-1)?.xpRerolls;if(xp){line+=" · Repetição com XP: "+[xp.first,...xp.attempts.map(a=>a.die)].join(" → ")+"; mantido "+xp.kept+"."}const w=world(n);if(w.story?._combatVictoryFlag&&n.combat&&!n.combat.active&&n.combat.foes?.every(f=>f.hp===0)){w.story[w.story._combatVictoryFlag]=true;delete w.story._combatVictoryFlag}if(w.aid&&!MasterKernel.validAid(n,w,w.aid,w.aid.recipient))w.aid=null;if(s&&s.mission===n.mission&&s.world&&w.hours>s.world.hours){for(const h of n.heroes.filter(h=>n.present.includes(h.id))){const fatigue=C.armorElapsed(h,w.hours-s.world.hours);if(fatigue.cost||fatigue.unpaid)line+='\n'+h.nome+': desgaste de armadura '+fatigue.cost+' Potência.'+(fatigue.unpaid?' Custo excedente não pago: adjudicação do Mestre.':'')}}if(w.atlasData){if(!w.living)w.living=LivingWorld.start(w.hours);const result=LivingWorld.advance(w.living,mapFor(w),w.hours,w.pos);w.living=result.state;if(result.seen.length)line+='\n'+result.seen.map(e=>e.title+' — '+e.outcome).join('\n');if(w.living.pending.length)line+='\nHá encontro pendente no Mundo Vivo.'}w.line=line;w.proposal=null;const event=n.events.at(-1);event.text=line;event.where=place(w,n);event.hours=w.hours;checkpoint(n);commit(n);if(w.auto&&!silent)speak(line,w);if(w.volume)ambience(ambientProfile(w),w.volume).catch(()=>status('Toque em Ouvir ambiente para ativar o áudio.'))}
function narrate(line){const clean=String(line||'');return hero().nome+', '+(clean.startsWith('Vocês ')?'v'+clean.slice(1):clean)}
function note(line,mutate){let n=C.note(s,action(),line).state;if(mutate)mutate(world(n),n);publish(n,line)}
async function sceneNote(line,mutate){let n=C.note(s,action(),line).state;if(mutate)mutate(world(n),n);return publishScene(n,line,{intent:'Ação confirmada',arbitratedOutcome:line})}
async function publishScene(n,line,confirmed){
 if(hasConfiguredKey())return narrateConfirmed(n,line,{...confirmed,arbitratedOutcome:confirmed.arbitratedOutcome||line});
 publish(n,line);status('Narração local: configure a chave Gemini para narração remota.');
}
function prepare(description,stat,difficulty,training=null,kind='custom',outcomes=null){const w=world(),aid=w.aid;const assisted=MasterKernel.validAid(s,w,aid,hero().id);const a={...action(),description,move:kind,outcomes,task:{stat,dificuldade:difficulty,...(training===null?{taskCategory:description}:{pericia:training}),recursos:assisted?1:0,esforco:0}};commit(C.prepare(s,a))}
async function resolve(){let p=s.pending;if(!p)return;
 let {state:n,event}=await physicalAction(die=>C.confirm(s,p,die)),w=world(n),ok=event.success,kind=p.move||(p.description==='Examinar o emissor'?'inspect':'cross'),line;
 if(kind==='inspect'){if(ok)w.story.discovered=true;line=ok?'você alinha as placas. Uma cifra brilha no encaixe. No metal aparece o desenho da estação, um hex a leste.':'um clarão apaga a imagem. Por um instante, a luz corre para leste, na direção da estação.'}
 else if(kind==='cross'){if(ok)w.side=w.side==='oeste'?'leste':'oeste';line=ok?'você alcança a margem '+w.side+'. '+(npc(w,n)?'Iria espera junto ao arco.':'Do outro lado do vale, uma antena pisca.'):'você recua quando o piso perde a forma. Ainda está na margem '+w.side+'.'}
 else if(kind==='rescue'){if(ok)w.story.rescued=true;line=ok?'a comporta desliza. Teren cai sentado, ainda abraçado à bobina. “Avise a Iria. Vou desligar o transmissor antes de voltar.”':'o trinco cede só um dedo. Pela abertura, uma voz diz: “A lingueta fica embaixo!”';if(!ok)w.story.latch=true}
 else if(kind==='nav-hatch'){if(ok)w.story.navHatch=true;line=ok?'Entre as placas, você localiza uma escotilha.':'Você examina as placas, mas ainda não encontra a escotilha.'}
 else if(kind.startsWith('adv-')){const actDef=Adventures.getAdventure(MasterKernel.adventureKind(n,w))?.scenes?.[n.scene]?.actions?.find(x=>x.id===kind);if(ok&&actDef?.flag)w.story[actDef.flag]=true;line=ok?(actDef?.successText||'Ação concluída com sucesso.'):(actDef?.failureText||'A tentativa falha nesta cena.')}
 else if(['world-forage','workshop-salvage','workshop-craft'].includes(kind)){
  const key=LivingWorld.economyKey(n,w);if(p.outcomes?.local!==key)throw Error('A atividade não pertence ao local atual.');
  const idx=n.heroes.findIndex(h=>h.id===p.actor),h=n.heroes[idx],eco=clone(LivingWorld.localEconomy(n,w,C.allCatalogGear()||[]));w.economy??={};
  if(kind==='world-forage'){const r=LivingWorld.forageResource(eco.node,h,ok);eco.node=r.node;n.heroes[idx]=r.hero;w.hours+=1;line=ok?'você coleta 1× Sucata Numenera e guarda na mochila.':'você procura por uma hora, mas não consegue recuperar componentes.'}
  else if(kind==='workshop-salvage'){const r=LivingWorld.salvageItem(h,p.outcomes.itemId,ok);n.heroes[idx]=r.hero;w.hours+=1;line=ok?'você desmonta o equipamento e guarda 1× Sucata Numenera.':'você não consegue desmontar o equipamento; ele permanece na mochila.'}
  else {const r=LivingWorld.craftOrRepair(h,{mode:'fabricar',outputItem:{id:'tocha',nome:'Tochas (pacote)',tipo:'equipamento',quantidade:1},componentId:ok?'comp-sucata':null,componentCost:1,hours:2,success:ok});n.heroes[idx]=r.hero;w.hours+=2;line=ok?'você fabrica Tochas (pacote) usando 1× Sucata Numenera.':'você não consegue fabricar as tochas; a sucata permanece na mochila.'}
  w.economy[key]=eco;event.item=ok?(kind==='workshop-craft'?'tocha':'comp-sucata'):null;
 }
 else if(w.atlasData&&kind==='custom'&&!p.outcomes){let h=mapFor(w).get(w.pos);line=ok?'você reconhece o terreno de '+h.name+' e registra sua posição.':'você não consegue esclarecer o terreno; o grupo permanece no mesmo hex.'}
 else line=p.outcomes?.[ok?'success':'failure']||(ok?'você encontra uma passagem segura até o próximo marco.':'o caminho termina junto a uma fenda. Você retorna ao marco de partida.');
 if(p.task.recursos)w.aid=null; n.scene=!w.atlasData&&kind==='cross'&&w.pos==='0,0'?'margem-'+w.side:s.scene;await publishScene(n,narrate(line),{intent:p.description,result:{success:event.success,die:event.die,target:event.quote.alvo,cost:event.cost,stat:event.stat},arbitratedOutcome:line})}
function advice(w){if(w.atlasData)return 'Vou observar o terreno e registrar nosso caminho.';if(w.pos==='1,0'&&!w.story.rescued)return 'As batidas vêm de baixo. Vou escutar junto à dobradiça.';if(w.pos==='0,0')return 'Vou vigiar o intervalo entre as projeções enquanto você cuida do arco.';return 'Vou marcar nossa posição para podermos voltar pelo mesmo caminho.'}
function opinions(){
 const recipient=hero().id,evals=MasterKernel.PartyDirector.evaluateCompanions(s,world(),recipient);
 if(!evals.length)throw Error('Nenhum companheiro presente.');
 let n=clone(s),w=world(n),lines=[];
 if(w.aid&&!MasterKernel.validAid(n,w,w.aid,recipient))w.aid=null;
 if(w.proposal&&!MasterKernel.validAid(n,w,w.proposal,recipient,'curadoria'))w.proposal=null;
 for(const ev of evals){
  if(ev.mode==='jogador'){lines.push(ev.nome+' aguarda sua ação.');continue}
  if(w.aid||w.proposal){lines.push(ev.nome+' aguarda a decisão ou o apoio já oferecido.');continue}
  if(ev.mode==='curadoria'){w.proposal={...MasterKernel.aidStamp(n,w,ev.id,recipient),text:ev.nome+' propõe: “'+ev.opinion+'”'};lines.push(w.proposal.text);continue}
  if(ev.mode==='mestre'){
   const result=C.note(n,N.action(n,uid(),ev.id),ev.nome+' — “'+ev.opinion+'”');n=result.state;w=world(n);n.events.at(-1).where=place(w,n);w.aid=MasterKernel.aidStamp(n,w,ev.id,recipient);lines.push(result.event.text);
  }
 }
 w.line=lines.join('\n');commit(n);if(w.auto)speak(w.line,w);
}
function localChat(q){const w=world(),ctx=MasterKernel.sceneContext(s,w);
 if(/onde (?:estamos|estou|fica)|quem (?:está|esta|estão|tem)|quantas pessoas|quantos (?:npc|personagens)|horas|horário|clima|presentes|objetivo|local atual|poi/i.test(q)&&MasterKernel.classifyIntent(q).channel!=='CONSULTA_REGRA'){
  let pois='';if(w.atlasData){let h=mapFor(w).get(w.pos);pois=' · POIs registrados: '+(h.pois.filter(p=>(w.discoveredPois||[]).includes(p.id)).map(p=>p.name).join(', ')||'nenhum')}
  return place(w)+', '+time(w)+', '+weather(w)+pois+'. Presentes: '+(ctx.npcs.join(', ')||'nenhum NPC cadastrado')+'. Objetivo: '+ctx.objective;
 }
 return RulesLibrary.answer(q)||'';
}
function isModel38Text(m){const x=String(m||'').toLowerCase().replace(/^models\//,'').trim();return x.includes('3.8')&&!x.includes('tts')&&!x.includes('audio')&&!x.includes('image')}
let lastStreamMetrics=null,lastMasterDiagnostic=null,activeMasterRequest=null,liveNarration='',masterDraft='',nativeGeminiSeq=0;
function cancelMaster(){if(activeMasterRequest){activeMasterRequest.abort('cancelled');hush();return true}return false}
function orderedGeminiModels(preferred,allowFallback=false){const list=[],seen=new Set(),pool=allowFallback?[preferred,'gemini-3.5-flash-lite','gemini-2.5-flash']:[preferred];for(const raw of pool){const m=String(raw||'').replace(/^models\//,'').trim();if(m&&!seen.has(m)){seen.add(m);list.push(m)}}return list}
function formatGeminiHttpError(candidate,status,errText){
 const detail=String(errText||'').trim().slice(0,180);
 if(status===401||status===403)return 'Chave Gemini inválida ou sem permissão para '+candidate+' (HTTP '+status+').'+(detail?' '+detail:'');
 if(status===404)return 'Modelo '+candidate+' não encontrado ou indisponível nesta chave/região (HTTP 404). Verifique o nome do modelo ou ative o fallback explícito.';
 if(status===429)return 'Limite de cota/requisições do Gemini atingido para '+candidate+' (HTTP 429). Aguarde ou ajuste o modelo.';
 return 'Gemini ('+candidate+') HTTP '+status+(detail?': '+detail:'. Confira modelo e chave.');
}
function normalizeStatName(raw){
 const norm=String(raw||'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase().trim();
 return C.stats.includes(norm)?norm:'';
}
async function remote(input,chat,{narrative=false}={}){
 const w=world(),turn=generation,rev=s.rev,requestedModel=String(w.model||'gemini-2.5-flash').replace(/^models\//,'').trim()||'gemini-2.5-flash',allowFallback=!!w.allowModelFallback;
 const tabLabel=window.AndroidTable?'Config':'Mestre';
 if(!hasConfiguredKey()){
  lastMasterDiagnostic={origin:'local',requestedModel,acceptedModel:'-',route:'-',httpStatus:0,contentType:'-',firstChunkMs:0,totalMs:0,outcome:'missing_key',destination:narrative?'#result':chat?'chat':'pending',error:'Chave Gemini ausente'};
  throw Error('Configure a chave Gemini na aba '+tabLabel+' para interpretar essa entrada livre.');
 }
 const presentNpcsList=MasterKernel.presentNpcs(s,w).map(x=>x.name).join(', ')||'nenhum';
 const h=hero();if(!h)throw Error('Não há herói vivo presente para o Mestre conduzir.');
 const baseGuard=globalThis.MasterKernel?MasterKernel.NarrativeGuardService.buildSystemInstruction(w.profile,{presentHeroes:s.heroes.filter(x=>s.present.includes(x.id)).map(x=>x.nome).join(', '),armor:C.armorProfile(h).item||'roupas de viagem',presentNpcs:presentNpcsList}):'';
 const decision=!chat&&!narrative,spoken=narrative||decision;const instruction=baseGuard+'\n'+(narrative?'Narre em texto simples exclusivamente a ação e o resultado mecânico já confirmados. Dirija-se aos heróis presentes; não altere inventário, posição, XP ou resultados. Não escreva JSON, cabeçalhos, instruções, cálculos ou comentários técnicos. Para fala direta de personagem presente use Nome: “Fala.” em parágrafo separado, sem misturar narrador dentro das aspas. ':chat?'Responda apenas à dúvida fora da cena, em texto simples, sem avançar o jogo.': 'Responda em texto simples. Primeira linha obrigatória: FALA quando não houver teste. A partir da segunda linha, escreva apenas narração em português brasileiro. Se houver incerteza com consequência, use exatamente quatro linhas: TESTE|potencia (ou velocidade ou intelecto)|dificuldade inteira de 0 a 10; TENTATIVA: descrição; SUCESSO: consequência possível; FALHA: consequência possível. Substitua os pontos de decisão por valores reais, sem ponto e vírgula. Não escreva JSON, Markdown ou cercas de código. Nunca conceda itens, XP, viagens ou presença de PNJs por texto.');
 const payload={rules:globalThis.NumeneraLocalRules?.context(input)||RulesLibrary.search(input,4).map(e=>({title:e.title,summary:e.summary,source:RulesLibrary.cite(e)})),livingWorld:worldContext(w),atlas:w.atlasData?{name:w.atlasData.name,hex:w.pos,terrain:mapFor(w).get(w.pos).terrain,pois:AtlasCore.visiblePois(mapFor(w).get(w.pos),w),neighbors:AtlasCore.neighbors(mapFor(w),w.pos).map(k=>({hex:k,name:mapFor(w).get(k).name}))}:null,place:place(w),hour:time(w),weather:weather(w),presentNpcs:MasterKernel.presentNpcs(s,w).map(({id,name,role,description})=>({id,name,role,description})),hero:h.nome,present:s.heroes.filter(x=>s.present.includes(x.id)).map(x=>x.nome),story:w.story,current:w.line||intro(w),recent:s.events.filter(e=>e.mission===s.mission).slice(-8).map(e=>({text:e.text||e.description,confirmedOutcome:e.confirmedOutcome,kind:e.kind,success:e.success,die:e.die,cost:e.cost})),input};
 const useStream=w.stream!==false;
 if(activeMasterRequest)throw Error('Já existe uma resposta em andamento.');
 const controller=new AbortController();activeMasterRequest=controller;
 let idleTimer,hardTimer,succeeded=false;
 const resetIdle=()=>{clearTimeout(idleTimer);idleTimer=setTimeout(()=>controller.abort('idle'),60000)};
 hardTimer=setTimeout(()=>controller.abort('total'),240000);resetIdle();
 busy=true;liveNarration='';render();if(spoken&&w.auto)hush();const speechToken=voiceEpoch;status('O Mestre está respondendo…');
 const t0=performance.now();lastMasterDiagnostic=null;
 const destLabel=narrative?'#result + diário':chat?'chat':'adjudicação/pending';
 const baseBody={systemInstruction:{parts:[{text:instruction}]},contents:[{role:'user',parts:[{text:JSON.stringify(payload)}]}],generationConfig:{responseMimeType:'text/plain',...(isModel38Text(requestedModel)?{thinkingConfig:{thinkingLevel:'LOW'}}:{})}};let sawNarrative=false;
 const router=CastSpeech.createRouter(currentCast(s,w));
 const speechBatch=window.braseiroCreateSpeechBatch?.(w);
 const safeSentence=sentence=>{const clean=MasterKernel.NarrativeGuardService.sanitize(sentence);if(clean&&MasterKernel.NarrativeGuardService.validate(clean).valid){const speech=router.route(clean);if(speechBatch)speechBatch.push(speech.text,speech.speaker);else speakStreamChunk(speech.text,w,speech.speaker)}};
 // Render and speak only visible fiction; never leak test outcomes or control lines.
 let visibleLen=0,speechBuf='';
 function consumeVisible(full){if(!spoken)return false;if(narrative&&/^\s*[\[{]/.test(full))throw Error('O Mestre devolveu dados estruturados em vez de narração.');const visible=decision?StreamText.decisionVisible(full):full;if(!visible)return false;const delta=visible.slice(visibleLen);visibleLen=visible.length;if(!delta)return false;if(delta.trim())sawNarrative=true;liveNarration=MasterKernel.NarrativeGuardService.sanitize(visible);if(get('result'))get('result').textContent=liveNarration;if(w.auto&&speechToken===voiceEpoch){speechBuf+=delta;const chunks=StreamText.takeSentences(speechBuf);speechBuf=chunks.rest;for(const sentence of chunks.sentences)safeSentence(sentence)}return true;}
 function flushVisible(){if(spoken&&w.auto&&speechToken===voiceEpoch){if(speechBuf.trim())safeSentence(speechBuf);speechBatch?.flush()}speechBuf='';}
 try{
  let words='',acceptedModel=requestedModel,routeUsed=useStream?'sse':'direct',httpStatus=200,contentType=useStream?'text/event-stream':'application/json',firstChunkMs=null;
  if(typeof window.AndroidGemini?.requestText==='function'){
   const reqId='gem-'+(++nativeGeminiSeq)+'-'+Date.now();
   controller.signal.addEventListener('abort',()=>{try{window.AndroidGemini.cancel(reqId)}catch(_){}});
   const res=await new Promise((resolve,reject)=>{

    const finish=(err,val)=>{if(window.onAndroidGeminiEvent===onEv)window.onAndroidGeminiEvent=null;err?reject(err):resolve(val)};
    const onAbort=()=>{
     if(controller.signal.reason==='cancelled')finish(Error('Resposta cancelada.'));
     else if(controller.signal.reason==='idle')finish(Error('O provedor ficou 60 segundos sem enviar dados.'));
     else if(controller.signal.reason==='total')finish(Error('Tempo máximo de resposta excedido.'));
     else finish(Error('Resposta anterior descartada.'));
    };
    controller.signal.addEventListener('abort',onAbort,{once:true});
    function onEv(raw){
     let ev;try{ev=typeof raw==='string'?JSON.parse(raw):raw}catch(_){return}
     if(!ev||ev.id!==reqId)return;
     if(turn!==generation||!s||s.rev!==rev){controller.abort('stale');return}
     resetIdle();
     if(ev.kind==='partial'){try{consumeVisible(String(ev.text||''))}catch(err){finish(err);controller.abort('invalid')}return;}
     if(ev.kind==='complete'){try{if(useStream&&ev.route!=='direct'){consumeVisible(String(ev.text||''));flushVisible()}finish(null,ev)}catch(err){finish(err)}return;}
     if(ev.kind==='error'){
      lastMasterDiagnostic={origin:'remoto',requestedModel:ev.requestedModel||requestedModel,acceptedModel:ev.acceptedModel||requestedModel,route:ev.route||routeUsed,httpStatus:ev.httpStatus||0,contentType:ev.contentType||'',firstChunkMs:null,totalMs:Math.round(performance.now()-t0),outcome:ev.reason||'error',destination:destLabel,error:ev.message||'Erro remoto'};
      finish(Error(ev.message||'Erro remoto do provedor.'));
     }
    }
    window.onAndroidGeminiEvent=onEv;
    window.AndroidGemini.requestText(JSON.stringify({id:reqId,apiKey,model:requestedModel,allowFallback,stream:useStream,emitPartial:spoken,body:baseBody}));
   });
   words=String(res.text||'');
   acceptedModel=res.acceptedModel||requestedModel;
   routeUsed=res.route||routeUsed;
   httpStatus=res.httpStatus||200;
   contentType=res.contentType||contentType;
   firstChunkMs=res.firstChunkMs??Math.round(performance.now()-t0);
  }else{
   const candidates=orderedGeminiModels(requestedModel,allowFallback);
   const errors=[];let resolved=null;
   const runFetchAttempt=async (candidate,streamMode)=>{
    const genConfig={responseMimeType:'text/plain'};
    if(isModel38Text(candidate))genConfig.thinkingConfig={thinkingLevel:'LOW'};
    const endpoint='https://generativelanguage.googleapis.com/v1beta/models/'+encodeURIComponent(candidate)+':'+(streamMode?'streamGenerateContent?alt=sse':'generateContent');
    const response=await fetch(endpoint,{method:'POST',headers:{'Content-Type':'application/json','Accept':streamMode?'text/event-stream':'application/json','x-goog-api-key':apiKey},body:JSON.stringify({systemInstruction:baseBody.systemInstruction,contents:baseBody.contents,generationConfig:genConfig}),signal:controller.signal});
    const ct=response.headers?.get?.('content-type')||'';
    if(!response.ok){const errText=await response.text().catch(()=>'');const err=Error(formatGeminiHttpError(candidate,response.status,errText));err.httpStatus=response.status;err.contentType=ct;throw err}
    let out='',fm=null,emitted=false;
    const isSse=ct.includes('text/event-stream');
    if(streamMode&&isSse&&response.body&&typeof response.body.getReader==='function'){
     const reader=response.body.getReader(),dec=new TextDecoder();
     const current=()=>{if(turn!==generation||!s||s.rev!==rev){controller.abort('stale');throw Error('A mesa mudou durante a resposta.')}if(controller.signal.aborted)throw Error('Resposta interrompida.')};
     const parser=StreamText.createSseParser(chunk=>{
      current();if(chunk.error)throw Error(String(chunk.error.message||'Erro do provedor'));
      const candidateObj=chunk.candidates?.[0],piece=(candidateObj?.content?.parts||[]).filter(x=>!x.thought).map(x=>x.text||'').join('');
      StreamText.checkProviderChunk(chunk);
      if(!piece)return;if(fm===null)fm=Math.round(performance.now()-t0);out+=piece;
      if(out.length>60000)throw Error('Resposta do Mestre excede o limite.');
      if(consumeVisible(out))emitted=true;
     });
     try{while(true){const {done,value}=await reader.read();current();if(done)break;resetIdle();parser.push(dec.decode(value,{stream:true}))}parser.push(dec.decode());parser.end();
      flushVisible();
     }catch(err){err.emitted=emitted;throw err}finally{await reader.cancel().catch(()=>{});reader.releaseLock()}
     return {words:out,route:'sse',httpStatus:response.status||200,contentType:ct,firstChunkMs:fm};
    }
    if(streamMode){const e=Error('O provedor não retornou um fluxo SSE. Confira o modelo e a configuração.');e.httpStatus=response.status||200;e.contentType=ct;e.nonSse=true;throw e}
    const data=await response.json();
    if(turn!==generation||!s||s.rev!==rev)throw Error('A mesa mudou durante a resposta. A resposta anterior foi descartada.');
    StreamText.checkProviderChunk(data);
    out=(data.candidates?.[0]?.content?.parts||[]).filter(x=>!x.thought).map(x=>x.text||'').join('').trim();
    fm=Math.round(performance.now()-t0);
    return {words:out,route:'direct',httpStatus:response.status||200,contentType:ct,firstChunkMs:fm};
   };
   for(const candidate of candidates){
    if(controller.signal.aborted)break;
    try{resolved=await runFetchAttempt(candidate,useStream);acceptedModel=candidate;break}
    catch(err){
     if(controller.signal.aborted||err.emitted)throw err;
     const st=err.httpStatus||0;
     errors.push(err.message);
     if(st===401||st===403)throw err;
     if(useStream&&(err.nonSse||st===400||st===404)){
      try{resolved=await runFetchAttempt(candidate,false);acceptedModel=candidate;break}
      catch(altErr){if(controller.signal.aborted)throw altErr;errors.push(altErr.message);if(altErr.httpStatus===401||altErr.httpStatus===403)throw altErr}
     }
    }
   }
   if(!resolved){
    lastMasterDiagnostic={origin:'remoto',requestedModel,acceptedModel,route:routeUsed,httpStatus:0,contentType:'',firstChunkMs:null,totalMs:Math.round(performance.now()-t0),outcome:'failed',destination:destLabel,error:errors[0]||'Falha remota'};
    throw Error(errors[0]||'Nenhuma rota remota concluiu a resposta.');
   }
   words=resolved.words;routeUsed=resolved.route;httpStatus=resolved.httpStatus;contentType=resolved.contentType;firstChunkMs=resolved.firstChunkMs;
  }
  if(turn!==generation||!s||s.rev!==rev)throw Error('A mesa mudou durante a resposta.');
  words=words.trim();if(words.length>60000)throw Error('Resposta do Mestre excede o limite.');
  if((narrative||chat)&&/^\s*[\[{]/.test(words))throw Error('O Mestre devolveu dados estruturados em vez de texto.');
  const totalMs=Math.round(performance.now()-t0);
  lastStreamMetrics={model:acceptedModel,requestedModel,thinkingLevel:isModel38Text(acceptedModel)?'LOW':'default',stream:routeUsed==='sse',firstChunkMs,totalMs};
  if(!words)throw Error('O Mestre devolveu uma resposta vazia.');
  lastMasterDiagnostic={origin:'remoto',requestedModel,acceptedModel,route:routeUsed,httpStatus,contentType,firstChunkMs,totalMs,outcome:'ok',destination:destLabel,error:''};
  succeeded=true;
  return words;
 }catch(err){
  if(spoken)hush();
  const finalErr=controller.signal.aborted?Error(controller.signal.reason==='cancelled'?'Resposta cancelada.':controller.signal.reason==='idle'?'O provedor ficou 60 segundos sem enviar dados.':controller.signal.reason==='total'?'Tempo máximo de resposta excedido.':'Resposta anterior descartada.'):err;
  if(!lastMasterDiagnostic||lastMasterDiagnostic.outcome==='ok'){
   lastMasterDiagnostic={origin:'remoto',requestedModel,acceptedModel:requestedModel,route:useStream?'sse':'direct',httpStatus:err.httpStatus||0,contentType:err.contentType||'',firstChunkMs:null,totalMs:Math.round(performance.now()-t0),outcome:controller.signal.aborted?(controller.signal.reason||'cancelled'):'error',destination:destLabel,error:finalErr.message};
  }
  finalErr.partialNarrative=sawNarrative;throw finalErr;
 }finally{clearTimeout(idleTimer);clearTimeout(hardTimer);if(activeMasterRequest===controller){activeMasterRequest=null;busy=false;liveNarration='';render();if(succeeded)status('')}}
}
async function narrateConfirmed(n,fallback,confirmed){
 const eventId=n.events.at(-1).id;world(n).pendingNarration={eventId,fallback};n.events.at(-1).confirmedOutcome=fallback;publish(n,fallback,{silent:true});
 return renarrateCurrent(eventId,fallback,confirmed);
}
async function renarrateCurrent(eventId,fallback,confirmed){
 const originalEvent=s.events.find(e=>e.id===eventId),committedText=originalEvent.text;const mechanicalSuffix=originalEvent.narrationSuffix??(committedText.startsWith(fallback)?committedText.slice(fallback.length):'');
 const identity={id:s.id,mission:s.mission,scene:s.scene,rev:s.rev,generation};
 const stillCurrent=()=>s&&s.id===identity.id&&s.mission===identity.mission&&s.scene===identity.scene&&s.rev===identity.rev&&generation===identity.generation;
 try{const words=await remote(JSON.stringify(confirmed),false,{narrative:true});if(!stillCurrent())return;
 const clean=MasterKernel.NarrativeGuardService.sanitize(words);if(!clean||!MasterKernel.NarrativeGuardService.validate(clean).valid)throw Error('Narração inválida.');
 const updated=clone(s);world(updated).line=clean+mechanicalSuffix;delete world(updated).pendingNarration;const ev=updated.events.find(e=>e.id===eventId);ev.confirmedOutcome=ev.confirmedOutcome||fallback;ev.narrationSuffix=mechanicalSuffix;ev.text=clean+mechanicalSuffix;checkpoint(updated);commit(updated);if(world().auto&&!lastStreamMetrics?.stream)speak(clean,world());
 }catch(err){if(!stillCurrent())return;const updated=clone(s);world(updated).line=committedText;delete world(updated).pendingNarration;updated.events.find(e=>e.id===eventId).text=committedText;checkpoint(updated);commit(updated);status('Narração remota indisponível. Resultado preservado: '+err.message);if(world().auto&&!err.partialNarrative&&err.message!=='Resposta cancelada.')speak(committedText,world());}
}
async function free(input){
 const w=world(),t=input.trim();if(!t)throw Error('Escreva sua ação.');
 if(globalThis.MasterKernel){
  const cls=MasterKernel.classifyIntent(t);
  if(cls.channel==='CONSULTA_REGRA'){
   const ans=localChat(t)||RulesLibrary.answer(t)||'Consulte a aba Manuais para detalhes da regra.';
   lastMasterDiagnostic={origin:'local',requestedModel:'-',acceptedModel:'-',route:'local-rules',httpStatus:0,contentType:'text/plain',firstChunkMs:0,totalMs:0,outcome:'ok',destination:'chat (regra)',error:''};
   const n=clone(s);world(n).chat.push({role:'Jogador',text:t},{role:'Mestre (regra)',text:ans});tab=window.AndroidTable?'Mestre IA':'Mestre';commit(n);status('Consulta de regra respondida sem avançar o turno.');return;
  }
 }
 if(s.pending||s.combat?.active||w.recoveryDraft||w.intrusionDraft)throw Error('Conclua a decisão pendente antes de declarar outra ação.');
 const local=MasterKernel.localAction(t);
 if(local){
  lastMasterDiagnostic={origin:'local',requestedModel:'-',acceptedModel:'-',route:'local-action',httpStatus:0,contentType:'text/plain',firstChunkMs:0,totalMs:0,outcome:'ok',destination:local.action,error:''};
  if(local.action==='travel'){if(!w.atlasData)throw Error('Abra o Atlas para escolher um destino.');const m=mapFor(w);if(!m.get(local.hex)?.passable||!AtlasCore.fogVisible(m,w,local.hex))throw Error('Destino inexistente, bloqueado ou fora da área revelada.');pick=local.hex;return handle('travel')}
  if(local.action==='survey'){if(!available(w).some(([k])=>k==='survey'))throw Error('Reconhecimento indisponível nesta cena.');return handle('survey')}
  return handle(local.action);
 }
 const known=available(w);let match=known.find(([key,label])=>label.toLowerCase()===t.toLowerCase());
 if(!match){const patterns={inspect:/examin|investig.*emissor/i,cross:/atravess|cruzar/i,ask:/(?:pergunt|convers|fal[oa]r? com).*(?:iria|teren|sela)/i,collect:/recolh|pegar.*cifra/i,rescue:/abrir.*comporta/i,finish:/avisar.*iria|contar.*iria/i};match=known.find(([k])=>patterns[k]?.test(t)&&(k!=='ask'||MasterKernel.presentNpcs(s,w).some(n=>t.toLowerCase().includes(n.name.toLowerCase()))))}
 if(match){lastMasterDiagnostic={origin:'local',requestedModel:'-',acceptedModel:'-',route:'local-suggestion',httpStatus:0,contentType:'text/plain',firstChunkMs:0,totalMs:0,outcome:'ok',destination:match[0],error:''};return handle(match[0]);}
 if(/^(?:clima|que horas|como est[aá] o tempo)[?!.\s]*$/i.test(t)){lastMasterDiagnostic={origin:'local',requestedModel:'-',acceptedModel:'-',route:'local-weather',httpStatus:0,contentType:'text/plain',firstChunkMs:0,totalMs:0,outcome:'ok',destination:'chat',error:''};const n=clone(s);world(n).chat.push({role:'Jogador',text:t},{role:'Mestre',text:localChat(t)||time(w)+' · '+weather(w)});commit(n);status('Consulta respondida sem avançar o turno.');return;}
 const rawReply=await remote(t,false);
 let result;try{result=StreamText.parseDecision(rawReply)}catch(_){throw Error('A proposta do Mestre veio em formato inválido. Tente novamente.')}
 if(!result||typeof result!=='object'||Array.isArray(result))throw Error('A proposta do Mestre veio incompleta.');
 const sanitize=txt=>globalThis.MasterKernel?MasterKernel.NarrativeGuardService.sanitize(txt):txt;
 const statNorm=normalizeStatName(result.stat);
 const diffNorm=Number(result.difficulty);
 if(result.kind==='teste'&&statNorm&&Number.isInteger(diffNorm)&&diffNorm>=0&&diffNorm<=10&&[result.success,result.failure,result.description].every(x=>typeof x==='string'&&x.trim()&&x.length<=6000&&sanitize(x)&&MasterKernel.NarrativeGuardService.validate(sanitize(x)).valid)){
  return prepare(result.description,statNorm,diffNorm,null,'custom',{...result,stat:statNorm,difficulty:diffNorm,remoteNarration:true,success:sanitize(result.success),failure:sanitize(result.failure)});
 }
 if(result.kind==='fala'&&typeof result.text==='string'&&result.text.trim()&&result.text.length<=12000&&sanitize(result.text)&&MasterKernel.NarrativeGuardService.validate(sanitize(result.text)).valid){
  const clean=sanitize(result.text),n=C.note(s,action(),'Ação sem teste: '+t).state;
  world(n).line=clean;n.events.at(-1).text=clean;n.events.at(-1).where=place(world(n),n);n.events.at(-1).hours=world(n).hours;
  publish(n,clean,{silent:!!lastStreamMetrics?.stream});return;
 }
 throw Error('A proposta do Mestre veio incompleta. A ação pode ser reenviada.');
}
function get(id){return document.getElementById(id)}
async function handle(a){if(xpDecisionPending)throw Error('Conclua a decisão de repetição por XP.');if(physicalRollPending)throw Error('Conclua ou cancele a rolagem física.');status('');if(a==='master-cancel'){cancelMaster();return}if(busy&&!a.startsWith('tab-')&&!['silence','camp-exit'].includes(a))throw Error('O Mestre está respondendo. Aguarde ou saia da campanha.');if(a.startsWith('tab-')){const next=a.slice(4);if(next!==tab){tabHistory.push(tab);if(tabHistory.length>30)tabHistory.shift();tab=next}render();return}if(a==='rules-search'){ruleQuery=get('rules-query').value;render();return}
 if(a==='camp-exit'){stopEffect();cancelMaster();nativeAmbience=false;window.TableAudio?.stopAll?.();hush();stopAmbience();storage.removeItem(KEY);generation++;s=null;tab='Cena';tabHistory=[];mediaDraft=null;atlasPackage=null;render();return}
 if(a.startsWith('camp-load-')){stopEffect();nativeAmbience=false;window.TableAudio?.stopAll?.();const state=campaignSlots.load(a.slice(10));if(!state)throw Error('Campanha não encontrada.');validateAtlasArchive(state);migrate(state);hush();stopAmbience();tab='Cena';selected='';pick=state.world?.pos||'0,0';commit(state);status('Campanha carregada.');return}
 if(a.startsWith('camp-del-')){const slots=loadCampaignSlots();const id=a.slice(9);if(!confirm('Arquivar esta campanha? Exporte um backup antes se deseja recuperá-la.'))return;campaignSlots.remove(id);render();status('Campanha arquivada.');return}
 if(a==='start'||a==='start-custom'){
  tab='Cena';
  const advId=get('adventure-pick')?.value||'ponte';
  let n=N.start(get('name').value.trim()||'Explorador');
  if(a==='start-custom')n.heroes[0]=readCreation('new',get('name').value.trim()||'Explorador','heroi','jogador');
  let w=world(n);
  if(advId.startsWith('atlas-builtin-')){const r=bundledRegions()[Number(advId.slice(14))];if(!r)throw Error('Região não incluída.');const entry=AtlasCore.enter(r.atlas,r.atlas.start);entry.living=LivingWorld.start(entry.hours);n.mission='atlas-'+uid();n.scene='atlas-inicio';n.world=w={...initial(),...entry};pick=w.pos;tab='Cena';}
  else if(advId!=='ponte'&&globalThis.Adventures?.CATALOG?.some(a=>a.id===advId)){const adv=Adventures.getAdventure(advId);n.mission=adv.id;n.scene=adv.startScene;w.story={}}
  else n.scene='margem-oeste';
  const openingLine=intro(w,n);await publishScene(C.note(n,N.action(n,uid()),openingLine).state,n.heroes[0].nome+', '+(openingLine.startsWith('Vocês ')?'v'+openingLine.slice(1):openingLine),{intent:'Abertura da aventura',opening:true});return;
 }
 const w=world();
 if(a.startsWith('quest-')){rosterLock();updateQuest(a);return}
 if(a.startsWith('cast-sample-')){const id=a.slice(12);hush();speakStreamChunk('Vamos observar de onde vem esse sinal.',w,id);return}
 if(a.startsWith('native-audio-')){const [, ,op,id]=a.split('-');if(!window.TableAudio||!Object.hasOwn(mediaChannels,id)||!['choose','play','stop'].includes(op))throw Error('Canal de áudio indisponível.');if(id==='ambience'){stopAmbience();nativeAmbience=op==='play';}TableAudio[op](id);return}
 if((/^(nav-|adv-|talk-)/.test(a)||['ask','inspect','cross','rescue','listen','survey','finish','collect'].includes(a))&&!available(w).some(([key])=>key===a))throw Error('A ação não está disponível nesta cena.');
 if(a.startsWith('export-hero-')){let h=s.heroes.find(x=>x.id===a.slice(12));if(!h)throw Error('Ficha inexistente.');let raw=JSON.stringify({format:'braseiro-hero-v1',edition:s.edition,hero:h},null,2);if(window.AndroidBackup){AndroidBackup.exportJson(raw);return}let url=URL.createObjectURL(new Blob([raw],{type:'application/json'})),link=document.createElement('a');link.href=url;link.download='ficha-'+h.id+'.json';link.click();setTimeout(()=>URL.revokeObjectURL(url),2000);return}
 const draft=w.recoveryDraft||w.intrusionDraft;
 if(a.startsWith('barrier-remove-')){const reason=prompt('Como a barreira foi destruída ou dissipada? Confirme a adjudicação do Mestre.');if(!reason?.trim())return;const r=C.removeBarrier(s,action(),{barrierId:a.slice(15),reason});publish(r.state,r.event.text);return;}
 if(s.combat?.active&&!a.startsWith('use-ability-')&&!/^use-(?:art-)?[a-zA-Z0-9_-]+~[a-zA-Z0-9_-]+$/.test(a)&&!a.startsWith('combat-eff-')&&!a.startsWith('recover-start-')&&a!=='recover-confirm'&&!['combat-attack','combat-defense','combat-pass','combat-move','combat-enemy-move','combat-reload','combat-end','combat-negotiate','combat-flee','chat','voice','silence','sample','export'].includes(a))throw Error('Encerre ou prossiga o combate na aba Combate.');
 if(draft&&!['recover-confirm','intrusion-accept','intrusion-refuse','chat','voice','silence','sample','export'].includes(a))throw Error('Conclua a recuperação ou a intrusão pendente antes de agir.');
 if(a.startsWith('cypher-class-')){const [hid,itemId,kind]=a.slice(13).split('~');const r=C.classifyCypher(s,N.action(s,uid(),hid),{itemId,kind});publish(r.state,'Classificação registrada: '+(kind==='ocultica'?'ocúltica (2 unidades)':'anoética (1 unidade)')+'.');return;}
 if(a.startsWith('cypher-consequence-')){const hid=a.slice('cypher-consequence-'.length),h=s.heroes.find(x=>x.id===hid);if(!h)throw Error('Herói inexistente.');const q=C.cypherConsequenceQuote(s,h);if(!q||!q.valid)throw Error('Consequência indisponível.');const losses=['reacao','explosao'].includes(q.band)?q.entries.map(i=>({id:i.id,quantity:Number(get('riskloss-'+hid+'-'+i.id).value)})).filter(i=>i.quantity!==0):[];const nearby=q.band==='explosao'?s.heroes.filter(x=>get('risknear-'+hid+'-'+x.id)?.checked).map(x=>x.id):[];const deviceName=get('riskname-'+hid)?.value||'',deviceEffect=get('riskeffect-'+hid)?.value||'';const act=N.action(s,uid(),hid),opts={riskId:q.riskId,losses,nearby,deviceName,deviceEffect};C.resolveCypherConsequence(s,act,{...opts,dice:Array(q.dice).fill(1)});const dice=[];for(let i=0;i<q.dice;i++)dice.push(await rollPhysical(6));const r=C.resolveCypherConsequence(s,act,{...opts,dice});publish(r.state,h.nome+' · Consequência de cifras aplicada: '+q.band.replaceAll('-',' ')+(r.event.days!==undefined?' · '+r.event.days+' dia(s)':'')+'.');return;}
 if(a.startsWith('cypher-loss-')){const hid=a.slice(12),h=s.heroes.find(x=>x.id===hid);if(!h)throw Error('Herói inexistente.');const q=C.cypherLossQuote(s,h);if(!q||!q.valid)throw Error('Perda indisponível.');const losses=q.entries.map(i=>({id:i.id,quantity:Number(get('loss-'+hid+'-'+i.id).value)})).filter(i=>i.quantity!==0);const r=C.resolveCypherLoss(s,N.action(s,uid(),hid),{riskId:q.riskId,losses});publish(r.state,h.nome+' perde '+losses.map(i=>i.quantity+'× '+q.entries.find(x=>x.id===i.id).nome).join(', ')+'. Cifras removidas da mochila.');return;}
 if(a.startsWith('cypher-risk-')){const hid=a.slice(12),h=s.heroes.find(x=>x.id===hid);if(!h)throw Error('Herói inexistente.');const q=C.cypherRiskQuote(s,h);if(q.checked||!q.overloaded||q.unknown)throw Error('Avaliação indisponível.');const act=N.action(s,uid(),hid);const adjustment=Number(get('riskadjust-'+hid)?.value||0);C.cypherRisk(s,act,{die:1,adjustment});const selection=await choosePhysical(100,hid,s,'lower'),die=selection.best;const r=XpRoll.settle(s,C.cypherRisk(s,act,{die,adjustment}),selection,100,'die','lower');const labels={nenhum:'Sem efeito',sinal:'Sinal de instabilidade','perda-1':'Perda de uma cifra','mal-estar':'Mal-estar','perda-2':'Perda de duas cifras',doenca:'Doença','perda-total':'Perda de todas as cifras','doenca-grave':'Doença grave',reacao:'Reação química',explosao:'Explosão','dano-permanente':'Dano permanente',consciencia:'Consciência emergente',singularidade:'Singularidade'};publish(r.state,h.nome+' · Risco de cifras: '+die+' + '+r.event.modifier+(r.event.adjustment?' '+r.event.adjustment:'')+(C.riskEffect(h,world().hours).diePenalty?' − 1 (mal-estar)':'')+' = '+r.event.total+'. '+labels[r.event.band]+'. '+(r.event.lossInventory?'Abra Equipamentos do herói e confirme as cifras perdidas.':r.event.consequenceVersion?'Abra Equipamentos para confirmar a consequência.':r.event.band==='mal-estar'?'Penalidade de 1 nos dados por 28 horas.':'Sem perda ou dano imediato.'));return;}
 if(['world-forage','workshop-salvage','workshop-craft'].includes(a)){
  rosterLock();if(w.living?.pending.length)throw Error('Resolva o encontro antes de iniciar a atividade.');
  const h=hero(),eco=LivingWorld.localEconomy(s,w,C.allCatalogGear()||[]);
  let itemId=null,description='',difficulty=2;
  if(a==='world-forage'){if(!eco.node.remaining)throw Error('Recurso esgotado neste local.');description='Procurar e coletar Sucata Numenera'}
  else if(a==='workshop-salvage'){itemId=get('salvage-id')?.value;LivingWorld.salvageItem(h,itemId,false);description='Desmontar '+h.inventario.find(i=>i.id===itemId).nome}
  else{if(!h.inventario.some(i=>i.id==='comp-sucata'&&i.quantidade>0))throw Error('Componentes insuficientes.');description='Fabricar Tochas (pacote)';difficulty=1}
  const duration=a==='workshop-craft'?2:1;const imminent=LivingWorld.firstEncounter(w.living,w.pos,w.hours+duration);if(imminent)throw Error('Há um encontro iminente neste local. Aguarde no Mundo Vivo antes de iniciar a atividade.');tab='Cena';prepare(description,'intelecto',difficulty,null,a,{itemId,local:LivingWorld.economyKey(s,w)});return;
 }
 if(['trade-buy','trade-sell'].includes(a)){
  if(s.pending||draft||s.combat?.active||busy)throw Error('Resolva as decisões pendentes.');
  const h=hero();if(!h)throw Error('Herói indisponível.');
  let n=C.note(s,action(),'Economia e Oficina').state,nw=world(n),nh=n.heroes.find(x=>x.id===h.id),idx=n.heroes.indexOf(nh),line='';
  const key=LivingWorld.economyKey(s,w),eco=clone(LivingWorld.localEconomy(s,w,C.allCatalogGear()||[]));nw.economy??={};nw.economy[key]=eco;
  if(a==='trade-buy'){
   const gid=get('trade-buy-id')?.value,g=eco.merchant.stock.find(x=>x.id===gid);if(!g)throw Error('Item indisponível.');
   const res=LivingWorld.tradeBuy(nh,eco.merchant,gid,1);
   eco.merchant=res.merchant;n.heroes[idx]=res.hero;line=nh.nome+' compra '+(g.nome||g.name)+' por '+res.total+' shin(s).';
  }else if(a==='trade-sell'){
   const sid=get('trade-sell-id')?.value;
   const res=LivingWorld.tradeSell(nh,eco.merchant,sid,1,1);
   eco.merchant=res.merchant;n.heroes[idx]=res.hero;line=nh.nome+' vende 1 unidade por '+res.total+' shin(s).';
  }
  tab='Mundo Vivo';publish(n,line);return;
 }
 if(a.startsWith('world-')){
  if(!w.atlasData||s.pending||draft||s.combat?.active||busy)throw Error('Resolva as decisões pendentes ou importe uma região.');
  const m=mapFor(w),l=w.living||LivingWorld.start(w.hours),n=C.note(s,action(),'Mundo Vivo').state,nw=world(n);let line='Configuração do Mundo Vivo.';
  const v=k=>get(k).value.trim(),newId=()=> 'w-'+uid();
  if(a==='world-faction'){nw.living=LivingWorld.addFaction(l,m,{id:newId(),name:v('wf-name'),goal:v('wf-goal'),influence:0});line='Facção cadastrada pelo Mestre.'}
  else if(a==='world-load-factions'){let cur=l;LivingWorld.migrateCanonicalFactions(cur);for(const f of LivingWorld.CANONICAL_FACTIONS){if(!cur.factions.some(x=>x.id===f.id))cur=LivingWorld.addFaction(cur,m,{...f,influence:1})}nw.living=cur;line='Facções canônicas do Nono Mundo carregadas.'}
  else if(a==='world-gen-encounter'){if(l.pending.length)throw Error('Resolva o encontro pendente.');const h=m.get(w.pos),enc=LivingWorld.generateBiomeEncounter(h.terrain,w.atlasData.id,w.hours);nw.living=LivingWorld.immediate(l,m,{id:newId(),kind:enc.kind,at:w.hours,hex:w.pos,title:enc.title,description:enc.description,public:true},w.pos);line='Encontro de bioma gerado: '+enc.title+' — '+enc.description}
  else if(a==='world-npc'){nw.living=LivingWorld.addNpc(l,m,{id:newId(),name:v('wn-name'),role:v('wn-role'),description:v('wn-desc'),hex:v('wn-hex'),faction:v('wn-faction')});line='NPC cadastrado pelo Mestre.'}
  else if(a==='world-event'){const kind=v('we-kind'),delay=Number(v('we-delay'));if(!Number.isFinite(delay)||delay<0.1||delay>720)throw Error('Informe entre 0,1 e 720 horas.');let e={id:newId(),kind,at:w.hours+delay,hex:v('we-hex'),title:v('we-title'),description:v('we-desc'),public:v('we-public')==='yes'};if(kind==='move'){e.npcId=v('we-npc');e.destination=v('we-dest')}if(kind==='faction'){e.factionId=v('we-faction');e.delta=Number(v('we-delta'))}nw.living=LivingWorld.schedule(l,m,e);line='Acontecimento agendado pelo Mestre.'}
  else if(a.startsWith('world-cancel-')){nw.living=LivingWorld.cancel(l,m,a.slice(13));line='Agendamento cancelado pelo Mestre.'}
  else if(a.startsWith('world-resolve-')){let e=l.history.find(e=>e.id===a.slice(14)&&e.hex===w.pos);if(!e)throw Error('Encontro não está aqui.');const outcome=prompt('Descreva o desfecho do encontro (sem alterar recursos automaticamente):');if(!outcome?.trim())return;nw.living=LivingWorld.resolve(l,m,e.id,outcome.trim().slice(0,600));line='Encontro resolvido: '+e.title+' — '+outcome.trim().slice(0,600)}
  else if(['world-wait-1','world-wait-6'].includes(a)){if(l.pending.length)throw Error('Resolva os encontros antes de avançar.');const stop=LivingWorld.firstEncounter(l,w.pos,w.hours+Number(a.slice(-1)));nw.hours=stop?stop.at:w.hours+Number(a.slice(-1));line=stop?'A espera é interrompida por um encontro.':'Vocês aguardam '+a.slice(-1)+' hora(s).'}
  else throw Error('Ação de Mundo Vivo inválida.');
  tab='Mundo Vivo';publish(n,line);return;
 }
 if(w.living?.pending.length&&(a==='travel'||a.startsWith('recover-start-')))throw Error('Resolva os encontros pendentes na aba Mundo Vivo antes de viajar ou descansar.');
 if(/^(buy-gear-|grant-gear-|equip-gear-|equip-shield-|equip-weapon-|reload-weapon-|flex-skill-)/.test(a)){
 if(s.pending||draft||s.combat?.active||busy)throw Error('Resolva as decisões pendentes.');
 const prefix=a.match(/^(buy-gear-|grant-gear-|equip-gear-|equip-shield-|equip-weapon-|reload-weapon-|flex-skill-)/)[0],id=a.slice(prefix.length),h=s.heroes.find(x=>x.id===id);if(!h)throw Error('Ficha inexistente.');
 const act=N.action(s,uid(),id);let r,line;
 if(prefix==='equip-gear-'){r=C.equipArmor(s,act,get('gear-equip-'+id).value||null);line=h.nome+' ajusta a armadura: '+(r.event.profile.item||'nenhuma')+'.'}
 else if(prefix==='equip-shield-'){r=C.equipShield(s,act,get('shield-equip-'+id).value||null);line=h.nome+(r.event.item?' equipa o escudo.':' guarda o escudo.')}
 else if(prefix==='equip-weapon-'){r=C.equipWeapon(s,act,get('weapon-equip-'+id).value||null);line=h.nome+' ajusta a arma equipada.'}
 else if(prefix==='reload-weapon-'){r=C.reloadWeapon(s,act);line=h.nome+' recarrega '+r.event.count+' munições.'}
 else if(prefix==='flex-skill-'){r=C.flexSkill(s,act,get('flex-'+id).value,w.hours);line=h.nome+' escolhe a perícia flexível: '+r.event.skill+'.'}
 else {const purchase=prefix==='buy-gear-';if(!confirm(purchase?'Confirmar compra com shins?':'Confirmar recebimento autorizado pelo Mestre?'))return;r=C.acquireGear(s,act,{gearId:get('gear-buy-'+id).value,purchase});line=h.nome+' recebe '+r.event.nome+(purchase?' por '+r.event.price+' shins':'')+'.'}
 publish(r.state,line);return;
 }
 if(a.startsWith('use-ability-')){
  const [hid,abId]=a.slice(12).split('~'),h=s.heroes.find(x=>x.id===hid);if(!h)throw Error('Herói não encontrado.');
  const ab=C.ownedAbilities(h).find(x=>x.id===abId);if(!ab||ab.kind!=='acao')throw Error('Capacidade não adquirida ou facilitador.');
  const impl=C.abilityMode(ab),c=s.combat?.active?s.combat:null;
  if(c&&c.order[c.index]!==hid)throw Error('Não é a vez deste herói.');
  let targetId=c&&ab.range!=='pessoal'?get('combat-foe')?.value||null:null,adjudication=null,mode='force',pressMove=null;
  if(['area','barrier'].includes(impl)){
   if(!c?.tactical2d)throw Error('Inicie encontro com campo tático 2D.');const from=c.positions[hid],selectedFoe=c.positions[targetId],def=impl==='area'&&selectedFoe?selectedFoe:{x:from.x+2,y:from.y};const xy=prompt('Centro '+(impl==='area'?'da explosão (alcance 15 m; raio 3 m)':'da barreira (alcance 3 m)')+' — coordenadas X,Y em metros:',def.x+','+def.y);if(xy===null)return;const nums=xy.split(',').map(x=>x.trim());if(nums.length!==2||nums.some(x=>!/^[-+]?\d+$/.test(x)))throw Error('Informe duas coordenadas inteiras.');const center={x:Number(nums[0]),y:Number(nums[1])},effort=Number(get('combat-effort')?.value||0),abilityAction=N.action(s,uid(),hid);
   if(impl==='barrier'){const orient=prompt('Orientação da barreira: X (horizontal no mapa) ou Y (vertical no mapa).','Y');if(orient===null)return;const r=C.useAbility(s,abilityAction,{abilityId:abId,center,axis:orient.trim().toLowerCase(),effort,damageEffort:Number(get('combat-damage-effort')?.value||0)});if(!confirm(r.event.applied.summary+' Custo '+r.event.cost+' Intelecto. Confirmar?'))return;publish(r.state,h.nome+' cria '+r.event.applied.summary);return;}
   const targets=C.areaTargets(s,hid,center),names=[...targets.foes.map(id=>c.foes.find(x=>x.id===id).name),...targets.heroes.map(id=>s.heroes.find(x=>x.id===id).nome+' (aliado/herói)')];if(!names.length)throw Error('Não há combatentes na área.');if(!confirm('Lampejo atingirá a área que contém: '+names.join(', ')+'. Heróis também podem sofrer dano. Confirmar?'))return;
   const defenses={};for(const id of targets.heroes){const hh=s.heroes.find(x=>x.id===id);const e=prompt('Esforço de defesa de '+hh.nome+' (0 a '+(C.damageStage(hh)>=2?0:hh.esforco)+'):','0');if(e===null)return;const as=prompt('Recursos de defesa de '+hh.nome+' (0 a 2; escudo automático):','0');if(as===null)return;defenses[id]={die:1,effort:Number(e),assets:Number(as)};}
   const opts={abilityId:abId,center,training:Number(get('combat-training')?.value||0),assets:Number(get('combat-assets')?.value||0),effort,damageEffort:Number(get('combat-damage-effort')?.value||0),defenses};const base=s,rev=generation;const preview=C.useAbility(base,abilityAction,{...opts,die:1});const available=clone(base),selections=[];const take=async(id,key)=>{const sel=await choosePhysical(20,id,available);if(s!==base||generation!==rev)throw Error('A cena mudou; Lampejo cancelado.');selections.push({actor:id,key,selection:sel});for(const [payer,cost] of Object.entries(sel.spent))available.heroes.find(x=>x.id===payer).xp-=cost;return sel.best;};
   const die=preview.event.die===null?null:await take(hid,'attack');for(const id of targets.heroes)defenses[id].die=await take(id,'defense');const r=C.useAbility(base,abilityAction,{...opts,die});const settled=XpRoll.settleArea(base,r,selections);publish(settled.state,h.nome+' usa Lampejo · '+settled.event.applied.summary+' · Custo '+settled.event.cost+' Intelecto.');return;
  }
  if(impl==='massacre'){if(!c)throw Error('Inicie um encontro com alvo e posições.');const choice=prompt('Massacre: digite força (4 físico) ou mente (2 ignora Armadura).','força');if(choice===null)return;mode=choice.trim().toLowerCase()==='mente'?'mind':choice.trim().toLowerCase()==='força'?'force':null;if(!mode)throw Error('Escolha força ou mente.');}
  else if(['martial','energy-attack','debuff-target'].includes(impl)){if(!c||!targetId)throw Error('Inicie um encontro e selecione o adversário.');}
  else if(impl==='self-buff'){targetId=null;if(['glaive-co1-fury','glaive-co1-deadly-aim','jack-co1-deadly-aim'].includes(ab.id)&&!c)throw Error('Abra um encontro para controlar a duração de um minuto.');}
  else {if(!ab.effectType?.startsWith('attack'))targetId=null;const description=prompt(ab.name+' · '+(ab.summary||'Consulte a referência')+'\n'+(ab.source||'')+'\nEfeito ainda não automatizado. Registre a adjudicação do Mestre:');if(!description?.trim())return;const raw=prompt('Dificuldade adjudicada (0 a 10):','0');if(raw===null)return;adjudication={description,difficulty:Number(raw)};}
  if(abId==='glaive-co1-press'){if(!c?.positions)throw Error('Pressionar exige posições no campo tático.');const raw=prompt(c.tactical2d?'Deslocamento conjunto (ΔX,ΔY em metros; até 15 m):':'Deslocamento conjunto em metros (−15 a 15):',c.tactical2d?'3,0':'3');if(raw===null)return;const parts=raw.split(',').map(x=>x.trim());if(parts.length!==(c.tactical2d?2:1)||parts.some(x=>!/^[-+]?\d+$/.test(x)))throw Error('Informe deslocamento inteiro válido.');pressMove=c.tactical2d?{dx:Number(parts[0]),dy:Number(parts[1])}:{meters:Number(parts[0])};}
  const opts={abilityId:abId,targetId,mode,adjudication,pressMove,training:Number(get('combat-training')?.value||0),assets:Number(get('combat-assets')?.value||0),effort:Number(get('combat-effort')?.value||0),damageEffort:['martial','energy-attack','massacre'].includes(impl)?Number(get('combat-damage-effort')?.value||0):0};
  if(!confirm('Usar '+ab.name+'? Custo base: '+(ab.costAmount||0)+' '+labels[ab.costStat||'intelecto']+'; Margem e Esforço serão calculados pelo motor.'))return;
  const abilityAction=N.action(s,uid(),hid);
  const r=await physicalAction(die=>C.useAbility(s,abilityAction,{...opts,die}));
  const effSummary=r.event.applied?.damage!==undefined?'Dano: '+r.event.applied.damage+'.':r.event.applied?.restored!==undefined?'Recuperou '+r.event.applied.restored+' ('+r.event.applied.stat+').':r.event.applied?.summary?r.event.applied.summary:r.event.success&&adjudication?'Adjudicação registrada: '+adjudication.description:'';
  publish(r.state,h.nome+(r.event.success?' usa ':' falha ao usar ')+r.event.name+' ('+r.event.cost+' '+r.event.stat+'). '+(r.event.success?effSummary:'')+(r.event.applied?.push?(r.event.applied.push.moved?' Deslocamento conjunto: '+r.event.applied.push.meters+' m.':' Deslocamento bloqueado: '+r.event.applied.push.reason+'.'):'')+(r.event.die!==null?' D20: '+r.event.die+' / '+r.event.quote.alvo+'.':''));return;
 }
 if(a.startsWith('use-art-')){
  const [hid,itemId]=a.slice(8).split('~'),h=s.heroes.find(x=>x.id===hid);if(!h)throw Error('Herói não encontrado.');checkItemActor(h);const q=C.artifactUseQuote(h,itemId),artAction=N.action(s,uid(),hid);if(s.combat?.active&&['daily','addition'].includes(q.cadence))throw Error('Avalie este artefato fora do combate.');let opts={};
  if(!q.legacy){let level=q.levelMin;if(q.levelSides){const known=prompt(q.name+' — nível identificado ('+q.levelMin+'–'+q.levelMax+'). Deixe vazio para rolar.','');if(known===null)return;level=known.trim()?Number(known):await rollPhysical(q.levelSides,hid)+q.levelBonus;}const adjudication=prompt(q.name+' · nível '+(level+(h.activeEffects?.cypherBoost?.version===2?h.activeEffects.cypherBoost.amount:0))+' · '+q.effect+(q.cadence==='daily'?'\nAvaliação diária, conforme a referência.':q.cadence==='addition'?'\nAvalie quando uma cifra for adicionada.':'')+'\nRegistre o efeito adjudicado.','');if(adjudication===null||!adjudication.trim())return;opts={level,adjudication};}
  C.useArtifact(s,artAction,itemId,q.mode==='roll'?1:null,opts);let r;if(q.mode==='roll'){const selection=await choosePhysical(q.sides,hid),roll=selection.best;r=XpRoll.settle(s,C.useArtifact(s,artAction,itemId,roll,opts),selection,q.sides,'depletionRoll');}else r=C.useArtifact(s,artAction,itemId,null,opts);publish(r.state,h.nome+' ativa '+r.event.nome+' · '+r.event.efeito+(r.event.depletionRoll!=null?' · Esgotamento '+r.event.depletionRoll+'/'+q.sides:'')+(r.event.depleted?' · ESGOTADO'+(r.event.retainsBase?' (base preservada)':''):'')+'.');return;
 }
 if(a.startsWith('reroll-xp-'))throw Error('A repetição com XP é decidida antes de confirmar a rolagem.');
 if(a==='combat-add-bestiary'){
  const cr=globalThis.RulesCatalog?.CREATURES.find(x=>x.id===get('combat-bestiary').value);if(!cr)throw Error('Criatura não encontrada.');
  combatDraftFoes.push({id:'foe-'+uid(),name:cr.name,level:cr.level,maxHp:cr.hp,armor:cr.armor,damage:cr.damage,defense:cr.defense||'velocidade',position:6,x:6,y:combatDraftFoes.length*3,range:'imediata'});
  render();return;
 }
 if(a==='combat-add-manual'){
  const pos=Number(get('foe-position').value)||0;
  combatDraftFoes.push({id:'foe-'+uid(),name:get('foe-name').value.trim(),level:Number(get('foe-level').value),maxHp:Number(get('foe-hp').value),armor:Number(get('foe-armor').value),damage:Number(get('foe-damage').value),defense:get('foe-defense').value,position:pos,x:pos===0?3:pos,y:combatDraftFoes.length*3,range:get('foe-range').value});
  render();return;
 }
 if(a.startsWith('combat-rem-foe-')){combatDraftFoes.splice(Number(a.slice(15)),1);render();return;}
 if(a==='combat-start'){
 const pos=Number(get('foe-position').value)||0;
 const foes=combatDraftFoes.length?combatDraftFoes.slice():[{id:'foe-'+uid(),name:get('foe-name').value.trim(),level:Number(get('foe-level').value),maxHp:Number(get('foe-hp').value),armor:Number(get('foe-armor').value),damage:Number(get('foe-damage').value),defense:get('foe-defense').value,position:pos,x:pos===0?3:pos,y:0,range:get('foe-range').value}];
 const {initiative,selections}=await physicalInitiative();
 const r=XpRoll.settleBatch(s,C.combatStart(s,action(),{foes,initiative,tactical:get('combat-tactical').checked,tactical2d:!!get('combat-tactical-2d')?.checked}),selections);combatDraftFoes=[];publish(r.state,'O encontro começa. Iniciativa determinada.');return;
 }
 if(['combat-attack','combat-defense','combat-pass','combat-move','combat-enemy-move','combat-reload','combat-end','combat-eff-atordoar','combat-eff-empurrar','combat-eff-desarmar','combat-eff-dano-extra','combat-eff-narrativo','combat-negotiate','combat-flee'].includes(a)){
  const c=s.combat;if(!c?.active)throw Error('Combate encerrado.');
  const actor=['combat-defense','combat-enemy-move'].includes(a)?get('combat-hero').value:a==='combat-end'?(s.present.find(x=>C.damageStage(s.heroes.find(h=>h.id===x))<3)||s.present[0]):c.order[c.index];
  const act=N.action(s,uid(),actor),h=s.heroes.find(x=>x.id===actor);
  let r,line;
  if(a==='combat-attack'||a==='combat-defense'){
   const opts={foeId:get('combat-foe').value,training:get('combat-training').value==='auto'?null:Number(get('combat-training').value),assets:Number(get('combat-assets').value),effort:Number(get('combat-effort').value)};
   if(a==='combat-attack'){const useEq=!!get('combat-equipped')?.checked,manualW=!!get('combat-manual-weapon')?.checked,eq=h.equippedWeapon?C.weaponCatalog.find(g=>g.id===h.equippedWeapon):null;const attackOpts={...opts,stat:get('combat-stat').value,weapon:(useEq&&!manualW&&eq)?eq.weaponClass:get('combat-weapon').value,damageEffort:Number(get('combat-damage-effort').value),range:(useEq&&!manualW&&eq)?eq.range:get('combat-range').value,specialEffect:get('combat-special').checked,useEquipped:useEq,manualWeapon:manualW};r=await physicalAction(die=>C.combatAttack(s,act,{...attackOpts,die}));line=h.nome+(r.event.success?' acerta ':' erra ')+r.event.foe+' · Dano '+r.event.damage+'.';}
   else{r=await physicalAction(die=>C.combatDefense(s,act,{...opts,die}));line=h.nome+(r.event.success?' evita o ataque de ':' sofre o ataque de ')+r.event.foe+'.';}
   if(r.event.special)line+=' · Resultado especial: '+r.event.special+'. Adjudicação pelo Mestre.';
  }else if(a==='combat-reload'){r=C.reloadWeapon(s,act);line=h.nome+' recarrega '+r.event.count+' munições.'}
  else if(a.startsWith('combat-eff-')){r=C.combatSpecialEffect(s,act,{foeId:c.pendingSpecial?.foeId,effectKind:a.slice(11)});line='Efeito especial aplicado ('+r.event.effectKind+') em '+r.event.foe+'.'}
  else if(a==='combat-negotiate'||a==='combat-flee'){const negotiation={training:Number(get('combat-training').value)||0,assets:Number(get('combat-assets').value),effort:Number(get('combat-effort').value),mode:a==='combat-negotiate'?'negociar':'recuar'};r=await physicalAction(die=>C.combatNegotiate(s,act,{...negotiation,die}));line=h.nome+(r.event.success?' consegue ':' falha ao tentar ')+(a==='combat-negotiate'?'negociar':'recuar')+'.'}
  else if(a==='combat-move'||a==='combat-enemy-move'){
   if(c.tactical2d){const dx=Number(get('combat-dx').value),dy=Number(get('combat-dy').value);const moveOpts={dx,dy,training:Number(get('combat-training').value)||0,assets:Number(get('combat-assets').value),effort:Number(get('combat-effort').value)};r=a==='combat-move'?await physicalAction(die=>C.combatMove(s,act,{...moveOpts,die})):C.combatEnemyMove(s,act,{dx,dy,foeId:get('combat-foe').value});}
   else{const meters=Number(get('combat-meters').value);const moveOpts={meters,training:Number(get('combat-training').value)||0,assets:Number(get('combat-assets').value),effort:Number(get('combat-effort').value)};r=a==='combat-move'?await physicalAction(die=>C.combatMove(s,act,{...moveOpts,die})):C.combatEnemyMove(s,act,{meters,foeId:get('combat-foe').value});}
   line='Movimento: '+r.event.meters+' m.';
  }else if(a==='combat-pass'){r=C.combatPass(s,act);line=h.nome+' encerra o turno.'}
  else{if(!confirm('Encerrar o encontro sem alterar os recursos?'))return;r=C.combatEnd(s,act);line='O encontro é encerrado pelo Mestre.'}
  if(!r.state.combat.active)line+=' O combate termina.';
  publish(r.state,line);return;
 }
 if(a.startsWith('advance-')){
  const id=a.slice(8),kind=get('adv-kind-'+id).value;
  if(!confirm('Gastar 4 XP neste benefício?'))return;
  const r=C.advanceHero(s,N.action(s,uid(),id),{kind,points:Object.fromEntries(C.stats.map(k=>[k,Number(get('adv-'+id+'-'+k).value)])),stat:get('adv-edge-'+id).value,skill:get('adv-skill-'+id).value,abilityId:get('adv-ability-'+id)?.value||get('adv-skill-'+id).value,tierAbilityId:get('tier-new-'+id)?.value,replaceAbilityId:get('tier-old-'+id)?.value,replacementId:get('tier-replace-'+id)?.value,typeSkillChoices:{tierSkill:get('tier-skill-'+id)?.value,...Object.fromEntries([['seeker-pericias-de-conhecimento','knowledge'],['seeker-pericias-fisicas','physical'],['seeker-pericias-investigativas','investigative']].map(([k,l])=>[k,(get('tier-skills-'+l+'-'+id)?.value||'').split(';').map(x=>x.trim()).filter(Boolean)]))}});
  const n=r.state,ev=n.events.at(-1);ev.text='Progressão: '+kind+(ev.promoted?' · Grau '+ev.grau:'');ev.where=place(world(n));ev.hours=world(n).hours;checkpoint(n);commit(n);status(ev.text);return;
 }
 if(a==='atlas-terrain-save'||a==='atlas-terrain-reset'){rosterLock();if(!w.atlasData||!AtlasCore.fogVisible(mapFor(w),w,pick))throw Error('Hex indisponível.');const n=clone(s),nw=world(n);nw.terrainOverrides??={};if(a==='atlas-terrain-reset')delete nw.terrainOverrides[pick];else nw.terrainOverrides[pick]={terrain:get('hex-terrain').value.trim(),hours:Number(get('hex-hours').value),passable:get('hex-passable').checked,source:get('hex-source').value.trim()};const effective=AtlasCore.applyTerrain(AtlasCore.load(nw.atlasData),nw.terrainOverrides,nw.pos);if(!effective.get(nw.pos).passable)throw Error('Não bloqueie o hex ocupado pelo grupo.');n.rev++;commit(n);if(nw.volume)await ambience(ambientProfile(nw),nw.volume);status('Revisão cartográfica salva nesta campanha.');return}
 if(a==='atlas-search-run'){atlasSearch=get('atlas-search').value.trim();render();return}
 if(a==='atlas-center'){pick=w.pos;atlasSearch='';render();return}
 if(a==='atlas-toggle-fog'){let n=clone(s);world(n).fogOfWar=!w.fogOfWar;commit(n);status(world(n).fogOfWar?'Névoa de guerra ativada.':'Névoa de guerra desativada.');return}
 if(a.startsWith('atlas-builtin-')){const r=bundledRegions()[Number(a.slice(14))];if(!r)throw Error('Região não incluída.');await startAtlas(r.atlas);return}
 if(a.startsWith('atlas-return-')){const e=s.atlasArchive?.[a.slice(13)];if(!e?.region)throw Error('Região arquivada indisponível.');await startAtlas(e.atlas);return}
 if(a.startsWith('atlas-pack-')){const region=atlasPackage?.regions[Number(a.slice(11))];if(!region)throw Error('Região não selecionada.');await startAtlas(region.atlas,region);return}
 if(a==='atlas-calibrate'){
 if(!w.atlasData||!mapDraft||mapDraft.key!==imageKey(w)||s.pending||busy)throw Error('Imagem ou mesa indisponível.');
 const read=p=>{let key=get(p+'-hex').value.trim(),h=mapFor(w).get(key);if(!h||!get(p+'-x').value.trim()||!get(p+'-y').value.trim())throw Error('Informe um hex existente e suas coordenadas em pixels.');return {q:h.q,r:h.r,x:Number(get(p+'-x').value),y:Number(get(p+'-y').value)}};
 const hasC=get('cal-c-hex')?.value.trim()&&get('cal-c-x')?.value.trim()&&get('cal-c-y')?.value.trim();
 const res=AtlasCore.calibrateAndVerify(read('cal-a'),read('cal-b'),hasC?read('cal-c'):null,mapDraft.width,mapDraft.height,get('cal-source').value.trim());
 const cal={...res.cal,residualPx:res.residualPx,residualMiles:res.residualMiles};
 storage.setItem(imageKey(w),JSON.stringify({data:mapDraft.data,cal}));mapDraft=null;render();status('Imagem local calibrada.'+(hasC?' Resíduo: '+res.residualMiles+' mi.':''));return;
 }
 if(a==='atlas-image-remove'){if(!w.atlasData)throw Error('Atlas indisponível.');if(confirm('Remover a imagem cartográfica deste dispositivo?')){storage.removeItem(imageKey(w));mapDraft=null;render()}return}
 if(a.startsWith('poi-')){
 if(!w.atlasData)throw Error('Atlas importado não ativo.');
 let id=decodeURIComponent(a.slice(4)),map=mapFor(w),p=map.get(w.pos).pois.find(x=>x.id===id);
 if(!p||(w.discoveredPois||[]).includes(id))throw Error('POI indisponível ou já registrado.');
 let n=C.note(s,action(),'Descoberta').state;n.world=AtlasCore.discover(map,world(n),id);publish(n,'Descoberta registrada: '+p.name+' · '+p.kind+' · '+p.source);return;
 }
 if(a.startsWith('recover-start-')){
  const actor=a.slice(14),h=s.heroes.find(h=>h.id===actor);
  if(s.pending||!h||!s.present.includes(actor))throw Error('Recuperação indisponível.');
  const q=C.recoveryQuote(h);if(s.combat?.active&&(s.combat.order[s.combat.index]!==h.id||q.acoes!==1||C.damageStage(h)>=2||s.combat.pendingSpecial))throw Error('Esta recuperação não está disponível no turno atual.');if(!Object.values(q.deficits).some(Boolean))throw Error('Reservas completas.');
  const stop=LivingWorld.firstEncounter(w.living,w.pos,w.hours+q.minutos/60);if(stop){if(!confirm('Um encontro interromperá o descanso. Avançar até a interrupção sem gastar a recuperação?'))return;let n=C.note(s,action(),'Descanso interrompido').state;world(n).hours=stop.at;tab='Mundo Vivo';publish(n,'O descanso é interrompido. Nenhuma recuperação foi gasta.');return}
  const selection=await choosePhysical(6,actor),die=selection.best,n=clone(s);
  world(n).recoveryDraft={actor,die,selection,id:uid(),mission:s.mission,scene:s.scene,rev:s.rev};commit(n);return;
 }
 if(a==='recover-confirm'){
  const p=w.recoveryDraft;if(!p)throw Error('Nenhuma recuperação pendente.');
  const h=s.heroes.find(h=>h.id===p.actor),q=C.recoveryQuote(h);
  const distribution=Object.fromEntries(C.stats.map(k=>[k,Number(get('rec-'+k).value)]));
  let r=C.recover(s,{...N.action(s,p.id,p.actor),mission:p.mission,scene:p.scene,rev:p.rev},{die:p.die,distribution,elapsedMinutes:q.minutos,actions:q.acoes});if(p.selection)r=XpRoll.settle(s,r,p.selection,6);
  const nw=world(r.state);nw.hours+=q.minutos/60;delete nw.recoveryDraft;
  publish(r.state,h.nome+' recupera '+Object.values(distribution).reduce((a,b)=>a+b,0)+' pontos após '+(q.acoes?'uma ação de descanso':q.minutos+' minutos de descanso')+'.');return;
 }
 if(a==='intrusion-offer'){
  if(s.pending)throw Error('Resolva o teste pendente.');
  if(s.heroes.length<2)throw Error('A oferta com distribuição de XP exige outro personagem. Adicione um companheiro antes de oferecer.');
  const reason=get('intrusion-reason').value.trim();if(!reason)throw Error('Descreva a complicação.');
  const n=clone(s);world(n).intrusionDraft={actor:hero().id,reason,id:uid(),mission:s.mission,scene:s.scene,rev:s.rev};commit(n);return;
 }
 if(a==='intrusion-accept'||a==='intrusion-refuse'){
  const p=w.intrusionDraft;if(!p)throw Error('Nenhuma oferta pendente.');
  const accepted=a==='intrusion-accept',recipient=get('xp-recipient')?.value;
  const r=C.resolveIntrusion(s,{...N.action(s,p.id,p.actor),mission:p.mission,scene:p.scene,rev:p.rev},{accepted,recipient,reason:p.reason});
  delete world(r.state).intrusionDraft;
  publish(r.state,accepted?p.reason+' · Intrusão aceita. XP distribuído.':'Intrusão recusada. 1 XP gasto.');return;
 }
 if(a.startsWith('resume-')){
 const id=a.slice(7),snap=s.checkpoints?.[id];if(!snap||s.pending)return;
 if(!confirm('Abrir uma ramificação neste ponto e conservar o diário anterior?'))return;
 let n=clone(snap);n.atlasArchive=clone(s.atlasArchive||{});for(const entry of Object.values(n.atlasArchive))if(entry.region?.hours>world(n).hours)delete entry.region;const ref=world(n).atlasRef;let archivedImage=null;if(ref){const saved=n.atlasArchive[ref.edition];const source=[saved?.atlas,world().atlasData,...bundledRegions().map(r=>r.atlas)].find(a=>sameAtlas(a,ref));if(!source)throw Error('Atlas original desta retomada não disponível. Importe a região correspondente.');world(n).atlasData=clone(source);archivedImage=saved?.image||null;delete world(n).atlasRef}world(n).aid=null;world(n).proposal=null;n.mission='ramo-'+uid();n.rev=s.rev+1;n.checkpoints=clone(s.checkpoints);n.events=clone(s.events);
 for(const h of s.heroes)if(!n.heroes.some(x=>x.id===h.id))n.heroes.push(clone(h));
 archiveDepartingAtlas(n);if(archivedImage){validateBackupImage(archivedImage);storage.setItem(imageKey(world(n),n.id),JSON.stringify(archivedImage))}let r=C.note(n,N.action(n,uid(),n.present[0]),'Retomada');tab='Cena';pick=world(n).pos;selected='';publish(r.state,'Retomada em '+place(world(n),n)+'. '+(world(n).line||intro(world(n),n)));return
 }
 if(a.startsWith('hero-presence-')){rosterLock();const id=a.slice(14),h=s.heroes.find(h=>h.id===id);if(!h||id===selected||C.damageStage(h)>=3)throw Error('Personagem indisponível para alterar presença.');const n=clone(s),present=n.present.includes(id);if(!confirm(present?'Confirmar saída de '+h.nome+' da cena?':'Confirmar que '+h.nome+' retornou fisicamente à cena atual?'))return;n.present=present?n.present.filter(x=>x!==id):[...n.present,id];world(n).aid=null;world(n).proposal=null;n.rev++;commit(n);status(h.nome+(present?' saiu da cena; ficha preservada.':' retornou à cena.'));return}
 if(a.startsWith('npc-scene-')||a.startsWith('npc-portrait-clear-')){rosterLock();const n=clone(s),nw=world(n);nw.sceneNpcs??=[];nw.npcPortraits??={};if(a==='npc-scene-add'){nw.sceneNpcs.push({id:'scene-npc-'+uid(),name:get('scene-npc-name').value.trim(),role:get('scene-npc-role').value.trim(),description:get('scene-npc-desc').value.trim(),location:MasterKernel.sceneKey(s,w),active:true})}else if(a.startsWith('npc-portrait-clear-')){delete nw.npcPortraits[a.slice(19)]}else{const id=a.slice(15),npc=nw.sceneNpcs.find(x=>x.id===id&&x.location===MasterKernel.sceneKey(s,w));if(!npc)throw Error('NPC não pertence à cena.');npc.active=a.startsWith('npc-scene-show-')}n.rev++;commit(n);return}
 if(a.startsWith('select-')){const id=a.slice(7);if(s.pending||!s.present.includes(id)||!s.heroes.some(h=>h.id===id&&C.damageStage(h)<3))throw Error('Herói indisponível.');selected=id;tab='Cena';generation++;render();return}
 if(a.startsWith('use-')){let [id,item]=a.slice(4).split('~'),h=s.heroes.find(x=>x.id===id);if(!h)throw Error('Herói inexistente.');checkItemActor(h);const q=C.cypherUseQuote(h,item),act=N.action(s,uid(),id);if(q.legacy){let r=C.useCypher(s,act,item);publish(r.state,r.event.nome+' · '+r.event.efeito);return}if(!s.present.includes(id)||C.damageStage(h)>=3)throw Error('Herói indisponível.');let level=q.fixedLevel??q.levelMin;if(q.sides&&q.fixedLevel==null){const known=prompt(q.name+' — nível identificado ('+q.levelMin+'–'+q.levelMax+'). Deixe vazio para rolar.', '');if(known===null)return;level=known.trim()?Number(known):await rollPhysical(q.sides,id)+q.bonus;}let stat,adjudication;if(q.healing){const known=prompt('Reserva identificada: potência, velocidade ou intelecto. Deixe vazio para sortear.','');if(known===null)return;if(known.trim())stat=known.trim().normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase();else{const d=await rollPhysical(100,id);stat=d<=50?'potencia':d<=75?'velocidade':'intelecto'}}else{adjudication=prompt(q.name+' · nível '+(level+(h.activeEffects?.cypherBoost?.version===2?h.activeEffects.cypherBoost.amount:0))+' · '+q.effect+'\nRegistre o resultado adjudicado pelo mestre antes de consumir.','');if(adjudication===null||!adjudication.trim())return;}let r=C.useCypher(s,act,item,{level,stat,adjudication});publish(r.state,r.event.nome+' · '+r.event.efeito);return}
 if(a.startsWith('talk-')){
  const npcId=a.slice(5),npcs=w.atlasData?LivingWorld.present(w.living,w.pos):[];
  const found=npcs.find(n=>n.id===npcId);if(!found)throw Error('Este personagem não está presente aqui.');
  await sceneNote(found.name+' ('+found.role+') responde a '+hero().nome+': “'+found.description+'”');return;
 }
 if(a.startsWith('transfer-item-')){
  const hid=a.slice(14),toId=get('tr-to-'+hid)?.value,itemId=get('tr-item-'+hid)?.value;
  if(!toId||!itemId)throw Error('Escolha destinatário e item.');
  const r=C.transferItem(s,N.action(s,uid(),hid),{toHeroId:toId,itemId,quantity:1});
  publish(r.state,r.event.nome+' transferido para '+s.heroes.find(x=>x.id===toId).nome+'.');return;
 }
 if(a.startsWith('hero-portrait-gen-')){
  const requestCampaign=s.id,requestRevision=s.rev;
  const hid=a.slice('hero-portrait-gen-'.length),h=s.heroes.find(x=>x.id===hid);if(!h)throw Error('Herói não encontrado.');
  const promptTxt=MediaStore.buildPortraitPrompt({name:h.nome,tipo:h.tipo,descritor:h.descritor,foco:h.foco});
  busy=true;render();status('Gerando retrato de '+h.nome+'…');
  try{
   const img=await MediaStore.generateImageWithGemini({apiKey,prompt:promptTxt});
   const portrait=await cropPortrait(await (await fetch(img.dataUrl)).blob());
   if(s?.id!==requestCampaign||s.rev!==requestRevision)throw Error('A campanha mudou durante a geração do retrato.');
   let n=clone(s);n.heroes.find(x=>x.id===hid).portrait=portrait;
   commit(n);
   await MediaStore.saveRecord({id:'portrait-'+s.id+'-'+hid,kind:'portrait',heroId:hid,dataUrl:portrait,source:img.model});
   status('Retrato atualizado para '+h.nome+'.');
  }finally{busy=false;render()}
  return;
 }
 if(a.startsWith('adv-')){
  const kind=MasterKernel.adventureKind(s,w),actDef=Adventures.getAdventure(kind)?.scenes?.[s.scene]?.actions?.find(x=>x.id===a);
  if(!actDef)throw Error('Ação de aventura indisponível nesta cena.');
  if(actDef.type==='note'){await sceneNote(actDef.text,nw=>{if(actDef.flag)nw.story[actDef.flag]=true});return}
  if(actDef.type==='move'){await sceneNote(actDef.text||'Vocês avançam para a próxima câmara.',(nw,n)=>{n.scene=actDef.nextScene});return}
  if(actDef.type==='test'){prepare(actDef.label,actDef.stat||'intelecto',actDef.difficulty||3,C.skillRank(hero(),actDef.skill||'numenera',w.hours),actDef.id);return}
  if(actDef.type==='combat'){
   const spec=actDef.foe||{},cr=globalThis.RulesCatalog?.CREATURES.find(x=>x.id===spec.id);
   const foe={id:'foe-'+uid(),name:spec.name||cr?.name||'Adversário',level:spec.level??cr?.level??3,maxHp:spec.hp??cr?.hp??10,armor:spec.armor??cr?.armor??1,damage:spec.damage??cr?.damage??3,defense:spec.defense||cr?.defense||'velocidade',position:3,x:3,y:0,range:'imediata'};
   const {initiative,selections}=await physicalInitiative();
   const r=XpRoll.settleBatch(s,C.combatStart(s,action(),{foes:[foe],initiative,tactical:true,tactical2d:true}),selections);
   if(actDef.flag)world(r.state).story._combatVictoryFlag=actDef.flag;
   tab='Combate';publish(r.state,actDef.text||('Encontro: '+foe.name+'!'));return;
  }
  if(actDef.type==='reward'){
   if(w.story[actDef.flag])throw Error('Recompensa já recebida.');
   let n=C.note(s,action(),actDef.text||'Conclusão da aventura').state;const h=n.heroes.find(x=>x.id===hero().id);
   h.xp+=(actDef.xp||2);world(n).story[actDef.flag]=true;publish(n,h.nome+' recebe '+(actDef.xp||2)+' XP · '+actDef.text);return;
  }
  throw Error('Tipo de ação inválido.');
 }
 if(a.startsWith('nav-')){
  if(a==='nav-talk-geirn'){await sceneNote('Geirn aperta as mãos: “Minha esposa desapareceu na estrutura sob Druissi. Se vocês entrarem pelo mezanino, por favor, procurem por ela.”');return}
  if(a==='nav-talk-theybis'){await sceneNote('Theybis Hozai, representante da Ordem da Verdade, baixa a voz: “Não destruam nada sem antes coletar uma amostra das sementes. A Ordem recompensa quem traz conhecimento intacto.”');return}
  if(a==='nav-enter-mezanino'){await sceneNote('Vocês sobem a rampa metálica até o mezanino da Nave Semeadora. Painéis escuros zumbem suavemente.',(nw,n)=>{n.scene='semeadora-mezanino'});return}
  if(a==='nav-to-druissi'){await sceneNote('Vocês descem a rampa metálica e retornam à praça de Druissi.',(nw,n)=>{n.scene='druissi-praca'});return}
  if(a==='nav-circle'){await sceneNote('Contornando a nave por fora, vocês notam marcas de corte recentes próximas a uma junta lateral.',nw=>{nw.story.navCircle=true});return}
  if(a==='nav-hatch'){prepare('Procurar a escotilha oculta','intelecto',6,C.skillRank(hero(),'percepção',w.hours),'nav-hatch');return}
  if(a==='nav-fight-spider'||a==='nav-fight-mesomeme'){
   const cid=a==='nav-fight-spider'?'aranha-de-aco':'mesomeme';
   const cr=globalThis.RulesCatalog?.CREATURES.find(x=>x.id===cid)||{id:cid,name:cid==='aranha-de-aco'?'Aranha de Aço':'Mesomeme',level:cid==='aranha-de-aco'?3:5,hp:cid==='aranha-de-aco'?9:20,armor:cid==='aranha-de-aco'?2:3,damage:cid==='aranha-de-aco'?3:5,defense:'velocidade'};
   const foes=[{id:'foe-'+uid(),name:cr.name,level:cr.level,maxHp:cr.hp,armor:cr.armor,damage:cr.damage,defense:cr.defense||'velocidade',position:6,x:6,y:0,range:'imediata'}];
   const {initiative,selections}=await physicalInitiative();
   const r=XpRoll.settleBatch(s,C.combatStart(s,action(),{foes,initiative,tactical:true,tactical2d:true}),selections);tab='Combate';publish(r.state,'Encontro na Nave Semeadora: '+cr.name+'!');return;
  }
  if(a==='nav-to-alagada'){await sceneNote('Vocês descem à câmara alagada. A água negra reflete feixes de luz âmbar vindos de um dispositivo submerso.',(nw,n)=>{n.scene='semeadora-alagada'});return}
  if(a==='nav-search-water'){await sceneNote('Na água rasa, vocês encontram cápsulas rompidas e anotações de campo de uma expedição anterior.',nw=>{nw.story.navDisc=true});return}
  if(a==='nav-to-corredor'){await sceneNote('Vocês avançam pelo corredor inclinado. Um mostrador circular de cristal pulsa diante de uma porta selada.',(nw,n)=>{n.scene='semeadora-corredor'});return}
  if(a==='nav-dial'){await sceneNote('Alinhando os anéis concêntricos do mostrador, a trava pneumática cede com um silvo seco.',nw=>{nw.story.navDial=true});return}
  if(a==='nav-to-sementes'){await sceneNote('A porta se abre para a Câmara das Sementes: fileiras de casulos bioluminescentes pulsam em uníssono.',(nw,n)=>{n.scene='semeadora-sementes'});return}
  if(a==='nav-destroy-seeds'){await sceneNote('Vocês rompem o núcleo germinador e neutralizam a colônia antes que ela se espalhe por Druissi (Percurso A — Resgate e Destruição concluído).',nw=>{nw.story.navComplete='resgate-destruicao'});return}
  if(a==='nav-extract-sample'){await sceneNote('Com precisão cirúrgica, vocês selam uma amostra viva em um frasco de estase para Theybis Hozai (Percurso B — Furtivo / Ordem da Verdade concluído).',nw=>{nw.story.navComplete='furtivo-hozai'});return}
  if(a==='nav-claim-reward'){
   if(w.story.navRewarded)throw Error('Recompensa já recebida.');
   let n=C.note(s,action(),'Recompensa de Druissi').state;const h=n.heroes.find(x=>x.id===hero().id);
   h.xp+=2;world(n).story.navRewarded=true;publish(n,h.nome+' recebe 2 XP pela conclusão da missão da Nave Semeadora.');return;
  }
  throw Error('Ação da Nave Semeadora inválida.');
 }
 if(a==='tts-sample'){speak('O vento sopra sobre as ruínas. Vocês estão no Nono Mundo.',world());return}
 if(a==='apply-tts-engine'){
  if(!window.AndroidVoice?.setEngine)throw Error('Seleção de motor TTS disponível apenas no app Android.');
  const pkg=get('tts-engine').value;hush();AndroidVoice.setEngine(pkg);status('Inicializando motor TTS: '+pkg);return;
 }
 if(a.startsWith('hero-portrait-import-')){if(window.AndroidMedia)AndroidMedia.importImage('portrait-'+a.slice(21));return}
 if(a==='journal-search'){journalQuery=get('journal-query')?.value||'';render();return}
 if(a==='journal-export-md'||a==='journal-export-txt'){
  const isMd=a==='journal-export-md';
  const out=(isMd?['# Diário — Braseiro Numenera','']:['DIÁRIO — BRASEIRO NUMENERA','']).concat(s.events.map(e=>(isMd?'- **':'* ')+`${e.mission} / ${e.where||e.scene}`+(isMd?'**':'')+` (${s.heroes.find(h=>h.id===e.actor)?.nome||'Sistema'}): ${e.text||e.description||e.nome||''}`)).join('\n');
  let url=URL.createObjectURL(new Blob([out],{type:isMd?'text/markdown':'text/plain'})),link=document.createElement('a');link.href=url;link.download=isMd?'diario-numenera.md':'diario-numenera.txt';link.click();setTimeout(()=>URL.revokeObjectURL(url),2000);return;
 }
 if(/^dice-d(4|6|8|10|12|20|100)$/.test(a)){
  const sides=Number(a.slice(6));
  const selection=await choosePhysical(sides),val=selection.best;
  const res=selection;
  const pct=sides===100&&Array.isArray(res?.physicalFaces)&&res.physicalFaces.length===2?` (${String(res.physicalFaces[0]*10).padStart(2,'0')} + ${res.physicalFaces[1]})`:'';
  const r=C.note(s,action(),'Rolagem manual');r.event.die=val;const settled=XpRoll.settle(s,r,selection,sides);publish(settled.state,hero().nome+' rola d'+sides+' manual: '+val+pct+'.');return;
 }
 if(a==='scene-gen'){
  const campaign=s.id,sceneId=s.scene,sceneKey=scopedSceneKey(),rev=s.rev;
  const promptTxt=MediaStore.buildScenePrompt({place:place(w),weather:weather(w),time:time(w),entities:s.heroes.filter(x=>s.present.includes(x.id)).map(x=>x.nome).join(', '),revealedSummary:w.line||intro(w)});
  busy=true;render();status('Gerando imagem da cena…');
  try{
   const img=await MediaStore.generateImageWithGemini({apiKey,prompt:promptTxt});
   if(s?.id!==campaign||scopedSceneKey()!==sceneKey||s.rev!==rev)throw Error('A cena mudou durante a geração da imagem.');
   mediaDraft={kind:'scene',sceneId,sceneKey,campaign,rev,dataUrl:img.dataUrl,source:img.model};
   status('Prévia da imagem pronta ('+img.model+'). Confirme ou descarte.');
  }finally{busy=false;render()}
  return;
 }
 if(a==='scene-import-android'){if(window.AndroidMedia)AndroidMedia.importImage('scene');return}
 if(a==='media-confirm-scene'){
  if(!mediaDraft||mediaDraft.kind!=='scene'||!currentMediaDraft())throw Error('Nenhuma prévia válida para esta cena.');
  const rev=generation,draft=mediaDraft,data=await compressScene(draft.dataUrl);if(rev!==generation||!currentMediaDraft()||mediaDraft!==draft)throw Error('A cena mudou.');
  await MediaStore.saveRecord({id:'scene-'+s.id+'-'+encodeURIComponent(draft.sceneKey),kind:'scene',sceneId:s.scene,dataUrl:data,source:draft.source||'importada'});if(rev!==generation||!currentMediaDraft()||mediaDraft!==draft)throw Error('A cena mudou.');
  let n=clone(s);setSceneArt(world(n),n,data);commit(n);mediaDraft=null;render();status('Imagem da cena confirmada.');return;
 }
 if(a==='media-discard'){mediaDraft=null;render();return}
 if(a.startsWith('audio-play-')){const name=decodeURIComponent(a.slice(11));if(SoundLibrary.trackKind(name)==='effect'){await playEffect(name,w.volume||60);return}nativeAmbience=false;window.TableAudio?.stop?.('ambience');stopAmbience();await playRecording(decodeURIComponent(a.slice(11)),w.volume||60);return}
 if(a.startsWith('audio-remove-')){stopAmbience();await SoundLibrary.remove(decodeURIComponent(a.slice(13)));if(get('audio-results'))get('audio-results').textContent='Gravação removida. Atualize a lista.';return}
 switch(a){
 case 'ambient-stop':stopEffect();stopAmbience();nativeAmbience=false;window.TableAudio?.stop?.('ambience');break;
 case 'audio-refresh':{const query=get('audio-query')?.value||'',names=await SoundLibrary.list();const results=get('audio-results');if(!results)return;const hits=SoundLibrary.search(query,names);results.innerHTML=hits.length?hits.map(name=>'<div class="row">'+esc(name)+' · '+({ambient:'Ambiente',effect:'Efeito',music:'Trilha',recording:'Gravação'}[SoundLibrary.trackKind(name)])+' '+btn('audio-play-'+encodeURIComponent(name),'Ouvir')+' '+(SoundLibrary.bundledTrack(name)?'<small>Incluída</small>':btn('audio-remove-'+encodeURIComponent(name),'Remover'))+'</div>').join(''):'<p>Nenhuma gravação local corresponde à busca.</p>';break}
 case 'map':tab='Atlas';pick=w.pos;render();break;
 case 'zoomin':case 'zoomout':{let n=clone(s);world(n).zoom=w.atlasData?Math.max(.25,Math.min(4,w.zoom*(a==='zoomin'?2:.5))):Math.max(1,Math.min(2,w.zoom+(a==='zoomin'?.5:-.5)));commit(n);break}
 case 'travel':{if(w.atlasData){let map=mapFor(w),route=AtlasCore.route(map,w.pos,pick);if(!route||route.path.length<2||!AtlasCore.fogVisible(map,w,pick))throw Error('Sem rota revelada para o destino.');let to=route.path[1],n=C.note(s,action(),'Viagem').state;const window=LivingWorld.travelWindow(w.living,map,w,to);if(window.interrupted){world(n).hours=window.at;tab='Mundo Vivo';publish(n,narrate('vocês interrompem a preparação da viagem: um acontecimento exige atenção antes da partida.'));break}n.world=AtlasCore.travel(map,world(n),to);n.world.aid=null;n.scene='atlas-q'+map.get(to).q+'-r'+map.get(to).r;tab='Atlas';await publishScene(n,narrate('vocês chegam a '+map.get(to).name+' após 25 milhas. '+intro(n.world,n)),{intent:'Viajar 25 milhas',destination:to});break}let to=atlas.get(pick);if(distance(atlas.get(w.pos),to)!==1)throw Error('Escolha um hex adjacente.');let n=C.note(s,action(),'Viagem').state,nw=world(n);nw.pos=pick;nw.aid=null;nw.hours+=8;nw.miles+=25;if(!nw.visited.includes(pick))nw.visited.push(pick);nw.side='oeste';n.scene='hex-'+(to.q+2)+'-'+(to.r+2);tab='Cena';await publishScene(n,narrate('vocês chegam a '+to.name+' após 25 milhas. '+(nw.profile==='Imersivo'?intro(nw,n):'É '+time(nw)+'.')),{intent:'Viajar 25 milhas'});break}
 case 'ask':{let who=npc(w);if(!who)throw Error('Ninguém aqui para responder.');await sceneNote(who==='Iria'?'Iria abre a mão. A poeira deixou a marca de uma bobina em sua palma. “Meu irmão, Teren. Levou a outra peça para a estação, a leste daqui.”':who==='Sela'?'Sela estende um mapa de pano. “Da ponte, siga um hex a leste. A estação ainda recebe corrente.”':'Teren encosta a bobina na parede. “Vou cortar o sinal. Minha irmã ainda está esperando na ponte?”');break}
 case 'inspect':prepare('Examinar o emissor','intelecto',4,1,'inspect');break;
 case 'cross':prepare('Cruzar a ponte','velocidade',4,0,'cross');break;
 case 'rescue':prepare('Abrir a comporta','potencia',w.story.latch?2:3,0,'rescue');break;
 case 'listen':await sceneNote('Três pancadas, uma pausa, mais três. “Empurre a lingueta de baixo!”, grita alguém lá dentro.',v=>v.story.latch=true);break;
 case 'survey':prepare('Reconhecer o terreno','intelecto',2,C.skillRank(hero(),'reconhecer o terreno',w.hours));break;
 case 'finish':await sceneNote('Iria solta sua manga. “Ele ficou para desligar a máquina? É a cara dele.” Sob o arco, a última imagem atravessa o rio e se desfaz. A ponte guarda apenas as sombras de vocês.',v=>v.story.closed=true);break;
 case 'collect':{if(!w.story.discovered||w.pos!=='0,0')throw Error('Cifra ainda não localizada.');let r=C.collect(s,action(),N.item,'emissor');await publishScene(r.state,hero().nome+' desprende a cifra do emissor e a guarda na mochila.',{intent:'Recolher a cifra'});break}
 case 'roll':await resolve();break;case 'cancel':commit(C.cancel(s,s.pending.id));break;
 case 'act':{const draft=get('free').value;masterDraft=draft;try{await free(draft);masterDraft='';if(get('free'))get('free').value=''}catch(err){if(get('free'))get('free').value=draft;throw err}break}
 case 'master-renarrate':{if(s.pending||s.combat?.active)throw Error('Conclua a decisão pendente.');const ev=s.events.at(-1);if(!ev||ev.mission!==s.mission)throw Error('Não há cena confirmada.');await renarrateCurrent(ev.id,ev.confirmedOutcome||w.line||intro(w),{intent:'Narrar a cena confirmada'});break}
 case 'voice':speak(w.line||intro(w),w);break;case 'silence':hush();break;
 case 'dictate':{if(window.AndroidParity?.startSpeechToText){AndroidParity.startSpeechToText();status('Dite em português…');break}const Rec=window.SpeechRecognition||window.webkitSpeechRecognition;if(!Rec)throw Error('Use o microfone do teclado para ditar neste aparelho.');let rec=new Rec();rec.lang='pt-BR';rec.onresult=e=>{const box=get('free'),spoken=String(e.results[0][0].transcript||'').trim();if(box&&spoken){box.value=(box.value&&!/\s$/.test(box.value)?box.value+' ':box.value)+spoken;masterDraft=box.value;status('Texto ditado. Revise antes de enviar.')}};rec.onerror=()=>status('Ditado indisponível. Use o microfone do teclado.');rec.start();break}
 case 'sample':nativeAmbience=false;window.TableAudio?.stop?.('ambience');if(!w.volume)throw Error('Aumente o volume do ambiente para ouvir.');await ambience(ambientProfile(w),w.volume);break;
 case 'add':{let name=get('companion').value.trim();if(!name)throw Error('Digite o nome do companheiro.');let n=clone(s),h=readCreation('comp',name,'h-'+uid(),'curadoria');n.heroes.push(h);n.present.push(h.id);n.rev++;commit(n);break}
 case 'opinions':opinions();break;
 case 'approve':{let proposal=w.proposal;if(!MasterKernel.validAid(s,w,proposal,hero().id,'curadoria')){let n=clone(s);world(n).proposal=null;commit(n);throw Error('Proposta não está mais disponível nesta cena.')}if(MasterKernel.validAid(s,w,w.aid,hero().id))throw Error('Já existe apoio disponível.');let r=C.note(s,N.action(s,uid(),proposal.id),proposal.text);world(r.state).aid=MasterKernel.aidStamp(r.state,world(r.state),proposal.id,hero().id);publish(r.state,proposal.text.replace('propõe:','age:'));break}
 case 'reject':{let n=clone(s);world(n).proposal=null;commit(n);break}
 case 'connect':{let model=get('model').value.trim();if(!/^[\w./-]+$/.test(model))throw Error('Nome de modelo inválido.');const entered=get('key').value.trim();if(entered){apiKey=entered;if(window.AndroidGemini?.saveApiKey&&!window.AndroidGemini.saveApiKey(entered))throw Error('Não foi possível salvar a chave no armazenamento seguro.')}let n=clone(s);world(n).model=model;world(n).stream=!!get('stream-sse')?.checked;world(n).allowModelFallback=!!get('model-fallback')?.checked;commit(n);status('Configuração aplicada: '+model+(world(n).stream?' (SSE)':'')+(world(n).allowModelFallback?' · fallback 3.5/2.5 ativo':' · modelo estrito')+(hasConfiguredKey()?' · chave configurada':''));break}
 case 'clear-key':{apiKey='';try{window.AndroidGemini?.clearApiKey?.()}catch(_){}if(get('key'))get('key').value='';render();status('Chave Gemini removida da sessão e do aparelho.');break}
 case 'chat':{const q=get('question').value.trim();if(!q)throw Error('Escreva a pergunta.');const localAns=localChat(q);if(localAns)lastMasterDiagnostic={origin:'local',requestedModel:'-',acceptedModel:'-',route:'local-chat',httpStatus:0,contentType:'text/plain',firstChunkMs:0,totalMs:0,outcome:'ok',destination:'chat',error:''};let answer=localAns||await remote(q,true);let n=clone(s);world(n).chat.push({role:'Você',text:q},{role:'Mestre',text:answer});commit(n);break}
 case 'next':{rosterLock();if(w.living?.pending.length)throw Error('Resolva o encontro antes de iniciar outra expedição.');const choice=get('next-adventure')?.value||'ponte';if(choice.startsWith('atlas-builtin-')){const region=bundledRegions()[Number(choice.slice(14))];if(!region)throw Error('Região não incluída.');await startAtlas(region.atlas);break}const adv=(globalThis.Adventures?.CATALOG||[]).find(a=>a.id===choice);if(!adv)throw Error('Aventura inválida.');const title=adv.title||choice;if(!confirm('Iniciar '+title+' com as fichas existentes?'))break;const sceneId=adv.startScene||'margem-oeste';let n=C.newMission(s,choice==='ponte'?'vale-'+uid():choice+'-'+uid(),sceneId,expeditionMembers());if(choice==='ponte')n.resources.emissor=1;n.world=expeditionPreferences(w);saveRegionalState(n);selected=n.present[0];tab='Cena';pick='0,0';let line=intro(n.world,n),r=C.note(n,N.action(n,uid()),line);await publishScene(r.state,line,{intent:'Abertura da nova aventura',opening:true});break}
 case 'export':{let backup=clone(s);if(w.atlasData){const img=mapImage(w);if(img)backup.backupMapImage=img}let raw=JSON.stringify(backup,null,2);if(window.AndroidBackup){AndroidBackup.exportJson(raw);break}let url=URL.createObjectURL(new Blob([raw],{type:'application/json'})),link=document.createElement('a');link.href=url;link.download='braseiro-numenera.json';link.click();setTimeout(()=>URL.revokeObjectURL(url),2000);break}
 }}
window.braseiroBack=function(){if(PhysicalDice.cancel())return true;if(!s)return false;if(tabHistory.length){tab=tabHistory.pop();render();return true}if(tab!=='Cena'){tab='Cena';render();return true}return false};
function guard(fn){Promise.resolve().then(fn).catch(err=>status(err.message||String(err)))}
document.addEventListener('click',e=>{const hex=e.target.closest('[data-hex]'),b=e.target.closest('button[data-act]');if(hex){pick=hex.dataset.hex;render()}else if(b&&!b.disabled)guard(()=>handle(b.dataset.act))});
document.addEventListener('keydown',e=>{if(e.target.dataset.hex&&['Enter',' '].includes(e.key)){e.preventDefault();pick=e.target.dataset.hex;render()}});
document.addEventListener('change',event=>guard(async()=>{const el=event.target,k=el.id;
 if(k==='combat-tactical'&&el.checked&&get('combat-tactical-2d')){get('combat-tactical-2d').checked=false;return}
 if(k==='combat-tactical-2d'&&el.checked&&get('combat-tactical')){get('combat-tactical').checked=false;return}
 if(k==='combat-weapon'&&get('combat-manual-weapon')&&get('combat-equipped')){get('combat-manual-weapon').checked=true;get('combat-equipped').checked=false;return}
 if(k==='combat-equipped'&&el.checked&&get('combat-manual-weapon')){get('combat-manual-weapon').checked=false;return}
 if(k==='combat-manual-weapon'&&el.checked&&get('combat-equipped')){get('combat-equipped').checked=false;return}
 if(busy)throw Error('Conclua ou cancele a resposta do Mestre antes de alterar configurações.');
 if(el.dataset.channel){window.TableAudio?.volume?.(el.dataset.channel,Number(el.value));return}
 if(k.startsWith('cast-voice-')){let n=clone(s);world(n).castVoices??={};world(n).castVoices[k.slice(11)]=el.value;commit(n);return}
 if(k==='audio-files'){const count=await SoundLibrary.importFiles(Array.from(el.files));status(count+' gravações importadas. Toque em Buscar / atualizar biblioteca.');return}
 if(/^(new|comp)-strict$/.test(k)){const prefix=k.replace(/-strict$/,'');get(prefix+'-type').dispatchEvent(new Event('change',{bubbles:true}));return}
 if(/^(new|comp)-type$/.test(k)){const choice=get(k.replace(/-type$/,'-type-ab'));const ext=get(k.replace(/-type$/,'-extended')),second=get(k.replace(/-type$/,'-type-ab2'));if(choice)choice.innerHTML=option('','Manual / nenhuma','')+(RulesCatalog.TYPES[el.value]||[]).filter(ab=>ab.tier===1).map(ab=>option(ab.id,ab.name,'')).join('');if(ext)ext.hidden=!['Glint','Seeker'].includes(el.value)&&!get(k.replace(/-type$/,'-strict'))?.checked;if(second)second.innerHTML=choice.innerHTML;return}
 if(k==='atlas-image'&&el.files[0]){const w=world(),file=el.files[0],rev=generation;if(!w.atlasData||busy||s.pending||s.combat?.active||w.recoveryDraft||w.intrusionDraft)throw Error('Conclua as decisões pendentes.');if(!['image/png','image/jpeg','image/webp'].includes(file.type)||file.size>6*1024*1024)throw Error('Use PNG, JPEG ou WebP de até 6 MB.');let bmp=await createImageBitmap(file),width=bmp.width,height=bmp.height;bmp.close();if(width>12000||height>12000)throw Error('Dimensão máxima: 12000 px por eixo.');const data=await new Promise((resolve,reject)=>{let f=new FileReader();f.onload=()=>resolve(f.result);f.onerror=reject;f.readAsDataURL(file)});if(rev!==generation)throw Error('A campanha mudou durante a importação.');mapDraft={key:imageKey(w),width,height,data};const meta=w.atlasData.imageCalibration;if(meta&&meta.width===width&&meta.height===height&&crypto.subtle){const digest=Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',await file.arrayBuffer()))).map(x=>x.toString(16).padStart(2,'0')).join('');if(rev!==generation)return;if(digest===meta.sha256){const cal=AtlasCore.calibrate(meta.a,meta.b,width,height,meta.source,meta.c||null);storage.setItem(imageKey(w),JSON.stringify({data,cal}));mapDraft=null;render();status('Imagem do pacote conferida por SHA-256 e calibrada automaticamente.');return}}render();return}
 if(k==='atlas-destination'){if(!mapFor(world()).has(el.value)||!AtlasCore.fogVisible(mapFor(world()),world(),el.value))throw Error('Destino indisponível.');pick=el.value;render();return}
 if(k==='atlas-import'&&el.files[0]){
 if(!s||s.pending||s.combat?.active||world().recoveryDraft||world().intrusionDraft||busy)throw Error('Resolva as decisões pendentes.');
 if(el.files[0].size>24*1024*1024)throw Error('Pacote acima de 24 MB.');
 const rev=generation,raw=JSON.parse(await el.files[0].text());
 if(raw.format==='braseiro-atlas-pack-v1'){const pack=await readAtlasPackage(raw);if(rev!==generation)throw Error('A campanha mudou durante a importação.');atlasPackage=pack;render();status('Escolha uma região do pacote conferido.');return}
 if(rev!==generation)throw Error('A campanha mudou durante a importação.');await startAtlas(raw);return;
 }
 if(k==='hero-import'&&el.files[0]){if(!s||s.pending||s.combat?.active||world().recoveryDraft||world().intrusionDraft)throw Error('Resolva as decisões pendentes antes de importar.');const raw=JSON.parse(await el.files[0].text()),h=C.importHero(raw,'h-'+uid());if(!confirm('Adicionar '+h.nome+' à companhia?'))return;let n=clone(s);n.heroes.push(h);n.present.push(h.id);n.rev++;commit(n);return}
 if(k==='backup'&&el.files[0]){const raw=JSON.parse(await el.files[0].text()),img=raw.backupMapImage;delete raw.backupMapImage;const n=C.validate(raw);validateAtlasArchive(n);migrate(n);if(n.world&&(!mapFor(n.world).has(n.world.pos)||!Array.isArray(n.world.chat)||!Array.isArray(n.world.visited)||!n.world.story))throw Error('Atlas do backup inválido.');if(s&&!confirm('Restaurar este backup sobre a campanha atual?'))return;if(img){if(!n.world?.atlasData||!/^data:image\/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+$/.test(img.data||'')||img.data.length>8*1024*1024||!img.cal||!Number.isInteger(img.cal.width)||!Number.isInteger(img.cal.height)||img.cal.width<=0||img.cal.height<=0||img.cal.width>12000||img.cal.height>12000||![img.cal.x,img.cal.y,img.cal.c,img.cal.d,img.cal.pixelsPer25Miles].every(Number.isFinite)||Math.hypot(img.cal.c,img.cal.d)<1||typeof img.cal.source!=='string')throw Error('Imagem cartográfica do backup inválida.');storage.setItem(imageKey(n.world,n.id),JSON.stringify(img))}hush();stopAmbience();tab='Cena';tabHistory=[];pick=world(n).pos;selected='';commit(n);return}
 if(el.dataset.npcPortrait&&el.files[0]){rosterLock();const id=el.dataset.npcPortrait,rev=generation;if(!MasterKernel.presentNpcs(s,world()).some(n=>n.id===id))throw Error('NPC ausente.');const portrait=await cropPortrait(el.files[0]);if(rev!==generation)throw Error('Cena mudou durante a importação.');const n=clone(s);world(n).npcPortraits??={};world(n).npcPortraits[id]=portrait;commit(n);return}
 if(el.dataset.portrait&&el.files[0]){if(s.pending||world().recoveryDraft||world().intrusionDraft)throw Error('Conclua a decisão pendente.');const id=el.dataset.portrait,file=el.files[0],rev=generation,bmp=await createImageBitmap(file),canvas=document.createElement('canvas');canvas.width=canvas.height=144;const size=Math.min(bmp.width,bmp.height);canvas.getContext('2d').drawImage(bmp,(bmp.width-size)/2,(bmp.height-size)/2,size,size,0,0,144,144);bmp.close();if(rev!==generation)return;let n=clone(s);n.heroes.find(h=>h.id===id).portrait=canvas.toDataURL('image/jpeg',.82);commit(n);return}
 if(k==='scene-import-file'&&el.files[0]){const campaign=s.id,sceneKey=scopedSceneKey(),file=el.files[0];if(!['image/png','image/jpeg','image/webp'].includes(file.type)||file.size>6*1024*1024)throw Error('Use PNG, JPEG ou WebP de até 6 MB.');const dataUrl=await new Promise((res,rej)=>{const fr=new FileReader();fr.onload=()=>res(fr.result);fr.onerror=rej;fr.readAsDataURL(file)});if(s?.id!==campaign||scopedSceneKey()!==sceneKey)throw Error('A cena mudou durante a importação.');mediaDraft={kind:'scene',sceneId:s.scene,sceneKey,campaign,rev:s.rev,dataUrl,source:'galeria'};render();return}
 if(k==='effort'){let p=clone(s.pending);p.task.esforco=Number(el.value);commit(C.prepare(C.cancel(s,p.id),p));return}
 if(!s)return;if(k==='model-preset'&&el.value){if(get('model'))get('model').value=el.value;return}let n=clone(s),w=world(n);if(k.startsWith('mode-')){if(s.pending||s.combat?.active||w.recoveryDraft||w.intrusionDraft)throw Error('Resolva a decisão pendente ou o combate.');n.heroes.find(h=>h.id===k.slice(5)).controle=el.value;w.proposal=null;n.rev++}
 else if(k==='table-theme')w.theme=el.value;else if(['rate','volume'].includes(k))w[k]=Number(el.value);else if(k==='dice-palette')w.dicePalette=el.value;else if(k==='dice-material')w.diceMaterial=el.value;else if(k==='dice-sound')w.diceSound=el.value==='on';else if(k==='auto')w.auto=el.value==='on';else if(['profile','voice'].includes(k)){w[k]=el.value;if(k==='voice'&&window.AndroidVoice?.setVoice)AndroidVoice.setVoice(el.value)}else return;
 commit(n);if(k==='volume')await ambience(ambientProfile(w),w.volume)
}));
window.onAndroidVoiceStatus=function(message){const node=get('tts-status');if(node)node.textContent=message;if(!busy&&node)render();status(message)};
window.onAndroidTtsEvent=function(event){if(event==='error')status('O motor TTS não conseguiu reproduzir um trecho. Confira a voz selecionada.')};
window.onAndroidMediaImported=function(kind,rawJson){
 try{
  const obj=typeof rawJson==='string'?JSON.parse(rawJson):rawJson;
  if(!obj?.dataUrl||!s||busy||physicalRollPending)return;
  if(kind&&kind.startsWith('portrait-')){
   const hid=kind.slice(9),n=clone(s),h=n.heroes.find(x=>x.id===hid);
   if(!h)return;
   h.portrait=obj.dataUrl;
   MediaStore.saveRecord({id:'portrait-'+s.id+'-'+hid,kind:'portrait',heroId:hid,dataUrl:obj.dataUrl,source:'galeria'}).catch(()=>{});
   tab='Grupo';commit(n);status('Retrato importado para '+h.nome+'.');return;
  }
  mediaDraft={kind:'scene',sceneId:s.scene,sceneKey:scopedSceneKey(),campaign:s.id,rev:s.rev,dataUrl:obj.dataUrl,source:kind==='shared'?'compartilhamento':'galeria'};tab='Cena';render();status('Prévia de imagem importada pronta para confirmar.');
 }catch(_){}
};
function migrateBundledAtlas(state){
 const w=state?.world;
 if(!w?.atlasData||w.atlasData.id!=='nono-mundo-grade-original-v2'||w.atlasData.imageCalibration?.c)return false;
 const target=bundledRegion(w.atlasData.id)?.atlas;
 if(!target?.imageCalibration?.c)return false;
 const oldAtlas=w.atlasData,oldMeta=oldAtlas.imageCalibration,newMeta=target.imageCalibration;
 const oldMap=AtlasCore.load(oldAtlas),newMap=AtlasCore.load(target);
 const oldRef=atlasReference(oldAtlas);
 const hasCheckpointRef=Object.values(state.checkpoints||{}).some(cp=>cp.world?.atlasRef&&sameAtlas(oldAtlas,cp.world.atlasRef));
 if(hasCheckpointRef){
  state.atlasArchive??={};
  if(!state.atlasArchive[oldRef.edition])state.atlasArchive[oldRef.edition]={atlas:oldAtlas};
 }
 let oldCal=null,newCal=null;
 try{if(oldMeta)oldCal=AtlasCore.calibrate(oldMeta.a,oldMeta.b,oldMeta.width,oldMeta.height,oldMeta.source,oldMeta.c||null)}catch(_){}
 if(newMeta)newCal=AtlasCore.calibrate(newMeta.a,newMeta.b,newMeta.width,newMeta.height,newMeta.source,newMeta.c||null);
 const poiToNewHex=new Map();
 for(const [nk,nh] of newMap)for(const p of nh.pois||[])poiToNewHex.set(p.id,nk);
 const newEntries=[...newMap.entries()],memo=new Map();
 const remapHex=oldKey=>{
  if(memo.has(oldKey))return memo.get(oldKey);
  let res=newMap.has(oldKey)?oldKey:target.start;
  const oldH=oldMap.get(oldKey);
  if(oldH){
   const matchedPoi=(oldH.pois||[]).find(p=>poiToNewHex.has(p.id));
   if(matchedPoi)res=poiToNewHex.get(matchedPoi.id);
   else if(oldCal&&newCal){
    const pt=AtlasCore.project(oldH.q,oldH.r,oldCal);
    let bestKey=null,bestD2=Infinity;
    for(let dq=-3;dq<=3;dq++)for(let dr=-3;dr<=3;dr++){
     const ck=(oldH.q+dq)+','+(oldH.r+dr),ch=newMap.get(ck);if(!ch)continue;
     const np=AtlasCore.project(ch.q,ch.r,newCal),d2=(pt.x-np.x)**2+(pt.y-np.y)**2;
     if(d2<bestD2){bestD2=d2;bestKey=ck}
    }
    if(!bestKey)for(const [ck,ch] of newEntries){
     const np=AtlasCore.project(ch.q,ch.r,newCal),d2=(pt.x-np.x)**2+(pt.y-np.y)**2;
     if(d2<bestD2){bestD2=d2;bestKey=ck}
    }
    if(bestKey)res=bestKey;
   }
  }
  memo.set(oldKey,res);
  return res;
 };
 w.pos=remapHex(w.pos);
 w.visited=[...new Set((Array.isArray(w.visited)?w.visited:[w.pos]).map(remapHex).filter(k=>newMap.has(k)))];
 if(!w.visited.includes(w.pos))w.visited.push(w.pos);
 if(w.terrainOverrides&&typeof w.terrainOverrides==='object'){
  const nextOverrides={};
  for(const [ok,ov] of Object.entries(w.terrainOverrides))nextOverrides[remapHex(ok)]=ov;
  w.terrainOverrides=nextOverrides;
 }
 if(w.living&&typeof w.living==='object'){
  for(const npc of w.living.npcs||[])if(npc.hex)npc.hex=remapHex(npc.hex);
  const fixEv=ev=>{
   if(ev.hex)ev.hex=remapHex(ev.hex);
   if(ev.kind==='move'&&ev.destination){
    let dest=remapHex(ev.destination);
    const eh=newMap.get(ev.hex),dh=newMap.get(dest);
    if(!dh||dh.passable===false||AtlasCore.dist(eh,dh)!==1){
     const nbs=AtlasCore.neighbors(newMap,ev.hex);
     if(nbs.length){
      if(dh&&newCal){
       const dp=AtlasCore.project(dh.q,dh.r,newCal);
       nbs.sort((ka,kb)=>{const ha=newMap.get(ka),hb=newMap.get(kb),pa=AtlasCore.project(ha.q,ha.r,newCal),pb=AtlasCore.project(hb.q,hb.r,newCal);return ((pa.x-dp.x)**2+(pa.y-dp.y)**2)-((pb.x-dp.x)**2+(pb.y-dp.y)**2)});
      }
      dest=nbs[0];
     }
    }
    ev.destination=dest;
   }
  };
  for(const ev of w.living.agenda||[])fixEv(ev);
  for(const ev of w.living.history||[])fixEv(ev);
 }
 if(typeof state.scene==='string'&&/^atlas-q-?\d+-r-?\d+$/.test(state.scene)&&newMap.has(w.pos)){
  const nh=newMap.get(w.pos);state.scene='atlas-q'+nh.q+'-r'+nh.r;
 }
 w.atlasData=clone(target);
 return true;
}
function migrate(state){
 let changed=false;
 if(state.world?.pendingNarration){const pending=state.world.pendingNarration,ev=state.events.find(e=>e.id===pending.eventId);if(ev&&typeof pending.fallback==='string'){ev.text=ev.confirmedOutcome&&ev.text?.startsWith(ev.confirmedOutcome)?ev.text:pending.fallback;state.world.line=ev.text}delete state.world.pendingNarration;changed=true}
 if(!state.world){const w=world(state);w.story.discovered=state.events.some(x=>x.mission===state.mission&&x.description==='Examinar o emissor'&&x.success);w.line=state.events.filter(x=>x.mission===state.mission).at(-1)?.text||'';changed=true}
 // Perícias diárias antigas usam dias de 24 h. Não reativar benefícios expirados.
 for(const h of state.heroes){const f=h.flexSkill;if(f&&f.dayLength!==28){if(f.day===Math.floor(state.world.hours/24))h.flexSkill={...f,day:Math.floor(state.world.hours/28),dayLength:28};else delete h.flexSkill;changed=true;}}
 if(LivingWorld.migrateCanonicalFactions?.(state.world?.living))changed=true;
 if(migrateBundledAtlas(state))changed=true;
 if(migrateSceneArt(state))changed=true;
 return changed;
}
window.onAndroidSpeechResult=function(raw){
 try{
  const obj=typeof raw==='string'?JSON.parse(raw):raw;
  if(!obj?.ok){if(obj?.error)status(obj.error);return}
  const spoken=String(obj.text||'').trim();if(!spoken)return;
  const box=get('free');
  if(box){box.value=(box.value&&!/\s$/.test(box.value)?box.value+' ':box.value)+spoken;masterDraft=box.value;status('Texto ditado. Revise antes de enviar.')}
  else{masterDraft=(masterDraft&&!/\s$/.test(masterDraft)?masterDraft+' ':masterDraft)+spoken;status('Fala capturada; abra a cena para revisar.')}
 }catch(_){}
};
if(s){try{const recovering=!!s.world?.pendingNarration;validateAtlasArchive(s);const upgraded=migrate(s),populationBefore=s.world?.living?.populationVersion;AtlasCore.validateWorld(s.world);validateLiving(s.world);pick=world(s).pos;selected=livingHeroes(s)[0]?.id||'';if(recovering||upgraded||populationBefore!==s.world?.living?.populationVersion){saveCampaignSlot(s);storage.setItem(KEY,JSON.stringify(s))}}catch(e){s=null;status('Campanha inválida. Restaure um backup válido.')}}
render();
