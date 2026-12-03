/* Braseiro Numenera: Aventuras e Gerenciador de Campanhas (Demo + Acervo Cap. 26 + Sandbox). */
(function(root,factory){const api=factory();if(typeof module==='object')module.exports=api;else root.Adventures=api;})(globalThis,()=>{
 'use strict';
 const CATALOG=[
  {
   id:'ponte',
   title:'A ponte que se lembra',
   source:'Aventura demonstrativa original do Braseiro',
   kind:'demo',
   startScene:'margem-oeste',
   hook:'Uma imagem atravessa a ponte antes do homem que deveria projetá-la. Na margem, Iria espera uma explicação.'
  },
  {
   id:'nave-semeadora',
   title:'Nave Semeadora',
   source:'Numenera Livro Básico BR, Cap. 26, pp. 379–384',
   kind:'acervo',
   startScene:'druissi-praca',
   hook:'Em Druissi, povoado de banhos quentes sobre uma estrutura antiga enterrada, o prefeito oferece recompensa para selar a brecha, Geirn implora pelo resgate de sua esposa e Theybis (dos Hozai) busca amostras do interior.',
   npcs:[
    {id:'npc-geirn',name:'Geirn',role:'morador desesperado',description:'Sua esposa desapareceu rumo à estrutura enterrada sob Druissi.',scene:'druissi-praca'},
    {id:'npc-theybis',name:'Theybis',role:'iniciado Hozai',description:'Pede amostras das câmaras internas em troca de conhecimento e shins.',scene:'druissi-praca'},
    {id:'npc-prefeito',name:'Prefeito de Druissi',role:'autoridade local',description:'Quer a brecha selada e silêncio sobre os perigos sob a cidade.',scene:'druissi-praca'}
   ],
   scenes:{
    'druissi-praca':{name:'Praça de Druissi',intro:'Vapor morno sobe dos canais de pedra de Druissi. Perto da fenda recém-aberta, Geirn torce as mãos enquanto Theybis observa das sombras do pórtico.',exits:['semeadora-mezanino']},
    'semeadora-mezanino':{name:'Mezanino da Nave Semeadora',intro:'Cabos antigos e tecidos metálicos pendem do teto. Uma grade energizada separa a passarela da câmara principal; ao lado, um círculo gelatinoso laranja pulsa no piso.',exits:['druissi-praca','semeadora-alagada']},
    'semeadora-alagada':{name:'Câmara Alagada',intro:'Degraus molhados descem até 1,8 m de água escura. Vozes angustiadas ecoam da superfície onde algo se agita.',exits:['semeadora-mezanino','semeadora-corredor']},
    'semeadora-corredor':{name:'Corredor em Chamas',intro:'Um mostrador com símbolos desconhecidos repousa na extremidade norte diante de um bocal térmico pronto para disparar.',exits:['semeadora-alagada','semeadora-sementes']},
    'semeadora-sementes':{name:'Câmara das Sementes',intro:'Oito nódulos azuis luminosos de 60 cm cintilam entre cabos e consoles. Cada um guarda uma consciência ultraterrestre adormecida.',exits:['semeadora-corredor']}
   },
   paths:[
    {id:'resgate-destruicao',label:'Percurso A: Resgate e destruição das Sementes'},
    {id:'furtivo-hozai',label:'Percurso B: Infiltração pela escotilha oculta e coleta de amostras para Theybis'}
   ]
  },
  {
   id:'sandbox-baluarte',
   title:'Sandbox: Estradas do Baluarte',
   source:'Numenera Livro Básico BR, Cap. 11–14',
   kind:'sandbox',
   startScene:'qi-portao',
   hook:'As estradas entre Qi, Charmonde e Fasten fervilham com caravanas, rumores da Ordem da Verdade e relíquias recém-descobertas.'
  }
 ];
 function getAdventure(id){return CATALOG.find(a=>a.id===id)||CATALOG[0]}
 return {CATALOG,getAdventure};
});
