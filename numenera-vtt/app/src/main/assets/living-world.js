/* Mundo Vivo: relógio de campanha, agenda explícita, NPCs, facções e ocorrências. Convenção da mesa, não regra oficial. */
(function(root,factory){const api=factory();if(typeof module==='object')module.exports=api;else root.LivingWorld=api})(globalThis,()=>{
'use strict';
const need=(ok,msg)=>{if(!ok)throw Error(msg)},clone=x=>JSON.parse(JSON.stringify(x));
const text=(x,max)=>typeof x==='string'&&x.trim().length>0&&x.length<=max;
const id=x=>typeof x==='string'&&/^[a-zA-Z0-9_-]{1,100}$/.test(x);
const hour=x=>Number.isFinite(x)&&x>=0&&x<=1e9;
const kinds=['rumor','meeting','move','faction','encounter','notice'];
function start(at){need(hour(at),'Relógio inválido');return {version:1,clock:at,npcs:[],factions:[],agenda:[],history:[],pending:[]}}
function validate(l,map){
 need(l&&l.version===1&&hour(l.clock),'Mundo Vivo inválido');
 for(const [k,max] of [['npcs',100],['factions',50],['agenda',200],['history',200],['pending',50]])need(Array.isArray(l[k])&&l[k].length<=max,'Limite inválido: '+k);
 const ids=new Set();for(const a of [...l.npcs,...l.factions,...l.agenda,...l.history]){need(a&&id(a.id)&&!ids.has(a.id),'Identificador duplicado ou inválido');ids.add(a.id)}
 for(const f of l.factions)need(text(f.name,100)&&Number.isInteger(f.influence)&&f.influence>=-10&&f.influence<=10&&text(f.goal,500),'Facção inválida');
 for(const n of l.npcs)need(text(n.name,100)&&text(n.role,100)&&text(n.description,500)&&map.has(n.hex)&&typeof n.active==='boolean'&&(!n.faction||l.factions.some(f=>f.id===n.faction)),'NPC inválido');
 for(const e of [...l.agenda,...l.history]){
  need(kinds.includes(e.kind)&&hour(e.at)&&map.has(e.hex)&&text(e.title,140)&&text(e.description,600)&&typeof e.public==='boolean','Evento inválido');
  if(e.kind==='move')need(l.npcs.some(n=>n.id===e.npcId)&&map.has(e.destination)&&map.get(e.destination).passable!==false&&adjacent(map.get(e.hex),map.get(e.destination)),'Movimento inválido: destino precisa ser um hex vizinho transitável');
  if(e.kind==='faction')need(l.factions.some(f=>f.id===e.factionId)&&Number.isInteger(e.delta)&&Math.abs(e.delta)<=3,'Mudança de facção inválida');
  if(l.agenda.includes(e))need(e.at>l.clock,'Evento agendado no passado');
  else need(hour(e.resolvedAt)&&e.resolvedAt===e.at&&e.resolvedAt<=l.clock&&typeof e.outcome==='string','Histórico inválido');
 }
 need(new Set(l.pending).size===l.pending.length&&l.pending.every(x=>l.history.some(e=>e.id===x&&e.kind==='encounter')),'Encontro pendente inválido');
 return l;
}
function change(l,map,fn){validate(l,map);let n=clone(l);fn(n);return validate(n,map)}
function addNpc(l,map,n){return change(l,map,x=>x.npcs.push({...n,active:true}))}
function addFaction(l,map,f){return change(l,map,x=>x.factions.push({...f}))}
function schedule(l,map,e){return change(l,map,x=>x.agenda.push({...e}))}
function cancel(l,map,id){return change(l,map,x=>{need(x.agenda.some(e=>e.id===id),'Evento não agendado');x.agenda=x.agenda.filter(e=>e.id!==id)})}
function present(l,hex){return l?.npcs.filter(n=>n.active&&n.hex===hex)||[]}
function advance(l,map,to,position){
 validate(l,map);need(hour(to)&&to>=l.clock&&map.has(position),'Avanço temporal inválido');
 let n=clone(l),due=n.agenda.filter(e=>e.at<=to).sort((a,b)=>a.at-b.at||a.id.localeCompare(b.id)),seen=[];
 n.agenda=n.agenda.filter(e=>e.at>to);
 for(const e of due){
  let outcome=e.description,local=e.hex===position;
  if(e.kind==='move'){
   let npc=n.npcs.find(x=>x.id===e.npcId);
   if(npc.active&&npc.hex===e.hex&&npc.hex!==e.destination&&map.get(e.destination)?.passable!==false&&adjacent(map.get(npc.hex),map.get(e.destination))){
    npc.hex=e.destination;outcome=npc.name+' chega a '+map.get(e.destination).name+'.';local=local||e.destination===position;
   }else outcome='Deslocamento cancelado: origem ou destino incompatível.';
  }
  if(e.kind==='faction'){let f=n.factions.find(x=>x.id===e.factionId);f.influence=Math.max(-10,Math.min(10,f.influence+e.delta));outcome=f.name+': '+e.description}
  const record={...e,resolvedAt:e.at,outcome};
  n.history.push(record);
  if(e.kind==='encounter'&&local){need(n.pending.length<50,'Resolva encontros pendentes antes de avançar');n.pending.push(e.id)}
  if(local&&e.public)seen.push(record);
 }
 n.clock=to;
 if(n.history.length>200){let removable=n.history.filter(e=>!n.pending.includes(e.id));while(n.history.length>200){let drop=removable.shift();need(drop,'Histórico cheio');n.history=n.history.filter(e=>e.id!==drop.id)}}
 return {state:validate(n,map),seen};
}
function adjacent(a,b){return (Math.abs(a.q-b.q)+Math.abs(a.r-b.r)+Math.abs(a.q+a.r-b.q-b.r))===2}
function resolve(l,map,eventId,outcome){return change(l,map,x=>{need(x.pending.includes(eventId)&&text(outcome,600),'Encontro ou desfecho inválido');x.pending=x.pending.filter(id=>id!==eventId);let e=x.history.find(e=>e.id===eventId);e.outcome=outcome;e.closedAt=x.clock})}
function firstEncounter(l,hex,until){return l?.agenda.filter(e=>e.kind==='encounter'&&e.hex===hex&&e.at<=until).sort((a,b)=>a.at-b.at||a.id.localeCompare(b.id))[0]||null}
function context(l,hex){if(!l)return {npcs:[],events:[],encounters:[]};return {npcs:present(l,hex).map(({id,name,role,description})=>({id,name,role,description})),events:l.history.filter(e=>e.public&&e.hex===hex).slice(-6).map(({title,outcome,at})=>({title,outcome,at})),encounters:l.history.filter(e=>l.pending.includes(e.id)&&e.hex===hex).map(({id,title,description})=>({id,title,description}))}}
return {start,validate,addNpc,addFaction,schedule,cancel,present,advance,resolve,firstEncounter,context,kinds};
});
