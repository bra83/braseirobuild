import fs from 'node:fs';
import vm from 'node:vm';
import assert from 'node:assert/strict';
import {spawnSync} from 'node:child_process';
const [mode,contrastPath,personalPath,exe,model,shardArg='0']=process.argv.slice(2);
const html=fs.readFileSync('app/src/main/assets/index.html','utf8');
const script=html.match(/<script>([\s\S]*?)<\/script>/)[1];
const element={innerHTML:'',value:'',querySelector(){return null},querySelectorAll(){return []}};
const c=vm.createContext({document:{querySelector(){return element},getElementById(){return element},querySelectorAll(){return []},addEventListener(){},body:{appendChild(){}}},window:{scrollTo(){},NativeVault:{}},setTimeout(){},console,Date,Math,JSON,Number,String,Object,Array,Set,Error,URL});
vm.runInContext(script,c);
const {catalog,compose,focus,attempt,stop,gate,retry}=vm.runInContext('({catalog:ecoPerspectiveCatalogRows,compose:ecoPerspectiveCompose,focus:ecoPerspectiveFocus,attempt:ecoPerspectiveAttemptQuestion,stop:ecoReflectiveStopReason,gate:ecoPersonalQuestionPairGate,retry:ecoPersonalRetryQuery})',c);
const contrast=JSON.parse(fs.readFileSync(contrastPath,'utf8')).rows;
const personal=JSON.parse(fs.readFileSync(personalPath,'utf8')).rows;
assert.equal(contrast.length,44);assert.equal(personal.length,10);
const sourceFor=x=>{const s=catalog(x.author).find(s=>s.title===x.concept&&s.ref===x.reference);assert.ok(s,x.id);return {...s,generationFocus:focus(s,x.speech)};};
const verdict=(raw,x)=>compose(raw,[sourceFor(x)],x.speech);
const out=[];
const report=row=>{out.push(row);console.log('ECO_REVIEW_RESULT '+JSON.stringify(row));fs.mkdirSync('build/eco-review-fix',{recursive:true});fs.writeFileSync('build/eco-review-fix/'+mode+'-'+shardArg+'.json',JSON.stringify({synthetic_only:true,clinical_validation:false,mode,rows:out},null,2));};
if(mode==='replay'){
 for(const x of contrast){
  const raw=x.attempts?.filter(y=>y.accepted).at(-1)?.raw;
  const result=raw?verdict(raw,x):{error:'Sem resposta originalmente aceita'};
  report({id:x.id,author:x.author,previousAccepted:x.accepted,accepted:!!result.draft,error:result.error||null});
 }
 for(const x of personal)report({id:x.id,previousAccepted:x.accepted,accepted:gate(x.raw,x.sources).length===2});
 for(const id of ['B01-01-1','B01-02-1','B01-03-2','B01-05-2','B01-06-1','B01-09-2','B01-12-2','B01-13-2','B01-15-1','B01-22-2','two-dreams','vinculos'])assert.equal(out.find(x=>x.id===id).accepted,false,id);
 process.exit(0);
}
const native=fs.readFileSync('app/src/main/java/br/com/tutorclinico/LocalLlmEngine.java','utf8');
const system=native.match(/Responda em português brasileiro com exatamente três linhas:.*?Use somente os dados da tarefa atual\./)?.[0];
assert.ok(system&&!system.includes('Fico calado'));
const task=JSON.parse(native.match(/static final String PERSONAL_TASK=(".*");/)[1]);
const safe=s=>String(s).replace(/<\|/g,'‹|').replace(/\|>/g,'|›').replace(/\0/g,'');
function generate(prompt,syntax){
 const r=spawnSync(exe,syntax?[model,syntax]:[model],{input:prompt,encoding:'utf8',timeout:240000,maxBuffer:2*1024*1024});
 return {raw:(r.stdout||'').trim(),runtime_ok:r.status===0&&!r.error&&!!r.stdout?.trim()};
}
if(mode==='authors'){
 const shard=Number(shardArg);
 for(const [i,x] of contrast.entries()){
  if(i%3!==shard)continue;
  const abstain=stop(x.speech);
  if(abstain){report({id:x.id,author:x.author,expected_abstention:true,accepted:false,reason:abstain,generated:false});continue;}
  const s=sourceFor(x),attempts=[];let result={};
  for(let a=0;a<4;a++){
   const user='Tarefa: relacionar as palavras da fala ao foco teórico, sem acrescentar fatos. Instrução: '+safe(attempt(a,x.author,result.error||'',x.speech,s.generationFocus))+'\n[S1] '+safe('Fala literal atribuída ao paciente: '+x.speech)+'\n[S2] '+safe(s.generationFocus)+'\n';
   const p='<|im_start|>system\n'+system+'\n<|im_end|>\n<|im_start|>user\n'+user+'<|im_end|>\n<|im_start|>assistant\n';
   const r=generate(p,'structured');result=r.runtime_ok?compose(r.raw,[s],x.speech):{error:'Runtime'};
   attempts.push({...r,accepted:!!result.draft,error:result.error||null});
   if(result.draft||!r.runtime_ok)break;
  }
  report({id:x.id,author:x.author,quote:x.speech,concept:x.concept,accepted:!!result.draft,displayed:result.draft||null,attempts});
 }
}else if(mode==='personal'||mode==='dream-pair'){
 for(const x of personal){
  if(mode==='dream-pair'&&x.id!=='two-dreams')continue;
  const marker='if("'+x.profile+'".equals(req.optString("profile"))){';
  const section=native.slice(native.indexOf(marker));
  const match=section.match(/return "([^"\n]*(?:\\.[^"\n]*)*)"\+user\+/);assert.ok(match,x.profile);
  const prefix=JSON.parse('"'+match[1]+'"');
  const plan=x.profile==='selfDream'?vm.runInContext('ecoDreamReportPlan',c)(x.sources):[{index:0,sources:x.sources,query:x.query}];
  assert.equal(plan.length,x.sources.length);
  const groups=[];
  for(const scope of plan){
   const attempts=[];let questions=[];
   for(let a=0;a<3;a++){
    const q=a?retry(scope.query,scope.sources):scope.query;
    const user=task+safe(q)+'\n'+scope.sources.map((s,i)=>'[S'+(i+1)+'] '+safe(s)+'\n').join('');
    const r=generate(prefix+user+'<|im_end|>\n<|im_start|>assistant\n',a===2?'personal':'');
    questions=r.runtime_ok?gate(r.raw,scope.sources):[];
    attempts.push({...r,questions});if(questions.length===2||!r.runtime_ok)break;
   }
   groups.push({index:scope.index,source:scope.sources[0],accepted:questions.length===2,questions,attempts});
  }
  report({id:x.id,sources:x.sources,accepted:groups.every(g=>g.accepted),groups,comparison_mode:'editorial'});
 }
}else throw Error('unknown mode');
