/* Destination names follow MainActivity.buildShell in Braseiro D&D Normal. */
const tableScreens = {
 'Aventura':campaignPage, 'Mestre IA':sessionPage, 'Combate':combatPage,
 'Companhia':companyPage, 'Mundo Vivo':livingPage, 'Facções':factionPage,
 'Mapa':mapPage, 'Dados':dicePage, 'Heróis':party, 'Missões':missionsPage,
 'Diário':journal, 'Manuais':rulesPage, 'Tokens':tokensPage,
 'Áudio':audioPage, 'Config':settingsPage
};
const tableAliases = {Cena:'Mestre IA', Grupo:'Heróis', Atlas:'Mapa', Mestre:'Config'};
function campaignPage(w) {
 const title=w.atlasData?.name || (Adventures.getAdventure(MasterKernel.adventureKind(s,w))?.title||s.mission);
 const context=MasterKernel.sceneContext(s,w);
 const combat=!!s.combat?.active;
 const resume=combat?'Combate':'Cena';
 const label=combat?'Retomar combate':s.pending?'Resolver teste pendente':'Continuar sessão';
 const roster=livingHeroes().map(h=>token(h)).join('')+npcTokens(w);
 return '<section><h1>'+esc(title)+'</h1><p>'+esc(place(w))+' · '+esc(time(w))+'</p><div class="tokens">'+roster+'</div><h2>Objetivo atual</h2><p>'+esc(context.objective)+'</p>'+btn('tab-'+resume,label,false,'primary')+'</section>'+
 '<section><h2>Mesa</h2><div class="actions">'+btn('tab-Heróis','Abrir fichas')+btn('tab-Mapa','Abrir mapa')+btn('tab-Diário','Consultar diário')+'</div></section>'+
 '<section><details><summary>Gerenciar campanha</summary>'+btn('camp-exit','Abrir outra campanha')+' '+btn('export','Exportar campanha')+backupImport()+'</details></section>';
}
function sessionPage(w) {return scene(w)+masterChat(w);}
function companyPage(w) {
 const members=s.heroes.filter(h=>s.present.includes(h.id));
 return '<section><h1>Companhia</h1>'+members.map(h=>'<article>'+token(h)+field('mode-'+h.id,'Controle',C.modes.map(m=>option(m,modes[m],h.controle)).join(''))+btn('select-'+h.id,'Assumir foco',!!s.pending)+'</article>').join('')+btn('opinions','O que os companheiros acham?',!!s.pending||members.length<2)+(w.proposal?'<p>'+esc(w.proposal.text)+'</p>'+btn('approve','Aceitar proposta')+btn('reject','Recusar proposta'):'')+'</section>';
}
function factionPage(w) {
 const factions=w.living?.factions||[];
 return '<section><h1>Facções</h1>'+(w.atlasData?btn('world-load-factions','Carregar facções do Nono Mundo',!!s.pending||busy):'<p>Abra uma região no mapa para registrar sua influência.</p>')+factions.map(f=>'<article><h2>'+esc(f.name)+'</h2><p>'+esc(f.goal)+'</p><strong>Influência '+esc(f.influence)+'</strong></article>').join('')+'</section>';
}
function dicePage() {
 return diceSettings(world())+'<section><h1>Mesa de dados</h1>'+[4,6,8,10,12,20,100].map(n=>btn('dice-d'+n,'d'+n,!!s.pending)).join(' ')+'</section><section><h2>Últimas rolagens</h2>'+s.events.filter(e=>e.die!=null||/ rola d\d+ manual:/.test(e.text||'')).slice(-10).reverse().map(e=>'<p>'+esc(e.text||e.description)+(e.die!=null&&!/ rola d\d+ manual:/.test(e.text||'')?' · Resultado '+esc(e.die):'')+'</p>').join('')+'</section>';
}
function tokensPage(w){return '<section><h1>Tokens dos heróis</h1>'+s.heroes.map(h=>'<article>'+token(h)+'<label>Retrato<input type="file" data-portrait="'+esc(h.id)+'" accept="image/*"></label>'+(window.AndroidMedia?btn('hero-portrait-import-'+h.id,'Importar da galeria',busy):'')+btn('hero-portrait-gen-'+h.id,'Gerar retrato',busy)+'</article>').join('')+'</section>'+sceneRosterPanel(w)}
function missionsPage(w) {
 const quests=w.quests||[],locked=!!s.pending||!!s.combat?.active||!!w.recoveryDraft||!!w.intrusionDraft||busy;
 return '<section><h1>Missões</h1><h2>Aventura em curso</h2><p>'+esc(w.atlasData?.name||(Adventures.getAdventure(MasterKernel.adventureKind(s,w))?.title||s.mission))+'</p><p>'+esc(MasterKernel.sceneContext(s,w).objective)+'</p>'+btn('tab-Cena','Voltar à sessão')+'</section><section><h2>Missões secundárias</h2>'+quests.map(q=>'<article><strong>'+esc(q.title)+'</strong><p>'+esc(q.objective)+'</p>'+(q.location?'<small>Origem: '+esc(q.location)+'</small>':'')+(q.notes||[]).map(n=>'<p>'+esc(n)+'</p>').join('')+(q.done?'Concluída':btn('quest-progress-'+q.id,'Registrar progresso',locked)+btn('quest-complete-'+q.id,'Concluir missão',locked))+'</article>').join('')+'<label>Missão<input id="quest-title" maxlength="100"></label><label>Objetivo<textarea id="quest-goal" maxlength="500"></textarea></label>'+btn('quest-add','Registrar missão',locked)+'</section>';
}
function updateQuest(a) {
 if(s.pending||s.combat?.active)throw Error('Resolva a ação da mesa antes de registrar a missão.');
 if(a==='quest-add'){
  const title=get('quest-title').value.trim(), objective=get('quest-goal').value.trim();
  if(title.length>100||objective.length>500||(world().quests||[]).length>=100||!title||!objective)throw Error('Preencha a missão e seu objetivo.');
  note('Missão registrada: '+title,w=>{(w.quests??=[]).push({id:uid(),title,objective,done:false,location:place(w),notes:[]})});
 }else if(a.startsWith('quest-progress-')){
  const id=a.slice('quest-progress-'.length),quest=world().quests?.find(q=>q.id===id);
  if(!quest||quest.done||(quest.notes||[]).length>=20)throw Error('Missão indisponível para nova anotação.');
  const progress=prompt('O que foi realizado nesta missão?')?.trim();if(!progress)return;
  if(progress.length>500)throw Error('Use até 500 caracteres.');
  note('Progresso em '+quest.title+': '+progress,w=>{(w.quests.find(q=>q.id===id).notes??=[]).push(progress)});
 }else if(a.startsWith('quest-complete-')){
  const id=a.slice('quest-complete-'.length);
  const quest=world().quests?.find(q=>q.id===id);
  if(!quest||quest.done)throw Error('Missão indisponível.');
  note('Missão concluída: '+quest.title,w=>{w.quests.find(q=>q.id===id).done=true});
 }else throw Error('Ação de missão desconhecida.');
}
window.openTableScreen = function(name) {
 if(physicalRollPending||!Object.hasOwn(tableScreens,name))return;
 if(!s){tab='Aventura';render();if(name!=='Aventura')status('Crie ou abra uma campanha para acessar '+name+'.');return true;}
 guard(()=>handle('tab-'+name));return true;
};
window.stopTableAudio = function(){cancelMaster();hush();stopAmbience();window.TableAudio?.stopAll();status('Áudio interrompido.');};

window.Tabletop={screens:tableScreens,aliases:tableAliases};
render();
