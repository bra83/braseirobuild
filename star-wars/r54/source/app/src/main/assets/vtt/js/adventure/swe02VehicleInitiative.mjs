// SWE02 printed p.12: Thwheek and each PC roll Cool for the vehicle encounter.
// Dice and ordering are deterministic engine work; this module only records the
// source-backed participants and initiative slots.
import {buildPositivePool,rollPool} from '../rules/narrativeDice.mjs';
import {initiativeEntry,sortInitiative} from '../rules/initiative.mjs';

export const SWE02_VEHICLE_INITIATIVE_SOURCE=Object.freeze({
  productCode:'SWE02',printedPage:12,authority:'OFFICIAL_PDF_TEXT_VERIFIED'
});

export function rollSWE02VehicleInitiative(roster,{rng=Math.random,unawareCharacterIds=[]}={}){
  const entries=roster?.entries;
  if(!Array.isArray(entries)||entries.length<1||entries.length>8)
    throw Error('SWE02 p.12: roster de PCs inválido para iniciativa.');
  if(!Array.isArray(unawareCharacterIds)||new Set(unawareCharacterIds).size!==unawareCharacterIds.length||
    unawareCharacterIds.some(id=>typeof id!=='string'||!entries.some(entry=>entry?.id===id)))
    throw Error('SWE02 p.12: PCs sem percepção do ataque não correspondem ao roster.');
  const unaware=new Set(unawareCharacterIds);
  const seen=new Set(),rolled=[];
  for(const entry of entries){
    const character=entry?.character,id=entry?.id;
    if(typeof id!=='string'||!id.trim()||id!==id.trim()||id==='swe02-thwheek'||seen.has(id)||!character?.name||!character.characteristics||!character.skills)
      throw Error('SWE02 p.12: cada participante precisa de uma ficha de PC válida e única.');
    seen.add(id);
    const skill=unaware.has(id)?'vigilancia':'frialdad';
    const characteristic=Number(character.characteristics[skill==='vigilancia'?'voluntad':'presencia']);
    const ranks=Number(character.skills[skill]??0);
    if(!Number.isSafeInteger(characteristic)||characteristic<1||characteristic>6||!Number.isSafeInteger(ranks)||ranks<0||ranks>5)
      throw Error(`SWE02 p.12: atributo/perícia inválido para iniciativa de ${character.name}.`);
    const check=rollPool(buildPositivePool(characteristic,ranks),rng);
    rolled.push({entry:{...initiativeEntry({id,side:'player',check,label:character.name}),skill:skill==='vigilancia'?'vigilance':'cool'},check});
  }
  // The stat block lists Presence 2 and no Cool ranks for Thwheek.
  const thwheekCheck=rollPool({ability:2,proficiency:0,difficulty:0,challenge:0,boost:0,setback:0},rng);
  rolled.push({entry:initiativeEntry({id:'swe02-thwheek',side:'npc',check:thwheekCheck,label:'Thwheek'}),check:thwheekCheck});
  const ordered=sortInitiative(rolled.map(x=>x.entry));
  const byId=new Map(rolled.map(x=>[x.entry.id,x]));
  return {
    source:SWE02_VEHICLE_INITIATIVE_SOURCE,unawareCharacterIds:[...unaware].sort(),
    slots:ordered.map((entry,index)=>({index,side:entry.side,actorId:entry.id,label:entry.label,skill:entry.skill??'cool',
      successes:entry.successes,advantages:entry.advantages,triumphs:entry.triumphs,
      check:structuredClone(byId.get(entry.id).check)})),
    round:1,index:0,completedRounds:0,actionReceipts:[]
  };
}

function validateInitiativeDice(slot, roll) {
    const check=slot.check, pool=check?.pool, faces=check?.faces;
    const fail=()=>{throw Error('SWE02 p.12: prova de dados da iniciativa adulterada.');};
    if(!pool||!Array.isArray(faces)||!Number.isSafeInteger(pool.ability)||!Number.isSafeInteger(pool.proficiency)||
       pool.ability<0||pool.proficiency<0||pool.ability+pool.proficiency<1||pool.ability+pool.proficiency>6||
       Object.keys(pool).some(k=>!['ability','proficiency','difficulty','challenge','boost','setback'].includes(k))||
       ['difficulty','challenge','boost','setback'].some(k=>(pool[k]??0)!==0)||
       faces.length!==pool.ability+pool.proficiency)fail();
    if(slot.side==='npc'&&(pool.ability!==2||pool.proficiency!==0))fail();
    let cursor=0;
    const replay=roll(pool,()=>{
        const saved=faces[cursor], type=cursor<pool.ability?'ability':'proficiency', sides=type==='ability'?8:12;
        cursor++;
        if(saved?.type!==type||!Number.isSafeInteger(saved.index)||saved.index<0||saved.index>=sides)fail();
        return (saved.index+0.5)/sides;
    });
    const equalSymbols=(a,b)=>a&&b&&Object.keys(a).length===Object.keys(b).length&&Object.keys(b).every(k=>a[k]===b[k]);
    if(faces.some((f,i)=>!equalSymbols(f.face,replay.faces[i].face))||
       !equalSymbols(check.raw,replay.raw)||
       ['netSuccess','netAdvantage','triumph','despair','success'].some(k=>check[k]!==replay[k])||
       slot.successes!==Math.max(0,replay.netSuccess)||slot.advantages!==Math.max(0,replay.netAdvantage)||
       slot.triumphs!==replay.triumph)fail();
}

export function validateSWE02VehicleInitiative(combat,roster=null){
  const initiative=combat?.swe02Initiative;
  if(combat?.publishedVehicleContext?.id!=='swe02-thwheek-p239')return true;
  if(!combat.active)return true;
  // A pre-feature active encounter has no honest initiative roll to recover.
  // Keep its historical round flow loadable; all newly started encounters
  // require a complete source-backed initiative record.
  if(!initiative){
    if(combat.publishedVehicleContext.initiativeRequired===true)throw Error('SWE02 p.12: iniciativa veicular obrigatória ausente.');
    return true;
  }
  if(!initiative||initiative.source?.printedPage!==12||initiative.source?.productCode!=='SWE02'||initiative.source?.authority!=='OFFICIAL_PDF_TEXT_VERIFIED'||
    !Array.isArray(initiative.slots)||initiative.slots.length<2||initiative.slots.length>9||
    !Number.isSafeInteger(initiative.index)||initiative.index<0||initiative.index>=initiative.slots.length||
    !Number.isSafeInteger(initiative.round)||initiative.round<1||initiative.completedRounds!==initiative.round-1||initiative.round!==combat.round||initiative.slots.filter(x=>x?.actorId==='swe02-thwheek').length!==1)
    throw Error('SWE02 p.12: iniciativa veicular ausente ou inválida.');
  const ids=new Set();
  for(let i=0;i<initiative.slots.length;i++){
    const slot=initiative.slots[i];
    if(!slot||slot.index!==i||!['player','npc'].includes(slot.side)||typeof slot.actorId!=='string'||!slot.actorId.trim()||slot.actorId!==slot.actorId.trim()||ids.has(slot.actorId)||
      !Number.isSafeInteger(slot.successes)||slot.successes<0||!Number.isSafeInteger(slot.advantages)||slot.advantages<0||
      !Number.isSafeInteger(slot.triumphs)||slot.triumphs<0||!slot.check)
      throw Error('SWE02 p.12: slot de iniciativa adulterado.');
    validateInitiativeDice(slot,rollPool);
    ids.add(slot.actorId);
  }
  const ordered=[...initiative.slots].sort((a,b)=>b.successes-a.successes||b.advantages-a.advantages||
    b.triumphs-a.triumphs||(a.side==='player'&&b.side==='npc'?-1:a.side==='npc'&&b.side==='player'?1:0));
  if(ordered.some((slot,i)=>slot.actorId!==initiative.slots[i].actorId))
    throw Error('SWE02 p.12: a ordem salva diverge dos resultados de iniciativa.');
  if(initiative.slots.some(x=>x.actorId==='swe02-thwheek'&&(x.side!=='npc'||(x.skill??'cool')!=='cool'))||
    initiative.slots.some(x=>x.actorId!=='swe02-thwheek'&&x.side!=='player'))
    throw Error('SWE02 p.12: identidade de participante incompatível com iniciativa.');
  const unaware=initiative.unawareCharacterIds??[];
  if(!Array.isArray(unaware)||new Set(unaware).size!==unaware.length||
    unaware.some(id=>typeof id!=='string'||!initiative.slots.some(slot=>slot.actorId===id&&slot.side==='player'))||
    initiative.slots.some(slot=>slot.side==='player'&&(slot.skill??'cool')!==(unaware.includes(slot.actorId)?'vigilance':'cool')))
    throw Error('SWE02 p.12: perícia de iniciativa diverge da consciência registrada.');
  if(roster&&(!Array.isArray(roster.entries)||roster.entries.length!==initiative.slots.length-1||
    new Set(roster.entries.map(x=>x?.id)).size!==roster.entries.length||
    roster.entries.some(x=>!initiative.slots.some(slot=>slot.side==='player'&&slot.actorId===x?.id))))
    throw Error('SWE02 p.12: roster de PCs diverge dos participantes da iniciativa.');
  if(!Array.isArray(initiative.actionReceipts)||initiative.actionReceipts.length>4096||
    initiative.actionReceipts.some(x=>!x||!Number.isSafeInteger(x.round)||x.round<1||x.round>initiative.round||(x.round===initiative.round&&x.slotIndex>initiative.index)||
      !Number.isSafeInteger(x.slotIndex)||x.slotIndex<0||x.slotIndex>=initiative.slots.length||
      x.actorId!==initiative.slots[x.slotIndex]?.actorId||!['action','maneuver','attack','crew-action'].includes(x.kind)))
    throw Error('SWE02 p.12: recibo de ação fora da iniciativa.');
  if(initiative.actionReceipts.some((x,i,a)=>i>0&&(x.round<a[i-1].round||(x.round===a[i-1].round&&x.slotIndex<a[i-1].slotIndex))))
    throw Error('SWE02 p.12: recibo de ação fora da ordem cronológica.');
  return true;
}
