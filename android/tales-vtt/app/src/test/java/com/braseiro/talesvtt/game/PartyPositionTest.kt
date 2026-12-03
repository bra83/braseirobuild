package com.braseiro.talesvtt.game
import org.junit.Assert.*
import org.junit.Test

class PartyPositionTest {
 @Test fun soloTravelLeavesCompanionsBehindAndPersists() {
   val before=PartyPosition.initialize(GameState())
   val after=before.copy(scene=before.scene.copy(location="Bosque"),routeHistory=listOf(before.scene.location,"Bosque"))
   val moved=PartyPosition.move(before,after,MotorIntent("free_action","Vou ao bosque"))
   assertEquals(listOf(before.kid.name),PartyPosition.present(moved).map { it.name })
   assertEquals(before.scene.location,moved.group.members[1].location)
   val restored=GameSnapshotCodec.decode(GameSnapshotCodec.encode(moved))!!
   assertEquals(moved.group.members,restored.group.members)
   assertEquals(listOf(before.scene.location to "Bosque"),RevealedGeography.routeSegments(restored))
 }
 @Test fun explicitCollectiveTravelOnlyMovesEligiblePresentCharacters() {
   val before=PartyPosition.initialize(GameState()).let { s -> s.copy(group=s.group.copy(members=s.group.members.mapIndexed { i,m -> if(i==2) m.copy(control=CharacterControl.CURATED) else if(i==3) m.copy(location="Casa") else m })) }
   val moved=PartyPosition.move(before,before.copy(scene=before.scene.copy(location="Bosque")),MotorIntent("free_action","Vamos todos ao bosque"))
   assertEquals(2,PartyPosition.present(moved).size)
   assertEquals("Casa",moved.group.members[3].location)
 }
 @Test fun switchingRemoteActorDoesNotMoveAnyoneOrReuseOldCast() {
   val s=PartyPosition.initialize(GameState()).let { it.copy(group=it.group.copy(members=it.group.members.mapIndexed { i,m -> if(i==1)m.copy(location="Casa") else m }),scene=it.scene.copy(presentNpcs=listOf(SceneNpc("eva","Eva")))) }
   val focused=PartyPosition.focus(s,s.kid.copy(name=s.group.members[1].name))
   assertEquals("Casa",focused.scene.location)
   assertTrue(focused.scene.presentNpcs.isEmpty())
   assertEquals(s.group.members,focused.group.members)
   assertEquals(s.routeHistory,focused.routeHistory)
 }
 @Test fun absentCompanionCannotHelp() {
   val s=PartyPosition.initialize(GameState()).let { it.copy(group=it.group.copy(members=it.group.members.mapIndexed { i,m -> if(i==1)m.copy(location="Casa") else m }),activeTest=it.kid.testForSkill("Ouvir","Investigação",1)) }
   val result=MotorBarbaraFirewall.apply(s,GmPrivateState(),MotorPacket(actions=listOf(MotorAction.ApproveHelp(s.group.members[1].name))))
   assertTrue(result.rejected.isNotEmpty())
   assertNull(result.gameState.activeTest?.helperKid)
 }
 @Test fun manualPinRequiresRevealedLocationAndSurvivesSnapshot() {
   val s=GameState().let { it.copy(revealed=it.revealed.copy(locations=setOf("Casa de Anita"))) }
   val marked=RevealedGeography.assign(s,"Casa de Anita",0.3f,0.7f)
   assertEquals(MapPosition(0.3f,0.7f),GameSnapshotCodec.decode(GameSnapshotCodec.encode(marked))!!.mapPositions["Casa de Anita"])
   assertTrue(runCatching{RevealedGeography.assign(s,"Local secreto",0.2f,0.2f)}.isFailure)
   assertTrue(runCatching{RevealedGeography.assign(s,"Casa de Anita",1.2f,0.2f)}.isFailure)
 }
}
