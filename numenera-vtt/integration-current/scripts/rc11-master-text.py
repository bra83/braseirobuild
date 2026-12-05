from pathlib import Path
import sys
root=Path(sys.argv[1]);p=root/'stream-text.js';s=p.read_text();u=root/'ui.js';v=u.read_text()
def rep(s,a,b,n=1):
 assert s.count(a)==n,(s.count(a),a[:100]);return s.replace(a,b)
s=rep(s,' return {takeSentences,createSseParser,checkProviderChunk};', ''' // A primeira linha discrimina narrativa de decisão. Nunca envia cabeçalhos à voz.
 function decisionVisible(raw){const text=String(raw||'').replace(/\\r\\n/g,'\\n');const i=text.indexOf('\\n');return i>=0&&text.slice(0,i).trim()==='FALA'?text.slice(i+1):'';}
 function parseDecision(raw){const text=String(raw||'').replace(/\\r\\n/g,'\\n').trim();const lines=text.split('\\n');const head=lines.shift().trim();if(head==='FALA'){const body=lines.join('\\n').trim();if(!body||/^[\\[{]/.test(body)||body.length>12000)throw Error('Narração inválida.');return {kind:'fala',text:body};}const m=/^TESTE\\|(potencia|velocidade|intelecto)\\|(10|[0-9])$/.exec(head);if(!m||lines.length!==3)throw Error('Decisão do Mestre inválida.');const fields=['TENTATIVA:','SUCESSO:','FALHA:'];const values=lines.map((l,i)=>l.startsWith(fields[i])?l.slice(fields[i].length).trim():'');if(values.some(x=>!x||x.length>6000||/^[\\[{]/.test(x)))throw Error('Decisão incompleta.');return {kind:'teste',stat:m[1],difficulty:Number(m[2]),description:values[0],success:values[1],failure:values[2]};}
 return {takeSentences,createSseParser,checkProviderChunk,decisionVisible,parseDecision};''')
a=v.index('function parseMasterJson(raw){');b=v.index('function normalizeStatName',a);v=v[:a]+v[b:]
v=rep(v,'const instruction=baseGuard+', 'const decision=!chat&&!narrative,spoken=narrative||decision;const instruction=baseGuard+')
a=v.index("'Retorne JSON válido.");b=v.index("');",a);v=v[:a]+''' 'Responda em texto simples. Primeira linha obrigatória: FALA quando não houver teste. A partir da segunda linha, escreva apenas narração em português brasileiro. Se houver incerteza com consequência, use exatamente quatro linhas: TESTE|potencia (ou velocidade ou intelecto)|dificuldade inteira de 0 a 10; TENTATIVA: descrição; SUCESSO: consequência possível; FALHA: consequência possível. Substitua os pontos de decisão por valores reais, sem ponto e vírgula. Não escreva JSON, Markdown ou cercas de código. Nunca conceda itens, XP, viagens ou presença de PNJs por texto.'''+v[b:]
v=rep(v,'if(narrative&&w.auto)hush();','if(spoken&&w.auto)hush();')
v=rep(v,"responseMimeType:chat||narrative?'text/plain':'application/json'","responseMimeType:'text/plain'",2)
v=rep(v," const safeSentence=sentence=>{", " const safeSentence=sentence=>{")
a=v.index(' try{\n  let words=',v.index('async function remote'))
v=v[:a]+''' // Render and speak only visible fiction; never leak test outcomes or control lines.
 let visibleLen=0,speechBuf='';
 function consumeVisible(full){if(!spoken)return false;if(narrative&&/^\\s*[\\[{]/.test(full))throw Error('O Mestre devolveu dados estruturados em vez de narração.');const visible=decision?StreamText.decisionVisible(full):full;if(!visible)return false;const delta=visible.slice(visibleLen);visibleLen=visible.length;if(!delta)return false;if(delta.trim())sawNarrative=true;liveNarration=MasterKernel.NarrativeGuardService.sanitize(visible);if(get('result'))get('result').textContent=liveNarration;if(w.auto&&speechToken===voiceEpoch){speechBuf+=delta;const chunks=StreamText.takeSentences(speechBuf);speechBuf=chunks.rest;for(const sentence of chunks.sentences)safeSentence(sentence)}return true;}
 function flushVisible(){if(spoken&&w.auto&&speechToken===voiceEpoch&&speechBuf.trim())safeSentence(speechBuf);speechBuf='';}
'''+v[a:]
v=rep(v,"    let speechBuf='',emittedLen=0;",'')
a=v.index("     if(ev.kind==='partial'){");b=v.index("     if(ev.kind==='error'){",a);v=v[:a]+'''     if(ev.kind==='partial'){try{consumeVisible(String(ev.text||''))}catch(err){finish(err);controller.abort('invalid')}return;}
     if(ev.kind==='complete'){try{if(useStream&&ev.route!=='direct'){consumeVisible(String(ev.text||''));flushVisible()}finish(null,ev)}catch(err){finish(err)}return;}
'''+v[b:]
v=rep(v,'emitPartial:narrative,body:baseBody','emitPartial:spoken,body:baseBody')
v=rep(v,"const reader=response.body.getReader(),dec=new TextDecoder();let speechBuf='';","const reader=response.body.getReader(),dec=new TextDecoder();")
a=v.index('      if(narrative&&/^\\s*[' ,v.index('const parser=StreamText.createSseParser'));b=v.index('\n     });',a);v=v[:a]+'''      if(consumeVisible(out))emitted=true;'''+v[b:]
v=rep(v,'if(narrative&&w.auto&&speechToken===voiceEpoch&&speechBuf.trim())safeSentence(speechBuf);','flushVisible();')
v=rep(v,'if(narrative)hush();','if(spoken)hush();')
v=rep(v,'if(world().auto&&world().stream===false)speak(clean,world());','if(world().auto&&!lastStreamMetrics?.stream)speak(clean,world());')
v=rep(v,'result=parseMasterJson(rawReply)','result=StreamText.parseDecision(rawReply)')
v=rep(v,'publish(n,clean);return;','publish(n,clean,{silent:!!lastStreamMetrics?.stream});return;')
p.write_text(s);u.write_text(v)
