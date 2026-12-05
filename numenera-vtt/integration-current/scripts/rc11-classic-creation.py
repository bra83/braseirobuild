#!/usr/bin/env python3
from pathlib import Path
import sys
r=Path(sys.argv[1]);e=r/'engine.js';u=r/'ui.js';s=e.read_text();v=u.read_text()
def rep(s,a,b,n=1):
 assert s.count(a)==n,(a[:120],s.count(a));return s.replace(a,b)
s=rep(s,"if(h.tipo==='Glint')need(g.length===1&&g[0].tipo==='arma'&&g[0].category==='leve','Glint escolhe uma arma leve');\n else need(g.length===2&&g[0].tipo==='arma'&&['leve','media'].includes(g[0].category)&&(g[1].tipo==='escudo'||g[1].tipo==='arma'&&['leve','media'].includes(g[1].category)),'Seeker escolhe duas armas ou arma e escudo');", """if(['Glint','Nano'].includes(h.tipo))need(g.length===1&&g[0].tipo==='arma'&&(h.tipo!=='Glint'||g[0].category==='leve'),'Escolha uma arma'+(h.tipo==='Glint'?' leve':''));
 else need(g.length===2&&g[0].tipo==='arma'&&(h.tipo==='Glaive'||['leve','media'].includes(g[0].category))&&(g[1].tipo==='arma'&&(h.tipo==='Glaive'||['leve','media'].includes(g[1].category))||g[1].tipo==='escudo'&&h.tipo!=='Jack'),'Escolha duas armas válidas ou arma e escudo quando permitido');""")
s=rep(s,"if(h.tipo==='Seeker'){const armor=catalog.find(x=>x.id===gear.armor&&x.tipo==='armadura'&&x.category==='leve');need(armor,'Escolha armadura leve');add(armor);}","if(['Glaive','Jack','Seeker'].includes(h.tipo)){const armor=catalog.find(x=>x.id===gear.armor&&x.tipo==='armadura'&&(x.category==='leve'||h.tipo==='Glaive'&&x.category==='media'));need(armor,'Escolha armadura inicial permitida');add(armor);}")
s=rep(s,"if(extendedType(tipo))need(h.abilities.length===2,'Escolha duas capacidades iniciais distintas');","if(extendedType(tipo)||startingGear){need(h.abilities.length===2&&h.abilities.every(x=>Catalog.TYPES[tipo].some(a=>a.id===x&&a.tier===1)),'Escolha duas capacidades iniciais distintas');if(['Glaive','Jack'].includes(tipo))need(skill?.trim(),'Escolha a perícia inicial do tipo');}")
s=rep(s,"if(extendedType(tipo)){applyTypeSkillChoices(h,typeSkillChoices);extendedStartingGear(h,startingGear);}","if(extendedType(tipo)||startingGear){applyTypeSkillChoices(h,typeSkillChoices);extendedStartingGear(h,startingGear);}")
s=rep(s,"if(promoted){h.grau++;h.advancements=[];if(extendedType(h.tipo)){", "if(promoted){h.grau++;h.advancements=[];if(extendedType(h.tipo)||h.startingGearConfirmed){")
s=rep(s,"if(h.grau===3||h.grau===5)h.cypherLimit=(h.tipo==='Glint'?2:3)+(h.grau===3?1:2);", "if(h.grau===3||h.grau===5)h.cypherLimit=(['Nano','Seeker'].includes(h.tipo)?3:2)+(h.grau===3?1:2);")
s=rep(s,"if(h.grau===3||h.grau===5)h.cypherLimit=", "if(h.tipo==='Jack'){const key=String(typeSkillChoices.tierSkill||'').trim().toLowerCase();need(key.length>0&&key.length<=80&&!/ataque|defesa|__proto__|constructor|prototype/.test(key)&&(h.skills[key]||0)<2,'Escolha perícia adicional do Jack');h.skills[key]=(h.skills[key]||0)+1;}if(h.grau===3||h.grau===5)h.cypherLimit=")
# Correct automatic protection and armour training. Reconcile equipment when acquired in progression.
s=rep(s,"function armorTraining(h){const base=", "function armorTraining(h){if(h.abilities?.includes('glaive-maestria-com-armadura'))return 5;const base=")
s=rep(s,"return base+(h.armorCostReduction??0)}", "return Math.max(base,h.abilities?.includes('glaive-experiente-com-armadura')?3:0)+(h.armorCostReduction??0)}")
s=rep(s,"total:(h.armor??0)+(g?(g.points??k.points):0)","total:(h.armor??0)+(g?(g.points??k.points):0)+(h.abilities?.some(x=>['nano-protecao','jack-protecao'].includes(x))?1:0)+(g&&h.abilities?.includes('glaive-defensor-experiente')?1:0)")
s=rep(s,"}hero(h);return {benefit:kind,promoted,grau:h.grau,xp:h.xp};", "}if(h.equippedArmor){const p=h.reservas.velocidade,old=h.armorSpeedLoss??0,next=armorProfile(h).speed;if(old!==next){p.max+=old;p.atual=Math.min(p.max,p.atual+(h.armorHeld??0));need(p.max>next,'Reserva insuficiente para a armadura');p.max-=next;h.armorHeld=Math.max(0,p.atual-p.max);p.atual-=h.armorHeld;h.armorSpeedLoss=next;}}hero(h);return {benefit:kind,promoted,grau:h.grau,xp:h.xp};")
s=rep(s,"['glaive-treinado-sem-armadura','jack-treinado-sem-armadura'", "['glaive-pratica-armas','glaive-treinado-sem-armadura','jack-treinado-sem-armadura'")
s=rep(s,"+bonus+3*damageEffort-f.armor", "+bonus+3*damageEffort+(h.abilities?.includes('glaive-guerreiro-capaz')?1:0)-f.armor")
# Explicit opt-in guided creation. Legacy input remains available for already tested free-form workflows.
v=rep(v,"const extra='<div id=\"'+prefix+'-extended\" hidden><p>Glint e Seeker · Character Options 2 (2016). Escolha duas capacidades. Cifras e esquisitice devem ser aprovadas pelo mestre.</p>'", "const extra='<label><input type=\"checkbox\" id=\"'+prefix+'-strict\"> Criação clássica completa (obrigatória para Glint e Seeker)</label><div id=\"'+prefix+'-extended\" hidden><p>Escolha duas capacidades e o equipamento inicial conforme o tipo. Cifras e esquisitice devem ser aprovadas pelo mestre.</p>'")
v=rep(v,"gear.filter(x=>x.tipo==='arma'&&['leve','media'].includes(x.category))", "gear.filter(x=>x.tipo==='arma')")
v=rep(v,"gear.filter(x=>x.tipo==='escudo'||x.tipo==='arma'&&['leve','media'].includes(x.category))", "gear.filter(x=>x.tipo==='escudo'||x.tipo==='arma')")
v=rep(v,"'Segunda arma ou escudo (Seeker)'", "'Segunda arma ou escudo, conforme o tipo'")
v=rep(v,"'Armadura leve (Seeker)',opts(gear.filter(x=>x.tipo==='armadura'&&x.category==='leve'))", "'Armadura inicial',opts(gear.filter(x=>x.tipo==='armadura'&&['leve','media'].includes(x.category)))")
v=rep(v,"const extended=['Glint','Seeker'].includes(v('type'));", "const extended=['Glint','Seeker'].includes(v('type'))||!!get(prefix+'-strict')?.checked;")
v=rep(v,"...(v('type')==='Seeker'?[v('startweapon2')]:[])", "...(['Glaive','Jack','Seeker'].includes(v('type'))?[v('startweapon2')]:[])")
v=rep(v,"if(/^(new|comp)-type$/.test(k)){", "if(/^(new|comp)-strict$/.test(k)){const prefix=k.replace(/-strict$/,'');get(prefix+'-type').dispatchEvent(new Event('change',{bubbles:true}));return}\n if(/^(new|comp)-type$/.test(k)){")
v=rep(v,"if(ext)ext.hidden=!['Glint','Seeker'].includes(el.value);", "if(ext)ext.hidden=!['Glint','Seeker'].includes(el.value)&&!get(k.replace(/-type$/,'-strict'))?.checked;")
v=rep(v,"const tierPanel=['Glint','Seeker'].includes(h.tipo)&&", "const tierPanel=(['Glint','Seeker'].includes(h.tipo)||h.startingGearConfirmed)&&")
v=rep(v,"'Substituição de grau anterior',option('','Sem substituição','')+C.tierOptions(h,h.grau).map(a=>option(a.id,a.name+' (grau '+a.tier+')','')).join(''))+['knowledge'", "'Substituição de grau anterior',option('','Sem substituição','')+C.tierOptions(h,h.grau).map(a=>option(a.id,a.name+' (grau '+a.tier+')','')).join(''))+(h.tipo==='Jack'?'<label>Perícia adicional do Jack<input id=\"tier-skill-'+h.id+'\"></label>':'')+['knowledge'")
v=rep(v,"typeSkillChoices:Object.fromEntries([['seeker-pericias-de-conhecimento'", "typeSkillChoices:{tierSkill:get('tier-skill-'+id)?.value,...Object.fromEntries([['seeker-pericias-de-conhecimento'")
v=rep(v,".split(';').map(x=>x.trim()).filter(Boolean)]))});", ".split(';').map(x=>x.trim()).filter(Boolean)]))}});")
e.write_text(s);u.write_text(v)
