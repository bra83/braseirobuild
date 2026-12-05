/* Text-only output: sentence boundaries independent of transport JSON. */
(function(root,factory){const api=factory();if(typeof module==='object')module.exports=api;else root.StreamText=api})(globalThis,()=>{
 function takeSentences(text){let rest=String(text||''),sentences=[];if(/^\s*[\[{]/.test(rest))return {sentences,rest:''};let m;while((m=rest.match(/^([\s\S]*?[.!?]+[”"']?)(\s+)([\s\S]*)$/))){const sentence=m[1].trim();if(sentence)sentences.push(sentence);rest=m[3];}return {sentences,rest};}
 // SSE framing: retain incomplete UTF-8 and event data across network chunks.
 function createSseParser(onData){let buffer='',data=[];function flush(){if(data.length){const raw=data.join('\n');data=[];if(raw!=='[DONE]')onData(JSON.parse(raw))}}function line(v){if(v.endsWith('\r'))v=v.slice(0,-1);if(!v){flush();return}if(v.startsWith('data:'))data.push(v.slice(5).replace(/^ /,''))}return {push(chunk){buffer+=chunk;let i;while((i=buffer.indexOf('\n'))>=0){line(buffer.slice(0,i));buffer=buffer.slice(i+1)}},end(){if(buffer)line(buffer);buffer='';flush()}}}
 function checkProviderChunk(data){
 if(!data||typeof data!=='object'||Array.isArray(data))throw Error('Resposta inválida do provedor.');
 if(data.error)throw Error(String(data.error.message||'Erro do provedor'));
 if(data.promptFeedback?.blockReason&&data.promptFeedback.blockReason!=='BLOCK_REASON_UNSPECIFIED')throw Error('Solicitação bloqueada pelo provedor: '+data.promptFeedback.blockReason);
 const reason=data.candidates?.[0]?.finishReason;if(reason&&reason!=='STOP'&&reason!=='FINISH_REASON_UNSPECIFIED')throw Error('Resposta interrompida pelo provedor: '+reason);
 }
 // A primeira linha discrimina narrativa de decisão. Nunca envia cabeçalhos à voz.
 function decisionVisible(raw){const text=String(raw||'').replace(/\r\n/g,'\n');const i=text.indexOf('\n');return i>=0&&text.slice(0,i).trim()==='FALA'?text.slice(i+1):'';}
 function parseDecision(raw){const text=String(raw||'').replace(/\r\n/g,'\n').trim();const lines=text.split('\n');const head=lines.shift().trim();if(head==='FALA'){const body=lines.join('\n').trim();if(!body||/^[\[{]/.test(body)||body.length>12000)throw Error('Narração inválida.');return {kind:'fala',text:body};}const m=/^TESTE\|(potencia|velocidade|intelecto)\|(10|[0-9])$/.exec(head);if(!m||lines.length!==3)throw Error('Decisão do Mestre inválida.');const fields=['TENTATIVA:','SUCESSO:','FALHA:'];const values=lines.map((l,i)=>l.startsWith(fields[i])?l.slice(fields[i].length).trim():'');if(values.some(x=>!x||x.length>6000||/^[\[{]/.test(x)))throw Error('Decisão incompleta.');return {kind:'teste',stat:m[1],difficulty:Number(m[2]),description:values[0],success:values[1],failure:values[2]};}
 return {takeSentences,createSseParser,checkProviderChunk,decisionVisible,parseDecision};
});
