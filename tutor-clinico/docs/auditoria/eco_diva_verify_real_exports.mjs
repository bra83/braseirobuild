// Read actual exported educational JSON files, without modifying a vault.
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import assert from 'node:assert/strict';
import {createHash} from 'node:crypto';
import {fileURLToPath} from 'node:url';
const html=fs.readFileSync(new URL('../../android/app/src/main/assets/index.html',import.meta.url),'utf8');
const start=html.indexOf('/* Do Zero ao Divã: isolated educational import;');
const stop=html.indexOf('</script>',start);
assert.ok(start>=0&&stop>start);
const initial={cases:[{id:'fictitious',nome:'Caso de teste',sessoes:[]}],appointments:[{id:'test'}],ecoPersonalLibrary:[{id:'prior',ref:'Original',body:'Preservar'}]};
let errors=[],failSave=false;
const env={URL,state:structuredClone(initial),screen:'study',errorLocked:false,window:{confirm:()=>true},notify:(m,k)=>{if(k==='red')errors.push(m)},studyScreen:()=>'',act:()=>{},btn:()=>'',document:{getElementById:()=>null},ecoLibraryCancel(){},ecoAiCancel(){},ecoPerspectiveCancel(){}};
env.change=fn=>{const before=structuredClone(env.state);fn();if(failSave){env.state=before;return false}return true};
vm.createContext(env);vm.runInContext(html.slice(start,stop),env);
const expected=new Set(Array.from({length:60},(_,i)=>['A','B','C','D'].map(k=>'M'+String(i+1).padStart(2,'0')+'.'+k)).flat());
const hash=x=>createHash('sha256').update(x).digest('hex');
const self=process.argv.includes('--self-test');
let inputs;
if(self){
 inputs=[...expected].map(id=>({name:id+'.json',bytes:Buffer.from(JSON.stringify({schema:'do-zero-ao-diva.educacional.v1',purpose:'estudo teórico fictício',card:{id,title:'Teste '+id,question:'Pergunta',answer:'Resposta',explanation:'Explicação'},references:[],review:null}))}));
}else{
 const dir=process.argv[2];if(!dir)throw Error('Uso: node eco_diva_verify_real_exports.mjs DIRETORIO_EXPORTACOES [RELATORIO.json]');
 const root=path.resolve(dir);assert.ok(fs.statSync(root).isDirectory());
 inputs=fs.readdirSync(root,{withFileTypes:true}).filter(f=>f.isFile()&&f.name.toLowerCase().endsWith('.json')).sort((a,b)=>a.name.localeCompare(b.name)).map(f=>{
 const p=path.join(root,f.name);assert.ok(fs.statSync(p).size<=1000004,'Arquivo excede limite: '+f.name);return {name:f.name,bytes:fs.readFileSync(p)};});
}
const found=new Set(),rows=[];
for(const f of inputs){
 try{
  const raw=new TextDecoder('utf-8',{fatal:true}).decode(f.bytes);
  const parsed=env.ecoDivaParse(raw);const id=parsed.id.slice('diva-study-'.length);
  assert.ok(expected.has(id),'ID inesperado');assert.ok(!found.has(id),'Exportação duplicada');
  env.ecoDivaImport(raw);
  const saved=env.state.ecoPersonalLibrary.find(r=>r.id===parsed.id);
  assert.ok(saved&&saved.body===parsed.body&&saved.ref===parsed.ref&&saved.title===parsed.title);
  assert.equal(saved.semanticConfirmed,false);
  const once=JSON.stringify(env.state);env.ecoDivaImport(raw);assert.equal(JSON.stringify(env.state),once);
  found.add(id);rows.push({id,sha256:hash(f.bytes),accepted:true});
 }catch(e){rows.push({file:f.name,sha256:hash(f.bytes),accepted:false,error:String(e.message)});}
}
assert.deepEqual(env.state.cases,initial.cases);assert.deepEqual(env.state.appointments,initial.appointments);assert.deepEqual(env.state.ecoPersonalLibrary[0],initial.ecoPersonalLibrary[0]);
const missing=[...expected].filter(x=>!found.has(x));
const report={scope:self?'synthetic self-test':'supplied JSON exports; provenance must be established separately',synthetic:self,source_exporter_verified:false,physical_android_verified:false,expected:expected.size,accepted:found.size,missing,rejected:rows.filter(r=>!r.accepted).length,rows};
const out=process.argv[3];if(out)fs.writeFileSync(out,JSON.stringify(report,null,2)+'\n');
console.log(JSON.stringify({scope:report.scope,expected:report.expected,accepted:report.accepted,missing:missing.length,rejected:report.rejected}));
if(missing.length||report.rejected)process.exitCode=1;
