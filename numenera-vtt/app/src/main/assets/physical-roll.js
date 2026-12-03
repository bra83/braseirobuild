'use strict';
const diceTable = document.querySelector('#dice-table');
let activeRoll = null;
function finishRoll(error, rolls) {
  const pending = activeRoll;
  if (!pending) return;
  activeRoll = null;
  BraseiroDice.stop();
  diceTable.close();
  if (error) pending.reject(new Error(error));
  else pending.resolve(rolls);
}
const AndroidDice = {
  onRoll(json) {
    const pending = activeRoll;
    if (!pending) return;
    const {rolls} = JSON.parse(json);
    if (rolls.length !== pending.count || rolls.some(n => !Number.isInteger(n) || n < 1 || n > pending.sides))
      return finishRoll('Resultado físico inválido.');
    setTimeout(() => { if (activeRoll === pending) finishRoll(null, rolls); }, 850);
  },
  onCancel() {finishRoll('Rolagem cancelada.');},
  onError(message) {finishRoll(message);}
};
diceTable.addEventListener('cancel', event => {
  event.preventDefault();
  if (!document.querySelector('#dice-close').disabled) AndroidDice.onCancel();
});
function physicalRoll(sides, count = 1) {
  if (activeRoll) throw Error('Já existe uma rolagem em andamento.');
  if (![4,6,8,10,12,20,100].includes(sides)) throw Error('Dado sem geometria disponível: d'+sides);
  return new Promise((resolve,reject) => {
    diceTable.showModal();
    activeRoll = {sides,count,resolve,reject};
    BraseiroDice.start({mode:'Normal',sides,count,theme:diceAppearance()});
  });
}
async function physicalDie(sides) { return (await physicalRoll(sides))[0]; }
async function initiativeRolls(heroes) {
  const values = await physicalRoll(20, heroes.length);
  return Object.fromEntries(heroes.map((hero,i) => [hero.id,values[i]]));
}
