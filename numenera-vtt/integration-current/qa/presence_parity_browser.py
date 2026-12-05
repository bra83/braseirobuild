from test_origin import boot
import os,struct,zlib
from pathlib import Path
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.getenv('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox'])
 page=b.new_page(viewport={'width':393,'height':850})
 page.on('dialog',lambda d:d.accept())
 boot(page)
 def click(a):page.locator('[data-act="'+a+'"]').first.click()
 page.locator('#name').fill('Ada');click('start');click('tab-Mundo Vivo')
 page.locator('summary',has_text='Cadastrar NPC para esta cena').click()
 page.locator('#scene-npc-name').fill('Vara');page.locator('#scene-npc-role').fill('Guia');click('npc-scene-add')
 def chunk(tag,data):return struct.pack('>I',len(data))+tag+data+struct.pack('>I',zlib.crc32(tag+data)&0xffffffff)
 png=b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',16,16,8,2,0,0,0))+chunk(b'IDAT',zlib.compress((b'\x00'+b'\x77\xa0\x66'*16)*16))+chunk(b'IEND',b'')
 page.locator('[data-npc-portrait]').last.set_input_files({'name':'token.png','mimeType':'image/png','buffer':png})
 try:page.wait_for_function("document.querySelector('.token.npc img')!==null",timeout=5000)
 except Exception as e:raise AssertionError(page.locator('#message').inner_text()) from e
 click('tab-Cena');assert page.locator('.tokens .token',has_text='Vara').count()==1
 items=page.evaluate("qaSavedItems");page.close();page=b.new_page(viewport={'width':393,'height':850});page.on('dialog',lambda d:d.accept());boot(page,items=items);page.wait_for_function("!!s");click('tab-Cena');assert page.locator('.tokens .token',has_text='Vara').locator('img').count()==1
 click('tab-Mundo Vivo');page.locator('[data-act^=npc-scene-hide-]').click();click('tab-Cena');assert page.locator('.tokens .token',has_text='Vara').count()==0
 click('tab-Grupo');page.locator('#companion').fill('Lua');click('add')
 page.locator('[data-act=hero-presence-'+page.evaluate("s.heroes.find(h=>h.nome==='Lua').id")+']').click()
 click('tab-Cena');assert page.locator('.tokens .token',has_text='Lua').count()==0
 click('tab-Grupo');assert page.locator('[data-act=hero-presence-'+page.evaluate("s.heroes.find(h=>h.nome==='Lua').id")+']').count()==1
 page.locator('[data-act=hero-presence-'+page.evaluate("s.heroes.find(h=>h.nome==='Lua').id")+']').click()
 click('tab-Cena');assert page.locator('.tokens .token',has_text='Lua').count()==1
 b.close()
 print('PASS: NPC, token real, reload e presença independente de ficha')
