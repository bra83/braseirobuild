from test_origin import boot
from playwright.sync_api import sync_playwright
import os
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ.get('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox']);page=b.new_page(viewport={'width':393,'height':850});errors=[];page.on('pageerror',lambda e:errors.append(str(e)));page.on('dialog',lambda d:d.accept());boot(page)
 page.locator('#name').fill('Ari');page.locator('[data-act=start]').click();page.wait_for_function('!!s',timeout=5000)
 # Tiny local maps isolate regional state mechanics; no licensed map replaced.
 page.evaluate('''()=>{window.qaAtlas=id=>({format:'braseiro-atlas-v1',id,name:'Região '+id,hexMiles:25,start:'0,0',hexes:[{q:0,r:0,name:'Marco '+id,terrain:'terra',hours:8,passable:true,pois:[]}]});}''')
 print('start a',flush=True);page.evaluate("async()=>await startAtlas(qaAtlas('a'))");print('started a',flush=True)
 page.evaluate('''()=>{const n=clone(s),w=world(n);const c=document.createElement('canvas');c.width=c.height=16;c.getContext('2d').fillRect(0,0,16,16);window.qaPic=c.toDataURL('image/jpeg');setSceneArt(w,n,qaPic);w.npcPortraits={'scene-npc-qa':qaPic};w.sceneNpcs=[{id:'scene-npc-qa',name:'Vara',role:'Guia',description:'Capa',active:true,location:MasterKernel.sceneKey(n,w)}];w.geminiCastVoices={heroi:'Charon'};w.story.mark=true;n.resources.foo=2;n.flags.bar=true;w.line='Texto persistente';commit(n);window.qaMission=s.mission;}''')
 print('start a',flush=True);page.evaluate("async()=>await startAtlas(qaAtlas('a'))");print('started a',flush=True)
 assert page.evaluate("s.mission===qaMission && currentSceneArt(world())===qaPic && world().line==='Texto persistente' && s.resources.foo===2")
 print('start b',flush=True);page.evaluate("async()=>await startAtlas(qaAtlas('b'))");print('started b',flush=True)
 assert page.evaluate("!currentSceneArt(world()) && !MasterKernel.presentNpcs(s,world()).some(n=>n.id==='scene-npc-qa') && world().geminiCastVoices.heroi==='Charon'")
 print('save',flush=True);items=page.evaluate('qaSavedItems');print('saved',flush=True);mission=page.evaluate('qaMission');pic=page.evaluate('qaPic');page.close();page=b.new_page(viewport={'width':393,'height':850});page.on('pageerror',lambda e:errors.append(str(e)));page.on('dialog',lambda d:d.accept());print('reload',flush=True);boot(page,items=items);print('reloaded',flush=True);page.wait_for_function('!!s',timeout=5000)
 print("map",flush=True);page.evaluate("openTableScreen('Mapa')");print("map open",flush=True);page.locator('article',has_text='Região a').locator('[data-act^=atlas-return-]').click(timeout=5000);page.wait_for_function("world().atlasData.id==='a'",timeout=5000)
 assert page.evaluate('s.mission')==mission
 assert page.evaluate('currentSceneArt(world())')==pic
 assert page.evaluate("MasterKernel.presentNpcs(s,world()).find(n=>n.id==='scene-npc-qa').portrait")==pic
 assert page.evaluate("world().story.mark && s.resources.foo===2 && s.flags.bar && world().line==='Texto persistente' && world().geminiCastVoices.heroi==='Charon'")
 assert not errors,errors
 b.close()
 print('PASS: região reaberta, ida/volta após recarregar, retrato e imagem preservados no escopo original, voz e estado de campanha intactos')
