/* Braseiro Numenera: Mestre Humano Imersivo, Fluxo de Turnos, Sugestões Tipadas e Companheiros. */
(function(root,factory){const api=factory();if(typeof module==='object')module.exports=api;else root.MasterKernel=api;})(globalThis,()=>{
 'use strict';
 const CHANNELS=['NARRATIVA','FALA_PNJ','CHAT_MESTRE','MECANICA','DIARIO','CONSULTA_REGRA','PROPOSTA'];
 const TURN_STATES=['IDLE','INTENCAO','ARBITRAGEM','PROPOSTA_TESTE','CONFIRMACAO','COMMIT','NARRATIVA','AGUARDAR_JOGADOR'];

 const NarrativeGuardService={
  sanitize(text){
   let clean=String(text||'').replace(/\r\n/g,'\n');
   clean=clean.replace(/^\s*(?:local atual|clima(?: atualizado)?|horário|período|objetivo|status|hex|coordenada)\s*:\s*.*$/gim,'');
   clean=clean.replace(/^\s*(?:opções disponíveis|você pode|ações sugeridas)\s*:\s*$/gim,'');
   clean=clean.replace(/\b(?:a cena responde|antes que qualquer explicação|a cena não pede uma resposta|o sistema calculou)[^.!?]*[.!?]/gi,'');
   clean=clean.replace(/\b(?:actor_[a-z0-9_]+|hex\s*-?\d+,\s*-?\d+)\b/gi,'');
   clean=clean.replace(/\s*O que você faz\??\s*$/i,'');
   return clean.replace(/\n{3,}/g,'\n\n').trim();
  },
  validate(text){
   const errors=[];
   const lower=String(text||'').toLowerCase();
   if(/\b(?:como uma ia|assistente virtual|prompt|pipeline|json)\b/i.test(lower))errors.push('Voz de IA/meta detectada.');
   if(/\b(?:você sente medo|você fica impressionado|você odeia|você sente pavor)\b/i.test(lower))errors.push('Sequestro de emoção do herói detectado.');
   if(/\b(?:a cena responde|opções disponíveis:|local atual:)\b/i.test(lower))errors.push('Metalinguagem de interface detectada.');
   return {valid:errors.length===0,errors};
  },
  buildSystemInstruction(profile,ctx={}){
   const isDirect=profile==='Direto';
   return [
    'Você é o Mestre humano de uma mesa de Numenera clássico (Nono Mundo) em português do Brasil.',
    'IDENTIDADE: Conduza como um Mestre presencial em tempo real. A ficção vem antes da mecânica e retorna imediatamente depois dela.',
    'ANCORAGEM FÍSICA: Chame os heróis pelos nomes ('+(ctx.presentHeroes||'viajantes')+'). Cite vestes, armadura ('+(ctx.armor||'roupas de viagem')+') e armas visíveis.',
    'CÂMERA E CLIMA: Enquadre céu, luz, vento, temperatura e o estranho cotidiano dos mundos anteriores. Nunca comece repetindo a abertura.',
    'PNJs E AGÊNCIA: Dê voz em primeira pessoa somente aos PNJs presentes ('+(ctx.presentNpcs||'nenhum')+'). Nunca invente presença, itens no inventário ou teletransporte.',
    'PROIBIDO: Não diga "O que você faz?", não dite emoções ("você sente medo"), não use metalinguagem ("a cena responde", "status:", "hex"), não emita JSON dentro da narração falada.',
    isDirect?'ESTILO DIRETO: Seja conciso (até 2 frases), mantendo concretude sensorial.':'ESTILO IMERSIVO: Varie ritmo e intensidade (1-4), terminando com tensão posta ou pergunta situada a um personagem.'
   ].join('\n');
  },
  generateLocalImmersiveFallback(heroObj,ctx={}){
   const name=heroObj?.nome||'Viajante';
   const armor=heroObj?.equippedArmor?'sua armadura equipada':'suas vestes de viagem';
   const weapon=heroObj?.equippedWeapon?'sua arma ao alcance da mão':'seu equipamento preso ao cinto';
   const placeName=ctx.place||'o trecho adiante';
   const weather=ctx.weather||'ar carregado de poeira metálica';
   return `Sob ${weather}, o relevo ao redor de ${placeName} mantém uma vibração sutil sob os pés. ${name}, ajustando ${armor} e com ${weapon}, você observa os contornos estranhos do Nono Mundo à frente enquanto o vento percorre as ruínas antigas. O caminho exige uma decisão firme do grupo agora.`;
  }
 };

 function classifyIntent(input){
  const q=String(input||'').trim();
  if(!q)return {channel:'NARRATIVA',intent:'vazio',requiresTurn:false};
  if(/\b(como funciona|qual a regra|regra de|quanto custa|o que é margem|o que é esforço|como rola|página|manual)\b/i.test(q)||q.endsWith('?')&&/\b(esforço|margem|armadura|dano|cifra|artefato|recuperação|dificuldade|xp|grau)\b/i.test(q)){
   return {channel:'CONSULTA_REGRA',intent:'consulta_regra',requiresTurn:false};
  }
  if(/\b(falar|perguntar|conversar|dizer|responder|negociar)\b/i.test(q))return {channel:'FALA_PNJ',intent:'dialogo',requiresTurn:true};
  if(/\b(atacar|golpear|atirar|esquivar|lutar|combater)\b/i.test(q))return {channel:'MECANICA',intent:'combate',requiresTurn:true};
  if(/\b(viajar|caminhar|seguir|ir para|atravessar|cruzar)\b/i.test(q))return {channel:'MECANICA',intent:'viagem',requiresTurn:true};
  if(/\b(coletar|pegar|recolher|vasculhar|examinar|investigar)\b/i.test(q))return {channel:'MECANICA',intent:'exploracao',requiresTurn:true};
  if(/\b(descansar|recuperar|dormir|acampar)\b/i.test(q))return {channel:'MECANICA',intent:'descanso',requiresTurn:true};
  return {channel:'NARRATIVA',intent:'acao_livre',requiresTurn:true};
 }

 // Only unambiguous commands are routed to state-changing local handlers.
 function localAction(input){
  const q=String(input||'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase().trim().replace(/[.!]+$/,'');
  if(q.includes('?')||/\b(?:nao|se|talvez|poderia|posso|como|quanto)\b/.test(q))return null;
  const verb='(?:quero |vou |tento |desejo )?';
  if(new RegExp('^'+verb+'(?:coletar|coleto|recolher|recolho|buscar|busco|procurar|procuro|pegar|pego)(?: mais)? (?:a |as |os |um pouco de )?(?:sucata(?: numenera)?|componentes(?: locais)?)(?: (?:no terreno|aqui|locais))?$').test(q))return {action:'world-forage'};
  if(new RegExp('^'+verb+'(?:fabricar|fabrico|fazer|faco|construir|construo) (?:um pacote de |as )?tochas$').test(q))return {action:'workshop-craft'};
  if(new RegExp('^'+verb+'(?:reconhecer|reconheco|examinar|examino|investigar|investigo) (?:o )?terreno(?: ao redor)?$').test(q))return {action:'survey'};
  const travel=new RegExp('^'+verb+'(?:viajar|viajo|ir|vou|caminhar|caminho|seguir|sigo) (?:para |ate )?(?:o hex )?(-?\\d{1,5})\\s*,\\s*(-?\\d{1,5})$').exec(q);
  if(travel)return {action:'travel',hex:Number(travel[1])+','+Number(travel[2])};
  return null;
 }
 function adventureKind(s,w){if(w?.atlasData)return 'atlas';if(s.mission==='nave-semeadora'||/^(druissi-|semeadora-)/.test(s.scene))return 'nave-semeadora';if(s.mission==='sandbox-baluarte'||s.scene==='qi-portao')return 'sandbox-baluarte';if(s.mission==='ponte'||/^vale-/.test(s.mission)||/^(margem(?:-|$)|hex-)/.test(s.scene))return 'ponte';return 'unknown'}
 function isDemo(s,w){return adventureKind(s,w)==='ponte'}
 function aidStamp(s,w,id,recipient){return {id,recipient,campaign:s.id,mission:s.mission,scene:s.scene,pos:w.pos,side:w.side}}
 function validAid(s,w,aid,recipient,mode){if(!aid||aid.id===recipient||aid.recipient!==recipient||aid.campaign!==s.id||aid.mission!==s.mission||aid.scene!==s.scene||aid.pos!==w.pos||aid.side!==w.side)return false;
  const h=s.heroes.find(h=>h.id===aid.id);return !!h&&s.present.includes(h.id)&&s.present.includes(recipient)&&h.damageStage!==3&&(!mode||h.controle===mode)&&['curadoria','mestre'].includes(h.controle);
 }
 function sceneContext(s,w){const kind=adventureKind(s,w);const npcs=presentNpcs(s,w).map(n=>n.name);let objective='Explorar e decidir os próximos passos.';
  if(kind==='ponte')objective=w.story?.closed?'Iria recebeu a notícia.':w.story?.rescued?'Teren pediu que avisassem Iria.':'A pista de Teren leva à estação a leste da ponte.';
  else if(kind==='nave-semeadora')objective=w.story?.navRewarded?'Expedição concluída.':w.story?.navComplete?'Retornar a Druissi e prestar contas.':'Investigar a estrutura sob Druissi e decidir o destino das sementes.';
  else if(kind==='sandbox-baluarte')objective='Explorar as estradas do Baluarte.';
  return {kind,npcs,objective};
 }
 function sceneKey(s,w){return JSON.stringify([s.mission,s.scene,w?.pos||'',w?.side||''])}
 function validPortrait(p){return typeof p==='string'&&p.length<=400000&&/^data:image\/(jpeg|png|webp);base64,[A-Za-z0-9+/=]+$/.test(p)}
 function validateSceneRoster(w){
  const records=w?.sceneNpcs??[],portraits=w?.npcPortraits??{};
  if(!Array.isArray(records)||records.length>100||!portraits||typeof portraits!=='object'||Array.isArray(portraits)||Object.keys(portraits).length>100)throw Error('Cadastro de NPCs inválido.');
  const ids=new Set();for(const n of records){if(!n||typeof n.id!=='string'||!/^scene-npc-[a-zA-Z0-9-]+$/.test(n.id)||ids.has(n.id)||typeof n.name!=='string'||!n.name.trim()||n.name.length>100||typeof n.role!=='string'||!n.role.trim()||n.role.length>100||typeof n.description!=='string'||n.description.length>500||typeof n.location!=='string'||n.location.length>400||typeof n.active!=='boolean')throw Error('NPC de cena inválido.');ids.add(n.id)}
  for(const [id,p] of Object.entries(portraits)){if(!/^[a-zA-Z0-9_-]{1,120}$/.test(id)||!validPortrait(p))throw Error('Retrato de NPC inválido.')}
 }
 function presentNpcs(s,w){const base=canonicalNpcs(s,w),custom=(w?.sceneNpcs||[]).filter(n=>n.active&&n.location===sceneKey(s,w)).map(n=>({...n,present:true}));const seen=new Set();return [...base,...custom].filter(n=>{if(seen.has(n.id))return false;seen.add(n.id);return true}).map(n=>({...n,portrait:w?.npcPortraits?.[n.id]||n.portrait}))}
 function canonicalNpcs(s,w){
  if(w?.atlasData&&w.living){
   return (w.living.npcs||[]).filter(n=>n.active!==false&&n.hex===w.pos).map(n=>({id:n.id,name:n.name,role:n.role,description:n.description,portrait:n.portrait,present:true}));
  }
  const out=[];
  if(adventureKind(s,w)==='nave-semeadora'){
   if(s.scene==='druissi-praca'){
    out.push({id:'npc-geirn',name:'Geirn',role:'morador desesperado',present:true});
    out.push({id:'npc-theybis',name:'Theybis',role:'iniciado Hozai',present:true});
   }
   return out;
  }
  if(adventureKind(s,w)==='sandbox-baluarte')return out;
  if(!w?.atlasData){
   if(!isDemo(s,w))return out;
   if(w?.pos==='0,0'&&w.side==='oeste')out.push({id:'npc-iria',name:'Iria',role:'irmã de Teren',present:true});
   if(w?.pos==='1,0'&&w?.story?.rescued)out.push({id:'npc-teren',name:'Teren',role:'técnico resgatado',present:true});
   if(w?.pos==='-1,1')out.push({id:'npc-sela',name:'Sela',role:'cartógrafa do vale',present:true});
  }
  return out;
 }

 function makeCmd(s,actorId,spec){
  return {
   actionId:spec.actionId,
   campaignId:s.id,
   missionId:s.mission,
   sceneId:s.scene,
   expectedRevision:s.rev,
   actorId,
   intent:spec.intent,
   targetId:spec.targetId||null,
   location:spec.location||s.scene,
   preconditions:spec.preconditions||[],
   ruleCategory:spec.ruleCategory||'cena',
   costPreview:spec.costPreview||null,
   route:spec.route,
   label:spec.label
  };
 }

 function validateCandidate(s,w,cmd){
  if(!cmd||!cmd.actionId||!cmd.route||!cmd.label)return {valid:false,reason:'Comando incompleto'};
  if(cmd.campaignId!==s.id||cmd.missionId!==s.mission||cmd.sceneId!==s.scene||cmd.expectedRevision!==s.rev)return {valid:false,reason:'Snapshot desatualizado'};
  const actor=s.heroes.find(h=>h.id===cmd.actorId);
  if(!actor||!s.present.includes(cmd.actorId)||actor.damageStage===3||(!Number.isInteger(actor.damageStage)&&actor.reservas&&Object.values(actor.reservas).every(p=>p.atual===0)))return {valid:false,reason:'Ator ausente'};
  if(cmd.targetId===cmd.actorId)return {valid:false,reason:'Não pode mirar em si mesmo'};
  if(cmd.intent==='dialogo'&&cmd.targetId){
   const npcs=presentNpcs(s,w);
   if(!npcs.some(n=>n.id===cmd.targetId||n.name===cmd.targetId))return {valid:false,reason:'PNJ ausente da cena'};
  }
  if(cmd.intent==='coleta'&&!(s.resources?.emissor>0))return {valid:false,reason:'Recurso esgotado'};
  if(s.pending&&!['resolver_teste','cancelar_teste'].includes(cmd.intent))return {valid:false,reason:'Existe teste pendente'};
  if(w?.recoveryDraft&&cmd.intent!=='resolver_recuperacao')return {valid:false,reason:'Existe recuperação pendente'};
  if(w?.intrusionDraft&&!['aceitar_intrusao','recusar_intrusao'].includes(cmd.intent))return {valid:false,reason:'Existe intrusão pendente'};
  return {valid:true,reason:null};
 }

 function validateSuggestion(s,w,cmd){const basic=validateCandidate(s,w,cmd);if(!basic.valid)return basic;const expected=suggestActions(s,w,cmd.actorId).find(c=>c.actionId===cmd.actionId);if(!expected||['route','intent','targetId','actorId','location','ruleCategory'].some(k=>expected[k]!==cmd[k]))return {valid:false,reason:'Ação ou destino indisponível neste estado'};return basic}
 function suggestActions(s,w,actorId){
  const hid=actorId||s.present[0];
  const cmds=[];
  if(s.pending){
   cmds.push(makeCmd(s,s.pending.actor,{actionId:'roll',intent:'resolver_teste',ruleCategory:'teste',route:'ui:roll',label:'Rolar d20 para '+s.pending.description}));
   cmds.push(makeCmd(s,s.pending.actor,{actionId:'cancel',intent:'cancelar_teste',ruleCategory:'teste',route:'ui:cancel',label:'Cancelar teste pendente'}));
   return cmds.filter(c=>validateCandidate(s,w,c).valid);
  }
  if(w?.recoveryDraft){
   cmds.push(makeCmd(s,w.recoveryDraft.actor,{actionId:'tab-Grupo',intent:'resolver_recuperacao',ruleCategory:'recuperacao',route:'ui:tab-Grupo',label:'Abrir distribuição de recuperação'}));
   return cmds.filter(c=>validateCandidate(s,w,c).valid);
  }
  if(w?.intrusionDraft){
   cmds.push(makeCmd(s,w.intrusionDraft.actor,{actionId:'intrusion-accept',intent:'aceitar_intrusao',ruleCategory:'intrusao',route:'ui:intrusion-accept',label:'Aceitar Intromissão (+1 XP para dois heróis)'}));
   cmds.push(makeCmd(s,w.intrusionDraft.actor,{actionId:'intrusion-refuse',intent:'recusar_intrusao',ruleCategory:'intrusao',route:'ui:intrusion-refuse',label:'Recusar Intromissão (1 XP)'}));
   return cmds.filter(c=>validateCandidate(s,w,c).valid);
  }
  if(w?.living?.pending?.length){
   const encId=w.living.pending[0];
   cmds.push(makeCmd(s,hid,{actionId:'tab-Mundo Vivo',intent:'resolver_encontro',targetId:encId,ruleCategory:'mundo_vivo',route:'ui:tab-Mundo Vivo',label:'Abrir encontro pendente no Mundo Vivo'}));
   return cmds.filter(c=>validateCandidate(s,w,c).valid);
  }
  if(s.combat?.active){
   cmds.push(makeCmd(s,hid,{actionId:'tab-Combate',intent:'combate',ruleCategory:'combate',route:'ui:tab-Combate',label:'Abrir painel de combate ativo'}));
   return cmds.filter(c=>validateCandidate(s,w,c).valid);
  }
  if(w?.atlasData){
   cmds.push(makeCmd(s,hid,{actionId:'survey',intent:'exploracao',ruleCategory:'percepcao',route:'ui:survey',label:'Reconhecer o terreno ao redor'}));
   const npcs=presentNpcs(s,w);
   for(const n of npcs.slice(0,2)){
    cmds.push(makeCmd(s,hid,{actionId:'talk-'+n.id,intent:'dialogo',targetId:n.id,ruleCategory:'social',route:'ui:talk-'+n.id,label:'Conversar com '+n.name}));
   }
   cmds.push(makeCmd(s,hid,{actionId:'map',intent:'viagem',ruleCategory:'atlas',route:'ui:map',label:'Escolher rumo no atlas'}));
  }else if(adventureKind(s,w)==='nave-semeadora'){
   if(s.scene==='druissi-praca'){
    cmds.push(makeCmd(s,hid,{actionId:'nav-talk-geirn',intent:'dialogo',targetId:'npc-geirn',ruleCategory:'social',route:'ui:nav-talk-geirn',label:'Falar com Geirn sobre o desaparecimento'}));
    cmds.push(makeCmd(s,hid,{actionId:'nav-talk-theybis',intent:'dialogo',targetId:'npc-theybis',ruleCategory:'social',route:'ui:nav-talk-theybis',label:'Ouvir a proposta de Theybis (Hozai)'}));
    cmds.push(makeCmd(s,hid,{actionId:'nav-enter-mezanino',intent:'viagem',ruleCategory:'exploracao',route:'ui:nav-enter-mezanino',label:'Descer à fenda da Nave Semeadora'}));
    if(w.story?.navComplete&&!w.story?.navRewarded)cmds.push(makeCmd(s,hid,{actionId:'nav-claim-reward',intent:'missao',ruleCategory:'missao',route:'ui:nav-claim-reward',label:'Concluir expedição em Druissi (+2 XP)'}));
   }else if(s.scene==='semeadora-mezanino'){
    if(!w.story?.navCircle)cmds.push(makeCmd(s,hid,{actionId:'nav-circle',intent:'exploracao',ruleCategory:'numenera',route:'ui:nav-circle',label:'Tocar o círculo gelatinoso laranja'}));
    if(!w.story?.navHatch)cmds.push(makeCmd(s,hid,{actionId:'nav-hatch',intent:'exploracao',ruleCategory:'percepcao',route:'ui:nav-hatch',label:'Procurar escotilha oculta (Percepção dif 6)'}));
    if(!w.story?.navSpiderDown)cmds.push(makeCmd(s,hid,{actionId:'nav-fight-spider',intent:'combate',ruleCategory:'combate',route:'ui:nav-fight-spider',label:'Enfrentar Aranha de Aço (Nv 3)'}));
    cmds.push(makeCmd(s,hid,{actionId:'nav-to-alagada',intent:'viagem',ruleCategory:'movimento',route:'ui:nav-to-alagada',label:'Descer à Câmara Alagada'}));
    cmds.push(makeCmd(s,hid,{actionId:'nav-to-druissi',intent:'viagem',ruleCategory:'movimento',route:'ui:nav-to-druissi',label:'Retornar a Druissi'}));
   }else if(s.scene==='semeadora-alagada'){
    if(!w.story?.navDisc)cmds.push(makeCmd(s,hid,{actionId:'nav-search-water',intent:'exploracao',ruleCategory:'percepcao',route:'ui:nav-search-water',label:'Vasculhar o fundo da Câmara Alagada'}));
    if(!w.story?.navMesoDown)cmds.push(makeCmd(s,hid,{actionId:'nav-fight-mesomeme',intent:'combate',ruleCategory:'combate',route:'ui:nav-fight-mesomeme',label:'Enfrentar Mesomeme (Nv 5)'}));
    cmds.push(makeCmd(s,hid,{actionId:'nav-to-corredor',intent:'viagem',ruleCategory:'movimento',route:'ui:nav-to-corredor',label:'Avançar ao Corredor em Chamas'}));
   }else if(s.scene==='semeadora-corredor'){
    if(!w.story?.navDial)cmds.push(makeCmd(s,hid,{actionId:'nav-dial',intent:'exploracao',ruleCategory:'numenera',route:'ui:nav-dial',label:'Ajustar mostrador para bloquear chama'}));
    cmds.push(makeCmd(s,hid,{actionId:'nav-to-sementes',intent:'viagem',ruleCategory:'movimento',route:'ui:nav-to-sementes',label:'Entrar na Câmara das Sementes'}));
   }else if(s.scene==='semeadora-sementes'){
    if(!w.story?.navComplete){
     cmds.push(makeCmd(s,hid,{actionId:'nav-destroy-seeds',intent:'exploracao',ruleCategory:'potencia',route:'ui:nav-destroy-seeds',label:'Destruir as Sementes (Percurso A)'}));
     cmds.push(makeCmd(s,hid,{actionId:'nav-extract-sample',intent:'exploracao',ruleCategory:'numenera',route:'ui:nav-extract-sample',label:'Extrair amostra para Theybis (Percurso B)'}));
    }
    cmds.push(makeCmd(s,hid,{actionId:'nav-to-druissi',intent:'viagem',ruleCategory:'movimento',route:'ui:nav-to-druissi',label:'Retornar à Praça de Druissi'}));
   }
  }else if(adventureKind(s,w)==='sandbox-baluarte'){
   cmds.push(makeCmd(s,hid,{actionId:'survey',intent:'exploracao',ruleCategory:'percepcao',route:'ui:survey',label:'Explorar arredores do Baluarte'}));
   cmds.push(makeCmd(s,hid,{actionId:'map',intent:'viagem',ruleCategory:'atlas',route:'ui:map',label:'Escolher rumo no atlas'}));
  }else if(isDemo(s,w)){
   const npcs=presentNpcs(s,w);
   if(w?.pos==='0,0'){
    if(npcs.some(n=>n.id==='npc-iria'))cmds.push(makeCmd(s,hid,{actionId:'ask',intent:'dialogo',targetId:'npc-iria',ruleCategory:'social',route:'ui:ask',label:'Perguntar a Iria quem atravessou'}));
    cmds.push(makeCmd(s,hid,{actionId:'inspect',intent:'exploracao',ruleCategory:'numenera',route:'ui:inspect',label:'Examinar o emissor da ponte'}));
    cmds.push(makeCmd(s,hid,{actionId:'cross',intent:'viagem',ruleCategory:'movimento',route:'ui:cross',label:'Cruzar a ponte'}));
    if(w.story?.discovered&&s.resources?.emissor>0)cmds.push(makeCmd(s,hid,{actionId:'collect',intent:'coleta',ruleCategory:'coleta',route:'ui:collect',label:'Recolher a cifra revelada'}));
    if(npcs.some(n=>n.id==='npc-iria')&&w.story?.rescued&&!w.story?.closed)cmds.push(makeCmd(s,hid,{actionId:'finish',intent:'dialogo',targetId:'npc-iria',ruleCategory:'missao',route:'ui:finish',label:'Contar a Iria onde está Teren'}));
   }else if(w?.pos==='1,0'){
    if(w.story?.rescued&&npcs.some(n=>n.id==='npc-teren'))cmds.push(makeCmd(s,hid,{actionId:'ask',intent:'dialogo',targetId:'npc-teren',ruleCategory:'social',route:'ui:ask',label:'Conversar com Teren'}));
    if(!w.story?.rescued){
     cmds.push(makeCmd(s,hid,{actionId:'rescue',intent:'exploracao',ruleCategory:'potencia',route:'ui:rescue',label:'Abrir a comporta da estação'}));
     cmds.push(makeCmd(s,hid,{actionId:'listen',intent:'exploracao',ruleCategory:'percepcao',route:'ui:listen',label:'Ouvir as batidas na comporta'}));
    }
   }else{
    if(npcs.some(n=>n.id==='npc-sela'))cmds.push(makeCmd(s,hid,{actionId:'ask',intent:'dialogo',targetId:'npc-sela',ruleCategory:'social',route:'ui:ask',label:'Pedir orientação a Sela'}));
    cmds.push(makeCmd(s,hid,{actionId:'survey',intent:'exploracao',ruleCategory:'percepcao',route:'ui:survey',label:'Reconhecer o terreno'}));
   }
   cmds.push(makeCmd(s,hid,{actionId:'map',intent:'viagem',ruleCategory:'atlas',route:'ui:map',label:'Escolher rumo no atlas'}));
  }
  return cmds.filter(c=>validateCandidate(s,w,c).valid).slice(0,5);
 }

 const TurnDirector={
  createTurn(s,actorId,intent){
   return {
    turnId:'turn-'+s.rev+'-'+Date.now(),
    campaignId:s.id,
    missionId:s.mission,
    sceneId:s.scene,
    actorId,
    expectedRevision:s.rev,
    stage:'INTENCAO',
    intent:intent||'acao_livre',
    stale:false
   };
  },
  transition(turn,nextStage){
   if(!TURN_STATES.includes(nextStage))throw Error('Estado de turno inválido: '+nextStage);
   return {...turn,stage:nextStage};
  },
  isCurrent(turn,s){
   return !!turn&&turn.campaignId===s.id&&turn.missionId===s.mission&&turn.sceneId===s.scene&&turn.expectedRevision===s.rev&&!turn.stale;
  }
 };

 const PartyDirector={
  evaluateCompanions(s,w,activeHeroId){
   const companions=s.heroes.filter(h=>h.id!==activeHeroId&&s.present.includes(h.id)&&h.damageStage!==3);
   return companions.map(h=>{
    const mode=h.controle;
    const opinion=adventureKind(s,w)==='nave-semeadora'?'Vou vigiar a passagem e procurar sinais de perigo nesta câmara.':adventureKind(s,w)==='sandbox-baluarte'?'Vou observar os arredores e procurar uma rota segura.':w?.atlasData?'Vou observar os sinais do terreno e manter cobertura.':w?.pos==='1,0'&&!w?.story?.rescued?'As batidas vêm de baixo da comporta. Posso ajudar a forçar ou escutar.':'Estou atento ao movimento ao redor enquanto vocês decidem.';
    return {id:h.id,nome:h.nome,mode,opinion,canPropose:mode==='curadoria',canActAutonomously:mode==='mestre'};
   });
  }
 };

 return {adventureKind,sceneContext,aidStamp,validAid,isDemo,CHANNELS,TURN_STATES,NarrativeGuardService,classifyIntent,localAction,presentNpcs,sceneKey,validateSceneRoster,validPortrait,validateSuggestion,suggestActions,TurnDirector,PartyDirector};
});
