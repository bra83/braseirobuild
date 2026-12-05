from pathlib import Path
import sys
r=Path(sys.argv[1]);e=r/'engine.js';u=r/'ui.js';s=e.read_text();v=u.read_text()
def rep(s,a,b):
 assert s.count(a)==1,(s.count(a),a[:80]);return s.replace(a,b)
s=rep(s,"amount:band==='reacao'?6:10}","amount:band==='reacao'?6:10,ignoreArmor:true}")
s=rep(s,"amount:3})});}}}","amount:3,ignoreArmor:true})});}}}")
s=rep(s,"if(band==='dano-permanente'){let stage=damageStage(h);", "if(band==='dano-permanente'){let stage=damageStage(h);if(h.equippedArmor&&h.reservas.velocidade.max<5){const p=h.reservas.velocidade;p.max+=h.armorSpeedLoss;p.atual=Math.min(p.max,p.atual+(h.armorHeld??0));r.armorRemoved=h.equippedArmor;h.equippedArmor=null;h.armorSpeedLoss=0;h.armorHeld=0;h.armorFraction=0;}")
# Mal-estar is not a penalty on the natural die used to award special effects, just on the comparison.
# Preserve condition-aware totals on UI, including the recovery preview.
assert v.count('draft.die+h.grau+(h.recoveryBonus||0)')==2
v=v.replace('draft.die+h.grau+(h.recoveryBonus||0)','Math.max(0,draft.die-C.riskEffect(h,world().hours).diePenalty+h.grau+(h.recoveryBonus||0))')
v=rep(v,"' + grau '+h.grau+' = '","' + grau '+h.grau+(C.riskEffect(h,world().hours).diePenalty?' − 1 (mal-estar)':'')+' = '")
# Display actual effective risk modifier when a prior condition is active.
v=rep(v,"die+' + '+r.event.modifier+' = '+r.event.total", "die+' + '+r.event.modifier+(r.event.adjustment?' '+r.event.adjustment:'')+(C.riskEffect(h,world().hours).diePenalty?' − 1 (mal-estar)':'')+' = '+r.event.total")
# Preserve the choice of exceptional stability adjustment in the UI; default is 0.
v=rep(v,"?btn('cypher-risk-'+h.id,'Avaliar risco diário (d100)',locked)","?'<label>Ajuste de estabilidade (opcional, do mestre)<input type=\"number\" id=\"riskadjust-'+h.id+'\" min=\"'+(-20*cyph.excess)+'\" max=\"0\" step=\"10\" value=\"0\"></label>'+btn('cypher-risk-'+h.id,'Avaliar risco diário (d100)',locked)")
v=rep(v,"C.cypherRisk(s,act,{die:1});const selection=", "const adjustment=Number(get('riskadjust-'+hid)?.value||0);C.cypherRisk(s,act,{die:1,adjustment});const selection=")
v=rep(v,"C.cypherRisk(s,act,{die}),selection", "C.cypherRisk(s,act,{die,adjustment}),selection")
e.write_text(s);u.write_text(v)
