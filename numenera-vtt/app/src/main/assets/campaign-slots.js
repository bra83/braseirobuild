(function(root){'use strict';
const LEGACY='braseiro.cypher.campaigns.v1',INDEX='braseiro.cypher.campaigns.v2',PREFIX='braseiro.cypher.slot.v2.';
const validId=id=>typeof id==='string'&&/^[a-zA-Z0-9_-]{1,120}$/.test(id);
function parse(raw){const x=JSON.parse(raw||'{}');if(!x||typeof x!=='object'||Array.isArray(x))throw Error('Arquivo de campanhas inválido.');return x}
function create(storage){
 function metadata(){let raw=storage.getItem(INDEX);if(raw!==null)return parse(raw);
  const old=parse(storage.getItem(LEGACY)),index={};for(const [id,s] of Object.entries(old)){if(!validId(id)||s?.data?.id!==id)throw Error('Campanha legada inválida.');storage.setItem(PREFIX+id,JSON.stringify(s.data));index[id]={id,mission:s.mission,hero:s.data.heroes?.[0]?.nome||'Grupo',updatedAt:s.updatedAt||0}}
  storage.setItem(INDEX,JSON.stringify(index));return index}
 function save(state){if(!validId(state.id))throw Error('Identificador de campanha inválido.');const index=metadata();const id=state.id;storage.setItem(PREFIX+id,JSON.stringify(state));index[id]={id,mission:state.mission,hero:state.heroes?.[0]?.nome||'Grupo',updatedAt:Date.now()};storage.setItem(INDEX,JSON.stringify(index))}
 function load(id){if(!validId(id))throw Error('Identificador inválido.');if(!Object.hasOwn(metadata(),id))return null;const raw=storage.getItem(PREFIX+id);if(!raw)throw Error('Arquivo da campanha não encontrado.');const state=JSON.parse(raw);if(state.id!==id)throw Error('Campanha incompatível.');return state}
 function remove(id){if(!validId(id))throw Error('Identificador inválido.');const index=metadata();delete index[id];storage.setItem(INDEX,JSON.stringify(index));storage.removeItem(PREFIX+id)}
 return {metadata,save,load,remove}
}
const api={create,LEGACY,INDEX,PREFIX};if(typeof module==='object'&&module.exports)module.exports=api;else root.CampaignSlots=api})(globalThis);
