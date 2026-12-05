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
    page.on('dialog',lambda d:d.accept('força') if d.type=='prompt' else d.accept())
    page.set_content(html)
    page.evaluate('''()=>{const items={};Object.defineProperty(window,'localStorage',{value:{getItem:k=>items[k]??null,setItem:(k,v)=>items[k]=String(v),removeItem:k=>delete items[k]}});Object.defineProperty(window,'speechSynthesis',{value:{cancel(){},speak(){},getVoices(){return[]}}});}''')
    for f in files: page.add_script_tag(content=(root/f).read_text())
    page.evaluate("""()=>{PhysicalDice.roll=async sides=>{const a=new Uint32Array(1),limit=Math.floor(4294967296/sides)*sides;do{crypto.getRandomValues(a)}while(a[0]>=limit);return a[0]%sides+1}}""")
    def click(key):page.locator('[data-act="'+key+'"]').first.click(timeout=3000)
    def state():return page.evaluate('JSON.parse(localStorage.getItem(KEY))')
    page.locator('#name').fill('Ada');page.locator('summary').first.click();page.locator('#new-type').select_option('Nano');page.locator('#new-type-ab').select_option('nano-massacre');click('start-custom')
    assert state()['heroes'][0]['abilities']==['nano-massacre']
    click('tab-Combate')
    page.locator('#combat-tactical-2d').check();page.evaluate('()=>{crypto.getRandomValues=a=>{a[0]=19;return a}}')
    # Use actual combat engine to create precise fixture for the UI path.
    page.evaluate('''()=>{const n=C.combatStart(s,action(),{foes:[{id:'qa-foe',name:'Alvo de teste',level:3,maxHp:20,armor:1,damage:3,defense:'velocidade',x:5,y:0}],initiative:{heroi:20},tactical2d:true}).state;publish(n,'Encontro de teste.')}''')
    assert page.locator('[data-act="combat-eff-atordoar"]').count()==0
    click('use-ability-heroi~nano-massacre');assert state()['combat']['order'][state()['combat']['index']]=='inimigos'
    assert state()['combat']['foes'][0]['hp']==13 # force 4 - armor 1 + natural 20 bonus 4
    click('combat-end')
    # Force an earned effect and exercise real buttons, persistence and one-use gate.
    page.evaluate('''()=>{const n=C.combatStart(s,action(),{foes:[{id:'qa-foe2',name:'Alvo de teste 2',level:3,maxHp:20,armor:1,damage:3,defense:'velocidade',x:2,y:0}],initiative:{heroi:20},tactical2d:true}).state;publish(n,'Encontro de teste 2.')}''')
    page.locator('#combat-special').check();click('combat-attack');assert state()['combat']['pendingSpecial']['die']==20
    click('combat-eff-atordoar');assert not state()['combat'].get('pendingSpecial');assert state()['combat']['foes'][0]['effects']['dazed']==1
    click('combat-end');click('tab-Cena')
    # No fallback speech before remote narrative. SSE response is mocked, two distinct calls.
    page.evaluate('''()=>{apiKey='mock-key';world().model='gemini-3.8-flash';world().stream=true;window.calls=[];window.fetch=async (url,opts)=>{let req=JSON.parse(opts.body);calls.push(req);let confirmed=req.systemInstruction.parts[0].text.includes('Narre em texto simples exclusivamente');let text=confirmed?'Ada, o metal está firme. Vocês podem observar a passagem.':'TESTE|intelecto|2\\nTENTATIVA: Observar o pilar\\nSUCESSO: Você nota uma passagem.\\nFALHA: Nada aparece.';return new Response('data: '+JSON.stringify({candidates:[{content:{parts:[{text}]}}]})+'\\n\\n',{headers:{'content-type':'text/event-stream'}});}}''')
    page.locator('#free').fill('Observo um pilar desconhecido');click('act');page.get_by_text('Teste pendente').wait_for(timeout=3000);click('roll');page.wait_for_function("world().line.includes('Vocês podem observar a passagem')",timeout=3000)
    assert page.evaluate("calls.length===2&&calls[0].generationConfig.responseMimeType==='text/plain'&&calls[1].generationConfig.responseMimeType==='text/plain'&&calls[1].generationConfig.thinkingConfig.thinkingLevel==='LOW'")
    assert not state()['world'].get('pendingNarration')
    # The native Gemini bridge emits cumulative text in fragments. Control lines
    # never appear on the scene, in the diary, or as spoken words.
    page.evaluate("""()=>{window.nativeCalls=[];window.spoken=[];world().auto=true;window.AndroidGemini={hasApiKey:()=>true,cancel(){},requestText(raw){let q=JSON.parse(raw);nativeCalls.push(q);const t='FALA\\nAda, o vento muda. Vocês observam uma luz distante.';setTimeout(()=>onAndroidGeminiEvent(JSON.stringify({id:q.id,kind:'partial',text:'FA'})),5);setTimeout(()=>onAndroidGeminiEvent(JSON.stringify({id:q.id,kind:'partial',text:'FALA\\nAda, o vento muda. '})),10);setTimeout(()=>onAndroidGeminiEvent(JSON.stringify({id:q.id,kind:'complete',text:t,route:'sse',acceptedModel:q.model})),20)}};speakStreamChunk=(text)=>spoken.push(text);speak=(text)=>spoken.push(text)}""")
    page.locator('#free').fill('Observo a luz distante sem me deslocar');click('act');page.wait_for_function("world().line.includes('Vocês observam uma luz distante')",timeout=3000)
    assert page.evaluate("nativeCalls.length===1&&nativeCalls[0].emitPartial===true&&nativeCalls[0].body.generationConfig.responseMimeType==='text/plain'&&nativeCalls[0].body.generationConfig.thinkingConfig.thinkingLevel==='LOW'")
    assert page.evaluate("!world().line.includes('FALA')&&!spoken.join(' ').includes('FALA')&&spoken.join(' ').includes('Vocês observam uma luz distante')")
    assert page.evaluate("spoken.join(' ').split('Ada, o vento muda.').length===2")
    assert not errors,errors
    b.close();print('PASS: Chromium DOM real, seleção de capacidade, turno e dano, efeitos especiais, arbitragem e narração SSE mockada.')
