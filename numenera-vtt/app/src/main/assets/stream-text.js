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
 return {takeSentences,createSseParser,checkProviderChunk};
});
