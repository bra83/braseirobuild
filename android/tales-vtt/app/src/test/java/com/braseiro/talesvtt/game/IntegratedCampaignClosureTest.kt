package com.braseiro.talesvtt.game

import com.braseiro.talesvtt.data.CampaignBackupCodec
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/** Offline end-to-end fixtures exercising the actual wire parser, host guard, firewall,
 * reducer, positional state, journal, durable ticket and portable backup. No API claim. */
class IntegratedCampaignClosureTest {
 @Test fun talesJourney()=journey(RulesProfile.TALES_KIDS)
 @Test fun floodJourney()=journey(RulesProfile.FLOOD_TEENS)
 private fun journey(profile:RulesProfile) {
   val actor=if(profile==RulesProfile.FLOOD_TEENS)RandomTeenFactory.create(Random(42)) else RandomKidFactory.create(Random(42))
   val group=GroupState(members=listOf(GroupMemberState(actor.name,actor.archetype,actor.portraitAssetKey),GroupMemberState("Eva Teste","Companheira","kid_portrait_02",control=CharacterControl.CURATED)),relationships=emptyList(),notes=emptyList())
   var s=PartyPosition.initialize(GameState(rulesProfile=profile,kid=actor,group=group,scene=SceneState(location="Escola",narrative=listOf("O sino toca.")),revealed=RevealedState(clues=emptySet(),locations=setOf("Escola","Bosque"),connections=emptySet()),routeHistory=listOf("Escola")))
   var gm=GmPrivateState()
   s=SessionJournal.begin(s)
   fun accept(intent:MotorIntent,raw:String) {
      val parsed=MotorBarbaraTextProtocol.parse(raw,RulesProfiles.motorProfile(profile))
      val packet=HumanMasterTurn.prepare(s,gm,intent,parsed.packet)
      val trial=MotorBarbaraFirewall.apply(s,gm,packet)
      assertTrue(trial.rejected.toString(),trial.rejected.isEmpty())
      val next=SessionJournal.commit(s,PartyPosition.move(s,trial.gameState,intent),packet,intent)
      gm=trial.privateState.copy(journalCheckpoints=JournalCheckpoints.capture(next,trial.privateState,null,null))
      s=next.copy(journalRestorePoints=JournalCheckpoints.available(next,gm,null))
   }
   val action="Pedalo pela ponte quebrada até o bosque."
   s=TalesReducer.reduce(s,GameEvent.PlayerActionDeclared(action))
   assertNull(s.lastError)
   val start=MotorIntent("free_action",action)
   accept(start,"Você vê a ponte danificada.\n---DIRETIVAS---\n@test_request|Movimentação|1|Pedalar pela ponte quebrada\n@present_npcs\n@end")
   assertNotNull(s.activeTest);assertNull(s.testResolution)
   assertEquals("Escola",s.scene.location)
   s=TalesReducer.reduce(s,GameEvent.RollResult(List(s.finalPool()){6}))
   assertNull(s.lastError)
   val successes=s.testResolution!!.successes
   val resolution=MotorIntent("test_result",successes=successes,requiredSuccesses=1)
   val ticket=PendingMotorTurn.decode(PendingMotorTurn.create(resolution,s,gm,null).encode())!!
   s=GameSnapshotCodec.decode(GameSnapshotCodec.encode(s))!!
   assertTrue(ticket.matches(s,gm,null))
   assertEquals(successes,s.testResolution!!.successes)
   val beforeMove=s
   accept(resolution,"Você chega ao bosque.\n---DIRETIVAS---\n@world_patch|Bosque|-|17:55|-\n@test_clear\n@present_npcs\n@end")
   assertNull(s.activeTest);assertEquals("Bosque",s.scene.location)
   assertEquals(listOf(actor.name),PartyPosition.present(s).map{it.name})
   assertEquals("Escola",PartyPosition.location(s,s.group.members[1]))
   val backup=CampaignBackupCodec.decode(CampaignBackupCodec.encode(s,gm))
   assertEquals(s.narrativeJournal,backup.game.narrativeJournal)
   assertEquals(s.group,backup.game.group)
   val restored=JournalCheckpoints.restore(backup.game,backup.gmPrivate,null,1)
   assertEquals(beforeMove.scene.location,restored.game.scene.location)
   assertNotNull(restored.game.activeTest)
   assertNull(restored.game.testResolution)
   assertEquals(profile,restored.game.rulesProfile)
   assertEquals(2,restored.game.narrativeJournal.size)
 }
}
