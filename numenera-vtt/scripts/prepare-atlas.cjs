// Prepare private atlas asset. Never publish generated asset to a public repository.
'use strict';
const fs=require('node:fs'),crypto=require('node:crypto'),Atlas=require('../app/src/main/assets/atlas-core.js');
function prepare(raw){
 if(raw?.format!=='braseiro-atlas-pack-v1'||!Array.isArray(raw.regions)||raw.regions.length<1||raw.regions.length>8)throw Error('Pacote inválido.');
 const ids=new Set();
 for(const r of raw.regions){
  const a=r.atlas,m=a?.imageCalibration,map=Atlas.load(a);
  if(ids.has(a.id)||!map.get(a.start)?.passable||!m||!m.sha256)throw Error('Região duplicada ou incompleta.');ids.add(a.id);
  const match=/^data:image\/(jpeg|png|webp);base64,([A-Za-z0-9+/=]+)$/.exec(r.dataUrl||'');
  if(!match||r.dataUrl.length>8*1024*1024)throw Error('Imagem inválida.');
  const bytes=Buffer.from(match[2],'base64');
  if(bytes.toString('base64')!==match[2]||crypto.createHash('sha256').update(bytes).digest('hex')!==m.sha256)throw Error('Hash da imagem inválido: '+a.id);
  if(match[1]==='jpeg'&&(bytes[0]!==255||bytes[1]!==216)||match[1]==='png'&&!bytes.subarray(0,8).equals(Buffer.from([137,80,78,71,13,10,26,10]))||match[1]==='webp'&&(bytes.toString('ascii',0,4)!=='RIFF'||bytes.toString('ascii',8,12)!=='WEBP'))throw Error('Formato de imagem incompatível.');
  Atlas.calibrate(m.a,m.b,m.width,m.height,m.source);
 }
 return '/* Atlas privado validado durante a montagem do APK. */\nglobalThis.BRASEIRO_PRELOADED_ATLAS = '+JSON.stringify(raw).replace(/\u2028/g,'\\u2028').replace(/\u2029/g,'\\u2029')+';\n';
}
if(require.main===module){const [input,output]=process.argv.slice(2);if(!input||!output)throw Error('Uso: node scripts/prepare-atlas.cjs pacote.json atlas-preloaded.js');const raw=JSON.parse(fs.readFileSync(input,'utf8'));fs.writeFileSync(output,prepare(raw),{mode:0o600});console.log('Atlas preparado: '+raw.regions.length+' regiões / '+raw.regions.reduce((n,r)=>n+r.atlas.hexes.length,0)+' hexágonos');}
module.exports={prepare};
