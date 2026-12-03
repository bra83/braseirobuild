"""Actual D&D physics, browser host and cancel. No deterministic dice stub."""
import os
from pathlib import Path
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    browser=p.chromium.launch(executable_path=os.environ.get('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox'])
    page=browser.new_page(viewport={'width':393,'height':850})
    errors=[]
    page.on('pageerror',lambda e:errors.append(str(e)))
    page.goto((Path(__file__).resolve().parents[1]/'app/src/main/assets/index.html').as_uri())
    for sides in [20,6,100]:
        page.evaluate("(sides)=>{window.qaRoll=PhysicalDice.roll(sides);}",sides)
        frame=page.frame_locator('iframe[title="Mesa física 3D Braseiro"]')
        frame.locator('#launch').click(timeout=10000)
        value=page.evaluate("()=>window.qaRoll")
        assert isinstance(value,int) and 1<=value<=sides,(sides,value)
        assert page.locator('dialog').count()==0
    page.evaluate("()=>{window.qaRoll=PhysicalDice.roll(20).then(()=>false,()=>true)}")
    page.frame_locator('iframe[title="Mesa física 3D Braseiro"]').locator('#close').click()
    assert page.evaluate("()=>window.qaRoll")
    assert not page.evaluate("()=>PhysicalDice.active")
    assert not errors,errors
    browser.close()
print('PASS: original D&D physics d20/d6/d100 and cancel')
