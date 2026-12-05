/* Numenera clássico, p. 18 e 110: 1 XP por repetição, conservar o melhor.
   O resultado só é consolidado após a decisão. Sem rede, sem RAG. */
(function(root){'use strict';
function need(ok,message){if(!ok)throw Error(message)}
function eligible(base,spent={}){
 return base.heroes.filter(h=>base.present.includes(h.id)&&(h.damageStage??0)<3&&h.xp>(Object.hasOwn(spent,h.id)?spent[h.id]:0));
}
function select(base,first,attempts=[],sides=20,prefer='higher'){
 need(['higher','lower'].includes(prefer),'Critério de rolagem inválido');
 const valid=n=>Number.isInteger(n)&&n>=1&&n<=sides;
 need(valid(first),'Resultado inicial inválido.');
 const spent=Object.create(null);let best=first;
 for(const {payer,die} of attempts){
  need(valid(die),'Resultado de repetição inválido.');
  need(eligible(base,spent).some(h=>h.id===payer),'Personagem sem XP disponível.');
  spent[payer]=(spent[payer]||0)+1;best=prefer==='lower'?Math.min(best,die):Math.max(best,die);
 }
 return {first,best,attempts:attempts.map(a=>({payer:a.payer,die:a.die})),spent:{...spent}};
}
function settle(base,result,selection,sides=20,field='die',prefer='higher'){
 const q=select(base,selection.first,selection.attempts,sides,prefer);
 need(!result.reused&&result.state!==base&&result.state.rev===base.rev+1,'Resultado já confirmado ou obsoleto.');
 need(result.state.id===base.id&&result.event.campaign===base.id&&result.event.mission===base.mission&&result.event.scene===base.scene,'Resultado de outra campanha ou cena.');
 need(result.event[field]===q.best&&result.state.events.at(-1)?.id===result.event.id&&!base.events.some(e=>e.id===result.event.id),'Resultado não corresponde à rolagem escolhida.');
 if(!q.attempts.length)return result;
 const n=JSON.parse(JSON.stringify(result.state)),e=n.events.at(-1);
 for(const [id,cost] of Object.entries(q.spent)){
  const h=n.heroes.find(x=>x.id===id);
  need(h&&h.xp>=cost,'XP insuficiente na confirmação.');h.xp-=cost;
 }
 e.xpRerolls={sides,first:q.first,kept:q.best,attempts:q.attempts,spent:q.spent};
 return {...result,state:n,event:e};
}
function settleBatch(base,result,selections){
 need(!result.reused&&result.state.id===base.id&&result.state.rev===base.rev+1&&result.event.campaign===base.id&&result.event.scene===base.scene&&result.event.mission===base.mission&&result.state.events.at(-1)?.id===result.event.id&&!base.events.some(e=>e.id===result.event.id),'Resultado de iniciativa obsoleto.');
 const n=JSON.parse(JSON.stringify(result.state)),e=n.events.at(-1),used=Object.create(null),audit=[];
 for(const {actor,selection} of selections){
  need(!audit.some(x=>x.actor===actor)&&e.initiative?.[actor]===selection.best,'Iniciativa divergente.');
  const available=JSON.parse(JSON.stringify(base));for(const h of available.heroes)h.xp-=used[h.id]||0;
  const q=select(available,selection.first,selection.attempts);need(q.best===selection.best,'Resultado de iniciativa adulterado.');audit.push({actor,...q});
  for(const [id,cost] of Object.entries(q.spent))used[id]=(used[id]||0)+cost;
 }
 for(const [id,cost] of Object.entries(used)){const h=n.heroes.find(x=>x.id===id);need(h&&h.xp>=cost,'XP insuficiente.');h.xp-=cost;}
 if(Object.keys(used).length)e.xpInitiative=audit;
 return {...result,state:n,event:e};
}
function settleArea(base,result,selections){
 need(!result.reused&&result.state.id===base.id&&result.state.rev===base.rev+1&&result.event.campaign===base.id&&result.event.scene===base.scene&&result.event.mission===base.mission&&result.state.events.at(-1)?.id===result.event.id&&!base.events.some(e=>e.id===result.event.id),'Resultado de área obsoleto.');
 const expected=[...(result.event.die===null?[]:[{actor:result.event.actor,key:'attack',die:result.event.die}]),...Object.entries(result.event.areaDefenses||{}).map(([actor,die])=>({actor,key:'defense',die}))];need(selections.length===expected.length,'Rolagens de área incompletas.');const n=JSON.parse(JSON.stringify(result.state)),available=JSON.parse(JSON.stringify(base)),audit=[];
 for(let i=0;i<expected.length;i++){const x=expected[i],{actor,key,selection}=selections[i];need(actor===x.actor&&key===x.key,'Ator de rolagem divergente.');const q=select(available,selection.first,selection.attempts);need(q.best===x.die&&selection.best===q.best,'Resultado de área divergente.');for(const [id,cost] of Object.entries(q.spent)){const h=available.heroes.find(x=>x.id===id),f=n.heroes.find(x=>x.id===id);need(f&&f.xp>=cost,'XP insuficiente.');h.xp-=cost;f.xp-=cost;}audit.push({actor,key,...q});}
 const e=n.events.at(-1);e.areaRolls=audit;return {...result,state:n,event:e};
}
const api={eligible,select,settle,settleBatch,settleArea};if(typeof module==='object')module.exports=api;else root.XpRoll=api;
})(globalThis);
