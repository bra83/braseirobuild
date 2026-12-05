from pathlib import Path
import sys
root=Path(sys.argv[1]); e=root/'engine.js'; u=root/'ui.js'; s=e.read_text(); v=u.read_text()
def rep(s,a,b):
 if s.count(a)!=1:raise ValueError((a[:120],s.count(a)))
 return s.replace(a,b)
# Verified classic fighting moves: do not infer a weapon's edge from its damage class.
s=rep(s,'function combatAttack(s,a,{foeId,stat=', '''const martialMoves={
 'glaive-esmagar':{damage:-1,dazed:true,melee:true},'jack-esmagar':{damage:1,melee:true,notLight:true},
 'glaive-trespassar':{damage:1,pointed:true,ranged:true},'jack-trespassar':{damage:1,pointed:true,ranged:true},
 'glaive-estocada':{damage:1,sharp:true,melee:true},'jack-estocada':{damage:1,sharp:true,melee:true},
 'glaive-investida':{damage:4,difficulty:1,melee:true},'jack-investida':{damage:4,difficulty:1,melee:true},
 'glaive-fatiar':{damage:-1,difficulty:-1,sharp:true,melee:true},'jack-fatiar':{damage:-1,difficulty:-1,sharp:true,melee:true}
};
const sharpMelee=new Set(['adaga','adaga-soco','faca','lamina-antebraco','rapieira','espada-larga','lanca','machado-guerra','lanca-espada','machado-grande','montante']);
const sharpRanged=new Set(['arco','besta','besta-repeticao','besta-pesada','azagaia','atirador-dardo','zarabatana']);
function unarmedClass(h){return (h.abilities||[]).some(x=>['glaive-sem-necessidade-de-armas','jack-sem-necessidade-de-armas'].includes(x))?'media':'leve'}
function combatAttack(s,a,{foeId,stat=''')
s=rep(s,"specialEffect=false,useEquipped=false}){return direct(s,a,'combate-ataque'", "specialEffect=false,useEquipped=false,abilityId=null}){return direct(s,a,abilityId?'capacidade':'combate-ataque'")
s=rep(s,"let g=null;if(useEquipped){", "let g=null,ab=null,move=null;if(abilityId){ab=Catalog?.findAbility(abilityId);move=martialMoves[abilityId];need(move&&abilityOwned(h,ab),'Capacidade marcial não adquirida');need(stat===ab.costStat,'Reserva incompatível com capacidade');need(useEquipped||weapon==='desarmado','Escolha arma equipada ou ataque desarmado');}if(useEquipped){")
s=rep(s,"if(c.positions)need(combatDistance(c,h.id,f.id)<=rangeMeters(range),'Alvo fora do alcance');need(['potencia','velocidade'].includes(stat),'Ataque físico exige Potência ou Velocidade');", "if(weapon==='desarmado'){weapon=unarmedClass(h);range='imediata'}if(move){need(!move.melee||range==='imediata','Capacidade exige ataque corpo a corpo');need(!move.ranged||range!=='imediata','Capacidade exige ataque à distância');need(!move.sharp||g&&sharpMelee.has(g.id),'Capacidade exige arma cortante ou perfurante');need(!move.pointed||g&&sharpRanged.has(g.id),'Capacidade exige projétil pontiagudo');need(!move.notLight||weapon!=='leve','Escolha uma arma mais robusta para Esmagar do Jack');}if(c.positions)need(combatDistance(c,h.id,f.id)<=rangeMeters(range),'Alvo fora do alcance');need(['potencia','velocidade'].includes(stat),'Ataque físico exige Potência ou Velocidade');")
s=rep(s,"f.level-(weapon==='leve'?1:0)-dazedBonus+", "f.level+(move?.difficulty||0)-(weapon==='leve'?1:0)-dazedBonus+")
s=rep(s,"custoBase:damageEffort?((effort?2*damageEffort:3+2*(damageEffort-1))+(stage===1?damageEffort:0)):0}", "custoBase:(ab?.costAmount||0)+(damageEffort?((effort?2*damageEffort:3+2*(damageEffort-1))+(stage===1?damageEffort:0)):0)}")
s=rep(s,"+bonus+3*damageEffort+(h.abilities?.includes('glaive-guerreiro-capaz')?1:0)-f.armor)", "+bonus+3*damageEffort+(move?.damage||0)+(h.abilities?.includes('glaive-guerreiro-capaz')?1:0)-f.armor)")
s=rep(s,"f.hp=Math.max(0,f.hp-damage);const effectChosen=", "f.hp=Math.max(0,f.hp-damage);if(success&&move?.dazed&&f.hp>0){f.effects??={};f.effects.dazed=1;}const effectChosen=")
s=rep(s,"return {foeId,foe:f.name,die:roll,success,cost,damage,remaining:f.hp,weaponId:g?.id||null,effectChosen,", "return {foeId,foe:f.name,die:roll,success,cost,damage,remaining:f.hp,weaponId:g?.id||null,effectChosen,...(ab?{abilityId:ab.id,name:ab.name,stat,source:ab.source,applied:{effectType:'martial',damage,remaining:f.hp,dazed:!!(success&&move.dazed&&f.hp>0)}}:{}),")
s=rep(s,"?'massacre':'manual'}", "?'massacre':martialMoves[ab.id]?'martial':'manual'}")
s=rep(s,"effort=0,mode='force',adjudication=null}={}){\n return direct(s,a,'capacidade'", "effort=0,damageEffort=0,mode='force',adjudication=null}={}){\n const ab=Catalog?.findAbility(abilityId);if(abilityMode(ab)==='martial'){const old=duplicate(s,a);if(old)return {state:s,event:old,reused:true};const h=actor(s,a.actor);return combatAttack(s,a,{foeId:targetId,stat:ab.costStat,weapon:'desarmado',useEquipped:!!h.equippedWeapon,training,assets,effort,damageEffort,die,abilityId});}\n return direct(s,a,'capacidade'")
# Other rule previews are authoritative against the saved clock, never a stale supplied hour.
s=rep(s,'quoteWithProvenance(h,a.task,a.hours??0);return {valid:true','quoteWithProvenance(h,a.task,s.world?.hours??a.hours??0);return {valid:true')
s=rep(s,'return quoteWithProvenance(h,a.task,a.hours??0)}','return quoteWithProvenance(h,a.task,s.world?.hours??a.hours??0)}')
# Expose explicit unarmed attacks while leaving the legacy manual weapon selector available.
v=rep(v,"[['leve','Leve (2)'],['media','Média (4)'],['pesada','Pesada (6)']]", "[['desarmado','Desarmado (pela ficha)'],['leve','Leve (2)'],['media','Média (4)'],['pesada','Pesada (6)']]")
v=rep(v,"  else {const description=prompt('Efeito ainda não automatizado.","  else if(impl==='martial'){if(!c||!targetId)throw Error('Inicie um encontro e selecione o adversário.');}\n  else {const description=prompt('Efeito ainda não automatizado.")
v=rep(v,"effort:Number(get('combat-effort')?.value||0)};\n  if(!confirm('Usar '", "effort:Number(get('combat-effort')?.value||0),damageEffort:impl==='martial'?Number(get('combat-damage-effort')?.value||0):0};\n  if(!confirm('Usar '")
e.write_text(s);u.write_text(v)
