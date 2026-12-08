/* Interface; efeitos e persistência pertencem ao Motor Bárbara. */
(function(root){'use strict';
 const bridge=()=>{const b=root.BraseiroGameBridge;if(!b||typeof b.importedAdventureStatus!=='function')throw Error('Bundle do motor ainda não reconciliado. Não use o importador nesta versão-fonte.');return b};
 const unwrap=r=>{if(!r?.ok)throw Error(r?.message||'Operação recusada.');return r.data};
 const read=()=>unwrap(bridge().importedAdventureStatus()),importJson=raw=>unwrap(bridge().importAdventureJson(raw)),finish=()=>unwrap(bridge().archiveImportedAdventure());
 function legacy(){try{const s=unwrap(bridge().readState());if(!s?.campaignId)return null;return JSON.parse(localStorage.getItem('braseiro.starwars.adventure.v1.'+encodeURIComponent(s.campaignId))||'null')}catch{return null}}
 let panelElement=null;
 function panel(){if(!root.document?.body||panelElement)return;
 const el=document.createElement('section');el.id='braseiro-adventure-import-panel';el.setAttribute('aria-label','Aventura JSON');el.style.cssText='position:static;width:100%;box-sizing:border-box;margin:12px 0 0;font:inherit;color:#ece6dd';
 el.innerHTML='<button type="button" data-open style="width:100%;min-height:46px;padding:10px;border:1px solid #416d82;border-radius:9px;background:#152c3a;color:#e8f3ff;font:inherit;font-weight:700">IMPORTAR AVENTURA JSON</button><div data-content hidden style="background:#151f28;border:1px solid #bca26a;padding:12px"><strong>Importar aventura JSON</strong><p>Roteiro integrado ao save da campanha.</p><label>Arquivo JSON <input type="file" data-file accept=".json,application/json"></label><p data-title></p><p data-preview></p><p data-status aria-live="polite"></p><button type="button" data-confirm hidden>Confirmar importação</button><button type="button" data-cancel hidden>Cancelar</button><button type="button" data-recover hidden>Recuperar roteiro antigo</button><button type="button" data-start>Iniciar / solicitar abertura</button><button type="button" data-finish>Arquivar sem certificar objetivos</button><button type="button" data-close>Fechar</button></div>';
 panelElement=el;const q=k=>el.querySelector('[data-'+k+']'),status=q('status');let pending=null,busy=false,seq=0;
 function refresh(){try{const r=read(),old=legacy();q('title').textContent=r?.active?'Ativa: '+r.active.title+' · '+(r.active.status==='STARTED'?'Iniciada':'Importada'):'Nenhuma aventura importada';q('recover').hidden=!!r||!old?.active;}catch(e){status.textContent=e.message}}
 function reset(){pending=null;q('confirm').hidden=true;q('cancel').hidden=true;q('preview').textContent=''}
 function preview(raw){const p=unwrap(bridge().previewImportedAdventure(raw));pending=raw;q('preview').textContent=p.title+' · '+p.locations+' locais · '+p.npcs+' NPCs. Nada gravado.';q('confirm').hidden=false;q('cancel').hidden=false}
 q('open').onclick=()=>{q('content').hidden=!q('content').hidden;refresh()};q('close').onclick=()=>{q('content').hidden=true};
 q('file').onchange=async e=>{const f=e.target.files?.[0],ticket=++seq;reset();if(!f)return;try{if(!f.name.toLowerCase().endsWith('.json')||f.size>2000000)throw Error('Selecione JSON de até 2 MB.');const raw=await f.text();if(ticket!==seq)return;preview(raw);status.textContent='Confirme para gravar.'}catch(err){if(ticket===seq)status.textContent=err.message}finally{e.target.value=''}};
 q('recover').onclick=()=>{try{++seq;reset();const old=legacy();if(!old?.active)throw Error('Nenhum roteiro antigo recuperável.');preview(JSON.stringify(old.active));status.textContent='Apenas roteiro ativo será recuperado. Histórico antigo permanece intocado e não será considerado comprovado.'}catch(e){status.textContent=e.message}};
 q('confirm').onclick=()=>{if(!pending||busy)return;try{importJson(pending);reset();refresh();status.textContent='Roteiro gravado no save canônico.'}catch(e){status.textContent=e.message}};
 q('cancel').onclick=()=>{++seq;reset();status.textContent='Cancelado; campanha inalterada.'};
 q('start').onclick=async()=>{if(busy)return;busy=true;q('start').disabled=true;try{const b=bridge(),before=read();if(!before?.active)throw Error('Importe primeiro.');if(before.active.status==='STARTED'&&!confirm('Já iniciada. Solicitar nova narração de abertura?'))return;const r=unwrap(b.startImportedAdventure());refresh();const data=unwrap(await b.submitPlayerIntent('Apresente a abertura da aventura importada '+r.active.title+'. Nenhuma ação foi realizada pelo jogador.'));status.textContent=data.mode==='local'||data.mode==='local-fallback'?'Aventura iniciada; narrador remoto indisponível. Nenhuma consequência remota aplicada.':'Abertura enviada ao Mestre.'}catch(e){status.textContent=e.message}finally{busy=false;q('start').disabled=false}};
 q('finish').onclick=()=>{if(busy||!confirm('Arquivar sem declarar vitória ou recompensas? O mundo será mantido.'))return;try{finish();refresh();status.textContent='Arquivada sem certificação de conclusão.'}catch(e){status.textContent=e.message}};
 refresh();}
 function reconcile(){
  if(!panelElement)panel();
  if(!panelElement)return;
  const route=new URLSearchParams(location.search).get("screen")||"00";
  const shell=route==="00"?document.querySelector(".scene-concept-shell"):null;
  const target=shell?.querySelector(".final-adventure-card")||shell;
  if(!target){if(panelElement.isConnected)panelElement.remove();return;}
  if(panelElement.parentNode!==target)target.appendChild(panelElement);
 }
 function boot(){reconcile();let scheduled=false;const schedule=()=>{if(scheduled)return;scheduled=true;requestAnimationFrame(()=>{scheduled=false;reconcile()})};new MutationObserver(schedule).observe(document.body,{childList:true,subtree:true});root.addEventListener("popstate",schedule);root.addEventListener("braseiro:r21-state-changed",schedule);}
 root.BraseiroAdventureImport=Object.freeze({read,importJson,finish});if(root.document){if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',boot);else boot();}
})(typeof window!=='undefined'?window:globalThis);
