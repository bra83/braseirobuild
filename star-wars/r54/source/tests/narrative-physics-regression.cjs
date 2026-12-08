/* Regression for Star Wars dice visualization; no Android/remote API needed. */
'use strict';
const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path');
const root=path.resolve(__dirname,'..','app','src','main','assets','vtt');
const source=fs.readFileSync(path.join(root,'r54-narrative-physics.js'),'utf8');
const rules=fs.readFileSync(path.join(root,'js/rules/narrativeDice.mjs'),'utf8');
const table=new Function('return '+rules.match(/const FACES = Object\.freeze\((\{[\s\S]*?\})\);/)[1])();
const viewTable=new Function('return '+source.match(/const FACES=(\{[\s\S]*?\});/)[1])();
assert.deepEqual(viewTable,table,'All physical face mappings must equal deterministic rules');
let host=null,draws=0,glyphs=0,callbacks=[],id=0;
const ctx=new Proxy({fill(){draws++},arc(){glyphs++}},{get:(t,k)=>t[k]||(()=>{}),set:(t,k,v)=>(t[k]=v,true)});
const stage={clientWidth:390,clientHeight:540},canvas={width:0,height:0,getContext:()=>ctx};
const els={'.stage':stage,canvas,'.heading':{},'.status':{},strong:{},'.result span':{}};
const doc={getElementById:()=>host?.isConnected?host:null,createElement:()=>({isConnected:false,attachShadow(){return {querySelector:k=>els[k]}},remove(){this.isConnected=false}}),documentElement:{appendChild(x){host=x;x.isConnected=true}}};
const w={devicePixelRatio:2};const raf=fn=>{callbacks.push(fn);return ++id};
new Function('window','self','document','requestAnimationFrame','cancelAnimationFrame',source)(w,w,doc,raf,()=>{});
(async()=>{
 let pass=0;
 for(const [type,entries] of Object.entries(table))for(let i=0;i<entries.length;i++){
  const receipt={terms:[{count:1,sides:entries.length,sign:1}],targetRolls:[i+1],mode:'Normal'};
  const actual=w.Dice3DCore.simulate(receipt,1234+i,2000);
  assert.ok(actual,type+' '+i+' settles');assert.deepEqual(actual.rolls,[i+1]);pass++;
 }
 assert.equal(pass,52);
 const faces=[{type:'ability',index:6},{type:'difficulty',index:7},{type:'proficiency',index:11},{type:'challenge',index:11},{type:'boost',index:4},{type:'setback',index:5}].map(x=>({...x,face:table[x.type][x.index]}));
 const pending=w.BraseiroNarrativePhysics.roll({faces,netSuccess:1,netAdvantage:-2,triumph:1,despair:1},{title:'Teste'});
 let frames=0;while(callbacks.length&&frames<400){let fn=callbacks.shift();fn(frames++*16.667);}
 assert.equal(callbacks.length,0);assert.ok(draws>0&&glyphs>0);assert.match(els['.result span'].textContent,/2 ameaça\(s\)/);
 const handle=await pending;handle.close();assert.equal(host.isConnected,false);
 await assert.rejects(w.BraseiroNarrativePhysics.roll({faces:[{type:'ability',index:0,face:{success:2}}]}));
 assert.equal(host.isConnected,false);
 const shell=fs.readFileSync(path.join(root,'r46-shell.html'),'utf8');
 assert.ok(shell.indexOf('r54-narrative-physics.js')>=0&&shell.indexOf('r54-narrative-physics.js')<shell.indexOf('r54-device-p6.js'));
 const importer=fs.readFileSync(path.join(root,'braseiro-adventure-import-v1.js'),'utf8');
 assert.ok(!importer.includes('position:fixed')&&importer.includes('target.appendChild(panelElement)'));
 console.log('PASS 52 canonical narrative faces, six-type Canvas rendering, tampered receipt, overlay closure, runtime wiring and inline importer');
})().catch(e=>{console.error(e);process.exitCode=1;});
