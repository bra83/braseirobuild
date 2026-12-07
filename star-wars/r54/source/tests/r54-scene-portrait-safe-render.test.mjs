import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
const src=fs.readFileSync(new URL('../app/src/main/assets/vtt/r46/final-runtime.js',import.meta.url),'utf8');
test('Sugestão de teste não interpola nome de perícia nem razão do Mestre em HTML',()=>{
  const block=src.slice(src.indexOf("if(c){",src.indexOf("const c=view.suggestedCheck")),src.indexOf("}else if(checkBox)",src.indexOf("const c=view.suggestedCheck")));
  assert.ok(block.length>100);
  assert.match(block,/querySelector\('strong'\)\.textContent=skillLabel\(c\.skillKey\)/);
  assert.match(block,/querySelector\('small'\)\.textContent=.*c\.reason/);
  assert.doesNotMatch(block,/innerHTML=[^\n]*\$\{/);
  assert.match(block,/resolveSuggestedCheckWithDice\(root,c,btn,out\)/);
});
test('Retrato de personagem importado usa propriedades DOM e legenda como texto',()=>{
  const block=src.slice(src.indexOf('function r54CharacterPortrait(){'),src.indexOf('function r54FixSceneIcon(){'));
  assert.ok(block.length>100);
  assert.match(block,/portraitImage\.src=src;portraitImage\.alt=/);
  assert.match(block,/caption\.textContent=String\(c\.name/);
  assert.match(block,/created\.append\(portraitImage,caption\)/);
  assert.doesNotMatch(block,/innerHTML/);
});
