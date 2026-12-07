import {createLegacyStore} from './legacy-engine.mjs';
import {createLifeStore,assertLifeStore,transact,buildSceneContext} from './life-engine.mjs';
import {planAutomaticMatrices} from './matrix-automation.mjs';
import {stableToken} from './life-arcs.mjs';
const dayOf=s=>Math.floor(Math.max(0,Number(s.world?.clock?.tick)||0)/4)+1;
const safe=x=>typeof x==='string'&&/^[A-Za-z0-9][A-Za-z0-9._:-]{0,159}$/.test(x)&&!['__proto__','constructor','prototype'].includes(x);
const key=(prefix,x)=>safe(x)?x:prefix+'-'+stableToken(String(x));
const actor=s=>s.player?.character&&s.player?.roster?.activeCharacterId?key('pc',s.player.roster.activeCharacterId):null;
const loc=s=>s.scene?.locationId?key('loc',s.scene.locationId):undefined;
const cmd=(store,command)=>transact(store,command,{verifiedByHost:true,expectedRevision:store.revision});
const sceneMatches=(s,life)=>{const ids=life.sceneContext?.actorIds??[],a=actor(s);return (life.sceneContext?.locationId??null)===(loc(s)??null)&&ids.length===(a?1:0)&&(!a||ids[0]===a)&&life.day===dayOf(s)};
const packFor=(s,origin)=>{const m=s.campaignMode;const p=m==='MIXED'?origin:m;if(!['EOTE','AOR'].includes(p))throw Error('Escolha o perfil de Vida EotE ou AoR.');return 'star-wars-'+p.toLowerCase()};
export function validateVida(s){if(s.vidaV22==null)return true;const r=s.vidaV22;if(r.version!==1||typeof r.enabled!=='boolean'||r.campaignId!==s.campaignId)throw Error('Estado Vida V2.2 incompatível.');const life=assertLifeStore(r.life);if(life.legacy.worldId!==key('camp',s.campaignId)||life.legacy.system!=='star-wars'||life.legacy.timelineId!=='principal'||life.day>dayOf(s))throw Error('Universo ou calendário Vida incompatível.');return true}
export function configureVida(s,{enabled=true,origin}={}){if(typeof enabled!=='boolean')throw Error('Configuração inválida.');validateVida(s);const next=structuredClone(s),old=next.vidaV22;if(!enabled){if(old)old.enabled=false;return next}const p=packFor(s,origin),a=actor(s);if(!a)throw Error('Crie ou selecione um personagem primeiro.');let life=old?.life??createLifeStore(createLegacyStore({system:'star-wars',worldId:key('camp',s.campaignId),timelineId:'principal'}),{day:dayOf(s),seed:parseInt(stableToken(s.campaignId).slice(0,8),16)});const profileChanged=life.matrixProfile?.packId!==p;if(profileChanged)life=cmd(life,{id:'profile-'+life.revision,type:'matrix_configure',packId:p});if(!life.matrixAutomation)life=cmd(life,{id:'auto-config-'+life.revision,type:'matrix_automation_configure',options:{enabled:true,characterIds:[],chancePercent:35,cooldownDays:7,maxAttemptsPerTrigger:1,autoPresent:true}});next.vidaV22={version:1,campaignId:s.campaignId,enabled:true,life};if(!old?.enabled||profileChanged||!sceneMatches(next,life))syncScene(next,'setup-'+life.revision);validateVida(next);return next}
function compatible(s,r){return s.campaignMode==='MIXED'||r.life.matrixProfile?.packId==='star-wars-'+String(s.campaignMode).toLowerCase()}
function sceneCommand(s,id){const a=actor(s);return {id:'scene-'+stableToken(id),type:'scene_tick',toDay:dayOf(s),locationId:loc(s)??null,actorIds:a?[a]:[]}}
function run(store,command,packs,record){
  let next=cmd(store,command);
  if(next.revision===store.revision||!next.sceneContext?.actorIds?.length)return next;
  try {
    for(const item of planAutomaticMatrices(next,command)){
      if(next.budget.used>=next.budget.max)break;
      const bundle=packs?.[next.matrixProfile.packId];
      if(!bundle)break;
      // A draw, its schedule and presentation are a single optional transaction.
      let candidate=cmd(next,{id:item.id,type:'matrix_draw',bundle,context:item,occurrenceChance:item.occurrenceChance});
      candidate=cmd(candidate,{id:'schedule-'+item.id,type:'matrix_schedule',characterId:item.characterId,nextDueDay:candidate.day+candidate.matrixAutomation.cooldownDays});
      const offer=Object.values(candidate.offers).find(o=>o.source===item.id&&o.status==='pending');
      if(offer&&candidate.matrixAutomation.autoPresent)candidate=cmd(candidate,{id:'present-'+item.id,type:'matrix_present',offerId:offer.id});
      next=candidate;
      delete record.automationError;
    }
  } catch(error) {
    // Preserve the verified host command even when optional matrix automation fails.
    // Do not expose private matrix content or exception text in the public projection.
    record.automationError='MATRIX_AUTOMATION_FAILED';
  }
  return next;
}
export function syncScene(s,id,packs=globalThis.BraseiroVidaV22Packs){const r=s.vidaV22;if(!r?.enabled||!compatible(s,r))return;const c=sceneCommand(s,id);r.life=run(r.life,c,packs,r)}
// Only deterministic host changes, not narrative or imported claims, can create a cause.
export function applyVidaEvent(before,next,event,packs=globalThis.BraseiroVidaV22Packs){const r=next.vidaV22;if(!r?.enabled||!compatible(next,r))return;const a=actor(next),sameActor=a&&a===actor(before);const prev=before.player?.character?.derived?.wounds?.current,now=next.player?.character?.derived?.wounds?.current;const wound=sameActor&&Number.isFinite(prev)&&Number.isFinite(now)&&now>prev&&['CHARACTER_UPDATED','COMBAT_ACTION','COMBAT_UPDATED'].includes(event.type);if(!sceneMatches(next,r.life))syncScene(next,event.id,packs);if(wound){const e={id:'host-'+stableToken(event.id),summary:'Ferimento registrado pelo motor de regras ('+prev+' → '+now+').',lifeCauseId:'cause-health-1',actorIds:[a],visibility:'private',...(loc(next)?{locationId:loc(next)}:{})};r.life=run(r.life,{id:e.id,type:'event',event:e},packs,r)}}
export function vidaContext(s,audience='player'){const r=s.vidaV22;if(!r?.enabled||!compatible(s,r))return null;const a=actor(s);return buildSceneContext(r.life,{locationId:loc(s),actorIds:a?[a]:[],audience,limit:6})}
export function vidaStatus(s){const r=s.vidaV22;return {enabled:!!r?.enabled,compatible:!!r&&compatible(s,r),profile:r?.life?.matrixProfile?.packId??null,matrixAvailable:!!globalThis.BraseiroVidaV22Packs?.[r?.life?.matrixProfile?.packId],automationError:r?.automationError==='MATRIX_AUTOMATION_FAILED'?'MATRIX_AUTOMATION_FAILED':null,campaignMode:s.campaignMode,day:r?.life?.day??dayOf(s),context:vidaContext(s,'player')}}
export function chooseVida(s,offerId,choice){const visible=vidaContext(s,'player')?.offers?.find(o=>o.id===offerId);if(!visible||!['engage','pass'].includes(choice)||!visible.choices.includes(choice)||!actor(s))throw Error('Escolha não disponível ao personagem atual.');const next=structuredClone(s);next.vidaV22.life=cmd(next.vidaV22.life,{id:'choice-'+stableToken(offerId+'|'+actor(s)),type:'choose',offerId,choice,actorId:actor(s)});validateVida(next);return next}
