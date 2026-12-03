const test=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path');
const dir=path.resolve(__dirname,'../app/src/main/assets');
const core=require(path.join(dir,'dice3d/dice3d_core.js'));
test('D&D original physics settles d20, d6 and paired d100',()=>{for(const sides of [6,20,100])for(const seed of [1,17,29,871,9274]){const r=core.simulate({sides,count:1,mode:'Normal'},seed);assert.ok(r);assert.equal(r.rolls.length,1);assert.ok(r.rolls[0]>=1&&r.rolls[0]<=sides);assert.equal(r.physicalFaces.length,sides===100?2:1)}});
test('renderer and physics embedded in the Android-safe bridge are original',()=>{const bridge=fs.readFileSync(path.join(dir,'physical-dice.js'),'utf8');for(const f of ['dice3d_core.js','dice3d_app.js'])assert.ok(bridge.includes(JSON.stringify(fs.readFileSync(path.join(dir,'dice3d',f),'utf8')).slice(1,-1)),f)});
