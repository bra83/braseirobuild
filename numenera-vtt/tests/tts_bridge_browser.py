import os
from pathlib import Path
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.getenv('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox'])
 page=b.new_page()
 page.add_init_script("""window.AndroidVoice={getEngines:()=>JSON.stringify([{packageName:'kokoro',label:'Kokoro',kokoro:true}]),getActiveEngine:()=> 'kokoro',getVoices:()=>JSON.stringify(['pt-teste']),getVoiceStatus:()=>window.ttsStatus||'Inicializando',setEngine(pkg){window.requested=pkg},setVoice(){},stop(){},sayWithVoice(...args){window.spoken=args}}""")
 page.goto((Path(__file__).resolve().parents[1]/'app/src/main/assets/index.html').as_uri())
 page.locator('#name').fill('Ada');page.locator('[data-act=start]').click()
 page.locator('#tabs [data-act="tab-Mestre"]').click()
 page.locator('[data-act="apply-tts-engine"]').click()
 assert 'Inicializando' in page.locator('#message').inner_text()
 page.evaluate("window.ttsStatus='Pronto para português';onAndroidVoiceStatus(ttsStatus)")
 assert page.locator('#tts-status').inner_text()=='Pronto para português'
 page.locator('#voice').select_option('pt-teste')
 page.locator('[data-act="tts-sample"]').click()
 assert page.evaluate("spoken[3]")=='pt-teste'
 page.evaluate("onAndroidTtsEvent('error')")
 assert 'não conseguiu' in page.locator('#message').inner_text()
 b.close()
 print('PASS: asynchronous TTS readiness, selected voice and failure indication (mock bridge)')
