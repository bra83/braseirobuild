/* Catálogo navegável e determinístico; nenhuma dependência de Gemini, vetor, rede ou RAG. */
(function(root){'use strict';
const normalize=x=>String(x??'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLocaleLowerCase('pt-BR').replace(/[^a-z0-9]+/g,' ').trim();
const stat=x=>({potencia:'Potência',velocidade:'Velocidade',intelecto:'Intelecto'})[x]||x||'';

// Resumos autorais revisados contra Numenera Corebook (2013), paginação impressa.
// Não são tradução integral nem uma declaração de automação de todas as regras.
const reference=[
 ['nova-tentativa','Regras','Nova tentativa após falha','89','Uma nova tentativa da mesma tarefa usa outra ação e exige ao menos um nível de Esforço. O mestre pode decidir que não há nova oportunidade. Ataques em rodadas diferentes não são novas tentativas da mesma ação.',['tentar novamente','repetir tarefa','falha']],
 ['xp-repeticao','Regras','Repetição de rolagem com XP','110','Gastar 1 XP permite repetir uma rolagem e conservar o resultado mais favorável, inclusive ajudando outra pessoa. Decida antes de consolidar consequências. A reversão de consequências já registradas ainda exige adjudicação.',['rerrolar','repetir dado','repetir rolagem','reroll','1 xp']],
 ['xp-descoberta','Regras','Experiência por descobertas','108–110','A experiência recompensa descobertas e objetivos relevantes. Eliminar inimigos ou vencer uma tarefa comum não concede XP automaticamente.',['ganhar xp','experiência','recompensa']],
 ['xp-situacional','Regras','Benefícios situacionais por XP','111','Com aprovação do mestre, 2 XP podem conceder treinamento restrito a uma situação ou região. Não equivalem a treinamento geral permanente. Adjudicação manual.',['benefício temporário','treinamento situacional']],
 ['xp-longo','Regras','Benefícios narrativos duradouros','111–112','Com 3 XP e acordo narrativo, o personagem pode consolidar vantagens duradouras, por exemplo um contato ou uma moradia. A aquisição precisa fazer sentido na história. Adjudicação manual.',['benefício duradouro','contato']],
 ['esforco-dano','Regras','Esforço aplicado ao dano','22','Cada nível dedicado ao dano acrescenta 3 pontos em um ataque comum; divide-se o limite total de Esforço entre acerto e dano. Ataques de área têm tratamento próprio.',['esforço de dano','esforço ao dano','aumentar dano']],
 ['margem-unica','Regras','Margem uma vez por ação','21–22','Some os gastos da mesma Reserva relativos à ação antes de descontar sua Margem. Não desconte a mesma Margem separadamente para capacidade e Esforço.',['custo de capacidade','desconto de margem']],
 ['custo-inicial','Regras','Custo inicial opcional','89','Se a mesa usar esta opção, o mestre pode exigir um gasto de Reserva apenas para tentar a tarefa; isso não reduz sua dificuldade. Aplique a Margem apenas uma vez à ação.',['custo inicial','regra opcional']],
 ['automatico','Regras','Sucesso sem rolagem','87','Uma tarefa cuja dificuldade final chega a zero é bem-sucedida sem d20. Não produz efeitos de 19 ou 20 naturais.',['dificuldade zero','sucesso automático']],
 ['bonus-dado','Regras','Bônus numéricos no dado','87','Bônus ao valor do dado não são passos de dificuldade. Quando o total alcança +3, converta-o em um recurso auxiliar em vez de somá-lo ao d20; respeite os limites de recursos. Adjudicação manual para modificadores não cadastrados.',['bônus no dado','modificador numérico']],
 ['rodada','Regras','Rodadas, turnos e ações','85','Uma rodada representa aproximadamente cinco a dez segundos. Cada participante tem um turno para agir; a ficção determina o momento de efeitos e reações.',['rodada de combate','economia de ação']],
 ['movimento-imediato','Regras','Movimento imediato','89–100','Um deslocamento de até aproximadamente 3 m pode acompanhar outra ação; deslocar-se até cerca de 15 m normalmente ocupa a ação, e até 30 m requer avaliação de Velocidade.',['mover imediato','movimento curto','movimento longo']],
 ['perseguicao','Regras','Perseguições','100–102','Um teste de Velocidade contra o nível do adversário pode resolver uma perseguição simples. Se a cena exigir mais detalhe, o mestre pode usar uma sequência de testes. Adjudicação manual.',['fugir','perseguir','corrida']],
 ['dia-nono','Regras','Duração do dia no Nono Mundo','90, 94','O dia ficcional dura 28 horas. O relógio da campanha deve distinguir essa duração das horas reais do dispositivo. O ano tem 312 dias. Os limites de iluminação e as estações da mesa são convenções do aplicativo.',['28 horas','relógio do mundo','duração do dia']],
 ['recuperacao-marcador','Regras','Recuperar o marcador de dano','94','Elevar uma Reserva de zero a um ou mais pontos melhora o marcador de dano em um estágio. Se todas as Reservas estiverem positivas, uma recuperação pode ser usada para tratar um estágio perdido por dano especial.',['recuperar enfraquecimento','restaurar marcador']],
 ['dano-ambiental','Regras','Dano ambiental','93–94','Frio intenso, calor, radiação e outras exposições podem causar dano mesmo sem atacante. Armadura física normalmente não protege, salvo proteção apropriada à ameaça.',['radiação','frio','calor','perigo ambiental']],
 ['dano-reservas','Regras','Transferência de dano entre Reservas','93','Quando a Reserva atingida não basta, o excesso pode atingir as demais conforme a regra de dano. A proteção depende da natureza original do ataque, não da Reserva que recebe o excesso.',['dano excedente','reservas zeradas']],
 ['dano-intelecto','Regras','Dano de Intelecto e Velocidade','93','Ataques que atingem diretamente Intelecto ou Velocidade normalmente ignoram Armadura física. Proteções específicas contra aquele dano ainda podem se aplicar.',['dano mental','armadura contra intelecto']],
 ['aturdimento','Regras','Atordoamento e perda de turno','95','Um personagem atordoado no sentido de desorientação sofre uma etapa adicional de dificuldade durante o efeito. Um personagem incapacitado por choque perde o turno, mas ainda pode realizar testes defensivos. Consulte a duração da capacidade.',['desorientado','atordoado','stun','daze']],
 ['veneno-doenca','Regras','Venenos e doenças','95','Resistência normalmente usa defesa de Potência; consequências e novos testes dependem da substância ou doença. Não trate todo efeito como dano instantâneo. Adjudicação conforme a ficha da ameaça.',['veneno','doença','paralisia']],
 ['cobertura','Regras','Cobertura no campo tático','95','Cobertura parcial significativa favorece o defensor em um passo. Cobertura total pode impedir um ataque direto. Obstáculos desenhados não alteram a mecânica sozinhos: confirme o modificador.',['cobertura','abrigo','obstáculo','cobertura parcial']],
 ['luz-fraca','Regras','Iluminação reduzida','96','Luz fraca dificulta acertar alvos visíveis; treinamento adequado pode neutralizar a penalidade. Escuridão, distância e invisibilidade precisam de adjudicação própria.',['escuridão','luz baixa','visibilidade']],
 ['ajuda','Regras','Ajudar outro personagem','101','Ajudar consome a ação do colaborador. Treinamento superior pode favorecer a tarefa; se não superar o executor, a ajuda válida normalmente dá +1 ao dado. Inaptidão impede auxiliar nessa tarefa.',['ajudar','auxílio','cooperação']],
 ['acoes-complementares','Regras','Ações complementares','101','Duas ações diferentes e coordenadas podem receber +2 cada quando a condição de treinamento é satisfeita. Não é o mesmo que repetir a ação do parceiro. Adjudicação manual.',['trabalho em equipe','ação complementar']],
 ['distracao','Regras','Distrair um adversário','101','Usar o turno para distrair pode prejudicar os ataques do alvo em um passo por uma rodada. Várias distrações não se acumulam. Adjudicação manual.',['distrair','distração']],
 ['proteger','Regras','Receber ataque por aliado','101','Um personagem pode usar sua ação para receber um ataque destinado a um aliado próximo. O golpe acerta automaticamente e causa um ponto adicional de dano; só se pode fazer isso uma vez por rodada. Adjudicação manual.',['interpor','proteger aliado']],
 ['descarga','Regras','Cifras anoéticas e ocúlticas','278–279','Cifras anoéticas contam como uma unidade para o limite; as ocúlticas contam como duas. O excesso exige avaliar o risco pela regra específica. Consulte o tipo da cifra antes de calcular a carga.',['cifra ocúltica','cifra anoética','limite de cifras']],
 ['objetos','Regras','Danificar objetos','98','O nível do objeto determina sua resistência; considere também a Armadura do material. Um golpe contra uma porta não usa necessariamente a mesma lógica de acertar um inimigo móvel. Adjudicação manual.',['quebrar porta','atacar objeto']],
 ['mundo','Cenário','O Nono Mundo','130–135','A Terra de um futuro remoto conserva vestígios de civilizações anteriores. Vida cotidiana relativamente simples convive com tecnologias incompreendidas, ruínas e fenômenos impossíveis.',['ninth world','cenário','nono mundo']],
 ['steadfast','Cenário','Os reinos do Baluarte','136–173','Nove territórios politicamente distintos compartilham a influência religiosa da ordem ligada ao Papado Âmbar. Rivalidades e comércio fornecem pontos de partida para expedições.',['steadfast','baluarte','nove reinos']],
 ['beyond','Cenário','O Além','134, 174–212','Além dos reinos costeiros, comunidades afastadas e ruínas antigas convivem com perigos de viagem. Aldeias podem depender de conhecimentos locais incomuns e de sacerdotes do Éon.',['the beyond','além','aldeia']],
 ['vento-ferro','Cenário','Vento de Ferro','134','Fenômeno de máquinas microscópicas que altera matéria e seres vivos de maneira imprevisível. Não é apenas um vento meteorológico; trate seu aparecimento como ameaça extraordinária.',['iron wind','vento de ferro']],
 ['ordem-verdade','Facções','Ordem da Verdade','222–223','Organização religiosa e intelectual que estuda os vestígios dos mundos anteriores. Sacerdotes do Éon atuam como especialistas e conselheiros em muitas comunidades.',['order of truth','sacerdotes do éon','papado âmbar']],
 ['angulanos','Facções','Cavaleiros Angulanos','224','Ordem militante que defende uma ideia excludente de supremacia humana. Seu extremismo pode gerar conflito com mutantes, viajantes e comunidades.',['angulan knights','cavaleiros']],
 ['sonho','Facções','Sonho Farpado','224–225','Culto organizado em células que promove guerras e rivalidades como instrumento de transformação da sociedade. Atua por influência de longo prazo.',['jagged dream','culto']],
 ['frotas','Facções','Frotas Vermelhas','226','Comunidade marítima de exploradores interessados nas descobertas naturais dos mares. Kaparin reúne registros de viagens e descobertas de seus membros.',['redfleets','frota vermelha']],
 ['sarracenianos','Facções','Sarracenianos','226','Rede de estudiosos e devotos da vida vegetal, com interesse especial nas plantas incomuns do Nono Mundo. Seus membros vão de jardineiros a pesquisadores e viajantes.',['sarracenians','plantas']]
];
reference.push(
 ['risco-cifras','Regras','Risco diário de cifras','279','Se a carga ultrapassar o limite, avalie o risco diariamente com d100 mais 10 por unidade excedente. Cifras pouco voláteis podem receber ajuste do mestre. A mesa calcula o risco e aplica consequências confirmadas. O mestre escolhe os itens envolvidos, os alvos próximos e a identidade do dispositivo consciente.',['sobrecarga de cifras','risco de cifras','perigo de cifras']],
 ['encontrar-cifras','Regras','Encontrar cifras','280','Procure componentes em ruínas e mecanismos com teste de Intelecto, normalmente dificuldade 3 ou 4. A quantidade e o tempo dependem da busca; o mestre pode usar d6 para a quantidade.',['buscar cifras','coletar cifras','encontrar cifras']],
 ['identificar-cifras','Regras','Identificar cifras','280','Identificar o funcionamento é uma tarefa separada de Intelecto, geralmente dificuldade 1 ou 2, favorecida pelo conhecimento da numenera. A identificação precede a decisão de como usar o objeto.',['identificar cifra','identificação de cifras']]);
function referenceRows(){return reference.map(([id,category,title,page,summary,aliases])=>({id:'ref:'+id,category,title,summary,source:'Numenera, livro básico original (2013) · p. '+page,aliases}))}

function catalog(C,R,L,A){const rows=[];const add=(id,category,title,summary,source,aliases=[])=>{if(!title)return;rows.push({id:String(id),category,title:String(title),summary:String(summary||'Descrição detalhada ainda não cadastrada.'),source:String(source||'Registro local da mesa'),aliases})};
 for(const x of L.entries){let summary=x.summary;if(x.id==='focos')summary='O foco dá capacidades próprias em cada grau. O catálogo local registra os focos clássicos; capacidades de execução manual exigem adjudicação.';add('regra:'+x.id,'Regras',x.title,summary,'Numenera, livro básico original (2013) · '+x.location,[x.tags]);}
 for(const x of R.RULES_REGISTRY)add('formula:'+x.id,'Fórmulas',x.title,x.formula,x.source);
 for(const [name,d] of Object.entries(C.descriptors))add('descritor:'+name,'Descritores',name,[d.stat?stat(d.stat)+' '+(d.bonus>0?'+':'')+d.bonus:'',d.trained?.length?'Treinado: '+d.trained.join(', '):'',d.inapt?.length?'Inapto: '+d.inapt.join(', '):'',d.manual||''].filter(Boolean).join(' · '),'Numenera clássico, cap. 5');
 const ability=x=>['Grau '+x.tier,x.costAmount?'Custo: '+x.costAmount+' '+stat(x.costStat):'Sem custo registrado',x.range?'Alcance: '+x.range:'',x.summary||''].filter(Boolean).join(' · ');
 add('tipo-base:glint','Tipos','Glint','Diplomata e especialista social. Reservas 8/9/11, mais 6 pontos; Margem 1 em Intelecto, carga inicial 2, 9 shins e duas perícias sociais. Escolhe dois pronunciamentos no grau 1, mais um a cada novo grau. Carga 3 no grau 3 e 4 no grau 5.','Character Options 2 (2016), pp. 5–14');
 add('tipo-base:seeker','Tipos','Seeker','Explorador. Reservas 9/10/9, mais 6 pontos; Margem 1 em Velocidade, treinado em numenera e defesa de Potência, carga inicial 3, 3 shins. Escolhe dois segredos no grau 1 e mais um a cada novo grau. Defesa de Intelecto treinada no grau 2; carga 4 no grau 3 e 5 no grau 5.','Character Options 2 (2016), pp. 15–23');
 for(const [name,list] of Object.entries(R.TYPES))for(const x of list)add('tipo:'+x.id,'Capacidades de tipo',x.name,name+' · '+ability(x),x.source,[x.enName,name]);
 for(const x of R.FOCI){add('foco:'+x.id,'Focos',x.name,Object.values(x.tiers).map(a=>a.tier+': '+a.name).join(' · '),x.source,[x.enName]);for(const a of Object.values(x.tiers))add('foco-hab:'+a.id,'Capacidades de foco',a.name,x.name+' · '+ability(a),a.source,[x.name,a.enName])}
 for(const x of C.allCatalogGear())add('equip:'+x.id,'Equipamentos',x.nome||x.name,[x.price!=null?'Preço: '+x.price+' shins':'',x.range?'Alcance: '+x.range:'',x.category?'Categoria: '+x.category:'',x.notes||x.efeito||x.description||''].filter(Boolean).join(' · '),x.source||'Catálogo mecânico local');
 for(const [category,list] of [['Cifras',R.CYPHERS],['Artefatos',R.ARTIFACTS],['Esquisitices',R.ODDITIES]])for(const x of list)add(category+':'+x.id,category,x.name,[x.levelDice?'Dado de nível: '+x.levelDice:'',x.efeito||x.summary||'',x.depletionSides?'Esgotamento: '+x.depletionMax+' em d'+x.depletionSides:''].filter(Boolean).join(' · '),x.source);
 for(const x of R.CREATURES)add('criatura:'+x.id,'Bestiário',x.name,['Nível '+x.level,'Vitalidade '+x.hp,'Armadura '+x.armor,'Dano '+x.damage,'Defesa '+stat(x.defense),'Movimento '+x.movement,x.motivation?'Motivação: '+x.motivation:'',x.modifications||''].filter(Boolean).join(' · '),x.source);
 for(const x of A.CATALOG)add('aventura:'+x.id,'Aventuras',x.title,x.hook,x.source);
 return [...rows,...referenceRows(),...(typeof module==='object'?require('./supplemental-bestiary.js'):globalThis.SupplementalBestiary||[])];}
function search(rows,query,category='',limit=100){const q=normalize(query),tokens=q.split(' ').filter(Boolean);return rows.filter(r=>!category||r.category===category).map(r=>{const title=normalize(r.title),aliases=normalize((r.aliases||[]).join(' ')),body=normalize(r.summary);let score=q?(title===q?100:title.includes(q)?35:0)+(aliases.includes(q)?20:0)+tokens.reduce((v,t)=>v+(title.includes(t)?5:aliases.includes(t)?3:body.includes(t)?1:0),0):1;return {r,score}}).filter(x=>x.score>0).sort((a,b)=>b.score-a.score||a.r.title.localeCompare(b.r.title,'pt-BR')).slice(0,limit).map(x=>x.r)}
function exact(rows,query){const q=normalize(query);if(!q)return null;const hits=rows.filter(r=>normalize(r.title)===q||normalize(r.id)===q||(r.aliases||[]).filter(Boolean).some(a=>normalize(a)===q));return hits.length===1?hits[0]:null}

// Consulta direta: nomes e frases completas, sem inferência de conteúdo a partir de semelhança vaga.
const stop=new Set('a o os as de do da dos das em no na nos nas e ou um uma uns umas para por que qual quais quanto quantos como quando onde quem se eu meu minha pode posso me voce voces funciona funciona explicar explica sobre regra regras faz fazer significa efeito efeitos diga quero saber'.split(' '));
const words=x=>normalize(x).split(' ').filter(w=>w&&!stop.has(w));
const phrase=(whole,part)=>!!part&&(' '+whole+' ').includes(' '+part+' ');
function names(r){return [r.title,...(r.aliases||[]),r.id].map(normalize).filter(Boolean)}
function rank(rows,query,category=''){
 const q=normalize(query),qs=words(query);
 return rows.filter(r=>!category||r.category===category).map(r=>{
  if(!q)return {r,score:1,direct:0};
  const ns=names(r),t=ns[0],body=normalize(r.summary),matches=ns.filter(n=>phrase(q,n)),direct=Math.max(0,...matches.map(n=>n===q?1000+n.length:100+n.length));
  if(!qs.length&&!direct)return {r,score:0,direct:0};
  const tokens=[...new Set(qs)];
  const tokenScore=tokens.reduce((a,w)=>a+(phrase(t,w)?12:ns.slice(1).some(n=>phrase(n,w))?7:phrase(body,w)?1:0),0);
  return {r,direct,score:direct+tokenScore};
 }).filter(x=>x.score>0).sort((a,b)=>b.score-a.score||a.r.title.localeCompare(b.r.title,'pt-BR')||a.r.id.localeCompare(b.r.id));
}
function searchLocal(rows,query,category='',limit=100){return rank(rows,query,category).slice(0,Math.max(0,Math.min(1000,limit))).map(x=>x.r)}
function answer(rows,query){
 const hits=rank(rows,query).filter(x=>x.direct>0);
 if(!hits.length)return '';
 const top=Math.max(...hits.map(x=>x.direct)),best=hits.filter(x=>x.direct===top).map(x=>x.r);
 // Duplicate formulas and rules with the same title are complementary, not distinct entities.
 const byTitle=new Map();for(const r of best){const k=normalize(r.title),old=byTitle.get(k);if(!old||old.category==='Fórmulas'&&r.category!=='Fórmulas')byTitle.set(k,r)}
 const unique=[...byTitle.values()];
 if(unique.length!==1)return 'Encontrei mais de um registro local: '+unique.slice(0,8).map(r=>r.title+' ('+r.category+')').join('; ')+'. Especifique o nome ou consulte Manuais.';
 const r=unique[0];return r.title+' — '+r.summary+' Referência: '+r.source+'.';
}
const api={catalog,search:searchLocal,exact,normalize,answer,referenceRows};if(typeof module==='object')module.exports=api;else root.OfflineContent=api;
})(globalThis);
