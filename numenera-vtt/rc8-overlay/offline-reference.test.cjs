const test=require('node:test'),assert=require('node:assert/strict');
const O=require('./assets/offline-content.js'),C=require('../app/src/main/assets/engine.js'),R=require('../app/src/main/assets/rules-catalog.js'),L=require('../app/src/main/assets/rules-library.js'),A=require('../app/src/main/assets/adventures.js');
const rows=O.catalog(C,R,L,A);
test('37 referências adicionais com IDs únicos e fonte revisada',()=>{
 assert.equal(O.referenceRows().length,37);
 assert.equal(new Set(rows.map(x=>x.id)).size,rows.length);
 for(const x of O.referenceRows())assert.match(x.source,/livro básico original \(2013\) · p\. /);
});
test('pergunta natural sobre esforço aplicado ao dano usa referência precisa',()=>{
 const answer=O.answer(rows,'Como aplicar esforço ao dano?');
 assert.match(answer,/Esforço aplicado ao dano/);assert.match(answer,/3 pontos/);
});
test('busca local de cenário com acentos e aliases',()=>{
 assert.equal(O.search(rows,'vento de ferro','Cenário')[0].id,'ref:vento-ferro');
 assert.match(O.answer(rows,'O que é o Baluarte?'),/Os reinos do Baluarte/);
});
test('regras de cobertura e repetição distinguem conceitos',()=>{
 assert.match(O.answer(rows,'Qual a regra de cobertura?'),/Cobertura no campo tático/);
 assert.match(O.answer(rows,'Como repetir rolagem?'),/Repetição de rolagem com XP/);
 assert.match(O.answer(rows,'Como tentar novamente?'),/Nova tentativa após falha/);
});
test('consultas desconhecidas não inventam regra',()=>{
 assert.equal(O.answer(rows,'xylophonic-zzzz'), '');
 assert.deepEqual(O.search(rows,'xylophonic-zzzz'),[]);
});
test('ano e dia do cenário constam no catálogo local',()=>{
 assert.match(O.answer(rows,'28 horas'),/312 dias/);
});
