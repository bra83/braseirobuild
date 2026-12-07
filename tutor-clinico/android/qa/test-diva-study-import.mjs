import fs from "node:fs";
import vm from "node:vm";
import assert from "node:assert/strict";
const html=fs.readFileSync(new URL("../app/src/main/assets/index.html",import.meta.url),"utf8");
const start=html.indexOf("/* Do Zero ao Divã: isolated educational import;");
// The educational module ends before the independent cascade laboratory.
const labStart=html.indexOf("// Laboratory of the real local cascade",start);
const scriptEnd=html.indexOf("</script>",start);
const stop=labStart>=0&&labStart<scriptEnd?labStart:scriptEnd;
assert.ok(start>=0&&stop>start);
const original={cases:[{id:"fake-case",nome:"Caso fictício",sessoes:[]}],appointments:[{id:"fake-agenda"}],ecoPersonalLibrary:[{id:"other",title:"Outra referência",body:"Preservar"}]};
let cancellations=0;
const env={URL,ecoLibraryCancel:()=>cancellations++,ecoAiCancel:()=>cancellations++,ecoPerspectiveCancel:()=>cancellations++,state:structuredClone(original),screen:"study",errorLocked:false,window:{confirm:()=>true},notify:()=>{},studyScreen:()=>"",act:()=>{},btn:()=>"",document:{getElementById:()=>null}};
let failSave=false;
env.change=fn=>{const prior=structuredClone(env.state);fn();if(failSave){env.state=prior;return false;}return true;};
vm.createContext(env);vm.runInContext(html.slice(start,stop),env);
const packet={schema:"do-zero-ao-diva.educacional.v1",purpose:"estudo teórico",card:{id:"M01.A",title:"Exemplo fictício",question:"Pergunta",answer:"Resposta",explanation:"Explicação"},references:[{id:"F12",author:"Freud",title:"Texto",year:1912,locator:"p. 12"}],review:{date:"2026-12-03",status:"parcial",limits:"Limitação preservada",passages:[{source:"F12",edition:"edição",locator:"p. 12",url:"https://example.org",claim:"Afirmação"}]}};
const raw=JSON.stringify(packet);
const parse=env.ecoDivaParse;
assert.equal(parse(raw).id,"diva-study-M01.A");
assert.equal(parse(raw).semanticConfirmed,false);
assert.ok(parse(raw).body.includes("Limitação preservada"));
for(const mutate of [p=>p.schema="backup",p=>p.card.id="__proto__",p=>p.cases=[],p=>p.card.note="dado privado",p=>p.references.push(p.references[0]),p=>p.review.passages[0].source="F99",p=>p.review.status="homologado",p=>p.review.passages[0].url="javascript:alert(1)",p=>p.card.title="",p=>p.card.answer="x".repeat(10001),p=>p.review.extra="x",p=>p.review.date="2026-02-30",p=>p.review.passages[0].url="https://user:pass@example.org",p=>p.review.passages[0].url="https://",p=>p.review.passages[0].url="https://example.org/\nunsafe"]){const p=structuredClone(packet);mutate(p);assert.throws(()=>parse(JSON.stringify(p)));}
env.ecoDivaImport(raw);
assert.equal(env.state.ecoPersonalLibrary.length,2);
assert.equal(env.state.ecoPersonalLibrary[1].semanticConfirmed,false);
assert.deepEqual(env.state.cases,original.cases);
assert.deepEqual(env.state.appointments,original.appointments);
assert.deepEqual(env.state.ecoPersonalLibrary[0],original.ecoPersonalLibrary[0]);
env.ecoDivaImport(raw);assert.equal(env.state.ecoPersonalLibrary.length,2);
env.state.ecoPersonalLibrary[1].semanticConfirmed=true;
packet.card.explanation="Revisão";
env.window.confirm=()=>false;env.ecoDivaImport(JSON.stringify(packet));assert.ok(!env.state.ecoPersonalLibrary[1].body.includes("Revisão"));
env.window.confirm=()=>true;failSave=true;env.ecoDivaImport(JSON.stringify(packet));assert.ok(!env.state.ecoPersonalLibrary[1].body.includes("Revisão"));
failSave=false;env.ecoDivaImport(JSON.stringify(packet));assert.ok(env.state.ecoPersonalLibrary[1].body.includes("Revisão"));assert.equal(env.state.ecoPersonalLibrary.length,2);assert.equal(env.state.ecoPersonalLibrary[1].semanticConfirmed,false);assert.ok(cancellations>=3);
const saved=structuredClone(env.state.ecoPersonalLibrary[1]);env.state.ecoPersonalLibrary[1].ref="Referência pessoal distinta";env.ecoDivaImport(JSON.stringify(packet));assert.equal(env.state.ecoPersonalLibrary[1].ref,"Referência pessoal distinta");env.state.ecoPersonalLibrary[1]=saved;
env.errorLocked=true;packet.card.id="M01.C";env.ecoDivaImport(JSON.stringify(packet));assert.equal(env.state.ecoPersonalLibrary.length,2);env.errorLocked=false;
env.screen="case";packet.card.id="M01.B";env.ecoDivaImport(JSON.stringify(packet));assert.equal(env.state.ecoPersonalLibrary.length,2);
assert.deepEqual(env.state.cases,original.cases);assert.deepEqual(env.state.appointments,original.appointments);
console.log("Importação educacional Divã: validação de esquema, separação clínica, duplicatas, confirmação e rollback OK.");

 // Exhaust the existing 60 modules x 4 IDs using synthetic packets, never claiming producer export.
 env.screen="study";env.window.confirm=()=>true;
 const all=Array.from({length:60},(_,i)=>['A','B','C','D'].map(k=>({...structuredClone(packet),card:{...packet.card,id:'M'+String(i+1).padStart(2,'0')+'.'+k,title:'Cartão fictício '+(i+1)+k}}))).flat();
 const baselineCases=JSON.stringify(env.state.cases),baselineAppointments=JSON.stringify(env.state.appointments);
 for(const p of all)env.ecoDivaImport(JSON.stringify(p));
 assert.equal(env.state.ecoPersonalLibrary.filter(r=>r.id.startsWith('diva-study-')).length,240);
 const once=JSON.stringify(env.state.ecoPersonalLibrary);
 for(const p of all)env.ecoDivaImport(JSON.stringify(p));
 assert.equal(JSON.stringify(env.state.ecoPersonalLibrary),once);
 assert.ok(env.state.ecoPersonalLibrary.filter(r=>r.id.startsWith('diva-study-')).every(r=>r.semanticConfirmed===false));
 const p=structuredClone(all[0]);p.card.title='Título revisado sem alterar o corpo';
 env.ecoDivaImport(JSON.stringify(p));assert.ok(env.state.ecoPersonalLibrary.find(r=>r.id==='diva-study-M01.A').title.includes(p.card.title));
 assert.equal(JSON.stringify(env.state.cases),baselineCases);assert.equal(JSON.stringify(env.state.appointments),baselineAppointments);
 console.log('PASS Divã: 240 identificadores sintéticos, reimportação idempotente, revisão só do título e isolamento clínico.');

 // Batch import is one transaction. Invalid, duplicate or canceled batches are no-ops.
 env.state=structuredClone(original);env.screen="study";env.errorLocked=false;env.window.confirm=()=>true;
 const rawBatch=all.map(p=>JSON.stringify(p));
 assert.equal(env.ecoDivaImportMany(rawBatch),true);
 assert.equal(env.state.ecoPersonalLibrary.length,241);
 const savedBatch=JSON.stringify(env.state);
 assert.equal(env.ecoDivaImportMany(rawBatch),true);assert.equal(JSON.stringify(env.state),savedBatch);
 assert.equal(env.ecoDivaImportMany([rawBatch[0],rawBatch[0]]),false);
 assert.equal(env.ecoDivaImportMany([rawBatch[0],'{}']),false);
 assert.equal(JSON.stringify(env.state),savedBatch);
 const changedBatch=all.slice(0,2).map(x=>JSON.stringify({...x,card:{...x.card,title:'Revisto '+x.card.id}}));
 failSave=true;assert.equal(env.ecoDivaImportMany(changedBatch),false);assert.equal(JSON.stringify(env.state),savedBatch);failSave=false;
 env.window.confirm=()=>false;assert.equal(env.ecoDivaImportMany(changedBatch),false);assert.equal(JSON.stringify(env.state),savedBatch);env.window.confirm=()=>true;
 assert.equal(env.window.nativeDivaStudyBatchStart('token',2),true);
 assert.equal(env.window.nativeDivaStudyBatchAppend('token',changedBatch[0]),true);
 assert.equal(JSON.stringify(env.state),savedBatch);
 assert.equal(env.window.nativeDivaStudyBatchFinish('token'),false);
 assert.equal(JSON.stringify(env.state),savedBatch);
 assert.equal(env.window.nativeDivaStudyBatchStart('token2',2),true);
 assert.equal(env.window.nativeDivaStudyBatchAppend('token2',changedBatch[0]),true);
 assert.equal(env.window.nativeDivaStudyBatchAppend('token2',changedBatch[1]),true);
 assert.equal(env.window.nativeDivaStudyBatchFinish('token2'),true);
 assert.ok(env.state.ecoPersonalLibrary.find(x=>x.id==='diva-study-M01.A').title.includes('Revisto'));
 assert.deepEqual(env.state.cases,original.cases);assert.deepEqual(env.state.appointments,original.appointments);
 console.log('PASS Divã lote: 240 arquivos, transação única, validação integral, rollback, duplicatas, cancelamento e ponte sequencial.');

 // New explicitly versioned study-only material contract, not existing exporter evidence.
 const extraKinds=['caso','oficina','laboratorio','exercicio','avaliacao'];
 const extra=extraKinds.map(kind=>({schema:'do-zero-ao-diva.material.v1',purpose:'estudo teórico',material:{id:'ED-01',kind,title:'Exemplo '+kind,sections:[{title:'Contexto',text:'Situação fictícia para estudo.'},{title:'Discussão',text:'Explicação didática.'}]},references:[],review:null}));
 const originalExtra=JSON.stringify(env.state);
 const extraRaw=extra.map(x=>JSON.stringify(x));
 assert.equal(env.ecoDivaImportMany(extraRaw),true);
 for(const k of extraKinds){const r=env.state.ecoPersonalLibrary.find(x=>x.id==='diva-material-'+k+'-ED-01');assert.ok(r&&r.studyOnly===true&&r.semanticConfirmed===false&&r.body.includes('Explicação didática.'));}
 const afterExtra=JSON.stringify(env.state);
 assert.equal(env.ecoDivaImportMany(extraRaw),true);assert.equal(JSON.stringify(env.state),afterExtra);
 for(const mutate of [x=>x.material.kind='prontuario',x=>x.material.id='../x',x=>x.material.sections=[],x=>x.material.sections[0].patientId='x',x=>x.progress={},x=>x.material.notes='x',x=>x.material.kind='__proto__',x=>x.schema='do-zero-ao-diva.material.v2']){
  const bad=structuredClone(extra[0]);mutate(bad);assert.equal(env.ecoDivaImportMany([extraRaw[1],JSON.stringify(bad)]),false);assert.equal(JSON.stringify(env.state),afterExtra);
 }
 const mixed=structuredClone(extra[0]);mixed.material.id='ED-02';const fresh=structuredClone(all[0]);fresh.card.title='Revisão mista';
 assert.equal(env.ecoDivaImportMany([JSON.stringify(mixed),JSON.stringify(fresh)]),true);
 assert.deepEqual(env.state.cases,original.cases);assert.deepEqual(env.state.appointments,original.appointments);
 console.log('PASS Divã material v1: cinco tipos, lote misto, rejeição de dados estruturados pessoais e isolamento.');
