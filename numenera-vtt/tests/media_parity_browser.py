import os,io,wave
from pathlib import Path
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.getenv('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox','--autoplay-policy=no-user-gesture-required'])
 page=b.new_page(viewport={'width':393,'height':850})
 page.goto((Path(__file__).resolve().parents[1]/'app/src/main/assets/index.html').as_uri())
 page.locator('#name').fill('Ada');page.locator('[data-act=start]').click()
 page.locator('[data-act=tab-Mestre]').first.click()
 assert page.locator('#table-theme option').count()==121
 page.locator('#table-theme').select_option('gb_07b')
 page.wait_for_function("document.documentElement.dataset.theme==='gb_07b'")
 page.reload();page.wait_for_function("document.documentElement.dataset.theme==='gb_07b'")
 page.locator('[data-act=tab-Mestre]').first.click()
 buf=io.BytesIO()
 with wave.open(buf,'wb') as f:
  f.setparams((1,2,8000,0,'NONE','not compressed'));f.writeframes(bytes(16000))
 page.locator('#audio-files').set_input_files({'name':'Calm River.wav','mimeType':'audio/wav','buffer':buf.getvalue()})
 page.wait_for_function("document.querySelector('#message').textContent.includes('1 gravações')")
 page.locator('[data-act=audio-refresh]').click()
 page.locator('[data-act^=audio-play-]').click()
 page.wait_for_function("realTrack && !realTrack.paused")
 page.locator('[data-act=ambient-stop]').click()
 page.wait_for_function("!realTrack")
 b.close()
 print('PASS: 120 temas, persistência, importação WAV real, reprodução e parada')
