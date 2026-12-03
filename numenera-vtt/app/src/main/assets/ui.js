'use strict';
const C=Cypher,N=Numenera,KEY='braseiro.cypher.save.v1',app=document.querySelector('#app'),tabs=document.querySelector('#tabs');
const labels={potencia:'Potência',velocidade:'Velocidade',intelecto:'Intelecto'};
const modes={jogador:'Eu controlo',mestre:'Mestre controla',curadoria:'Mestre propõe, eu decido'};
const uid=()=>crypto.randomUUID?.()||Date.now().toString(36)+Math.random().toString(36).slice(2);
const esc=value=>String(value??'').replace(/[<>&"']/g,c=>({'<':'&lt;','>':'&gt;','&':'&amp;','"':'&quot;',"'":'&#39;'}[c]));
const clone=value=>JSON.parse(JSON.stringify(value));
const status=msg=>document.querySelector('#message').textContent=msg;
const btn=(id,label,off=false,cls='')=>'<button data-act="'+id+'" class="'+cls+'" '+(off?'disabled':'')+'>'+esc(label)+'</button>';
const option=(v,label,current)=>'<option value="'+esc(v)+'" '+(v===current?'selected':'')+'>'+esc(label)+'</option>';
const field=(id,label,body)=>'<label>'+label+'<select id="'+id+'">'+body+'</select></label>';
let s=null,tab='Cena',pick='0,0',selected='',busy=false,apiKey='',generation=0;
try{const raw=localStorage.getItem(KEY);if(raw)s=C.validate(JSON.parse(raw))}catch(err){status('Falha ao abrir campanha. Importe seu backup.')}
function initial(){return {pos:'0,0',hours:16,miles:0,zoom:1,profile:'Imersivo',rate:1,volume:0,auto:false,voice:'',model:'gemini-2.5-flash',side:'oeste',chat:[],visited:['0,0'],story:{},line:'',proposal:null}}
function world(state=s){return state.world??(state.world=initial())}
function hero(){return s.heroes.find(h=>h.id===selected)||s.heroes.find(h=>s.present.includes(h.id))}
function action(id=uid()){return N.action(s,id,hero().id)}
function commit(n){const validated=C.validate(n);validateLiving(validated.world);AtlasCore.validateWorld(validated.world);localStorage.setItem(KEY,JSON.stringify(validated));s=validated;generation++;render()}
function npc(w){if(w.atlasData)return LivingWorld.present(w.living,w.pos).map(n=>n.name).join(', ');if(w.pos==='0,0'&&w.side==='oeste')return 'Iria';if(w.pos==='-1,1')return 'Sela';if(w.pos==='1,0'&&w.story.rescued)return 'Teren';return ''}
function time(w){const m=Math.floor(w.hours*60+1e-6),day=Math.floor(m/1440)+1,h=Math.floor(m%1440/60),min=m%60;return 'Dia '+day+' · '+String(h).padStart(2,'0')+'h'+(min?String(min).padStart(2,'0'):'')}
function weather(w){return AtlasCore.conditions(mapFor(w),w).weather}
const importedMaps=new WeakMap();
function mapFor(w){if(!w.atlasData)return atlas;let m=importedMaps.get(w.atlasData);if(!m){m=AtlasCore.load(w.atlasData);importedMaps.set(w.atlasData,m)}return m}
function validateLiving(w){if(!w?.atlasData)return;if(!w.living)w.living=LivingWorld.start(w.hours);LivingWorld.validate(w.living,mapFor(w));if(w.living.clock!==w.hours)throw Error('Relógio do Mundo Vivo incompatível.')}
function worldContext(w){return LivingWorld.context(w.living,w.pos)}
function npcTokens(w){return w.atlasData?LivingWorld.present(w.living,w.pos).map(n=>token({nome:n.name})).join(''):npc(w)?token({nome:npc(w)}):''}
function place(w){if(w.atlasData)return mapFor(w).get(w.pos).name;return atlas.get(w.pos).name+(w.pos==='0,0'?' · margem '+w.side:'')}
function intro(w){if(w.atlasData){let h=mapFor(w).get(w.pos);return 'Vocês estão em '+h.name+' · terreno: '+h.terrain+'. '+(h.intro||'Que direção desejam explorar?')}if(w.pos==='0,0'&&w.side==='oeste')return 'Iria agarra sua manga e aponta para o homem de luz sob o arco. “É meu irmão. Hoje cedo ele levou uma bobina até a estação. Por que a ponte está mostrando a volta dele?”';return atlas.get(w.pos).intro}
function available(w){if(w.atlasData)return [['survey','Reconhecer o terreno']];if(w.pos==='0,0')return [...(npc(w)?[['ask','Perguntar quem atravessou']]:[]),['inspect','Examinar o emissor'],['cross','Cruzar a ponte'],...(w.story.discovered&&s.resources.emissor>0?[['collect','Recolher a cifra revelada']]:[]),...(npc(w)&&w.story.rescued&&!w.story.closed?[['finish','Contar a Iria onde está Teren']]:[])];
 if(w.pos==='1,0')return w.story.rescued?[['ask','Conversar com Teren']]:[['rescue','Abrir a comporta'],['listen','Ouvir as batidas']];
 return [...(npc(w)?[['ask','Pedir orientação a Sela']]:[]),['survey','Reconhecer o terreno']]}
function creationForm(prefix){
 const typeField=field(prefix+'-type','Tipo',['Glaive','Nano','Jack'].map(x=>option(x,x,'Jack')).join(''));
 return '<details><summary>Personalizar ficha clássica</summary>'+typeField+'<label>Descritor livre (sem efeitos automáticos)<input id="'+prefix+'-desc" maxlength="80"></label>'+field(prefix+'-official-desc','Descritor clássico (aplicar efeitos)',option('','Manual','')+Object.keys(C.descriptors).map(x=>option(x,x,'')).join(''))+'<label>Áreas de conhecimento para Erudito (3) ou Inteligente (1)<input id="'+prefix+'-knowledge" maxlength="240" placeholder="história; geografia; numenera"></label><label>Foco (registro manual)<input id="'+prefix+'-focus" maxlength="100"></label><p>Bases: Glaive 11/10/7 · Nano 7/9/12 · Jack 10/10/10. Distribua 6 pontos adicionais.</p>'+C.stats.map(k=>'<label>'+labels[k]+'<input type="number" id="'+prefix+'-'+k+'" min="0" max="6" value="2"></label>').join('')+field(prefix+'-edge','Margem (Jack)',C.stats.map(k=>option(k,labels[k],'intelecto')).join(''))+'<label>Perícia inicial (Glaive: equilíbrio, escalar, saltar ou nadar; Jack: escolha livre; Nano: numenera)<input id="'+prefix+'-skill" maxlength="80"></label><label>Habilidades escolhidas (separe por ponto e vírgula)<input id="'+prefix+'-abilities" maxlength="200"></label><p>O descritor clássico aplica benefícios numéricos e categorias de perícia; vínculos, itens adicionais, foco e habilidades exigem adjudicação. Cifras e armas iniciais devem ser selecionadas pelo Mestre.</p></details>';
}
function readCreation(prefix,name,id,control){
 const v=k=>get(prefix+'-'+k)?.value||'';
 return C.createClassHero({id,nome:name,tipo:v('type'),descritor:v('desc').trim(),foco:v('focus').trim(),controle:control,points:Object.fromEntries(C.stats.map(k=>[k,Number(v(k))])),margem:v('edge'),skill:v('skill').trim(),abilities:v('abilities').split(';').map(x=>x.trim()).filter(Boolean),officialDescriptor:v('official-desc'),knowledge:v('knowledge').split(';').map(x=>x.trim()).filter(Boolean)});
}
function opening(){return '<section><div class="eyebrow">Expedição ao Nono Mundo</div><h1>A ponte que se lembra</h1><p>Uma imagem atravessa a ponte antes do homem que deveria projetá-la. Na margem, a irmã dele espera uma explicação.</p><label>Nome do herói<input id="name" maxlength="60" placeholder="Explorador"></label>'+btn('start','Entrar com ficha de demonstração',false,'primary')+creationForm('new')+btn('start-custom','Criar herói e iniciar campanha')+'</section>'+backupImport()}
function backupImport(){return '<label>Restaurar campanha<input type="file" id="backup" accept=".json,application/json"></label>'}
function token(h){return '<span class="token">'+(h.portrait?'<img alt="" src="'+esc(h.portrait)+'">':'<i>'+esc(h.nome[0])+'</i>')+esc(h.nome)+'</span>'}
function scene(w){const h=hero(),p=s.pending;
 return '<section class="scene"><div class="eyebrow">'+esc(time(w)+' · '+weather(w))+'</div><h1>'+esc(place(w))+'</h1><div class="tokens">'+s.heroes.filter(x=>s.present.includes(x.id)).map(token).join('') +npcTokens(w)+'</div><p id="result">'+esc(w.line||intro(w))+'</p>'+btn('voice','Ouvir Mestre')+' '+btn('silence','Parar voz')+'</section>'+
 '<section><h2>'+esc(p?'Teste pendente':'Sua vez, '+(h?.nome||'viajante'))+'</h2>'+
 (p?'<p>'+esc(p.description)+' · '+labels[p.task.stat]+'</p><div class="stats">Dificuldade '+p.quote.base+' → '+p.quote.dificuldade+' · Alvo '+p.quote.alvo+(p.quote.recursos?' · Apoio de companheiro −1 passo':'')+'</div><label>Esforço<select id="effort">'+Array.from({length:s.heroes.find(x=>x.id===p.actor).esforco+1},(_,i)=>option(String(i),i,String(p.task.esforco))).join('')+'</select></label><p>Margem '+p.quote.margem+' · Saldo previsto '+p.quote.saldo+'</p>'+btn('roll','Gastar '+p.quote.custo+' e rolar',false,'primary')+' '+btn('cancel','Cancelar'):
 '<div class="actions">'+available(w).map(([a,b])=>btn(a,b)).join('')+btn('map','Escolher rumo no atlas')+'</div><label>Ação livre<textarea id="free" rows="2" placeholder="O que você faz ou diz?"></textarea></label>'+btn('act','Agir',busy,'primary')+' '+btn('dictate','Ditar ação'))+'</section>'+
 (s.heroes.length>1?'<section><h2>Companheiros</h2>'+btn('opinions','O que os companheiros acham?',!!p)+(w.proposal?'<p>'+esc(w.proposal.text)+'</p>'+btn('approve','Aceitar proposta',!!p)+' '+btn('reject','Recusar proposta',!!p):'')+'</section>':'')}
let mapDraft=null;
function imageKey(w){return 'braseiro.atlas.image.v1.'+encodeURIComponent(s.id)+'/'+encodeURIComponent(w.atlasData.id)}
function mapImage(w){try{const a=JSON.parse(localStorage.getItem(imageKey(w))||'null');return a&&/^data:image\/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+$/.test(a.data)&&a.cal&&Number.isFinite(a.cal.width)&&Number.isFinite(a.cal.height)&&a.cal.source?a:null}catch(_){return null}}
function controlInputs(prefix,label,defaultHex){return '<fieldset><legend>'+label+'</legend><label>Hex q,r<input id="'+prefix+'-hex" value="'+esc(defaultHex)+'"></label><label>X em pixels<input id="'+prefix+'-x" type="number" min="0"></label><label>Y em pixels<input id="'+prefix+'-y" type="number" min="0"></label></fieldset>'}
function mapImagePanel(w,img){let draft=mapDraft?.key===imageKey(w)?mapDraft:null;return '<section><h2>Mapa de referência privado</h2><p>Importe uma imagem PNG, JPEG ou WebP (até 700 KB). Calibre dois centros conhecidos da grade, usando coordenadas em pixels da imagem original. A escala só é válida se esses centros forem conferidos na fonte.</p><label>Imagem local<input type="file" id="atlas-image" accept="image/png,image/jpeg,image/webp"></label>'+(draft?'<p>'+draft.width+' × '+draft.height+' px</p><img alt="Prévia cartográfica" style="width:100%;height:auto" src="'+esc(draft.data)+'"><label>Fonte e página<input id="cal-source" maxlength="300" placeholder="Volume, página, edição"></label>'+controlInputs('cal-a','Centro A',w.pos)+controlInputs('cal-b','Centro B',AtlasCore.neighbors(mapFor(w),w.pos)[0]||'')+btn('atlas-calibrate','Calibrar e salvar imagem',false,'primary'):'')+(img?'<p>Calibração local: '+esc(img.cal.source)+' · '+img.cal.pixelsPer25Miles.toFixed(2)+' px / 25 milhas</p>'+btn('atlas-image-remove','Remover imagem local'):'')+'<p><small>Imagem e calibração ficam neste dispositivo; não integram o backup JSON da campanha. Guarde a imagem original.</small></p></section>'}
function importedAtlasPage(w){
 const map=mapFor(w);if(!map.has(pick))pick=w.pos;
 const h=map.get(pick),here=map.get(w.pos),route=AtlasCore.route(map,w.pos,pick),radius=4/Math.max(1,w.zoom||1);
 const img=mapImage(w),cal=img?.cal||{x:0,y:0,c:60,d:0,pixelsPer25Miles:60};const origin=AtlasCore.project(here.q,here.r,cal),extent=radius*cal.pixelsPer25Miles*1.1;
 const nodes=[...map].filter(([,v])=>AtlasCore.dist(here,v)<=Math.ceil(radius));
 const points=nodes.map(([k,v])=>{let p=AtlasCore.project(v.q,v.r,cal),polygon=AtlasCore.polygon(v.q,v.r,cal).map(p=>p.x+','+p.y).join(' '),font=cal.pixelsPer25Miles*.18;return '<g tabindex="0" role="button" data-hex="'+esc(k)+'" aria-label="'+esc(v.name)+'"><title>'+esc(v.name)+'</title><polygon points="'+polygon+'" fill="'+(colors[v.terrain]||'#45544d')+'" fill-opacity="'+(img?(w.visited.includes(k)?0.12:0.40):v.passable?1:.45)+'" stroke="'+(k===pick?'#ffe1a1':k===w.pos?'#c7ffdf':'#273c37')+'" stroke-width="'+(k===pick||k===w.pos?cal.pixelsPer25Miles*.05:cal.pixelsPer25Miles*.015)+'"/><text x="'+p.x+'" y="'+p.y+'" style="font-size:'+font+'px">'+esc(k===w.pos?'◆':w.visited.includes(k)?'✓':AtlasCore.visiblePois(v,w).length?'•':'')+'</text><text x="'+p.x+'" y="'+(p.y+font*1.4)+'" style="font-size:'+font+'px">'+esc(k)+'</text></g>'}).join('');
 const backdrop=img?'<image href="'+esc(img.data)+'" x="0" y="0" width="'+cal.width+'" height="'+cal.height+'"/>':'';
 const climate=AtlasCore.conditions(map,w);
 const pois=AtlasCore.visiblePois(h,w,pick===w.pos).map(p=>'<article><strong>'+esc(p.name)+'</strong><p>'+esc(p.kind)+' · '+esc(p.source)+'</p>'+((w.discoveredPois||[]).includes(p.id)?'<p>Descoberto.</p>':pick===w.pos?btn('poi-'+encodeURIComponent(p.id),'Registrar descoberta',!!s.pending):'<p>Visite o hex para explorar.</p>')+'</article>').join('');
 const locked=!!s.pending||!!s.combat?.active||!!w.recoveryDraft||!!w.intrusionDraft;
 return '<section><div class="eyebrow">Atlas importado · 25 milhas por hex</div><h1>'+esc(w.atlasData.name)+'</h1><p>'+ (img?'Imagem local calibrada · '+esc(cal.source):'Grade esquemática; importe uma imagem para calibrar.')+'</p><p>'+esc(climate.period)+' · '+esc(climate.weather)+' · '+esc(climate.region)+'</p><svg class="atlas" viewBox="'+[origin.x-extent,origin.y-extent,extent*2,extent*2].join(' ')+'">'+backdrop+points+'</svg><div class="row">'+btn('zoomout','Reduzir',w.zoom<=1)+btn('zoomin','Ampliar',w.zoom>=2)+'</div>'+field('atlas-destination','Selecionar destino',Array.from(map,([k,v])=>option(k,k+' · '+v.name,pick)).join(''))+'<h2>'+esc(h.name)+'</h2><p>Hex '+esc(pick)+' · '+esc(h.terrain)+' · '+(h.passable?'transitável':'bloqueado')+'</p><p>'+(route?route.miles+' milhas · '+route.hours+' h · '+esc(route.path.join(' → ')):'Sem rota conhecida')+'</p>'+btn('travel',route&&route.path.length>1?'Avançar um hex · '+map.get(route.path[1]).hours+' h':'Sem deslocamento',locked||!route||route.path.length<2,'primary')+'<h3>POIs</h3>'+(pois||'<p>Nenhum POI cadastrado.</p>')+'<p>'+w.miles+' milhas percorridas · '+w.visited.length+' hex visitados</p></section>'+mapImagePanel(w,img)+atlasImportPanel();
}
function atlasImportPanel(){return '<section><h2>Importar atlas privado</h2><p>JSON braseiro-atlas-v1. Inicia nova expedição com as mesmas fichas; conserva diário e checkpoints.</p><label>Arquivo de dados do atlas<input type="file" id="atlas-import" accept=".json,application/json"></label></section>'}
function mapPage(w){if(w.atlasData)return importedAtlasPage(w);const h=atlas.get(pick)||atlas.get(w.pos),d=distance(atlas.get(w.pos),h);
 return '<section><div class="eyebrow">Atlas regional</div><h1>Vale dos Ecos</h1><div class="atlas-key"><span>◆ Grupo</span><span>1 hex · 25 milhas</span></div>'+hexMap(w,pick)+'<div class="row">'+btn('zoomout','Reduzir',w.zoom<=1)+btn('zoomin','Ampliar',w.zoom>=2)+'</div><h2>'+esc(h.name)+'</h2><p>'+esc(h.terrain)+' · '+d*25+' milhas em linha hexagonal · '+(w.visited.includes(pick)?'explorado':'inexplorado')+'</p>'+btn('travel',d===0?'Grupo neste hex':d===1?'Viajar 25 milhas · 8h':'Selecione um hex vizinho',d!==1||!!s.pending,'primary')+'<p><small>'+esc(place(w))+' · '+w.miles+' milhas percorridas</small></p></section>'+atlasImportPanel()}
function recoveryPanel(h){
 const w=world(),q=C.recoveryQuote(h),draft=w.recoveryDraft;
 const locked=!!s.pending||!!s.combat?.active||C.damageStage(h)===3||!s.present.includes(h.id)||!!w.intrusionDraft;
 if(draft&&draft.actor===h.id){
  return '<div class="entry"><h3>Distribuir recuperação</h3><p>D6 '+draft.die+' + grau '+h.grau+' = '+(draft.die+h.grau+(h.recoveryBonus||0))+' pontos. Distribua '+Math.min(draft.die+h.grau+(h.recoveryBonus||0),Object.values(q.deficits).reduce((a,b)=>a+b,0))+' pontos.</p>'+C.stats.map(k=>'<label>'+labels[k]+' (faltam '+q.deficits[k]+')<input id="rec-'+k+'" type="number" min="0" max="'+q.deficits[k]+'" value="0"></label>').join('')+btn('recover-confirm','Confirmar recuperação',locked)+'</div>';
 }
 return '<p>Recuperação '+q.etapa+'/4 · '+(q.acoes?'1 ação':q.minutos+' min')+'</p>'+btn('recover-start-'+h.id,'Descansar e rolar d6',locked||!!draft||!Object.values(q.deficits).some(Boolean));
}
function intrusionPanel(w){
 const p=w.intrusionDraft;
 if(p){const actor=s.heroes.find(h=>h.id===p.actor);return '<section><h2>Intrusão do Mestre · decisão pendente</h2><p>'+esc(p.reason)+'</p><p>Personagem: '+esc(actor.nome)+'</p>'+field('xp-recipient','Compartilhar 1 XP com',s.heroes.filter(h=>h.id!==actor.id).map(h=>option(h.id,h.nome,'')).join(''))+btn('intrusion-accept','Aceitar e distribuir 2 XP',s.heroes.length<2)+' '+btn('intrusion-refuse','Recusar (1 XP)',actor.xp<1)+'</section>';}
 return '<section><h2>Intrusão do Mestre · adjudicação manual</h2><label>Complicação<textarea id="intrusion-reason" rows="2" maxlength="500" placeholder="Descreva a complicação oferecida pelo Mestre"></textarea></label>'+btn('intrusion-offer','Registrar oferta',!!s.pending||!!w.recoveryDraft||!hero()||s.heroes.length<2)+(s.heroes.length<2?'<p>Adicione outro personagem para distribuir o XP da intrusão.</p>':'')+'</section>';
}
function die20(){const a=new Uint32Array(1);do{crypto.getRandomValues(a)}while(a[0]>=4294967280);return a[0]%20+1}
function combatPage(){
 const c=s.combat,w=world(),blocked=!!s.pending||!!w.recoveryDraft||!!w.intrusionDraft;
 if(!c?.active)return '<section><h1>Combate</h1><p>Encontro manual · o Mestre define os adversários presentes. Use os dados da criatura consultada no manual.</p><label>Nome<input id="foe-name" value="Sentinela de exemplo" maxlength="80"></label><label>Nível<input id="foe-level" type="number" min="1" max="10" value="2"></label><label>Vitalidade<input id="foe-hp" type="number" min="1" value="6"></label><label>Armadura<input id="foe-armor" type="number" min="0" value="0"></label><label>Dano<input id="foe-damage" type="number" min="0" value="2"></label>'+field('foe-defense','Defesa exigida',C.stats.map(k=>option(k,labels[k],'velocidade')).join(''))+'<label><input id="combat-tactical" type="checkbox"> Usar posições táticas (metros)</label><label>Posição inicial do adversário<input id="foe-position" type="number" value="0" min="-1000" max="1000"></label>'+field('foe-range','Alcance do adversário',['imediata','curta','longa'].map(v=>option(v,v,'imediata')).join(''))+btn('combat-start','Iniciar encontro e rolar iniciativa',blocked||!hero())+(c?'<p>Último encontro encerrado.</p>':'')+'</section>';
 const turn=c.order[c.index],isEnemy=turn==='inimigos',h=s.heroes.find(x=>x.id===turn),targets=c.foes.filter(f=>f.hp>0&&(!isEnemy||!c.actedFoes.includes(f.id))),living=s.heroes.filter(x=>s.present.includes(x.id)&&C.damageStage(x)<3);
 const eff=Array.from({length:7},(_,i)=>option(String(i),i,'0')).join('');
 const controls=field('combat-training','Treinamento',[[-1,'Inapto'],[0,'Normal'],[1,'Treinado'],[2,'Especializado']].map(([v,l])=>option(String(v),l,'0')).join(''))+field('combat-assets','Recursos auxiliares',[0,1,2].map(v=>option(String(v),v,'0')).join(''))+field('combat-effort','Esforço para reduzir dificuldade',eff);
 return '<section><h1>Combate · rodada '+c.round+'</h1><p>Vez: '+esc(isEnemy?'Adversários':h.nome)+'</p><p>Iniciativa: '+c.order.map(k=>esc(k==='inimigos'?'Adversários':s.heroes.find(x=>x.id===k).nome)+' '+(k==='inimigos'?'':c.initiative[k])).join(' → ')+'</p>'+c.foes.map(f=>'<article><h3>'+esc(f.name)+'</h3><p>Nível '+f.level+' · Vitalidade '+f.hp+'/'+f.maxHp+' · Armadura '+f.armor+(c.positions?' · posição '+c.positions[f.id]+' m':'')+'</p></article>').join('')+living.map(x=>'<p>'+esc(x.nome)+' · '+C.damageStates[C.damageStage(x)]+' · '+C.stats.map(k=>labels[k]+' '+x.reservas[k].atual).join(' · ')+(c.positions?' · posição '+c.positions[x.id]+' m':'')+'</p>').join('')+'</section><section>'+field('combat-foe','Adversário',targets.map(f=>option(f.id,f.name,'')).join(''))+(isEnemy?field('combat-hero','Herói alvo',living.map(x=>option(x.id,x.nome,'')).join(''))+controls+btn('combat-defense','Rolar defesa',blocked)+(c.positions?'<label>Deslocamento do adversário (±15 m)<input id="combat-meters" type="number" value="-3" min="-15" max="15"></label>'+btn('combat-enemy-move','Mover adversário',blocked):''):field('combat-stat','Estatística',['potencia','velocidade'].map(k=>option(k,labels[k],'potencia')).join(''))+field('combat-weapon','Arma',[['leve','Leve (2)'],['media','Média (4)'],['pesada','Pesada (6)']].map(([v,l])=>option(v,l,'media')).join(''))+(h.equippedWeapon?'<label><input id="combat-equipped" type="checkbox" checked> Usar '+esc(C.weaponCatalog.find(g=>g.id===h.equippedWeapon)?.nome||'arma equipada')+' (classe, alcance e munição automáticos)</label>':'')+field('combat-range','Alcance da arma',['imediata','curta','longa'].map(v=>option(v,v,'imediata')).join(''))+'<label><input id="combat-special" type="checkbox"> Em 19/20, escolher efeito especial em vez de dano adicional</label>'+controls+field('combat-damage-effort','Esforço para dano',eff)+btn('combat-attack','Rolar ataque',blocked||C.damageStage(h)>=2)+' '+btn('combat-pass','Passar turno',blocked)+(C.weaponCatalog.find(g=>g.id===h.equippedWeapon)?.capacity?btn('combat-reload','Recarregar arma',blocked):'')+(c.positions?'<label>Deslocamento em metros (±30)<input id="combat-meters" type="number" value="3" min="-30" max="30"></label>'+btn('combat-move','Mover herói',blocked):''))+btn('combat-end','Encerrar encontro por adjudicação',blocked)+'</section>';
}
function gearPanel(h){
 const p=C.armorProfile(h),locked=!!s.pending||!!s.combat?.active||!!world().recoveryDraft||!!world().intrusionDraft||!s.present.includes(h.id)||C.damageStage(h)===3;
 const owned=h.inventario.filter(i=>i.tipo==='armadura'&&C.gearCatalog.some(g=>g.id===i.id));
 return '<details><summary>Equipamentos · Armadura '+p.total+'</summary><p>Vestida: '+esc(p.item||'nenhuma')+' · custo '+p.hour+' Potência/h · redução '+p.speed+' Velocidade.</p>'+field('gear-buy-'+h.id,'Equipamento (catálogo)',C.gearCatalog.map(g=>option(g.id,g.nome+(g.quantity?' × '+g.quantity:'')+' · '+g.price+' shins','')).join(''))+btn('buy-gear-'+h.id,'Comprar',locked||h.shins===undefined)+btn('grant-gear-'+h.id,'Receber por adjudicação',locked)+field('gear-equip-'+h.id,'Vestir ou remover',option('','Sem armadura',h.equippedArmor||'')+owned.map(i=>option(i.id,i.nome,h.equippedArmor||'')).join(''))+btn('equip-gear-'+h.id,'Aplicar armadura',locked)+field('weapon-equip-'+h.id,'Arma equipada',option('','Sem arma registrada',h.equippedWeapon||'')+h.inventario.filter(i=>i.tipo==='arma').map(i=>option(i.id,i.nome,h.equippedWeapon||'')).join(''))+btn('equip-weapon-'+h.id,'Equipar arma',locked)+(C.weaponCatalog.find(g=>g.id===h.equippedWeapon)?.capacity?btn('reload-weapon-'+h.id,'Recarregar fora de combate',locked):'')+(h.tipo==='Jack'&&h.creationStatus==='base'?'<p>Perícia flexível: '+esc(h.flexSkill?.day===Math.floor(world().hours/24)?h.flexSkill.name:'não escolhida hoje')+'</p><label>Tarefa diária<input id="flex-'+h.id+'" maxlength="80"></label>'+btn('flex-skill-'+h.id,'Escolher perícia do dia',locked||h.flexSkill?.day===Math.floor(world().hours/24)):'')+'</details>';
}
function progressPanel(h){
 const locked=!!s.pending||!!s.combat?.active||!!world().recoveryDraft||!!world().intrusionDraft||!s.present.includes(h.id)||C.damageStage(h)===3;
 const used=h.advancements||[];
 const kinds={reservas:'Reservas +4',margem:'Margem +1',esforco:'Esforço +1',pericia:'Treinamento'};
 const available=C.advancementKinds.filter(k=>!used.includes(k));
 return '<details><summary>Ficha e progressão · '+used.length+'/4</summary><p>Margens: '+C.stats.map(k=>labels[k]+' '+h.reservas[k].margem).join(' · ')+' · Esforço '+h.esforco+'</p><p>Shins: '+(h.shins??'não registrado')+' · Limite de cifras: '+(h.cypherLimit??'não registrado')+'</p><p>Perícias: '+esc(Object.entries(h.skills||{}).map(([k,v])=>k+' ('+({1:'treinado',2:'especializado','-1':'inapto',0:'normal'}[v])+')').join(', ')||'Não registradas')+'</p><p>Descritor: '+esc(h.descriptorApplied?h.descriptorApplied+' (efeitos aplicados) · '+h.descriptorManual:h.descritor||'não definido')+'</p><p>Características: '+esc((h.typeFeatures||[]).join(' · '))+'</p><p>Habilidades: '+esc((h.abilities||[]).join(' · ')||'Não registradas')+'</p><p>Benefícios adquiridos: '+esc(used.map(k=>kinds[k]).join(', ')||'nenhum')+'</p>'+field('adv-kind-'+h.id,'Benefício (4 XP)',available.map(k=>option(k,kinds[k],'')).join(''))+C.stats.map((k,i)=>'<label>Reservas +4 · '+labels[k]+'<input type="number" id="adv-'+h.id+'-'+k+'" min="0" max="4" value="'+(i===0?4:0)+'"></label>').join('')+field('adv-edge-'+h.id,'Aumentar Margem',C.stats.map(k=>option(k,labels[k],'intelecto')).join(''))+'<label>Perícia para treinamento<input id="adv-skill-'+h.id+'" maxlength="80"></label>'+btn('advance-'+h.id,'Adquirir benefício',locked||h.xp<4||h.grau>=6)+btn('export-hero-'+h.id,'Exportar ficha')+'</details>';
}
function party(){return '<section><h1>Grupo</h1>'+s.heroes.map(h=>'<article>'+token(h)+'<p>'+esc([h.descritor,h.tipo,h.foco].join(' · '))+' · Grau '+h.grau+' · XP '+h.xp+' · '+C.damageStates[C.damageStage(h)]+'</p><div class="stats">'+Object.keys(labels).map(k=>labels[k]+' '+h.reservas[k].atual+'/'+h.reservas[k].max).join(' · ')+'</div>'+progressPanel(h)+gearPanel(h)+recoveryPanel(h)+field('mode-'+h.id,'Controle',C.modes.map(m=>option(m,modes[m],h.controle)).join(''))+'<label>Retrato<input type="file" data-portrait="'+esc(h.id)+'" accept="image/*"></label>'+btn('select-'+h.id,selected===h.id?'Em foco':'Assumir foco',!!s.pending||!s.present.includes(h.id))+'<h3>Mochila</h3>'+ (h.inventario.map(i=>'<p>'+esc(i.nome)+' × '+i.quantidade+' '+(i.tipo==='cifra'?btn('use-'+h.id+'~'+i.id,'Usar',!!s.pending||!s.present.includes(h.id)):'')+'</p>').join('')||'Vazia.')+'</article>').join('')+'<label>Nome do companheiro<input id="companion" maxlength="60"></label>'+creationForm('comp')+btn('add','Adicionar companheiro',!!s.pending||!!s.combat?.active)+'<label>Importar ficha JSON<input id="hero-import" type="file" accept=".json,application/json"></label></section>'}
function livingPage(w){
 if(!w.atlasData)return '<section><h1>Mundo Vivo</h1><p>Importe uma região na aba Atlas. A aventura demonstrativa permanece independente.</p>'+btn('map','Abrir atlas')+'</section>';
 const l=w.living||LivingWorld.start(w.hours),m=mapFor(w),ctx=worldContext(w),locked=!!s.pending||!!s.combat?.active||!!w.recoveryDraft||!!w.intrusionDraft||busy;
 const hexOptions=Array.from(m,([k,h])=>option(k,k+' · '+h.name,w.pos)).join('');
 const factionOptions=option('','Nenhuma','')+l.factions.map(f=>option(f.id,f.name,'')).join('');
 const npcOptions=option('','Selecione','')+l.npcs.map(n=>option(n.id,n.name,'')).join('');
 const local=ctx.npcs.map(n=>'<article><strong>'+esc(n.name)+'</strong> · '+esc(n.role)+'<p>'+esc(n.description)+'</p></article>').join('');
 const encounters=ctx.encounters.map(e=>'<article><strong>'+esc(e.title)+'</strong><p>'+esc(e.description)+'</p>'+btn('world-resolve-'+e.id,'Registrar desfecho',locked)+'</article>').join('');
 const history=ctx.events.map(e=>'<p>'+esc(e.title)+' · '+esc(e.outcome)+'</p>').join('');
 const eventKinds={rumor:'Boato',meeting:'Reunião',move:'Deslocamento de NPC',faction:'Mudança de influência',encounter:'Encontro',notice:'Acontecimento'};
 const agenda=l.agenda.slice().sort((a,b)=>a.at-b.at).map(e=>'<article><strong>'+esc(e.title)+'</strong><p>'+esc(e.kind)+' · '+esc(e.hex)+' · hora '+e.at+'</p>'+btn('world-cancel-'+e.id,'Cancelar agendamento',locked)+'</article>').join('');
 const factions=l.factions.map(f=>'<p>'+esc(f.name)+' · influência '+f.influence+' · '+esc(f.goal)+'</p>').join('');
 return '<section><h1>Mundo Vivo</h1><p>'+esc(time(w)+' · '+weather(w)+' · '+place(w))+'</p><h2>Presentes neste hex</h2>'+(local||'<p>Nenhum NPC cadastrado presente.</p>')+'<h2>Encontros pendentes</h2>'+(encounters||'<p>Nenhum encontro local.</p>')+'<h2>Acontecimentos conhecidos</h2>'+(history||'<p>Nenhum registro local.</p>')+'<div class="row">'+btn('world-wait-1','Aguardar 1h',locked||l.pending.length>0)+btn('world-wait-6','Aguardar 6h',locked||l.pending.length>0)+'</div></section>'+
 '<section><details><summary>Controles do Mestre · NPCs, facções e agenda</summary><p>Informações de bastidores; não são narradas automaticamente.</p><h2>Facções</h2>'+factions+'<label>Nome<input id="wf-name" maxlength="100"></label><label>Objetivo<textarea id="wf-goal" maxlength="500"></textarea></label>'+btn('world-faction','Cadastrar facção',locked)+'<h2>NPCs</h2><label>Nome<input id="wn-name" maxlength="100"></label><label>Papel<input id="wn-role" maxlength="100"></label><label>Descrição<textarea id="wn-desc" maxlength="500"></textarea></label>'+field('wn-hex','Local inicial',hexOptions)+field('wn-faction','Facção',factionOptions)+btn('world-npc','Cadastrar NPC',locked)+'<h2>Agenda regional</h2>'+agenda+field('we-kind','Tipo',Object.entries(eventKinds).map(([k,v])=>option(k,v,'notice')).join(''))+'<label>Horas a partir de agora<input id="we-delay" type="number" min="0.1" max="720" step="0.1" value="1"></label>'+field('we-hex','Local do evento',hexOptions)+'<label>Título<input id="we-title" maxlength="140"></label><label>Descrição<textarea id="we-desc" maxlength="600"></textarea></label>'+field('we-public','Visibilidade',option('yes','Público','yes')+option('no','Reservado ao Mestre','yes'))+field('we-npc','NPC (somente deslocamento)',npcOptions)+field('we-dest','Destino (somente deslocamento)',hexOptions)+field('we-faction','Facção (somente influência)',factionOptions)+'<label>Variação da influência<input id="we-delta" type="number" min="-3" max="3" value="1"></label>'+btn('world-event','Agendar acontecimento',locked)+'</details></section>';
}
function journal(w){return '<section><h1>Diário</h1>'+s.events.slice().reverse().map(x=>'<div class="entry"><small>'+esc([x.mission,x.where||x.scene,s.heroes.find(h=>h.id===x.actor)?.nome].join(' · '))+'</small><p>'+esc(x.text||x.description||x.nome)+(x.kind==='teste'?' · d20 '+(x.die??'automático')+' · custo '+x.cost:'')+'</p>'+(s.checkpoints?.[x.id]?btn('resume-'+x.id,'Retomar daqui',!!s.pending):'')+'</div>').join('')+'</section>'}
function desk(w){return '<section><h1>Mestre</h1>'+field('profile','Perfil de narração',['Imersivo','Direto'].map(x=>option(x,x,w.profile)).join(''))+'<label>Modelo Gemini<input id="model" value="'+esc(w.model)+'"></label><label>Chave Gemini para esta sessão<input type="password" id="key" autocomplete="off" placeholder="'+(apiKey?'Chave em uso':'Opcional para ações livres e conversa')+'"></label>'+btn('connect','Aplicar modelo e chave')+'<h2>Chat com o Mestre</h2>'+w.chat.slice(-12).map(x=>'<div class="entry"><small>'+esc(x.role)+'</small><p>'+esc(x.text)+'</p></div>').join('')+'<textarea id="question" aria-label="Pergunta" placeholder="Como funciona o Esforço?"></textarea>'+btn('chat','Perguntar',busy)+'</section>'+intrusionPanel(w)+'<section><h2>Áudio</h2>'+field('auto','Leitura após cada ação',[option('off','Desligada',w.auto?'on':'off'),option('on','Ligada',w.auto?'on':'off')].join(''))+field('voice','Voz do navegador',option('','Português do sistema',w.voice)+(window.speechSynthesis?.getVoices()||[]).map(v=>option(v.name,v.name,w.voice)).join(''))+'<label>Velocidade da voz<input id="rate" type="range" min=".6" max="1.6" step=".1" value="'+w.rate+'"></label><label>Volume do ambiente<input type="range" id="volume" min="0" max="100" value="'+w.volume+'"></label>'+btn('sample','Ouvir ambiente')+'</section><section><h2>Campanha</h2>'+btn('next','Nova expedição',!!s.pending)+' '+btn('export','Exportar backup')+backupImport()+'</section>'}
let ruleQuery='';
function rulesPage(){const entries=ruleQuery.trim()?RulesLibrary.search(ruleQuery,20):RulesLibrary.entries;return '<section><h1>Manuais</h1><p>Resumo local em português · Numenera clássico. Consulte a obra para detalhes.</p><label>Pesquisar regra<input id="rules-query" value="'+esc(ruleQuery)+'" placeholder="armadura, Esforço, cifra…"></label>'+btn('rules-search','Pesquisar')+'<p>'+entries.length+' verbete(s)</p>'+entries.map(e=>'<details><summary>'+esc(e.title)+'</summary><p>'+esc(e.summary)+'</p><small>'+esc(RulesLibrary.cite(e))+'</small></details>').join('')+'</section>'}
function render(){tabs.innerHTML=s?['Cena','Combate','Atlas','Mundo Vivo','Grupo','Diário','Manuais','Mestre'].map(t=>btn('tab-'+t,t,false,t===tab?'on':'')).join(''):'';if(!s){app.innerHTML=opening();return}
 if(!s.present.includes(selected))selected=s.present[0];const w=world();app.innerHTML=({Cena:scene,Combate:combatPage,Atlas:mapPage,'Mundo Vivo':livingPage,Grupo:party,'Diário':journal,Manuais:rulesPage,Mestre:desk}[tab])(w)}
function checkpoint(n){
 const {events,checkpoints,...state}=n;
 const snap=clone(state);
 n.checkpoints={...(checkpoints||{}),[events.at(-1).id]:snap};
 const ids=Object.keys(n.checkpoints);while(ids.length>18||ids.length>1&&JSON.stringify(n.checkpoints).length>1800000)delete n.checkpoints[ids.shift()];
}
function publish(n,line){const w=world(n);if(s&&s.mission===n.mission&&s.world&&w.hours>s.world.hours){for(const h of n.heroes.filter(h=>n.present.includes(h.id))){const fatigue=C.armorElapsed(h,w.hours-s.world.hours);if(fatigue.cost||fatigue.unpaid)line+='\n'+h.nome+': desgaste de armadura '+fatigue.cost+' Potência.'+(fatigue.unpaid?' Custo excedente não pago: adjudicação do Mestre.':'')}}if(w.atlasData){if(!w.living)w.living=LivingWorld.start(w.hours);const result=LivingWorld.advance(w.living,mapFor(w),w.hours,w.pos);w.living=result.state;if(result.seen.length)line+='\n'+result.seen.map(e=>e.title+' — '+e.outcome).join('\n');if(w.living.pending.length)line+='\nHá encontro pendente no Mundo Vivo.'}w.line=line;w.proposal=null;const event=n.events.at(-1);event.text=line;event.where=place(w);event.hours=w.hours;checkpoint(n);commit(n);if(w.auto)speak(line,w);if(w.volume)ambience(mapFor(w).get(w.pos).terrain,w.volume).catch(()=>status('Toque em Ouvir ambiente para ativar o áudio.'))}
function narrate(line){return hero().nome+', '+line}
function note(line,mutate){let n=C.note(s,action(),line).state;if(mutate)mutate(world(n),n);publish(n,line)}
function prepare(description,stat,difficulty,training=0,kind='custom',outcomes=null){const w=world(),aid=w.aid;const assisted=aid&&aid.id!==hero().id&&s.present.includes(aid.id)&&aid.pos===w.pos&&aid.side===w.side;const a={...action(),description,move:kind,outcomes,task:{stat,dificuldade:difficulty,pericia:training,recursos:assisted?1:0,esforco:0}};commit(C.prepare(s,a))}
function resolve(){let p=s.pending;if(!p)return;let a=new Uint32Array(1);do{crypto.getRandomValues(a)}while(a[0]>=4294967280);
 let {state:n,event}=C.confirm(s,p,a[0]%20+1),w=world(n),ok=event.success,kind=p.move||(p.description==='Examinar o emissor'?'inspect':'cross'),line;
 if(kind==='inspect'){if(ok)w.story.discovered=true;line=ok?'você alinha as placas. Uma cifra brilha no encaixe. No metal aparece o desenho da estação, um hex a leste.':'um clarão apaga a imagem. Por um instante, a luz corre para leste, na direção da estação.'}
 else if(kind==='cross'){if(ok)w.side=w.side==='oeste'?'leste':'oeste';line=ok?'você alcança a margem '+w.side+'. '+(npc(w)?'Iria espera junto ao arco.':'Do outro lado do vale, uma antena pisca.'):'você recua quando o piso perde a forma. Ainda está na margem '+w.side+'.'}
 else if(kind==='rescue'){if(ok)w.story.rescued=true;line=ok?'a comporta desliza. Teren cai sentado, ainda abraçado à bobina. “Avise a Iria. Vou desligar o transmissor antes de voltar.”':'o trinco cede só um dedo. Pela abertura, uma voz diz: “A lingueta fica embaixo!”';if(!ok)w.story.latch=true}
 else if(w.atlasData&&kind==='custom'&&!p.outcomes){let h=mapFor(w).get(w.pos);line=ok?'você reconhece o terreno de '+h.name+' e registra sua posição.':'você não consegue esclarecer o terreno; o grupo permanece no mesmo hex.'}
 else line=p.outcomes?.[ok?'success':'failure']||(ok?'você encontra uma passagem segura até o próximo marco.':'o caminho termina junto a uma fenda. Você retorna ao marco de partida.');
 if(p.task.recursos)w.aid=null; n.scene=!w.atlasData&&w.pos==='0,0'?'margem-'+w.side:s.scene;publish(n,narrate(line))}
function advice(w){if(w.atlasData)return 'Vou observar o terreno e registrar nosso caminho.';if(w.pos==='1,0'&&!w.story.rescued)return 'As batidas vêm de baixo. Vou escutar junto à dobradiça.';if(w.pos==='0,0')return 'Vou vigiar o intervalo entre as projeções enquanto você cuida do arco.';return 'Vou marcar nossa posição para podermos voltar pelo mesmo caminho.'}
function opinions(){const actors=s.heroes.filter(h=>h.id!==hero().id&&s.present.includes(h.id));if(!actors.length)throw Error('Nenhum companheiro presente.');const n=clone(s),w=world(n);const lines=[];for(const h of actors){
 const t=advice(w);if(h.controle==='jogador'){lines.push(h.nome+' aguarda sua ação.');continue}
 if(h.controle==='curadoria'&&!w.proposal){w.proposal={id:h.id,text:h.nome+' propõe: “'+t+'”'};lines.push(w.proposal.text);continue}
 if(h.controle==='mestre'){let ev=C.note(n,N.action(n,uid(),h.id),h.nome+' — “'+t+'”').event;ev.where=place(w);n.events.push(ev);w.aid={id:h.id,pos:w.pos,side:w.side};n.rev++;lines.push(ev.text)}else lines.push(h.nome+' aguarda a decisão pendente.')}
 w.line=lines.join('\n');commit(n);if(w.auto)speak(w.line,w)}
function localChat(q){let w=world();const answer=RulesLibrary.answer(q);if(answer)return answer;if(w.atlasData&&/onde|horas|tempo|presentes|objetivo|local|poi/i.test(q)){let h=mapFor(w).get(w.pos);return place(w)+', hex '+w.pos+' · '+time(w)+' · '+weather(w)+'. POIs registrados: '+(h.pois.filter(p=>(w.discoveredPois||[]).includes(p.id)).map(p=>p.name).join(', ')||'nenhum')+'. Presentes: '+(npc(w)||'nenhum NPC cadastrado')+'. Objetivo: explorar a região.'}if(/esforço|esforco|margem|edge/i.test(q))return 'O primeiro nível de Esforço custa 3 pontos da Reserva. Cada nível adicional custa 2. Aplique a Margem uma vez ao custo total da ação. Na ficha inicial, Esforço 1 com Margem 1 custa 2. Referência local: roteiro de Numenera, seção 3, Reservas.';
 if(/dificuldade|alvo|rolar/i.test(q))return 'O número-alvo é três vezes a dificuldade final. Treinamento e Esforço podem reduzir a dificuldade antes do d20. Referência local: roteiro, seção 3, Tarefas.';
 if(/onde|horas|tempo|presentes|objetivo/i.test(q))return place(w)+', '+time(w)+', '+weather(w)+'. '+(npc(w)?npc(w)+' está aqui. ':'')+(w.story.closed?'Iria recebeu a notícia.':w.story.rescued?'Teren pediu que avise Iria.':'A pista de Teren leva à estação a leste da ponte.');
 return ''}
async function remote(input,chat){const w=world(),turn=generation;if(!apiKey)throw Error('Configure a chave Gemini na aba Mestre para interpretar essa entrada livre.');
 const instruction='Você é o Mestre humano de uma mesa de Numenera clássico em português do Brasil. Fale diretamente aos heróis pelo nome, use você ou vocês. Dê voz somente aos NPCs presentes no estado da cena; não invente presença, deslocamento, evento ou desfecho de encontro. Use as referências de regras recuperadas quando pertinentes; se não houver referência suficiente, admita a limitação. Preserve o lugar, tempo, inventário e decisões dos jogadores. Responda ao que acabou de acontecer, sem repetir a abertura. Perfil '+w.profile+(w.profile==='Direto'?': use no máximo duas frases.':': ancore a consequência em algo que se possa ouvir, tocar ou ver.')+(chat?' Responda apenas à dúvida fora da cena, em texto simples.':' Retorne JSON. Para ações sem risco: {"kind":"fala","text":"narração"}. Com incerteza e consequência: {"kind":"teste","description":"tentativa","stat":"potencia|velocidade|intelecto","difficulty":3,"success":"narração do sucesso","failure":"narração da falha"}. Não conceda itens, XP, viagens ou controle de NPCs por texto. As ações próprias da mesa controlam esses efeitos.');
 const payload={rules:RulesLibrary.search(input,4).map(e=>({title:e.title,summary:e.summary,source:RulesLibrary.cite(e)})),livingWorld:worldContext(w),atlas:w.atlasData?{name:w.atlasData.name,hex:w.pos,terrain:mapFor(w).get(w.pos).terrain,pois:AtlasCore.visiblePois(mapFor(w).get(w.pos),w),neighbors:AtlasCore.neighbors(mapFor(w),w.pos).map(k=>({hex:k,name:mapFor(w).get(k).name}))}:null,place:place(w),hour:time(w),weather:weather(w),npc:npc(w),hero:hero().nome,present:s.heroes.filter(h=>s.present.includes(h.id)).map(h=>h.nome),story:w.story,current:w.line||intro(w),recent:s.events.filter(e=>e.mission===s.mission).slice(-8).map(e=>e.text||e.description),input};
 const controller=new AbortController(),timeout=setTimeout(()=>controller.abort(),25000);busy=true;render();status('O Mestre está respondendo…');
 try{const response=await fetch('https://generativelanguage.googleapis.com/v1beta/models/'+encodeURIComponent(w.model)+':generateContent',{method:'POST',headers:{'Content-Type':'application/json','x-goog-api-key':apiKey},body:JSON.stringify({systemInstruction:{parts:[{text:instruction}]},contents:[{role:'user',parts:[{text:JSON.stringify(payload)}]}],generationConfig:{responseMimeType:chat?'text/plain':'application/json'}}),signal:controller.signal});if(!response.ok)throw Error('Gemini respondeu HTTP '+response.status+'. Confira modelo e chave.');let data=await response.json();if(turn!==generation)throw Error('A mesa mudou durante a resposta. A resposta anterior foi descartada.');let words=data.candidates?.[0]?.content?.parts?.filter(x=>!x.thought).map(x=>x.text||'').join('').trim();if(!words)throw Error('O Mestre devolveu uma resposta vazia.');return words}
 finally{clearTimeout(timeout);busy=false;render();status('')}}
async function free(input){const w=world(),t=input.trim();if(!t)throw Error('Escreva sua ação.');const known=available(w);let match=known.find(([key,label])=>label.toLowerCase()===t.toLowerCase());if(!match){
 const patterns={inspect:/examin|investig.*emissor/i,cross:/atravess|cruzar/i,ask:/pergunt|convers|fal[oa]r? com/i,collect:/recolh|pegar.*cifra/i,rescue:/abrir.*comporta/i,finish:/avisar.*iria|contar.*iria/i};match=known.find(([k])=>patterns[k]?.test(t))}
 if(match)return handle(match[0]);if(/clima|que horas|como est[aá] o tempo/i.test(t))return note(narrate('você encontra '+weather(w)+'. '+time(w)+'.'));
 const result=JSON.parse(await remote(t,false));if(result.kind==='teste'&&C.stats.includes(result.stat)&&Number.isInteger(result.difficulty)&&result.difficulty>=0&&result.difficulty<=10&&[result.success,result.failure,result.description].every(x=>typeof x==='string'&&x.trim()))return prepare(result.description,result.stat,result.difficulty,0,'custom',result);
 if(result.kind==='fala'&&typeof result.text==='string'&&result.text.trim())return note(result.text);throw Error('A proposta do Mestre veio incompleta. A ação pode ser reenviada.')}
function get(id){return document.getElementById(id)}
async function handle(a){status('');if(a.startsWith('tab-')){tab=a.slice(4);render();return}if(a==='rules-search'){ruleQuery=get('rules-query').value;render();return}
 if(a==='start'||a==='start-custom'){let n=N.start(get('name').value.trim()||'Explorador');if(a==='start-custom')n.heroes[0]=readCreation('new',get('name').value.trim()||'Explorador','heroi','jogador');let w=world(n);n.scene='margem-oeste';publish(C.note(n,N.action(n,uid()),intro(w)).state,n.heroes[0].nome+', '+intro(w));return}
 const w=world();
 if(a.startsWith('export-hero-')){let h=s.heroes.find(x=>x.id===a.slice(12));if(!h)throw Error('Ficha inexistente.');let raw=JSON.stringify({format:'braseiro-hero-v1',edition:s.edition,hero:h},null,2);if(window.AndroidBackup){AndroidBackup.exportJson(raw);return}let url=URL.createObjectURL(new Blob([raw],{type:'application/json'})),link=document.createElement('a');link.href=url;link.download='ficha-'+h.id+'.json';link.click();setTimeout(()=>URL.revokeObjectURL(url),2000);return}
 const draft=w.recoveryDraft||w.intrusionDraft;
 if(s.combat?.active&&!['combat-attack','combat-defense','combat-pass','combat-move','combat-enemy-move','combat-reload','combat-end','chat','voice','silence','sample','export'].includes(a))throw Error('Encerre ou prossiga o combate na aba Combate.');
 if(draft&&!['recover-confirm','intrusion-accept','intrusion-refuse','chat','voice','silence','sample','export'].includes(a))throw Error('Conclua a recuperação ou a intrusão pendente antes de agir.');
 if(a.startsWith('world-')){
  if(!w.atlasData||s.pending||draft||s.combat?.active||busy)throw Error('Resolva as decisões pendentes ou importe uma região.');
  const m=mapFor(w),l=w.living||LivingWorld.start(w.hours),n=C.note(s,action(),'Mundo Vivo').state,nw=world(n);let line='Configuração do Mundo Vivo.';
  const v=k=>get(k).value.trim(),newId=()=> 'w-'+uid();
  if(a==='world-faction'){nw.living=LivingWorld.addFaction(l,m,{id:newId(),name:v('wf-name'),goal:v('wf-goal'),influence:0});line='Facção cadastrada pelo Mestre.'}
  else if(a==='world-npc'){nw.living=LivingWorld.addNpc(l,m,{id:newId(),name:v('wn-name'),role:v('wn-role'),description:v('wn-desc'),hex:v('wn-hex'),faction:v('wn-faction')});line='NPC cadastrado pelo Mestre.'}
  else if(a==='world-event'){const kind=v('we-kind'),delay=Number(v('we-delay'));if(!Number.isFinite(delay)||delay<0.1||delay>720)throw Error('Informe entre 0,1 e 720 horas.');let e={id:newId(),kind,at:w.hours+delay,hex:v('we-hex'),title:v('we-title'),description:v('we-desc'),public:v('we-public')==='yes'};if(kind==='move'){e.npcId=v('we-npc');e.destination=v('we-dest')}if(kind==='faction'){e.factionId=v('we-faction');e.delta=Number(v('we-delta'))}nw.living=LivingWorld.schedule(l,m,e);line='Acontecimento agendado pelo Mestre.'}
  else if(a.startsWith('world-cancel-')){nw.living=LivingWorld.cancel(l,m,a.slice(13));line='Agendamento cancelado pelo Mestre.'}
  else if(a.startsWith('world-resolve-')){let e=l.history.find(e=>e.id===a.slice(14)&&e.hex===w.pos);if(!e)throw Error('Encontro não está aqui.');const outcome=prompt('Descreva o desfecho do encontro (sem alterar recursos automaticamente):');if(!outcome?.trim())return;nw.living=LivingWorld.resolve(l,m,e.id,outcome.trim().slice(0,600));line='Encontro resolvido: '+e.title+' — '+outcome.trim().slice(0,600)}
  else if(['world-wait-1','world-wait-6'].includes(a)){if(l.pending.length)throw Error('Resolva os encontros antes de avançar.');const stop=LivingWorld.firstEncounter(l,w.pos,w.hours+Number(a.slice(-1)));nw.hours=stop?stop.at:w.hours+Number(a.slice(-1));line=stop?'A espera é interrompida por um encontro.':'Vocês aguardam '+a.slice(-1)+' hora(s).'}
  else throw Error('Ação de Mundo Vivo inválida.');
  tab='Mundo Vivo';publish(n,line);return;
 }
 if(w.living?.pending.length&&(a==='travel'||a.startsWith('recover-start-')))throw Error('Resolva os encontros pendentes na aba Mundo Vivo antes de viajar ou descansar.');
 if(/^(buy-gear-|grant-gear-|equip-gear-|equip-weapon-|reload-weapon-|flex-skill-)/.test(a)){
 if(s.pending||draft||s.combat?.active||busy)throw Error('Resolva as decisões pendentes.');
 const prefix=a.match(/^(buy-gear-|grant-gear-|equip-gear-|equip-weapon-|reload-weapon-|flex-skill-)/)[0],id=a.slice(prefix.length),h=s.heroes.find(x=>x.id===id);if(!h)throw Error('Ficha inexistente.');
 const act=N.action(s,uid(),id);let r,line;
 if(prefix==='equip-gear-'){r=C.equipArmor(s,act,get('gear-equip-'+id).value||null);line=h.nome+' ajusta a armadura: '+(r.event.profile.item||'nenhuma')+'.'}
 else if(prefix==='equip-weapon-'){r=C.equipWeapon(s,act,get('weapon-equip-'+id).value||null);line=h.nome+' ajusta a arma equipada.'}
 else if(prefix==='reload-weapon-'){r=C.reloadWeapon(s,act);line=h.nome+' recarrega '+r.event.count+' munições.'}
 else if(prefix==='flex-skill-'){r=C.flexSkill(s,act,get('flex-'+id).value,w.hours);line=h.nome+' escolhe a perícia flexível: '+r.event.skill+'.'}
 else {const purchase=prefix==='buy-gear-';if(!confirm(purchase?'Confirmar compra com shins?':'Confirmar recebimento autorizado pelo Mestre?'))return;r=C.acquireGear(s,act,{gearId:get('gear-buy-'+id).value,purchase});line=h.nome+' recebe '+r.event.nome+(purchase?' por '+r.event.price+' shins':'')+'.'}
 publish(r.state,line);return;
 }
 if(a==='combat-start'){
 const foes=[{id:'foe-'+uid(),name:get('foe-name').value.trim(),level:Number(get('foe-level').value),maxHp:Number(get('foe-hp').value),armor:Number(get('foe-armor').value),damage:Number(get('foe-damage').value),defense:get('foe-defense').value,position:Number(get('foe-position').value),range:get('foe-range').value}];
 const initiative=Object.fromEntries(s.heroes.filter(h=>s.present.includes(h.id)&&C.damageStage(h)<3).map(h=>[h.id,die20()]));
 const r=C.combatStart(s,action(),{foes,initiative,tactical:get('combat-tactical').checked});publish(r.state,'O encontro começa. Iniciativa determinada.');return;
 }
 if(['combat-attack','combat-defense','combat-pass','combat-move','combat-enemy-move','combat-reload','combat-end'].includes(a)){
  const c=s.combat;if(!c?.active)throw Error('Combate encerrado.');
  const actor=['combat-defense','combat-enemy-move'].includes(a)?get('combat-hero').value:a==='combat-end'?(s.present.find(x=>C.damageStage(s.heroes.find(h=>h.id===x))<3)||s.present[0]):c.order[c.index];
  const act=N.action(s,uid(),actor),h=s.heroes.find(x=>x.id===actor);
  let r,line;
  if(a==='combat-attack'||a==='combat-defense'){
   const opts={foeId:get('combat-foe').value,training:Number(get('combat-training').value),assets:Number(get('combat-assets').value),effort:Number(get('combat-effort').value),die:die20()};
   if(a==='combat-attack'){r=C.combatAttack(s,act,{...opts,stat:get('combat-stat').value,weapon:get('combat-weapon').value,damageEffort:Number(get('combat-damage-effort').value),range:get('combat-range').value,specialEffect:get('combat-special').checked,useEquipped:!!get('combat-equipped')?.checked});line=h.nome+(r.event.success?' acerta ':' erra ')+r.event.foe+' · Dano '+r.event.damage+'.';}
   else{r=C.combatDefense(s,act,opts);line=h.nome+(r.event.success?' evita o ataque de ':' sofre o ataque de ')+r.event.foe+'.';}
   if(r.event.special)line+=' · Resultado especial: '+r.event.special+'. Adjudicação pelo Mestre.';
  }else if(a==='combat-reload'){r=C.reloadWeapon(s,act);line=h.nome+' recarrega '+r.event.count+' munições.'}else if(a==='combat-move'||a==='combat-enemy-move'){let meters=Number(get('combat-meters').value);r=a==='combat-move'?C.combatMove(s,act,{meters,training:Number(get('combat-training').value),assets:Number(get('combat-assets').value),effort:Number(get('combat-effort').value),die:die20()}):C.combatEnemyMove(s,act,{meters,foeId:get('combat-foe').value});line='Movimento: '+r.event.meters+' m.';}else if(a==='combat-pass'){r=C.combatPass(s,act);line=h.nome+' encerra o turno.'}
  else{if(!confirm('Encerrar o encontro sem alterar os recursos?'))return;r=C.combatEnd(s,act);line='O encontro é encerrado pelo Mestre.'}
  if(!r.state.combat.active)line+=' O combate termina.';
  publish(r.state,line);return;
 }
 if(a.startsWith('advance-')){
  const id=a.slice(8),kind=get('adv-kind-'+id).value;
  if(!confirm('Gastar 4 XP neste benefício?'))return;
  const r=C.advanceHero(s,N.action(s,uid(),id),{kind,points:Object.fromEntries(C.stats.map(k=>[k,Number(get('adv-'+id+'-'+k).value)])),stat:get('adv-edge-'+id).value,skill:get('adv-skill-'+id).value});
  const n=r.state,ev=n.events.at(-1);ev.text='Progressão: '+kind+(ev.promoted?' · Grau '+ev.grau:'');ev.where=place(world(n));ev.hours=world(n).hours;checkpoint(n);commit(n);status(ev.text);return;
 }
 if(a==='atlas-calibrate'){
 if(!w.atlasData||!mapDraft||mapDraft.key!==imageKey(w)||s.pending||busy)throw Error('Imagem ou mesa indisponível.');
 const read=p=>{let key=get(p+'-hex').value.trim(),h=mapFor(w).get(key);if(!h||!get(p+'-x').value.trim()||!get(p+'-y').value.trim())throw Error('Informe um hex existente e suas coordenadas em pixels.');return {q:h.q,r:h.r,x:Number(get(p+'-x').value),y:Number(get(p+'-y').value)}};
 const cal=AtlasCore.calibrate(read('cal-a'),read('cal-b'),mapDraft.width,mapDraft.height,get('cal-source').value.trim());
 localStorage.setItem(imageKey(w),JSON.stringify({data:mapDraft.data,cal}));mapDraft=null;render();status('Imagem local calibrada.');return;
 }
 if(a==='atlas-image-remove'){if(!w.atlasData)throw Error('Atlas indisponível.');if(confirm('Remover a imagem cartográfica deste dispositivo?')){localStorage.removeItem(imageKey(w));mapDraft=null;render()}return}
 if(a.startsWith('poi-')){
 if(!w.atlasData)throw Error('Atlas importado não ativo.');
 let id=decodeURIComponent(a.slice(4)),map=mapFor(w),p=map.get(w.pos).pois.find(x=>x.id===id);
 if(!p||(w.discoveredPois||[]).includes(id))throw Error('POI indisponível ou já registrado.');
 let n=C.note(s,action(),'Descoberta').state;n.world=AtlasCore.discover(map,world(n),id);publish(n,'Descoberta registrada: '+p.name+' · '+p.kind+' · '+p.source);return;
 }
 if(a.startsWith('recover-start-')){
  const actor=a.slice(14),h=s.heroes.find(h=>h.id===actor);
  if(s.pending||!h||!s.present.includes(actor))throw Error('Recuperação indisponível.');
  const q=C.recoveryQuote(h);if(!Object.values(q.deficits).some(Boolean))throw Error('Reservas completas.');
  const stop=LivingWorld.firstEncounter(w.living,w.pos,w.hours+q.minutos/60);if(stop){if(!confirm('Um encontro interromperá o descanso. Avançar até a interrupção sem gastar a recuperação?'))return;let n=C.note(s,action(),'Descanso interrompido').state;world(n).hours=stop.at;tab='Mundo Vivo';publish(n,'O descanso é interrompido. Nenhuma recuperação foi gasta.');return}
  const n=clone(s),x=new Uint32Array(1);do{crypto.getRandomValues(x)}while(x[0]>=4294967292);
  world(n).recoveryDraft={actor,die:x[0]%6+1,id:uid(),mission:s.mission,scene:s.scene,rev:s.rev};commit(n);return;
 }
 if(a==='recover-confirm'){
  const p=w.recoveryDraft;if(!p)throw Error('Nenhuma recuperação pendente.');
  const h=s.heroes.find(h=>h.id===p.actor),q=C.recoveryQuote(h);
  const distribution=Object.fromEntries(C.stats.map(k=>[k,Number(get('rec-'+k).value)]));
  const r=C.recover(s,{...N.action(s,p.id,p.actor),mission:p.mission,scene:p.scene,rev:p.rev},{die:p.die,distribution,elapsedMinutes:q.minutos,actions:q.acoes});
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
 let n=clone(snap);n.mission='ramo-'+uid();n.rev=s.rev+1;n.checkpoints=clone(s.checkpoints);n.events=clone(s.events);
 for(const h of s.heroes)if(!n.heroes.some(x=>x.id===h.id))n.heroes.push(clone(h));
 let r=C.note(n,N.action(n,uid(),n.present[0]),'Retomada');tab='Cena';publish(r.state,'Retomada em '+place(world(n))+'. '+(world(n).line||intro(world(n))));return
 }
 if(a.startsWith('select-')){selected=a.slice(7);tab='Cena';generation++;render();return}
 if(a.startsWith('use-')){let [id,item]=a.slice(4).split('~');let r=C.useCypher(s,N.action(s,uid(),id),item);publish(r.state,r.event.nome+' · '+r.event.efeito);return}
 switch(a){
 case 'map':tab='Atlas';pick=w.pos;render();break;
 case 'zoomin':case 'zoomout':{let n=clone(s);world(n).zoom=Math.max(1,Math.min(2,w.zoom+(a==='zoomin'?.5:-.5)));commit(n);break}
 case 'travel':{if(w.atlasData){let map=mapFor(w),route=AtlasCore.route(map,w.pos,pick);if(!route||route.path.length<2)throw Error('Sem rota para o destino.');let to=route.path[1],n=C.note(s,action(),'Viagem').state;n.world=AtlasCore.travel(map,world(n),to);n.world.aid=null;n.scene='atlas-'+to.replace(',','-').replaceAll('--','-n');tab='Atlas';publish(n,narrate('vocês chegam a '+map.get(to).name+' após 25 milhas. '+intro(n.world)));break}let to=atlas.get(pick);if(distance(atlas.get(w.pos),to)!==1)throw Error('Escolha um hex adjacente.');let n=C.note(s,action(),'Viagem').state,nw=world(n);nw.pos=pick;nw.aid=null;nw.hours+=8;nw.miles+=25;if(!nw.visited.includes(pick))nw.visited.push(pick);nw.side='oeste';n.scene='hex-'+(to.q+2)+'-'+(to.r+2);tab='Cena';publish(n,narrate('vocês chegam a '+to.name+' após 25 milhas. '+(nw.profile==='Imersivo'?intro(nw):'É '+time(nw)+'.')));break}
 case 'ask':{let who=npc(w);if(!who)throw Error('Ninguém aqui para responder.');note(who==='Iria'?'Iria abre a mão. A poeira deixou a marca de uma bobina em sua palma. “Meu irmão, Teren. Levou a outra peça para a estação, a leste daqui.”':who==='Sela'?'Sela estende um mapa de pano. “Da ponte, siga um hex a leste. A estação ainda recebe corrente.”':'Teren encosta a bobina na parede. “Vou cortar o sinal. Minha irmã ainda está esperando na ponte?”');break}
 case 'inspect':prepare('Examinar o emissor','intelecto',4,1,'inspect');break;
 case 'cross':prepare('Cruzar a ponte','velocidade',4,0,'cross');break;
 case 'rescue':prepare('Abrir a comporta','potencia',w.story.latch?2:3,0,'rescue');break;
 case 'listen':note('Três pancadas, uma pausa, mais três. “Empurre a lingueta de baixo!”, grita alguém lá dentro.',v=>v.story.latch=true);break;
 case 'survey':prepare('Reconhecer o terreno','intelecto',2,C.skillRank(hero(),'reconhecer o terreno',w.hours));break;
 case 'finish':note('Iria solta sua manga. “Ele ficou para desligar a máquina? É a cara dele.” Sob o arco, a última imagem atravessa o rio e se desfaz. A ponte guarda apenas as sombras de vocês.',v=>v.story.closed=true);break;
 case 'collect':{if(!w.story.discovered||w.pos!=='0,0')throw Error('Cifra ainda não localizada.');let r=C.collect(s,action(),N.item,'emissor');publish(r.state,hero().nome+' desprende a cifra do emissor e a guarda na mochila.');break}
 case 'roll':resolve();break;case 'cancel':commit(C.cancel(s,s.pending.id));break;
 case 'act':await free(get('free').value);break;
 case 'voice':speak(w.line||intro(w),w);break;case 'silence':hush();break;
 case 'dictate':{const Rec=window.SpeechRecognition||window.webkitSpeechRecognition;if(!Rec)throw Error('Use o microfone do teclado para ditar neste aparelho.');let rec=new Rec();rec.lang='pt-BR';rec.onresult=e=>{if(get('free'))get('free').value=e.results[0][0].transcript};rec.onerror=()=>status('Ditado indisponível. Use o microfone do teclado.');rec.start();break}
 case 'sample':if(!w.volume)throw Error('Aumente o volume do ambiente para ouvir.');await ambience(mapFor(w).get(w.pos).terrain,w.volume);break;
 case 'add':{let name=get('companion').value.trim();if(!name)throw Error('Digite o nome do companheiro.');let n=clone(s),h=readCreation('comp',name,'h-'+uid(),'curadoria');n.heroes.push(h);n.present.push(h.id);n.rev++;commit(n);break}
 case 'opinions':opinions();break;
 case 'approve':{let proposal=w.proposal;if(!proposal||!s.present.includes(proposal.id))break;let r=C.note(s,N.action(s,uid(),proposal.id),proposal.text);world(r.state).aid={id:proposal.id,pos:w.pos,side:w.side};publish(r.state,proposal.text.replace('propõe:','age:'));break}
 case 'reject':{let n=clone(s);world(n).proposal=null;commit(n);break}
 case 'connect':{let model=get('model').value.trim();if(!/^[\w.-]+$/.test(model))throw Error('Nome de modelo inválido.');apiKey=get('key').value.trim()||apiKey;let n=clone(s);world(n).model=model;commit(n);status('Configuração aplicada.');break}
 case 'chat':{const q=get('question').value.trim();if(!q)throw Error('Escreva a pergunta.');let answer=localChat(q)||await remote(q,true);let n=clone(s);world(n).chat.push({role:'Você',text:q},{role:'Mestre',text:answer});commit(n);break}
 case 'next':{if(!confirm('Iniciar outra expedição no cenário demonstrativo Vale dos Ecos com estas fichas?'))break;let n=C.newMission(s,'vale-'+uid(),'margem-oeste',s.heroes.map(h=>h.id));n.resources.emissor=1;n.world={...initial(),auto:w.auto,rate:w.rate,volume:w.volume,voice:w.voice,profile:w.profile,model:w.model};tab='Cena';let r=C.note(n,N.action(n,uid()),intro(n.world));publish(r.state,intro(n.world));break}
 case 'export':{let raw=JSON.stringify(s,null,2);if(window.AndroidBackup){AndroidBackup.exportJson(raw);break}let url=URL.createObjectURL(new Blob([raw],{type:'application/json'})),link=document.createElement('a');link.href=url;link.download='braseiro-numenera.json';link.click();setTimeout(()=>URL.revokeObjectURL(url),2000);break}
 }}
function guard(fn){Promise.resolve().then(fn).catch(err=>status(err.message||String(err)))}
document.addEventListener('click',e=>{const hex=e.target.closest('[data-hex]'),b=e.target.closest('button[data-act]');if(hex){pick=hex.dataset.hex;render()}else if(b&&!b.disabled)guard(()=>handle(b.dataset.act))});
document.addEventListener('keydown',e=>{if(e.target.dataset.hex&&['Enter',' '].includes(e.key)){e.preventDefault();pick=e.target.dataset.hex;render()}});
document.addEventListener('change',event=>guard(async()=>{const el=event.target,k=el.id;
 if(k==='atlas-image'&&el.files[0]){const w=world(),file=el.files[0],rev=generation;if(!w.atlasData||busy||s.pending||s.combat?.active||w.recoveryDraft||w.intrusionDraft)throw Error('Conclua as decisões pendentes.');if(!['image/png','image/jpeg','image/webp'].includes(file.type)||file.size>700000)throw Error('Use PNG, JPEG ou WebP de até 700 KB.');let bmp=await createImageBitmap(file),width=bmp.width,height=bmp.height;bmp.close();if(width>12000||height>12000)throw Error('Dimensão máxima: 12000 px por eixo.');const data=await new Promise((resolve,reject)=>{let f=new FileReader();f.onload=()=>resolve(f.result);f.onerror=reject;f.readAsDataURL(file)});if(rev!==generation)throw Error('A campanha mudou durante a importação.');mapDraft={key:imageKey(w),width,height,data};render();return}
 if(k==='atlas-destination'){pick=el.value;render();return}
 if(k==='atlas-import'&&el.files[0]){
 if(!s||s.pending||s.combat?.active||world().recoveryDraft||world().intrusionDraft||busy)throw Error('Resolva as decisões pendentes.');
 if(el.files[0].size>500000)throw Error('Atlas acima do limite atual de 500 KB; divida em regiões.');
 let rev=generation,raw=JSON.parse(await el.files[0].text()),map=AtlasCore.load(raw),start=raw.start||[...map].find(([,h])=>h.passable)?.[0];
 let entry=AtlasCore.enter(raw,start);entry.living=LivingWorld.start(entry.hours);if(rev!==generation)throw Error('A campanha mudou durante a importação.');
 if(!confirm('Iniciar expedição em '+raw.name+' com as mesmas fichas?'))return;
 let n=C.newMission(s,'atlas-'+uid(),'atlas-inicio',s.heroes.map(h=>h.id)),old=world();
 n.world={...initial(),auto:old.auto,rate:old.rate,volume:old.volume,voice:old.voice,profile:old.profile,model:old.model,...entry};
 pick=start;tab='Atlas';let r=C.note(n,N.action(n,uid()),'Nova expedição cartográfica');publish(r.state,intro(n.world));return;
 }
 if(k==='hero-import'&&el.files[0]){if(!s||s.pending||s.combat?.active||world().recoveryDraft||world().intrusionDraft)throw Error('Resolva as decisões pendentes antes de importar.');const raw=JSON.parse(await el.files[0].text()),h=C.importHero(raw,'h-'+uid());if(!confirm('Adicionar '+h.nome+' à companhia?'))return;let n=clone(s);n.heroes.push(h);n.present.push(h.id);n.rev++;commit(n);return}
 if(k==='backup'&&el.files[0]){const n=C.validate(JSON.parse(await el.files[0].text()));migrate(n);if(n.world&&(!mapFor(n.world).has(n.world.pos)||!Array.isArray(n.world.chat)||!Array.isArray(n.world.visited)||!n.world.story))throw Error('Atlas do backup inválido.');if(s&&!confirm('Restaurar este backup sobre a campanha atual?'))return;hush();stopAmbience();tab='Cena';commit(n);return}
 if(el.dataset.portrait&&el.files[0]){if(s.pending||world().recoveryDraft||world().intrusionDraft)throw Error('Conclua a decisão pendente.');const id=el.dataset.portrait,file=el.files[0],rev=generation,bmp=await createImageBitmap(file),canvas=document.createElement('canvas');canvas.width=canvas.height=144;const size=Math.min(bmp.width,bmp.height);canvas.getContext('2d').drawImage(bmp,(bmp.width-size)/2,(bmp.height-size)/2,size,size,0,0,144,144);bmp.close();if(rev!==generation)return;let n=clone(s);n.heroes.find(h=>h.id===id).portrait=canvas.toDataURL('image/jpeg',.82);commit(n);return}
 if(k==='effort'){let p=clone(s.pending);p.task.esforco=Number(el.value);commit(C.prepare(C.cancel(s,p.id),p));return}
 if(!s)return;let n=clone(s),w=world(n);if(k.startsWith('mode-')){if(s.pending||s.combat?.active||w.recoveryDraft||w.intrusionDraft)throw Error('Resolva a decisão pendente ou o combate.');n.heroes.find(h=>h.id===k.slice(5)).controle=el.value;w.proposal=null;n.rev++}
 else if(['rate','volume'].includes(k))w[k]=Number(el.value);else if(k==='auto')w.auto=el.value==='on';else if(['profile','voice'].includes(k))w[k]=el.value;else return;
 commit(n);if(k==='volume')await ambience(mapFor(w).get(w.pos).terrain,w.volume)
}));
function migrate(state){
 if(!state.world){const w=world(state);w.story.discovered=state.events.some(x=>x.mission===state.mission&&x.description==='Examinar o emissor'&&x.success);w.line=state.events.filter(x=>x.mission===state.mission).at(-1)?.text||''}
}
if(s){try{migrate(s);AtlasCore.validateWorld(s.world);validateLiving(s.world)}catch(e){s=null;status('Campanha inválida. Restaure um backup válido.')}}
render();
