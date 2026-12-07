import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { speakNarration, stopNarration, splitNarrationBlocks } from '../app/src/main/assets/vtt/js/ui/tts.mjs';
const root=process.cwd();
const native=readFileSync(join(root,'app/src/main/java/com/braseiro/starwarsedge/TtsBridge.java'),'utf8');
const gemini=readFileSync(join(root,'app/src/main/java/com/braseiro/starwarsedge/GeminiBridge.java'),'utf8');
const web=readFileSync(join(root,'app/src/main/assets/vtt/js/ui/tts.mjs'),'utf8');
test('Android TTS divide texto longo e usa QUEUE_ADD depois do primeiro bloco',()=>{
  assert.match(native,/splitForSpeech/); assert.match(native,/getMaxSpeechInputLength/);
  assert.match(native,/QUEUE_FLUSH:TextToSpeech\.QUEUE_ADD/); assert.match(native,/queued_initializing/);
});
test('Gemini TTS tem executor dedicado, primeiro bloco curto e fila de reprodução',()=>{
  assert.match(gemini,/ttsExecutor = Executors\.newSingleThreadExecutor/);
  assert.match(gemini,/splitTtsTextStreaming\(text\)/); assert.match(gemini,/splitTtsText\(text,300\)/);
  assert.match(gemini,/ttsPlaybackQueue/); assert.match(gemini,/tts_chunk_ready/); assert.match(gemini,/prepareAsync\(\)/);
});
test('fallback Web Speech narra blocos em sequência e preserva texto e idioma',()=>{
  const text=Array.from({length:80},(_,i)=>'Frase '+i+' da aventura espacial.').join(' ');
  const expected=splitNarrationBlocks(text);
  assert.ok(expected.length>1);
  const spoken=[];let cancelled=0;
  const speech={speak:u=>spoken.push(u),cancel:()=>{cancelled++}};
  class Utterance {constructor(text){this.text=text}}
  const result=speakNarration(text,{speech,Utterance,rate:1.2});
  assert.equal(result.chunks,expected.length);
  assert.equal(spoken.length,1);
  for(let i=0;i<expected.length;i++){
    assert.equal(spoken[i].text,expected[i]);
    assert.equal(spoken[i].lang,'pt-BR');
    assert.equal(spoken[i].rate,1.2);
    spoken[i].onend();
  }
  assert.equal(spoken.length,expected.length);
  assert.equal(spoken.map(u=>u.text).join(' '),text);
  assert.equal(cancelled,1);
});
test('fallback Web Speech ignora callbacks de gerações canceladas ou substituídas',()=>{
  const text='Uma frase da galáxia. '.repeat(100);
  const spoken=[];
  const speech={speak:u=>spoken.push(u),cancel:()=>{}};
  class Utterance {constructor(text){this.text=text}}
  speakNarration(text,{speech,Utterance});
  const stale=spoken[0];
  speakNarration(text,{speech,Utterance});
  const active=spoken[1];
  stale.onend();stale.onerror({error:'network'});
  assert.equal(spoken.length,2);
  assert.equal(stopNarration({speech}),true);
  active.onend();active.onerror({error:'network'});
  assert.equal(spoken.length,2);
});
