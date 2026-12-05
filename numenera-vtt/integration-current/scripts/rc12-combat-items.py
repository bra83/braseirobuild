from pathlib import Path
import sys
r=Path(sys.argv[1]); e=r/'engine.js'; u=r/'ui.js'; s=e.read_text(); v=u.read_text()
def rep(s,a,b):
 if s.count(a)!=1:raise ValueError((a[:100],s.count(a)))
 return s.replace(a,b)
s=rep(s,"function useCypher(s,a,itemId,{level,stat,adjudication}={}){return direct(s,a,'cifra',(n,h)=>{let i=", "function useCypher(s,a,itemId,{level,stat,adjudication}={}){return direct(s,a,'cifra',(n,h)=>{need(damageStage(h)<2,'Personagem não pode ativar cifras neste estado');const c=n.combat?.active?combatTurn(n,a):null;if(!c)gearIdle(n,h);let i=")
s=rep(s,"let p=h.reservas[stat],before=p.atual;healed=Math.min(level,p.max-p.atual);p.atual+=healed;if(before===0&&healed>0)h.damageStage=Math.max(0,(h.damageStage??1)-1);", "let p=h.reservas[stat],before=p.atual,stage=damageStage(h);healed=Math.min(level,p.max-p.atual);p.atual+=healed;if(before===0&&healed>0)h.damageStage=Math.max(0,stage-1);")
s=rep(s,"i.quantidade--;h.inventario=h.inventario.filter(i=>i.quantidade>0);return {item:itemId,nome:q.name||i.nome", "i.quantidade--;h.inventario=h.inventario.filter(i=>i.quantidade>0);if(c)advance(n);return {item:itemId,nome:q.name||i.nome,combatAction:!!c")
s=rep(s,"function useArtifact(s,a,itemId,depletionDie,{level,adjudication}={}){return direct(s,a,'artefato',(n,h)=>{let i=", "function useArtifact(s,a,itemId,depletionDie,{level,adjudication}={}){return direct(s,a,'artefato',(n,h)=>{need(damageStage(h)<2,'Personagem não pode ativar artefatos neste estado');const c=n.combat?.active?combatTurn(n,a):null;if(!c)gearIdle(n,h);let i=")
s=rep(s,"const q=artifactUseQuote(h,itemId),day=Math.floor((n.world?.hours??0)/28);if(!q.legacy)", "const q=artifactUseQuote(h,itemId),day=Math.floor((n.world?.hours??0)/28);need(!c||!q.cadence||q.cadence==='use','Avaliação periódica de artefato é feita fora do combate');if(!q.legacy)")
s=rep(s,"return {item:itemId,nome:q.name||i.nome,efeito:q.legacy?", "if(c)advance(n);return {item:itemId,nome:q.name||i.nome,combatAction:!!c,efeito:q.legacy?")
v=rep(v,"!a.startsWith('use-ability-')&&!a.startsWith('combat-eff-')", "!a.startsWith('use-ability-')&&!/^use-(?:art-)?[a-zA-Z0-9_-]+~[a-zA-Z0-9_-]+$/.test(a)&&!a.startsWith('combat-eff-')")
v=rep(v,"+'</p>').join('')+'</div><div class=\"row\">'+btn('combat-negotiate'", "+'</p>').join('')+'</div>'+combatItems(h,blocked)+'<div class=\"row\">'+btn('combat-negotiate'")
v=rep(v,"function gearPanel(h){", """function combatItems(h,blocked){const items=h.inventario.filter(i=>['cifra','artefato'].includes(i.tipo));if(!items.length)return '';return '<details><summary>Cifras e artefatos · '+items.length+'</summary><p>Ativar consome a ação deste turno. Efeitos de referência exigem adjudicação.</p>'+items.map(i=>{const periodic=i.tipo==='artefato'&&['daily','addition'].includes(C.artifactUseQuote(h,i.id).cadence);return '<div class="row"><span>'+esc(i.nome)+' × '+i.quantidade+'</span>'+btn((i.tipo==='cifra'?'use-':'use-art-')+h.id+'~'+i.id,periodic?'Avaliar fora do combate':'Ativar',blocked||periodic||C.damageStage(h)>=2)+'</div>'}).join('')+'</details>'}
function checkItemActor(h){if(!s.present.includes(h.id)||C.damageStage(h)>=2)throw Error('Herói indisponível para ativar item.');if(s.combat?.active&&s.combat.order[s.combat.index]!==h.id)throw Error('Não é a vez deste herói.');}
function gearPanel(h){""")
v=rep(v,"const q=C.artifactUseQuote(h,itemId),artAction=N.action(s,uid(),hid);", "checkItemActor(h);const q=C.artifactUseQuote(h,itemId),artAction=N.action(s,uid(),hid);if(s.combat?.active&&['daily','addition'].includes(q.cadence))throw Error('Avalie este artefato fora do combate.');")
v=rep(v,"const q=C.cypherUseQuote(h,item),act=N.action(s,uid(),id);", "checkItemActor(h);const q=C.cypherUseQuote(h,item),act=N.action(s,uid(),id);")
e.write_text(s);u.write_text(v)
