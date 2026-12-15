/* R54_VEHICLE_BRIDGE_RUNTIME_V1 — expose the canonical controller vehicle API to the live game bridge. */
(()=>{'use strict';
const GUARD='__R54_VEHICLE_BRIDGE_RUNTIME_V1__';if(window[GUARD])return;window[GUARD]=true;
const STATE_EVENT='braseiro:r21-state-changed';
const wrap=(fn)=>{try{return{ok:true,data:fn()}}catch(error){return{ok:false,data:null,message:String(error?.message||error)}}};
function controller(){
 const resolved=window.BraseiroGameBridge?._controllerForExistingCampaign?.();
 if(!resolved?.ok||!resolved.data)throw new Error(resolved?.message||'Campanha indisponível para operações de nave.');
 return resolved.data;
}
function install(){
 const original=window.BraseiroGameBridge;
 if(!original||typeof original._controllerForExistingCampaign!=='function'){setTimeout(install,25);return}
 if(typeof original.addVehicle==='function'&&typeof original.selectVehicle==='function')return;
 let bridge=original;
 const methods={
  vehicleProfiles:()=>wrap(()=>controller().vehicleProfiles()),
  activeVehicle:()=>wrap(()=>controller().activeVehicle()),
  addVehicle:(profileKey,options={})=>{const r=wrap(()=>controller().addVehicle(profileKey,options));if(r.ok)window.dispatchEvent(new Event(STATE_EVENT));return r},
  selectVehicle:(vehicleId)=>{const r=wrap(()=>controller().selectVehicle(vehicleId));if(r.ok)window.dispatchEvent(new Event(STATE_EVENT));return r}
 };
 try{
  for(const [name,fn] of Object.entries(methods))if(typeof bridge[name]!=='function')Object.defineProperty(bridge,name,{value:fn,writable:false,configurable:true,enumerable:true});
 }catch(error){
  const facade=Object.create(original);
  for(const [name,fn] of Object.entries(methods))Object.defineProperty(facade,name,{value:fn,writable:false,configurable:true,enumerable:true});
  try{window.BraseiroGameBridge=facade;bridge=facade}catch{}
 }
 window.__R54_VEHICLE_BRIDGE_STATUS__={ok:typeof window.BraseiroGameBridge?.addVehicle==='function'&&typeof window.BraseiroGameBridge?.selectVehicle==='function'};
}
if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',install,{once:true});else install();
})();

/* R54 — campaign-scoped crew manifest, canonical vehicle state. */
(()=>{'use strict';if(window.BraseiroShipCrew)return;const factory=function crewModule(getGame,notify){
 const copy=v=>JSON.parse(JSON.stringify(v));
 const get=()=>{const g=getGame();if(!g?.state?.vehicles)throw Error('Campanha indisponível.');return g;};
 const text=v=>String(v??'');
 function members(s){
  const out=[],seen=new Set(),add=(id,c,mode)=>{id=text(id||c?.id);if(!id||!c?.name||seen.has(id))return;seen.add(id);out.push({id,name:text(c.name),mode:mode||'player',boarding:c.vehicleBoarding||null});};
  for(const e of s.player?.roster?.entries||[])add(e.id,e.character,e.controlMode);
  if(!out.length)add(s.player?.character?.id,s.player?.character,'player');
  for(const e of s.group?.companions||[])add(e.id,e.character,e.controlMode||'autonomous');
  return out;
 }
 function stations(v){
  const result=[{id:'pilot',label:'Piloto'}],spec=(v.crew||[]).join(' ').toLowerCase();
  if(/copiloto|co.pilot|engenheir/.test(spec))result.push({id:'copilot',label:/engenheir/.test(spec)?'Copiloto / engenheiro':'Copiloto'});
  if(Number(v.silhouette)>=3){result.push({id:'engineering',label:'Engenharia / controle de danos'},{id:'navigation',label:'Astrogação / sensores'});}
  (v.weapons||[]).forEach((w,i)=>result.push({id:'weapon:'+i,label:'Artilheiro · '+(w.name||('Arma '+(i+1)))}));
  result.push({id:'passenger',label:'Passageiro / sem posto'});return result;
 }
 function ctx(g){
  const s=g.state,vr=s.vehicles,id=vr.activeVehicleId,v=vr.vehicles?.[id];
  if(!v||!id)throw Error('Selecione uma nave.');
  if(id===vr.combat?.targetVehicleId||String(id).startsWith('target_')||v.enemy===true)throw Error('Nave inimiga não pode ser tripulada.');
  const ms=members(s),ps=stations(v);
  const assignments=Object.entries(v.crewManifest?.assignments||{}).filter(([actor,station])=>ms.some(m=>m.id===actor)&&ps.some(p=>p.id===station));
  return {s,vr,v,id,ms,ps,assignments:Object.fromEntries(assignments),locked:Boolean(s.combat?.active||vr.combat?.active)};
 }
 function officialSlot(c){return c?.active&&c.publishedVehicleContext?.id==='swe02-thwheek-p239'&&c.swe02Initiative?.round===c.round?c.swe02Initiative.slots?.[c.swe02Initiative.index]||null:null;}
 function snapshot(){
  const g=get(),x=ctx(g);const activeId=text(x.s.player?.roster?.activeCharacterId),combat=x.vr.combat||{},ledger=combat.crewActorLedger;const canSwitch=Boolean(!x.s.combat?.active&&(!combat.active||(!combat.swe02Initiative&&!combat.publishedVehicleContext&&ledger?.round===combat.round)));const slot=officialSlot(combat),officialActor=slot?.side==='player'&&slot.actorId===activeId?activeId:null;const rosterIds=(x.s.player?.roster?.entries||[]).map(e=>text(e.id));return {campaignId:text(x.s.campaignId),vehicleId:text(x.id),members:x.ms,stations:x.ps,assignments:x.assignments,locked:x.locked,configured:Boolean(x.v.crewManifest?.schema===1),activeId,canSwitch,rosterIds,officialActor,assisted:Boolean(combat.active&&(canSwitch||officialActor)&&x.v.crewManifest?.schema===1),receipts:Object.fromEntries((x.s.player?.roster?.entries||[]).filter(e=>e.lastShipAction?.vehicleId===x.id).map(e=>[e.id,e.lastShipAction])),round:combat.active?combat.round:null,pending:Object.fromEntries(x.ms.map(m=>{const p=m.id===activeId?combat.pendingVehicleSpend:ledger?.actors?.[m.id]?.pendingVehicleSpend;return [m.id,Boolean(combat.active&&(ledger?.round===combat.round||m.id===officialActor)&&p&&(Number(p.remainingAdvantage)>0||Number(p.remainingTriumph)>0))]})),actions:Object.fromEntries(x.ms.map(m=>[m.id,m.id===activeId?Boolean(combat.actionUsed):Boolean(ledger?.actors?.[m.id]?.actionUsed)]))};
 }
 function assign({campaignId,vehicleId,actorId,station}={}){
  const g=get();return g.atomicAction(()=>{
   const x=ctx(g);
   if(text(campaignId)!==text(x.s.campaignId)||text(vehicleId)!==text(x.id))throw Error('A nave ou campanha mudou. Atualize a tela.');
   if(x.locked)throw Error('Troca de posto durante combate ainda não disponível. Encerre o encontro.');
   actorId=text(actorId);station=text(station);
   const actor=x.ms.find(m=>m.id===actorId);if(!actor)throw Error('Personagem não pertence ao grupo.');
   if(station&&!x.ps.some(p=>p.id===station))throw Error('Posto inexistente nesta nave.');
   if(station&&station!=='passenger'&&Object.entries(x.assignments).some(([id,p])=>id!==actorId&&p===station))throw Error('Posto já ocupado.');
   if(station&&actor.boarding?.vehicleId&&text(actor.boarding.vehicleId)!==text(x.id))throw Error('Personagem embarcado em outro veículo.');
   if(station&&Object.entries(x.vr.vehicles||{}).some(([id,v])=>id!==x.id&&Object.hasOwn(v.crewManifest?.assignments||{},actorId)))throw Error('Desembarque o personagem da outra nave primeiro.');
   const assignments=Object.fromEntries(Object.entries(x.assignments).filter(([id])=>id!==actorId));
   if(station)Object.defineProperty(assignments,actorId,{value:station,enumerable:true,writable:true,configurable:true});
   const vr=copy(x.vr);vr.vehicles[x.id].crewManifest={schema:1,assignments};
   g.commit('VEHICLES_UPDATED',{vehicles:vr});
   const saved=g.state.vehicles.vehicles[x.id].crewManifest;
   if(!saved||JSON.stringify(saved.assignments)!==JSON.stringify(assignments))throw Error('Não foi possível persistir a tripulação.');
   return {vehicleId:x.id,actorId,station,assignments:copy(assignments)};
  });
 }

 // Generic ship combat only. Proposals are deterministic, scoped to the
 // current encounter and executed by the canonical controller, not a fake roll.
 function planAction(actorId){
  const g=get(),x=ctx(g),c=x.vr.combat||{},roster=x.s.player?.roster;
  const slot=officialSlot(c),official=Boolean(slot);
  if(!c.active||x.s.combat?.active||x.v.crewManifest?.schema!==1||(!official&&(c.swe02Initiative||c.publishedVehicleContext||c.crewActorLedger?.round!==c.round)))throw Error('Ações assistidas exigem combate espacial com escala configurada.');
  if(official&&(slot.side!=='player'||slot.actorId!==actorId||roster?.activeCharacterId!==actorId))throw Error('Aguarde o turno oficial deste tripulante.');
  const entry=roster?.entries?.find(e=>e.id===actorId),original=roster?.activeCharacterId,role=x.assignments[actorId];
  if(!entry||(!official&&actorId===original)||!['autonomous','audit'].includes(entry.controlMode))throw Error('Tripulante não autorizado para ação assistida.');
  if(!x.assignments[original]||x.assignments[original]==='passenger')throw Error('O personagem ativo precisa de um posto operacional para retornar ao controle.');
  if(!role||role==='passenger')throw Error('Tripulante sem posto operacional.');
  if(official?c.actionUsed:c.crewActorLedger?.actors?.[actorId]?.actionUsed)throw Error('Este tripulante já agiu neste assalto.');
  const option=g.vehicleCrewTacticalOptions().find(p=>p.actorId===actorId);
  if(!option||option.role!==role||option.vehicleId!==x.id||option.targetId!==c.targetVehicleId||option.round!==c.round||option.mode!==entry.controlMode)throw Error('Nenhuma ação tática válida para este tripulante neste momento.');
  return {campaignId:text(x.s.campaignId),vehicleId:text(x.id),targetId:text(c.targetVehicleId),round:c.round,revision:text(x.s.updatedAt),eventCount:x.s.events?.length??0,original,actorId,mode:entry.controlMode,role,kind:option.action,weaponIndex:option.weaponIndex,slotIndex:official?c.swe02Initiative.index:undefined,label:option.reason};
 }
 function executeAction(proposal,{approved=false}={}){
  const g=get();
  return g.atomicAction(()=>{
   const plan=planAction(proposal?.actorId);
   for(const k of ['campaignId','vehicleId','targetId','round','revision','eventCount','original','actorId','mode','role','kind','weaponIndex','slotIndex'])if(plan[k]!==proposal?.[k])throw Error('O contexto mudou; solicite uma nova ação.');
   if(plan.mode==='audit'&&approved!==true)throw Error('Aprovação explícita obrigatória.');
   const execution=g.executeVehicleCrewOption({actorId:plan.actorId,action:plan.kind,round:plan.round,vehicleId:plan.vehicleId,targetId:plan.targetId,slotIndex:plan.slotIndex,approved});
   const result=execution?.result;
   const check=result?.check;
   if(!check||!g.state.vehicles?.combat?.actionUsed)throw Error('O motor não confirmou a ação.');
   const roster=copy(g.state.player.roster),entry=roster.entries.find(e=>e.id===plan.actorId);
   if(!entry)throw Error('Ficha do tripulante não encontrada após ação.');
   const receipt={round:plan.round,vehicleId:plan.vehicleId,targetId:plan.targetId,actorId:plan.actorId,role:plan.role,kind:plan.kind,label:plan.label,mode:plan.mode,approved:plan.mode==='audit',check:copy(check),pendingSpend:plan.kind==='attack'?copy(result.pendingSpend??null):null,at:new Date().toISOString()};
   entry.lastShipAction=receipt;
   g.commit('PLAYER_ROSTER_UPDATED',{roster});
   if(plan.slotIndex===undefined){
    g.selectPartyCharacter(plan.original);
    if(g.state.player.roster.activeCharacterId!==plan.original||!g.state.vehicles.combat.crewActorLedger?.actors?.[plan.actorId]?.actionUsed)throw Error('Falha ao restaurar controle ou persistir a ação.');
   }else if(g.state.player.roster.activeCharacterId!==plan.actorId||g.state.vehicles.combat.swe02Initiative?.index!==plan.slotIndex||!g.state.vehicles.combat.actionUsed)throw Error('A ação não permaneceu no turno oficial.');
   return copy(receipt);
  });
 }
 function runAutonomous(){
  const g=get(),x=ctx(g),original=x.s.player?.roster?.activeCharacterId;
  if(!x.vr.combat?.active||x.s.combat?.active||x.vr.combat?.publishedVehicleContext||x.vr.combat?.swe02Initiative||x.v.crewManifest?.schema!==1)throw Error('Execução conjunta disponível apenas no combate espacial genérico configurado.');
  if(x.vr.combat.crewActorLedger?.round!==x.vr.combat.round)throw Error('Registro de ações desatualizado. Inicie um novo combate com a escala configurada.');
  if(!original||!x.assignments[original]||x.assignments[original]==='passenger')throw Error('O personagem ativo precisa de um posto operacional para retornar ao controle.');
  const scope={campaignId:x.s.campaignId,vehicleId:x.id,round:x.vr.combat.round,targetId:x.vr.combat.targetVehicleId};
  const ids=(x.s.player?.roster?.entries||[]).filter(e=>e.id!==original&&e.controlMode==='autonomous'&&x.assignments[e.id]&&x.assignments[e.id]!=='passenger').map(e=>e.id);
  const receipts=[],skipped=[];
  for(const id of ids){
   const now=ctx(g),c=now.vr.combat;
   if(now.s.campaignId!==scope.campaignId||now.id!==scope.vehicleId||!c.active||c.round!==scope.round||c.targetVehicleId!==scope.targetId||now.s.player?.roster?.activeCharacterId!==original)break;
   try{const plan=planAction(id);if(plan.mode!=='autonomous')throw Error('Modo de controle alterado.');receipts.push(executeAction(plan));}
   catch(e){skipped.push({actorId:id,message:String(e.message||e)});}
  }
  return {receipts,skipped};
 }
 return {runAutonomous:()=>{try{const data=runAutonomous();if(data.receipts.length)notify();return {ok:true,data}}catch(e){return {ok:false,message:String(e.message||e)}}},planAction:id=>{try{return {ok:true,data:planAction(id)}}catch(e){return {ok:false,message:String(e.message||e)}}},executeAction:(plan,options)=>{try{const data=executeAction(plan,options);notify();return {ok:true,data}}catch(e){return {ok:false,message:String(e.message||e)}}},snapshot:()=>{try{return {ok:true,data:snapshot()}}catch(e){return {ok:false,message:String(e.message||e)}}},assign:args=>{try{const data=assign(args);notify();return {ok:true,data}}catch(e){return {ok:false,message:String(e.message||e)}}}};
};window.BraseiroShipCrew=Object.freeze(factory(()=>{const r=window.BraseiroGameBridge?._controllerForExistingCampaign?.();if(!r?.ok)throw Error(r?.message||'Campanha indisponível.');return r.data;},()=>window.dispatchEvent(new Event('braseiro:r21-state-changed'))));window.dispatchEvent(new Event('braseiro:ship-crew-ready'));})();
