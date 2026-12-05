#!/usr/bin/env python3
from pathlib import Path
import sys
r=Path(sys.argv[1]);e=r/'engine.js';u=r/'ui.js';p=r/'parity-ui.js';q=r/'parity-core.js';d=r/'physical-dice.js';s=e.read_text();v=u.read_text();w=p.read_text();c=q.read_text();f=d.read_text()
def rep(s,a,b):
 assert s.count(a)==1,(a[:100],s.count(a));return s.replace(a,b)
# User-configured tone is speech metadata, never read aloud or emulated by speeding up playback.
c=rep(c,'pitch:1}}','pitch:Math.max(.5,Math.min(1.5,Number.isFinite(+raw.pitch)?+raw.pitch:1))}}')
c=rep(c,"style:clean(cfg.profile+' '+cfg.style+dir,600)","style:clean((cfg.pitch<.85?'Tom mais grave. ':cfg.pitch>1.15?'Tom mais agudo. ':'Tom vocal natural. ')+cfg.profile+' '+cfg.style+dir,600)")
w=rep(w,"<label>Velocidade de reprodução<input", "<label>Tom da voz (grave → agudo; metadado Gemini 3.8)<input id=\"rc11-pitch\" type=\"range\" min=\".5\" max=\"1.5\" step=\".1\" value=\"'+current.pitch+'\" oninput=\"this.nextElementSibling.textContent=this.value\"><output>'+current.pitch+'</output></label><label>Velocidade de reprodução<input")
w=rep(w,"rate:get('rc8-rate').value});", "rate:get('rc8-rate').value,pitch:get('rc11-pitch').value});")
w=rep(w,"hush=function(){stopCloud();oldHush()};", "hush=function(){stopCloud();oldHush()};window.onBraseiroPause=()=>hush();document.addEventListener('visibilitychange',()=>{if(document.hidden)hush()});")
# Keep current request visible after launching Gemini and after clipboard export.
w=rep(w,"AndroidParity.sharePrompt(prompt);closeDialog();status(", "AndroidParity.sharePrompt(prompt);closeDialog();render();status(")
w=rep(w,"status('Prompt copiado; destino registrado.');closeDialog()", "status('Prompt copiado; destino registrado.');closeDialog();render()")
w=rep(w,"AndroidMedia.importImage('rc8-target');closeDialog()", "AndroidMedia.importImage('rc8-target');closeDialog();render()")
w=rep(w,"if(obj.sharedId)window.AndroidParity?.ackSharedImage?.(obj.sharedId);try{window.AndroidMedia?.consumePendingSharedImage?.()}catch(_){}", "if(obj.sharedId){window.AndroidParity?.ackSharedImage?.(obj.sharedId);return}try{window.AndroidMedia?.consumePendingSharedImage?.()}catch(_){}")
w=rep(w,"status('Há uma imagem aguardando confirmação. A nova imagem compartilhada permanece na fila nativa.');return", "status(kind==='shared'?'Há uma imagem aguardando confirmação. A nova imagem compartilhada permanece na fila nativa.':'Conclua a imagem anterior e importe novamente.');return")
v=rep(v,"function setSceneArt(w,state,data){w.sceneImagesScoped??={};w.sceneImagesScoped[scopedSceneKey(state,w)]=data;}","function setSceneArt(w,state,data){w.sceneImageScopeVersion=1;w.sceneImagesScoped??={};w.sceneImagesScoped[scopedSceneKey(state,w)]=data;}")
v=rep(v,"if(legacy)setSceneArt(w,state,legacy);return true;", "if(legacy&&!currentSceneArt(w,state)){setSceneArt(w,state,legacy);delete w.sceneImages[state.scene]}return true;")
# Avoid auto fallback speech repeating an interrupted stream. Preserve actual mechanics and offer explicit replay.
v=rep(v,"const baseBody={systemInstruction:{parts:[{text:instruction}]},contents:[{role:'user',parts:[{text:JSON.stringify(payload)}]}],generationConfig:{responseMimeType:chat||narrative?'text/plain':'application/json'}};", "const baseBody={systemInstruction:{parts:[{text:instruction}]},contents:[{role:'user',parts:[{text:JSON.stringify(payload)}]}],generationConfig:{responseMimeType:chat||narrative?'text/plain':'application/json',...(isModel38Text(requestedModel)?{thinkingConfig:{thinkingLevel:'LOW'}}:{})}};let sawNarrative=false;")
v=rep(v,"if(ev.kind==='partial'){\n      const full=String(ev.text||''),delta=full.slice(emittedLen);emittedLen=full.length;", "if(ev.kind==='partial'){\n      const full=String(ev.text||''),delta=full.slice(emittedLen);emittedLen=full.length;if(narrative&&delta.trim())sawNarrative=true;")
v=rep(v,"if(narrative){emitted=true;liveNarration=", "if(narrative){emitted=true;sawNarrative=true;liveNarration=")
v=rep(v,"throw finalErr;\n }finally{clearTimeout(idleTimer)","finalErr.partialNarrative=sawNarrative;throw finalErr;\n }finally{clearTimeout(idleTimer)")
v=rep(v,"if(world().auto&&err.message!=='Resposta cancelada.')speak(committedText,world());", "if(world().auto&&!err.partialNarrative&&err.message!=='Resposta cancelada.')speak(committedText,world());")
v=rep(v,"rules:RulesLibrary.search(input,4).map(e=>({title:e.title,summary:e.summary,source:RulesLibrary.cite(e)}))", "rules:globalThis.NumeneraLocalRules?.context(input)||RulesLibrary.search(input,4).map(e=>({title:e.title,summary:e.summary,source:RulesLibrary.cite(e)}))")
w=rep(w,"const offlineRows=OfflineContent.catalog(C,RulesCatalog,RulesLibrary,Adventures);", "const offlineRows=OfflineContent.catalog(C,RulesCatalog,RulesLibrary,Adventures);window.NumeneraLocalRules=Object.freeze({context:input=>OfflineContent.search(offlineRows,String(input), '',6).map(({title,summary,source,referenceOnly})=>({title,summary,source,referenceOnly:!!referenceOnly}))});")
# Physical native cancellation on timeout; ensure actual actor appears on dice UI.
f=rep(f,"const timer=setTimeout(()=>finish(Error('Mesa física não concluiu. Nenhuma ação confirmada.')),40000);", "const timer=setTimeout(()=>{finish(Error('Mesa física não concluiu. Nenhuma ação confirmada.'));try{window.AndroidDice?.cancel?.(reqId)}catch(_){}},40000);")
v=rep(v,"async function rollPhysical(sides){", "async function rollPhysical(sides,actorId=hero()?.id){")
v=rep(v,"actorName:hero()?.nome||''", "actorName:s?.heroes.find(h=>h.id===actorId)?.nome||''")
v=rep(v,"const first=await rollPhysical(sides);stable();", "const first=await rollPhysical(sides,actor);stable();")
v=rep(v,"try{die=await rollPhysical(sides)}catch(err)", "try{die=await rollPhysical(sides,actor)}catch(err)")
# Retain terrain editor visibility after each explicit change.
w=rep(w,"<details><summary>Terreno tático</summary>", "<details'+(terrainMode==='off'?'':' open')+'><summary>Terreno tático</summary>")
u.write_text(v);p.write_text(w);q.write_text(c);d.write_text(f)
