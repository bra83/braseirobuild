"""Browser smoke test with in-memory storage and network stubs; not Android acceptance."""
import os, json, re
from pathlib import Path
from playwright.sync_api import sync_playwright
root=Path(__file__).resolve().parents[1]/'app/src/main/assets'
html=(root/'index.html').read_text()
html=re.sub(r'<script src="[^"]+"></script>','',html)
html=html.replace('<link rel="stylesheet" href="mesa.css">','<style>'+ (root/'mesa.css').read_text()+'</style>')
files=re.findall(r'<script src="([^"]+)"></script>',(root/'index.html').read_text())
with sync_playwright() as p:
    b=p.chromium.launch(executable_path=os.environ.get('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox'])
    page=b.new_page(viewport={'width':393,'height':850})
    errors=[]
    page.on('pageerror',lambda e:errors.append(str(e)))
    handler=lambda d:d.accept('força') if d.type=='prompt' else d.accept()
    page.on('dialog',handler)
    page.set_content(html)
    page.evaluate('''()=>{const items={};Object.defineProperty(window,'localStorage',{value:{getItem:k=>items[k]??null,setItem:(k,v)=>items[k]=String(v),removeItem:k=>delete items[k]}});Object.defineProperty(window,'speechSynthesis',{value:{cancel(){},speak(){},getVoices(){return[]}}});}''')
    for f in files: page.add_script_tag(content=(root/f).read_text())
    page.evaluate('()=>{PhysicalDice.roll=async()=>12}')
    def click(key):page.locator('[data-act="'+key+'"]').first.click(timeout=3000)
    def state():return page.evaluate('JSON.parse(localStorage.getItem(KEY))')
    page.locator('#name').fill('Ari');page.locator('summary').first.click();page.locator('#new-type').select_option('Glaive');page.locator('#new-type-ab').select_option('glaive-esmagar');click('start-custom')
    page.wait_for_function('!!s');assert state()['heroes'][0]['abilities']==['glaive-esmagar']
    # Register an equipped sword by the engine, then use the actual combat button.
    page.evaluate("""()=>{let n=C.acquireGear(s,action(),{gearId:'espada-larga',purchase:false}).state;n=C.equipWeapon(n,N.action(n,uid(),'heroi'),'espada-larga').state;commit(n)}""")
    click('tab-Combate');page.evaluate("""()=>{let n=C.combatStart(s,action(),{foes:[{id:'qa-foe',name:'Sentinela',level:3,maxHp:20,armor:1,damage:3,defense:'velocidade',x:3,y:0}],initiative:{heroi:20},tactical2d:true}).state;publish(n,'Encontro.')}""")
    click('use-ability-heroi~glaive-esmagar');page.wait_for_function("s.combat.foes[0].hp===18")
    assert state()['combat']['foes'][0]['effects']['dazed']==1
    assert state()['events'][-1]['applied']['damage']==2
    assert state()['events'][-1]['abilityId']=='glaive-esmagar'
    assert state()['combat']['order'][state()['combat']['index']]=='inimigos'
    click('combat-end')
    page.evaluate("""()=>{let n=C.acquireGear(s,action(),{gearId:'cifra-classica-070',purchase:false}).state;n.heroes[0].reservas.potencia.atual=2;commit(n);n=C.combatStart(s,action(),{foes:[{id:'qa-foe2',name:'Sentinela',level:3,maxHp:20,armor:1,damage:3,defense:'velocidade',x:3,y:0}],initiative:{heroi:20},tactical2d:true}).state;publish(n,'Encontro.')}""")
    page.remove_listener('dialog',handler)
    page.on('dialog',lambda d:d.accept('5' if 'nível identificado' in d.message else 'potência') if d.type=='prompt' else d.accept())
    page.get_by_text('Cifras e artefatos',exact=False).first.click();click('use-heroi~cifra-classica-070');page.wait_for_function("s.events.at(-1).kind==='cifra'")
    assert state()['heroes'][0]['reservas']['potencia']['atual']==7
    assert state()['combat']['order'][state()['combat']['index']]=='inimigos'
    assert not any(x['id']=='cifra-classica-070' for x in state()['heroes'][0]['inventario'])
    click('combat-end')
    page.evaluate("""()=>{let n=C.combatStart(s,action(),{foes:[{id:'qa-foe3',name:'Sentinela',level:3,maxHp:20,armor:1,damage:3,defense:'velocidade',x:3,y:0}],initiative:{heroi:20},tactical2d:true}).state;n.heroes[0].reservas.potencia.atual=2;PhysicalDice.roll=async()=>4;publish(n,'Encontro.')}""")
    page.get_by_text('Recuperação no turno',exact=True).click();click('recover-start-heroi');page.wait_for_function('!!world().recoveryDraft')
    page.locator('#rec-potencia').fill('5');click('recover-confirm');page.wait_for_function("s.events.at(-1).kind==='recuperacao'")
    assert state()['heroes'][0]['reservas']['potencia']['atual']==7
    assert state()['combat']['order'][state()['combat']['index']]=='inimigos'
    assert not state()['world'].get('recoveryDraft')
    assert not errors,errors
    b.close();print('PASS: botão Esmagar → dado físico simulado → dano e desorientação persistidos → turno inimigo; cifra restaura Reserva, sai da mochila e consome ação; recuperação em combate confirmada.')
