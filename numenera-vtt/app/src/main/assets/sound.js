'use strict';
let context,source,gain,activeSound='',utterance,voiceEpoch=0,realTrack=null,realUrl=null,audioRevision=0,nativeAmbience=false;
function currentCast(state,w){return [...state.heroes.filter(h=>state.present.includes(h.id)).map(h=>({id:h.id,name:h.nome})),...MasterKernel.presentNpcs(state,w).map(n=>({id:n.id,name:n.name}))]}
function stopRecording(){if(realTrack){realTrack.pause();realTrack.removeAttribute('src');realTrack.load();realTrack=null}if(realUrl){URL.revokeObjectURL(realUrl);realUrl=null}}
async function playRecording(name,volume,loop=false,revision=++audioRevision){const blob=await SoundLibrary.get(name);if(revision!==audioRevision)return false;if(!blob)throw Error('Gravação não instalada.');stopRecording();let uri;if(typeof blob==='string'){if(!/^audio\/private\/track-\d+\.(mp3|wav)$/.test(blob))throw Error('Caminho de áudio inválido.');uri=blob}else{realUrl=URL.createObjectURL(blob);uri=realUrl}const audio=new Audio(uri);realTrack=audio;audio.loop=loop;audio.volume=Math.min(1,Math.max(0,volume/100));try{await audio.play()}catch(e){if(realTrack===audio)stopRecording();throw e}return revision===audioRevision}

let effectTrack=null,effectUrl=null,effectRevision=0;
function stopEffect(){effectRevision++;if(effectTrack){effectTrack.pause();effectTrack.removeAttribute('src');effectTrack.load();effectTrack=null}if(effectUrl){URL.revokeObjectURL(effectUrl);effectUrl=null}}
async function playEffect(name,volume){stopEffect();const rev=effectRevision,blob=await SoundLibrary.get(name);if(rev!==effectRevision)return false;if(!blob)throw Error('Efeito não instalado.');let uri;if(typeof blob==='string'){if(!/^audio\/private\/track-\d+\.(mp3|wav)$/.test(blob))throw Error('Caminho de áudio inválido.');uri=blob}else{effectUrl=URL.createObjectURL(blob);uri=effectUrl}const a=new Audio(uri);effectTrack=a;a.volume=Math.min(1,Math.max(0,volume/100));a.onended=()=>{if(effectTrack===a)stopEffect()};try{await a.play()}catch(e){if(effectTrack===a)stopEffect();throw e}return rev===effectRevision}
function stopAmbience(){audioRevision++;stopRecording();if(source){source.stop();source.disconnect();gain.disconnect();source=null}activeSound=''}
async function ambience(kind,volume){
 if(nativeAmbience)return;
 if(!volume){stopAmbience();return}
 const rev=++audioRevision;context??=new AudioContext();await context.resume();if(rev!==audioRevision||nativeAmbience)return;
 const sceneProfile=typeof kind==='object'?kind:SoundLibrary.profile(kind),profile=JSON.stringify(sceneProfile),base=sceneProfile.base;
 if(profile===activeSound&&realTrack?.loop){realTrack.volume=volume/100;return}
 let track=null;try{track=SoundLibrary.match(sceneProfile,await SoundLibrary.list())}catch(_){}if(rev!==audioRevision)return;
 if(track){stopAmbience();const playback=++audioRevision;try{const started=await playRecording(track,volume,true,playback);if(started)activeSound=profile;return}catch(e){if(playback!==audioRevision)return;stopRecording()}}
 if(profile!==activeSound){
  stopAmbience();
  const buffer=context.createBuffer(1,context.sampleRate*4,context.sampleRate),samples=buffer.getChannelData(0);
  let slow=0;
  for(let i=0;i<samples.length;i++){
   slow=(slow+(Math.random()*2-1)*0.035)/1.035;
   if(base==='ruina')samples[i]=Math.sin(i*2*Math.PI*75/context.sampleRate)*0.14+slow*0.25;
   else if(base==='chuva')samples[i]=slow*2.2+(Math.random()*2-1)*0.06;
   else samples[i]=slow*(['rio','agua','mar'].includes(base)?2.7:1.3);
  }
  source=context.createBufferSource();source.buffer=buffer;source.loop=true;gain=context.createGain();source.connect(gain);gain.connect(context.destination);source.start();activeSound=profile;
 }
 if(gain)gain.gain.value=volume/100;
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
 if(typeof s!=='undefined'&&s&&w.castVoices&&Object.keys(w.castVoices).length){const router=CastSpeech.createRouter(currentCast(s,w));for(const line of String(words||'').split(/\n+/)){const pieces=StreamText.takeSentences(line+' ');for(const part of [...pieces.sentences,pieces.rest].filter(Boolean)){const speech=router.route(part);speakStreamChunk(speech.text,w,speech.speaker)}router.reset()}return}
 const clean=sanitizeForSpeech(words);if(!clean)return;
 if(window.AndroidVoice?.sayWithVoice){AndroidVoice.sayWithVoice(clean,w.rate||1,false,w.voice||'');return}
 if(window.AndroidVoice){AndroidVoice.say(clean,w.rate||1);return}
 if(!window.speechSynthesis)throw Error('Este navegador não disponibiliza voz.');
 utterance=new SpeechSynthesisUtterance(clean);utterance.lang='pt-BR';utterance.rate=w.rate||1;
 const voice=speechSynthesis.getVoices().find(v=>v.name===w.voice);if(voice)utterance.voice=voice;speechSynthesis.speak(utterance);
}
function speakStreamChunk(chunk,w,speaker){
 const name=(speaker&&w.castVoices?.[speaker])||w.voice||'';
 const clean=sanitizeForSpeech(chunk);if(!clean)return;
 if(window.AndroidVoice?.sayWithVoice){AndroidVoice.sayWithVoice(clean,w.rate||1,true,name);return}
 if(window.AndroidVoice?.sayQueued){AndroidVoice.sayQueued(clean,w.rate||1,true);return}
 if(!window.speechSynthesis)return;
 const u=new SpeechSynthesisUtterance(clean);u.lang='pt-BR';u.rate=w.rate||1;
 const voice=speechSynthesis.getVoices().find(v=>v.name===name);if(voice)u.voice=voice;speechSynthesis.speak(u);
}
document.addEventListener('visibilitychange',()=>{if(document.hidden){hush();stopEffect();stopAmbience();nativeAmbience=false}else if(typeof s!=='undefined'&&s&&world().volume)ambience(ambientProfile(world()),world().volume).catch(()=>{})});
