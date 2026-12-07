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
