from pathlib import Path
import sys
r=Path(sys.argv[1]);e=r/'engine.js';u=r/'ui.js';s=e.read_text();v=u.read_text()
def rep(s,a,b):
 if s.count(a)!=1:raise ValueError((s.count(a),a[:100]))
 return s.replace(a,b)
s=rep(s,"function recoveryQuote(h){hero(h);let used=int(h.recoveryUsed??0,0,3,'Etapa de recuperação');return {etapa:used+1,...recoverySteps[used],", "function recoveryQuote(h){hero(h);let used=int(h.recoveryUsed??0,0,3,'Etapa de recuperação');const quick=used===1&&ownedAbilities(h).some(a=>['glaive-co1-quick-recovery','jack-co1-quick-recovery'].includes(a.id));return {etapa:used+1,...(quick?recoverySteps[0]:recoverySteps[used]),")
s=rep(s,"let q=recoveryQuote(h);int(die,1,6,'D6');", "let q=recoveryQuote(h),c=n.combat?.active?combatTurn(n,a):null;if(c)need(q.acoes===1&&damageStage(h)<2,'Esta recuperação exige tempo fora do combate ou o herói não pode agir');int(die,1,6,'D6');")
s=rep(s,"h.recoveryUsed=q.etapa%4;return {die,available,allocation,etapa:q.etapa,minutos:q.minutos,acoes:q.acoes}", "h.recoveryUsed=q.etapa%4;if(c)advance(n);return {die,available,allocation,etapa:q.etapa,minutos:q.minutos,acoes:q.acoes,combatAction:!!c}")
s=rep(s,"steps=Math.max(0,base+condition.steps-skill-assets-effort)","steps=Math.max(0,base+condition.steps-skill-assets-effort-(assets>0&&ownedAbilities(h).some(a=>a.id==='jack-co1-exploit-advantage')?1:0))")
s=rep(s,"-3*(x.skills?.iniciativa??0))?before:after)","-3*resolveSkillForTask(x,'iniciativa',n.world?.hours??0).rank)?before:after)")
s=rep(s,"let assetBonus=0;if(cat==='defesa_velocidade'", "const granted=ownedAbilities(h).find(a=>a.id==='jack-co1-preternatural-senses'&&cat==='iniciativa'||a.id==='jack-co1-sabotage'&&['numenera','abrir fechaduras','sabotagem','arrombar fechaduras'].includes(cat)||a.id==='jack-co1-rope-trick'&&['corda','tarefas com corda'].includes(cat));if(granted&&rank<1){rank=1;sources.push({source:'capacidade',label:granted.name,delta:1})}let assetBonus=0;if(cat==='defesa_velocidade'")
# UI recovery inside combat is a real turn action, not a rest during the enemy turn.
v=rep(v,"const locked=!!s.pending||!!s.combat?.active||C.damageStage(h)===3||!s.present.includes(h.id)||!!w.intrusionDraft;", "const c=s.combat?.active?s.combat:null;const locked=!!s.pending||!!c&&(c.order[c.index]!==h.id||q.acoes!==1||!!c.pendingSpecial||C.damageStage(h)>=2)||C.damageStage(h)===3||!s.present.includes(h.id)||!!w.intrusionDraft;")
v=rep(v," if(c.pendingSpecial){const p=c.pendingSpecial", " if(w.recoveryDraft){const recovering=s.heroes.find(h=>h.id===w.recoveryDraft.actor);return '<section><h1>Recuperação em combate</h1>'+recoveryPanel(recovering)+'</section>'}\n if(c.pendingSpecial){const p=c.pendingSpecial")
v=rep(v,"+combatItems(h,blocked)+'<div class=\"row\">'", "+combatItems(h,blocked)+'<details><summary>Recuperação no turno</summary>'+recoveryPanel(h)+'</details><div class=\"row\">'")
v=rep(v,"&&!a.startsWith('combat-eff-')&&!['combat-attack'", "&&!a.startsWith('combat-eff-')&&!a.startsWith('recover-start-')&&a!=='recover-confirm'&&!['combat-attack'")
v=rep(v,"const q=C.recoveryQuote(h);if(!Object.values(q.deficits).some(Boolean))", "const q=C.recoveryQuote(h);if(s.combat?.active&&(s.combat.order[s.combat.index]!==h.id||q.acoes!==1||C.damageStage(h)>=2||s.combat.pendingSpecial))throw Error('Esta recuperação não está disponível no turno atual.');if(!Object.values(q.deficits).some(Boolean))")
e.write_text(s);u.write_text(v)
