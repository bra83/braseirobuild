// Prepare private atlas asset. Never publish generated asset to a public repository.
'use strict';
const fs=require('node:fs'),crypto=require('node:crypto'),Atlas=require('../app/src/main/assets/atlas-core.js');
function dimensions(bytes,kind){
 if(kind==='png'&&bytes.length>=33&&bytes.toString('ascii',12,16)==='IHDR')return [bytes.readUInt32BE(16),bytes.readUInt32BE(20)];
 if(kind==='jpeg'){let i=2;while(i+3<bytes.length){if(bytes[i++]!==255)break;while(bytes[i]===255)i++;const marker=bytes[i++];if(marker===0xd9||marker===0xda)break;if(marker===1||marker>=0xd0&&marker<=0xd7)continue;if(i+2>bytes.length)break;const len=bytes.readUInt16BE(i);if(len<2||i+len>bytes.length)break;if([0xc0,0xc1,0xc2,0xc3,0xc5,0xc6,0xc7,0xc9,0xca,0xcb,0xcd,0xce,0xcf].includes(marker)&&len>=8)return [bytes.readUInt16BE(i+5),bytes.readUInt16BE(i+3)];i+=len}}
 if(kind==='webp'&&bytes.length>=30){const tag=bytes.toString('ascii',12,16);if(tag==='VP8X')return [1+bytes.readUIntLE(24,3),1+bytes.readUIntLE(27,3)];if(tag==='VP8L'&&bytes[20]===0x2f){const bits=bytes.readUInt32LE(21);return [1+(bits&0x3fff),1+((bits>>>14)&0x3fff)]}if(tag==='VP8 '&&bytes[23]===0x9d&&bytes[24]===1&&bytes[25]===0x2a)return [bytes.readUInt16LE(26)&0x3fff,bytes.readUInt16LE(28)&0x3fff]}
 throw Error('Dimensões da imagem não reconhecidas.');
}
function prepare(raw,{release=false}={}){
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
  const [width,height]=dimensions(bytes,match[1]);if(width!==m.width||height!==m.height)throw Error('Dimensões declaradas não correspondem à imagem: '+a.id);
  const cal=Atlas.calibrate(m.a,m.b,width,height,m.source);
  if(!map.has(m.a.q+','+m.a.r)||!map.has(m.b.q+','+m.b.r))throw Error('Pontos de controle fora da grade: '+a.id);
  if(m.ruler){const scale=m.ruler.spanPixels*25/m.ruler.miles;if(!Number.isFinite(scale)||scale<=0||Math.abs(scale/cal.pixelsPer25Miles-1)>.05)throw Error('Escala incompatível com a régua: '+a.id)}
  if(release){if(width<3000||height<2000)throw Error('Imagem abaixo da resolução de entrega: '+a.id);if(a.hexes.length<1000)throw Error('Região de amostra não permitida: '+a.id)}
 }
 if(release&&raw.regions.reduce((n,r)=>n+r.atlas.hexes.length,0)<8000)throw Error('Atlas incompleto: mínimo de 8.000 hexágonos para este projeto.');
 {
 }
 return '/* Atlas privado validado durante a montagem do APK. */\nglobalThis.BRASEIRO_PRELOADED_ATLAS = '+JSON.stringify(raw).replace(/\u2028/g,'\\u2028').replace(/\u2029/g,'\\u2029')+';\n';
}
if(require.main===module){const [input,output]=process.argv.slice(2);if(!input||!output)throw Error('Uso: node scripts/prepare-atlas.cjs pacote.json atlas-preloaded.js');const raw=JSON.parse(fs.readFileSync(input,'utf8'));fs.writeFileSync(output,prepare(raw,{release:process.env.NUMENERA_QA_LITE!=='1'}),{mode:0o600});console.log('Atlas preparado: '+raw.regions.length+' regiões / '+raw.regions.reduce((n,r)=>n+r.atlas.hexes.length,0)+' hexágonos');}
module.exports={prepare,dimensions};
