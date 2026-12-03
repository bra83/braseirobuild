"""Exercise each Android navigation destination through its WebView bridge."""
import os
from pathlib import Path
from playwright.sync_api import sync_playwright

assets = Path(__file__).resolve().parents[1] / 'app/src/main/assets'
with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=os.getenv('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox'])
    page = browser.new_page(viewport={'width':415,'height':815})
    errors = []
    page.on('pageerror', lambda err: errors.append(str(err)))
    page.add_init_script("window.AndroidTable={screen(name,active){window.destination=name},status(message){window.tableMessage=message}}")
    page.goto((assets/'index.html').as_uri())
    page.select_option('#adventure-pick','nave-semeadora')
    page.click('[data-act=start]')
    for name in page.evaluate('Object.keys(tableScreens)'):
        page.evaluate('name=>openTableScreen(name)',name)
        page.wait_for_function('name=>destination===name',arg=name)
        assert page.locator('#app section').count(), name
        assert page.evaluate('document.documentElement.scrollWidth<=innerWidth'),name
    page.evaluate("openTableScreen('Missões')")
    page.fill('#quest-title','O emissor')
    page.fill('#quest-goal','Encontrar a fonte do sinal.')
    page.click('[data-act=quest-add]')
    page.click('[data-act^=quest-complete-]')
    assert page.evaluate("world().quests[0].done && s.mission==='nave-semeadora'")
    page.reload()
    assert page.evaluate("world().quests[0].done")
    page.evaluate("openTableScreen('Dados')")
    page.click('[data-act=dice-d20]')
    page.wait_for_selector('#dice-close:disabled',timeout=24000)
    face=page.inner_text('#dice-result')
    page.wait_for_selector('#dice-table',state='hidden')
    assert page.evaluate('s.events.at(-1).text').endswith(' '+face+'.')
    assert not errors,errors
    browser.close()
    print('15 destinos, missão secundária, persistência e face do canvas conferidos.')
