#!/usr/bin/env python3
"""Apply the RC7 changes to a directory containing the exact RC6 assets.
This is source-level repair, not a substitute for recovering the RC6 Java project.
"""
from pathlib import Path
import sys, hashlib
p=Path(sys.argv[1])
expected={
'ui.js':('2d8bb8df155bf8b7d626236cc667e9ea18ad0dfca9bc4fa9ce2dc77c7fbaea3b','d1f6315c027597d3173a693aee911bd0e074560eb619f190456cffb5698da44c'),
'living-world.js':('a02a1c94050921e0f4efd1885e823d8baaf876e27bd9b7e9933ec4d18f81ae97','c328dd4c1c2b1ece9234c3d0dcc05971bbbf7a42e25e4b8360d07f00edc4f936'),
'physical-dice.js':('3451b2dfd29a20eb0c93829ca4844f3c4aeab7a932609a45c66b369bcd19a88b','cbd307bb0f14ff3784556cbfcb91579a95b83486860ffe01fc18cc0fa2ce86e0')}
for name,(base,_) in expected.items():
 if hashlib.sha256((p/name).read_bytes()).hexdigest()!=base: raise ValueError('Base divergente: '+name)
outputs={}
def replace(s,a,b):
 if s.count(a)!=1: raise ValueError('Âncora ambígua/ausente: '+a[:100])
 return s.replace(a,b)
f=p/'ui.js';s=f.read_text()
s=replace(s,'function startAtlas(raw,img=null){','async function startAtlas(raw,img=null){')
s=replace(s,"pick=destination;tab='Atlas';atlasPackage=null;let r=C.note(n,N.action(n,uid()),'Nova expedição cartográfica');publish(r.state,intro(n.world,n));","pick=destination;tab='Cena';atlasPackage=null;let r=C.note(n,N.action(n,uid()),'Nova expedição cartográfica');await publishScene(r.state,intro(n.world,n),{intent:'Abertura da expedição',opening:true});")
s=replace(s,'function note(line,mutate){let n=C.note(s,action(),line).state;if(mutate)mutate(world(n),n);publish(n,line)}', '''function note(line,mutate){let n=C.note(s,action(),line).state;if(mutate)mutate(world(n),n);publish(n,line)}
async function sceneNote(line,mutate){let n=C.note(s,action(),line).state;if(mutate)mutate(world(n),n);return publishScene(n,line,{intent:'Ação confirmada',arbitratedOutcome:line})}
async function publishScene(n,line,confirmed){
 if(hasConfiguredKey())return narrateConfirmed(n,line,{...confirmed,arbitratedOutcome:confirmed.arbitratedOutcome||line});
 publish(n,line);status('Narração local: configure a chave Gemini para narração remota.');
}''')
s=replace(s,'if(p.outcomes?.remoteNarration){await narrateConfirmed(n,narrate(line),{intent:p.description,result:{success:event.success,die:event.die,target:event.quote.alvo,cost:event.cost,stat:event.stat},arbitratedOutcome:line})}else publish(n,narrate(line))','await publishScene(n,narrate(line),{intent:p.description,result:{success:event.success,die:event.die,target:event.quote.alvo,cost:event.cost,stat:event.stat},arbitratedOutcome:line})')
s=replace(s,"const openingLine=intro(w,n);publish(C.note(n,N.action(n,uid()),openingLine).state,n.heroes[0].nome+', '+(openingLine.startsWith('Vocês ')?'v'+openingLine.slice(1):openingLine));return;","const openingLine=intro(w,n);await publishScene(C.note(n,N.action(n,uid()),openingLine).state,n.heroes[0].nome+', '+(openingLine.startsWith('Vocês ')?'v'+openingLine.slice(1):openingLine),{intent:'Abertura da aventura',opening:true});return;")
lines=s.splitlines(keepends=True)
for i,line in enumerate(lines):
 if ("note(" in line and ("if(a==='nav-" in line or "note(found.name" in line or "case 'ask':" in line or "case 'listen':" in line or "case 'finish':" in line)):
  lines[i]=line.replace('note(', 'await sceneNote(',1)
s=''.join(lines)
s=replace(s,"publish(r.state,hero().nome+' desprende a cifra do emissor e a guarda na mochila.');break", "await publishScene(r.state,hero().nome+' desprende a cifra do emissor e a guarda na mochila.',{intent:'Recolher a cifra'});break")
s=replace(s,"publish(n,narrate('vocês chegam a '+map.get(to).name+' após 25 milhas. '+intro(n.world)));break", "tab='Cena';await publishScene(n,narrate('vocês chegam a '+map.get(to).name+' após 25 milhas. '+intro(n.world,n)),{intent:'Viajar 25 milhas',destination:to});break")
s=replace(s,"publish(n,narrate('vocês chegam a '+to.name+' após 25 milhas. '+(nw.profile==='Imersivo'?intro(nw):'É '+time(nw)+'.')));break", "await publishScene(n,narrate('vocês chegam a '+to.name+' após 25 milhas. '+(nw.profile==='Imersivo'?intro(nw,n):'É '+time(nw)+'.')),{intent:'Viajar 25 milhas'});break")
s=replace(s,"publish(r.state,line);break}\n case 'export'", "await publishScene(r.state,line,{intent:'Abertura da nova aventura',opening:true});break}\n case 'export'")
for a,b in [("startAtlas(r.atlas);return","await startAtlas(r.atlas);return"),("startAtlas(e.atlas);return","await startAtlas(e.atlas);return"),("startAtlas(region.atlas,region);return","await startAtlas(region.atlas,region);return"),("startAtlas(region.atlas);break","await startAtlas(region.atlas);break"),("startAtlas(raw);return","await startAtlas(raw);return")]:s=replace(s,a,b)
s=replace(s,"+btn('voice','Ouvir Mestre')", "+btn('master-renarrate','Narrar com Gemini',busy||!!p||!hasConfiguredKey())+' '+btn('voice','Ouvir Mestre')")
s=replace(s,"case 'voice':speak(w.line||intro(w),w);break;", "case 'master-renarrate':{if(s.pending||s.combat?.active)throw Error('Conclua a decisão pendente.');const ev=s.events.at(-1);if(!ev||ev.mission!==s.mission)throw Error('Não há cena confirmada.');await renarrateCurrent(ev.id,ev.confirmedOutcome||w.line||intro(w),{intent:'Narrar a cena confirmada'});break}\n case 'voice':speak(w.line||intro(w),w);break;")
s=replace(s," const committedText=s.events.find(e=>e.id===eventId).text;", " return renarrateCurrent(eventId,fallback,confirmed);\n}\nasync function renarrateCurrent(eventId,fallback,confirmed){\n const committedText=s.events.find(e=>e.id===eventId).text;")
s=replace(s,"if(world().auto)speak(committedText,world());}","if(world().auto&&err.message!=='Resposta cancelada.')speak(committedText,world());}")
s=replace(s,"const t0=performance.now();\n const destLabel", "const t0=performance.now();lastMasterDiagnostic=null;\n const destLabel")
outputs[f.name]=s.encode()
f=p/'physical-dice.js';s=f.read_text();s=replace(s,"function cancel(){if(active){active.finish(new Error('Rolagem cancelada. Nenhuma ação confirmada.'));return true}return false}","function cancel(){if(active){const request=active;request.finish(new Error('Rolagem cancelada. Nenhuma ação confirmada.'));if(request.native)try{window.AndroidDice?.cancel?.(request.id)}catch(_){}return true}return false}")
s=replace(s,'if(sides===100&&Array.isArray(r.physicalFaces)){','if(sides===100){\n  if(!Array.isArray(r.physicalFaces))return null;')
s=replace(s,'active={id:reqId,finish};','active={id:reqId,finish,native:true};')
outputs[f.name]=s.encode()
f=p/'living-world.js';s=f.read_text();s=replace(s," if(l.expeditionStarted||[l.npcs,l.agenda,l.factions,l.history,l.pending].some(list=>list.length))return l;"," if(l.populationVersion===2||(!l.expeditionStarted&&[l.npcs,l.agenda,l.factions,l.history,l.pending].some(list=>list.length)))return l;")
s=replace(s,' for(const faction of CANONICAL_FACTIONS)', ' if(!state.expeditionStarted){\n for(const faction of CANONICAL_FACTIONS)')
s=replace(s,' state.expeditionStarted=true;\n return validate(state,map);',''' state.expeditionStarted=true;
 }
 // NPCs generated for the table, not canonical people. Public settlements only.
 const roles=['Guia de estrada','Mercadora de componentes','Artífice','Mensageira','Guardião local','Estudiosa de ruínas'];
 const names=['Neris','Tavren','Ivara','Oshen','Marel','Sovan','Leth','Aruni','Keral','Veyra','Daro','Tessan'];
 const used=new Set([...state.npcs,...state.factions,...state.agenda,...state.history].map(x=>x.id));
 const occupied=new Set(state.npcs.filter(x=>x.active).map(x=>x.hex));
 let count=0;
 for(const [key,h] of map){
  if(count>=48||state.npcs.length>=100||state.agenda.length>=200)break;
  if(h.passable===false||occupied.has(key)||!h.pois?.some(p=>p.public===true&&/cidade|capital|vila|aldeia|fortaleza|porto|povoado|assentamento/i.test(p.kind)))continue;
  const token=key.replace(/-/g,'m').replace(/,/g,'_'),npcId='regional-'+token,eventId='regional-rumor-'+token;
  if(used.has(npcId)||used.has(eventId))continue;
  const role=roles[count%roles.length],name=names[count%names.length]+' de '+h.name.slice(0,65);
  state.npcs.push({id:npcId,name,role,description:'NPC original da mesa. '+role+' em '+h.name.slice(0,120)+', acompanha notícias de viajantes e procura trabalho ou informações sobre o local.',hex:key,active:true});
  state.agenda.push({id:eventId,kind:'rumor',at:state.clock+6+(count%6)*4,hex:key,public:true,title:'Notícias de '+h.name.slice(0,100),description:name+' reúne relatos dos viajantes sobre mudanças nas rotas. Confirme os detalhes ao conversar.'});
  used.add(npcId);used.add(eventId);occupied.add(key);count++;
 }
 state.populationVersion=2;
 return validate(state,map);''')
outputs[f.name]=s.encode()
for name,data in outputs.items():
 if hashlib.sha256(data).hexdigest()!=expected[name][1]:raise ValueError('Saída divergente: '+name)
for name,data in outputs.items():(p/name).write_bytes(data)
print('RC7: três correções reproduzidas com SHA-256 idênticos.')
