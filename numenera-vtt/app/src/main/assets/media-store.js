/* Braseiro Numenera: Módulo de Mídia (Geração, Importação, Prévia e Armazenamento Privado). */
(function(root,factory){const api=factory();if(typeof module==='object')module.exports=api;else root.MediaStore=api;})(globalThis,()=>{
 'use strict';
 const DB_NAME='braseiro_media_v1',STORE='media';
 function openDb(){
  return new Promise((resolve,reject)=>{
   if(typeof indexedDB==='undefined')return reject(Error('IndexedDB indisponível'));
   const req=indexedDB.open(DB_NAME,1);
   req.onupgradeneeded=()=>{if(!req.result.objectStoreNames.contains(STORE))req.result.createObjectStore(STORE,{keyPath:'id'})};
   req.onsuccess=()=>resolve(req.result);
   req.onerror=()=>reject(req.error);
  });
 }
 async function saveRecord(rec){
  if(globalThis.AndroidMedia?.saveMedia&&rec.dataUrl){
   globalThis.AndroidMedia.saveMedia(rec.id,rec.dataUrl);
  }
  try{
   const db=await openDb();
   await new Promise((res,rej)=>{const tx=db.transaction(STORE,'readwrite');tx.objectStore(STORE).put(rec);tx.oncomplete=res;tx.onerror=()=>rej(tx.error)});
   db.close();
  }catch(_){
   try{localStorage.setItem('braseiro.media.'+rec.id,JSON.stringify(rec))}catch(__){}
  }
  return rec;
 }
 async function getRecord(id){
  if(!id)return null;
  try{
   const db=await openDb();
   const rec=await new Promise((res,rej)=>{const tx=db.transaction(STORE,'readonly');const r=tx.objectStore(STORE).get(id);r.onsuccess=()=>res(r.result||null);r.onerror=()=>rej(r.error)});
   db.close();
   if(rec)return rec;
  }catch(_){}
  if(globalThis.AndroidMedia?.readMedia){
   const d=globalThis.AndroidMedia.readMedia(id);
   if(d)return {id,dataUrl:d};
  }
  try{return JSON.parse(localStorage.getItem('braseiro.media.'+id)||'null')}catch(_){return null}
 }
 async function deleteRecord(id){
  if(globalThis.AndroidMedia?.deleteMedia)globalThis.AndroidMedia.deleteMedia(id);
  try{
   const db=await openDb();
   await new Promise((res,rej)=>{const tx=db.transaction(STORE,'readwrite');tx.objectStore(STORE).delete(id);tx.oncomplete=res;tx.onerror=()=>rej(tx.error)});
   db.close();
  }catch(_){}
  try{localStorage.removeItem('braseiro.media.'+id)}catch(_){}
 }
 function buildScenePrompt({place,weather,time,entities,revealedSummary}){
  return `Ilustração de RPG ciência-fantasia (Nono Mundo / Numenera): ${place||'ruína antiga'}. Clima: ${weather||'céu limpo'}, horário: ${time||'tarde'}. Presentes: ${entities||'viajantes'}. ${revealedSummary||''} Sem texto na imagem, sem interface, atmosfera pictórica detalhada.`.trim();
 }
 function buildPortraitPrompt({name,tipo,descritor,foco,appearance}){
  return `Retrato de personagem de RPG Nono Mundo (Numenera): ${name||'Explorador'}, ${descritor||''} ${tipo||''} (${foco||''}). ${appearance||'Equipamento estranho de metal e tecido antigo'}. Enquadramento busto para token redondo, sem texto.`.trim();
 }
 async function generateImageWithGemini({apiKey,model='gemini-3.1-flash-image',prompt}){
  if(!apiKey)throw Error('Chave Gemini necessária para geração interna. Você pode gerar externamente no aplicativo Gemini e importar a imagem.');
  const m=String(model||'gemini-3.1-flash-image').replace(/^models\//,'').trim();
  const endpoint='https://generativelanguage.googleapis.com/v1beta/models/'+encodeURIComponent(m)+':generateContent';
  const res=await fetch(endpoint,{
   method:'POST',
   headers:{'Content-Type':'application/json','x-goog-api-key':apiKey.trim()},
   body:JSON.stringify({contents:[{role:'user',parts:[{text:prompt}]}],generationConfig:{responseModalities:['IMAGE','TEXT']}})
  });
  if(!res.ok){const txt=await res.text().catch(()=>'');throw Error(`Geração de imagem (${m}) HTTP ${res.status}: ${txt.slice(0,160)}`)}
  const data=await res.json();
  const parts=data.candidates?.[0]?.content?.parts||[];
  const imgPart=parts.find(p=>p.inlineData?.data);
  if(!imgPart)throw Error('O provedor não retornou bytes de imagem.');
  const mime=imgPart.inlineData.mimeType||'image/png';
  return {mime,dataUrl:`data:${mime};base64,${imgPart.inlineData.data}`,model:m};
 }
 return {saveRecord,getRecord,deleteRecord,buildScenePrompt,buildPortraitPrompt,generateImageWithGemini};
});
