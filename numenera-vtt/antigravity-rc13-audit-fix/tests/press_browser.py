from playwright.sync_api import sync_playwright
from test_origin import boot
import os
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ.get('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox']);page=b.new_page(viewport={'width':393,'height':850});errors=[];page.on('pageerror',lambda e:errors.append(str(e)));page.set_default_timeout(5000)
 def dialog(d):
  if d.type=='prompt' and 'Deslocamento conjunto' in d.message:d.accept('0,12')
  else:d.accept()
 page.on('dialog',dialog);boot(page);page.locator('#name').fill('Ari');page.locator('[data-act=start]').click();page.wait_for_function('!!s')
 page.evaluate('''()=>{let n=clone(s);const h=n.heroes[0];h.tipo='Glaive';h.grau=5;h.esforco=3;h.abilities=['glaive-co1-press'];h.xp=0;h.reservas.potencia={max:30,atual:30,margem:0};h.equippedWeapon=null;n.pending=null;delete n.combat;const r=C.combatStart(n,N.action(n,uid(),h.id),{foes:[{id:'low',name:'Guardião',level:2,x:3,y:0,maxHp:20,armor:0,damage:0,defense:'velocidade',range:'curta'}],initiative:{[h.id]:20},tactical2d:true});commit(r.state);tab='Combate';render();PhysicalDice.roll=async()=>18;}''')
 page.locator('[data-act="use-ability-heroi~glaive-co1-press"]').click();page.wait_for_function("s.events.at(-1).abilityId==='glaive-co1-press'");assert page.evaluate('s.combat.positions.heroi')=={'x':0,'y':12};assert page.evaluate('s.combat.positions.low')=={'x':3,'y':12};assert page.evaluate('s.events.at(-1).cost')==6;assert page.evaluate('C.validate(JSON.parse(localStorage.getItem(KEY))).combat.positions.low.y')==12;assert not errors,errors;b.close();print('PASS Pressionar: interface, direção escolhida, rolagem simulada, custo, movimento conjunto e save')
