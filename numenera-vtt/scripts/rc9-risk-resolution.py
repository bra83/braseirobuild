#!/usr/bin/env python3
"""RC9: resolver perdas de cifras sem IA, com seleção explícita e idempotência."""
from pathlib import Path
import sys
root=Path(sys.argv[1]); e=root/'engine.js'; u=root/'ui.js'
def rep(s,a,b):
 if s.count(a)!=1:raise ValueError('Âncora divergente: '+a[:90])
 return s.replace(a,b)
s=e.read_text();v=u.read_text()
s=rep(s,'function cypherRiskQuote(s,h){', '''function pendingCypherLoss(s,h){
 const resolved=new Set(s.events.filter(e=>e.kind==='risco-cifras-resolvido'&&e.actor===h.id).map(e=>e.riskId));
 return s.events.find(e=>e.kind==='risco-cifras'&&e.actor===h.id&&['perda-1','perda-2','perda-total'].includes(e.band)&&Array.isArray(e.lossInventory)&&!resolved.has(e.id))||null;
}
function cypherLossQuote(s,h){
 const r=pendingCypherLoss(s,h);if(!r)return null;
 const entries=r.lossInventory.map(i=>({id:i.id,nome:i.nome,quantidade:i.quantidade}));
 const total=entries.reduce((sum,i)=>sum+i.quantidade,0);
 const count=r.band==='perda-total'?total:r.band==='perda-1'?1:2;
 return {riskId:r.id,entries,count,band:r.band,valid:count<=total&&entries.every(i=>h.inventario.some(x=>x.id===i.id&&x.tipo==='cifra'&&x.quantidade===i.quantidade))&&h.inventario.filter(i=>i.tipo==='cifra').length===entries.length};
}
function resolveCypherLoss(s,a,{riskId,losses}){return direct(s,a,'risco-cifras-resolvido',(n,h)=>{
 gearIdle(n,h);const q=cypherLossQuote(n,h);need(q&&q.riskId===riskId&&q.valid,'Consequência inexistente ou inventário divergente');
 need(Array.isArray(losses)&&losses.length<=q.entries.length,'Seleção inválida');const seen=new Set();let total=0;
 for(const i of losses){const item=q.entries.find(x=>x.id===i.id);need(item&&!seen.has(i.id),'Cifra não envolvida ou duplicada');seen.add(i.id);int(i.quantity,1,item.quantidade,'Quantidade perdida');total+=i.quantity;}
 need(total===q.count,'Selecione exatamente '+q.count+' cifra(s)');
 for(const i of losses)consumeItem(h,i.id,i.quantity);
 return {riskId,losses:clone(losses),total,band:q.band};
})}
function cypherRiskQuote(s,h){''')
s=rep(s,'gearIdle(n,h);const q=cypherRiskQuote(n,h);need(q.overloaded','gearIdle(n,h);need(!pendingCypherLoss(n,h),\'Resolva a perda de cifras pendente\');const q=cypherRiskQuote(n,h);need(q.overloaded')
s=rep(s,"return {day:q.day,die,modifier:q.modifier,adjustment,total,band,manual:band!=='nenhum',source:'Livro básico (2013), p. 279'};", "return {day:q.day,die,modifier:q.modifier,adjustment,total,band,manual:band!=='nenhum',...(['perda-1','perda-2','perda-total'].includes(band)?{lossInventory:h.inventario.filter(i=>i.tipo==='cifra').map(i=>({id:i.id,nome:i.nome,quantidade:i.quantidade}))}:{}),source:'Livro básico (2013), p. 279'};")
s=rep(s,"let n=clone(s),h=actor(n,a.actor);let data=apply(n,h);", "let n=clone(s),h=actor(n,a.actor);need(kind==='risco-cifras-resolvido'||!pendingCypherLoss(n,h),'Resolva a perda de cifras pendente na ficha');let data=apply(n,h);")
s=rep(s,"let h=actor(s,a.actor),q=quote(h,a.task);", "let h=actor(s,a.actor);need(!pendingCypherLoss(s,h),'Resolva a perda de cifras pendente na ficha');let q=quote(h,a.task);")
s=rep(s,"need(dest,'Destinatário ausente ou inexistente');", "need(dest,'Destinatário ausente ou inexistente');need(!pendingCypherLoss(n,dest),'Destinatário tem perda de cifras pendente');")
s=rep(s,"need(!n.combat?.active,'Combate já ativo');", "need(!n.combat?.active,'Combate já ativo');need(!n.heroes.some(x=>n.present.includes(x.id)&&pendingCypherLoss(n,x)),'Resolva as perdas de cifras pendentes antes do combate');")
s=rep(s,'cypherRisk,classifyCypher,useArtifact','cypherRisk,cypherLossQuote,resolveCypherLoss,classifyCypher,useArtifact')
v=rep(v,"const cyph=C.cypherRiskQuote(s,h);",'''const cyph=C.cypherRiskQuote(s,h),loss=C.cypherLossQuote(s,h);
 const lossPanel=loss?'<p><strong>Perda de cifras pendente · '+loss.count+' objeto(s)</strong></p>'+(!loss.valid?'<p>Inventário divergente: restaure a ficha anterior à perda; nenhuma remoção automática.</p>':loss.entries.map(i=>'<label>'+esc(i.nome)+' (até '+i.quantidade+')<input type="number" min="0" max="'+i.quantidade+'" id="loss-'+h.id+'-'+i.id+'" value="'+(loss.band==='perda-total'?i.quantidade:0)+'"></label>').join('')+btn('cypher-loss-'+h.id,'Confirmar perda de cifras',locked)) : '';''')
v=rep(v,"!cyph.checked&&!cyph.unknown?btn('cypher-risk-", "!cyph.checked&&!cyph.unknown&&!loss?btn('cypher-risk-")
v=rep(v,'+risk+classification+field(\'gear-buy-', '+lossPanel+risk+classification+field(\'gear-buy-')
v=rep(v," if(a.startsWith('cypher-risk-')){",''' if(a.startsWith('cypher-loss-')){const hid=a.slice(12),h=s.heroes.find(x=>x.id===hid);if(!h)throw Error('Herói inexistente.');const q=C.cypherLossQuote(s,h);if(!q||!q.valid)throw Error('Perda indisponível.');const losses=q.entries.map(i=>({id:i.id,quantity:Number(get('loss-'+hid+'-'+i.id).value)})).filter(i=>i.quantity!==0);const r=C.resolveCypherLoss(s,N.action(s,uid(),hid),{riskId:q.riskId,losses});publish(r.state,h.nome+' perde '+losses.map(i=>i.quantity+'× '+q.entries.find(x=>x.id===i.id).nome).join(', ')+'. Cifras removidas da mochila.');return;}
 if(a.startsWith('cypher-risk-')){''')
v=rep(v,"const die=await rollPhysical(100);const r=C.cypherRisk(s,act,{die});", "const selection=await choosePhysical(100,hid,s,\'lower\'),die=selection.best;const r=XpRoll.settle(s,C.cypherRisk(s,act,{die}),selection,100,\'die\',\'lower\');")
v=rep(v,"(r.event.manual?'Adjudicar consequências conforme livro básico, p. 279. Nenhum dano ou perda automática foi aplicado.':'Nenhuma consequência.')", "(r.event.lossInventory?'Abra Equipamentos do herói e confirme as cifras perdidas.':r.event.manual?'Adjudicar consequências conforme livro básico, p. 279.':'Nenhuma consequência.')")
x=root/'xp-roll.js';t=x.read_text()
t=rep(t,'function select(base,first,attempts=[],sides=20){',"function select(base,first,attempts=[],sides=20,prefer='higher'){\n need(['higher','lower'].includes(prefer),'Critério de rolagem inválido');")
t=rep(t,'best=Math.max(best,die);',"best=prefer==='lower'?Math.min(best,die):Math.max(best,die);")
t=rep(t,"function settle(base,result,selection,sides=20,field='die'){", "function settle(base,result,selection,sides=20,field='die',prefer='higher'){")
t=rep(t,'select(base,selection.first,selection.attempts,sides);','select(base,selection.first,selection.attempts,sides,prefer);')
v=rep(v,'function xpChoice(best,eligible,sides=20){',"function xpChoice(best,eligible,sides=20,prefer='higher'){")
v=rep(v,"'Confirme o resultado ou gaste 1 XP para rolar novamente. Será mantido o maior valor.'", "'Confirme o resultado ou gaste 1 XP para rolar novamente. Será mantido o '+(prefer==='lower'?'menor':'maior')+' valor.'")
v=rep(v,'async function choosePhysical(sides=20,actor=hero().id,available=s){',"async function choosePhysical(sides=20,actor=hero().id,available=s,prefer='higher'){")
assert v.count('XpRoll.select(available,first,attempts,sides)')==2
v=v.replace('XpRoll.select(available,first,attempts,sides)','XpRoll.select(available,first,attempts,sides,prefer)')
v=rep(v,'while(selection.best<sides){',"while(prefer==='lower'?selection.best>1:selection.best<sides){")
v=rep(v,'xpChoice(selection.best,eligible,sides)','xpChoice(selection.best,eligible,sides,prefer)')
v=rep(v,'if(die>selection.best)keptFaces=',"if(prefer==='lower'?die<selection.best:die>selection.best)keptFaces=")
e.write_text(s);u.write_text(v);x.write_text(t)
