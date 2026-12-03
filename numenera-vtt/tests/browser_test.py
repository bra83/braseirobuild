import os, json
from pathlib import Path
import tempfile
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch(executable_path=os.getenv('CHROMIUM','/usr/bin/chromium'),args=['--no-sandbox'])
    def new_page(**kwargs):
        page=b.new_page(**kwargs)
        page.add_init_script("(() => {let value;Object.defineProperty(window,'PhysicalDice',{configurable:true,get(){return value},set(v){value=v;v.roll=async sides=>{const a=new Uint32Array(1),limit=Math.floor(4294967296/sides)*sides;do{crypto.getRandomValues(a)}while(a[0]>=limit);return a[0]%sides+1}}})})();")
        return page
    page=new_page(viewport={'width':393,'height':850},accept_downloads=True)
    errors=[]
    page.on('pageerror',lambda e:errors.append(str(e)))
    page.on('dialog',lambda d:d.accept('Encontro encerrado por negociação.') if d.type=='prompt' else d.accept())
    page.goto((Path(__file__).resolve().parents[1]/'app/src/main/assets/index.html').as_uri())
    def click(id):
        try: page.locator('[data-act="'+id+'"]').first.click(timeout=4000)
        except Exception as exc:
            raise AssertionError(f'Action {id}: status={page.locator("#message").inner_text()} / dice dialog={page.locator("dialog").count()} / errors={errors}') from exc
    def check(txt): assert txt in page.locator('#app').inner_text(),txt
    def read():return page.evaluate("JSON.parse(localStorage.getItem('braseiro.cypher.save.v1'))")
    def hex(key):page.locator('[data-hex="'+key+'"]').click()
    page.locator('#name').fill('Ada');click('start')
    assert page.locator('.scene-status meter').count()==3
    assert page.locator('#free').is_visible()
    assert page.locator('#tabs button').count()==8
    assert page.locator('#tabs').evaluate("e=>e.getBoundingClientRect().height") < 115
    assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
    assert page.locator('#free').evaluate("e=>e.getBoundingClientRect().top") < 750
    click('ask');check('Meu irmão')
    click('inspect');page.locator('#effort').select_option('1');page.reload();check('Saldo previsto 8')
    click('tab-Mestre');page.locator('#question').fill('Esforço?');click('chat');check('3 pontos')
    click('tab-Cena');click('cancel');assert read()['heroes'][0]['reservas']['intelecto']['atual']==10
    click('inspect');page.locator('#effort').select_option('1')
    page.evaluate("() => {crypto.getRandomValues=a=>{a[0]=15;return a}}")
    click('roll');click('collect');click('tab-Grupo');check('Cifra de eco');click('use-heroi~cifra-eco')
    page.locator('#companion').fill('Lua');click('add');click('tab-Cena');page.locator('.companion-panel summary').click();click('opinions');click('approve')
    click('cross');click('roll');assert 'Iria' not in page.locator('.tokens').inner_text()
    click('map');assert page.locator('[data-hex]').count()==19
    hex('2,0');assert page.locator('[data-act=travel]').is_disabled()
    hex('1,0');click('travel');check('Estação de Escuta');click('listen');click('rescue');click('roll');check('Teren')
    click('map');hex('0,0');click('travel');click('finish');check('última imagem')
    assert read()['world']['miles']==50
    click('tab-Mestre');page.locator('#volume').evaluate("el=>el.value='22'");page.locator('#volume').dispatch_event('change');click('sample')
    page.wait_for_function("activeSound===JSON.stringify(ambientProfile(world())) && !!(source || realTrack)");click('tab-Diário')
    page.locator('[data-act^=resume-]').nth(1).click();assert read()['mission'].startswith('ramo-')
    click('tab-Mestre')
    with page.expect_download() as d:click('export')
    dst=Path(tempfile.mkdtemp())/'backup.json';d.value.save_as(dst)
    click('next');assert len(read()['heroes'])==2 and read()['world']['miles']==0
    click('tab-Mestre');page.locator('#backup').set_input_files(dst);page.wait_for_function("s.mission.startsWith('ramo-')")
    assert read()['world']['miles']==50
    page.reload();assert read()['heroes'][0]['reservas']['intelecto']['atual']==8
    click('tab-Mestre');page.locator('#key').fill('mock-key');click('connect')
    def mock_gemini(route):
        request=route.request.post_data_json
        plain=request.get('generationConfig',{}).get('responseMimeType')=='text/plain'
        text='Ada, você chega ao topo. A pedra se mantém firme.' if plain else '{"kind":"teste","description":"Escalar o pilar","stat":"velocidade","difficulty":3,"success":"O topo está firme.","failure":"Você retorna ao chão."}'
        body={'candidates':[{'content':{'parts':[{'text':text}]}}]}
        if 'streamGenerateContent' in route.request.url:
            route.fulfill(status=200,content_type='text/event-stream',body='data: '+json.dumps(body)+'\n\n')
        else: route.fulfill(json=body)
    page.route('https://generativelanguage.googleapis.com/**',mock_gemini)
    click('tab-Cena');page.locator('#free').fill('Escalo o pilar');click('act');page.get_by_text('Teste pendente').wait_for();check('Escalar o pilar');click('cancel')
    # Recovery draft survives refresh; resolution updates the same hero and journal.
    click('tab-Grupo')
    click('recover-start-heroi')
    page.reload()
    click('tab-Grupo')
    draft=read()['world']['recoveryDraft']
    before=read()['heroes'][0]['reservas']['intelecto']['atual']
    need=min(draft['die']+read()['heroes'][0]['grau'],10-before)
    page.locator('#rec-intelecto').fill(str(need))
    click('recover-confirm')
    assert read()['heroes'][0]['reservas']['intelecto']['atual']==before+need
    assert 'recoveryDraft' not in read()['world']
    click('tab-Mestre')
    page.locator('#intrusion-reason').fill('Um sinal inesperado desperta a máquina.')
    click('intrusion-offer')
    page.reload()
    click('tab-Mestre')
    before=[h['xp'] for h in read()['heroes']]
    click('intrusion-accept')
    assert [h['xp'] for h in read()['heroes']]==[x+1 for x in before]
    assert 'intrusionDraft' not in read()['world']
    # Combat: deterministic hero initiative and successful heavy attack.
    click('tab-Combate')
    page.evaluate("() => {crypto.getRandomValues=a=>{a[0]=19;return a}}")
    click('combat-start')
    assert read()['combat']['active']
    page.reload()
    click('tab-Combate')
    page.locator('#combat-weapon').select_option('pesada')
    page.evaluate("() => {crypto.getRandomValues=a=>{a[0]=19;return a}}")
    click('combat-attack')
    assert not read()['combat']['active'] and read()['combat']['foes'][0]['hp']==0
    # Custom creation on a separate fresh page, preserving prior campaign.
    fresh=new_page(viewport={'width':393,'height':850})
    fresh.goto((Path(__file__).resolve().parents[1]/'app/src/main/assets/index.html').as_uri())
    fresh.locator('#name').fill('Nara')
    fresh.locator('summary').first.click()
    fresh.locator('#new-type').select_option('Glaive')
    fresh.locator('#new-skill').fill('escalar')
    fresh.locator('[data-act="start-custom"]').click()
    custom=fresh.evaluate("JSON.parse(localStorage.getItem('braseiro.cypher.save.v1'))")
    assert custom['heroes'][0]['reservas']['potencia']['max']==13
    assert custom['heroes'][0]['skills']['escalar']==1
    assert custom['heroes'][0]['shins']==5
    # Classical armor on a fresh Glaive.
    fresh.on('dialog',lambda d:d.accept())
    def fclick(id): fresh.locator('[data-act="'+id+'"]').first.click()
    def fread(): return fresh.evaluate("JSON.parse(localStorage.getItem('braseiro.cypher.save.v1'))")
    fclick('tab-Grupo')
    fresh.locator('summary').filter(has_text='Equipamentos').first.click()
    fresh.locator('#gear-buy-heroi').select_option('brigandina')
    fclick('buy-gear-heroi')
    assert fread()['heroes'][0]['shins']==0
    fresh.locator('summary').filter(has_text='Equipamentos').first.click()
    fresh.locator('#gear-equip-heroi').select_option('brigandina')
    fclick('equip-gear-heroi')
    assert fread()['heroes'][0]['armorSpeedLoss']==1
    fresh.reload()
    fclick('tab-Grupo')
    fresh.locator('summary').filter(has_text='Equipamentos').first.click()
    assert fresh.locator('#gear-equip-heroi').input_value()=='brigandina'
    fresh.locator('#gear-equip-heroi').select_option('')
    fclick('equip-gear-heroi')
    assert fread()['heroes'][0]['reservas']['velocidade']['max']==12
    fclick('tab-Combate')
    fresh.locator('#combat-tactical').check()
    fresh.locator('#foe-position').fill('15')
    fresh.evaluate("() => {crypto.getRandomValues=a=>{a[0]=19;return a}}")
    fclick('combat-start')
    fclick('combat-attack')
    assert 'fora do alcance' in fresh.locator('#message').inner_text()
    fresh.locator('#combat-meters').fill('15')
    fclick('combat-move')
    assert fread()['combat']['positions']['heroi']==15
    assert fread()['combat']['order'][fread()['combat']['index']]=='inimigos'
    # Local reference search and weapon inventory.
    fclick('combat-end')
    fclick('tab-Manuais')
    fresh.locator('#rules-query').fill('armadura')
    fclick('rules-search')
    fresh.locator('summary').filter(has_text='Armadura e desgaste').click()
    assert 'Livro Básico' in fresh.locator('#app').inner_text()
    fclick('tab-Grupo')
    fresh.locator('summary').filter(has_text='Equipamentos').first.click()
    fresh.locator('#gear-buy-heroi').select_option('arco')
    fclick('grant-gear-heroi')
    fresh.locator('summary').filter(has_text='Equipamentos').first.click()
    fresh.locator('#gear-buy-heroi').select_option('flechas')
    fclick('grant-gear-heroi')
    fresh.locator('summary').filter(has_text='Equipamentos').first.click()
    fresh.locator('#weapon-equip-heroi').select_option('arco')
    fclick('equip-weapon-heroi')
    assert fread()['heroes'][0]['equippedWeapon']=='arco'
    fclick('tab-Combate')
    fresh.evaluate("() => {crypto.getRandomValues=a=>{a[0]=19;return a}}")
    fclick('combat-start')
    assert fresh.locator('#combat-equipped').is_checked()
    fclick('combat-attack')
    assert next(i for i in fread()['heroes'][0]['inventario'] if i['id']=='flechas')['quantidade']==11
    fresh.close()
    desc=new_page(viewport={'width':393,'height':850})
    desc.goto((Path(__file__).resolve().parents[1]/'app/src/main/assets/index.html').as_uri())
    desc.locator('#name').fill('Lia')
    desc.locator('summary').first.click()
    desc.locator('#new-official-desc').select_option('Forte')
    desc.locator('[data-act="start-custom"]').click()
    dh=desc.evaluate("JSON.parse(localStorage.getItem('braseiro.cypher.save.v1')).heroes[0]")
    assert dh['descriptorApplied']=='Forte' and dh['reservas']['potencia']['max']==16
    desc.close()
    # Private atlas: fictional fixture only, not official geography.
    import json
    def tile(q,r,**extra):
        return dict(q=q,r=r,name=f'QA {q},{r}',terrain='campo',passable=True,hours=8,pois=[],**{}) | extra
    fixture=dict(format='braseiro-atlas-v1',id='qa',name='Atlas QA',hexMiles=25,start='0,0',hexes=[tile(0,0),tile(1,0,hours=4,pois=[dict(id='qa',name='Ruína QA',kind='ruína',source='Fixture de teste')])])
    data=Path(tempfile.mkdtemp())/'atlas.json';data.write_text(json.dumps(fixture),encoding='utf-8')
    click('tab-Atlas')
    page.locator('#atlas-import').set_input_files(data)
    page.wait_for_function("s.world.atlasData?.id==='qa'")
    atlas_start_hour=read()['world']['hours']
    # Generate a private synthetic map in browser; no published cartography.
    import base64
    png=page.evaluate("""() => {const c=document.createElement('canvas');c.width=400;c.height=400;const x=c.getContext('2d');x.fillStyle='#81745f';x.fillRect(0,0,400,400);return c.toDataURL('image/png').split(',')[1]}""")
    img=data.with_suffix('.png');img.write_bytes(base64.b64decode(png))
    page.locator('#atlas-image').set_input_files(img)
    page.locator('#cal-source').fill('Fixture QA, p. 1')
    for k,v in [('cal-a-x','100'),('cal-a-y','100'),('cal-b-x','200'),('cal-b-y','100')]:
        page.locator('#'+k).fill(v)
    click('atlas-calibrate')
    check('100.00 px / 25 milhas')
    assert page.locator('svg.atlas image').count()==1
    page.reload()
    click('tab-Atlas')
    assert page.locator('svg.atlas image').count()==1
    page.locator('#atlas-destination').select_option('1,0')
    assert 'Ruína QA' not in page.locator('#app').inner_text()
    click('travel')
    assert read()['world']['pos']=='1,0' and read()['world']['miles']==25
    click('poi-qa')
    page.reload()
    click('tab-Atlas')
    assert read()['world']['discoveredPois']==['qa']
    assert read()['world']['hours']==atlas_start_hour+4
    assert page.locator('#atlas-destination').input_value()=='1,0'
    page.locator('summary').filter(has_text='Revisão cartográfica do Mestre').click()
    page.locator('#hex-terrain').fill('floresta')
    page.locator('#hex-hours').fill('12')
    page.locator('#hex-source').fill('Convenção QA')
    click('atlas-terrain-save')
    assert read()['world']['terrainOverrides']['1,0']['hours']==12
    assert page.evaluate("mapFor(world()).get('1,0').terrain")=='floresta'
    page.reload();click('tab-Atlas')
    assert page.evaluate("mapFor(world()).get('1,0').hours")==12
    page.locator('summary').filter(has_text='Revisão cartográfica do Mestre').click()
    click('atlas-terrain-reset')
    assert page.evaluate("mapFor(world()).get('1,0').hours")==4
    click('tab-Cena')
    assert 'Iria' not in page.locator('.tokens').inner_text()
    # Mundo Vivo: agenda, presença, encontro, persistência e desfecho.
    click('tab-Mundo Vivo')
    page.locator('summary').filter(has_text='Controles do Mestre').click()
    page.locator('#wn-name').fill('Guia QA')
    page.locator('#wn-role').fill('Viajante')
    page.locator('#wn-desc').fill('Um NPC de teste.')
    page.locator('#wn-hex').select_option('1,0')
    click('world-npc')
    check('Guia QA')
    click('tab-Cena')
    assert 'Guia QA' in page.locator('.tokens').inner_text()
    click('tab-Mundo Vivo')
    page.locator('summary').filter(has_text='Controles do Mestre').click()
    page.locator('#we-kind').select_option('encounter')
    page.locator('#we-title').fill('Encontro QA')
    page.locator('#we-desc').fill('Uma negociação no caminho.')
    page.locator('#we-delay').fill('1')
    click('world-event')
    click('world-wait-6')
    assert read()['world']['hours']==atlas_start_hour+5
    assert len(read()['world']['living']['pending'])==1
    page.reload()
    click('tab-Mundo Vivo')
    check('Encontro QA')
    assert page.locator('[data-act="world-wait-6"]').is_disabled()
    page.locator('[data-act^="world-resolve-"]').first.click()
    assert not read()['world']['living']['pending']
    check('Encontro encerrado por negociação.')
    page.locator('summary').filter(has_text='Controles do Mestre').click()
    page.locator('#we-kind').select_option('move')
    page.locator('#we-npc').select_option(read()['world']['living']['npcs'][0]['id'])
    page.locator('#we-dest').select_option('0,0')
    page.locator('#we-title').fill('Partida QA')
    page.locator('#we-desc').fill('O guia deixa o local.')
    click('world-event')
    click('world-wait-1')
    click('tab-Cena')
    assert 'Guia QA' not in page.locator('.tokens').inner_text()
    assert read()['world']['living']['npcs'][0]['hex']=='0,0'
    # Facções canônicas, encontro de bioma, economia, coleta e oficina
    click('tab-Mundo Vivo')
    page.locator('summary').filter(has_text='Controles do Mestre').click()
    click('world-load-factions')
    assert len(read()['world']['living']['factions'])==6
    click('world-gen-encounter')
    if read()['world']['living']['pending']:
        click('world-resolve-'+read()['world']['living']['pending'][0])
    before=read()['heroes'][0]['inventario']
    click('world-forage')
    assert read()['pending']['move']=='world-forage'
    page.evaluate("() => {crypto.getRandomValues=a=>{a[0]=0;return a}}")
    click('roll')
    assert read()['events'][-1]['success'] is False
    assert read()['heroes'][0]['inventario']==before
    click('tab-Mundo Vivo')
    click('world-forage')
    page.evaluate("() => {crypto.getRandomValues=a=>{a[0]=18;return a}}")
    click('roll')
    assert any(i['id']=='comp-sucata' for i in read()['heroes'][0]['inventario'])
    click('tab-Mundo Vivo')
    if page.locator('[data-act="workshop-salvage"]').count():
        click('workshop-salvage')
        click('roll')
        click('tab-Mundo Vivo')
    click('workshop-craft')
    click('roll')
    assert any(i['id']=='tocha' for i in read()['heroes'][0]['inventario'])
    # Névoa de guerra no Atlas
    click('tab-Atlas')
    click('atlas-toggle-fog')
    assert read()['world']['fogOfWar'] is True
    assert page.locator('svg.atlas image[clip-path]').count()==1
    click('atlas-toggle-fog')
    assert read()['world']['fogOfWar'] is False
    # Busca no Diário
    click('tab-Diário')
    page.locator('#journal-query').fill('Sucata')
    click('journal-search')
    check('Sucata Numenera')
    # Combate 2D multiadversário com Bestiário + Efeito especial + Negociação
    click('tab-Combate')
    click('combat-add-bestiary')
    click('combat-add-manual')
    page.locator('#combat-tactical-2d').check()
    click('combat-start')
    assert read()['combat']['active'] is True
    assert read()['combat']['tactical2d'] is True
    assert page.locator('svg[aria-label="Mapa tático 2D (metros)"]').is_visible()
    assert page.locator('[data-act="combat-eff-atordoar"]').count()==0, 'Efeito especial não pode aparecer antes de ser conquistado'
    if page.locator('[data-act="combat-negotiate"]').count():
        click('combat-negotiate')
    if read().get('combat',{}).get('active'):
        click('combat-end')
    # Trocar campanha + criação customizada (Foco oficial + Capacidade de Tipo Grau 1) + Comércio + Nave Semeadora (Cap. 26)
    click('tab-Mestre')
    click('dice-d20')
    assert 'rola d20 manual:' in read()['events'][-1]['text']
    click('camp-exit')
    page.locator('#adventure-pick').select_option('nave-semeadora')
    page.locator('#name').fill('Lyra')
    page.locator('summary').filter(has_text='Personalizar ficha clássica').click()
    page.locator('#new-official-focus').select_option(index=1)
    page.locator('#new-type-ab').select_option(index=1)
    click('start-custom')
    click('tab-Mundo Vivo')
    click('trade-buy')
    click('trade-sell')
    click('tab-Cena')
    assert read()['mission']=='nave-semeadora'
    assert read()['scene']=='druissi-praca'
    click('nav-talk-geirn')
    click('nav-talk-theybis')
    click('nav-enter-mezanino')
    assert read()['scene']=='semeadora-mezanino'
    click('nav-circle')
    # Escotilha exige teste; a travessia não pode ocorrer com decisão pendente.
    click('nav-hatch')
    assert read()['pending']['move']=='nav-hatch'
    assert page.locator('[data-act="nav-to-alagada"]').count()==0
    page.evaluate("() => {crypto.getRandomValues=a=>{a[0]=1;return a}}")
    click('roll')
    assert not read()['world']['story'].get('navHatch')
    assert read()['scene']=='semeadora-mezanino'
    assert not read().get('pending')
    # A falha deixa a investigação disponível. A nova tentativa precisa de um novo teste.
    click('nav-hatch')
    page.evaluate("() => {crypto.getRandomValues=a=>{a[0]=18;return a}}")
    click('roll')
    assert read()['world']['story']['navHatch'] is True
    assert not read().get('pending')
    click('nav-to-alagada')
    assert read()['scene']=='semeadora-alagada'
    click('nav-search-water')
    click('nav-to-corredor')
    assert read()['scene']=='semeadora-corredor'
    click('nav-dial')
    click('nav-to-sementes')
    assert read()['scene']=='semeadora-sementes'
    click('nav-extract-sample')
    assert read()['world']['story']['navComplete']=='furtivo-hozai'
    click('nav-to-druissi')
    click('nav-claim-reward')
    assert read()['world']['story']['navRewarded'] is True
    assert read()['heroes'][0]['xp']>=2
    # Voltar para abertura e verificar lista de campanhas salvas + reabertura
    click('tab-Mestre')
    click('camp-exit')
    assert page.locator('[data-act^="camp-load-"]').count()>=2
    page.locator('[data-act^="camp-load-"]').first.click()
    assert read() is not None
    # Integrated atlas package, native-storage adapter and Android Back contract.
    packpage=new_page(viewport={'width':393,'height':850},accept_downloads=True)
    packpage.add_init_script("""window.AndroidStore={
      read:k=>sessionStorage.getItem('native:'+k)||'',
      write:(k,v)=>{sessionStorage.setItem('native:'+k,v);return true},
      remove:k=>{sessionStorage.removeItem('native:'+k);return true}
    }""")
    packpage.on('dialog',lambda d:d.accept())
    packpage.goto((Path(__file__).resolve().parents[1]/'app/src/main/assets/index.html').as_uri())
    def pc(id): packpage.locator('[data-act="'+id+'"]').first.click()
    packpage.locator('#name').fill('Atlas QA');pc('start')
    assert packpage.evaluate("localStorage.getItem('braseiro.cypher.save.v1')===null")
    pc('tab-Atlas')
    import hashlib
    fixture['imageCalibration']=dict(width=400,height=400,sha256=hashlib.sha256(base64.b64decode(png)).hexdigest(),a=dict(q=0,r=0,x=100,y=100),b=dict(q=1,r=0,x=200,y=100),source='Fixture QA')
    package=dict(format='braseiro-atlas-pack-v1',regions=[dict(atlas=fixture,dataUrl='data:image/png;base64,'+png)])
    package_file=Path(tempfile.mkdtemp())/'pack.json'
    fixture['imageCalibration']['sha256']='0'*64
    package_file.write_text(json.dumps(package),encoding='utf-8')
    packpage.locator('#atlas-import').set_input_files(package_file)
    packpage.wait_for_function("document.querySelector('#message').textContent.includes('não corresponde')")
    assert packpage.locator('[data-act="atlas-pack-0"]').count()==0
    fixture['imageCalibration']['sha256']=hashlib.sha256(base64.b64decode(png)).hexdigest()
    package_file=package_file.with_name('pack-valid.json')
    package_file.write_text(json.dumps(package),encoding='utf-8')
    packpage.locator('#atlas-import').set_input_files(package_file)
    pc('atlas-pack-0')
    assert packpage.locator('svg.atlas image').count()==1
    assert packpage.evaluate("JSON.parse(AndroidStore.read('braseiro.cypher.save.v1')).world.atlasData.id")=='qa'
    packpage.reload();pc('tab-Atlas')
    assert packpage.locator('svg.atlas image').count()==1
    pc('tab-Grupo')
    assert packpage.evaluate("window.braseiroBack()")
    assert packpage.locator('svg.atlas image').count()==1
    pc('tab-Mestre')
    with packpage.expect_download() as pd:pc('export')
    backup_path=Path(tempfile.mkdtemp())/'map-backup.json';pd.value.save_as(backup_path)
    assert json.loads(backup_path.read_text())['backupMapImage']['cal']['pixelsPer25Miles']==100
    packpage.evaluate("sessionStorage.clear()")
    packpage.reload()
    packpage.locator('#backup').set_input_files(backup_path)
    packpage.wait_for_function("s?.world?.atlasData?.id==='qa'")
    pc('tab-Atlas')
    assert packpage.locator('svg.atlas image').count()==1
    # A different atlas edition with the same region ID must not replace the original.
    pc('tab-Mundo Vivo')
    packpage.locator('summary').filter(has_text='Controles do Mestre').click()
    packpage.locator('#wn-name').fill('Guia regional')
    packpage.locator('#wn-role').fill('Guia')
    packpage.locator('#wn-desc').fill('NPC persistente.')
    pc('world-npc')
    old_id=packpage.evaluate("s.events.at(-1).id")
    pc('tab-Atlas')
    import copy
    second=copy.deepcopy(package)
    second['regions'][0]['atlas']['name']='Região QA revisada'
    second_file=package_file.with_name('pack-second.json')
    second_file.write_text(json.dumps(second),encoding='utf-8')
    packpage.locator('#atlas-import').set_input_files(second_file)
    pc('atlas-pack-0')
    assert packpage.evaluate("s.world.atlasData.name")=='Região QA revisada'
    assert packpage.evaluate("Object.keys(s.atlasArchive).length")==1
    pc('tab-Mundo Vivo');pc('world-wait-6')
    current_hour=packpage.evaluate('s.world.hours')
    pc('tab-Atlas');pc('atlas-return-'+packpage.evaluate('Object.keys(s.atlasArchive)[0]'))
    assert packpage.evaluate('s.world.hours')==current_hour
    assert packpage.evaluate("s.world.living.npcs.some(n=>n.name==='Guia regional')")
    pc('atlas-return-'+packpage.evaluate("Object.keys(s.atlasArchive).find(k=>s.atlasArchive[k].atlas.name==='Região QA revisada')"))
    pc('tab-Mestre')
    with packpage.expect_download() as pd:pc('export')
    archive_backup=backup_path.with_name('two-regions.json');pd.value.save_as(archive_backup)
    packpage.evaluate("sessionStorage.clear()")
    packpage.reload()
    packpage.locator('#backup').set_input_files(archive_backup)
    packpage.wait_for_function("s?.world?.atlasData?.name==='Região QA revisada'")
    pc('tab-Diário');pc('resume-'+old_id)
    assert packpage.evaluate("s.world.atlasData.name") == fixture['name']
    pc('tab-Atlas')
    assert packpage.locator('svg.atlas image').count()==1
    packpage.close()
    # Same pack preloaded as an APK asset: no import, calibration, or network.
    preloaded=new_page(viewport={'width':393,'height':850})
    preloaded.add_init_script("globalThis.BRASEIRO_PRELOADED_ATLAS="+json.dumps(package))
    preloaded.goto((Path(__file__).resolve().parents[1]/'app/src/main/assets/index.html').as_uri())
    assert preloaded.locator('#adventure-pick').input_value()=='atlas-builtin-0'
    preloaded.locator('#name').fill('Explorador QA')
    preloaded.locator('[data-act="start"]').click()
    assert preloaded.evaluate("s.world.atlasData.id")=='qa'
    preloaded.locator('[data-act="tab-Atlas"]').click()
    assert preloaded.locator('svg.atlas image').count()==1
    assert preloaded.evaluate("localStorage.getItem(imageKey(world()))===null")
    preloaded.reload()
    preloaded.locator('[data-act="tab-Atlas"]').click()
    assert preloaded.locator('svg.atlas image').count()==1
    preloaded.close()
    assert not errors,errors
    print('PASS: mesa móvel, testes, chat, inventário, combate 2D, economia/oficina, névoa, diário, Nave Semeadora e multi-campanha.')
    b.close()
