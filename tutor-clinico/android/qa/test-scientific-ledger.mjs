import fs from 'node:fs';
import vm from 'node:vm';
import assert from 'node:assert/strict';
const html=fs.readFileSync('app/src/main/assets/index.html','utf8');
const script=html.match(/<script>([\s\S]*?)<\/script>/)[1];
const element={innerHTML:'',value:'',querySelector(){return null},querySelectorAll(){return []}};
const c=vm.createContext({document:{querySelector(){return element},getElementById(){return element},querySelectorAll(){return []},addEventListener(){},body:{appendChild(){}}},window:{scrollTo(){},NativeVault:{}},setTimeout(){},console,Date,Math,JSON,Number,String,Object,Array,Set,Error,URL});
vm.runInContext(script,c);
const {L,lookup,markup,panel,catalog,grounding,note}=vm.runInContext('({L:ecoScientificEvidenceLedger,lookup:ecoScientificEvidenceFor,markup:ecoScientificEvidenceMarkup,panel:ecoScientificEvidencePanel,catalog:ecoPerspectiveCatalogRows,grounding:ecoGroundingChunks,note:ecoTheoryReviewNote})',c);
const original=JSON.parse(fs.readFileSync('../docs/auditoria/ECO_REVISAO_ACERVO_CURTO_175_20261203.json','utf8'));
assert.equal(L.glossary.length,61);assert.equal(L.perspectives.length,44);assert.equal(L.chapters.length,14);
assert.equal(L.chapters.reduce((n,x)=>n+x.roles.length,0),70);
for(const group of ['glossary','perspectives']){
 for(const row of original[group]){
  const match=L[group].find(x=>x.author===row.author&&x.title===row.title&&x.ref===row.reference);
  assert.ok(match,row.title);
  assert.equal(JSON.stringify(match.evidence),JSON.stringify(row.evidence),row.title);
 }
}
for(const source of catalog()){
 assert.ok(lookup(source),source.title);
 assert.equal(lookup({...source,author:'Autor inválido'}),null);
 assert.equal(lookup({...source,ref:'Outra edição'}),null);
 assert.equal(lookup({...source,personalId:'test'}),null);
 assert.equal(lookup({...source,privateLibrary:true}),null);
 assert.equal(lookup({...source,studyOnly:true}),null);
}
assert.equal(catalog().length,44);
assert.ok(markup(catalog('Kernberg').find(x=>x.title==='Integração da identidade')).includes('pp. 70–71'));
assert.ok(markup(catalog('Bromberg').find(x=>x.title==='Estados do self')).includes('obra complementar'));
assert.equal(markup({...catalog('Kernberg')[0],personalId:'test'}),'');
assert.ok(!note(catalog('Kernberg')[0]).includes('pp. 70–71'),'New UI ledger must not alter model context');
assert.ok(panel().includes('não ampliam automaticamente o corpus neural'));
console.log('PASS: 105 registros e 70 blocos sincronizados; correspondência exata, exclusão de fontes pessoais e proveniência exibida sem ampliar RAG.');
