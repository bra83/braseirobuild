from playwright.sync_api import sync_playwright
from test_origin import boot
import os
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ.get('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox']);page=b.new_page(viewport={'width':393,'height':850});errors=[];page.on('pageerror',lambda e:errors.append(str(e)));page.set_default_timeout(7000)
 boot(page,'''window.nativePending=[];window.nativeAcks=[];window.AndroidParity={peekSharedQueue:()=>JSON.stringify(nativePending),ackSharedImage:id=>{nativeAcks.push(id);nativePending=nativePending.filter(x=>x.sharedId!==id);return true;},sharePrompt:text=>window.sentPrompt=text};''')
 page.locator('#name').fill('Ari');page.locator('[data-act=start]').click();page.wait_for_function('!!s')
 page.evaluate('''()=>{const canvas=document.createElement('canvas');canvas.width=canvas.height=8;const ctx=canvas.getContext('2d');ctx.fillStyle='red';ctx.fillRect(0,0,8,8);window.testImage=canvas.toDataURL('image/png');MediaStore.saveRecord=async()=>{};tab='Cena';render()}''')
 page.locator('[data-rc8=prompt-scene]').first.click();page.locator('#rc8-send-prompt').click();page.wait_for_function('!!window.sentPrompt')
 page.evaluate("nativePending=[{sharedId:'one',dataUrl:testImage}];window.dispatchEvent(new Event('focus'))")
 page.wait_for_function("nativeAcks.includes('one')&&!!document.querySelector('[data-rc8=confirm-image]')")
 page.evaluate("nativePending=[{sharedId:'one',dataUrl:testImage}];window.dispatchEvent(new Event('focus'))")
 assert page.evaluate("JSON.parse(localStorage.getItem('braseiro.numenera.image-inbox.v1')).length")==1
 page.locator('[data-rc8=confirm-image]').click();page.wait_for_function("JSON.parse(localStorage.getItem('braseiro.numenera.image-inbox.v1')).length===0")
 assert page.evaluate('!!currentSceneArt(world())')
 page.evaluate("nativePending=[{sharedId:'two',dataUrl:testImage}];window.dispatchEvent(new Event('focus'))")
 page.wait_for_function("nativeAcks.includes('two')")
 page.locator('[data-rc8=discard-image]').click();page.wait_for_function("JSON.parse(localStorage.getItem('braseiro.numenera.image-inbox.v1')).length===0")
 page.evaluate("""()=>{const h=s.heroes[0];const r=C.combatStart(s,N.action(s,uid(),h.id),{foes:[{id:'guard',name:'Guardião',level:2,maxHp:20,armor:0,damage:0,defense:'velocidade'}],initiative:{[h.id]:20},tactical2d:true});commit(r.state);nativePending=[{sharedId:'three',dataUrl:testImage}];window.dispatchEvent(new Event('focus'))}""")
 page.locator('details').filter(has=page.locator('[data-rc8=assign-foe]')).first.locator('summary').click();page.locator('[data-rc8=assign-foe][data-id=guard]').click();page.locator('[data-rc8=confirm-image]').click();page.wait_for_function("!!world().npcPortraits?.guard")
 assert page.evaluate("JSON.parse(localStorage.getItem('braseiro.numenera.image-inbox.v1')).length")==0
 assert not errors,errors
 b.close();print('PASS: retorno do Gemini, recuperação no foco, deduplicação, confirmação de cena, descarte e retrato de adversário; ponte/storage/MediaStore simulados')
