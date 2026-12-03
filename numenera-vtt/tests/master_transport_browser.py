import os
from pathlib import Path
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.getenv('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox'])
 page=b.new_page(viewport={'width':393,'height':850})
 page.goto((Path(__file__).resolve().parents[1]/'app/src/main/assets/index.html').as_uri())
 page.locator('#name').fill('Ada');page.locator('[data-act=start]').click()
 page.evaluate("""()=>{apiKey='mock';window.fetch=(url,opts)=>new Promise((resolve,reject)=>opts.signal.addEventListener('abort',()=>reject(Error('aborted'))))}""")
 page.locator('#free').fill('Observo o mecanismo desconhecido');page.locator('[data-act=act]').click()
 page.locator('[data-act=master-cancel]').click()
 page.wait_for_function("!busy && document.querySelector('#message').textContent.includes('cancelada')")
 assert page.locator('#free').input_value()=='Observo o mecanismo desconhecido'
 assert not page.evaluate("!!s.pending")
 page.locator('#free').fill('Como funciona o esforço?');page.locator('[data-act=act]').click()
 page.wait_for_function("tab==='Mestre'")
 assert '3 pontos' in page.locator('#app').inner_text()
 b.close()
 print('PASS: cancelamento de requisição, preservação de intenção e consulta sem turno')
