"""Actual D&D physics, browser host and cancel. No deterministic dice stub."""
import os
from pathlib import Path
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    browser=p.chromium.launch(executable_path=os.environ.get('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox'])
    page=browser.new_page(viewport={'width':393,'height':850})
    errors=[]
    page.on('pageerror',lambda e:errors.append(str(e)))
    page.add_init_script("window.impacts=[];window.TableAudio={isImpactReady:()=>true,impact:(m,v)=>impacts.push([m,v])}")
    page.goto((Path(__file__).resolve().parents[1]/'app/src/main/assets/index.html').as_uri())
    for sides in [20,6,100]:
        page.evaluate("(sides)=>{window.qaRoll=PhysicalDice.roll(sides);}",sides)
        frame=page.frame_locator('iframe[title="Mesa física 3D Braseiro"]')
        frame.locator('#launch').click(timeout=10000)
        value=page.evaluate("()=>window.qaRoll")
        assert isinstance(value,int) and 1<=value<=sides,(sides,value)
        assert page.locator('dialog').count()==0
    assert page.evaluate("impacts.length>0 && impacts.every(([m,v])=>m==='metal'&&v>=.12&&v<=1)")
    page.evaluate("()=>{window.qaRoll=PhysicalDice.roll(20).then(()=>false,()=>true)}")
    page.frame_locator('iframe[title="Mesa física 3D Braseiro"]').locator('#close').click()
    assert page.evaluate("()=>window.qaRoll")
    assert not page.evaluate("()=>PhysicalDice.active")
    page.locator('#name').fill('Ada')
    page.locator('[data-act="start"]').click()
    page.locator('[data-act="inspect"]').click()
    before=page.evaluate("localStorage.getItem('braseiro.cypher.save.v1')")
    page.locator('[data-act="roll"]').click()
    page.frame_locator('iframe[title="Mesa física 3D Braseiro"]').locator('#close').click()
    page.wait_for_function("!PhysicalDice.active")
    assert page.evaluate("localStorage.getItem('braseiro.cypher.save.v1')")==before
    page.locator('[data-act="roll"]').click()
    page.frame_locator('iframe[title="Mesa física 3D Braseiro"]').locator('#launch').click()
    page.wait_for_function("!JSON.parse(localStorage.getItem('braseiro.cypher.save.v1')).pending",timeout=45000)
    assert 1<=page.evaluate("JSON.parse(localStorage.getItem('braseiro.cypher.save.v1')).events.at(-1).die")<=20
    assert not errors,errors
    browser.close()
print('PASS: original D&D physics d20/d6/d100 and cancel')
