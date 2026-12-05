#!/usr/bin/env python3
from pathlib import Path
import sys
r=Path(sys.argv[1]);e=r/'engine.js';u=r/'ui.js';o=r/'offline-content.js';s=e.read_text();v=u.read_text();c=o.read_text()
def rep(s,a,b,n=1):
 assert s.count(a)==n,(a[:100],s.count(a));return s.replace(a,b)
s=rep(s,'Jack:[10,10,10]};','Jack:[10,10,10],Glint:[8,9,11],Seeker:[9,10,9]};')
s=rep(s,'function createClassHero({','''const extendedType=t=>['Glint','Seeker'].includes(t);
const interactionSkills=['engano','persuasao','oratoria','detectar engano','intimidacao'];
function tierOptions(h,tier=h.grau){return (Catalog?.TYPES[h.tipo]||[]).filter(x=>x.tier<=tier&&!abilityOwned(h,x));}
function extendedStartingGear(h,gear){
 need(gear&&Array.isArray(gear.weapons)&&Array.isArray(gear.cyphers),'Escolha o equipamento inicial');
 const catalog=allCatalogGear(),g=gear.weapons.map(id=>catalog.find(x=>x.id===id));
 need(g.every(Boolean)&&new Set(gear.weapons).size===gear.weapons.length,'Equipamento inicial inválido');
 if(h.tipo==='Glint')need(g.length===1&&g[0].tipo==='arma'&&g[0].category==='leve','Glint escolhe uma arma leve');
 else need(g.length===2&&g[0].tipo==='arma'&&['leve','media'].includes(g[0].category)&&(g[1].tipo==='escudo'||g[1].tipo==='arma'&&['leve','media'].includes(g[1].category)),'Seeker escolhe duas armas ou arma e escudo');
 const add=(x,qty=1)=>{const i=h.inventario.find(i=>i.id===x.id);if(i)i.quantidade+=qty;else h.inventario.push({id:x.id,nome:x.nome||x.name,tipo:x.tipo,quantidade:qty,...(x.efeito?{efeito:x.efeito}:{}),...(cypherKind(x)?{cypherKind:cypherKind(x)}:{})});};
 for(const x of g){add(x);if(x.ammo){const ammo=catalog.find(z=>z.id===x.ammo);need(ammo,'Munição desconhecida');add(ammo,12);}}
 if(h.tipo==='Seeker'){const armor=catalog.find(x=>x.id===gear.armor&&x.tipo==='armadura'&&x.category==='leve');need(armor,'Escolha armadura leve');add(armor);}
 const cyphers=gear.cyphers.map(id=>Catalog.CYPHERS.find(x=>x.id===id));need(cyphers.every(Boolean)&&cyphers.length>=1,'Escolha cifras iniciais com o Mestre');
 need(cyphers.reduce((n,x)=>n+(cypherKind(x)==='ocultica'?2:1),0)===h.cypherLimit,'Preencha a carga inicial de cifras');for(const x of cyphers)add(x);
 const odd=Catalog.ODDITIES.find(x=>x.id===gear.oddity);need(odd,'Escolha uma esquisitice');add(odd);
 h.startingGearConfirmed=true;
}
function createClassHero({''')
s=rep(s,"officialDescriptor='',knowledge=[]}){","officialDescriptor='',knowledge=[],interaction=[],startingGear=null}){")
s=rep(s,"tipo==='Nano'?[0,0,1]:stats.map", "['Nano','Glint'].includes(tipo)?[0,0,1]:tipo==='Seeker'?[0,1,0]:stats.map")
s=rep(s,'Jack:8}[tipo];h.cypherLimit=tipo===\'Nano\'?3:2;',"Jack:8,Glint:9,Seeker:3}[tipo];h.cypherLimit=['Nano','Seeker'].includes(tipo)?3:2;")
s=rep(s,"Jack:['Prática com armas leves e médias','Perícia flexível']}[tipo];if(tipo==='Nano')h.skills.numenera=1;else if(skill)","Jack:['Prática com armas leves e médias','Perícia flexível'],Glint:['Prática com armas leves','Duas perícias sociais','Pronunciamentos'],Seeker:['Prática com armas leves e médias','Treinado em numenera','Treinado em defesa de Potência','Segredos de explorador']}[tipo];if(tipo==='Seeker'){h.skills.numenera=1;h.skills.defesa_potencia=1;}else if(tipo==='Glint'){need(Array.isArray(interaction)&&interaction.length===2&&new Set(interaction).size===2&&interaction.every(k=>interactionSkills.includes(k)),'Escolha duas perícias sociais diferentes');for(const k of interaction)h.skills[k]=1;}else if(tipo==='Nano')h.skills.numenera=1;else if(skill)")
s=rep(s,"need(!Catalog?.findAbility(x),'Capacidade inicial de outro tipo ou foco');return x", "need(!extendedType(tipo)&&!Catalog?.findAbility(x),'Capacidade inicial de outro tipo ou foco, ou inválida');return x")
s=rep(s,"need(new Set(h.abilities).size===h.abilities.length,'Capacidade duplicada');", "need(new Set(h.abilities).size===h.abilities.length,'Capacidade duplicada');if(extendedType(tipo))need(h.abilities.length===2,'Escolha duas capacidades iniciais distintas');")
s=rep(s,"nome:'Roupas',tipo:'equipamento',quantidade:1},...(tipo==='Nano'?", "nome:tipo==='Glint'?'Roupas elegantes':'Roupas',tipo:'equipamento',quantidade:1},...(tipo==='Glint'?[]:tipo==='Nano'?")
s=rep(s,"if(officialDescriptor)applyDescriptor(h,officialDescriptor,knowledge);return hero(h);", "if(extendedType(tipo))extendedStartingGear(h,startingGear);if(officialDescriptor)applyDescriptor(h,officialDescriptor,knowledge);return hero(h);")
s=rep(s,"function advanceHero(s,a,{kind,points,stat,skill,abilityId}){", "function advanceHero(s,a,{kind,points,stat,skill,abilityId,tierAbilityId,replaceAbilityId,replacementId}){")
s=rep(s,"if(promoted){h.grau++;h.advancements=[];", """if(promoted){h.grau++;h.advancements=[];if(extendedType(h.tipo)){
 const ab=(Catalog.TYPES[h.tipo]||[]).find(x=>x.id===tierAbilityId&&x.tier<=h.grau);need(ab&&!abilityOwned(h,ab),'Escolha uma nova capacidade para o grau alcançado');h.abilities.push(ab.id);
 if(replaceAbilityId||replacementId){const old=Catalog.TYPES[h.tipo].find(x=>x.id===replaceAbilityId),next=Catalog.TYPES[h.tipo].find(x=>x.id===replacementId);need(old&&next&&h.abilities.includes(old.id)&&old.id!==ab.id&&old.tier<h.grau&&next.tier===old.tier&&!abilityOwned(h,next),'Substituição inválida');h.abilities=h.abilities.map(x=>x===old.id?next.id:x);}
 if(h.grau===3||h.grau===5)h.cypherLimit=(h.tipo==='Glint'?2:3)+(h.grau===3?1:2);
 if(h.tipo==='Seeker'&&h.grau===2){h.skills??={};h.skills.defesa_intelecto=Math.min(2,(h.skills.defesa_intelecto||0)+1);}
 }""")
s=rep(s,"h.tipo==='Nano'?(weapon==='media'?1:weapon==='pesada'?2:0):h.tipo==='Jack'&&weapon==='pesada'?1:0", "['Nano','Glint'].includes(h.tipo)?(weapon==='media'?1:weapon==='pesada'?2:0):['Jack','Seeker'].includes(h.tipo)&&weapon==='pesada'?1:0")
s=rep(s,"x==='jack-pratica-em-armadura'||", "['jack-pratica-em-armadura','seeker-pratica-em-armadura'].includes(x)||")
s=rep(s,'typePools,createClassHero,advanceHero,','typePools,interactionSkills,tierOptions,createClassHero,advanceHero,')
# Do not silently replace default data for original three types.
v=rep(v,"['Glaive','Nano','Jack'].map(x=>option(x,x,'Jack'))", "Object.keys(C.typePools).map(x=>option(x,x,'Jack'))")
v=rep(v," const t1Opts=option", """ const gear=C.allCatalogGear(),opts=(list)=>option('','Escolher','')+list.map(x=>option(x.id,x.nome||x.name,'')).join('');
 const extra='<div id="'+prefix+'-extended" hidden><p>Glint e Seeker · Character Options 2 (2016). Escolha duas capacidades. Cifras e esquisitice devem ser aprovadas pelo mestre.</p>'+field(prefix+'-type-ab2','Segunda capacidade inicial','')+field(prefix+'-social1','Perícia social 1',C.interactionSkills.map(x=>option(x,x,'persuasao')).join(''))+field(prefix+'-social2','Perícia social 2',C.interactionSkills.map(x=>option(x,x,'engano')).join(''))+field(prefix+'-startweapon1','Primeira arma',opts(gear.filter(x=>x.tipo==='arma'&&['leve','media'].includes(x.category))))+field(prefix+'-startweapon2','Segunda arma ou escudo (Seeker)',opts(gear.filter(x=>x.tipo==='escudo'||x.tipo==='arma'&&['leve','media'].includes(x.category))))+field(prefix+'-startarmor','Armadura leve (Seeker)',opts(gear.filter(x=>x.tipo==='armadura'&&x.category==='leve')))+[1,2,3].map(i=>field(prefix+'-startcypher'+i,'Cifra '+i+' (ocúltica vale 2)',opts(gear.filter(x=>x.tipo==='cifra')))).join('')+field(prefix+'-startoddity','Esquisitice',opts(gear.filter(x=>RulesCatalog.ODDITIES.some(y=>y.id===x.id))))+'</div>';
 const t1Opts=option""")
v=rep(v,"t1Opts)+'<p class=\"muted\">Bases: Glaive 11/10/7 · Nano 7/9/12 · Jack 10/10/10.","t1Opts)+extra+'<p class=\"muted\">Bases: Glaive 11/10/7 · Nano 7/9/12 · Jack 10/10/10 · Glint 8/9/11 · Seeker 9/10/9.")
v=rep(v," if(v('type-ab'))extraAbs.unshift(v('type-ab'));", " if(v('type-ab'))extraAbs.unshift(v('type-ab'));const extended=['Glint','Seeker'].includes(v('type'));if(extended){extraAbs.splice(0,extraAbs.length,v('type-ab'),v('type-ab2'));}")
v=rep(v,"abilities:[...new Set(extraAbs)].slice(0,2),officialDescriptor:","abilities:extended?extraAbs:[...new Set(extraAbs)].slice(0,2),interaction:[v('social1'),v('social2')],startingGear:extended?{weapons:[v('startweapon1'),...(v('type')==='Seeker'?[v('startweapon2')]:[])],armor:v('startarmor'),cyphers:[1,2,3].map(i=>v('startcypher'+i)).filter(Boolean),oddity:v('startoddity')}:null,officialDescriptor:")
v=rep(v,"if(choice)choice.innerHTML=option('','Manual / nenhuma','')+(RulesCatalog.TYPES[el.value]||[]).filter(ab=>ab.tier===1).map(ab=>option(ab.id,ab.name,'')).join('');return}","const ext=get(k.replace(/-type$/,'-extended')),second=get(k.replace(/-type$/,'-type-ab2'));if(choice)choice.innerHTML=option('','Manual / nenhuma','')+(RulesCatalog.TYPES[el.value]||[]).filter(ab=>ab.tier===1).map(ab=>option(ab.id,ab.name,'')).join('');if(ext)ext.hidden=!['Glint','Seeker'].includes(el.value);if(second)second.innerHTML=choice.innerHTML;return}")
# At promotion present the real choice rather than automatically choosing a power.
v=rep(v," const typeAbs=C.ownedAbilities(h).filter(ab=>ab.tipo);", """ const typeAbs=C.ownedAbilities(h).filter(ab=>ab.tipo);
 const tierPanel=['Glint','Seeker'].includes(h.tipo)&&used.length===3&&h.grau<6?'<p>Ao alcançar o grau '+(h.grau+1)+', escolha a nova capacidade:</p>'+field('tier-new-'+h.id,'Nova capacidade do grau',option('','Escolher','')+C.tierOptions(h,h.grau+1).map(a=>option(a.id,a.name+' (grau '+a.tier+')','')).join(''))+field('tier-old-'+h.id,'Substituir capacidade anterior (opcional)',option('','Manter todas','')+typeAbs.map(a=>option(a.id,a.name,'' )).join(''))+field('tier-replace-'+h.id,'Substituição do mesmo grau',option('','Sem substituição','')+C.tierOptions(h,h.grau).map(a=>option(a.id,a.name+' (grau '+a.tier+')','')).join('')):'';""")
v=rep(v,"+field('adv-kind-'+h.id,", "+tierPanel+field('adv-kind-'+h.id,")
v=rep(v,"abilityId:get('adv-skill-'+id).value});", "abilityId:get('adv-skill-'+id).value,tierAbilityId:get('tier-new-'+id)?.value,replaceAbilityId:get('tier-old-'+id)?.value,replacementId:get('tier-replace-'+id)?.value});")
# Base profile references are distinct from individual ability records.
c=rep(c,' for(const [name,list] of Object.entries(R.TYPES))'," add('tipo-base:glint','Tipos','Glint','Diplomata e especialista social. Reservas 8/9/11, mais 6 pontos; Margem 1 em Intelecto, carga inicial 2, 9 shins e duas perícias sociais. Escolhe dois pronunciamentos no grau 1, mais um a cada novo grau. Carga 3 no grau 3 e 4 no grau 5.','Character Options 2 (2016), pp. 5–14');\n add('tipo-base:seeker','Tipos','Seeker','Explorador. Reservas 9/10/9, mais 6 pontos; Margem 1 em Velocidade, treinado em numenera e defesa de Potência, carga inicial 3, 3 shins. Escolhe dois segredos no grau 1 e mais um a cada novo grau. Defesa de Intelecto treinada no grau 2; carga 4 no grau 3 e 5 no grau 5.','Character Options 2 (2016), pp. 15–23');\n for(const [name,list] of Object.entries(R.TYPES))")
e.write_text(s);u.write_text(v);o.write_text(c)
