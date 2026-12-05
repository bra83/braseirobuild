import fs from 'node:fs';
import path from 'node:path';
import assert from 'node:assert/strict';
import {createRequire} from 'node:module';
const require=createRequire(path.join(process.env.ECO_UI_DEPS,'package.json'));
const {chromium}=require('playwright-core');
const html=fs.readFileSync(new URL('../app/src/main/assets/index.html',import.meta.url),'utf8').replaceAll('{{ECO_APP_ICON}}','');
const browser=await chromium.launch({executablePath:process.env.ECO_CHROME,headless:true,args:['--no-sandbox']});
try{
 const page=await browser.newPage({viewport:{width:393,height:852},isMobile:true});
 const errors=[];page.on('pageerror',e=>errors.push(e.message));
 await page.setContent(html);
 await page.evaluate(()=>{
   window.fixtureRaw=JSON.stringify({version:1,cases:[{id:'fake',nome:'Fictício',sessoes:[]}],appointments:[]});
   window.installCalls=0;
   window.NativeVault={loadState:()=>window.fixtureRaw,saveState:x=>{window.fixtureRaw=x;return 'OK'},getEngineInfo:()=>JSON.stringify({parakeetAvailable:true,nemotronAvailable:false}),importOptionalAsr:()=>{window.installCalls++}};
   window.appUnlock();
 });
 await page.locator('#bottom [data-id="settings"]').click();
 const panel=page.locator('section').filter({has:page.getByRole('heading',{name:'Novos motores offline de transcrição',exact:true})}).first();
 assert.match(await panel.textContent(),/Parakeet V3 INT8: instalado/);
 assert.match(await panel.textContent(),/Nemotron 3.5 INT8: pacote separado necessário/);
 await page.locator('[data-act="ecoOptionalAsrInstall"]').click();
 assert.equal(await page.evaluate(()=>window.installCalls),1);
 assert.ok(await page.locator('option[value="parakeet"]').count());
 assert.ok(await page.locator('option[value="nemotron"]').count());
 assert.ok(await page.locator('option[value="turbo"]').count());
 assert.ok(await page.locator('option[value="nemotron-ptbr"]').count());
 assert.match(await panel.textContent(),/Nemotron PT-BR INT8: pacote separado necessário/);
 assert.match(await panel.textContent(),/Whisper Large V3 Turbo INT8: pacote separado necessário/);
 assert.ok(await page.evaluate(()=>{ecoStatus='PARAKEET V3 · LENDO ÁUDIO';return ecoIsCapturing()&&ecoIsTranscribing()}));
 assert.ok(await page.evaluate(()=>{ecoStatus='NEMOTRON 3.5 · LENDO ÁUDIO';return ecoIsCapturing()&&ecoIsTranscribing()}));
 assert.deepEqual(errors,[]);
 console.log('PASS ASR optional settings, install action, model choices and active statuses in Chromium (native bridge simulated).');
}finally{await browser.close();}
