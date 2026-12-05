from test_origin import boot
"""Actual D&D physics, browser host and cancel. No deterministic dice stub."""
import os,re
from pathlib import Path
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    browser=p.chromium.launch(executable_path=os.environ.get('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox'])
    page=browser.new_page(viewport={'width':393,'height':850})
    page.set_default_timeout(5000)
    errors=[]
    page.on('pageerror',lambda e:errors.append(str(e)))
    boot(page,"window.impacts=[];window.TableAudio={isImpactReady:()=>true,impact:(m,v)=>impacts.push([m,v])}")
    for sides in [20,6,100]:
        page.evaluate("(sides)=>{window.qaValue=null;window.qaRoll=PhysicalDice.roll(sides).then(v=>{window.qaValue=v;return v});}",sides)
        frame=page.frame_locator('iframe[title="Mesa física 3D Braseiro"]')
        frame.locator('#launch').click(timeout=10000)
        page.wait_for_function("qaValue!==null",timeout=18000)
        value=page.evaluate("qaValue")
        print(f"PASS: d{sides} físico = {value}",flush=True)
        assert isinstance(value,int) and 1<=value<=sides,(sides,value)
        assert page.locator('dialog').count()==0
    assert page.evaluate("impacts.length>0 && impacts.every(([m,v])=>m==='metal'&&v>=.12&&v<=1)")
    page.evaluate("()=>{window.qaRoll=PhysicalDice.roll(20).then(()=>false,()=>true)}")
    page.frame_locator('iframe[title="Mesa física 3D Braseiro"]').locator('#close').click()
    assert page.evaluate("()=>window.qaRoll")
    assert not page.evaluate("()=>PhysicalDice.active")
    page.locator('#name').fill('Ada')
    page.locator('[data-act="start"]').click()
    page.wait_for_function("!!s");page.evaluate("openTableScreen('Dados')")
    before=page.evaluate("localStorage.getItem('braseiro.cypher.save.v1')")
    page.locator('[data-act="dice-d20"]').first.click()
    page.frame_locator('iframe[title="Mesa física 3D Braseiro"]').locator('#close').click()
    page.wait_for_function("!PhysicalDice.active")
    assert page.evaluate("localStorage.getItem('braseiro.cypher.save.v1')")==before
    page.locator('[data-act="dice-d20"]').first.click()
    page.frame_locator('iframe[title="Mesa física 3D Braseiro"]').locator('#launch').click()
    page.wait_for_function("!PhysicalDice.active && !xpDecisionPending || xpDecisionPending",timeout=18000)
    if page.evaluate("xpDecisionPending"):page.get_by_role("button",name=re.compile("^Manter ")).click()
    page.wait_for_function("s.events.at(-1).die!=null",timeout=5000)
    assert 1<=page.evaluate("JSON.parse(localStorage.getItem('braseiro.cypher.save.v1')).events.at(-1).die")<=20
    assert not errors,errors
    browser.close()
print('PASS: original D&D physics d20/d6/d100 and cancel')
