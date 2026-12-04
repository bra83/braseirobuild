#!/usr/bin/env python3
"""Aplicar após a integração RC9. Numenera clássico, pp. 18 e 279–280."""
from pathlib import Path
import sys
root=Path(sys.argv[1]);e=root/'engine.js';u=root/'ui.js';o=root/'offline-content.js'
def rep(s,a,b,n=1):
 if s.count(a)!=n:raise ValueError(f'Âncora divergente ({s.count(a)} != {n}): {a[:100]}')
 return s.replace(a,b)
s=e.read_text();v=u.read_text();c=o.read_text()
s=rep(s,"function cypherOverloadCheck(h){hero(h);const count=h.inventario.filter(i=>i.tipo==='cifra').reduce((sum,i)=>sum+i.quantidade,0);const limit=h.cypherLimit??2;return {count,limit,overloaded:count>limit,excess:Math.max(0,count-limit)}}",'''function cypherKind(item){
 const raw=Catalog?.CYPHERS.find(x=>x.id===item.id)?.kind??item.cypherKind??item.kind??'';
 const k=String(raw).normalize('NFD').replace(/[\\u0300-\\u036f]/g,'').toLowerCase();
 return ['occultic','ocultica','ocultico'].includes(k)?'ocultica':['anoetic','anoetica','anoetico'].includes(k)?'anoetica':null;
}
function cypherOverloadCheck(h){
 hero(h);let count=0,items=0,unknown=0;for(const i of h.inventario.filter(i=>i.tipo==='cifra')){const k=cypherKind(i);items+=i.quantidade;count+=i.quantidade*(k==='ocultica'?2:1);if(!k)unknown+=i.quantidade;}
 const limit=h.cypherLimit??2,excess=Math.max(0,count-limit);return {count,items,unknown,limit,overloaded:excess>0,excess,modifier:10*excess};
}
function cypherRiskQuote(s,h){const q=cypherOverloadCheck(h),hours=s.world?.hours??0;need(Number.isFinite(hours)&&hours>=0,'Relógio inválido');const day=Math.floor(hours/28);const previous=[...s.events].reverse().find(e=>e.kind==='risco-cifras'&&e.actor===h.id);return {...q,day,checked:previous?.day===day,previous:previous?.day===day-1?previous.band:null};}
function cypherRisk(s,a,{die,adjustment=0}){return direct(s,a,'risco-cifras',(n,h)=>{
 gearIdle(n,h);const q=cypherRiskQuote(n,h);need(q.overloaded,'Sem sobrecarga de cifras');need(!q.checked,'Risco já avaliado neste dia');need(!q.unknown,'Classifique as cifras não identificadas antes de calcular o risco');int(die,1,100,'D100');int(adjustment,-20*q.excess,0,'Ajuste de estabilidade');need(adjustment%10===0,'Ajuste deve ser múltiplo de 10');
 const total=Math.max(1,die+q.modifier+adjustment);let band=total<=60?'nenhum':total<=70?'sinal':total<=80?'perda-1':total<=90?'mal-estar':total<=95?'perda-2':total<=100?'doenca':total<=110?'perda-total':total<=120?'doenca-grave':total<=130?'reacao':total<=140?'explosao':total<=199?'dano-permanente':total===200?'consciencia':'singularidade';
 const repeated={sinal:'perda-1','mal-estar':'doenca',doenca:'doenca-grave','doenca-grave':'dano-permanente'};if(q.previous===band&&repeated[band])band=repeated[band];
 return {day:q.day,die,modifier:q.modifier,adjustment,total,band,manual:band!=='nenhum',source:'Livro básico (2013), p. 279'};
})}
function classifyCypher(s,a,{itemId,kind}){return direct(s,a,'classificacao-cifra',(n,h)=>{gearIdle(n,h);const i=h.inventario.find(x=>x.id===itemId&&x.tipo==='cifra');need(i,'Cifra inexistente');need(!Catalog?.CYPHERS.some(x=>x.id===itemId),'A classificação deste catálogo é fixa');need(['anoetica','ocultica'].includes(kind),'Classificação inválida');i.cypherKind=kind;return {item:itemId,cypherKind:kind};})}''')
s=rep(s,'...(g.efeito?{efeito:g.efeito}:{}),...(g.depletionSides?', '...(g.efeito?{efeito:g.efeito}:{}),...(g.tipo===\'cifra\'&&cypherKind(g)?{cypherKind:cypherKind(g)}:{}),...(g.depletionSides?')
s=rep(s,'need(dItem.tipo===src.tipo,\'Item incompatível\');dItem.quantidade+=quantity',"need(dItem.tipo===src.tipo,'Item incompatível');if(src.tipo==='cifra'){const sk=cypherKind(src),dk=cypherKind(dItem);need(!sk||!dk||sk===dk,'Classificações de cifra incompatíveis');if(sk&&!dk)dItem.cypherKind=sk;}dItem.quantidade+=quantity")
s=rep(s,'transferItem,cypherOverloadCheck,useArtifact','transferItem,cypherKind,cypherOverloadCheck,cypherRiskQuote,cypherRisk,classifyCypher,useArtifact')
v=rep(v,'Math.floor(world().hours/24)','Math.floor(world().hours/28)',2)
v=rep(v,'const cyph=C.cypherOverloadCheck(h);','const cyph=C.cypherRiskQuote(s,h);\n const risk=cyph.overloaded?\'<p>Risco diário: +\'+cyph.modifier+\' no d100. \'+(cyph.checked?\'Avaliado neste dia.\':\'Avaliação pendente.\')+\'</p>\'+(!cyph.checked&&!cyph.unknown?btn(\'cypher-risk-\'+h.id,\'Avaliar risco diário (d100)\',locked):\'\'):\'\';\n const classification=h.inventario.filter(i=>i.tipo===\'cifra\'&&!C.cypherKind(i)).map(i=>\'<p>\'+esc(i.nome)+\' · tipo não identificado (contagem provisória)</p>\'+btn(\'cypher-class-\'+h.id+\'~\'+i.id+\'~anoetica\',\'Anoética\',locked)+btn(\'cypher-class-\'+h.id+\'~\'+i.id+\'~ocultica\',\'Ocúltica\',locked)).join(\'\');')
v=rep(v,"+(cyph.overloaded?' (SOBRECARGA!)':'')+'</p>'+field('gear-buy-", "+(cyph.overloaded?' (SOBRECARGA!)':'')+' · '+cyph.items+' objeto(s)'+(cyph.unknown?' · '+cyph.unknown+' sem classificação':'')+'</p>'+risk+classification+field('gear-buy-")
v=rep(v," if(['world-forage','workshop-salvage','workshop-craft'].includes(a)){",''' if(a.startsWith('cypher-class-')){const [hid,itemId,kind]=a.slice(13).split('~');const r=C.classifyCypher(s,N.action(s,uid(),hid),{itemId,kind});publish(r.state,'Classificação registrada: '+(kind==='ocultica'?'ocúltica (2 unidades)':'anoética (1 unidade)')+'.');return;}
 if(a.startsWith('cypher-risk-')){const hid=a.slice(12),h=s.heroes.find(x=>x.id===hid);if(!h)throw Error('Herói inexistente.');const q=C.cypherRiskQuote(s,h);if(q.checked||!q.overloaded||q.unknown)throw Error('Avaliação indisponível.');const act=N.action(s,uid(),hid);C.cypherRisk(s,act,{die:1});const die=await rollPhysical(100);const r=C.cypherRisk(s,act,{die});const labels={nenhum:'Sem efeito',sinal:'Sinal de instabilidade','perda-1':'Perda de uma cifra','mal-estar':'Mal-estar','perda-2':'Perda de duas cifras',doenca:'Doença','perda-total':'Perda de todas as cifras','doenca-grave':'Doença grave',reacao:'Reação química',explosao:'Explosão','dano-permanente':'Dano permanente',consciencia:'Consciência emergente',singularidade:'Singularidade'};publish(r.state,h.nome+' · Risco de cifras: '+die+' + '+r.event.modifier+' = '+r.event.total+'. '+labels[r.event.band]+'. '+(r.event.manual?'Adjudicar consequências conforme livro básico, p. 279. Nenhum dano ou perda automática foi aplicado.':'Nenhuma consequência.'));return;}
 if(['world-forage','workshop-salvage','workshop-craft'].includes(a)){''')
c=rep(c,"function referenceRows(){return reference.map",'''reference.push(
 ['risco-cifras','Regras','Risco diário de cifras','279','Se a carga ultrapassar o limite, avalie o risco diariamente com d100 mais 10 por unidade excedente. Cifras pouco voláteis podem receber ajuste do mestre. A mesa calcula o resultado padrão e registra a faixa; consequências e ajustes excepcionais exigem adjudicação.',['sobrecarga de cifras','risco de cifras','perigo de cifras']],
 ['encontrar-cifras','Regras','Encontrar cifras','280','Procure componentes em ruínas e mecanismos com teste de Intelecto, normalmente dificuldade 3 ou 4. A quantidade e o tempo dependem da busca; o mestre pode usar d6 para a quantidade.',['buscar cifras','coletar cifras','encontrar cifras']],
 ['identificar-cifras','Regras','Identificar cifras','280','Identificar o funcionamento é uma tarefa separada de Intelecto, geralmente dificuldade 1 ou 2, favorecida pelo conhecimento da numenera. A identificação precede a decisão de como usar o objeto.',['identificar cifra','identificação de cifras']]);
function referenceRows(){return reference.map''')
for p,data in [(e,s),(u,v),(o,c)]:p.write_text(data)
