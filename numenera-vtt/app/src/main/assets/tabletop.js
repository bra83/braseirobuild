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
 const title=w.atlasData?.name || Adventures.getAdventure(MasterKernel.adventureKind(s,w)).title;
 return '<section><h1>Aventura</h1><h2>'+esc(title)+'</h2><p>'+esc(place(w))+' · '+esc(time(w))+'</p><div class="tokens">'+s.heroes.filter(h=>s.present.includes(h.id)).map(token).join('')+'</div>'+btn('tab-Cena','Continuar sessão',false,'primary')+'</section><section><h2>Campanha</h2>'+btn('camp-exit','Abrir outra campanha')+' '+btn('export','Exportar campanha')+backupImport()+'</section>';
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
 return '<section><h1>Mesa de dados</h1>'+[4,6,8,10,12,20,100].map(n=>btn('dice-d'+n,'d'+n,!!s.pending)).join(' ')+'</section><section><h2>Últimas rolagens</h2>'+s.events.filter(e=>e.die!=null||/ rola d\d+ manual:/.test(e.text||'')).slice(-10).reverse().map(e=>'<p>'+esc(e.text||e.description)+(e.die!=null?' · d20 '+esc(e.die):'')+'</p>').join('')+'</section>';
}
function tokensPage(w) {
 return '<section><h1>Tokens</h1>'+s.heroes.map(h=>'<article>'+token(h)+'<label>Retrato<input type="file" data-portrait="'+esc(h.id)+'" accept="image/*"></label>'+btn('hero-portrait-gen-'+h.id,'Gerar retrato',busy)+'</article>').join('')+'<h2>NPCs presentes</h2>'+MasterKernel.presentNpcs(s,w).map(n=>'<article>'+token({nome:n.name,portrait:w.npcPortraits?.[n.id]})+'<label>Retrato<input type="file" data-npc-portrait="'+esc(n.id)+'" accept="image/*"></label></article>').join('')+'</section>';
}
function missionsPage(w) {
 const quests=w.quests||[];
 return '<section><h1>Missões</h1><h2>Aventura em curso</h2><p>'+esc(w.atlasData?.name||Adventures.getAdventure(MasterKernel.adventureKind(s,w)).title)+'</p><p>'+esc(MasterKernel.sceneContext(s,w).objective)+'</p>'+btn('tab-Cena','Voltar à sessão')+'</section><section><h2>Missões secundárias</h2>'+quests.map(q=>'<article><strong>'+esc(q.title)+'</strong><p>'+esc(q.objective)+'</p>'+(q.done?'Concluída':btn('quest-complete-'+q.id,'Concluir missão',!!s.pending))+'</article>').join('')+'<label>Missão<input id="quest-title" maxlength="100"></label><label>Objetivo<textarea id="quest-goal" maxlength="500"></textarea></label>'+btn('quest-add','Registrar missão',!!s.pending)+'</section>';
}
function updateQuest(a) {
 if(s.pending||s.combat?.active)throw Error('Resolva a ação da mesa antes de registrar a missão.');
 if(a==='quest-add'){
  const title=get('quest-title').value.trim(), objective=get('quest-goal').value.trim();
  if(!title||!objective)throw Error('Preencha a missão e seu objetivo.');
  note('Missão registrada: '+title,w=>{(w.quests??=[]).push({id:uid(),title,objective,done:false})});
 }else{
  const id=a.slice('quest-complete-'.length);
  const quest=world().quests?.find(q=>q.id===id);
  if(!quest||quest.done)throw Error('Missão indisponível.');
  note('Missão concluída: '+quest.title,w=>{w.quests.find(q=>q.id===id).done=true});
 }
}
window.openTableScreen = function(name) {
 if(activeRoll||!Object.hasOwn(tableScreens,name))return;
 if(!s){status('Abra uma campanha em Aventura.');return;}
 guard(()=>handle('tab-'+name));
};
window.stopTableAudio = function(){hush();stopAmbience();window.TableAudio?.stopAll();status('Áudio interrompido.');};

if(window.AndroidTable)document.documentElement.classList.add('native-table');
render();
