'use strict';
const mediaChannels = {music:'Trilha musical',ambience:'Ambiente gravado',effect:'Efeito sonoro'};
function recordedAudio(){
 if(!window.TableAudio)return '';
 return '<section><h2>Biblioteca de áudio</h2>'+Object.entries(mediaChannels).map(([id,label])=>{
  const name=TableAudio.name(id);
  return '<article><h3>'+label+'</h3><p>'+esc(name||'Nenhuma faixa selecionada')+'</p>'+btn('native-audio-choose-'+id,'Escolher arquivo')+' '+btn('native-audio-play-'+id,'Ouvir',!name)+' '+btn('native-audio-stop-'+id,'Parar',!name)+'<label>Volume<input type="range" data-channel="'+id+'" min="0" max="100" value="'+TableAudio.level(id)+'"></label></article>';
 }).join('')+'</section>';
}
function castVoicePanel(w,voices){
 if(!voices.length)return '';
 return '<section><h2>Voz dos personagens</h2>'+[...s.heroes.map(h=>({id:h.id,name:h.nome})),...MasterKernel.presentNpcs(s,w).map(n=>({id:n.id,name:n.name}))].map(h=>field('cast-voice-'+h.id,esc(h.name),option('','Usar voz da narração',w.castVoices?.[h.id]||'')+voices.map(n=>option(n,n,w.castVoices?.[h.id])).join(''))+btn('cast-sample-'+h.id,'Ouvir amostra')).join('')+'</section>';
}
