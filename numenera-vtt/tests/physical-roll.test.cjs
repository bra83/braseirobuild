const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const assets = path.resolve(__dirname, '../app/src/main/assets');
test('mesa confirma a face visível e cancela sem consumir a ação',async () => {
  const elements = new Map(), saved = new Map();
  const noop = () => {};
  const drawing = new Proxy({}, {get: (_,k) => k==='createRadialGradient' ? () => ({addColorStop:noop}) : noop});
  function element(id) {
    if (!elements.has(id)) elements.set(id,{value:'',classList:{remove:noop,add:noop},style:{},addEventListener:noop,getContext:()=>drawing,showModal(){this.open=true},close(){this.open=false}});
    return elements.get(id);
  }
  let nextFrame,clock=0;
  const env={document:{querySelector:s=>element(s.slice(1)),getElementById:element,addEventListener:noop},localStorage:{getItem:k=>saved.get(k)??null,setItem:(k,v)=>saved.set(k,v),removeItem:k=>saved.delete(k)},crypto:require('node:crypto').webcrypto,performance:{now:()=>clock},requestAnimationFrame:cb=>(nextFrame=cb,1),cancelAnimationFrame:noop,setTimeout:cb=>queueMicrotask(cb),clearTimeout:noop,innerWidth:415,innerHeight:915,devicePixelRatio:1,addEventListener:noop,console,structuredClone};
  env.self=env.window=env;
  const ctx=vm.createContext(env),run=code=>vm.runInContext(code,ctx);
  for(const [,f] of fs.readFileSync(path.join(assets,'index.html'),'utf8').matchAll(/<script src="([^"]+)"/g))run(fs.readFileSync(path.join(assets,f),'utf8'));
  await run("handle('start')");
  await run("handle('inspect')");
  const before=run('JSON.stringify(s)');
  const cancel=run("handle('roll')");
  assert.ok(element('dice-table').open);
  run('braseiroBack()');await assert.rejects(cancel,/cancelada/);
  assert.equal(run('JSON.stringify(s)'),before);
  for (const act of ['roll','dice-d6','dice-d100']) {
    const pending=run('handle('+JSON.stringify(act)+')');
    assert.ok(element('dice-table').open);
    for(let i=0;i<1200&&!element('dice-close').disabled;i++){clock+=1000/60;nextFrame(clock);}
    assert.ok(element('dice-close').disabled);
    const value=Number(element('dice-result').textContent);
    await pending;
    assert.ok(!element('dice-table').open);
    if(act==='roll')assert.equal(run('s.events.at(-1).die'),value);
    else assert.ok(run('s.events.at(-1).text').endsWith(' '+value+'.'));
  }
});
