const {test}=require('node:test');const A=require('node:assert/strict');const C=require('../app/src/main/assets/engine.js'),N=require('../app/src/main/assets/numenera.js');
const start=()=>N.start('Ada'), a=(s,id='a')=>N.action(s,id), t=(x={})=>({stat:'intelecto',dificuldade:4,pericia:1,esforco:1,...x});
const prep=(s,x={})=>C.prepare(s,{...a(s),task:t(x)});
for(let d=0;d<=10;d++)test('alvo dificuldade '+d,()=>A.equal(C.quote(start().heroes[0],t({dificuldade:d,pericia:0,esforco:0})).alvo,3*d));
test('exemplo do roteiro',()=>{let s=start(),p=prep(s);A.equal(p.pending.quote.alvo,6);A.equal(p.pending.quote.custo,2);let r=C.confirm(p,a(s),12);A.equal(r.state.heroes[0].reservas.intelecto.atual,8);A.equal(r.event.success,true);A.equal(s.heroes[0].reservas.intelecto.atual,10)});
test('cancelar sem gasto',()=>{let s=prep(start());A.equal(C.cancel(s,'a').heroes[0].reservas.intelecto.atual,10)});
test('falha paga custo',()=>{let s=prep(start()),r=C.confirm(s,a(s),2);A.equal(r.event.success,false);A.equal(r.event.cost,2)});
test('20 sem custo',()=>{let s=prep(start()),r=C.confirm(s,a(s),20);A.equal(r.event.cost,0);A.equal(r.event.special,'maior')});
test('1 intromissão',()=>{let s=prep(start());A.equal(C.confirm(s,a(s),1).event.special,'intromissao')});
test('19 efeito menor',()=>{let s=prep(start());A.equal(C.confirm(s,a(s),19).event.special,'menor')});
test('automático sem dado',()=>{let s=prep(start(),{dificuldade:1,esforco:0});A.equal(C.confirm(s,a(s),null).event.die,null)});
test('limite de esforço',()=>A.throws(()=>prep(start(),{esforco:2})));
test('limite de recursos',()=>A.throws(()=>prep(start(),{recursos:3})));
test('inabilidade',()=>A.equal(C.quote(start().heroes[0],t({pericia:-1,esforco:0})).alvo,15));
test('margem apenas uma vez',()=>A.equal(C.quote(start().heroes[0],t({custoBase:2})).custo,4));
test('saldo insuficiente',()=>{let s=start();s.heroes[0].reservas.intelecto.atual=1;A.throws(()=>prep(s))});
test('alvo impossível',()=>A.throws(()=>prep(start(),{dificuldade:10,pericia:0,esforco:0})));
test('dado inválido',()=>{let s=prep(start());A.throws(()=>C.confirm(s,a(s),21))});
test('duplo confirmar',()=>{let s=prep(start()),r=C.confirm(s,a(s),12),again=C.confirm(r.state,a(s),4);A.equal(again.reused,true);A.equal(again.state.events.length,1)});
test('salvar pendência e retomar',()=>{let s=C.validate(JSON.parse(JSON.stringify(prep(start()))));A.equal(C.confirm(s,a(s),12).event.success,true)});
test('coletar, repetir, esgotar',()=>{let s=start(),r=C.collect(s,a(s),N.item,'emissor');A.equal(C.collect(r.state,a(s),N.item,'emissor').reused,true);A.throws(()=>C.collect(r.state,a(r.state,'b'),N.item,'emissor'));A.equal(r.state.heroes[0].inventario.length,1)});
test('consumo único',()=>{let s=start();s=C.collect(s,a(s),N.item,'emissor').state;let p=a(s,'b'),r=C.useCypher(s,p,N.item.id);A.equal(r.state.heroes[0].inventario.length,0);A.equal(C.useCypher(r.state,p,N.item.id).reused,true)});
test('mudança de missão mantém ficha',()=>{let s=start();s=C.collect(s,a(s),N.item,'emissor').state;let n=C.newMission(s,'outra','entrada',['heroi']);A.deepEqual(n.heroes,s.heroes);A.throws(()=>C.note(n,a(s,'late'),'atrasada'))});
test('ausência bloqueia ação',()=>{let s=C.newMission(start(),'outra','entrada',[]);A.throws(()=>C.note(s,a(s,'x','heroi'),'x'))});
test('save inválido',()=>{let s=start();s.heroes[0].reservas.intelecto.atual=999;A.throws(()=>C.validate(s))});
test('evento não pode reaproveitar ID em outra missão',()=>{let s=start();s=C.note(s,a(s),'x').state;let n=C.newMission(s,'outra','entrada',['heroi']);A.throws(()=>C.note(n,a(n),'y'))});

test('recuperação antiga e ciclo completo sem ultrapassar reservas',()=>{let s=start();s.heroes[0].reservas.intelecto.atual=0;let expected=[{acoes:1,minutos:0},{acoes:0,minutos:10},{acoes:0,minutos:60},{acoes:0,minutos:600}];for(let i=0;i<4;i++){let q=C.recoveryQuote(s.heroes[0]);A.equal(q.etapa,i+1);A.equal(q.acoes,expected[i].acoes);A.equal(q.minutos,expected[i].minutos);let p=a(s,'rec'+i),v=Math.min(3,q.deficits.intelecto),r=C.recover(s,p,{die:2,distribution:{intelecto:v},actions:q.acoes,elapsedMinutes:q.minutos});A.equal(C.recover(r.state,p,{die:6,distribution:{}}).reused,true);s=C.validate(r.state)}A.equal(s.heroes[0].reservas.intelecto.atual,10);A.equal(C.recoveryQuote(s.heroes[0]).etapa,1)});
test('recuperação rejeita descanso curto, pontos indevidos, dado inválido e pendência',()=>{let s=start();s.heroes[0].reservas.intelecto.atual=4;let p=a(s);A.throws(()=>C.recover(s,p,{die:3,distribution:{intelecto:4}}));A.throws(()=>C.recover(s,p,{die:3,distribution:{intelecto:5},actions:1}));A.throws(()=>C.recover(s,p,{die:7,distribution:{intelecto:6},actions:1}));A.throws(()=>C.recover(prep(s),p,{die:3,distribution:{intelecto:4},actions:1}));A.equal(s.heroes[0].reservas.intelecto.atual,4)});
test('intrusão oferecida: XP distribuído uma vez e recusa custa 1 XP',()=>{let s=start();s.heroes.push({...JSON.parse(JSON.stringify(s.heroes[0])),id:'outro',nome:'Outro'});let p=a(s),r=C.resolveIntrusion(s,p,{accepted:true,recipient:'outro',reason:'Alarme'});A.deepEqual(r.state.heroes.map(h=>h.xp),[1,1]);A.equal(C.resolveIntrusion(r.state,p,{accepted:true,recipient:'outro',reason:'Alarme'}).reused,true);let rr=C.resolveIntrusion(r.state,a(r.state,'b'),{accepted:false,reason:'Risco'});A.deepEqual(rr.state.heroes.map(h=>h.xp),[0,1]);A.throws(()=>C.resolveIntrusion(rr.state,a(rr.state,'c'),{accepted:false,reason:'Risco'}));A.throws(()=>C.resolveIntrusion(s,a(s),{accepted:true,recipient:'heroi',reason:'Risco'}));A.equal(s.heroes[0].xp,0)});

test('decisão de recuperação persistida e validada',()=>{let s=start();s.heroes[0].reservas.intelecto.atual=5;s.world={recoveryDraft:{...a(s,'recovery'),die:4}};let p=C.validate(JSON.parse(JSON.stringify(s)));A.equal(p.world.recoveryDraft.die,4);let r=C.recover(p,a(p,'recovery'),{die:4,distribution:{intelecto:5},actions:1});delete r.state.world.recoveryDraft;A.equal(C.validate(r.state).heroes[0].reservas.intelecto.atual,10)});
test('decisão obsoleta ou dado adulterado no backup é rejeitado',()=>{let s=start();s.world={recoveryDraft:{...a(s),die:7}};A.throws(()=>C.validate(s));s.world.recoveryDraft.die=2;s.world.recoveryDraft.rev++;A.throws(()=>C.validate(s))});
test('duas decisões persistentes simultâneas são rejeitadas',()=>{let s=start();s.world={recoveryDraft:{...a(s),die:2},intrusionDraft:{...a(s,'i'),reason:'Complicação'}};A.throws(()=>C.validate(s));});
test('intrusão persistida não paga até confirmação',()=>{let s=start();let h=C.makeHero({id:'other',nome:'Outro',reservas:s.heroes[0].reservas});s.heroes.push(h);s.present.push(h.id);s.world={intrusionDraft:{...a(s,'i'),reason:'Complicação'}};let p=C.validate(s);A.equal(p.heroes[0].xp,0);let r=C.resolveIntrusion(p,a(p,'i'),{accepted:true,recipient:'other',reason:'Complicação'});delete r.state.world.intrusionDraft;A.equal(C.validate(r.state).heroes[1].xp,1)});

const foe={id:'sent',name:'Sentinela',level:2,maxHp:6,armor:1,damage:3,defense:'velocidade'};
const fight=(s=start(),roll=15)=>C.combatStart(s,a(s,'fight'),{foes:[foe],initiative:Object.fromEntries(s.heroes.map(h=>[h.id,roll]))}).state;
test('iniciativa e ordem permanecem ao reabrir',()=>{let s=fight();A.equal(s.combat.order[0],'heroi');A.equal(C.validate(JSON.parse(JSON.stringify(s))).combat.order[1],'inimigos')});
test('iniciativa baixa inimigo primeiro',()=>A.equal(fight(start(),4).combat.order[0],'inimigos'));
test('ataque e armadura da criatura',()=>{let s=fight(),r=C.combatAttack(s,a(s,'hit'),{foeId:'sent',die:10});A.equal(r.event.damage,3);A.equal(r.state.combat.foes[0].hp,3);A.equal(r.state.combat.order[r.state.combat.index],'inimigos')});
test('arma leve reduz dificuldade',()=>{let s=fight(),r=C.combatAttack(s,a(s,'light'),{foeId:'sent',die:3,weapon:'leve'});A.equal(r.event.success,true);A.equal(r.event.damage,1)});
test('defesa falha aplica dano e avança rodada',()=>{let s=fight(start(),2),r=C.combatDefense(s,a(s,'def'),{foeId:'sent',die:2});A.equal(r.state.heroes[0].reservas.potencia.atual,6);A.equal(r.state.combat.order[r.state.combat.index],'heroi')});
test('não permite atacar fora do turno',()=>{let s=fight(start(),2);A.throws(()=>C.combatAttack(s,a(s,'hit'),{foeId:'sent',die:20}))});
test('armadura e excesso entre reservas',()=>{let h=start().heroes[0];h.armor=2;h.reservas.potencia.atual=2;let r=C.applyDamage(h,{amount:6});A.equal(r.armor,2);A.equal(h.reservas.potencia.atual,0);A.equal(h.reservas.velocidade.atual,7);A.equal(C.damageStage(h),1)});
test('dano de velocidade ignora armadura comum',()=>{let h=start().heroes[0];h.armor=10;C.applyDamage(h,{amount:3,stat:'velocidade'});A.equal(h.reservas.velocidade.atual,6)});
test('enfraquecido paga esforço adicional',()=>{let h=start().heroes[0];h.damageStage=1;A.equal(C.quote(h,t()).custo,3)});
test('debilitado não realiza ataque',()=>{let s=start();s.heroes[0].damageStage=2;A.throws(()=>C.quote(s.heroes[0],t()))});
test('recuperação de zero melhora marcador',()=>{let s=start();s.heroes[0].reservas.potencia.atual=0;s.heroes[0].damageStage=1;let r=C.recover(s,a(s),{die:3,distribution:{potencia:4},actions:1});A.equal(C.damageStage(r.state.heroes[0]),0)});
test('zero por custo também reduz marcador',()=>{let s=start();s.heroes[0].reservas.intelecto.atual=2;let p=prep(s),r=C.confirm(p,a(s),10);A.equal(C.damageStage(r.state.heroes[0]),1)});
test('enfraquecido não recebe efeito maior e só +1 dano',()=>{let s=start();s.heroes[0].damageStage=1;let p=prep(s,{ataque:true}),r=C.confirm(p,a(s),20);A.equal(r.event.special,null);A.equal(r.event.damageBonus,1)});
test('vitória encerra combate e não repete dano',()=>{let s=fight();let r=C.combatAttack(s,a(s,'hit'),{foeId:'sent',die:20,weapon:'pesada'});A.equal(r.state.combat.active,false);A.equal(C.combatAttack(r.state,a(s,'hit'),{foeId:'sent',die:20}).reused,true)});
test('combate impede troca de missão',()=>A.throws(()=>C.newMission(fight(),'outra','entrada',['heroi'])));

test('combate rejeita iniciativa adulterada',()=>{let s=fight();s.combat.initiative.heroi=21;A.throws(()=>C.validate(s))});
test('marcador incompatível com reserva zerada é rejeitado',()=>{let s=start();s.heroes[0].reservas.potencia.atual=0;s.heroes[0].damageStage=0;A.throws(()=>C.validate(s))});
test('derrota encerra encontro imediatamente',()=>{let s=start();s.heroes[0].reservas.potencia.atual=1;s.heroes[0].reservas.velocidade.atual=1;s=fight(s,2);let r=C.combatDefense(s,a(s,'def'),{foeId:'sent',die:2});A.equal(r.state.combat.active,false);A.equal(C.damageStage(r.state.heroes[0]),2)});

const classHero=(tipo='Jack',extra={})=>C.createClassHero({id:'heroi',nome:'Ada',tipo,points:{potencia:2,velocidade:2,intelecto:2},margem:'intelecto',...extra});
test('bases e margens de cada tipo clássico',()=>{for(const [tipo,bases,edges] of [['Glaive',[13,12,9],[1,1,0]],['Nano',[9,11,14],[0,0,1]],['Jack',[12,12,12],[0,0,1]]]){let h=classHero(tipo);A.deepEqual(C.stats.map(k=>h.reservas[k].max),bases);A.deepEqual(C.stats.map(k=>h.reservas[k].margem),edges)}});
test('tipo determina shins e limite de cifras',()=>{A.equal(classHero('Glaive').shins,5);A.equal(classHero('Nano').cypherLimit,3);A.equal(classHero('Jack').shins,8)});
test('perícias iniciais específicas',()=>{A.equal(classHero('Nano').skills.numenera,1);A.equal(classHero('Glaive',{skill:'escalar'}).skills.escalar,1);A.throws(()=>classHero('Glaive',{skill:'geografia'}))});
test('criação recusa distribuição diferente de seis',()=>A.throws(()=>classHero('Jack',{points:{potencia:7}})));
test('progressão quatro compras promove grau e preserva XP',()=>{let h=classHero();h.xp=16;let s=C.campaign({id:'camp',heroes:[h]});for(const [i,p] of [{kind:'reservas',points:{potencia:4}},{kind:'margem',stat:'intelecto'},{kind:'esforco'},{kind:'pericia',skill:'numenera'}].entries())s=C.advanceHero(s,a(s,'adv'+i),p).state;A.equal(s.heroes[0].grau,2);A.equal(s.heroes[0].xp,0);A.equal(s.heroes[0].reservas.potencia.max,16);A.equal(s.heroes[0].esforco,2);A.deepEqual(s.heroes[0].advancements,[])});
test('progressão impede compra duplicada e gasto sem XP',()=>{let h=classHero();h.xp=8;let s=C.campaign({id:'camp',heroes:[h]});s=C.advanceHero(s,a(s,'one'),{kind:'esforco'}).state;A.throws(()=>C.advanceHero(s,a(s,'two'),{kind:'esforco'}));A.equal(s.heroes[0].xp,4)});
test('ficha importada mantém dados com ID independente',()=>{let h=classHero('Nano');let v=C.importHero({format:'braseiro-hero-v1',edition:'numenera-classico-2013',hero:h},'other');A.equal(v.id,'other');A.deepEqual(v.reservas,h.reservas);A.throws(()=>C.importHero({format:'braseiro-hero-v1',edition:'dnd',hero:h},'x'))});
test('ficha importada rejeita retrato remoto e avanço duplicado',()=>{let h=classHero();let raw={format:'braseiro-hero-v1',edition:'numenera-classico-2013',hero:h};h.portrait='https://example.org/x';A.throws(()=>C.importHero(raw,'x'));delete h.portrait;h.advancements=['margem','margem'];A.throws(()=>C.importHero(raw,'x'))});
test('nano tem penalidade de arma pesada',()=>{let h=classHero('Nano');let s=fight(C.campaign({id:'camp',heroes:[h]}));let r=C.combatAttack(s,a(s,'hit'),{foeId:'sent',weapon:'pesada',die:8});A.equal(r.event.success,false);A.equal(r.event.quote.alvo,12)});

const Atlas=require('../app/src/main/assets/atlas-core.js');
const tile=(q,r,extra={})=>({q,r,name:'QA '+q+','+r,terrain:'campo',passable:true,hours:8,pois:[],...extra});
const rawAtlas=()=>({format:'braseiro-atlas-v1',hexMiles:25,id:'qa',name:'Atlas QA (fictício)',start:'0,0',hexes:[tile(0,0),tile(1,0,{hours:20}),tile(0,1,{hours:4}),tile(1,1,{hours:3,pois:[{id:'qa-poi',name:'Ruína QA',kind:'ruína',source:'Fixture de teste'}]})]});
test('atlas usa 25 milhas e prefere rota de menor tempo',()=>{let m=Atlas.load(rawAtlas()),r=Atlas.route(m,'0,0','1,1');A.deepEqual(r.path,['0,0','0,1','1,1']);A.equal(r.miles,50);A.equal(r.hours,7)});
test('atlas rejeita escala incompatível e hex duplicado',()=>{let raw=rawAtlas();A.throws(()=>Atlas.load({...raw,hexMiles:30}));raw.hexes.push(raw.hexes[0]);A.throws(()=>Atlas.load(raw))});
test('atlas rejeita POI sem fonte',()=>{let raw=rawAtlas();delete raw.hexes[3].pois[0].source;A.throws(()=>Atlas.load(raw))});
test('atlas bloqueia salto e terreno intransitável',()=>{let raw=rawAtlas();raw.hexes[1].passable=false;let m=Atlas.load(raw),w=Atlas.enter(raw,'0,0');A.throws(()=>Atlas.travel(m,w,'1,0'));A.throws(()=>Atlas.travel(m,w,'1,1'))});
test('atlas avança relógio, distância e descobertas sem modificar estado anterior',()=>{let raw=rawAtlas(),m=Atlas.load(raw),w=Atlas.enter(raw,'0,0');let a=Atlas.travel(m,w,'0,1'),b=Atlas.travel(m,a,'1,1');A.equal(b.hours,23);A.equal(b.miles,50);A.deepEqual(b.visited,['0,0','0,1','1,1']);A.equal(w.pos,'0,0')});
test('atlas POI só pode ser registrado no hex correto',()=>{let raw=rawAtlas(),m=Atlas.load(raw),w=Atlas.enter(raw,'0,0');A.throws(()=>Atlas.discover(m,w,'qa-poi'));w=Atlas.travel(m,Atlas.travel(m,w,'0,1'),'1,1');w=Atlas.discover(m,w,'qa-poi');A.deepEqual(Atlas.discover(m,w,'qa-poi').discoveredPois,['qa-poi'])});
test('atlas persistido restaura posição, descobertas e rejeita coordenadas adulteradas',()=>{let raw=rawAtlas(),w=Atlas.enter(raw,'0,0');let copy=JSON.parse(JSON.stringify(w));A.equal(Atlas.validateWorld(copy).size,4);A.throws(()=>Atlas.validateWorld({...copy,pos:'90,90'}));A.throws(()=>Atlas.validateWorld({...copy,discoveredPois:['inexistente']}));A.equal(Atlas.validateWorld({pos:'0,0'}),null)});
test('calibração de hex mede 25 milhas centro a centro',()=>{let c={x:0,y:0,pixelsPer25Miles:100},p=Atlas.center(0,1,c);A.ok(Math.abs(Math.hypot(p.x,p.y)-100)<1e-8)});

test('calibração rotacionada reproduz dois centros e mantém distância axial',()=>{const c=Atlas.calibrate({q:0,r:0,x:100,y:100},{q:1,r:0,x:100,y:200},500,500,'QA p. 1');A.equal(c.pixelsPer25Miles,100);A.deepEqual(Atlas.project(1,0,c),{x:100,y:200});let p=Atlas.project(0,1,c);A.ok(Math.abs(Math.hypot(p.x-100,p.y-100)-100)<1e-8);A.equal(Atlas.polygon(0,0,c).length,6)});
test('calibração com origem axial não nula e pontos oblíquos',()=>{let a={q:-2,r:3,x:200,y:300},b={q:1,r:4,x:500,y:350},c=Atlas.calibrate(a,b,800,800,'QA');for(const v of [a,b]){let p=Atlas.project(v.q,v.r,c);A.ok(Math.hypot(p.x-v.x,p.y-v.y)<1e-7)}});
test('calibração rejeita escala degenerada, fonte ausente e pontos fora da imagem',()=>{const a={q:0,r:0,x:50,y:50},b={q:1,r:0,x:150,y:50};A.throws(()=>Atlas.calibrate(a,a,200,200,'QA'));A.throws(()=>Atlas.calibrate(a,b,200,200,''));A.throws(()=>Atlas.calibrate(a,{...b,x:300},200,200,'QA'))});
test('clima é estável após reload, acompanha região, época e horário',()=>{const raw=rawAtlas(),m=Atlas.load(raw),w=Atlas.enter(raw,'0,0');A.deepEqual(Atlas.conditions(m,w),Atlas.conditions(m,JSON.parse(JSON.stringify(w))));A.equal(Atlas.conditions(m,w).period,'tarde');A.equal(Atlas.conditions(m,{...w,hours:23}).period,'noite');A.equal(Atlas.conditions(m,{...w,hours:23}).epoch,3);A.equal(Atlas.conditions(m,{...w,hours:23}).nextChange,24)});
test('POIs privados não aparecem em hex remoto antes da descoberta',()=>{const raw=rawAtlas(),m=Atlas.load(raw),w=Atlas.enter(raw,'0,0'),h=m.get('1,1');A.deepEqual(Atlas.visiblePois(h,w),[]);A.equal(Atlas.visiblePois(h,w,true).length,1);A.equal(Atlas.visiblePois(h,{...w,discoveredPois:['qa-poi']}).length,1);A.equal(Atlas.visiblePois({...h,pois:h.pois.map(p=>({...p,public:true}))},w).length,1)});

const LW=require('../app/src/main/assets/living-world.js');
const lifeMap=()=>Atlas.load(rawAtlas());
const lifeNpc={id:'npc1',name:'Guia QA',role:'Guia',description:'Um viajante fictício.',hex:'0,0'};
const lifeFaction={id:'fac1',name:'Facção QA',goal:'Explorar',influence:0};
const lifeEvent=(id,kind,at,hex='0,0',extra={})=>({id,kind,at,hex,title:'Evento QA',description:'Acontecimento de teste',public:true,...extra});
test('Mundo Vivo inicia vazio e mantém relógio válido',()=>{let m=lifeMap(),x=LW.start(16);A.equal(LW.validate(x,m).clock,16);A.deepEqual(LW.present(x,'0,0'),[]);A.throws(()=>LW.start(-1))});
test('Mundo Vivo cadastra NPC e facção, preservando estado anterior',()=>{let m=lifeMap(),x=LW.start(16),y=LW.addFaction(x,m,lifeFaction),z=LW.addNpc(y,m,{...lifeNpc,faction:'fac1'});A.equal(x.factions.length,0);A.equal(z.npcs.length,1);A.equal(LW.present(z,'1,0').length,0);A.throws(()=>LW.addNpc(z,m,lifeNpc));A.throws(()=>LW.addNpc(y,m,{...lifeNpc,hex:'99,99'}))});
test('Mundo Vivo rejeita eventos no passado, ids duplicados e saltos de NPC',()=>{let m=lifeMap(),x=LW.addNpc(LW.start(16),m,lifeNpc);A.throws(()=>LW.schedule(x,m,lifeEvent('e1','notice',16)));A.throws(()=>LW.schedule(x,m,lifeEvent('e2','move',17,'0,0',{npcId:'npc1',destination:'1,1'})));let y=LW.schedule(x,m,lifeEvent('e1','notice',17));A.throws(()=>LW.schedule(y,m,lifeEvent('e1','notice',18)))});
test('NPCs caminham em ordem temporal e tokens acompanham presença real',()=>{let m=lifeMap(),x=LW.addNpc(LW.start(16),m,lifeNpc);x=LW.schedule(x,m,lifeEvent('e2','move',19,'0,1',{npcId:'npc1',destination:'1,1'}));x=LW.schedule(x,m,lifeEvent('e1','move',17,'0,0',{npcId:'npc1',destination:'0,1'}));let y=LW.advance(x,m,20,'1,1');A.equal(LW.present(y.state,'0,0').length,0);A.equal(LW.present(y.state,'1,1')[0].id,'npc1');A.deepEqual(y.state.history.map(e=>e.id),['e1','e2']);A.equal(y.seen.length,1);A.equal(x.npcs[0].hex,'0,0')});
test('movimento de NPC desatualizado não teletransporta',()=>{let m=lifeMap(),x=LW.addNpc(LW.start(16),m,lifeNpc);x=LW.schedule(x,m,lifeEvent('e1','move',17,'0,1',{npcId:'npc1',destination:'1,1'}));let y=LW.advance(x,m,20,'1,1');A.equal(y.state.npcs[0].hex,'0,0');A.ok(y.state.history[0].outcome.includes('cancelado'))});
test('mudança de influência é limitada e ocorre sem presença do grupo',()=>{let m=lifeMap(),x=LW.addFaction(LW.start(16),m,{...lifeFaction,influence:9});x=LW.schedule(x,m,lifeEvent('e1','faction',17,'1,1',{factionId:'fac1',delta:3}));let y=LW.advance(x,m,18,'0,0');A.equal(y.state.factions[0].influence,10);A.equal(y.seen.length,0);A.equal(y.state.agenda.length,0)});
test('eventos não são repetidos depois de recarregar o backup',()=>{let m=lifeMap(),x=LW.schedule(LW.start(16),m,lifeEvent('e1','notice',17));let y=LW.advance(x,m,18,'0,0');A.equal(y.seen.length,1);let z=LW.advance(JSON.parse(JSON.stringify(y.state)),m,18,'0,0');A.equal(z.seen.length,0);A.equal(z.state.history.length,1);A.throws(()=>LW.advance(z.state,m,17,'0,0'))});
test('contexto do Mestre não inclui NPC remoto, agenda futura nem evento privado',()=>{let m=lifeMap(),x=LW.addNpc(LW.start(16),m,lifeNpc);x=LW.schedule(x,m,lifeEvent('secret','notice',17,'0,0',{public:false}));x=LW.schedule(x,m,lifeEvent('remote','notice',17,'1,1'));x=LW.schedule(x,m,lifeEvent('future','notice',25));let y=LW.advance(x,m,18,'0,0');A.equal(y.seen.length,0);A.deepEqual(LW.context(y.state,'0,0').events,[]);A.deepEqual(LW.context(y.state,'1,0').npcs,[]);A.equal(LW.context(y.state,'0,0').npcs.length,1)});
test('encontro local interrompe avanço e desfecho é persistido',()=>{let m=lifeMap(),x=LW.schedule(LW.start(16),m,lifeEvent('e1','encounter',17));x=LW.schedule(x,m,lifeEvent('e2','encounter',19,'1,1'));A.equal(LW.firstEncounter(x,'0,0',20).id,'e1');let y=LW.advance(x,m,17,'0,0');A.deepEqual(y.state.pending,['e1']);A.equal(LW.context(y.state,'0,0').encounters.length,1);A.throws(()=>LW.resolve(y.state,m,'e1',''));let z=LW.resolve(y.state,m,'e1','Grupo negociou passagem.');A.equal(z.pending.length,0);A.equal(z.history[0].outcome,'Grupo negociou passagem.');A.throws(()=>LW.resolve(z,m,'e1','duplicado'));A.equal(LW.advance(z,m,20,'0,0').state.pending.length,0)});
test('cancelamento e adulteração do estado são validados',()=>{let m=lifeMap(),x=LW.schedule(LW.start(16),m,lifeEvent('e1','notice',17));A.equal(LW.cancel(x,m,'e1').agenda.length,0);A.throws(()=>LW.cancel(x,m,'missing'));A.throws(()=>LW.validate({...x,pending:['ghost']},m));A.throws(()=>LW.validate({...x,clock:18},m))});

const gearStart=(type='Jack',extra={})=>{let s=start();s.heroes[0]=classHero(type,extra);return s};
const buyArmor=(s,gearId,purchase=true)=>C.acquireGear(s,a(s,'gear'),{gearId,purchase}).state;
test('armadura leve compra com shins, reduz Velocidade e protege',()=>{let s=gearStart(),x=buyArmor(s,'gibao-couro');A.equal(x.heroes[0].shins,5);let y=C.equipArmor(x,a(x,'equip'),'gibao-couro').state,h=y.heroes[0];A.equal(h.reservas.velocidade.max,10);A.equal(h.reservas.velocidade.atual,10);A.deepEqual(C.armorProfile(h),{total:1,hour:1,speed:2,item:'Gibão de couro'});let z=C.applyDamage(h,{amount:3});A.equal(z.armor,1);A.equal(z.distribution.potencia,2);A.equal(s.heroes[0].shins,8)});
test('armadura não adquirida e compra sem saldo são bloqueadas',()=>{let s=gearStart();A.throws(()=>buyArmor(s,'placas'));A.throws(()=>C.equipArmor(s,a(s,'equip'),'gibao-couro'))});
test('armadura média Glaive tem redução de Velocidade 1 e custo horário zero',()=>{let s=buyArmor(gearStart('Glaive'),'brigandina',false),x=C.equipArmor(s,a(s,'eq'),'brigandina').state;A.equal(C.armorProfile(x.heroes[0]).hour,0);A.equal(C.armorProfile(x.heroes[0]).speed,1)});
test('armadura pesada com prática Jack reduz custo e penalidade em 2',()=>{let s=buyArmor(gearStart('Jack',{abilities:['Prática em Armadura']}),'placas',false),x=C.equipArmor(s,a(s,'eq'),'placas').state;A.equal(C.armorProfile(x.heroes[0]).hour,1);A.equal(C.armorProfile(x.heroes[0]).speed,3)});
test('armadura especial leve protege dois com custo leve e acumula bônus não físico',()=>{let s=buyArmor(gearStart(),'micromalha',false);s.heroes[0].armor=1;let x=C.equipArmor(s,a(s,'eq'),'micromalha').state;A.equal(C.armorProfile(x.heroes[0]).total,3);A.equal(C.armorProfile(x.heroes[0]).speed,2)});
test('retirar armadura restaura máximo sem curar dano independente',()=>{let s=buyArmor(gearStart(),'gibao-couro'),x=C.equipArmor(s,a(s,'eq'),'gibao-couro').state;C.applyDamage(x.heroes[0],{amount:3,stat:'velocidade'});let y=C.equipArmor(x,a(x,'remove'),null).state;A.equal(y.heroes[0].reservas.velocidade.max,12);A.equal(y.heroes[0].reservas.velocidade.atual,9);A.equal(C.armorProfile(y.heroes[0]).total,0)});
test('desgaste de armadura por horas completas acumula frações',()=>{let s=buyArmor(gearStart(),'gibao-couro'),h=C.equipArmor(s,a(s,'eq'),'gibao-couro').state.heroes[0];A.equal(C.armorElapsed(h,.5).cost,0);A.equal(C.armorElapsed(h,1.5).cost,2);A.equal(h.reservas.potencia.atual,10);A.equal(C.armorElapsed(h,20).unpaid,10);A.equal(h.reservas.potencia.atual,0)});
test('save equipado valida armadura e rejeita redução adulterada',()=>{let s=buyArmor(gearStart(),'gibao-couro'),x=C.equipArmor(s,a(s,'eq'),'gibao-couro').state;A.equal(C.validate(JSON.parse(JSON.stringify(x))).heroes[0].equippedArmor,'gibao-couro');x.heroes[0].armorSpeedLoss=0;A.throws(()=>C.validate(x))});
test('inaptidão em ficha é válida e perícia flexível não especializa',()=>{let s=gearStart();s.heroes[0].skills.furtividade=-1;A.equal(C.validate(s).heroes[0].skills.furtividade,-1);let x=C.flexSkill(s,a(s,'flex'),'furtividade',16).state;A.equal(C.skillRank(x.heroes[0],'furtividade',16),0);A.equal(C.skillRank(x.heroes[0],'furtividade',28),-1);A.throws(()=>C.flexSkill(x,a(x,'flex2'),'escalar',17))});
const tacticalStart=(position=15)=>{let s=start();return C.combatStart(s,a(s,'tactical'),{foes:[{...foe,position,range:'imediata'}],initiative:{heroi:20},tactical:true}).state};
test('combate tático bloqueia ataque fora de alcance e permite arma curta',()=>{let s=tacticalStart(15);A.throws(()=>C.combatAttack(s,a(s,'attack'),{foeId:foe.id,die:15,range:'imediata'}));A.equal(C.combatAttack(s,a(s,'attack'),{foeId:foe.id,die:15,range:'curta'}).event.success,true)});
test('passo imediato não consome turno mas não pode ser repetido',()=>{let s=tacticalStart(),x=C.combatMove(s,a(s,'step'),{meters:3}).state;A.equal(x.combat.index,s.combat.index);A.equal(x.combat.positions.heroi,3);A.throws(()=>C.combatMove(x,a(x,'step2'),{meters:3}))});
test('movimento curto consome ação, longo exige teste de dificuldade 4',()=>{let s=tacticalStart(),x=C.combatMove(s,a(s,'move'),{meters:15}).state;A.equal(x.combat.order[x.combat.index],'inimigos');A.equal(x.combat.positions.heroi,15);A.equal(C.combatMove(s,a(s,'long'),{meters:30,die:11}).event.meters,0);A.equal(C.combatMove(s,a(s,'long'),{meters:30,die:12}).event.meters,30)});
test('adversário usa ação de deslocamento em vez de atacar fora de alcance',()=>{let s=tacticalStart(),x=C.combatPass(s,a(s,'pass')).state;A.throws(()=>C.combatDefense(x,a(x,'def'),{foeId:foe.id,die:10}));let y=C.combatEnemyMove(x,a(x,'mov'),{foeId:foe.id,meters:-12}).state;A.equal(C.combatDistance(y.combat,'heroi',foe.id),3);A.equal(y.combat.order[y.combat.index],'heroi')});
test('resultado 19 pode trocar dano extra por efeito especial',()=>{let s=tacticalStart(0),x=C.combatAttack(s,a(s,'attack'),{foeId:foe.id,die:19,weapon:'leve',specialEffect:true});A.equal(x.event.effectChosen,true);A.equal(x.event.damage,Math.max(0,2-foe.armor));A.equal(x.event.special,'menor')});

const RL=require('../app/src/main/assets/rules-library.js');
test('catálogo inclui 31 armas e cinco conjuntos de munição',()=>{A.equal(C.weaponCatalog.length,31);A.equal(C.ammoCatalog.length,5);A.equal(C.weaponCatalog.find(w=>w.id==='arco').range,'longa')});
const addGear=(s,gearId,id='newgear')=>C.acquireGear(s,a(s,id),{gearId,purchase:false}).state;
const equipW=(s,gearId)=>C.equipWeapon(s,a(s,'eqweapon'),gearId).state;
test('arma equipada exige propriedade e valida backup',()=>{let s=gearStart();A.throws(()=>equipW(s,'arco'));let x=equipW(addGear(s,'arco'),'arco');A.equal(C.validate(x).heroes[0].equippedWeapon,'arco');x.heroes[0].equippedWeapon='fantasma';A.throws(()=>C.validate(x))});
test('arco usa munição em falha e classe automática',()=>{let s=equipW(addGear(addGear(gearStart(),'arco','g1'),'flechas','g2'),'arco');let x=C.combatStart(s,a(s,'fight'),{foes:[{...foe,position:20}],initiative:{heroi:20},tactical:true}).state;let y=C.combatAttack(x,a(x,'atk'),{foeId:foe.id,die:2,useEquipped:true});A.equal(y.event.success,false);A.equal(y.state.heroes[0].inventario.find(i=>i.id==='flechas').quantidade,11);A.equal(y.event.weaponId,'arco')});
test('ataque fora do alcance não consome munição no estado original',()=>{let s=equipW(addGear(addGear(gearStart(),'arco','g1'),'flechas','g2'),'arco');let x=C.combatStart(s,a(s,'fight'),{foes:[{...foe,position:40}],initiative:{heroi:20},tactical:true}).state;A.throws(()=>C.combatAttack(x,a(x,'atk'),{foeId:foe.id,die:15,useEquipped:true}));A.equal(x.heroes[0].inventario.find(i=>i.id==='flechas').quantidade,12)});
test('arma sem munição impede ataque',()=>{let s=equipW(addGear(gearStart(),'arco'),'arco'),x=fight(s,20);A.throws(()=>C.combatAttack(x,a(x,'atk'),{foeId:foe.id,die:15,useEquipped:true}))});
test('buzzer recarrega cinco discos e consome carga por disparo',()=>{let s=equipW(addGear(addGear(gearStart(),'buzzer','g1'),'discos','g2'),'buzzer'),x=fight(s,20);A.throws(()=>C.combatAttack(x,a(x,'atk'),{foeId:foe.id,die:15,useEquipped:true}));let y=C.reloadWeapon(x,a(x,'reload'));A.equal(y.event.loaded,5);A.equal(y.state.combat.order[y.state.combat.index],'inimigos');let z=C.combatDefense(y.state,a(y.state,'def'),{foeId:foe.id,die:20}).state;let v=C.combatAttack(z,a(z,'atk2'),{foeId:foe.id,die:15,useEquipped:true});A.equal(v.state.heroes[0].loadedAmmo.buzzer,4)});
test('azagaia arremessada sai da mochila e desequipa',()=>{let s=equipW(addGear(gearStart(),'azagaia'),'azagaia'),x=fight(s,20),y=C.combatAttack(x,a(x,'atk'),{foeId:foe.id,die:15,useEquipped:true});A.equal(y.state.heroes[0].equippedWeapon,null);A.ok(!y.state.heroes[0].inventario.some(i=>i.id==='azagaia'))});
test('descritores oficiais são doze e seleção explícita não altera ficha manual',()=>{A.equal(Object.keys(C.descriptors).length,12);A.equal(classHero('Jack',{descritor:'Forte'}).reservas.potencia.max,12);let h=classHero('Jack',{officialDescriptor:'Forte'});A.equal(h.reservas.potencia.max,16);A.equal(h.skills.saltar,1);A.equal(h.descriptorApplied,'Forte')});
test('descritor Veloz soma velocidade, iniciativa e inaptidão',()=>{let h=classHero('Jack',{officialDescriptor:'Veloz'});A.equal(h.reservas.velocidade.max,16);A.equal(h.skills.equilíbrio,-1);A.equal(h.skills.iniciativa,1);let s=start();s.heroes[0]=h;let x=fight(s,5);A.equal(x.combat.order[0],'heroi')});
test('descritor Resistente acrescenta armadura e recuperação',()=>{let s=gearStart('Jack',{officialDescriptor:'Resistente'});A.equal(C.armorProfile(s.heroes[0]).total,1);s.heroes[0].reservas.potencia.atual=5;let r=C.recover(s,a(s,'recover'),{die:3,distribution:{potencia:5},actions:1});A.equal(r.event.available,5)});
test('Erudito exige três conhecimentos distintos e especializa treinamento duplicado',()=>{A.throws(()=>classHero('Nano',{officialDescriptor:'Erudito',knowledge:['numenera']}));let h=classHero('Nano',{officialDescriptor:'Erudito',knowledge:['numenera','história','geografia']});A.equal(h.skills.numenera,2);A.equal(h.skills.encantar,-1)});
test('Encantador acrescenta shins e inaptidão mental',()=>{let h=classHero('Jack',{officialDescriptor:'Encantador'});A.equal(h.shins,18);A.equal(h.skills['defesa mental'],-1)});
test('biblioteca recupera regras por consulta com acentos e devolve fonte',()=>{A.equal(RL.entries.length,20);A.equal(RL.search('Como funciona a armadura?')[0].id,'armadura');A.ok(RL.answer('Esforço').includes('3 pontos'));A.ok(RL.answer('Esforço').includes('Livro Básico'));A.deepEqual(RL.search('xyzabc'),[])});

const fs=require('fs'),path=require('path');
const RC=require('../app/src/main/assets/rules-catalog.js');
test('isolamento arquitetural: motor e catálogo não dependem de RAG, rede ou DOM',()=>{
 const eng=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/engine.js'),'utf8');
 const cat=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/rules-catalog.js'),'utf8');
 for(const src of [eng,cat]){
  A.ok(!/rules-library|RulesLibrary|fetch\(|XMLHttpRequest|document\.|window\.|generativelanguage/i.test(src));
 }
});
test('catálogo clássico possui 29 focos, 38 criaturas com exceções de vitalidade e regras tipadas',()=>{
 A.equal(RC.FOCI.length,29);
 A.equal(RC.CREATURES.length,38);
 const enxame=RC.CREATURES.find(c=>c.id==='enxame-amarelo');
 A.equal(enxame.level,5);A.equal(enxame.hp,18);
 A.ok(RC.resolveRule('esforco').formula.includes('custoBruto'));
 A.ok(C.resolveRule('repeticao_xp').source.includes('110'));
});
test('foco oficial concede habilidade grau 1 e promove para grau 2 desbloqueando nova capacidade',()=>{
 let h=classHero('Nano',{foco:'doma-o-relampago'});
 A.equal(h.officialFocus,'doma-o-relampago');
 A.equal(h.focusAbilities.length,1);
 h.xp=16;
 let s=C.campaign({id:'foco',heroes:[h]});
 for(const k of ['reservas','margem','esforco','bonus-recuperacao']){
  s=C.advanceHero(s,a(s,'adv-'+k),{kind:k,points:{potencia:2,velocidade:1,intelecto:1},stat:'intelecto'}).state;
 }
 A.equal(s.heroes[0].grau,2);
 A.equal(s.heroes[0].focusAbilities.length,2);
 A.equal(s.heroes[0].recoveryBonus,2);
});
test('useAbility gasta reserva com Margem e aplica dano em combate',()=>{
 let h=classHero('Nano',{foco:'porta-um-halo-de-fogo',abilities:['nano-massacre']});
 let s=C.campaign({id:'hab',heroes:[h]});
 s=C.combatStart(s,a(s,'fight'),{foes:[foe],initiative:{heroi:20},tactical:true}).state;
 const r=C.useAbility(s,a(s,'cast'),{abilityId:'nano-massacre',targetId:foe.id,die:15});
 A.equal(r.event.cost,0); // 1 Intelecto - Margem 1 = 0
 A.equal(r.event.applied.damage,3); // força sofre Armadura 1
 A.equal(r.state.combat.foes[0].hp,3);
 A.equal(r.state.combat.order[r.state.combat.index],'inimigos');
});
test('escudo equipado reduz dificuldade de defesa de Velocidade e aparece na proveniência',()=>{
 let s=gearStart('Jack');
 s=C.acquireGear(s,a(s,'buysh'),{gearId:'escudo',purchase:true}).state;
 s=C.equipShield(s,a(s,'eqsh'),'escudo').state;
 const q=C.quoteWithProvenance(s.heroes[0],{stat:'velocidade',dificuldade:3,taskCategory:'defesa velocidade'});
 A.equal(q.dificuldade,2);
 A.ok(q.provenance.some(p=>p.source==='escudo'));
 s=C.combatStart(s,a(s,'fight'),{foes:[{...foe,level:3}],initiative:{heroi:1}}).state;
 const d=C.combatDefense(s,a(s,'def'),{foeId:foe.id,die:6});
 A.equal(d.event.shieldAsset,1);
 A.equal(d.event.success,true); // Dif 3 - 1 (escudo) = 2 -> alvo 6
});
test('artefato testa esgotamento, sobrecarga de cifras, transferência entre heróis e repetição por XP',()=>{
 let h1=classHero('Jack'),h2=C.makeHero({id:'comp',nome:'Comp',reservas:{potencia:{max:10,atual:10,margem:0},velocidade:{max:10,atual:10,margem:0},intelecto:{max:10,atual:10,margem:0}}});
 h1.xp=2;
 let s=C.campaign({id:'tech',heroes:[h1,h2]});
 s=C.acquireGear(s,a(s,'g1'),{gearId:'art-amuleto-cura',purchase:false}).state;
 s=C.acquireGear(s,a(s,'g2'),{gearId:'cifra-detonador',purchase:false}).state;
 s=C.acquireGear(s,a(s,'g3'),{gearId:'cifra-campo-forca',purchase:false}).state;
 s=C.acquireGear(s,a(s,'g4'),{gearId:'cifra-teleporte',purchase:false}).state;
 A.equal(C.cypherOverloadCheck(s.heroes[0]).overloaded,true);
 const artOk=C.useArtifact(s,a(s,'a1'),'art-amuleto-cura',5);
 A.equal(artOk.event.depleted,false);
 const artDep=C.useArtifact(artOk.state,a(artOk.state,'a2'),'art-amuleto-cura',1);
 A.equal(artDep.event.depleted,true);
 const tr=C.transferItem(artDep.state,a(artDep.state,'tr'),{toHeroId:'comp',itemId:'cifra-teleporte',quantity:1});
 A.equal(tr.state.heroes[1].inventario.some(i=>i.id==='cifra-teleporte'),true);
 A.throws(()=>C.rerollWithXp(tr.state,a(tr.state,'rr'),18),/antes de confirmar/);
 A.equal(tr.state.heroes[0].xp,2);
});
test('combate tático 2D calcula distância euclidiana, aplica efeitos especiais e negociação',()=>{
 let s=start();
 s=C.combatStart(s,a(s,'fight'),{foes:[{...foe,x:3,y:4}],initiative:{heroi:20},tactical2d:true}).state;
 A.equal(C.combatDistance(s.combat,'heroi',foe.id),5);
 s=C.combatMove(s,a(s,'mv'),{dx:3,dy:0}).state; // distância 3m (passo imediato gratuito)
 A.equal(C.combatDistance(s.combat,'heroi',foe.id),4);
 A.throws(()=>C.combatSpecialEffect(s,a(s,'eff'),{foeId:foe.id,effectKind:'atordoar'}),/Nenhum efeito/);
 s=C.combatAttack(s,a(s,'atk'),{foeId:foe.id,weapon:'leve',range:'curta',die:19,specialEffect:true}).state;
 s=C.combatSpecialEffect(s,a(s,'eff'),{foeId:foe.id,effectKind:'atordoar'}).state;
 A.equal(s.combat.foes[0].effects.dazed,1);
 s=C.combatEnemyMove(s,a(s,'enemy'),{foeId:foe.id,dx:0,dy:-1}).state;
 const neg=C.combatNegotiate(s,a(s,'neg'),{die:15,mode:'negociar'});
 A.equal(neg.event.success,true);
 A.equal(neg.state.combat.active,false);
});
test('serviço de regras offline: validateAction, quoteAction e commitAction sem RAG',()=>{
 let s=start();
 const act={...a(s,'q1'),description:'Escalar muro',task:{stat:'potencia',dificuldade:3,esforco:1,taskCategory:'escalar'}};
 A.equal(C.validateAction(s,act).valid,true);
 const q=C.quoteAction(s,act);
 A.equal(q.dificuldade,2);
 const c=C.commitAction(s,act,10);
 A.equal(c.event.success,true);
});

const MK=require('../app/src/main/assets/master-kernel.js');
test('NarrativeGuardService sanitiza metalinguagem e rejeita voz de IA ou sequestro de emoção',()=>{
 const dirty='Local atual: Ponte\nA cena responde ao gesto. Você chega à margem.\nO que você faz?';
 const clean=MK.NarrativeGuardService.sanitize(dirty);
 A.ok(!clean.includes('Local atual:'));
 A.ok(!clean.includes('A cena responde'));
 A.ok(!clean.includes('O que você faz?'));
 A.equal(MK.NarrativeGuardService.validate('Você sente medo profundo.').valid,false);
 A.equal(MK.NarrativeGuardService.validate('Como uma IA, não posso ajudar.').valid,false);
 A.equal(MK.NarrativeGuardService.validate('Iria aperta o cabo da adaga sob a chuva fina.').valid,true);
});
test('IntentClassifier separa consulta de regra de ação em cena',()=>{
 A.equal(MK.classifyIntent('Como funciona o Esforço?').channel,'CONSULTA_REGRA');
 A.equal(MK.classifyIntent('Como funciona o Esforço?').requiresTurn,false);
 A.equal(MK.classifyIntent('Examino o emissor metálico').requiresTurn,true);
});
test('corpus de aceite 100%: todas as sugestões geradas em cada estado são válidas e executáveis',()=>{
 const s0=start();
 const w0={pos:'0,0',side:'oeste',story:{discovered:false,rescued:false,closed:false}};
 const wDisc={pos:'0,0',side:'oeste',story:{discovered:true,rescued:false,closed:false}};
 const sRes=JSON.parse(JSON.stringify(s0));sRes.resources.emissor=1;
 const sPend=C.prepare(s0,{...a(s0,'p1'),description:'Examinar',task:{stat:'intelecto',dificuldade:3,esforco:0}});
 const wRec={...w0,recoveryDraft:{actor:'heroi',die:4,id:'rec1',mission:s0.mission,scene:s0.scene,rev:s0.rev}};
 const wInt={...w0,intrusionDraft:{actor:'heroi',reason:'Cabo solto',id:'int1',mission:s0.mission,scene:s0.scene,rev:s0.rev}};
 const sComb=C.combatStart(s0,a(s0,'c1'),{foes:[foe],initiative:{heroi:20}}).state;
 const fixtures=[
  {s:s0,w:w0,label:'abertura'},
  {s:sRes,w:wDisc,label:'coleta_disponivel'},
  {s:sPend,w:w0,label:'teste_pendente'},
  {s:s0,w:wRec,label:'recuperacao_pendente'},
  {s:s0,w:wInt,label:'intrusao_pendente'},
  {s:sComb,w:w0,label:'combate_ativo'}
 ];
 let total=0,passed=0;
 for(const fx of fixtures){
  const cmds=MK.suggestActions(fx.s,fx.w,'heroi');
  A.ok(cmds.length>=1,'Sem sugestões em '+fx.label);
  for(const cmd of cmds){
   total++;
   const v=MK.validateSuggestion(fx.s,fx.w,cmd);
   A.equal(v.valid,true,`Sugestão inválida em ${fx.label}: ${cmd.actionId} (${v.reason})`);
   A.notEqual(cmd.targetId,'heroi');
   passed++;
  }
 }
 A.equal(passed,total);
 // Garante que sugestão com revisão antiga ou PNJ ausente é rejeitada
 const staleCmd={...MK.suggestActions(s0,w0,'heroi')[0],expectedRevision:999};
 A.equal(MK.validateSuggestion(s0,w0,staleCmd).valid,false);
 const ghostNpc={...MK.suggestActions(s0,w0,'heroi')[0],intent:'dialogo',targetId:'npc-fantasma'};
 A.equal(MK.validateSuggestion(s0,w0,ghostNpc).valid,false);
});
test('PartyDirector respeita os três modos de controle dos companheiros',()=>{
 let h1=classHero('Jack'),h2=C.makeHero({id:'c1',nome:'Kael',controle:'curadoria',reservas:{potencia:{max:10,atual:10,margem:0},velocidade:{max:10,atual:10,margem:0},intelecto:{max:10,atual:10,margem:0}}});
 let s=C.campaign({id:'party',heroes:[h1,h2]});
 const evals=MK.PartyDirector.evaluateCompanions(s,{pos:'0,0',story:{}},h1.id);
 A.equal(evals.length,1);
 A.equal(evals[0].canPropose,true);
 A.equal(evals[0].canActAutonomously,false);
});

const AC=require('../app/src/main/assets/atlas-core.js');
test('calibrateAndVerify calcula resíduo em ponto independente e Fog of War oculta hex distante',()=>{
 const res=AC.calibrateAndVerify({q:0,r:0,x:100,y:100},{q:1,r:0,x:200,y:100},{q:2,r:0,x:300,y:100},1000,1000,'Maps of the Ninth World 1, p. 5');
 A.equal(res.cal.pixelsPer25Miles,100);
 A.equal(res.residualPx,0);
 A.equal(res.residualMiles,0);
 A.ok(AC.NINTH_WORLD_GAZETTEER.some(g=>g.name==='O Monólito Âmbar'));
 const map=AC.load({format:'braseiro-atlas-v1',id:'t',name:'T',hexMiles:25,hexes:[
  {q:0,r:0,name:'A',terrain:'planície',passable:true,hours:4,pois:[]},
  {q:1,r:0,name:'B',terrain:'planície',passable:true,hours:4,pois:[]},
  {q:3,r:0,name:'C',terrain:'planície',passable:true,hours:4,pois:[]}
 ]});
 const w={atlasData:{id:'t'},pos:'0,0',visited:['0,0'],fogOfWar:true};
 A.equal(AC.fogVisible(map,w,'0,0'),true);
 A.equal(AC.fogVisible(map,w,'1,0'),true);
 A.equal(AC.fogVisible(map,w,'3,0'),false);
});
test('Mundo Vivo: facções canônicas, calendário, encontros determinísticos, comércio, coleta e oficina',()=>{
 A.equal(LW.CANONICAL_FACTIONS.length,6);
 A.ok(LW.formatNinthWorldDate(30).includes('Dia 2'));
 const enc1=LW.generateBiomeEncounter('ruína','seed-1',24);
 const enc2=LW.generateBiomeEncounter('ruína','seed-1',24);
 A.deepEqual(enc1,enc2);
 A.equal(enc1.official,false);
 let h=classHero('Jack'); // 8 shins
 let merchant={id:'m1',shins:20,stock:[{id:'corda',nome:'Corda (15 m)',tipo:'equipamento',price:2,quantity:2}]};
 const buy=LW.tradeBuy(h,merchant,'corda',2);
 A.equal(buy.hero.shins,4);
 A.equal(buy.merchant.stock.length,0);
 A.throws(()=>LW.tradeBuy(buy.hero,buy.merchant,'corda',1));
 const sell=LW.tradeSell(buy.hero,buy.merchant,'corda',1,1);
 A.equal(sell.hero.shins,5);
 let node={itemId:'comp-sintetico',itemName:'Placa sintética',remaining:1};
 const f1=LW.forageResource(node,sell.hero,true);
 A.equal(f1.depleted,true);
 A.throws(()=>LW.forageResource(f1.node,f1.hero,true));
 const craft=LW.craftOrRepair(f1.hero,{mode:'fabricar',componentId:'comp-sintetico',componentCost:1,outputItem:{id:'tochas',nome:'Tochas (2)',tipo:'equipamento',quantidade:1},success:true});
 A.ok(craft.hero.inventario.some(i=>i.id==='tochas'));
});

const MS=require('../app/src/main/assets/media-store.js');
const ADV=require('../app/src/main/assets/adventures.js');
test('MediaStore constrói prompts sem segredos e exige chave para geração remota',async()=>{
 const sp=MS.buildScenePrompt({place:'Druissi',weather:'névoa',time:'tarde',entities:'Kael',revealedSummary:'Vapor sobe dos canais.'});
 A.ok(sp.includes('Druissi')&&!sp.includes('segredo'));
 const pp=MS.buildPortraitPrompt({name:'Kael',tipo:'Nano',descritor:'Erudito',foco:'Doma o Relâmpago'});
 A.ok(pp.includes('Kael')&&pp.includes('Nano'));
 await A.rejects(()=>MS.generateImageWithGemini({apiKey:'',prompt:sp}));
});
test('Adventures inclui Nave Semeadora (Cap. 26) com dois percursos e sandbox do Baluarte',()=>{
 A.equal(ADV.CATALOG.length,9); A.equal(new Set(ADV.CATALOG.map(a=>a.id)).size,9);
 const nav=ADV.getAdventure('nave-semeadora');
 A.ok(nav.source.includes('Cap. 26'));
 A.equal(nav.paths.length,2);
 A.ok(nav.scenes['semeadora-sementes']);
 A.equal(ADV.getAdventure('sandbox-baluarte').kind,'sandbox');
});
test('MasterKernel sugere ações de Nave Semeadora e Sandbox Baluarte',()=>{
 const h=classHero('Jack');
 const navState={id:'c1',rev:1,mission:'nave-semeadora',scene:'druissi-praca',heroes:[h],present:[h.id]};
 const s1=MK.suggestActions(navState,{story:{}},h.id).map(x=>x.actionId);
 A.ok(s1.includes('nav-talk-geirn')&&s1.includes('nav-enter-mezanino'));
 const s2=MK.suggestActions({...navState,scene:'semeadora-sementes'},{story:{}},h.id).map(x=>x.actionId);
 A.ok(s2.includes('nav-destroy-seeds')&&s2.includes('nav-extract-sample'));
 const h2=classHero('Nano');
 const sbState={id:'c2',rev:1,mission:'sandbox-baluarte',scene:'qi-portao',heroes:[h2],present:[h2.id]};
 const s3=MK.suggestActions(sbState,{story:{}},h2.id).map(x=>x.actionId);
 A.ok(s3.includes('survey'));
});






// Independent audit: reject the abuses that the original acceptance tests permitted.
const abilityFight=(extra={},f={},opts={})=>{let h=classHero('Nano',{abilities:['nano-massacre'],...extra});let s=C.campaign({id:'ability-audit',heroes:[h]});return C.combatStart(s,a(s,'start'),{foes:[{...foe,position:5,...f}],initiative:{heroi:20},tactical:true,...opts}).state};
const cast=(s,extra={})=>C.useAbility(s,a(s,'cast'),{abilityId:'nano-massacre',targetId:foe.id,die:15,...extra});
test('audit: capability not acquired is unavailable even if type and tier match',()=>{const s=abilityFight({abilities:[]});A.throws(()=>cast(s),/não adquirida/);A.equal(C.ownedAbilities(s.heroes[0]).length,0)});
test('audit: rejects wrong type and high-tier choice at creation',()=>{A.throws(()=>classHero('Jack',{abilities:['nano-massacre']}),/outro tipo/);A.throws(()=>classHero('Nano',{abilities:['nano-estase']}),/grau 1/)});
test('audit: no casting twice or during enemy turn',()=>{const s=abilityFight(),r=cast(s);A.throws(()=>C.useAbility(r.state,a(r.state,'cast2'),{abilityId:'nano-massacre',targetId:foe.id,die:15}),/vez/);A.equal(C.useAbility(r.state,a(s,'cast'),{abilityId:'nano-massacre',targetId:foe.id,die:15}).reused,true)});
test('audit: range checks and missing coordinates block offensive ability',()=>{A.throws(()=>cast(abilityFight({}, {position:100})),/alcance/);A.throws(()=>cast(abilityFight({}, {}, {tactical:false})),/posições/)});
test('audit: target level controls difficulty; roll mandatory; no reserve substitution',()=>{const s=abilityFight({}, {level:5});A.throws(()=>cast(s,{die:null}),/D20/);A.throws(()=>cast(s,{stat:'potencia'}),/Reserva/);const r=cast(s,{die:14});A.equal(r.event.success,false);A.equal(r.event.quote.alvo,15);A.equal(r.state.combat.foes[0].hp,6)});
test('audit: Massacre mind and force use distinct armor rules',()=>{let s=abilityFight({}, {armor:3});A.equal(cast(s).event.applied.damage,1);A.equal(cast(s,{mode:'mind'}).event.applied.damage,2)});
test('audit: facilitator cannot be activated as ordinary action',()=>{let s=abilityFight({abilities:['nano-protecao']});A.throws(()=>cast(s,{abilityId:'nano-protecao'}),/Facilitador/)});
test('audit: incomplete effect is explicitly manual and cannot silently damage enemy',()=>{const s=abilityFight({abilities:['nano-empurrar']});A.throws(()=>cast(s,{abilityId:'nano-empurrar'}),/adjudicação/);let r=cast(s,{abilityId:'nano-empurrar',adjudication:{description:'O alvo recua por decisão do Mestre',difficulty:2}});A.equal(r.event.applied.manual,true);A.equal(r.state.combat.foes[0].hp,6);A.equal(r.state.combat.order[r.state.combat.index],'inimigos')});
test('audit: paid advancement cannot grant foreign or future ability',()=>{let h=classHero('Nano');h.xp=8;let s=C.campaign({id:'audit-adv',heroes:[h]});A.throws(()=>C.advanceHero(s,a(s),{kind:'nova-capacidade',abilityId:'jack-esmagar'}));A.throws(()=>C.advanceHero(s,a(s),{kind:'nova-capacidade',abilityId:'nano-estase'}));A.equal(s.heroes[0].xp,8);let r=C.advanceHero(s,a(s),{kind:'nova-capacidade',abilityId:'nano-massacre'});A.equal(r.state.heroes[0].xp,4);A.equal(C.ownedAbilities(r.state.heroes[0])[0].id,'nano-massacre')});
test('audit: special effect requires earned 19/20, blocks turn until resolved and cannot repeat',()=>{let s=fight(start(),20);A.throws(()=>C.combatSpecialEffect(s,a(s),{foeId:foe.id,effectKind:'dano-extra'}));let r=C.combatAttack(s,a(s,'atk'),{foeId:foe.id,weapon:'leve',die:19,specialEffect:true});let x=r.state;A.ok(x.combat.pendingSpecial);A.equal(C.validate(x).combat.pendingSpecial.die,19);A.throws(()=>C.combatPass(x,a(x,'skip')),/efeito especial/);A.throws(()=>C.combatSpecialEffect(x,a(x,'wrong'),{foeId:'other',effectKind:'atordoar'}));let y=C.combatSpecialEffect(x,a(x,'effect'),{foeId:foe.id,effectKind:'dano-extra'}).state;A.equal(y.combat.foes[0].hp,2);A.equal(y.combat.pendingSpecial,undefined);A.throws(()=>C.combatSpecialEffect(y,a(y,'again'),{foeId:foe.id,effectKind:'dano-extra'}));});
test('audit: no special effect after normal roll, and forged pending effect invalidates save',()=>{let s=fight(start(),20);let r=C.combatAttack(s,a(s,'atk'),{foeId:foe.id,weapon:'leve',die:15,specialEffect:true});A.equal(r.state.combat.pendingSpecial,undefined);r.state.combat.pendingSpecial={actor:'heroi',foeId:foe.id,attackId:'atk',die:20};A.throws(()=>C.validate(r.state))});
const ST=require('../app/src/main/assets/stream-text.js');
test('audit: textual stream preserves incomplete sentence and emits complete sentences in order',()=>{let p=ST.takeSentences('Ada, vocês entram. A');A.deepEqual(p.sentences,['Ada, vocês entram.']);p=ST.takeSentences(p.rest+' luz pisca! Vocês escutam');A.deepEqual(p.sentences,['A luz pisca!']);A.equal(p.rest,'Vocês escutam');A.deepEqual(ST.takeSentences('{"kind":"teste"}').sentences,[])});
test('audit: sandbox does not contain demo NPCs; inactive NPC never appears; NPC role not duplicated',()=>{const h=classHero('Jack');let s=C.campaign({id:'npc-audit',mission:'sandbox-baluarte',scene:'qi-portao',heroes:[h]});A.deepEqual(MK.presentNpcs(s,{pos:'0,0',side:'oeste',story:{}}),[]);A.deepEqual(MK.presentNpcs(s,{atlasData:{},pos:'0,0',living:{npcs:[{id:'gone',name:'Ausente',hex:'0,0',active:false}]}}),[]);s.mission='nave-semeadora';s.scene='druissi-praca';A.equal(MK.presentNpcs(s,{}).length,2)});
test('audit: already rewarded adventure does not offer reward again',()=>{let s=C.campaign({id:'reward-audit',mission:'nave-semeadora',scene:'druissi-praca',heroes:[classHero('Jack')]});A.ok(!MK.suggestActions(s,{story:{navComplete:'a',navRewarded:true}},'heroi').some(x=>x.actionId==='nav-claim-reward'))});
test('audit: Massacre requires visible target and mental mode rejects mindless creature',()=>{A.throws(()=>cast(abilityFight({}, {visible:false})),/visível/);let s=abilityFight({}, {mindless:true});A.throws(()=>cast(s,{mode:'mind'}),/mente/);A.ok(cast(s,{mode:'force'}).event.success)});

test('Mestre: rejeita comando inventado, rota trocada e alvo adulterado mesmo na revisão atual',()=>{const s=start(),w={pos:'0,0',side:'oeste',story:{}};const c=MK.suggestActions(s,w,'heroi').find(x=>x.actionId==='inspect');A.ok(c);A.equal(MK.validateSuggestion(s,w,{...c,actionId:'nav-to-sementes',route:'ui:nav-to-sementes'}).valid,false);A.equal(MK.validateSuggestion(s,w,{...c,route:'ui:collect'}).valid,false);A.equal(MK.validateSuggestion(s,w,{...c,targetId:'fantasma'}).valid,false);A.equal(MK.validateSuggestion(s,w,c).valid,true)});
test('Mestre: ramificação da Nave Semeadora conserva identidade e não revela PNJs da ponte',()=>{const s={...start(),mission:'ramo-qa',scene:'semeadora-mezanino'},w={pos:'0,0',side:'oeste',story:{}};A.equal(MK.adventureKind(s,w),'nave-semeadora');A.deepEqual(MK.presentNpcs(s,w),[]);A.ok(MK.suggestActions(s,w,'heroi').some(x=>x.actionId==='nav-hatch'));A.ok(!MK.suggestActions(s,w,'heroi').some(x=>x.actionId==='inspect'));A.ok(!MK.sceneContext(s,w).objective.includes('Teren'))});
test('Mestre: Geirn não é prefeito e sandbox não herda objetivo da ponte',()=>{const s={...start(),mission:'nave-semeadora',scene:'druissi-praca'},w={pos:'0,0',side:'oeste',story:{}};A.equal(MK.presentNpcs(s,w).find(n=>n.id==='npc-geirn').role,'morador desesperado');A.equal(MK.sceneContext({...s,mission:'ramo-sandbox',scene:'qi-portao'},w).objective,'Explorar as estradas do Baluarte.')});
test('Mestre: apoio pertence a cena, campanha, destinatário e modo do companheiro',()=>{const h=classHero('Jack'),p={...classHero('Jack'),id:'c1',controle:'curadoria'},s=C.campaign({id:'aid-qa',heroes:[h,p]}),w={pos:'0,0',side:'oeste',story:{}};const aid=MK.aidStamp(s,w,'c1',h.id);A.equal(MK.validAid(s,w,aid,h.id,'curadoria'),true);A.equal(MK.validAid({...s,scene:'outro'},w,aid,h.id),false);A.equal(MK.validAid({...s,mission:'outra'},w,aid,h.id),false);A.equal(MK.validAid(s,{...w,side:'leste'},aid,h.id),false);A.equal(MK.validAid(s,w,aid,'c1'),false);A.equal(MK.validAid({...s,present:[h.id]},w,aid,h.id),false);A.equal(MK.validAid({...s,heroes:[h,{...p,controle:'jogador'}]},w,aid,h.id),false)});
test('Mestre: sugestões abrem painel correto para decisões que exigem formulário',()=>{const s=start(),w={pos:'0,0',side:'oeste',story:{}};const rec=MK.suggestActions(s,{...w,recoveryDraft:{actor:'heroi'}},'heroi');A.equal(rec[0].actionId,'tab-Grupo');const enc=MK.suggestActions(s,{...w,living:{pending:['e1']}},'heroi');A.equal(enc[0].actionId,'tab-Mundo Vivo')});
