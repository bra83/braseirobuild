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
 page.set_default_timeout(3000)
 page.on('pageerror',lambda e:errors.append(str(e)))
 page.set_content(html)
 page.evaluate('''()=>{const items={};Object.defineProperty(window,'localStorage',{value:{getItem:k=>items[k]??null,setItem:(k,v)=>items[k]=String(v),removeItem:k=>delete items[k]}});Object.defineProperty(window,'speechSynthesis',{value:{cancel(){},speak(){},getVoices(){return[]}}});window.AndroidParity={hasTtsKey:()=>!!window.testKey,setTtsKey:k=>{window.testKey=k;return true},stopTts(){},sharePrompt:p=>window.sharedPrompt=p,synthesizeSpeech:r=>{window.ttsRequest=JSON.parse(r);let payload=JSON.stringify({candidates:[{content:{parts:[{inlineData:{mimeType:'audio/L16;rate=24000',data:'AAAAAA=='}}]}}]});setTimeout(()=>onAndroidParityTts(JSON.stringify({id:ttsRequest.id,kind:'audio',payload})),10)}};}''')
 for f in files:page.add_script_tag(content=(root/f).read_text())
 def click(sel):page.locator(sel).first.click(timeout=5000)
 def screen(name):page.evaluate('name=>openTableScreen(name)',name)
 page.locator('#name').fill('Ada');click('[data-act=start-custom]')
 page.evaluate("()=>{let n=clone(s);n.heroes[0].inventario=[{id:'cifra-teleporte',nome:'Disco',tipo:'cifra',quantidade:3}];n.heroes[0].xp=0;commit(n);tab='Grupo';render();window.rolls=[58,3];PhysicalDice.roll=async()=>rolls.shift()}")
 def gear():page.locator('details').filter(has_text='Equipamentos · Armadura').first.locator('summary').click()
 gear();click('[data-act^="cypher-risk-"]');page.wait_for_function("s.events.at(-1).band==='doenca'");gear();click('[data-act^="cypher-consequence-"]');page.wait_for_function("s.events.at(-1).kind==='risco-cifras-consequencia'");assert page.evaluate('s.events.at(-1).days')==3;assert page.evaluate('C.riskEffect(s.heroes[0],world().hours).steps')==1;print('PASS doença: d6, persistência e dificuldade aplicada',flush=True)
 page.evaluate("()=>{let n=clone(s);n.world.hours+=84;n.world.living=LivingWorld.advance(n.world.living,mapFor(n.world),n.world.hours,n.world.pos).state;n.heroes[0].inventario=[{id:'cifra-teleporte',nome:'Disco',tipo:'cifra',quantidade:7}];commit(n);tab='Grupo';render();window.rolls=[15];PhysicalDice.roll=async()=>rolls.shift()}")
 before=page.evaluate('s.heroes[0].reservas.potencia.atual');gear();click('[data-act^="cypher-risk-"]');page.wait_for_function("s.events.at(-1).band==='explosao'");gear();page.locator('input[id^="riskloss-"]').fill('2');click('[data-act^="cypher-consequence-"]');page.wait_for_function("s.events.at(-1).kind==='risco-cifras-consequencia'");assert page.evaluate('s.heroes[0].inventario[0].quantidade')==5;assert page.evaluate('s.heroes[0].reservas.potencia.atual')==max(0,before-10);assert not errors,errors;print('PASS explosão: inventário e dano ambiental reais',flush=True);b.close()
