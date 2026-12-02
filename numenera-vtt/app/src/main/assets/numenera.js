/* Cenário original de homologação; não é conteúdo oficial dos livros. */
(function(root,factory){const api=factory(typeof module==='object'?require('./engine.js'):root.Cypher);if(typeof module==='object')module.exports=api;else root.Numenera=api;})(globalThis,C=>{
const opening='A velha ponte projeta silhuetas de viajantes desaparecidos. Na margem, uma moradora aponta para uma delas. “Eu conheço aquele rosto. Ele saiu daqui hoje de manhã.” O emissor sob o arco pulsa em intervalos irregulares.';
const item={id:'cifra-eco',nome:'Cifra de eco luminoso',tipo:'cifra',efeito:'Projeta uma luz imóvel por uma cena (efeito ficcional demonstrativo, adjudicação manual).'};
function start(nome='Explorador'){const h=C.makeHero({id:'heroi',nome,tipo:'Nano',descritor:'Curioso',foco:'Investiga o desconhecido',reservas:{potencia:{atual:9,max:9,margem:0},velocidade:{atual:9,max:9,margem:0},intelecto:{atual:10,max:10,margem:1}}});let s=C.campaign({id:'campanha-'+Date.now(),heroes:[h]});s.resources.emissor=1;return s}
function action(s,id,actor=s.present[0]){return {id,campaign:s.id,mission:s.mission,scene:s.scene,rev:s.rev,actor}}
return {opening,item,start,action};});
