from playwright.sync_api import sync_playwright
from test_origin import boot
import os
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ.get('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox']);page=b.new_page(viewport={'width':393,'height':850});errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
 page.on('dialog',lambda d:d.accept('3' if 'nível identificado' in d.message else 'potência') if d.type=='prompt' else d.accept())
 page.set_default_timeout(5000);print("boot",flush=True);boot(page);print("loaded",flush=True);page.locator('#name').fill('Ari');page.locator('[data-act=start]').click();page.wait_for_function('!!s',timeout=5000);print('campaign',flush=True);
 page.evaluate('''()=>{const n=clone(s),h=n.heroes[0];h.tipo='Seeker';h.grau=2;h.abilities=['seeker-potencializar-cifra'];h.reservas.potencia.atual=2;h.inventario=[{id:'cifra-classica-070',nome:'Rejuvenescedor',tipo:'cifra',quantidade:2}];commit(n);tab='Grupo';render()}''')
 print('group',flush=True);page.locator('summary',has_text='Ficha, capacidades e progressão').first.click();print('details',flush=True);page.locator('[data-act="use-ability-heroi~seeker-potencializar-cifra"]').first.click();page.wait_for_function("s.events.at(-1).kind==='capacidade'",timeout=5000);print('boost',flush=True);assert page.evaluate('s.heroes[0].activeEffects.cypherBoost.amount')==2
 page.locator('[data-act="use-heroi~cifra-classica-070"]').first.click();page.wait_for_function("s.events.at(-1).kind==='cifra'",timeout=5000);assert page.evaluate('s.heroes[0].reservas.potencia.atual')==7
 assert page.evaluate('s.events.at(-1).level===5 && !s.heroes[0].activeEffects.cypherBoost');assert page.evaluate('C.validate(JSON.parse(localStorage.getItem(KEY))).heroes[0].reservas.potencia.atual')==7
 assert not errors,errors;b.close();print('PASS: interface → Potencializar → Rejuvenescedor → +5 Potência → consumo e persistência sem NaN')
