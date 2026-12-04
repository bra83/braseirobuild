/* Numenera clássico, p. 18 e 110: 1 XP por repetição, conservar o melhor.
   O resultado só é consolidado após a decisão. Sem rede, sem RAG. */
(function(root){'use strict';
function need(ok,message){if(!ok)throw Error(message)}
function eligible(base,spent={}){
 return base.heroes.filter(h=>base.present.includes(h.id)&&(h.damageStage??0)<3&&h.xp>(spent[h.id]||0));
}
function select(base,first,attempts=[],sides=20){
 const valid=n=>Number.isInteger(n)&&n>=1&&n<=sides;
 need(valid(first),'Resultado inicial inválido.');
 const spent=Object.create(null);let best=first;
 for(const {payer,die} of attempts){
  need(valid(die),'Resultado de repetição inválido.');
  need(eligible(base,spent).some(h=>h.id===payer),'Personagem sem XP disponível.');
  spent[payer]=(spent[payer]||0)+1;best=Math.max(best,die);
 }
 return {first,best,attempts:attempts.map(a=>({payer:a.payer,die:a.die})),spent:{...spent}};
}
function settle(base,result,selection){
 const q=select(base,selection.first,selection.attempts);
 need(!result.reused&&result.state!==base&&result.state.rev===base.rev+1,'Resultado já confirmado ou obsoleto.');
 need(result.state.id===base.id&&result.event.campaign===base.id&&result.event.mission===base.mission&&result.event.scene===base.scene,'Resultado de outra campanha ou cena.');
 need(result.event.die===q.best&&result.state.events.at(-1)?.id===result.event.id&&!base.events.some(e=>e.id===result.event.id),'Resultado não corresponde à rolagem escolhida.');
 if(!q.attempts.length)return result;
 const n=JSON.parse(JSON.stringify(result.state)),e=n.events.at(-1);
 for(const [id,cost] of Object.entries(q.spent)){
  const h=n.heroes.find(x=>x.id===id);
  need(h&&h.xp>=cost,'XP insuficiente na confirmação.');h.xp-=cost;
 }
 e.xpRerolls={first:q.first,kept:q.best,attempts:q.attempts,spent:q.spent};
 return {...result,state:n,event:e};
}
const api={eligible,select,settle};if(typeof module==='object')module.exports=api;else root.XpRoll=api;
})(globalThis);
