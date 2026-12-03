'use strict';
let context,source,gain,activeSound='',utterance,voiceEpoch=0;
function stopAmbience(){if(source){source.stop();source.disconnect();gain.disconnect();source=null}activeSound=''}
async function ambience(kind,volume){
 if(!volume){stopAmbience();return}
 context??=new AudioContext();await context.resume();
 const profile=String(kind||'').toLowerCase();
 if(profile!==activeSound){
  stopAmbience();
  const buffer=context.createBuffer(1,context.sampleRate*4,context.sampleRate),samples=buffer.getChannelData(0);
  let slow=0;
  for(let i=0;i<samples.length;i++){
   slow=(slow+(Math.random()*2-1)*0.035)/1.035;
   if(profile==='ruína'||profile==='ruina')samples[i]=Math.sin(i*2*Math.PI*75/context.sampleRate)*0.14+slow*0.25;
   else if(profile==='chuva')samples[i]=slow*2.2+(Math.random()*2-1)*0.06;
   else samples[i]=slow*(profile==='rio'||profile==='água'?2.7:1.3);
  }
  source=context.createBufferSource();source.buffer=buffer;source.loop=true;gain=context.createGain();source.connect(gain);gain.connect(context.destination);source.start();activeSound=profile;
 }
 gain.gain.value=volume/100;
}
function sanitizeForSpeech(words){
 let s=String(words||'').trim();
 if(!s)return '';
 if(/^[\[{]/.test(s)||/^\s*(?:system|assistant|prompt|instruções|json|mecânica|status)\s*:/i.test(s))return '';
 s=s.replace(/\[[^\]]+\]/g,'').replace(/<[^>]+>/g,'').replace(/\s+/g,' ').trim();
 return s;
}
function hush(){voiceEpoch++;window.speechSynthesis?.cancel();window.AndroidVoice?.stop()}
function speak(words,w){
 hush();
 const clean=sanitizeForSpeech(words);if(!clean)return;
 if(window.AndroidVoice){AndroidVoice.say(clean,w.rate||1);return}
 if(!window.speechSynthesis)throw Error('Este navegador não disponibiliza voz.');
 utterance=new SpeechSynthesisUtterance(clean);utterance.lang='pt-BR';utterance.rate=w.rate||1;
 const voice=speechSynthesis.getVoices().find(v=>v.name===w.voice);if(voice)utterance.voice=voice;speechSynthesis.speak(utterance);
}
function speakStreamChunk(chunk,w,speaker){
 const clean=sanitizeForSpeech(chunk);if(!clean)return;
 const name=(speaker&&w.castVoices?.[speaker])||w.voice||'';
 if(window.AndroidVoice?.sayWithVoice){AndroidVoice.sayWithVoice(clean,w.rate||1,true,name);return}
 if(window.AndroidVoice?.sayQueued){AndroidVoice.sayQueued(clean,w.rate||1,true);return}
 if(!window.speechSynthesis)return;
 const u=new SpeechSynthesisUtterance(clean);u.lang='pt-BR';u.rate=w.rate||1;
 const voice=speechSynthesis.getVoices().find(v=>v.name===name);if(voice)u.voice=voice;speechSynthesis.speak(u);
}
document.addEventListener('visibilitychange',()=>{if(document.hidden){hush();stopAmbience()}else if(typeof s!=='undefined'&&s&&world().volume)ambience(mapFor(world()).get(world().pos).terrain,world().volume).catch(()=>{})});
