'use strict';
const terrains=[
 ['Serra de Sal','serra','Cristais ocos assobiam entre as cristas.'],
 ['Bosque de Vidro','bosque','As folhas transparentes tilintam quando vocês passam.'],
 ['Planície de Cobre','campo','Fios de cobre afloram entre as raízes.'],
 ['Lago das Agulhas','água','Colunas finas riscam a superfície do lago.'],
 ['Jardim de Antenas','ruína','As antenas inclinam as pontas para o vale.']
];
const atlas=new Map();
for(let r=-2;r<=2;r++)for(let q=-2;q<=2;q++){
 if(Math.abs(q+r)>2)continue;
 const t=terrains[((q+3)*7+(r+2)*3)%5];
 atlas.set(q+','+r,{q,r,name:t[0]+' · '+String.fromCharCode(67+q)+(r+3),terrain:t[1],intro:t[2]});
}
function landmark(key,name,terrain,intro){Object.assign(atlas.get(key),{name,terrain,intro})}
landmark('0,0','Ponte dos Ecos','rio','Sob o arco, uma segunda sombra acompanha cada passo com um instante de atraso.');
landmark('1,0','Estação de Escuta','ruína','Um fio vibra dentro da parede. Atrás de uma comporta, alguém bate três vezes.');
landmark('-1,1','Povoado das Velas','campo','Velas de pano giram nos telhados. Uma mecânica pousa a chave inglesa ao ver vocês chegarem.');
const distance=(a,b)=>(Math.abs(a.q-b.q)+Math.abs(a.r-b.r)+Math.abs(a.q+a.r-b.q-b.r))/2;
const colors={serra:'#6b655b',bosque:'#435f4e',campo:'#686c50',água:'#365865',ruína:'#6e5d53',rio:'#40676a'};
const marks={serra:'⌁',bosque:'♧',campo:'≋',água:'≈',ruína:'⌬',rio:'⌒'};
function hexMap(w,pick){
 const z=w.zoom||1, width=440/z,height=320/z;
 const center=atlas.get(w.pos),cx=z>1?Math.sqrt(3)*35*(center.q+center.r/2):0,cy=z>1?52.5*center.r:0;
 return '<svg class="atlas" role="group" aria-label="Atlas regional interativo" viewBox="'+[cx-width/2,cy-height/2,width,height].join(' ')+'">'+Array.from(atlas,([key,h])=>{
 const x=35*Math.sqrt(3)*(h.q+h.r/2),y=52.5*h.r,points=Array.from({length:6},(_,i)=>{const a=(i*60-30)*Math.PI/180;return (x+34*Math.cos(a))+','+(y+34*Math.sin(a))}).join(' ');
 const here=key===w.pos;
 return '<g tabindex="0" role="button" aria-label="'+h.name+'" data-hex="'+key+'"><title>'+h.name+'</title><polygon points="'+points+'" fill="'+colors[h.terrain]+'" stroke="'+(pick===key?'#ffe1a1':here?'#c7ffdf':'#273c37')+'" stroke-width="'+(here||pick===key?3:1)+'"/><text x="'+x+'" y="'+(y+1)+'" class="glyph">'+(here?'◆':marks[h.terrain])+'</text><text x="'+x+'" y="'+(y+16)+'">'+String.fromCharCode(67+h.q)+(h.r+3)+'</text></g>'}).join('')+'</svg>';
}
