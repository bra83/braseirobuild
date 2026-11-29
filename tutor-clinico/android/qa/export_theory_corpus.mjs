// Export the actual eligible offline corpus, never user data.
import fs from 'node:fs';
import vm from 'node:vm';
import assert from 'node:assert/strict';
const html=fs.readFileSync('app/src/main/assets/index.html','utf8');
const script=html.match(/<script>([\s\S]*?)<\/script>/)[1];
const element={innerHTML:'',value:'',querySelector(){return null},querySelectorAll(){return []}};
const c=vm.createContext({document:{querySelector(){return element},getElementById(){return element},querySelectorAll(){return []},addEventListener(){},body:{appendChild(){}}},window:{scrollTo(){},NativeVault:{}},setTimeout(){},console,Date,Math,JSON,Number,String,Object,Array,Set,Error});
vm.runInContext(script,c);
const rows=vm.runInContext('ecoGroundingChunks().filter(x=>!x.personalId).map(x=>({title:x.title,author:x.author,ref:x.ref,text:x.text,source:x.source}))',c);
assert.equal(rows.length,175);
assert.ok(rows.every(x=>x.title&&x.author&&x.text));
const fixtures=JSON.parse(fs.readFileSync('qa/corpus/theory_retrieval_ptbr.json','utf8'));
for(const x of fixtures.cases)assert.ok(rows.some(r=>r.title===x.title&&r.author===x.author),x.id);
fs.mkdirSync('build/eco-neural-audit',{recursive:true});
fs.writeFileSync('build/eco-neural-audit/theory-corpus.json',JSON.stringify({rows,cases:fixtures.cases,development_only:true},null,2));
