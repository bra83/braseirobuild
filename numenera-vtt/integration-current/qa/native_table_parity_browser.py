from test_origin import boot
import os
from pathlib import Path
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.getenv('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox'])
 page=b.new_page(viewport={'width':415,'height':815})
 errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
 bridge="window.AndroidTable={screen(name,active){window.destination=name},status(message){window.tableMessage=message},palette(raw){window.nativePalette=JSON.parse(raw)}}"
 boot(page,bridge)
 page.locator('#name').fill('Ada');page.locator('[data-act=start]').click()
 for name in page.evaluate('Object.keys(Tabletop.screens)'):
  page.evaluate('name=>openTableScreen(name)',name)
  page.wait_for_function('name=>destination===name',arg=name)
  assert page.locator('#app section').count(),name
  assert page.evaluate('document.documentElement.scrollWidth<=innerWidth'),name
 page.evaluate("openTableScreen('Missões')")
 page.fill('#quest-title','O emissor');page.fill('#quest-goal','Encontrar a fonte.')
 page.locator('[data-act=quest-add]').click()
 page.once('dialog',lambda d:d.accept('Localizamos a fonte.'))
 page.locator('[data-act^=quest-progress-]').click()
 assert page.evaluate("world().quests[0].notes[0]")=='Localizamos a fonte.'
 page.locator('[data-act^=quest-complete-]').click()
 assert page.evaluate('world().quests[0].done')
 page.evaluate("openTableScreen('Config')");page.locator('#table-theme').select_option('gb_07b')
 assert page.evaluate('nativePalette[0]===BraseiroThemes.colors("gb_07b").bg')
 items=page.evaluate("qaSavedItems");page.close();page=b.new_page(viewport={'width':415,'height':815});page.on('pageerror',lambda e:errors.append(str(e)));boot(page,bridge,items);page.wait_for_function("!!s")
 assert page.evaluate("destination==='Aventura'")
 assert page.get_by_role('heading',name='Objetivo atual').is_visible()
 page.get_by_role('button',name='Continuar sessão').click()
 assert page.evaluate("destination==='Mestre IA'")
 assert page.evaluate('world().quests[0].done')
 assert page.evaluate("document.documentElement.dataset.theme==='gb_07b'")
 page.evaluate("openTableScreen('Config')")
 page.locator('#next-adventure').select_option('nave-semeadora')
 page.once('dialog',lambda d:d.accept())
 page.locator('[data-act=next]').click()
 assert page.evaluate('world().quests[0].done')
 assert page.evaluate("world().quests[0].notes[0]")=='Localizamos a fonte.'
 assert not errors,errors
 # Native storage must work when legacy localStorage is unavailable.
 denied=b.new_page(viewport={'width':415,'height':815})
 denied_errors=[];denied.on('pageerror',lambda e:denied_errors.append(str(e)))
 boot(denied,"""window.AndroidTable={screen(name,active){window.destination=name},status(message){window.tableMessage=message},palette(raw){}};const nativeData=new Map();window.AndroidStore={read:k=>nativeData.get(k)||'',write:(k,v)=>{nativeData.set(k,v);return true},remove:k=>{nativeData.delete(k);return true}};Object.defineProperty(window,'localStorage',{configurable:true,get(){throw new DOMException('Access denied','SecurityError')}})""")
 assert denied.evaluate("openTableScreen('Mapa')===true")
 assert 'Crie ou abra' in denied.evaluate('tableMessage')
 denied.locator('#name').fill('QA sem localStorage');denied.locator('[data-act=start]').click()
 denied.wait_for_function("!!s")
 assert denied.evaluate("destination==='Mestre IA'"),denied.evaluate("({destination,tab,message:tableMessage})")
 for name in denied.evaluate('Object.keys(Tabletop.screens)'):
  assert denied.evaluate('name=>openTableScreen(name)',name)
  denied.wait_for_function('name=>destination===name',arg=name)
  assert denied.locator('#app section').count(),name
 assert not denied_errors,denied_errors
 b.close()
 print('PASS: 15 destinos nativos, missões secundárias e paleta sincronizada')
