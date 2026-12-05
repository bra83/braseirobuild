from playwright.sync_api import sync_playwright
from test_origin import boot
import os
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ.get('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox']);page=b.new_page(viewport={'width':393,'height':850});errors=[];page.on('pageerror',lambda e:errors.append(str(e)));page.set_default_timeout(5000)
 def dialog(d):
  if d.type!='prompt':d.accept();return
  if 'Centro da explosão' in d.message:d.accept('6,0')
  elif 'Centro da barreira' in d.message:d.accept('2,0')
  elif 'Orientação' in d.message:d.accept('Y')
  elif 'Esforço de defesa' in d.message or 'Recursos de defesa' in d.message:d.accept('0')
  elif 'Como a barreira' in d.message:d.accept('Dissipada pelo Mestre.')
  else:d.accept()
 page.on('dialog',dialog);boot(page);page.locator('#name').fill('Ari');page.locator('[data-act=start]').click();page.wait_for_function('!!s')
 page.evaluate('''()=>{window.setupArea=()=>{let n=clone(s);const h=n.heroes[0];h.tipo='Nano';h.grau=3;h.esforco=3;h.abilities=['nano-lampejo','nano-barreira'];h.xp=0;h.reservas.intelecto={max:30,atual:30,margem:0};const ally=C.makeHero({id:'ally',nome:'Aliada',reservas:Object.fromEntries(C.stats.map(k=>[k,{max:20,atual:20,margem:0}]))});n.heroes=[h,ally];n.present=[h.id,'ally'];n.pending=null;delete n.combat;delete n.world.recoveryDraft;delete n.world.intrusionDraft;const r=C.combatStart(n,N.action(n,uid(),h.id),{foes:[{id:'low',name:'Baixo',level:2,x:6,y:0,maxHp:20,armor:0,damage:0,defense:'velocidade',range:'curta'},{id:'high',name:'Alto',level:4,x:9,y:0,maxHp:20,armor:0,damage:0,defense:'velocidade',range:'curta'}],initiative:{[h.id]:20,ally:20},tactical2d:true});r.state.combat.positions.ally={x:6,y:3};commit(r.state);tab='Combate';render();};setupArea();window.qaRolls=[11,20];PhysicalDice.roll=async()=>qaRolls.shift();}''')
 page.locator('#combat-damage-effort').select_option('1');page.locator('[data-act="use-ability-heroi~nano-lampejo"]').click();page.wait_for_function("s.events.at(-1).abilityId==='nano-lampejo'")
 assert page.evaluate('s.combat.foes.map(f=>f.hp)')==[16,19];assert page.evaluate('s.heroes[1].reservas.potencia.atual')==19;assert page.evaluate('s.events.at(-1).areaRolls.length')==2;assert page.evaluate('C.validate(JSON.parse(localStorage.getItem(KEY))).heroes[0].reservas.intelecto.atual')==23
 print('PASS Lampejo: botão, área, defesa de aliado, custo único, dano, registro e save',flush=True)
 page.evaluate('setupArea()');page.locator('#combat-effort').select_option('2');page.locator('[data-act="use-ability-heroi~nano-barreira"]').click();page.wait_for_function("s.events.at(-1).abilityId==='nano-barreira'");assert page.evaluate('C.activeBarriers(s.combat)[0].level')==4;assert page.evaluate("!C.hasLineOfSight(s.combat,'heroi','low')");assert page.locator('[data-energy-barrier]').count()==1;assert page.evaluate('C.validate(JSON.parse(localStorage.getItem(KEY))).combat.barriers[0].level')==4
 page.locator('[data-act^="barrier-remove-"]').click();page.wait_for_function("s.events.at(-1).kind==='barreira-removida'");assert page.locator('[data-energy-barrier]').count()==0
 assert not errors,errors;b.close();print('PASS Barreira: botão, nível, mapa, bloqueio de visão, save e remoção adjudicada',flush=True)
