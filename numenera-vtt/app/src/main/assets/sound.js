'use strict';
let context,source,gain,activeSound='',utterance;
function stopAmbience(){if(source){source.stop();source.disconnect();gain.disconnect();source=null}activeSound=''}
async function ambience(kind,volume){
 if(!volume){stopAmbience();return}
 context??=new AudioContext();await context.resume();
 if(kind!==activeSound){stopAmbience();const buffer=context.createBuffer(1,context.sampleRate*4,context.sampleRate),samples=buffer.getChannelData(0);
 let slow=0;for(let i=0;i<samples.length;i++){slow=(slow+(Math.random()*2-1)*0.035)/1.035;samples[i]=kind==='ruína'?Math.sin(i*2*Math.PI*75/context.sampleRate)*0.14+slow*0.25:slow*(kind==='rio'||kind==='água'?2.7:1.3)}
 source=context.createBufferSource();source.buffer=buffer;source.loop=true;gain=context.createGain();source.connect(gain);gain.connect(context.destination);source.start();activeSound=kind}
 gain.gain.value=volume/100;
}
function hush(){window.speechSynthesis?.cancel();window.AndroidVoice?.stop()}
function speak(words,w){
 hush();if(window.AndroidVoice){AndroidVoice.say(words,w.rate);return}
 if(!window.speechSynthesis)throw Error('Este navegador não disponibiliza voz.');
 utterance=new SpeechSynthesisUtterance(words);utterance.lang='pt-BR';utterance.rate=w.rate;
 const voice=speechSynthesis.getVoices().find(v=>v.name===w.voice);if(voice)utterance.voice=voice;speechSynthesis.speak(utterance)
}
document.addEventListener('visibilitychange',()=>{if(document.hidden){hush();stopAmbience()}else if(s&&world().volume)ambience(mapFor(world()).get(world().pos).terrain,world().volume).catch(()=>{})});
