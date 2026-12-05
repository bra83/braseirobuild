#!/usr/bin/env python3
from pathlib import Path
import sys
r=Path(sys.argv[1]);e=r/'engine.js';u=r/'ui.js';s=e.read_text();v=u.read_text()
def rep(s,a,b,n=1):
 assert s.count(a)==n,(a[:100],s.count(a));return s.replace(a,b)
# A confirmed starting selection grants the associated training; no generic bonus for an unchosen skill.
s=rep(s,"function extendedStartingGear(h,gear){",'''function applyTypeSkillChoices(h,choices={}){
 const map={'seeker-pericias-de-conhecimento':null,'seeker-pericias-fisicas':['equilibrio','escalar','saltar','correr','nadar'],'seeker-pericias-investigativas':['identificar numenera','percepcao','abrir fechaduras','avaliar perigo']};
 for(const [id,allowed] of Object.entries(map))if(h.abilities?.includes(id)&&!h.typeSkillChoices?.[id]){
  const keys=choices[id];need(Array.isArray(keys)&&keys.length===2,'Escolha duas perícias para '+(Catalog.findAbility(id)?.name||id));
  const norm=keys.map(x=>String(x).normalize('NFD').replace(/[\\u0300-\\u036f]/g,'').trim().toLowerCase());need(new Set(norm).size===2&&norm.every(k=>k&&k.length<=80&&!/ataque|defesa|__proto__|constructor|prototype/.test(k)&&(!allowed||allowed.includes(k))&&!(h.skills?.[k]>0)),'Perícias escolhidas inválidas ou já treinadas');
  h.skills??={};h.typeSkillChoices??={};h.typeSkillChoices[id]=norm;for(const k of norm)h.skills[k]=Math.min(2,(h.skills[k]||0)+1);
 }
}
function extendedStartingGear(h,gear){''')
s=rep(s,'interaction=[],startingGear=null})','interaction=[],startingGear=null,typeSkillChoices={}})')
s=rep(s,'if(extendedType(tipo))extendedStartingGear(h,startingGear);','if(extendedType(tipo)){applyTypeSkillChoices(h,typeSkillChoices);extendedStartingGear(h,startingGear);}')
# Base equipment is a selection, not automatic equipping. Two identical weapons are permitted.
s=rep(s,"need(g.every(Boolean)&&new Set(gear.weapons).size===gear.weapons.length,'Equipamento inicial inválido');","need(g.every(Boolean),'Equipamento inicial inválido');")
# Use explicit skill choices during advancement. Preserve prior selections when an ability is replaced; these cases require adjudication rather than stripping descriptor skills.
s=rep(s,'replaceAbilityId,replacementId})','replaceAbilityId,replacementId,typeSkillChoices={}})')
s=rep(s,"old&&next&&h.abilities.includes(old.id)&&old.id!==ab.id&&old.tier<h.grau&&next.tier===old.tier&&!abilityOwned(h,next)","old&&next&&h.abilities.includes(old.id)&&old.id!==ab.id&&old.tier<h.grau&&next.tier<h.grau&&!h.typeSkillChoices?.[old.id]&&!abilityOwned(h,next)")
s=rep(s,"if(h.grau===3||h.grau===5)h.cypherLimit=","applyTypeSkillChoices(h,typeSkillChoices);if(h.grau===3||h.grau===5)h.cypherLimit=")
# Automatically use the character's actual defense training if the UI did not request a manual override.
s=rep(s,'function combatDefense(s,a,{foeId,training=0,assets=0,effort=0,die})','function combatDefense(s,a,{foeId,training=null,assets=0,effort=0,die})')
s=rep(s,"let stage=damageStage(h),shieldAsset=", "if(training===null)training=damageStage(h)>=2?0:resolveSkillForTask(h,'defesa_'+f.defense,n.world?.hours??0).rank;let stage=damageStage(h),shieldAsset=")
s=rep(s,"let assetBonus=0;if(cat==='defesa_velocidade'&&h.equippedShield)","if(cat==='defesa_velocidade'&&!h.equippedArmor&&(h.abilities||[]).some(id=>['glaive-treinado-sem-armadura','jack-treinado-sem-armadura','seeker-treinado-sem-armadura'].includes(id))&&rank<1){rank=1;sources.push({source:'capacidade',label:'Treinado sem Armadura',delta:1})}let assetBonus=0;if(cat==='defesa_velocidade'&&h.equippedShield)")
# Skill aliases: exact underscore category IDs are normalized by the existing catalog resolver.
# UI selection fields are explicit, not inferred from free text or hidden defaults.
v=rep(v,"+field(prefix+'-startoddity','Esquisitice',opts(gear.filter(x=>RulesCatalog.ODDITIES.some(y=>y.id===x.id))))+'</div>'", "+field(prefix+'-startoddity','Esquisitice',opts(gear.filter(x=>RulesCatalog.ODDITIES.some(y=>y.id===x.id))))+'<p>Se escolher Perícias de Conhecimento, Físicas ou Investigativas, indique duas opções distintas.</p><label>Perícias de Conhecimento (separe por ;)<input id=\"'+prefix+'-knowledge-skills\" placeholder=\"história; geografia\"></label><label>Perícias Físicas (separe por ;)<input id=\"'+prefix+'-physical-skills\" placeholder=\"equilíbrio; escalar\"></label></div>'")
v=rep(v,"interaction:[v('social1'),v('social2')],startingGear:","interaction:[v('social1'),v('social2')],typeSkillChoices:{'seeker-pericias-de-conhecimento':v('knowledge-skills').split(';').map(x=>x.trim()).filter(Boolean),'seeker-pericias-fisicas':v('physical-skills').split(';').map(x=>x.trim()).filter(Boolean)},startingGear:")
v=rep(v,"'Substituição do mesmo grau'","'Substituição de grau anterior'")
v=rep(v,"+typeAbs.map(a=>option(a.id,a.name,'' )).join('')","+typeAbs.filter(a=>!h.typeSkillChoices?.[a.id]).map(a=>option(a.id,a.name,'' )).join('')")
v=rep(v,"+C.tierOptions(h,h.grau).map(a=>option(a.id,a.name+' (grau '+a.tier+')','')).join('')):'';", "+C.tierOptions(h,h.grau).map(a=>option(a.id,a.name+' (grau '+a.tier+')','')).join(''))+['knowledge','physical','investigative'].map((k,i)=>'<label>'+['Perícias de Conhecimento','Perícias Físicas','Perícias Investigativas'][i]+' (separadas por ;)<input id=\"tier-skills-'+k+'-'+h.id+'\"></label>').join(''):'';")
v=rep(v,"replacementId:get('tier-replace-'+id)?.value});","replacementId:get('tier-replace-'+id)?.value,typeSkillChoices:Object.fromEntries([['seeker-pericias-de-conhecimento','knowledge'],['seeker-pericias-fisicas','physical'],['seeker-pericias-investigativas','investigative']].map(([k,l])=>[k,(get('tier-skills-'+l+'-'+id)?.value||'').split(';').map(x=>x.trim()).filter(Boolean)]))});")
v=rep(v,"const controls=field('combat-training','Treinamento',[[-1,'Inapto'],[0,'Normal'],[1,'Treinado'],[2,'Especializado']].map(([v,l])=>option(String(v),l,'0')).join(''))", "const controls=field('combat-training','Treinamento',(isEnemy?option('auto','Pela ficha (automático)','auto'):'')+[[-1,'Inapto'],[0,'Normal'],[1,'Treinado'],[2,'Especializado']].map(([v,l])=>option(String(v),l,isEnemy?'auto':'0')).join(''))")
v=rep(v,"const opts={foeId:get('combat-foe').value,training:Number(get('combat-training').value)","const opts={foeId:get('combat-foe').value,training:get('combat-training').value==='auto'?null:Number(get('combat-training').value)")
# All other actions on the enemy turn use zero training instead of NaN for auto.
v=v.replace("training:Number(get('combat-training').value)","training:Number(get('combat-training').value)||0")
e.write_text(s);u.write_text(v)
