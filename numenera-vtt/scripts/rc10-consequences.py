#!/usr/bin/env python3
from pathlib import Path
import sys,re
root=Path(sys.argv[1]);e=root/'engine.js';u=root/'ui.js';s=e.read_text();v=u.read_text()
def rep(s,a,b,n=1):
 if s.count(a)!=n:raise ValueError(f'anchor {s.count(a)} != {n}: {a[:100]}')
 return s.replace(a,b)
# Conditions have absolute game-hour expiry; no dependency on real clock or AI.
s=rep(s,'function quote(h,t){','''function riskEffect(h,hours=0){const active=(h.cypherConditions||[]).filter(x=>x.until>hours);return {steps:Math.max(0,...active.map(x=>x.steps)),diePenalty:Math.max(0,...active.map(x=>x.diePenalty)),active};}
function quote(h,t,hours=0){''')
s=rep(s,'steps=Math.max(0,base-skill-assets-effort)','condition=riskEffect(h,hours),steps=Math.max(0,base+condition.steps-skill-assets-effort)')
s=rep(s,'custoBruto:raw}}','custoBruto:raw,...(condition.steps||condition.diePenalty?{conditionSteps:condition.steps,diePenalty:condition.diePenalty}:{})}}')
s=rep(s,'let q=quote(h,a.task);','let q=quote(h,a.task,s.world?.hours??0);')
s=rep(s,'q=quote(h,p.task);','q=quote(h,p.task,n.world?.hours??0);')
s=rep(s,'quote(actor(s,s.pending.actor),s.pending.task)','quote(actor(s,s.pending.actor),s.pending.task,s.world?.hours??0)')
# All remaining task quotes inside direct combat/ability operations have n in scope.
s,n=re.subn(r'quote\(h,(\{stat[^\n]*?\})\)',r'quote(h,\1,n.world?.hours??0)',s)
assert n==5,n
s=rep(s,'quote(h,{...task,pericia,recursos})','quote(h,{...task,pericia,recursos},hours)')
s=rep(s,'die>=q.alvo','die-(q.diePenalty||0)>=q.alvo',1)
s=s.replace('roll>=q.alvo','roll-(q.diePenalty||0)>=q.alvo')
s=rep(s,"(die>Math.max(0,target-3*(x.skills?.iniciativa??0))?before:after)","(die-riskEffect(x,n.world?.hours??0).diePenalty>Math.max(0,target+3*riskEffect(x,n.world?.hours??0).steps-3*(x.skills?.iniciativa??0))?before:after)")
s=rep(s,'{alvo:effLevel*3,custo:0,possivel:effLevel<=6,acessivel:true,automatico:false}', '{alvo:(effLevel+riskEffect(h,n.world?.hours??0).steps)*3,custo:0,possivel:effLevel<=6,acessivel:true,automatico:false,diePenalty:riskEffect(h,n.world?.hours??0).diePenalty}')
s=rep(s,'let available=die+h.grau+(h.recoveryBonus??0)','let available=Math.max(0,die-riskEffect(h,n.world?.hours??0).diePenalty+h.grau+(h.recoveryBonus??0))')
s=rep(s,'const depleted=roll<=maxFail','const depleted=roll-riskEffect(h,n.world?.hours??0).diePenalty<=maxFail')
s=rep(s,'die+q.modifier+adjustment','die-riskEffect(h,n.world?.hours??0).diePenalty+q.modifier+adjustment')
s=rep(s,"int(h.xp,0,1000000,'XP');", "int(h.xp,0,1000000,'XP');if(h.cypherConditions!==undefined){need(Array.isArray(h.cypherConditions)&&h.cypherConditions.length<=1000,'Condições inválidas');for(const c of h.cypherConditions){id(c.riskId);need(Number.isFinite(c.until)&&c.until>=0,'Duração inválida');int(c.steps,0,2,'Dificuldade da condição');int(c.diePenalty,0,1,'Penalidade da condição');}}")
s=rep(s,'function pendingCypherLoss(s,h){','''const complexRiskBands=['doenca','doenca-grave','reacao','explosao','dano-permanente','consciencia','singularidade'];
function pendingCypherConsequence(s,h){const done=new Set(s.events.filter(e=>e.kind==='risco-cifras-consequencia'&&e.actor===h.id).map(e=>e.riskId));return s.events.find(e=>e.kind==='risco-cifras'&&e.actor===h.id&&e.consequenceVersion===1&&complexRiskBands.includes(e.band)&&!done.has(e.id))||null;}
function cypherConsequenceQuote(s,h){const r=pendingCypherConsequence(s,h);if(!r)return null;const entries=r.riskInventory;const valid=entries.every(i=>h.inventario.some(x=>x.id===i.id&&x.tipo==='cifra'&&x.quantidade===i.quantidade))&&h.inventario.filter(i=>i.tipo==='cifra').length===entries.length;return {riskId:r.id,band:r.band,entries,valid,dice:r.band==='doenca'?1:r.band==='doenca-grave'?2:0};}
function addCondition(h,riskId,hours,duration,steps,diePenalty){h.cypherConditions=(h.cypherConditions||[]).filter(c=>c.until>hours);h.cypherConditions.push({riskId,until:hours+duration,steps,diePenalty});}
function resolveCypherConsequence(s,a,{riskId,dice=[],losses=[],nearby=[],deviceName='',deviceEffect=''}){return direct(s,a,'risco-cifras-consequencia',(n,h)=>{
 gearIdle(n,h);const q=cypherConsequenceQuote(n,h);need(q&&q.valid&&q.riskId===riskId,'Consequência inexistente ou inventário divergente');const hours=n.world?.hours??0,band=q.band;const r={riskId,band,losses:[],damage:[],conditions:[]};
 need(Array.isArray(dice)&&dice.length===q.dice&&dice.every(d=>Number.isInteger(d)&&d>=1&&d<=6),'Dados de duração inválidos');
 if(q.dice){const days=Math.max(0,dice.reduce((a,b)=>a+b-riskEffect(h,hours).diePenalty,0));addCondition(h,riskId,hours,days*28,q.dice,0);r.days=days;r.dice=dice;r.conditions=clone(h.cypherConditions);}
 if(['reacao','explosao'].includes(band)){need(Array.isArray(losses),'Seleção inválida');const seen=new Set();let total=0;for(const i of losses){const item=q.entries.find(x=>x.id===i.id);need(item&&!seen.has(i.id),'Cifra não envolvida ou duplicada');seen.add(i.id);int(i.quantity,1,item.quantidade,'Quantidade');total+=i.quantity;}need(total>=2,'Selecione pelo menos duas cifras envolvidas');for(const i of losses)consumeItem(h,i.id,i.quantity);r.losses=clone(losses);r.damage.push({id:h.id,...applyDamage(h,{amount:band==='reacao'?6:10})});if(band==='explosao'){need(Array.isArray(nearby)&&new Set(nearby).size===nearby.length,'Alvos próximos inválidos');for(const id of nearby){const x=n.heroes.find(z=>z.id===id&&z.id!==h.id&&n.present.includes(z.id)&&damageStage(z)<3);need(x,'Alvo próximo inválido');r.damage.push({id,...applyDamage(x,{amount:3})});}}}
 if(['dano-permanente','consciencia','singularidade'].includes(band)){r.losses=q.entries.map(i=>({id:i.id,quantity:i.quantidade}));h.inventario=h.inventario.filter(i=>i.tipo!=='cifra');}
 if(band==='dano-permanente'){let stage=damageStage(h);for(const k of stats){const p=h.reservas[k],before=p.atual;p.max=Math.max(0,p.max-5);p.atual=Math.min(p.atual,p.max);if(before>0&&p.atual===0)stage=Math.min(3,stage+1);}h.damageStage=stage;h.armorHeld=Math.min(h.armorHeld??0,h.reservas.velocidade.max);r.reservas=clone(h.reservas);}
 if(band==='consciencia'){need(typeof deviceName==='string'&&deviceName.trim()&&deviceName.length<=120&&typeof deviceEffect==='string'&&deviceEffect.trim()&&deviceEffect.length<=2000,'Defina nome, poderes e personalidade do dispositivo');const deviceId='sentiente-'+a.id.slice(0,85);need(!h.inventario.some(i=>i.id===deviceId),'Dispositivo duplicado');h.inventario.push({id:deviceId,nome:deviceName.trim(),tipo:'equipamento',quantidade:1,efeito:deviceEffect.trim(),sentientDevice:true});r.device=deviceId;}
 if(band==='singularidade'){h.inventario=[];h.shins=0;h.equippedArmor=null;h.equippedWeapon=null;h.equippedShield=null;h.loadedAmmo={};h.armorSpeedLoss=0;h.armorHeld=0;h.armorFraction=0;for(const k of stats)h.reservas[k].atual=0;h.damageStage=3;}
 return r;
})}
function pendingCypherLoss(s,h){''')
s=rep(s,"need(kind==='risco-cifras-resolvido'||!pendingCypherLoss(n,h),'Resolva a perda de cifras pendente na ficha');", "need(kind==='risco-cifras-resolvido'||!pendingCypherLoss(n,h),'Resolva a perda de cifras pendente na ficha');need(kind==='risco-cifras-consequencia'||!pendingCypherConsequence(n,h),'Resolva a consequência de cifras pendente na ficha');")
s=rep(s,"need(!pendingCypherLoss(s,h),'Resolva a perda de cifras pendente na ficha');", "need(!pendingCypherLoss(s,h),'Resolva a perda de cifras pendente na ficha');need(!pendingCypherConsequence(s,h),'Resolva a consequência de cifras pendente na ficha');")
s=rep(s,'pendingCypherLoss(n,x)),\'Resolva as perdas','(pendingCypherLoss(n,x)||pendingCypherConsequence(n,x))),\'Resolva as perdas')
s=rep(s,"need(!pendingCypherLoss(n,dest),'Destinatário tem perda de cifras pendente');", "need(!pendingCypherLoss(n,dest)&&!pendingCypherConsequence(n,dest),'Destinatário tem consequência de cifras pendente');")
s=rep(s,"return {day:q.day,die,modifier:q.modifier,adjustment,total,band,manual:band!=='nenhum',", "if(band==='mal-estar')addCondition(h,a.id,n.world?.hours??0,28,0,1);return {day:q.day,die,modifier:q.modifier,adjustment,total,band,manual:!['nenhum','sinal','mal-estar'].includes(band),...(complexRiskBands.includes(band)?{consequenceVersion:1,riskInventory:h.inventario.filter(i=>i.tipo==='cifra').map(i=>({id:i.id,nome:i.nome,quantidade:i.quantidade}))}:{}),")
s=rep(s,'cypherRisk,cypherLossQuote,resolveCypherLoss,','cypherRisk,cypherLossQuote,resolveCypherLoss,cypherConsequenceQuote,resolveCypherConsequence,riskEffect,')
# UI: explicitly select blast targets; never infer distance from mere presence.
v=rep(v,'const cyph=C.cypherRiskQuote(s,h),loss=C.cypherLossQuote(s,h);','''const cyph=C.cypherRiskQuote(s,h),loss=C.cypherLossQuote(s,h),consequence=C.cypherConsequenceQuote(s,h),condition=C.riskEffect(h,world().hours);
 const conditionPanel=condition.active.length?'<p>Condição por cifras: dificuldade +'+condition.steps+' · penalidade nos dados '+condition.diePenalty+' · término em '+condition.active.map(x=>Math.max(0,x.until-world().hours).toFixed(1)+' h').join(', ')+'</p>':'';
 const consequencePanel=consequence?'<p><strong>Consequência pendente: '+esc(consequence.band.replaceAll('-',' '))+'</strong></p>'+(!consequence.valid?'<p>Inventário divergente; não será alterado.</p>':(['reacao','explosao'].includes(consequence.band)?consequence.entries.map(i=>'<label>'+esc(i.nome)+'<input type="number" id="riskloss-'+h.id+'-'+i.id+'" min="0" max="'+i.quantidade+'" value="0"></label>').join(''):'')+(consequence.band==='explosao'?'<p>Selecione apenas aliados a até 3 m:</p>'+s.heroes.filter(x=>x.id!==h.id&&s.present.includes(x.id)&&C.damageStage(x)<3).map(x=>'<label><input type="checkbox" id="risknear-'+h.id+'-'+x.id+'"> '+esc(x.nome)+'</label>').join(''):'')+(consequence.band==='consciencia'?'<label>Nome do dispositivo<input id="riskname-'+h.id+'" maxlength="120"></label><label>Poderes e personalidade<textarea id="riskeffect-'+h.id+'" maxlength="2000"></textarea></label>':'')+(consequence.dice?'<p>Rolar '+consequence.dice+'d6 para determinar a duração.</p>':'')+btn('cypher-consequence-'+h.id,'Confirmar consequência',locked)) : '';''')
v=rep(v,'!cyph.checked&&!cyph.unknown&&!loss?', '!cyph.checked&&!cyph.unknown&&!loss&&!consequence?')
v=rep(v,'+lossPanel+risk+classification+', '+conditionPanel+consequencePanel+lossPanel+risk+classification+')
v=rep(v," if(a.startsWith('cypher-loss-')){",''' if(a.startsWith('cypher-consequence-')){const hid=a.slice('cypher-consequence-'.length),h=s.heroes.find(x=>x.id===hid);if(!h)throw Error('Herói inexistente.');const q=C.cypherConsequenceQuote(s,h);if(!q||!q.valid)throw Error('Consequência indisponível.');const losses=['reacao','explosao'].includes(q.band)?q.entries.map(i=>({id:i.id,quantity:Number(get('riskloss-'+hid+'-'+i.id).value)})).filter(i=>i.quantity!==0):[];const nearby=q.band==='explosao'?s.heroes.filter(x=>get('risknear-'+hid+'-'+x.id)?.checked).map(x=>x.id):[];const deviceName=get('riskname-'+hid)?.value||'',deviceEffect=get('riskeffect-'+hid)?.value||'';const act=N.action(s,uid(),hid),opts={riskId:q.riskId,losses,nearby,deviceName,deviceEffect};C.resolveCypherConsequence(s,act,{...opts,dice:Array(q.dice).fill(1)});const dice=[];for(let i=0;i<q.dice;i++)dice.push(await rollPhysical(6));const r=C.resolveCypherConsequence(s,act,{...opts,dice});publish(r.state,h.nome+' · Consequência de cifras aplicada: '+q.band.replaceAll('-',' ')+(r.event.days!==undefined?' · '+r.event.days+' dia(s)':'')+'.');return;}
 if(a.startsWith('cypher-loss-')){''')
v=rep(v,"r.event.manual?'Adjudicar consequências conforme livro básico, p. 279.':'Nenhuma consequência.'", "r.event.consequenceVersion?'Abra Equipamentos para confirmar a consequência.':r.event.band==='mal-estar'?'Penalidade de 1 nos dados por 28 horas.':'Sem perda ou dano imediato.'")
e.write_text(s);u.write_text(v)
