/* Mundo Vivo: relógio de campanha, agenda explícita, NPCs, facções e ocorrências. Convenção da mesa, não regra oficial. */
(function(root,factory){const api=factory();if(typeof module==='object')module.exports=api;else root.LivingWorld=api})(globalThis,()=>{
'use strict';
const need=(ok,msg)=>{if(!ok)throw Error(msg)},clone=x=>JSON.parse(JSON.stringify(x));
const text=(x,max)=>typeof x==='string'&&x.trim().length>0&&x.length<=max;
const id=x=>typeof x==='string'&&/^[a-zA-Z0-9_-]{1,100}$/.test(x);
const hour=x=>Number.isFinite(x)&&x>=0&&x<=1e9;
const kinds=['rumor','meeting','move','faction','encounter','notice'];
function start(at){need(hour(at),'Relógio inválido');return {version:1,clock:at,npcs:[],factions:[],agenda:[],history:[],pending:[]}}
function populateExpedition(l,map,hex){
 if(l.expeditionStarted||[l.npcs,l.agenda,l.factions,l.history,l.pending].some(list=>list.length))return l;
 const state=clone(l);
 for(const faction of CANONICAL_FACTIONS)state.factions.push({...faction,influence:1});
 state.npcs.push({id:'exp-cartografa',name:'Vela',role:'Cartógrafa',description:'Compara as linhas gravadas numa placa com o horizonte.',hex,active:true},
  {id:'exp-batedor',name:'Orin',role:'Batedor',description:'Transporta uma haste que vibra perto de tecnologia antiga.',hex,active:true});
 state.agenda.push({id:'exp-pulso',kind:'rumor',at:l.clock+1,hex,public:true,title:'O sinal da haste',description:'Vela registra três pulsos regulares e oferece o registro aos viajantes.'});
 const origin=map.get(hex);
 const neighbor=Array.from(map.entries()).find(([,h])=>h.passable!==false&&adjacent(origin,h));
 if(neighbor)state.agenda.push({id:'exp-patrulha',kind:'move',at:l.clock+2,hex,destination:neighbor[0],npcId:'exp-batedor',public:true,title:'Partida de Orin',description:'Orin parte para rastrear o sinal no hex vizinho.'});
 state.expeditionStarted=true;
 return validate(state,map);
}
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
 validate(l,map);need(hour(to)&&to>=l.clock&&(position===null||map.has(position)),'Avanço temporal inválido');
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
function immediate(l,map,e,position){validate(l,map);need(e.at===l.clock&&map.has(position)&&e.hex===position&&['rumor','meeting','notice','encounter'].includes(e.kind),'Ocorrência imediata inválida');const n=clone(l);need(![...n.agenda,...n.history,...n.npcs,...n.factions].some(x=>x.id===e.id),'Evento duplicado');n.history.push({...e,resolvedAt:e.at,outcome:e.description});if(e.kind==='encounter'){need(n.pending.length<50,'Resolva os encontros pendentes.');n.pending.push(e.id)}while(n.history.length>200){const i=n.history.findIndex(x=>!n.pending.includes(x.id));need(i>=0,'Histórico cheio');n.history.splice(i,1)}return validate(n,map)}
function firstEncounter(l,hex,until){return l?.agenda.filter(e=>e.kind==='encounter'&&e.hex===hex&&e.at<=until).sort((a,b)=>a.at-b.at||a.id.localeCompare(b.id))[0]||null}
// A 25-mile leg is atomic. If an encounter is due at its origin before
// arrival, stop there at the encounter time rather than silently losing it.
function travelWindow(l,map,w,to){
 need(map.has(w.pos)&&map.get(to)?.passable&&adjacent(map.get(w.pos),map.get(to)),'Trecho inválido');
 need(!l?.pending.length,'Resolva o encontro antes de viajar');
 const arrival=w.hours+map.get(to).hours,stop=firstEncounter(l,w.pos,arrival);
 return stop?{interrupted:true,at:stop.at,eventId:stop.id}:{interrupted:false,at:arrival};
}
function context(l,hex){if(!l)return {npcs:[],events:[],encounters:[]};return {npcs:present(l,hex).map(({id,name,role,description})=>({id,name,role,description})),events:l.history.filter(e=>e.public&&e.hex===hex).slice(-6).map(({title,outcome,at})=>({title,outcome,at})),encounters:l.history.filter(e=>l.pending.includes(e.id)&&e.hex===hex).map(({id,title,description})=>({id,title,description}))}}
const CANONICAL_FACTIONS=[
 {id:'ordem-da-verdade',name:'A Ordem da Verdade',goal:'Preservar e estudar a numenera sob a liderança do Papa Âmbar.',influence:5,source:'Cap. 14, p. 222'},
 {id:'a-convergencia',name:'A Convergência',goal:'Acumular tecnologia antiga e poder político acima das leis locais.',influence:3,source:'Cap. 14, p. 223'},
 {id:'cavaleiros-angulanos',name:'Os Cavaleiros Angulanos',goal:'Patrulhar fronteiras e combater ameaças ultraterrestres.',influence:2,source:'Cap. 14, p. 224'},
 {id:'sonho-farpado',name:'O Sonho Farpado',goal:'Rede secreta de agentes infiltrados nas cortes do Baluarte.',influence:1,source:'Cap. 14, p. 224'},
 {id:'frotas-vermelhas',name:'As Frotas Vermelhas',goal:'Controlar rotas comerciais e mercenárias pelos mares e céus.',influence:2,source:'Cap. 14, p. 226'},
 {id:'sarracenianos',name:'Os Sarracenianos',goal:'Comerciantes nômades ligados a antigas máquinas.',influence:1,source:'Cap. 14, p. 226'}
];
function formatNinthWorldDate(hours){
 need(hour(hours),'Relógio inválido');
 const totalHours=Math.floor(hours),day=Math.floor(totalHours/24)+1,h=totalHours%24;
 const season=['Estação das Brumas','Estação Clara','Estação dos Ventos','Estação Fria'][Math.floor((day-1)/90)%4];
 const period=h<5?'Madrugada':h<12?'Manhã':h<18?'Tarde':h<20?'Crepúsculo':'Noite';
 return `Dia ${day} · ${season} · ${period} (${h}h)`;
}
function generateBiomeEncounter(terrain,seed,hours){
 const t=String(terrain||'Ermos').toLowerCase();
 const table=/ruina|ruína|maquina/.test(t)?[
  {title:'Zumbido de Autômato Antigo',description:'Uma aranha de aço patrulha os conduítes expostos.',level:3,kind:'encounter'},
  {title:'Depósito de Sucata Sintética',description:'Restos de painéis podem render peças ou uma cifra oculta.',level:2,kind:'notice'},
  {title:'Tempestade de Ventania de Ferro',description:'Nuvem microscópica altera o ar ao redor por algumas horas.',level:4,kind:'notice'}
 ]:/agua|rio|mar|pantano|pântano/.test(t)?[
  {title:'Barcaça de Sarracenianos',description:'Comerciantes oferecem suprimentos e rumores de rotas.',level:2,kind:'meeting'},
  {title:'Enxame na Margem',description:'Insetos estranhos rondam juncos metálicos.',level:3,kind:'encounter'},
  {title:'Névoa Luminescente',description:'Visibilidade reduzida sobre as águas calmas.',level:2,kind:'notice'}
 ]:[
  {title:'Caravana do Baluarte',description:'Viajantes escoltados por guardas seguem rumo ao próximo povoado.',level:2,kind:'meeting'},
  {title:'Saqueadores Margr',description:'Um bando observa a trilha de um afloramento rochoso.',level:2,kind:'encounter'},
  {title:'Monólito Zumbidor',description:'Uma agulha de vidroforte vibra em baixa frequência.',level:3,kind:'rumor'}
 ];
 let h=2166136261;const key=String(seed||'0')+'|'+t+'|'+Math.floor(hours);
 for(let i=0;i<key.length;i++)h=Math.imul(h^key.charCodeAt(i),16777619);
 const pick=table[(h>>>0)%table.length];
 return {...pick,tableSource:'tabela-mesa-nono-mundo',official:false};
}
function economyKey(s,w){return JSON.stringify([w.atlasData?.id||s.mission,w.atlasData?'hex':s.scene,w.pos,w.atlasData?'':w.side||''])}
function localEconomy(s,w,catalog){const key=economyKey(s,w);return w.economy?.[key]||{merchant:{name:'Mercador do Nono Mundo',shins:500,stock:catalog.slice(0,25).map(g=>({id:g.id,nome:g.nome||g.name,tipo:g.tipo||'equipamento',price:g.price??1,quantity:5}))},node:{remaining:3,itemId:'comp-sucata',itemName:'Sucata Numenera',itemType:'componente'}}}
function validateEconomy(e){if(e===undefined)return;need(e&&typeof e==='object'&&!Array.isArray(e)&&Object.keys(e).length<=500,'Economia regional inválida');for(const [key,v] of Object.entries(e)){need(key.length<=400&&v&&v.merchant&&v.node,'Registro econômico inválido');const m=v.merchant;need(text(m.name,100)&&Number.isSafeInteger(m.shins)&&m.shins>=0&&Array.isArray(m.stock)&&m.stock.length<=500,'Mercador inválido');const ids=new Set();for(const x of m.stock){need(id(x.id)&&!ids.has(x.id)&&text(x.nome,160)&&text(x.tipo,80)&&Number.isSafeInteger(x.price)&&x.price>=0&&Number.isSafeInteger(x.quantity)&&x.quantity>0,'Estoque inválido');ids.add(x.id)}need(Number.isInteger(v.node.remaining)&&v.node.remaining>=0&&v.node.remaining<=3&&v.node.itemId==='comp-sucata'&&v.node.itemName==='Sucata Numenera'&&v.node.itemType==='componente','Recurso local inválido')}}
function tradeBuy(hero,merchant,itemId,qty=1,negotiatedPrice=null){
 need(hero&&merchant&&Array.isArray(merchant.stock),'Comerciante inválido');
 need(Number.isInteger(qty)&&qty>0,'Quantidade inválida');
 const slot=merchant.stock.find(s=>s.id===itemId);
 need(slot&&slot.quantity>=qty,'Estoque insuficiente');
 const unitPrice=negotiatedPrice!==null?negotiatedPrice:slot.price;
 need(Number.isInteger(unitPrice)&&unitPrice>=0,'Preço inválido');
 const total=unitPrice*qty;
 need(Number.isInteger(hero.shins)&&hero.shins>=total,'Shins insuficientes');
 const nh=clone(hero),nm=clone(merchant);
 nh.shins-=total;
 const mSlot=nm.stock.find(s=>s.id===itemId);mSlot.quantity-=qty;if(mSlot.quantity===0)nm.stock=nm.stock.filter(s=>s.id!==itemId);
 nm.shins=(nm.shins??0)+total;
 const hItem=nh.inventario.find(i=>i.id===itemId);
 if(hItem)hItem.quantidade+=qty;else nh.inventario.push({id:slot.id,nome:slot.nome,tipo:slot.tipo||'equipamento',quantidade:qty});
 return {hero:nh,merchant:nm,total,unitPrice};
}
function tradeSell(hero,merchant,itemId,qty=1,unitPrice=1){
 need(hero&&merchant,'Comerciante inválido');
 need(Number.isInteger(qty)&&qty>0&&Number.isInteger(unitPrice)&&unitPrice>=0,'Valor inválido');
 const hSlot=hero.inventario.find(i=>i.id===itemId);
 need(hSlot&&hSlot.quantidade>=qty,'Item insuficiente na mochila');
 need(![hero.equippedArmor,hero.equippedWeapon,hero.equippedShield].includes(itemId)||hSlot.quantidade>qty,'Desequipe o item antes de vender a última unidade');need(!(hero.loadedAmmo?.[itemId]!==undefined&&hSlot.quantidade===qty),'Retire a arma carregada antes de vender');
 const total=unitPrice*qty;
 need((merchant.shins??0)>=total,'Comerciante sem shins suficientes');
 const nh=clone(hero),nm=clone(merchant);
 const hs=nh.inventario.find(i=>i.id===itemId);hs.quantidade-=qty;if(hs.quantidade===0)nh.inventario=nh.inventario.filter(i=>i.id!==itemId);
 nh.shins=(nh.shins??0)+total;nm.shins-=total;
 const ms=nm.stock.find(s=>s.id===itemId);if(ms)ms.quantity+=qty;else nm.stock.push({id:hSlot.id,nome:hSlot.nome,tipo:hSlot.tipo,price:Math.max(1,unitPrice*2),quantity:qty});
 return {hero:nh,merchant:nm,total};
}
function forageResource(node,hero,success){
 need(node&&Number.isInteger(node.remaining),'Recurso inválido');
 need(node.remaining>0,'Recurso esgotado neste local');
 const nn=clone(node),nh=clone(hero);
 if(!success)return {node:nn,hero:nh,collected:0,depleted:false};
 nn.remaining--;
 const found=nh.inventario.find(i=>i.id===nn.itemId);
 if(found)found.quantidade++;else nh.inventario.push({id:nn.itemId,nome:nn.itemName,tipo:nn.itemType||'componente',quantidade:1});
 return {node:nn,hero:nh,collected:1,depleted:nn.remaining===0};
}
function salvageItem(hero,itemId,success){
 const item=hero.inventario.find(i=>i.id===itemId);
 need(item&&item.quantidade>0&&['equipamento','arma','armadura','escudo'].includes(item.tipo),'Selecione equipamento desmontável');
 need(![hero.equippedArmor,hero.equippedWeapon,hero.equippedShield].includes(itemId)&&hero.loadedAmmo?.[itemId]===undefined,'Desequipe o item antes de desmontar');
 const nh=clone(hero);if(!success)return {hero:nh,collected:0};
 const slot=nh.inventario.find(i=>i.id===itemId);if(--slot.quantidade===0)nh.inventario=nh.inventario.filter(i=>i.id!==itemId);
 const scrap=nh.inventario.find(i=>i.id==='comp-sucata');
 if(scrap)scrap.quantidade++;else nh.inventario.push({id:'comp-sucata',nome:'Sucata Numenera',tipo:'componente',quantidade:1});
 return {hero:nh,collected:1};
}
function craftOrRepair(hero,{mode,outputItem,componentId,componentCost=1,hours=2,success=true}){
 need(['fabricar','reparar','desmontar'].includes(mode),'Operação de oficina inválida');
 const nh=clone(hero);
 if(componentId){
  const comp=nh.inventario.find(i=>i.id===componentId);
  need(comp&&comp.quantidade>=componentCost,'Componentes insuficientes na despensa/mochila');
  comp.quantidade-=componentCost;
  if(comp.quantidade===0)nh.inventario=nh.inventario.filter(i=>i.id!==componentId);
 }
 if(success&&outputItem){
  const ex=nh.inventario.find(i=>i.id===outputItem.id);
  if(ex)ex.quantidade+=outputItem.quantidade||1;
  else nh.inventario.push({...clone(outputItem),quantidade:outputItem.quantidade||1});
 }
 return {hero:nh,mode,hours,success,output:success?outputItem:null};
}
return {start,populateExpedition,validate,addNpc,addFaction,schedule,cancel,present,advance,resolve,immediate,economyKey,localEconomy,validateEconomy,firstEncounter,travelWindow,context,kinds,CANONICAL_FACTIONS,formatNinthWorldDate,generateBiomeEncounter,tradeBuy,tradeSell,forageResource,salvageItem,craftOrRepair};
});
