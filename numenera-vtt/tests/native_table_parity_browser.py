import os
from pathlib import Path
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.getenv('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox'])
 page=b.new_page(viewport={'width':415,'height':815})
 errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
 page.add_init_script("window.AndroidTable={screen(name,active){window.destination=name},status(message){window.tableMessage=message},palette(raw){window.nativePalette=JSON.parse(raw)}}")
 page.goto((Path(__file__).resolve().parents[1]/'app/src/main/assets/index.html').as_uri())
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
 page.reload();assert page.evaluate('world().quests[0].done')
 assert page.evaluate("document.documentElement.dataset.theme==='gb_07b'")
 page.evaluate("openTableScreen('Config')")
 page.locator('#next-adventure').select_option('nave-semeadora')
 page.once('dialog',lambda d:d.accept())
 page.locator('[data-act=next]').click()
 assert page.evaluate('world().quests[0].done')
 assert page.evaluate("world().quests[0].notes[0]")=='Localizamos a fonte.'
 assert not errors,errors
 b.close()
 print('PASS: 15 destinos nativos, missões secundárias e paleta sincronizada')
