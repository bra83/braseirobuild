'use strict';
const mediaChannels = {music:'Trilha musical',ambience:'Ambiente gravado',effect:'Efeito sonoro'};
function recordedAudio(){
 if(!window.TableAudio)return '';
 return '<section><h2>Biblioteca de áudio</h2>'+Object.entries(mediaChannels).map(([id,label])=>{
  const name=TableAudio.name(id);
  return '<article><h3>'+label+'</h3><p>'+esc(name||'Nenhuma faixa selecionada')+'</p>'+btn('audio-choose-'+id,'Escolher arquivo')+' '+btn('audio-play-'+id,'Ouvir',!name)+' '+btn('audio-stop-'+id,'Parar',!name)+'<label>Volume<input type="range" data-channel="'+id+'" min="0" max="100" value="'+TableAudio.level(id)+'"></label></article>';
 }).join('')+'</section>';
}
function diceAppearance(){
 const w=s?world():{};
 return {material:w.diceMaterial||'metal',texture:'martelado',edge:'metálica',baseColor:themePalette(w.theme)[3],sound:w.diceSound!==false};
}
const themeNames={classic:'Braseiro clássico',arcane:'Arcano',realms:'Reinos',forest:'Floresta',infernal:'Infernal',frost:'Gelo',parchment:'Pergaminho'};
const palettes={
 "arcane": [
  "#0f0a19",
  "#1f1631",
  "#372655",
  "#d2b1ff",
  "#f6efff",
  "#beaed8",
  "#84305c",
  "#5b3a9d",
  "#191028",
  "#0b0813",
  "#654796",
  "#181126",
  "#714ea0",
  "#9d8bb6"
 ],
 "realms": [
  "#071121",
  "#10233d",
  "#1c375b",
  "#ebbe4a",
  "#ebf3ff",
  "#9fb8d3",
  "#8e343e",
  "#2a6f84",
  "#09192f",
  "#050d19",
  "#305377",
  "#0c1d32",
  "#3b6085",
  "#7e9ab8"
 ],
 "forest": [
  "#0a1611",
  "#162b1f",
  "#26432f",
  "#cfb55e",
  "#edf4e2",
  "#a7bc99",
  "#84372d",
  "#377e4c",
  "#0e1f16",
  "#07100c",
  "#47674c",
  "#12241b",
  "#4c7152",
  "#899f7e"
 ],
 "infernal": [
  "#120a0a",
  "#2a1614",
  "#48211b",
  "#f49e45",
  "#ffedde",
  "#ca9e89",
  "#ae2d23",
  "#865326",
  "#1f0d0d",
  "#0d0707",
  "#703327",
  "#221211",
  "#7c392b",
  "#a97d6c"
 ],
 "frost": [
  "#08131d",
  "#132736",
  "#213e50",
  "#b1e2f5",
  "#eff9ff",
  "#a4c3d2",
  "#773a48",
  "#357482",
  "#0b1c29",
  "#050d14",
  "#416579",
  "#0f212e",
  "#4c7489",
  "#84a6b7"
 ],
 "parchment": [
  "#1e1710",
  "#392b1c",
  "#533e26",
  "#ebc169",
  "#fbeecf",
  "#cdb790",
  "#913427",
  "#537442",
  "#2a1f14",
  "#17110c",
  "#705736",
  "#302418",
  "#7e603a",
  "#af976f"
 ],
 "classic": [
  "#171311",
  "#2c241f",
  "#3a2f27",
  "#d6ab52",
  "#f2e8d3",
  "#bbae97",
  "#962d28",
  "#3a784d",
  "#1e1814",
  "#120f0d",
  "#524437",
  "#1f1a17",
  "#5f4d3b",
  "#918474"
 ]
};
function themePalette(id){return Object.hasOwn(palettes,id)?palettes[id]:palettes.classic;}
let appliedTheme;
function applyTableTheme(name){
 const id=Object.hasOwn(palettes,name)?name:'classic';
 if(appliedTheme===id || !document.documentElement)return;
 const colors=themePalette(id);
 ['bg','surface','panel2','gold','ink','dim','red','green','header','footer','edge','input','input-edge','hint'].forEach((k,i)=>document.documentElement.style.setProperty('--table-'+k,colors[i]));
 window.AndroidTable?.palette?.(JSON.stringify(colors));
 appliedTheme=id;
}
function appearanceControls(w){
 return '<section><h2>Aparência da mesa</h2>'+field('theme','Tema',Object.entries(themeNames).map(([k,v])=>option(k,v,w.theme||'classic')).join(''))+field('diceMaterial','Material dos dados',['metal','madeira','osso','pedra','cristal','vidro','couro'].map(m=>option(m,m,w.diceMaterial||'metal')).join(''))+'</section>';
}

function castVoicePanel(w,voices){
 if(!voices.length)return '';
 return '<section><h2>Voz dos personagens</h2>'+s.heroes.map(h=>field('cast-voice-'+h.id,h.nome,option('','Usar voz da narração','')+voices.map(n=>option(n,n,w.castVoices?.[h.id])).join(''))+btn('cast-sample-'+h.id,'Ouvir amostra')).join('')+'</section>';
}
