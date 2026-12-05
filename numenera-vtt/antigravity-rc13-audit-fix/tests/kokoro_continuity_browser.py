from test_origin import boot
from playwright.sync_api import sync_playwright
import os
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.getenv('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox']);page=b.new_page();errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
 boot(page,'''window.calls=[];window.stops=0;window.AndroidVoice={stop(){stops++},sayWithVoice(text,rate,append,voice){calls.push({text,rate,append,voice})}};''')
 page.locator('#name').fill('Ari');page.locator('[data-act=start]').click();page.wait_for_function('!!s')
 page.evaluate('''()=>{const w=world();w.voice='pt-kokoro';w.rate=1;const sentences=Array.from({length:24},(_,i)=>'O grupo atravessa as ruínas antigas e observa o mecanismo número '+(i+1)+'.');window.fullNarration=sentences.join('\\n\\n');speak(fullNarration,w);window.baseStops=stops;}''')
 assert page.evaluate('calls.length')==1
 assert page.evaluate('calls[0].text.length')>=250
 page.evaluate("onAndroidTtsEvent('start','mesa-1-1');onAndroidTtsEvent('done','mesa-1-999')")
 assert page.evaluate('calls.length')==1
 page.evaluate("onAndroidTtsEvent('done','mesa-1-1')")
 assert page.evaluate('calls.length')==2
 for i in range(2,9):
  if page.evaluate('calls.length')<i: break
  page.evaluate(f"onAndroidTtsEvent('start','mesa-1-{i}');onAndroidTtsEvent('done','mesa-1-{i}')")
 assert page.evaluate("calls.map(c=>c.text).join(' ')===fullNarration.replace(/\\s+/g,' ')")
 assert page.evaluate("calls.every(c=>c.text.length<=650&&c.voice==='pt-kokoro'&&c.rate===1&&c.append)&&stops===baseStops")
 assert page.evaluate('calls.length')<8
 page.evaluate('''()=>{hush();calls=[];const w=world(),batch=window.braseiroCreateSpeechBatch(w);batch.push('Primeiro parágrafo.');batch.push('Segundo parágrafo.');batch.flush();}''')
 assert page.evaluate("calls.length===1&&calls[0].text==='Primeiro parágrafo. Segundo parágrafo.'")
 page.evaluate("onAndroidTtsEvent('start','mesa-1-20');hush();onAndroidTtsEvent('done','mesa-1-20')")
 assert page.evaluate('calls.length')==1
 page.evaluate("speak('Nova narração.',world());onAndroidTtsEvent('error')")
 assert 'não conseguiu' in page.locator('#message').inner_text()
 assert not errors,errors
 b.close();print('PASS: Kokoro em blocos naturais; uma síntese ativa, sequência por onDone, sem pausas artificiais, texto completo e cancelamento')
