/* Text-only output: sentence boundaries independent of transport JSON. */
(function(root,factory){const api=factory();if(typeof module==='object')module.exports=api;else root.StreamText=api})(globalThis,()=>{
 function takeSentences(text){let rest=String(text||''),sentences=[];if(/^\s*[\[{]/.test(rest))return {sentences,rest:''};let m;while((m=rest.match(/^([\s\S]*?[.!?]+[”"']?)(\s+)([\s\S]*)$/))){const sentence=m[1].trim();if(sentence)sentences.push(sentence);rest=m[3];}return {sentences,rest};}
 return {takeSentences};
});
