import { SKILLS } from './character.mjs';
const FACES = Object.freeze({
  ability: [{}, {success:1}, {success:1}, {success:2}, {advantage:1}, {advantage:1}, {success:1,advantage:1}, {advantage:2}],
  proficiency: [{}, {success:1}, {success:1}, {success:2}, {success:2}, {advantage:1}, {success:1,advantage:1}, {success:1,advantage:1}, {success:1,advantage:1}, {advantage:2}, {advantage:2}, {triumph:1}],
  difficulty: [{}, {failure:1}, {failure:2}, {threat:1}, {threat:1}, {threat:1}, {threat:2}, {failure:1,threat:1}],
  challenge: [{}, {failure:1}, {failure:1}, {failure:2}, {failure:2}, {threat:1}, {threat:1}, {failure:1,threat:1}, {failure:1,threat:1}, {threat:2}, {threat:2}, {despair:1}],
  boost: [{}, {}, {success:1}, {success:1,advantage:1}, {advantage:2}, {advantage:1}],
  setback: [{}, {}, {failure:1}, {failure:1}, {threat:1}, {threat:1}]
});
function asRank(value,label){const n=Number(value); if(!Number.isInteger(n)||n<0||n>7) throw new Error(`${label} deve estar entre 0 e 7.`); return n;}
export function buildPositivePool(characteristic,skill){characteristic=asRank(characteristic,'Característica'); skill=asRank(skill,'Habilidade'); const total=Math.max(characteristic,skill), upgrades=Math.min(characteristic,skill); return {ability:total-upgrades,proficiency:upgrades};}
export function resolveSymbols(raw={}){const triumph=raw.triumph??0,despair=raw.despair??0; const successTotal=(raw.success??0)+triumph,failureTotal=(raw.failure??0)+despair; const netSuccess=successTotal-failureTotal,netAdvantage=(raw.advantage??0)-(raw.threat??0); return {success:netSuccess>0,netSuccess,netAdvantage,triumph,despair,raw:{success:raw.success??0,failure:raw.failure??0,advantage:raw.advantage??0,threat:raw.threat??0,triumph,despair}};}
export function rollPool(pool, rng = Math.random) {
    const types = ['ability','proficiency','difficulty','challenge','boost','setback'];
    const normalized = {}, expected = [];
    for (const type of types) {
        const count = Number(pool[type] ?? 0);
        if (!Number.isInteger(count) || count < 0 || count > 12) throw new Error(`Quantidade inválida de dados: ${type}`);
        normalized[type] = count;
        for (let i=0;i<count;i++) expected.push(type);
    }
    const raw = {success:0,failure:0,advantage:0,threat:0,triumph:0,despair:0}, faces=[];
    let physical=null;
    // Injected RNG remains available for deterministic tests and explicitly
    // controlled rule paths. Ordinary Android rolls use the native physical core.
    const native = globalThis.BraseiroDice;
    if (rng === Math.random && native && expected.length) {
        if (typeof native.simulate !== 'function') throw new Error('Motor de dados nativo desatualizado.');
        const receipt = JSON.parse(native.simulate(JSON.stringify(normalized)));
        if (!receipt?.ok) throw new Error(receipt?.message || 'Simulação física recusada.');
        if (!/^-?[0-9]{1,20}$/.test(String(receipt.seed)) || !Array.isArray(receipt.faces) || receipt.faces.length !== expected.length ||
            receipt.faces.some((f,i)=>f.type!==expected[i]||!Number.isInteger(f.index)||f.index<0||f.index>=FACES[f.type].length)) throw new Error('Recibo físico inválido.');
        physical = {engine:'braseiro-native-120hz',seed:String(receipt.seed),steps:Number(receipt.physicsSteps)||0};
        for (const f of receipt.faces) faces.push({type:f.type,index:f.index,face:FACES[f.type][f.index]});
    } else {
        for (const type of expected) {
            const die=FACES[type], index=Math.min(die.length-1,Math.floor(rng()*die.length));
            if(!Number.isInteger(index)||index<0)throw new Error('Fonte aleatória inválida.');
            faces.push({type,index,face:die[index]});
        }
    }
    for(const f of faces) for(const [symbol,value] of Object.entries(f.face)) raw[symbol]+=value;
    return {...resolveSymbols(raw),faces,pool:{...pool},...(physical?{physical}: {})};
}

export function buildAssistedCheckPool({primaryActor,assistantActor,skillKey=null,characteristicKey=null,skilled=null,baseBoost=0}={}){
  if(!primaryActor||typeof primaryActor!=='object')throw new Error('Personagem principal inválido.');
  if(!assistantActor||typeof assistantActor!=='object')throw new Error('Assistente inválido.');
  const charKey=characteristicKey||(skillKey?SKILLS[skillKey]:null);
  if(!charKey)throw new Error('Característica da perícia não especificada.');
  const primaryChar=asRank(primaryActor.characteristics?.[charKey]??0,'Característica principal');
  const primarySkill=asRank(primaryActor.skills?.[skillKey]??0,'Perícia principal');
  const assistantChar=asRank(assistantActor.characteristics?.[charKey]??0,'Característica do assistente');
  const assistantSkill=asRank(assistantActor.skills?.[skillKey]??0,'Perícia do assistente');
  const canBeSkilled=assistantChar>primaryChar||assistantSkill>primarySkill;
  const isSkilled=skilled===null?canBeSkilled:Boolean(skilled);
  let boost=Math.max(0,Number(baseBoost)||0);
  const characteristicUsed=isSkilled?Math.max(primaryChar,assistantChar):primaryChar;
  const skillUsed=isSkilled?Math.max(primarySkill,assistantSkill):primarySkill;
  if(!isSkilled)boost+=1;
  return {...buildPositivePool(characteristicUsed,skillUsed),boost,isSkilled,assistanceType:isSkilled?'skilled':'unskilled',characteristicUsed,skillUsed,primary:{characteristic:primaryChar,skill:primarySkill},assistant:{characteristic:assistantChar,skill:assistantSkill}};
}

export function buildOpposedNegativePool(opponentCharacteristic,opponentSkill){
  const characteristic=asRank(opponentCharacteristic,'Característica da oposição');
  const skill=asRank(opponentSkill,'Perícia da oposição');
  const total=Math.max(characteristic,skill),upgrades=Math.min(characteristic,skill);
  return {difficulty:total-upgrades,challenge:upgrades,opposition:{characteristic,skill,total,upgrades}};
}

export function compareCompetitiveResults(results=[]){
  const rows=Array.isArray(results)?results.filter(Boolean):[];
  const successful=rows.filter(r=>r.check?.success===true);
  if(!successful.length)return {winnerId:null,draw:true,reason:'NO_SUCCESS',ranking:rows.map(r=>({id:r.id,label:r.label,check:r.check}))};
  const score=r=>[Number(r.check?.netSuccess||0),Number(r.check?.triumph||0),Number(r.check?.netAdvantage||0)];
  const sorted=[...successful].sort((a,b)=>{const A=score(a),B=score(b);for(let i=0;i<A.length;i++){if(A[i]!==B[i])return B[i]-A[i]}return 0});
  const top=score(sorted[0]);const tied=sorted.filter(r=>{const s=score(r);return s.every((v,i)=>v===top[i])});
  return {winnerId:tied.length===1?sorted[0].id:null,draw:tied.length!==1,reason:tied.length===1?'WINNER':'TIED_AFTER_TIEBREAKERS',ranking:sorted.map(r=>({id:r.id,label:r.label,check:r.check}))};
}

export const diceFacesForTests=FACES;
