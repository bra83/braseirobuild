#!/usr/bin/env python3
"""Apply transactional d20 XP decisions to the exact RC8/RC9 WebView assets."""
from pathlib import Path
import sys
root=Path(sys.argv[1])
def replace(s,a,b):
 if s.count(a)!=1:raise ValueError('Âncora divergente: '+a[:100])
 return s.replace(a,b)
html=(root/'index.html').read_text()
html=replace(html,'<script src="ui.js"></script>','<script src="xp-roll.js"></script><script src="ui.js"></script>')
s=(root/'ui.js').read_text()
s=replace(s,'let physicalRollPending=false;','let physicalRollPending=false,xpDecisionPending=false;')
s=replace(s,'async function physicalAction(execute){const preview=execute(1);if(preview.event.die===null)return preview;return execute(await die20())}',"""function xpChoice(best,eligible){
 if(!eligible.length)return Promise.resolve(null);
 const d=document.createElement('dialog');d.style.cssText='width:min(90vw,400px);max-height:80vh;overflow:auto;background:var(--surface,#19242a);color:var(--ink,#eee);border:1px solid var(--edge,#8b8260);border-radius:12px;padding:16px';
 const h=document.createElement('h2');h.textContent='Resultado do d20: '+best;d.append(h);
 const p=document.createElement('p');p.textContent='Confirme o resultado ou gaste 1 XP para rolar novamente. Será mantido o maior valor.';d.append(p);
 return new Promise(resolve=>{
  let done=false;
  const finish=id=>{if(done)return;done=true;d.remove();resolve(id)};
  function add(label,id){const b=document.createElement('button');b.type='button';b.textContent=label;b.style.cssText='display:block;width:100%;margin:8px 0;padding:12px';b.onclick=()=>finish(id);d.append(b)}
  add('Manter '+best,null);
  for(const h of eligible)add('Repetir com 1 XP de '+h.nome+' ('+h.xp+' disponíveis)',h.id);
  d.addEventListener('cancel',e=>{e.preventDefault();finish(null)});
  d.addEventListener('close',()=>finish(null));
  document.body.append(d);
  try{d.showModal()}catch(e){d.remove();const h=eligible[0];resolve(confirm('D20 '+best+'. Gastar 1 XP de '+h.nome+' para repetir?')?h.id:null)}
 });
}
async function physicalAction(execute){
 const base=s,rev=generation,preview=execute(1);
 if(preview.event.die===null)return preview;
 if(preview.reused)throw Error('Ação já confirmada.');
 const stable=()=>{if(s!==base||generation!==rev)throw Error('A cena mudou; rolagem descartada.')};
 const first=await die20();stable();
 const attempts=[];let selection=XpRoll.select(base,first,attempts);
 while(selection.best<20){
  const eligible=XpRoll.eligible(base,selection.spent).map(h=>({...h,xp:h.xp-(selection.spent[h.id]||0)})).sort((a,b)=>Number(b.id===preview.event.actor)-Number(a.id===preview.event.actor));
  if(!eligible.length)break;
  let payer;xpDecisionPending=true;
  try{payer=await xpChoice(selection.best,eligible)}finally{xpDecisionPending=false}
  stable();if(!payer)break;
  let die;try{die=await die20()}catch(err){if(s!==base||generation!==rev)throw err;status('Repetição cancelada; o resultado anterior permanece.');continue}
  stable();attempts.push({payer,die});selection=XpRoll.select(base,first,attempts);
 }
 stable();return XpRoll.settle(base,execute(selection.best),selection);
}""")
s=replace(s,'async function resolve(){let p=s.pending;if(!p)return;const die=p.quote?.automatico?1:await die20();\n let {state:n,event}=C.confirm(s,p,die),','async function resolve(){let p=s.pending;if(!p)return;\n let {state:n,event}=await physicalAction(die=>C.confirm(s,p,die)),')
s=replace(s,"+' '+btn('reroll-xp-'+h.id,'Repetir último d20 (1 XP)',h.xp<1)","")
a=s.index(" if(a.startsWith('reroll-xp-')){");b=s.index(" if(a==='combat-add-bestiary')",a)
s=s[:a]+" if(a.startsWith('reroll-xp-'))throw Error('A repetição com XP é decidida antes de confirmar a rolagem.');\n"+s[b:]
s=replace(s,"async function handle(a){if(physicalRollPending)","async function handle(a){if(xpDecisionPending)throw Error('Conclua a decisão de repetição por XP.');if(physicalRollPending)")
# Preserve exact audit info in the diary when the selected roll is published.
s=replace(s,'function publish(n,line,{silent=false}={}){const w=world(n);','function publish(n,line,{silent=false}={}){const xp=n.events.at(-1)?.xpRerolls;if(xp){line+=" · Repetição com XP: "+[xp.first,...xp.attempts.map(a=>a.die)].join(" → ")+"; mantido "+xp.kept+"."}const w=world(n);')
(root/'index.html').write_text(html)
(root/'ui.js').write_text(s)
