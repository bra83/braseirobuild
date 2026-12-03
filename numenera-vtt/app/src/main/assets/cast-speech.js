/* Route explicit named dialogue to the voices of present actors only. */
(function(root){'use strict';
function createRouter(cast=[]){const names=new Map(cast.map(a=>[String(a.name).trim().toLocaleLowerCase('pt-BR'),a.id]));let speaker=null;
return {route(sentence){let text=String(sentence||'').trim();const m=/^([^:\n]{1,100}):\s*[“"]\s*/.exec(text);if(m){speaker=names.get(m[1].trim().toLocaleLowerCase('pt-BR'))||null;if(speaker)text=text.slice(m[0].length)}const id=speaker;if(/[”"]\s*$/.test(text)){speaker=null;if(id)text=text.replace(/[”"]\s*$/,'').trim()}return {text,speaker:id}},reset(){speaker=null}}}
const api={createRouter};if(typeof module==='object'&&module.exports)module.exports=api;else root.CastSpeech=api})(globalThis);
