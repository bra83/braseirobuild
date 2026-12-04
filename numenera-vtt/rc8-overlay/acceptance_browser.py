"""Acceptance test using the RC8 shipped assets; Android bridges/provider are mocked.
Run with NUMENERA_ASSETS pointing to assets/ extracted from the signed APK.
"""
import os, re, json
from pathlib import Path
from playwright.sync_api import sync_playwright
root=Path(os.environ['NUMENERA_ASSETS'])
html=(root/'index.html').read_text()
files=re.findall(r'<script src="([^"]+)"></script>',html)
html=re.sub(r'<script src="[^"]+"></script>','',html).replace('<link rel="stylesheet" href="mesa.css">','<style>'+ (root/'mesa.css').read_text()+'</style>')
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.getenv('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox'])
 page=b.new_page(viewport={'width':393,'height':850}); errors=[]
 page.on('pageerror',lambda e:errors.append(str(e)))
 page.set_content(html)
 page.evaluate('''()=>{const items={};Object.defineProperty(window,'localStorage',{value:{getItem:k=>items[k]??null,setItem:(k,v)=>items[k]=String(v),removeItem:k=>delete items[k]}});Object.defineProperty(window,'speechSynthesis',{value:{cancel(){},speak(){},getVoices(){return[]}}});window.AndroidParity={hasTtsKey:()=>!!window.testKey,setTtsKey:k=>{window.testKey=k;return true},stopTts(){},sharePrompt:p=>window.sharedPrompt=p,synthesizeSpeech:r=>{window.ttsRequest=JSON.parse(r);let payload=JSON.stringify({candidates:[{content:{parts:[{inlineData:{mimeType:'audio/L16;rate=24000',data:'AAAAAA=='}}]}}]});setTimeout(()=>onAndroidParityTts(JSON.stringify({id:ttsRequest.id,kind:'audio',payload})),10)}};}''')
 for f in files:page.add_script_tag(content=(root/f).read_text())
 def click(sel):page.locator(sel).first.click(timeout=5000)
 def screen(name):page.evaluate('name=>openTableScreen(name)',name)
 page.locator('#name').fill('Ada');click('[data-act=start-custom]')
 screen('Áudio');page.locator('#rc8-backend').select_option('gemini');page.locator('#rc8-tts-key').fill('teste-chave-privada-exclusiva');page.locator('#rc8-style').fill('Grave e pausado');click('[data-rc8=sample-tts]');page.wait_for_function('!!window.ttsRequest');req=page.evaluate('ttsRequest');assert req['body']['generation_config']['speech_config'][0]['voice']=='Charon';assert 'Grave e pausado' in req['body']['input'][0]['content'][0]['annotations'][0]['style'];assert 'Grave e pausado' not in req['body']['input'][0]['content'][0]['text'];assert page.evaluate("!JSON.stringify(s).includes(testKey)");click('[data-rc8=stop-tts]');print('PASS voz independente e metadados',flush=True)
 screen('Mestre IA');click('[data-rc8-token=hero]');assert 'Numenera' in page.locator('#rc8-image-prompt').input_value();click('#rc8-send-prompt');page.wait_for_function('!!window.sharedPrompt');assert page.evaluate("JSON.parse(localStorage.getItem('braseiro.numenera.image-destination.v1')).kind==='hero'")
 png=page.evaluate("()=>{const c=document.createElement('canvas');c.width=c.height=32;return c.toDataURL('image/png')}");page.evaluate("dataUrl=>onAndroidMediaImported('shared',JSON.stringify({dataUrl,sharedId:'qa-hero'}))",png);click('[data-rc8=confirm-image]');page.wait_for_function('!!s.heroes[0].portrait');print('PASS exportação de retrato e retorno compartilhado',flush=True)
 click('[data-rc8=prompt-scene]');click('#rc8-send-prompt');page.evaluate("dataUrl=>onAndroidMediaImported('shared',JSON.stringify({dataUrl,sharedId:'qa-scene'}))",png);click('[data-rc8=confirm-image]');page.wait_for_function('!!world().sceneImages?.[s.scene]');print('PASS exportação e retorno de cena',flush=True)
 screen('Combate');page.evaluate('''()=>{const n=C.combatStart(s,action(),{foes:[{id:'qa-foe',name:'Alvo de teste',level:3,maxHp:20,armor:1,damage:3,defense:'velocidade',x:9,y:0}],initiative:{heroi:20},tactical2d:true}).state;publish(n,'Encontro de teste.')}''');page.locator('#rc8-board').wait_for();p0=page.evaluate('s.combat.positions[s.heroes[0].id]');page.evaluate('''()=>{const svg=document.querySelector('#rc8-board'),p=svg.createSVGPoint(),h=s.combat.positions[s.heroes[0].id];p.x=h.x;p.y=h.y+3;let q=p.matrixTransform(svg.getScreenCTM());svg.querySelector('rect').dispatchEvent(new MouseEvent('click',{bubbles:true,clientX:q.x,clientY:q.y}))}''');assert 'imediata' in page.locator('#rc8-tactical-status').inner_text();click('[data-rc8=board-confirm]');page.wait_for_function('(before)=>s.combat.positions[s.heroes[0].id].y===before.y+3',arg=p0);print('PASS movimento tático real',flush=True)
 screen('Manuais');page.locator('#rc8-content-query').fill('esforço');click('[data-rc8=content-search]');assert page.locator('.rc8-panel details').count()>0;assert not errors,errors;print('PASS consulta local sem RAG e sem erros JS',flush=True);b.close()
