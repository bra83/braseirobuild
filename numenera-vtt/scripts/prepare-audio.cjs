'use strict';
const fs=require('node:fs'),path=require('node:path'),crypto=require('node:crypto');
const bases=new Set(['floresta','planicie','estrada','deserto','montanha','rio','agua','chuva','cidade','mar','ruina']);
function prepare(raw,assets,{release=false}={}){
 if(raw?.format!=='braseiro-audio-pack-v1'||!Array.isArray(raw.tracks)||raw.tracks.length<1||raw.tracks.length>1500)throw Error('Pacote de áudio inválido.');
 let total=0;const names=new Set(),files=[],covered=new Set();
 for(const [i,t] of raw.tracks.entries()){
  if(typeof t.name!=='string'||!t.name.trim()||t.name.length>200||names.has(t.name)||/[\\/\x00-\x1f]/.test(t.name)||!/\.(mp3|wav)$/i.test(t.name)||!Array.isArray(t.bases)||t.bases.some(x=>!bases.has(x))||!['any','day','night'].includes(t.period)||!Number.isFinite(t.duration)||t.duration<=0||t.duration>7200||typeof t.base64!=='string'||t.base64.length>134217728||!/^[A-Za-z0-9+/]+={0,2}$/.test(t.base64))throw Error('Faixa inválida: '+t.name);
  const data=Buffer.from(t.base64,'base64'),ext=t.name.toLowerCase().endsWith('.wav')?'wav':'mp3';total+=data.length;
  if(!data.length||total>512*1024*1024||crypto.createHash('sha256').update(data).digest('hex')!==t.sha256)throw Error('Hash ou tamanho incorreto: '+t.name);
  if(ext==='wav'?(data.length<44||data.toString('ascii',0,4)!=='RIFF'||data.toString('ascii',8,12)!=='WAVE'):(data.length<4||!(data.toString('ascii',0,3)==='ID3'||data[0]===255&&(data[1]&224)===224)))throw Error('Formato de áudio incorreto: '+t.name);
  names.add(t.name);t.bases.forEach(x=>covered.add(x));files.push({data,track:{name:t.name,bases:t.bases,period:t.period,duration:t.duration,kind:t.bases.length?'ambient':(/sword|door|wood-crackling/i.test(t.name)?'effect':'music'),url:'audio/private/track-'+i+'.'+ext}});
 }
 if(release&&(!['chuva','floresta','rio','cidade','planicie'].every(x=>covered.has(x))||!files.some(x=>x.track.period==='night')))throw Error('Pacote privado sem cobertura ambiental mínima.');
 const dest=path.join(assets,'audio/private');fs.rmSync(dest,{recursive:true,force:true});fs.mkdirSync(dest,{recursive:true});
 for(const f of files)fs.writeFileSync(path.join(assets,f.track.url),f.data,{mode:0o600});
 const manifest=files.map(f=>f.track);fs.writeFileSync(path.join(assets,'audio-preloaded.js'),'globalThis.BRASEIRO_PRIVATE_AUDIO='+JSON.stringify(manifest).replace(/</g,'\\u003c')+';\n',{mode:0o600});return manifest;
}
if(require.main===module){try{const tracks=prepare(JSON.parse(fs.readFileSync(process.argv[2],'utf8')),process.argv[3],{release:process.env.NUMENERA_QA_LITE!=='1'});console.log(tracks.length+' gravações privadas verificadas e incluídas.')}catch(e){console.error(e.message);process.exit(1)}}
module.exports={prepare};
