/* Catálogo navegável e determinístico; nenhuma dependência de Gemini, vetor, rede ou RAG. */
(function(root){'use strict';
const normalize=x=>String(x??'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLocaleLowerCase('pt-BR').replace(/[^a-z0-9]+/g,' ').trim();
const stat=x=>({potencia:'Potência',velocidade:'Velocidade',intelecto:'Intelecto'})[x]||x||'';
function catalog(C,R,L,A){const rows=[];const add=(id,category,title,summary,source,aliases=[])=>{if(!title)return;rows.push({id:String(id),category,title:String(title),summary:String(summary||'Descrição detalhada ainda não cadastrada.'),source:String(source||'Registro local da mesa'),aliases})};
 for(const x of L.entries)add('regra:'+x.id,'Regras',x.title,x.summary,L.cite(x),[x.tags]);
 for(const x of R.RULES_REGISTRY)add('formula:'+x.id,'Fórmulas',x.title,x.formula,x.source);
 for(const [name,d] of Object.entries(C.descriptors))add('descritor:'+name,'Descritores',name,[d.stat?stat(d.stat)+' '+(d.bonus>0?'+':'')+d.bonus:'',d.trained?.length?'Treinado: '+d.trained.join(', '):'',d.inapt?.length?'Inapto: '+d.inapt.join(', '):'',d.manual||''].filter(Boolean).join(' · '),'Numenera clássico, cap. 5');
 const ability=x=>['Grau '+x.tier,x.costAmount?'Custo: '+x.costAmount+' '+stat(x.costStat):'Sem custo registrado',x.range?'Alcance: '+x.range:'',x.summary||''].filter(Boolean).join(' · ');
 for(const [name,list] of Object.entries(R.TYPES))for(const x of list)add('tipo:'+x.id,'Capacidades de tipo',x.name,name+' · '+ability(x),x.source,[x.enName,name]);
 for(const x of R.FOCI){add('foco:'+x.id,'Focos',x.name,Object.values(x.tiers).map(a=>a.tier+': '+a.name).join(' · '),x.source,[x.enName]);for(const a of Object.values(x.tiers))add('foco-hab:'+a.id,'Capacidades de foco',a.name,x.name+' · '+ability(a),a.source,[x.name,a.enName])}
 for(const x of C.allCatalogGear())add('equip:'+x.id,'Equipamentos',x.nome||x.name,[x.price!=null?'Preço: '+x.price+' shins':'',x.range?'Alcance: '+x.range:'',x.category?'Categoria: '+x.category:'',x.notes||x.efeito||x.description||''].filter(Boolean).join(' · '),x.source||'Catálogo mecânico local');
 for(const [category,list] of [['Cifras',R.CYPHERS],['Artefatos',R.ARTIFACTS],['Esquisitices',R.ODDITIES]])for(const x of list)add(category+':'+x.id,category,x.name,[x.levelDice?'Dado de nível: '+x.levelDice:'',x.efeito||x.summary||'',x.depletionSides?'Esgotamento: '+x.depletionMax+' em d'+x.depletionSides:''].filter(Boolean).join(' · '),x.source);
 for(const x of R.CREATURES)add('criatura:'+x.id,'Bestiário',x.name,['Nível '+x.level,'Vitalidade '+x.hp,'Armadura '+x.armor,'Dano '+x.damage,'Defesa '+stat(x.defense),'Movimento '+x.movement,x.motivation?'Motivação: '+x.motivation:'',x.modifications||''].filter(Boolean).join(' · '),x.source);
 for(const x of A.CATALOG)add('aventura:'+x.id,'Aventuras',x.title,x.hook,x.source);
 return rows;}
function search(rows,query,category='',limit=100){const q=normalize(query),tokens=q.split(' ').filter(Boolean);return rows.filter(r=>!category||r.category===category).map(r=>{const title=normalize(r.title),aliases=normalize((r.aliases||[]).join(' ')),body=normalize(r.summary);let score=q?(title===q?100:title.includes(q)?35:0)+(aliases.includes(q)?20:0)+tokens.reduce((v,t)=>v+(title.includes(t)?5:aliases.includes(t)?3:body.includes(t)?1:0),0):1;return {r,score}}).filter(x=>x.score>0).sort((a,b)=>b.score-a.score||a.r.title.localeCompare(b.r.title,'pt-BR')).slice(0,limit).map(x=>x.r)}
function exact(rows,query){const q=normalize(query);if(!q)return null;const hits=rows.filter(r=>normalize(r.title)===q||normalize(r.id)===q||(r.aliases||[]).filter(Boolean).some(a=>normalize(a)===q));return hits.length===1?hits[0]:null}
const api={catalog,search,exact,normalize};if(typeof module==='object')module.exports=api;else root.OfflineContent=api;
})(globalThis);
