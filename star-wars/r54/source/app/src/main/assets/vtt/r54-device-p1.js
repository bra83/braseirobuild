/* R54_DEVICE_P1 — real Android interaction repair. */
(()=>{'use strict';
 if(window.__R54_DEVICE_P1__)return;window.__R54_DEVICE_P1__=true;
 const KEY='braseiro.starwars.edge.state.v1',PHOTO='braseiro.starwars.character.photo.v1';
 const norm=v=>String(v||'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase().replace(/[^a-z0-9]+/g,' ').trim();
 const route=()=>new URLSearchParams(location.search).get('screen')||'00';
 const arr=v=>Array.isArray(v)?v:(v&&typeof v==='object'?Object.values(v):[]);
 function parse(v){if(v&&typeof v==='object')return v;try{return JSON.parse(String(v||''))}catch{return null}}
 function call(name,...args){try{const b=window.BraseiroGameBridge,f=b?.[name];if(typeof f!=='function')return null;return parse(f.apply(b,args))||f.apply(b,args)}catch{return null}}
 function state(){const r=call('readState');return r?.ok?r.data:null}
 function esc(v){return String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]))}
 function addStyle(){if(document.getElementById('r54-device-p1-style'))return;const e=document.createElement('style');e.id='r54-device-p1-style';e.textContent=`
 .r54-character-portrait{width:min(54vw,230px)!important;max-width:230px!important;margin:12px auto 18px!important;overflow:visible!important;background:transparent!important;border:0!important}
 .r54-character-portrait img{width:100%!important;aspect-ratio:3/4!important;height:auto!important;object-fit:cover!important;border:1px solid rgba(212,157,66,.6)!important;border-radius:10px!important;background:#070a0d!important}
 .r54-character-portrait figcaption{padding:7px 0!important;text-align:center!important;background:transparent!important}
 .r54-p1-char-actions{display:grid!important;grid-template-columns:1fr 1fr!important;gap:8px!important;margin-top:8px!important}
 .r54-p1-char-actions button,.r54-p1-btn{min-height:44px!important;border:1px solid #9e7737!important;border-radius:10px!important;background:#151a1e!important;color:#eee6d8!important;font-weight:800!important;padding:8px 10px!important}
 .r54-btn-gemini-char{grid-column:1 / -1!important;border-color:#38bdf8!important;background:linear-gradient(135deg,#0c2233,#132f4c)!important;color:#7dd3fc!important;box-shadow:0 2px 8px rgba(56,189,248,.25)!important;letter-spacing:.5px!important}
 .r54-btn-gemini-char:active{background:#081b29!important;transform:scale(.98)!important}
 .r54-p1-char-status{grid-column:1 / -1!important;font-size:11px!important;color:#7dd3fc!important;text-align:center!important;min-height:16px!important;line-height:1.3!important}
 .r54-p1-world-map{margin:12px 18px 22px!important;border:1px solid rgba(79,197,238,.45)!important;border-radius:12px!important;background:#05090c!important;overflow:hidden!important;position:relative!important;z-index:2!important}
 .r54-p1-map-head{display:flex!important;align-items:center!important;justify-content:space-between!important;gap:8px!important;padding:10px!important;background:#0b1217!important;color:#e9e2d5!important}
 .r54-p1-map-head strong{font-size:15px!important}.r54-p1-map-controls{display:flex!important;gap:6px!important}.r54-p1-map-controls button{min-width:42px!important;height:42px!important;border:1px solid #547989!important;border-radius:8px!important;background:#101a20!important;color:#dff6ff!important;font-weight:900!important}
 .r54-p1-map-viewport{position:relative!important;width:100%!important;aspect-ratio:5042/3263!important;overflow:hidden!important;background:#000!important;touch-action:none!important;user-select:none!important}
 .r54-p1-map-canvas{position:absolute!important;left:0!important;top:0!important;width:100%!important;height:100%!important;transform-origin:0 0!important;will-change:transform!important}
 .r54-p1-map-canvas>img{display:block!important;width:100%!important;height:100%!important;object-fit:contain!important;pointer-events:none!important;image-rendering:auto!important;backface-visibility:hidden!important}
 .r54-p1-you{position:absolute!important;width:9px!important;height:9px!important;border-radius:50%!important;background:#ffb33b!important;border:3px solid #fff!important;box-shadow:0 0 0 4px rgba(0,0,0,.7),0 0 18px #ffb33b!important;transform:translate(-50%,-50%)!important;z-index:4!important}
 .r54-p1-you::after{content:'';display:none}
 .r54-p1-map-status{padding:9px 12px!important;color:#cddbe1!important;font-size:12px!important;background:#091015!important}
 .r54-p1-world-open{position:fixed!important;right:12px!important;top:calc(env(safe-area-inset-top,0px) + 72px)!important;z-index:9000!important;min-height:40px!important;padding:0 12px!important;border-radius:20px!important;border:1px solid #45c9f5!important;background:#081820!important;color:#6ddcff!important;font-weight:900!important;box-shadow:0 4px 16px rgba(0,0,0,.45)!important}
 .r54-p1-modal{position:fixed!important;inset:0!important;z-index:12000!important;background:rgba(0,0,0,.86)!important;display:flex!important;align-items:flex-end!important;justify-content:center!important;padding-top:max(12px,env(safe-area-inset-top))!important}
 .r54-p1-sheet{width:100%!important;max-width:680px!important;max-height:88vh!important;overflow:auto!important;background:#0b1014!important;border:1px solid #41535d!important;border-radius:18px 18px 0 0!important;padding:16px 16px calc(18px + env(safe-area-inset-bottom))!important;color:#eee!important}
 .r54-p1-sheet-head{display:flex!important;justify-content:space-between!important;align-items:center!important;gap:8px!important;margin-bottom:12px!important}.r54-p1-sheet-head h2{margin:0!important;font-size:22px!important}.r54-p1-close{width:44px!important;height:44px!important;border:1px solid #566!important;border-radius:50%!important;background:#141b20!important;color:#fff!important;font-size:22px!important}
 .r54-p1-tabs{display:flex!important;gap:6px!important;overflow:auto!important;margin-bottom:12px!important}.r54-p1-tabs button{white-space:nowrap!important;min-height:40px!important;padding:0 12px!important;border:1px solid #475861!important;border-radius:8px!important;background:#12191e!important;color:#ddd!important;font-weight:800!important}.r54-p1-tabs button.active{border-color:#4dccf5!important;color:#4dccf5!important}
 .r54-p1-list{display:grid!important;gap:8px!important}.r54-p1-row{border:1px solid #33424a!important;border-radius:10px!important;padding:10px!important;background:#11171b!important}.r54-p1-row strong{display:block!important;color:#e8d3aa!important}.r54-p1-row small{display:block!important;margin-top:4px!important;color:#abb8bd!important}
 .r54-p1-form{display:grid!important;gap:10px!important}.r54-p1-form label{display:grid!important;gap:5px!important;color:#d9af5f!important;font-weight:800!important}.r54-p1-form input,.r54-p1-form textarea{width:100%!important;box-sizing:border-box!important;min-height:44px!important;border:1px solid #52616a!important;border-radius:8px!important;background:#11171b!important;color:#fff!important;padding:10px!important;font:inherit!important}.r54-p1-form textarea{min-height:92px!important}
 .r54-p1-save-status{display:block!important;margin-top:8px!important;color:#63d5ff!important;font-weight:800!important}
 body.r54-p1-map-route .r54-p1-old-galaxy{display:none!important}
 `;document.head.appendChild(e)}

 function currentPoint(st){
  const w=st?.world||{},s=w?.sandbox||{};let p=s.currentMapPoint||s.mapPoint||s.startMapPoint||null;const id=st?.scene?.locationId||s.currentLocationId||s.startLocationId||'';
  if(id){const loc=arr(w.locations).find(x=>String(x?.id||x?.locationId||x?.key||'')===String(id));if(loc)p=loc.mapPoint||loc.coordinates||loc.point||((loc.x!=null&&loc.y!=null)?{x:loc.x,y:loc.y}:p)}
  let x=Number(p?.x),y=Number(p?.y);if(!Number.isFinite(x)||!Number.isFinite(y))return null;if(x<=1&&y<=1){x*=100;y*=100}return{x:Math.max(0,Math.min(100,x)),y:Math.max(0,Math.min(100,y)),label:String(st?.scene?.locationName||s.currentLocationName||s.startingPoint||s.startLocationName||(String(id||'').startsWith('loc_')?'Local atual':id)||'Local atual')};
 }
 function hideOldGalaxy(){if(route()!=='16')return;document.body.classList.add('r54-p1-map-route');for(const img of document.querySelectorAll('main img,.app-content img')){if(img.closest('.r54-p1-world-map'))continue;const t=(img.currentSrc||img.src||'')+' '+(img.alt||'');if(/galaxy[_ -]?map|kainrath|galaxy-v2|mapa da gal[aá]xia/i.test(t)){const h=img.closest('figure,[class*=image],[class*=preview]');(h||img).classList.add('r54-p1-old-galaxy')}}}
 function mountWorldMap(){
  if(route()!=='16')return;hideOldGalaxy();let card=document.querySelector('.r54-p1-world-map');if(card){updateMarker(card);return}
  const host=document.querySelector('.app-content,main')||document.body;card=document.createElement('section');card.className='r54-p1-world-map';card.innerHTML=`<div class="r54-p1-map-head"><strong>MAPA GALÁCTICO · LOCAL ATUAL</strong><div class="r54-p1-map-controls"><button type="button" data-zout>−</button><button type="button" data-zin>+</button><button type="button" data-center aria-label="Centralizar em você">◎</button></div></div><div class="r54-p1-map-viewport"><div class="r54-p1-map-canvas"><img src="assets/maps/galaxy_map_mobile.webp" alt="Mapa galáctico aprovado"><span class="r54-p1-you" hidden></span></div></div><div class="r54-p1-map-status">Arraste com um dedo. Faça pinça ou use +/− para ampliar.</div>`;
  const title=[...host.querySelectorAll('h1,h2')].find(x=>norm(x.textContent).includes('galactico'));if(title)title.insertAdjacentElement('afterend',card);else host.prepend(card);
  const vp=card.querySelector('.r54-p1-map-viewport'),canvas=card.querySelector('.r54-p1-map-canvas');let z=1,tx=0,ty=0;const pointers=new Map();let pinch=null;
  const clamp=()=>{const w=vp.clientWidth,h=vp.clientHeight;tx=Math.min(0,Math.max(w-w*z,tx));ty=Math.min(0,Math.max(h-h*z,ty))};const apply=()=>{clamp();canvas.style.transform=`translate(${tx}px,${ty}px) scale(${z})`;card.dataset.zoom=String(z)};
  const zoom=(nz,cx=vp.clientWidth/2,cy=vp.clientHeight/2)=>{nz=Math.max(1,Math.min(6,nz));const wx=(cx-tx)/z,wy=(cy-ty)/z;tx=cx-wx*nz;ty=cy-wy*nz;z=nz;apply()};
  vp.addEventListener('wheel',e=>{e.preventDefault();const r=vp.getBoundingClientRect();zoom(z*(e.deltaY<0?1.2:1/1.2),e.clientX-r.left,e.clientY-r.top)},{passive:false});
  vp.addEventListener('pointerdown',e=>{vp.setPointerCapture?.(e.pointerId);pointers.set(e.pointerId,{x:e.clientX,y:e.clientY,ox:tx,oy:ty});if(pointers.size===2){const a=[...pointers.values()];pinch={d:Math.hypot(a[0].x-a[1].x,a[0].y-a[1].y),z,tx,ty,mx:(a[0].x+a[1].x)/2,my:(a[0].y+a[1].y)/2}}});
  vp.addEventListener('pointermove',e=>{if(!pointers.has(e.pointerId))return;const p=pointers.get(e.pointerId);p.x=e.clientX;p.y=e.clientY;if(pointers.size===1){tx=p.ox+(e.clientX-p.x+0);ty=p.oy+(e.clientY-p.y+0);/* overwritten below using stored start */}const vals=[...pointers.values()];if(vals.length===1){const q=vals[0];if(q.sx==null){q.sx=q.x;q.sy=q.y;q.stx=tx;q.sty=ty}tx=q.stx+(q.x-q.sx);ty=q.sty+(q.y-q.sy);apply()}else if(vals.length===2&&pinch){const d=Math.hypot(vals[0].x-vals[1].x,vals[0].y-vals[1].y);const r=vp.getBoundingClientRect();zoom(pinch.z*(d/Math.max(1,pinch.d)),pinch.mx-r.left,pinch.my-r.top)}});
  const up=e=>{pointers.delete(e.pointerId);pinch=null;if(pointers.size===1){const q=[...pointers.values()][0];q.sx=q.x;q.sy=q.y;q.stx=tx;q.sty=ty}};vp.addEventListener('pointerup',up);vp.addEventListener('pointercancel',up);
  card.querySelector('[data-zin]').onclick=()=>zoom(z*1.35);card.querySelector('[data-zout]').onclick=()=>zoom(z/1.35);card.querySelector('[data-center]').onclick=()=>centerCurrent(card,zoom,()=>({z,tx,ty}),v=>{z=v.z;tx=v.tx;ty=v.ty;apply()});card._zoom=zoom;card._setTransform=v=>{z=v.z;tx=v.tx;ty=v.ty;apply()};apply();updateMarker(card);setTimeout(()=>centerCurrent(card,zoom,()=>({z,tx,ty}),v=>{z=v.z;tx=v.tx;ty=v.ty;apply()}),120);
 }
 function updateMarker(card){const p=currentPoint(state()),m=card?.querySelector('.r54-p1-you'),s=card?.querySelector('.r54-p1-map-status');if(!m)return;if(!p){m.hidden=true;if(s)s.textContent='Local atual ainda sem coordenadas no mapa.';return}m.hidden=false;m.style.left=p.x+'%';m.style.top=p.y+'%';m.title=p.label;if(s)s.textContent=`Você está em: ${p.label}. Arraste e amplie para conferir a região.`}
 function centerCurrent(card,zoom,get,set){const p=currentPoint(state()),vp=card?.querySelector('.r54-p1-map-viewport');if(!p||!vp)return;const z=2.8,w=vp.clientWidth,h=vp.clientHeight;set({z,tx:w/2-(p.x/100)*w*z,ty:h/2-(p.y/100)*h*z})}

 function resizePhoto(file,done){const r=new FileReader();r.onload=()=>{const im=new Image();im.onload=()=>{const cv=document.createElement('canvas');cv.width=600;cv.height=800;const c=cv.getContext('2d');const scale=Math.max(600/im.naturalWidth,800/im.naturalHeight),sw=600/scale,sh=800/scale,sx=(im.naturalWidth-sw)/2,sy=(im.naturalHeight-sh)/2;c.drawImage(im,sx,sy,sw,sh,0,0,600,800);done(cv.toDataURL('image/jpeg',.82))};im.src=String(r.result)};r.readAsDataURL(file)}
 function choosePhoto(){
  const b=window.BraseiroNpcTokens;
  if(b&&typeof b.pickTokenImage==='function'){
   try{
    const r=parse(b.pickTokenImage('hero'));
    if(r?.ok)return;
   }catch(_){}
  }
  const inp=document.createElement('input');
  inp.type='file';
  inp.accept='image/*';
  inp.style.display='none';
  document.body.appendChild(inp);
  inp.onchange=()=>{
   const f=inp.files?.[0];
   if(!f){inp.remove();return}
   if(f.size>15*1024*1024){alert('Escolha uma imagem menor que 15 MB.');inp.remove();return}
   resizePhoto(f,data=>{
    try{
     localStorage.setItem(PHOTO,data);
     const fig=document.querySelector('.r54-character-portrait');
     const img=fig?.querySelector('img');
     if(img)img.src=data;
     if(fig)fig.dataset.sig=data+'|hero';
     fixCharacterTools(true);
    }catch{alert('Não foi possível salvar a foto.')}
    inp.remove();
   });
  };
  inp.click();
 }
 function charValue(c,names){for(const n of names){const v=c?.[n];if(v!=null&&typeof v!=='object')return v}return''}
 function setText(c,names,v){for(const n of names)if(Object.prototype.hasOwnProperty.call(c,n)){c[n]=v;return}c[names[0]]=v}
 function setNumber(c,names,v){const n=Number(v);if(!Number.isFinite(n))return;for(const k of names)if(Object.prototype.hasOwnProperty.call(c,k)){c[k]=n;return}c[names[0]]=n}
 function editCharacter(expectedId){const st=state(),c=st?.player?.character;if(!c)return;const selectedId=st?.player?.roster?.activeCharacterId;if(expectedId&&expectedId!==selectedId)throw Error('Ficha ativa alterada.');const modal=document.createElement('div');modal.className='r54-p1-modal';modal.innerHTML=`<section class="r54-p1-sheet"><div class="r54-p1-sheet-head"><h2>EDITAR FICHA</h2><button class="r54-p1-close">×</button></div><form class="r54-p1-form"><label>Nome<input name="name" value="${esc(charValue(c,['name']))}"></label><label>Espécie<input name="species" value="${esc(charValue(c,['species','speciesName']))}"></label><label>Carreira<input name="career" value="${esc(charValue(c,['career','careerName']))}"></label><label>Especialização<input name="specialization" value="${esc(charValue(c,['specialization','specializationName','primarySpecialization']))}"></label><label>Motivação<textarea name="motivation">${esc(typeof c.motivation==='string'?c.motivation:(c.motivation?.text||c.motivation?.name||''))}</textarea></label><label>Ferimentos atuais<input name="wounds" inputmode="numeric" value="${esc(charValue(c,['wounds','currentWounds']))}"></label><label>Tensão atual<input name="strain" inputmode="numeric" value="${esc(charValue(c,['strain','currentStrain']))}"></label><label>Créditos<input name="credits" inputmode="numeric" value="${esc(charValue(c,['credits']))}"></label><button class="r54-p1-btn" type="submit">SALVAR FICHA</button><output class="r54-p1-save-status"></output></form></section>`;document.body.appendChild(modal);modal.querySelector('.r54-p1-close').onclick=()=>modal.remove();modal.addEventListener('click',e=>{if(e.target===modal)modal.remove()});modal.querySelector('form').onsubmit=e=>{e.preventDefault();try{const raw=JSON.parse(localStorage.getItem(KEY)||'null');const ch=raw?.player?.character;if(!ch||raw?.player?.roster?.activeCharacterId!==selectedId)throw new Error('Ficha ativa alterada. Reabra o editor.');const fd=new FormData(e.currentTarget);setText(ch,['name'],String(fd.get('name')||'').trim());setText(ch,['species','speciesName'],String(fd.get('species')||'').trim());setText(ch,['career','careerName'],String(fd.get('career')||'').trim());setText(ch,['specialization','specializationName','primarySpecialization'],String(fd.get('specialization')||'').trim());const mot=String(fd.get('motivation')||'').trim();if(ch.motivation&&typeof ch.motivation==='object'){if('text'in ch.motivation)ch.motivation.text=mot;else if('name'in ch.motivation)ch.motivation.name=mot;else ch.motivation.text=mot}else ch.motivation=mot;setNumber(ch,['wounds','currentWounds'],fd.get('wounds'));setNumber(ch,['strain','currentStrain'],fd.get('strain'));setNumber(ch,['credits'],fd.get('credits'));const entry=raw.player.roster?.entries?.find(e=>e.id===selectedId);if(entry)entry.character=JSON.parse(JSON.stringify(ch));localStorage.setItem(KEY,JSON.stringify(raw));e.currentTarget.querySelector('output').textContent='Ficha salva.';setTimeout(()=>location.reload(),250)}catch(err){e.currentTarget.querySelector('output').textContent='Erro: '+String(err?.message||err)}}}
 window.BraseiroEditActiveCharacter=editCharacter;
 function getHeroPhoto(c){
  try{
   const b=window.BraseiroNpcTokens;
   if(b&&typeof b.getTokenStatus==='function'){
    const st=parse(b.getTokenStatus('hero'));
    if(st?.ok&&st?.hasToken&&st?.url)return st.url;
   }
  }catch(_){}
  try{
   const custom=localStorage.getItem(PHOTO);
   if(custom)return custom;
  }catch(_){}
  return '';
 }
 function generateCharacterGeminiPhoto(){
  const st=state(),c=st?.player?.character;
  if(!c)return;
  const name=String(c.name||'Personagem').trim();
  const species=String(c.species||c.speciesName||'').trim();
  const career=String(c.career||c.careerName||'').trim();
  const spec=String(c.specialization||c.specializationName||c.primarySpecialization||'').trim();
  const gender=String(c.gender||c.sex||'').trim();
  const desc=String(c.appearance||c.description||c.details||'').trim();
  const mot=String(typeof c.motivation==='string'?c.motivation:(c.motivation?.text||c.motivation?.name||'')).trim();

  const lines=[
   'Gere uma imagem: retrato oficial e concept art cinematográfico para ficha de personagem de ficção científica espacial (space opera retro-futurista).',
   `Personagem: ${name}.`,
   species?`Espécie: ${species}.`:'',
   gender?`Gênero: ${gender}.`:'',
   (career||spec)?`Carreira e Especialização: ${[career,spec].filter(Boolean).join(' · ')}.`:'',
   desc?`Aparência física e vestimenta: ${desc}.`:'',
   mot?`Personalidade e motivação: ${mot}.`:'',
   'Enquadramento: Retrato vertical focado do peito para cima (meio-corpo), rosto nítido, centralizado e expressivo, proporção vertical 3:4 adequada para avatar e ficha de RPG.',
   'Estética e Iluminação: Concept art cinematográfico realista e detalhado em estilo space opera clássica e ópera espacial retro-industrial, roupas e equipamentos analógicos desgastados, iluminação dramática de ficção científica espacial, paleta rica com sombras marcantes.',
   'Fundo: Fundo diegético escuro e sutil (interior de hangar espacial, cantina galáctica ou cabine de cargueiro) com desfoque de profundidade suave (bokeh).',
   'Restrições estritas: Apenas um personagem em cena. Sem letras, sem texto escrito, sem números, sem marcas d\'água, sem molduras ou bordas decorativas.'
  ].filter(Boolean);

  const prompt=lines.join('\n\n');
  const out=document.querySelector('.r54-p1-char-status');
  if(out) out.textContent='Copiando prompt e abrindo Gemini...';

  let opened=false;
  const b=window.BraseiroNpcTokens;
  const g=window.BraseiroGemini;
  if(b&&typeof b.openGeminiTokenPrompt==='function'){
   try{
    const r=parse(b.openGeminiTokenPrompt('hero',prompt));
    if(r?.ok)opened=true;
   }catch(_){}
  }
  if(!opened&&g&&typeof g.openGeminiWithPrompt==='function'){
   try{
    const r=parse(g.openGeminiWithPrompt(prompt));
    if(r?.ok)opened=true;
   }catch(_){}
  }
  if(!opened&&g&&typeof g.openGeminiScenePrompt==='function'){
   try{
    const r=parse(g.openGeminiScenePrompt(prompt,'hero'));
    if(r?.ok)opened=true;
   }catch(_){}
  }
  if(!opened&&navigator.clipboard?.writeText){
   navigator.clipboard.writeText(prompt).catch(()=>{});
  }
  if(out){
   setTimeout(()=>{
    out.textContent='Gere a imagem no Gemini e toque em [TROCAR FOTO] ou compartilhe aqui.';
   },2500);
  }
 }
 function handleHeroTokenImport(raw){
  try{
   const evt=parse(raw);
   if(evt?.type==='token_imported'){
    const id=String(evt?.payload?.npcId||'').toLowerCase();
    if(id==='hero'||id==='character'){
     const url=evt?.payload?.url;
     if(url){
      localStorage.setItem(PHOTO,url);
      const fig=document.querySelector('.r54-character-portrait');
      if(fig){
       const img=fig.querySelector('img');
       if(img)img.src=url;
       fig.dataset.sig=url+'|hero';
      }
      const out=document.querySelector('.r54-p1-char-status');
      if(out)out.textContent='Retrato importado com sucesso!';
     }
    }
   }
  }catch(_){}
 }
 const prevNativeNpcToken=window.braseiroNpcTokenNativeEvent;
 window.braseiroNpcTokenNativeEvent=function(raw){
  const evt=parse(raw);if(String(evt?.payload?.npcId||'').startsWith('character:'))window.dispatchEvent(new Event('braseiro:character-photo-changed'));
  else if(!window.BraseiroCharacterPhoto)handleHeroTokenImport(raw);
  if(typeof prevNativeNpcToken==='function')prevNativeNpcToken(raw);
 };
 window.addEventListener('braseiroNpcTokenNativeEvent',e=>handleHeroTokenImport(e?.detail));

 function fixCharacterTools(force=false){
  if(window.BraseiroCharacterPhoto)return;
  if(!['06','07'].includes(route())&&!document.querySelector('.r54-character-portrait'))return;
  const fig=document.querySelector('.r54-character-portrait'),st=state(),c=st?.player?.character;
  if(!fig||!c)return;
  const custom=getHeroPhoto(c);
  const img=fig.querySelector('img');
  if(custom&&img&&img.src!==custom)img.src=custom;
  if(force)fig.querySelector('.r54-p1-char-actions')?.remove();
  if(fig.querySelector('.r54-p1-char-actions'))return;
  const box=document.createElement('div');
  box.className='r54-p1-char-actions';
  box.innerHTML='<button type="button" data-gemini class="r54-btn-gemini-char">✦ GERAR COM GEMINI</button><button type="button" data-photo>TROCAR FOTO</button><button type="button" data-edit>EDITAR FICHA</button><output class="r54-p1-char-status"></output>';
  fig.appendChild(box);
  box.querySelector('[data-gemini]').onclick=generateCharacterGeminiPhoto;
  box.querySelector('[data-photo]').onclick=choosePhoto;
  box.querySelector('[data-edit]').onclick=editCharacter;
 }
 function geminiStatus(){try{return parse(window.BraseiroGemini?.getStatus?.())||{}}catch{return{}}}
 function fixGeminiSettings(){if(route()!=='29')return;const cards=[...document.querySelectorAll('section,article,[class*=card],div')];const card=cards.find(x=>norm(x.textContent).includes('chave da api gemini')&&x.querySelector('input'));if(!card)return;const input=[...card.querySelectorAll('input')].find(x=>/chave|gemini/i.test(x.placeholder||''))||card.querySelector('input');const save=[...card.querySelectorAll('button')].find(x=>norm(x.textContent).includes('salvar chave'));if(!input||!save)return;let out=card.querySelector('.r54-p1-save-status');if(!out){out=document.createElement('output');out.className='r54-p1-save-status';save.insertAdjacentElement('afterend',out)}const enable=()=>{save.disabled=String(input.value||'').trim().length<20};if(!input.dataset.p1){input.dataset.p1='1';input.addEventListener('input',enable)}enable();if(!save.dataset.p1){save.dataset.p1='1';save.addEventListener('click',e=>{e.preventDefault();e.stopImmediatePropagation();const key=String(input.value||'').trim();if(key.length<20){out.textContent='Cole uma chave Gemini válida.';return}let r;try{r=parse(window.BraseiroGemini?.configureApiKey?.(key))}catch(err){r={ok:false,message:String(err)}}if(r?.ok){input.value='';out.textContent='Chave salva no aparelho.';const text=[...card.querySelectorAll('p,div')].find(x=>/^chave:/i.test(String(x.textContent||'').trim()));if(text)text.innerHTML='<strong>Chave:</strong> configurada';setTimeout(()=>window.dispatchEvent(new CustomEvent('braseiroGeminiNativeEvent',{detail:{type:'configured'}})),0)}else out.textContent=r?.message||'Falha ao salvar a chave.';enable()},true)}}

 function extractCatalog(){const r=call('imageVisualEntityCatalog');const d=r?.data??r;return arr(d?.entities||d?.items||d)}
 function worldData(){const st=state()||{},w=st.world||{},catalog=extractCatalog();let droids=arr(w.npcs).filter(x=>/droid|droide|robot|astromech|protocol|r2-|c-3/i.test(JSON.stringify(x)));if(!droids.length)droids=catalog.filter(x=>/droid|droide|robot|astromech|protocol|r2-|c-3/i.test(JSON.stringify(x)));return{state:st,world:w,factions:arr(w.factions),npcs:arr(w.npcs),locations:arr(w.locations),droids}}
 function row(x){if(typeof x==='string')return`<div class="r54-p1-row"><strong>${esc(x)}</strong></div>`;const name=x?.name||x?.title||x?.label||x?.id||x?.key||'Registro';const sub=x?.summary||x?.description||x?.type||x?.kind||x?.status||'';return`<div class="r54-p1-row"><strong>${esc(name)}</strong>${sub?`<small>${esc(sub)}</small>`:''}</div>`}
 function openWorld(){document.querySelector('.r54-p1-modal[data-world]')?.remove();const d=worldData(),m=document.createElement('div');m.className='r54-p1-modal';m.dataset.world='1';m.innerHTML=`<section class="r54-p1-sheet"><div class="r54-p1-sheet-head"><h2>MUNDO VIVO</h2><button class="r54-p1-close">×</button></div><div class="r54-p1-tabs"><button data-tab="world" class="active">MUNDO</button><button data-tab="npcs">NPCS (${d.npcs.length})</button><button data-tab="droids">ROBÔS (${d.droids.length})</button><button data-tab="factions">FACÇÕES (${d.factions.length})</button><button data-tab="locations">LOCAIS (${d.locations.length})</button></div><div class="r54-p1-list" data-body></div></section>`;document.body.appendChild(m);const body=m.querySelector('[data-body]');const render=tab=>{m.querySelectorAll('[data-tab]').forEach(b=>b.classList.toggle('active',b.dataset.tab===tab));if(tab==='world'){const s=d.world?.sandbox||{};body.innerHTML=[row({name:'Campanha persistente',description:s.initialized?'Inicializada':'Ainda não inicializada'}),row({name:'Local atual',description:d.state?.scene?.locationName||s.currentLocationName||s.startingPoint||'—'}),row({name:'Conteúdo vivo',description:`${d.factions.length} facções · ${d.npcs.length} NPCs · ${d.locations.length} locais · ${arr(d.world.routes).length} rotas`})].join('')}else{const list=tab==='npcs'?d.npcs:tab==='droids'?d.droids:tab==='factions'?d.factions:d.locations;body.innerHTML=list.length?list.slice(0,200).map(row).join(''):'<div class="r54-p1-row"><strong>Nenhum registro disponível ainda.</strong></div>'}};m.querySelectorAll('[data-tab]').forEach(b=>b.onclick=()=>render(b.dataset.tab));m.querySelector('.r54-p1-close').onclick=()=>m.remove();m.addEventListener('click',e=>{if(e.target===m)m.remove()});render('world')}
 function worldButton(){let b=document.querySelector('.r54-p1-world-open');if(!b){b=document.createElement('button');b.className='r54-p1-world-open';b.type='button';b.textContent='MUNDO';b.onclick=openWorld;document.body.appendChild(b)}}

 function tick(){addStyle();mountWorldMap();fixCharacterTools();fixGeminiSettings();worldButton()}
 if(window.BraseiroDomScheduler)window.BraseiroDomScheduler.register('device-p1',tick);
 else { if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',tick,{once:true});else tick(); addEventListener('popstate',tick); }
})();
