#!/usr/bin/env python3
"""Aplicar depois de rc9-calendar.py e rc9-xp.py aos assets da RC8."""
from pathlib import Path
import sys
root=Path(sys.argv[1]);u=root/'ui.js';x=root/'xp-roll.js'
s=u.read_text();t=x.read_text()
def rep(s,a,b):
 assert s.count(a)==1,(a[:100],s.count(a));return s.replace(a,b)
t=rep(t,"(spent[h.id]||0)","(Object.hasOwn(spent,h.id)?spent[h.id]:0)")
t=rep(t,"function settle(base,result,selection){\n const q=select(base,selection.first,selection.attempts);", "function settle(base,result,selection,sides=20,field='die'){\n const q=select(base,selection.first,selection.attempts,sides);")
t=rep(t,'result.event.die===q.best','result.event[field]===q.best')
t=rep(t,'e.xpRerolls={first:q.first','e.xpRerolls={sides,first:q.first')
t=rep(t,'const api={eligible,select,settle};', '''function settleBatch(base,result,selections){
 need(!result.reused&&result.state.id===base.id&&result.state.rev===base.rev+1&&result.event.campaign===base.id&&result.event.scene===base.scene&&result.event.mission===base.mission&&result.state.events.at(-1)?.id===result.event.id&&!base.events.some(e=>e.id===result.event.id),'Resultado de iniciativa obsoleto.');
 const n=JSON.parse(JSON.stringify(result.state)),e=n.events.at(-1),used=Object.create(null),audit=[];
 for(const {actor,selection} of selections){
  need(!audit.some(x=>x.actor===actor)&&e.initiative?.[actor]===selection.best,'Iniciativa divergente.');
  const available=JSON.parse(JSON.stringify(base));for(const h of available.heroes)h.xp-=used[h.id]||0;
  const q=select(available,selection.first,selection.attempts);audit.push({actor,...q});
  for(const [id,cost] of Object.entries(q.spent))used[id]=(used[id]||0)+cost;
 }
 for(const [id,cost] of Object.entries(used)){const h=n.heroes.find(x=>x.id===id);need(h&&h.xp>=cost,'XP insuficiente.');h.xp-=cost;}
 if(Object.keys(used).length)e.xpInitiative=audit;
 return {...result,state:n,event:e};
}
const api={eligible,select,settle,settleBatch};''')
s=rep(s,'function xpChoice(best,eligible){','function xpChoice(best,eligible,sides=20){')
s=rep(s,"'Resultado do d20: '+best","'Resultado do d'+sides+': '+best")
s=rep(s,"'D20 '+best+'. Gastar 1 XP de '","'D'+sides+' '+best+'. Gastar 1 XP de '")
a=s.index('async function physicalAction(execute){');b=s.index('let combatDraftFoes=[];',a)
s=s[:a]+'''async function choosePhysical(sides=20,actor=hero().id,available=s){
 const base=s,rev=generation;
 const stable=()=>{if(s!==base||generation!==rev)throw Error('A cena mudou; rolagem descartada.')};
 const first=await rollPhysical(sides);stable();let keptFaces=PhysicalDice.lastResult?.physicalFaces||[];
 const attempts=[];let selection=XpRoll.select(available,first,attempts,sides);
 while(selection.best<sides){
  const eligible=XpRoll.eligible(available,selection.spent).map(h=>({...h,xp:h.xp-(Object.hasOwn(selection.spent,h.id)?selection.spent[h.id]:0)})).sort((a,b)=>Number(b.id===actor)-Number(a.id===actor));
  if(!eligible.length)break;
  let payer;xpDecisionPending=true;
  try{payer=await xpChoice(selection.best,eligible,sides)}finally{xpDecisionPending=false}
  stable();if(!payer)break;
  let die;try{die=await rollPhysical(sides)}catch(err){stable();status('Repetição cancelada; o resultado anterior permanece.');continue}
  stable();if(die>selection.best)keptFaces=PhysicalDice.lastResult?.physicalFaces||[];attempts.push({payer,die});selection=XpRoll.select(available,first,attempts,sides);
 }
 stable();return {...selection,physicalFaces:keptFaces};
}
async function physicalAction(execute){
 const base=s,preview=execute(1);if(preview.event.die===null)return preview;
 if(preview.reused)throw Error('Ação já confirmada.');
 const selection=await choosePhysical(20,preview.event.actor);return XpRoll.settle(base,execute(selection.best),selection);
}
async function physicalInitiative(){const base=s,available=clone(base),entries=[],selections=[];for(const h of base.heroes.filter(h=>base.present.includes(h.id)&&C.damageStage(h)<3)){
 const selection=await choosePhysical(20,h.id,available);entries.push([h.id,selection.best]);selections.push({actor:h.id,selection});for(const [id,cost] of Object.entries(selection.spent))available.heroes.find(x=>x.id===id).xp-=cost;
 }return {initiative:Object.fromEntries(entries),selections};}
'''+s[b:]
s=rep(s,'const roll=await rollPhysical(sides);\n  const r=C.useArtifact(s,artAction,itemId,roll);','const selection=await choosePhysical(sides,hid),roll=selection.best;\n  const r=XpRoll.settle(s,C.useArtifact(s,artAction,itemId,roll),selection,sides,\'depletionRoll\');')
assert s.count('const initiative=await physicalInitiative();')==2
s=s.replace('const initiative=await physicalInitiative();','const {initiative,selections}=await physicalInitiative();')
s=rep(s,"const r=C.combatStart(s,action(),{foes,initiative,tactical:get('combat-tactical').checked,tactical2d:!!get('combat-tactical-2d')?.checked});","const r=XpRoll.settleBatch(s,C.combatStart(s,action(),{foes,initiative,tactical:get('combat-tactical').checked,tactical2d:!!get('combat-tactical-2d')?.checked}),selections);")
s=rep(s,"const r=C.combatStart(s,action(),{foes,initiative,tactical:true,tactical2d:true});","const r=XpRoll.settleBatch(s,C.combatStart(s,action(),{foes,initiative,tactical:true,tactical2d:true}),selections);")
s=rep(s,'const die=await rollPhysical(6),n=clone(s);\n  world(n).recoveryDraft={actor,die,id:uid(),mission:s.mission,scene:s.scene,rev:s.rev};','const selection=await choosePhysical(6,actor),die=selection.best,n=clone(s);\n  world(n).recoveryDraft={actor,die,selection,id:uid(),mission:s.mission,scene:s.scene,rev:s.rev};')
s=rep(s,"const r=C.recover(s,{...N.action(s,p.id,p.actor),mission:p.mission,scene:p.scene,rev:p.rev},{die:p.die,distribution,elapsedMinutes:q.minutos,actions:q.acoes});","let r=C.recover(s,{...N.action(s,p.id,p.actor),mission:p.mission,scene:p.scene,rev:p.rev},{die:p.die,distribution,elapsedMinutes:q.minutos,actions:q.acoes});if(p.selection)r=XpRoll.settle(s,r,p.selection,6);")
# A RC5 de referência não exibe as faces do d100; a RC8 exibe.
if 'const val=await rollPhysical(sides);\n  const res=PhysicalDice.lastResult;' in s:
 s=rep(s,'const val=await rollPhysical(sides);\n  const res=PhysicalDice.lastResult;', 'const selection=await choosePhysical(sides),val=selection.best;\n  const res=selection;')
 s=rep(s,"note(hero().nome+' rola d'+sides+' manual: '+val+pct+'.');return;", "const r=C.note(s,action(),'Rolagem manual');r.event.die=val;const settled=XpRoll.settle(s,r,selection,sides);publish(settled.state,hero().nome+' rola d'+sides+' manual: '+val+pct+'.');return;")
else:
 s=rep(s,"const val=await rollPhysical(sides);\n  note(hero().nome+' rola d'+sides+' manual: '+val+'.');return;", "const selection=await choosePhysical(sides),val=selection.best;const r=C.note(s,action(),'Rolagem manual');r.event.die=val;const settled=XpRoll.settle(s,r,selection,sides);publish(settled.state,hero().nome+' rola d'+sides+' manual: '+val+'.');return;")
s=rep(s,'const xp=n.events.at(-1)?.xpRerolls;if(xp)',"const xi=n.events.at(-1)?.xpInitiative;if(xi)line+=' · Iniciativa: '+xi.filter(x=>x.attempts.length).map(x=>x.actor+' '+x.first+' → '+x.best).join('; ')+'.';const xp=n.events.at(-1)?.xpRerolls;if(xp)")
e=root/'engine.js';v=e.read_text();v=rep(v,"if(rd)int(rd.die,1,6,'D6');","if(rd){int(rd.die,1,6,'D6');if(rd.selection){const q=rd.selection;need(q.best===rd.die&&Array.isArray(q.attempts)&&q.attempts.length<=1000,'Repetição de recuperação inválida');}}")
x.write_text(t);u.write_text(s);e.write_text(v)
