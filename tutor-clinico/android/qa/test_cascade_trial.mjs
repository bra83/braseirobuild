import fs from 'node:fs';
import vm from 'node:vm';
import assert from 'node:assert/strict';
const html=fs.readFileSync('app/src/main/assets/index.html','utf8');
const el={innerHTML:'',value:'',querySelector(){return null},querySelectorAll(){return []}};
const calls=[];
const ctx=vm.createContext({document:{querySelector(){return el},getElementById(){return el},querySelectorAll(){return []},addEventListener(){},body:{appendChild(){}}},window:{scrollTo(){},NativeVault:{analyzeSemantic(raw){calls.push(JSON.parse(raw));return 'OK';},cancelSemantic(){return 'OK';},getEngineInfo(){return '{"llmCascadeTrialAvailable":true,"llmLargeAvailable":true,"llmAdvancedAvailable":true,"llmPerspectiveReleaseEnabled":false}';}}},setTimeout(){},console,Date,Math,JSON,Number,String,Object,Array,Set,Error});
vm.runInContext(html.match(/<script>([\s\S]*?)<\/script>/)[1],ctx);
const run=s=>vm.runInContext(s,ctx);
run("screen='settings';render=()=>{}");
assert.equal(run("ecoPerspectiveNeuralEnabled()"),false);
assert.match(run("ecoCascadeTrialPanel({llmCascadeTrialAvailable:true})"),/Testar Freud/);
run("ecoCascadeTrialStart('stop')");
assert.equal(calls.length,0);
assert.match(run("ecoCascadeTrial.stage"),/Abstenção/);
run("ecoCascadeTrialStart('freud')");
assert.equal(calls.length,1);
assert.equal(calls[0].large,true);
assert.equal(calls[0].fixture,'freud');
assert.match(calls[0].query,/Em cada frase use uma palavra concreta/);
assert.equal(calls[0].sources[0].text,'Fala literal atribuída ao paciente: Quando alguém se aproxima, eu me afasto.');
// Rejected outputs are sent to the same existing strict validator; simulate malformed model output.
for(let i=0;i<7;i++){
 const req=calls[i];assert.ok(req);
 assert.equal(req.large,i<4);
 assert.equal(req.attempt,i<4?i:i-4);
 run("window.nativeSemanticResult("+JSON.stringify(JSON.stringify({id:req.id,model:req.large?'3b':'1.5b',attempt:req.attempt,clinicalValidation:false,syntheticOnly:true,draft:'invalid'}))+")");
}
assert.equal(calls.length,7);
assert.equal(run("ecoCascadeTrial.pending"),false);
assert.equal(run("ecoCascadeTrial.result"),'');
run("ecoCascadeTrialStart('klein');ecoCascadeCancel()");
assert.equal(run("ecoCascadeTrial.pending"),false);
assert.equal(run("ecoCascadeTrial.result"),'');
console.log('PASS fixed fictional cases, real strict output rejection, 4+3 model order, abstenção, cancelamento, release disabled');


// Real session draft dispatch is separate from the production profile.
// Use only synthetic text; the existing gates and callbacks run unmodified.
run("ecoPerspectiveCurrent=()=>true;ecoPerspectiveNext=()=>{};const hsrc=ecoPerspectiveCatalogRows('Freud')[0]; const hquote='Quando alguém se aproxima, eu me afasto.';ecoPerspectiveRun={hybrid:true,hybridStart:Date.now(),generationAttempt:0,authors:['Freud'],index:0,caseId:'synthetic',quote:hquote,sources:[{...hsrc,generationFocus:ecoPerspectiveFocus(hsrc,hquote)}],generationInputs:[{text:'Fala literal atribuída ao paciente: '+hquote},{text:'REFERÊNCIA TEÓRICA\\n'+hsrc.text,focus:ecoPerspectiveFocus(hsrc,hquote)}],results:[],pending:false};ecoHybridDraftSend(ecoPerspectiveRun)");
let req=calls.at(-1);
assert.equal(req.mode,'perspectiveHybrid');assert.equal(req.draftOnly,true);assert.equal(req.large,true);assert.equal(req.attempt,0);
run("window.nativeSemanticResult("+JSON.stringify(JSON.stringify({id:req.id,error:'Memória disponível insuficiente',errorCode:'memory_preflight',draftOnly:true}))+")");
req=calls.at(-1);assert.equal(req.large,false);assert.equal(req.attempt,0);
for(let i=0;i<3;i++){
 req=calls.at(-1);assert.equal(req.attempt,i);
 run("window.nativeSemanticResult("+JSON.stringify(JSON.stringify({id:req.id,model:'Qwen 2.5 1,5B',attempt:req.attempt,clinicalValidation:false,draftOnly:true,sourceCount:2,structured:true,draft:'invalid'}))+")");
}
assert.equal(run("ecoPerspectiveRun.results.length"),1);
assert.equal(run("Boolean(ecoPerspectiveRun.results[0].neuralDraft)"),false);
assert.equal(run("ecoPerspectiveNeuralEnabled()"),false);
console.log('PASS session hybrid dispatch, memory-only fallback, strict rejection and no production promotion');


// Qwen3 is optional, uses a different bridge and never displaces Qwen 2.5.
run("screen='settings'");
assert.match(run("ecoQwen3TrialPanel({llmQwen3Runtime:true,llmQwen3Available:true})"),/Testar Qwen3/);
assert.doesNotMatch(run("ecoQwen3TrialPanel({llmQwen3Runtime:false})"),/Importar Qwen3 GGUF/);
run("ecoQwen3Start()");
req=calls.at(-1);assert.equal(req.mode,'qwen3Trial');assert.equal(req.fixture,'qwen3-painting');
assert.equal(Object.hasOwn(req,'sources'),false);
const q3output='Hipótese: Pode ser útil explorar a criatividade ao pintar.\nJustificativa: Pintar pode ser uma experiência de criatividade.\nExemplo: Como você viveu esse momento ao pintar?';
run("window.nativeSemanticResult("+JSON.stringify(JSON.stringify({id:req.id,model:'Qwen3 1,7B',draft:q3output,clinicalValidation:false,syntheticOnly:true}))+")");
assert.equal(run("ecoCascadeTrial.pending"),false);
assert.equal(run("ecoCascadeTrial.result"),q3output);
run("ecoQwen3Start()");
req=calls.at(-1);
run("window.nativeSemanticResult("+JSON.stringify(JSON.stringify({id:req.id,model:'Qwen3 1,7B',draft:'<think>invalid</think>',clinicalValidation:false,syntheticOnly:true}))+")");
assert.equal(run("ecoCascadeTrial.result"),'');
assert.equal(run("ecoPerspectiveNeuralEnabled()"),false);
console.log('PASS Qwen3 separate fixed fixture, format rejection and original production guard');
