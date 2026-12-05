from pathlib import Path
import sys
root=Path(sys.argv[1]);u=root/'ui.js';e=root/'engine.js';s=u.read_text();v=e.read_text()
def rep(s,a,b,n=1):
 if s.count(a)!=n:raise ValueError((a[:130],s.count(a)))
 return s.replace(a,b)
# Preserve the original mission identity on a regional return: scene keys depend on it.
s=rep(s,"castVoices:clone(old.castVoices||{}),dicePalette:","castVoices:clone(old.castVoices||{}),geminiCastVoices:clone(old.geminiCastVoices||{}),dicePalette:")
s=rep(s,"scene:s.scene,npcPortraits:clone(old.npcPortraits||{})", "scene:s.scene,mission:s.mission,side:old.side||'oeste',sceneImageScopeVersion:1,sceneImagesScoped:clone(old.sceneImagesScoped||{}),sceneNpcs:clone(old.sceneNpcs||[]),npcPortraits:clone(old.npcPortraits||{}),story:clone(old.story||{}),resources:clone(s.resources),flags:clone(s.flags),line:old.line||''")
s=rep(s," let n=C.newMission(s,'atlas-'+uid(),'atlas-inicio',expeditionMembers()),old=world();\n n.world={...expeditionPreferences(old),...entry};\n if(old.atlasData&&sameAtlas(old.atlasData,atlasReference(raw))){Object.assign(n.world,{pos:old.pos,visited:clone(old.visited),discoveredPois:clone(old.discoveredPois||[]),miles:old.miles,living:clone(old.living),terrainOverrides:clone(old.terrainOverrides||{}),fogOfWar:old.fogOfWar});n.scene=s.scene;}"," let old=world();\n const same=old.atlasData&&sameAtlas(old.atlasData,atlasReference(raw));\n let n=same?clone(s):C.newMission(s,'atlas-'+uid(),'atlas-inicio',expeditionMembers());\n if(!same)n.world={...expeditionPreferences(old),...entry};\n if(same){n.world.atlasData=entry.atlasData;}")
s=rep(s,"const {scene,...regional}=reg;Object.assign(n.world,regional,{hours:old.hours});n.scene=scene;", "const {scene,mission,resources,flags,...regional}=reg;Object.assign(n.world,regional,{hours:old.hours});n.scene=scene;if(mission)n.mission=mission;if(resources)n.resources=resources;if(flags)n.flags=flags;")
s=rep(s,"pick=destination;tab='Cena';atlasPackage=null;let r=C.note(n,N.action(n,uid()),'Nova expedição cartográfica');await publishScene(r.state,intro(n.world,n),{intent:'Abertura da expedição',opening:true});", "pick=destination;tab='Cena';atlasPackage=null;const resumed=!!n.world.line;let r=C.note(n,N.action(n,uid()),resumed?'Retomada da expedição':'Nova expedição cartográfica');if(resumed){publish(r.state,n.world.line,{silent:true});status('Expedição retomada; cena e imagens preservadas.');}else await publishScene(r.state,intro(n.world,n),{intent:'Abertura da expedição',opening:true});")
s=rep(s,"if(r.living.pending.length||typeof r.scene!=='string'||!r.scene)throw Error('Região arquivada inválida.');", "if(r.living.pending.length||typeof r.scene!=='string'||!r.scene||(r.mission!==undefined&&!/^[a-zA-Z0-9_-]{1,100}$/.test(r.mission)))throw Error('Região arquivada inválida.');")
# A task's canonical category must be resolved identically in preview, validation and commit.
v=rep(v,'let q=quote(h,a.task,s.world?.hours??0);','let q=quoteWithProvenance(h,a.task,s.world?.hours??0);')
v=rep(v,'q=quote(h,p.task,n.world?.hours??0);','q=quoteWithProvenance(h,p.task,n.world?.hours??0);')
v=rep(v,'let q=quote(actor(s,s.pending.actor),s.pending.task,s.world?.hours??0);','let q=quoteWithProvenance(actor(s,s.pending.actor),s.pending.task,s.world?.hours??0);')
v=rep(v,'const recursos=Math.min(2,(task.recursos??0)+sk.assetBonus);',"const recursos=Math.min(2,int(task.recursos??0,0,2,'Recursos')+sk.assetBonus);")
# A debilitated PC with an empty Speed Pool cannot move (corebook p.94).
v=rep(v,"need(stage<2||distance<=3,'Debilitado só pode mover distância imediata');","need(stage<2||h.reservas.velocidade.atual>0&&distance<=3,'Debilitado só pode mover distância imediata com Velocidade disponível');")
# Actual player skill should be used by remote tests; scripted scene-specific overrides remain explicit.
s=rep(s,"function prepare(description,stat,difficulty,training=0,kind='custom',outcomes=null)","function prepare(description,stat,difficulty,training=null,kind='custom',outcomes=null)")
s=rep(s,"task:{stat,dificuldade:difficulty,pericia:training,recursos:assisted?1:0,esforco:0}","task:{stat,dificuldade:difficulty,...(training===null?{taskCategory:description}:{pericia:training}),recursos:assisted?1:0,esforco:0}")
s=rep(s,"prepare(result.description,statNorm,diffNorm,0,'custom'", "prepare(result.description,statNorm,diffNorm,null,'custom'")
s=rep(s,"prepare(description,'intelecto',difficulty,0,a,", "prepare(description,'intelecto',difficulty,null,a,")
u.write_text(s);e.write_text(v)
