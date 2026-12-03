/* Atlas independente: dados privados importáveis, sem cartografia fictícia oficial. */
(function(root,factory){const api=factory();if(typeof module==='object')module.exports=api;else root.AtlasCore=api})(globalThis,()=>{
const fail=(ok,msg)=>{if(!ok)throw Error(msg)};
const dirs=[[1,0],[1,-1],[0,-1],[-1,0],[-1,1],[0,1]];
const key=(q,r)=>q+','+r;
const dist=(a,b)=>(Math.abs(a.q-b.q)+Math.abs(a.r-b.r)+Math.abs(a.q+a.r-b.q-b.r))/2;
const str=(x,n)=>typeof x==='string'&&x.trim().length>0&&x.length<=n;
function load(raw){
 fail(raw&&raw.format==='braseiro-atlas-v1'&&raw.hexMiles===25&&str(raw.id,80)&&str(raw.name,160),'Formato ou escala inválida');
 fail(Array.isArray(raw.hexes)&&raw.hexes.length>0&&raw.hexes.length<=20000,'Hexágonos inválidos');
 const map=new Map(),poiIds=new Set();
 for(const h of raw.hexes){
 fail(h&&Number.isInteger(h.q)&&Number.isInteger(h.r)&&Math.abs(h.q)<=10000&&Math.abs(h.r)<=10000,'Coordenada inválida');
 const k=key(h.q,h.r);fail(!map.has(k)&&str(h.name,160)&&str(h.terrain,80),'Hex duplicado ou inválido');
 fail(typeof h.passable==='boolean'&&Number.isFinite(h.hours)&&h.hours>0&&h.hours<=240,'Travessia inválida');
 fail(Array.isArray(h.pois)&&h.pois.length<=100,'POIs inválidos');
 for(const p of h.pois){fail(p&&str(p.id,100)&&!poiIds.has(p.id)&&str(p.name,160)&&str(p.kind,80)&&str(p.source,300),'POI inválido ou sem fonte');poiIds.add(p.id)}
 map.set(k,JSON.parse(JSON.stringify(h)));
 }
 return map;
}
function neighbors(map,k){const h=map.get(k);fail(h,'Hex desconhecido');return dirs.map(([q,r])=>key(h.q+q,h.r+r)).filter(x=>map.get(x)?.passable)}
function route(map,start,end){
 fail(map.has(start)&&map.has(end),'Destino desconhecido');if(start===end)return {path:[start],miles:0,hours:0};if(!map.get(end).passable)return null;
 const costs=new Map([[start,0]]),prev=new Map(),queue=[];
 function push(item){let i=queue.length;queue.push(item);while(i>0){const p=(i-1)>>1;if(queue[p][0]<=item[0])break;queue[i]=queue[p];i=p}queue[i]=item}
 function pop(){const first=queue[0],last=queue.pop();if(queue.length){let i=0;while(i*2+1<queue.length){let c=i*2+1;if(c+1<queue.length&&queue[c+1][0]<queue[c][0])c++;if(last[0]<=queue[c][0])break;queue[i]=queue[c];i=c}queue[i]=last}return first}
 push([0,start]);while(queue.length){const [cost,k]=pop();if(cost!==costs.get(k))continue;if(k===end){const path=[k];while(path[0]!==start)path.unshift(prev.get(path[0]));return {path,miles:(path.length-1)*25,hours:cost}}
 for(const next of neighbors(map,k)){const c=cost+map.get(next).hours;if(c<(costs.get(next)??Infinity)){costs.set(next,c);prev.set(next,k);push([c,next])}}}return null
}
function searchDestinations(map,w,query='',limit=100){const q=String(query).normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase().trim(),norm=x=>String(x).normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase();const here=map.get(w.pos);return [...map].filter(([k,h])=>fogVisible(map,w,k)&&(!q||norm(k+' '+h.name+' '+visiblePois(h,w).map(p=>p.name).join(' ')).includes(q))).sort((a,b)=>q?Number(b[0]===q)-Number(a[0]===q)||dist(here,a[1])-dist(here,b[1]):Number(b[1].pois.some(p=>p.public))-Number(a[1].pois.some(p=>p.public))||dist(here,a[1])-dist(here,b[1])).slice(0,limit)}
function travel(map,w,to){fail(w&&map.has(w.pos)&&neighbors(map,w.pos).includes(to),'Travessia não adjacente ou bloqueada');fail(Number.isFinite(w.hours)&&w.hours>=0&&Number.isFinite(w.miles)&&w.miles>=0&&Array.isArray(w.visited),'Estado de viagem inválido');return {...w,pos:to,hours:w.hours+map.get(to).hours,miles:w.miles+25,visited:[...new Set([...w.visited,to])]}}
function center(q,r,cal){fail(Number.isFinite(cal?.pixelsPer25Miles)&&cal.pixelsPer25Miles>0&&Number.isFinite(cal.x)&&Number.isFinite(cal.y),'Calibração inválida');const d=cal.pixelsPer25Miles;return {x:cal.x+d*(q+r/2),y:cal.y+d*Math.sqrt(3)/2*r}}
function applyTerrain(map,overrides,current){
 if(overrides===undefined)return map;
 fail(overrides&&typeof overrides==='object'&&!Array.isArray(overrides)&&Object.keys(overrides).length<=map.size,'Revisões de terreno inválidas');
 for(const [k,o] of Object.entries(overrides)){fail(map.has(k)&&o&&str(o.terrain,80)&&str(o.source,300)&&typeof o.passable==='boolean'&&Number.isFinite(o.hours)&&o.hours>0&&o.hours<=240,'Revisão de hex inválida');fail(k!==current||o.passable,'Não bloqueie o hex ocupado pelo grupo');}
 const result=new Map(map);for(const [k,o] of Object.entries(overrides))result.set(k,{...map.get(k),terrain:o.terrain,hours:o.hours,passable:o.passable,terrainSource:o.source});return result;
}
function validateWorld(w){
 if(!w?.atlasData)return null;
 const map=applyTerrain(load(w.atlasData),w.terrainOverrides,w.pos);
 fail(map.has(w.pos)&&Array.isArray(w.visited)&&w.visited.includes(w.pos)&&w.visited.every(k=>map.has(k)),'Localização ou descobertas incompatíveis');
 fail(Number.isFinite(w.hours)&&w.hours>=0&&Number.isFinite(w.miles)&&w.miles>=0,'Relógio ou distância inválidos');
 fail(!w.discoveredPois||Array.isArray(w.discoveredPois)&&w.discoveredPois.every(id=>[...map.values()].some(h=>h.pois.some(p=>p.id===id))),'POIs descobertos inválidos');
 return map;
}
function enter(raw,start){const map=load(raw);fail(map.get(start)?.passable,'Hex inicial inválido ou bloqueado');return {atlasData:JSON.parse(JSON.stringify(raw)),pos:start,visited:[start],discoveredPois:[],hours:16,miles:0}}
function discover(map,w,poiId){const h=map.get(w.pos),p=h?.pois.find(p=>p.id===poiId);fail(p,'POI não está neste hex');return {...w,discoveredPois:[...new Set([...(w.discoveredPois||[]),poiId])]}}
// Similaridade plana: dois centros conhecidos, escala de 25 milhas e rotação.
function calibrate(a,b,width,height,source){
 fail(Number.isInteger(width)&&width>0&&width<=12000&&Number.isInteger(height)&&height>0&&height<=12000&&str(source,300),'Dimensão ou fonte inválida');
 for(const p of [a,b])fail(p&&Number.isInteger(p.q)&&Number.isInteger(p.r)&&Math.abs(p.q)<=10000&&Math.abs(p.r)<=10000&&Number.isFinite(p.x)&&Number.isFinite(p.y)&&p.x>=0&&p.x<=width&&p.y>=0&&p.y<=height,'Ponto de controle inválido');
 const u=center(b.q-a.q,b.r-a.r,{x:0,y:0,pixelsPer25Miles:1}),dx=b.x-a.x,dy=b.y-a.y;
 const norm=u.x*u.x+u.y*u.y;fail(norm>0&&Math.hypot(dx,dy)>=2,'Use dois centros distintos');
 const c=(dx*u.x+dy*u.y)/norm,d=(dy*u.x-dx*u.y)/norm,scale=Math.hypot(c,d);
 fail(scale>=1&&scale<=Math.max(width,height),'Escala de imagem inválida');
 const origin=center(a.q,a.r,{x:0,y:0,pixelsPer25Miles:1});
 return {x:a.x-c*origin.x+d*origin.y,y:a.y-d*origin.x-c*origin.y,c,d,pixelsPer25Miles:scale,width,height,source};
}
function project(q,r,cal){fail(cal&&[cal.x,cal.y,cal.c,cal.d].every(Number.isFinite)&&Math.hypot(cal.c,cal.d)>0,'Calibração inválida');const p=center(q,r,{x:0,y:0,pixelsPer25Miles:1});return {x:cal.x+cal.c*p.x-cal.d*p.y,y:cal.y+cal.d*p.x+cal.c*p.y}}
function polygon(q,r,cal){const p=project(q,r,cal),rad=Math.hypot(cal.c,cal.d)/Math.sqrt(3),angle=Math.atan2(cal.d,cal.c);return Array.from({length:6},(_,i)=>({x:p.x+rad*Math.cos(angle+(i*60-30)*Math.PI/180),y:p.y+rad*Math.sin(angle+(i*60-30)*Math.PI/180)}))}
function hash(s){let h=2166136261;for(let i=0;i<s.length;i++)h=Math.imul(h^s.charCodeAt(i),16777619);return h>>>0}
function conditions(map,w){
 const h=map.get(w.pos);fail(h&&Number.isFinite(w.hours)&&w.hours>=0,'Estado regional inválido');
 const hour=w.hours%24,period=hour<5?'madrugada':hour<12?'manhã':hour<18?'tarde':hour<20?'crepúsculo':'noite';
 const terrain=h.terrain.toLowerCase(),choices=/desert|areia|sal|árid/.test(terrain)?['céu limpo','vento seco','poeira']: /rio|água|lago|pântano|bosque|floresta/.test(terrain)?['céu limpo','névoa baixa','chuva','nublado']:['céu limpo','nublado','vento','chuva'];
 const region=h.region||h.terrain,epoch=Math.floor(w.hours/6),seed=w.atlasData?.id||'demo',weather=choices[hash(seed+'|'+region+'|'+epoch)%choices.length];
 return {period,weather,region,epoch,nextChange:(epoch+1)*6};
}
function visiblePois(h,w,reveal=false){return h.pois.filter(p=>reveal||p.public===true||(w.discoveredPois||[]).includes(p.id))}
function calibrateAndVerify(a,b,check,width,height,source){
 const cal=calibrate(a,b,width,height,source);
 if(!check)return {cal,residualPx:0,residualMiles:0};
 fail(Number.isInteger(check.q)&&Number.isInteger(check.r)&&Number.isFinite(check.x)&&Number.isFinite(check.y),'Ponto independente inválido');
 const proj=project(check.q,check.r,cal);
 const residualPx=Math.round(Math.hypot(proj.x-check.x,proj.y-check.y)*100)/100;
 const residualMiles=Math.round((residualPx/cal.pixelsPer25Miles)*25*100)/100;
 return {cal,residualPx,residualMiles};
}
function fogVisible(map,w,k){
 if(!w?.fogOfWar)return true;
 if((w.visited||[]).includes(k))return true;
 const h=map.get(k);if(!h)return false;
 return (w.visited||[]).some(vk=>{const vh=map.get(vk);return vh&&dist(vh,h)<=1});
}
const NINTH_WORLD_GAZETTEER=[
 {id:'qi',name:'Qi',region:'O Baluarte',kind:'Capital',source:'Cap. 11, p. 166'},
 {id:'charmonde',name:'Charmonde',region:'Navarene · O Baluarte',kind:'Cidade',source:'Cap. 11, p. 138'},
 {id:'fasten',name:'Fasten',region:'Navarene · O Baluarte',kind:'Vila',source:'Cap. 11, p. 140'},
 {id:'monolito-ambar',name:'O Monólito Âmbar',region:'Navarene · O Baluarte',kind:'Maravilha',source:'Cap. 11, p. 144'},
 {id:'cidade-pontes',name:'A Cidade das Pontes',region:'Reino Marítimo de Ghan · O Baluarte',kind:'Cidade',source:'Cap. 11, p. 145'},
 {id:'castelo-sarrat',name:'Castelo Sarrat',region:'Draolis · O Baluarte',kind:'Fortaleza',source:'Cap. 11, p. 150'},
 {id:'auspar',name:'Auspar',region:'Thaemor · O Baluarte',kind:'Cidade',source:'Cap. 11, p. 153'},
 {id:'invicto',name:'Invicto',region:'Malevich · O Baluarte',kind:'Cidade',source:'Cap. 11, p. 156'},
 {id:'mulen',name:'Mulen',region:'Iscobal · O Baluarte',kind:'Cidade',source:'Cap. 11, p. 159'},
 {id:'rarmon',name:'Rarmon',region:'Império Pítaro · O Baluarte',kind:'Cidade',source:'Cap. 11, p. 162'},
 {id:'aian',name:'Aian',region:'Milave · O Baluarte',kind:'Cidade',source:'Cap. 11, p. 164'},
 {id:'alem-bordas',name:'Terras do Além',region:'O Além',kind:'Região',source:'Cap. 12, p. 174'},
 {id:'alem-do-alem',name:'Além do Além',region:'Além do Além',kind:'Região',source:'Cap. 13, p. 213'}
];
return {applyTerrain,searchDestinations,load,neighbors,route,travel,center,dist,key,validateWorld,enter,discover,calibrate,calibrateAndVerify,project,polygon,conditions,visiblePois,fogVisible,NINTH_WORLD_GAZETTEER};
});
