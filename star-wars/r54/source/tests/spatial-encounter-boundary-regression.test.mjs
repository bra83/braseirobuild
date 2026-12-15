import test from 'node:test';
import assert from 'node:assert/strict';
import { GameController } from '../app/src/main/assets/vtt/js/core/controller.mjs';

function fixture(active) {
    const manifest = {schema: 1, assignments: {pilot: 'pilot', gunner: 'weapon:0', engineer: 'engineering'}};
    const ship = {id: 'party_ship', crewManifest: manifest};
    const state = {player: {roster: {activeCharacterId: 'pilot'}}, world: {}, vehicles: {
        activeVehicleId: ship.id, vehicles: {[ship.id]: ship},
        combat: {active, round: 7, targetVehicleId: 'old_target',
            pendingVehicleSpend: {remainingAdvantage: 3}, pendingTargetCritical: {id: 'old_crit'},
            aorBracePrepared: {actorId: 'gunner'}, guidedProjectiles: [{id: 'old_missile'}],
            guidedReactivations: [{id: 'old_reactivation'}],
            crewActorLedger: {round: 7, actors: {gunner: {actionUsed: true}}},
            publishedVehicleContext: {id: 'old_published_context'}, swe02Initiative: {slots: [], index: 0},
            lastScan: {targetVehicleId: 'old_target'},
            log: [{type: 'OLD_HISTORY'}]}
    }};
    const ctrl = Object.create(GameController.prototype);
    ctrl.state = state;
    ctrl.activeVehicle = () => ctrl.state.vehicles.vehicles[ship.id];
    ctrl.commit = (type, payload) => {
        assert.equal(type, 'VEHICLES_UPDATED');
        ctrl.state.vehicles = payload.vehicles;
    };
    return {ctrl, manifest};
}
function assertNoTransientCombat(combat) {
    assert.equal(combat.pendingVehicleSpend, null);
    assert.equal(combat.pendingTargetCritical, null);
    assert.equal(combat.aorBracePrepared, null);
    assert.deepEqual(combat.guidedProjectiles, []);
    assert.deepEqual(combat.guidedReactivations, []);
    assert.equal(combat.publishedVehicleContext, null);
    assert.equal(combat.swe02Initiative, null);
    assert.equal(combat.lastScan, null);
    assert.equal(combat.actionUsed, false);
    assert.equal(combat.maneuversUsed, 0);
}
test('new generic encounter cannot inherit attacks or guided projectiles from earlier combat', () => {
    const {ctrl, manifest} = fixture(false);
    const combat = ctrl.beginVehicleCombat();
    assert.equal(combat.active, true);
    assert.equal(combat.round, 1);
    assertNoTransientCombat(combat);
    assert.deepEqual(combat.crewActorLedger, {round: 1, actors: {}});
    assert.deepEqual(ctrl.activeVehicle().crewManifest, manifest);
    assert.equal(combat.log[0].type, 'OLD_HISTORY');
});
test('ending generic encounter clears pending attacks but preserves crew stations and history', () => {
    const {ctrl, manifest} = fixture(true);
    const combat = ctrl.endVehicleCombat();
    assert.equal(combat.active, false);
    assert.equal(combat.round, 0);
    assert.equal(combat.targetVehicleId, null);
    assertNoTransientCombat(combat);
    assert.equal(combat.crewActorLedger, null);
    assert.deepEqual(ctrl.activeVehicle().crewManifest, manifest);
    assert.equal(combat.log[0].type, 'OLD_HISTORY');
});

test('configured defense uses the assigned pilot even when the gunner is selected', () => {
    const {ctrl} = fixture(true);
    const pilot = {name: 'Pilot'}, gunner = {name: 'Gunner'};
    ctrl.state.player = {character: gunner, roster: {activeCharacterId: 'gunner', entries: [
        {id: 'pilot', character: pilot}, {id: 'gunner', character: gunner}
    ]}};
    const ship = ctrl.activeVehicle();
    assert.equal(ctrl._configuredVehicleDefenseOperator(ship, gunner), pilot);
    assert.equal(ctrl._configuredVehicleDefenseOperator(ship, null), pilot);
    ctrl.state.player.character = {name: 'Updated pilot'};
    ctrl.state.player.roster.activeCharacterId = 'pilot';
    assert.equal(ctrl._configuredVehicleDefenseOperator(ship, gunner), ctrl.state.player.character);
    ship.crewManifest.assignments = {gunner: 'weapon:0'};
    assert.equal(ctrl._configuredVehicleDefenseOperator(ship, gunner), null);
    delete ship.crewManifest;
    assert.equal(ctrl._configuredVehicleDefenseOperator(ship, gunner), gunner);
});


test('configured gunner cannot resolve hyperspace jump from another station', () => {
    const {ctrl} = fixture(false);
    ctrl.state.player.character = {name:'Gunner'};
    ctrl.state.player.roster.activeCharacterId = 'gunner';
    ctrl.state.player.roster.entries = [{id:'gunner',character:ctrl.state.player.character}];
    let rolled = false;
    assert.throws(() => ctrl.resolveHyperspaceJump({rng: () => { rolled = true; return 0; }}), /posto necessário/);
    assert.equal(rolled, false);
    assert.equal(ctrl.state.vehicles.travel, undefined);
});


test('generic space encounter rejects overlap with a personal encounter without changing state', () => {
    const {ctrl} = fixture(false);
    ctrl.state.combat = {active: true};
    const before = structuredClone(ctrl.state);
    assert.throws(() => ctrl.beginVehicleCombat(), /combate pessoal/);
    assert.deepEqual(ctrl.state, before);
});


test('party control is explicit per character and cannot be changed during combat', () => {
    const {ctrl} = fixture(false);
    ctrl.atomicAction = fn => fn();
    const roster = {activeCharacterId:'pilot',entries:[{id:'pilot',character:{name:'Old'}},{id:'gunner',character:{name:'Gunner'}}]};
    ctrl.state.player = {roster,character:{name:'Updated'}};
    ctrl.commit = (type,payload) => {
        assert.equal(type,'PLAYER_ROSTER_UPDATED');
        ctrl.state.player.roster = payload.roster;
    };
    assert.deepEqual(ctrl.setPartyCharacterControl({id:'gunner',mode:'audit'}),{id:'gunner',mode:'audit'});
    assert.equal(ctrl.state.player.roster.entries[0].controlMode,undefined);
    assert.equal(ctrl.state.player.roster.entries[1].controlMode,'audit');
    ctrl.setPartyCharacterControl({id:'pilot',mode:'autonomous'});
    assert.equal(ctrl.state.player.roster.entries[0].character.name,'Updated');
    assert.throws(()=>ctrl.setPartyCharacterControl({id:'gunner',mode:'invalid'}),/Modo de controle/);
    ctrl.state.vehicles.combat.active=true;
    assert.throws(()=>ctrl.setPartyCharacterControl({id:'gunner',mode:'player'}),/fora do combate/);
});

test('tactical execution rejects outdated or unapproved orders before switching actors or rolling', () => {
    const {ctrl} = fixture(true);
    ctrl.atomicAction = fn => fn();
    const proposal = {actorId:'gunner',action:'attack',round:7,vehicleId:'party_ship',targetId:'old_target',weaponIndex:0,mode:'audit'};
    ctrl.vehicleCrewTacticalOptions=()=>[proposal];
    let calls=0;
    ctrl.selectPartyCharacter=id=>{calls++;ctrl.state.player.roster.activeCharacterId=id;};
    ctrl.resolveVehicleAttack=({weaponIndex})=>{calls++;assert.equal(weaponIndex,0);return {hit:false};};
    assert.throws(()=>ctrl.executeVehicleCrewOption({...proposal,round:6,approved:true}),/desatualizada/);
    assert.throws(()=>ctrl.executeVehicleCrewOption({...proposal,approved:false}),/aprovação/);
    assert.equal(calls,0);
    const result=ctrl.executeVehicleCrewOption({...proposal,approved:true});
    assert.equal(calls,2);
    assert.equal(result.activeActorId,'gunner');
    assert.equal(result.previousActorId,'pilot');
    assert.equal(result.result.hit,false);
});

test('tactical options never run in an official adventure encounter or inactive combat', () => {
    const {ctrl}=fixture(true);
    assert.deepEqual(ctrl.vehicleCrewTacticalOptions(),[]);
    ctrl.state.vehicles.combat.active=false;
    assert.deepEqual(ctrl.vehicleCrewTacticalOptions(),[]);
});

test('ship and sheet controls share the canonical roster mutation', async () => {
    const {readFileSync} = await import('node:fs');
    const {runInNewContext} = await import('node:vm');
    const source = readFileSync(new URL('../app/src/main/assets/vtt/r46/r46-shell.bundle.js',import.meta.url),'utf8');
    const start=source.indexOf('function savePartyControl(id,mode){');
    const end=source.indexOf('function PartyControlSelect(',start);
    assert.ok(start>=0&&end>start);
    const calls=[],events=[];
    const context={
        PARTY_CONTROL_LABELS:{player:'Eu controlo',autonomous:'Mestre com autonomia',audit:'Mestre com minha auditoria'},
        partyController:()=>({setPartyCharacterControl:({id,mode})=>{
            calls.push([id,mode]);
            if(id==='locked')throw Error('Altere o controle fora do combate.');
            return {id,mode};
        }}),
        Event:class{constructor(type){this.type=type;}},
        window:{dispatchEvent:e=>events.push(e.type)}
    };
    runInNewContext(source.slice(start,end),context);
    assert.equal(context.savePartyControl('gunner','audit'),'audit');
    assert.deepEqual(calls,[['gunner','audit']]);
    assert.deepEqual(events,['braseiro:r21-state-changed']);
    assert.throws(()=>context.savePartyControl('locked','player'),/fora do combate/);
    assert.throws(()=>context.savePartyControl('gunner','invalid'),/Modo inválido/);
    assert.equal(events.length,1);
    assert.equal(calls.length,2);
    assert.match(source,/savePartyControl\(m\.id,e\.target\.value\)/);
});

test('ship runtime batches only autonomous actors and guards audited proposals', async () => {
    const {readFileSync}=await import('node:fs');
    const source=readFileSync(new URL('../app/src/main/assets/vtt/r54-vehicle-runtime.js',import.meta.url),'utf8');
    function exerciseShipRuntime(source){
 const ok=(condition,message)=>{if(!condition)throw Error(message)};
 const entries=[['pilot','player'],['gunner','autonomous'],['engineer','autonomous'],['navigator','audit']].map(([id,controlMode])=>({id,controlMode,character:{name:id}}));
 const ship={id:'ship',silhouette:4,crew:['copiloto'],weapons:[{name:'Laser'}],crewManifest:{schema:1,assignments:{pilot:'pilot',gunner:'weapon:0',engineer:'engineering',navigator:'navigation'}}};
 const state={campaignId:'campaign',updatedAt:'now',events:[],player:{roster:{activeCharacterId:'pilot',entries}},vehicles:{activeVehicleId:'ship',vehicles:{ship,target:{id:'target'}},combat:{active:true,round:1,targetVehicleId:'target',actionUsed:false,crewActorLedger:{round:1,actors:{}}}}};
 const calls=[],events=[];
 const g={state,atomicAction(fn){const before=JSON.parse(JSON.stringify(state));try{return fn()}catch(e){Object.assign(state,before);throw e}},commit(type,payload){if(type!=='PLAYER_ROSTER_UPDATED')throw Error('Unexpected commit');state.player.roster=payload.roster;state.events.push(type)},selectPartyCharacter(id){const c=state.vehicles.combat,old=state.player.roster.activeCharacterId;c.crewActorLedger.actors[old]={actionUsed:c.actionUsed};c.actionUsed=Boolean(c.crewActorLedger.actors[id]?.actionUsed);state.player.roster.activeCharacterId=id},vehicleCrewTacticalOptions(){const c=state.vehicles.combat;return state.player.roster.entries.filter(e=>e.controlMode!=='player'&&!c.crewActorLedger.actors[e.id]?.actionUsed).map(e=>({actorId:e.id,mode:e.controlMode,role:ship.crewManifest.assignments[e.id],vehicleId:'ship',targetId:'target',round:c.round,action:e.id==='gunner'?'attack':e.id==='engineer'?'damage_control':'plot_course',weaponIndex:e.id==='gunner'?0:null,reason:'Tática '+e.id}))},executeVehicleCrewOption(p){calls.push(p);this.selectPartyCharacter(p.actorId);state.vehicles.combat.actionUsed=true;return {result:{check:{success:true},pendingSpend:null}}}};
 const window={BraseiroGameBridge:{_controllerForExistingCampaign:()=>({ok:true,data:g}),addVehicle(){},selectVehicle(){}},dispatchEvent:e=>events.push(e.type)};
 new Function('window','document','Event',source)(window,{readyState:'complete'},class{constructor(type){this.type=type}});
 const api=window.BraseiroShipCrew;
 const pending=api.planAction('navigator');ok(pending.ok,'audit proposal missing');ok(!api.executeAction(pending.data).ok,'audit was executed without approval');ok(calls.length===0,'unapproved roll');
 state.vehicles.combat.crewActorLedger.round=0;ok(!api.runAutonomous().ok&&calls.length===0,'stale ledger accepted by batch');state.vehicles.combat.crewActorLedger.round=1;state.vehicles.vehicles.ship.crewManifest.assignments.pilot='passenger';ok(!api.runAutonomous().ok&&calls.length===0,'passenger accepted as restoration actor');state.vehicles.vehicles.ship.crewManifest.assignments.pilot='pilot';
 const batch=api.runAutonomous();ok(batch.ok&&batch.data.receipts.length===2,'autonomous batch failed');ok(calls.map(p=>p.actorId).join(',')==='gunner,engineer','incorrect actors');ok(calls[1].action==='damage_control','repair route missing');ok(state.player.roster.activeCharacterId==='pilot','original actor not restored');ok(api.runAutonomous().data.receipts.length===0,'duplicate action');ok(!api.executeAction(pending.data,{approved:true}).ok,'stale proposal accepted');ok(api.executeAction(api.planAction('navigator').data,{approved:true}).ok,'fresh audit rejected');state.vehicles.combat.publishedVehicleContext={id:'official'};ok(!api.runAutonomous().ok,'official encounter not isolated');return '10 checks passed';
}
    assert.equal(exerciseShipRuntime(source),'10 checks passed');
});
