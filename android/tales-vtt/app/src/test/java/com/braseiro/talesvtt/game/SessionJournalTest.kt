package com.braseiro.talesvtt.game

import org.junit.Assert.*
import org.junit.Test

class SessionJournalTest {
  private val legacy=GameState().let { it.copy(scene=it.scene.copy(location="Escola Björkskolan",narrative=listOf("Anita, você ouve um rádio.","A porta está fechada.")),lastPlayerAction="Examino a porta",actionDraft="Vou esperar") }
  @Test fun existingSaveRecoversOnlyVisibleSceneWithoutChangingState() {
    val old=GameSnapshotCodec.decode(GameSnapshotCodec.encode(legacy))!!
    val restored=SessionJournal.recover(old)
    assertEquals(old,restored.copy(narrativeJournal=old.narrativeJournal))
    assertEquals("Anita, você ouve um rádio.\n\nA porta está fechada.",restored.narrativeJournal.single().prose)
    assertEquals(SessionJournal.RECOVERED,restored.narrativeJournal.single().action)
    assertEquals("Mestre",restored.narrativeJournal.single().actor)
    assertEquals(restored,SessionJournal.recover(restored))
    assertFalse(SessionJournal.canRetryOpening(restored))
    assertEquals(restored.narrativeJournal,GameSnapshotCodec.decode(GameSnapshotCodec.encode(restored))!!.narrativeJournal)
  }
  @Test fun localOpeningIsRecordedAndEnrichedWithoutDuplication() {
    val initial=SessionJournal.begin(legacy.copy(lastPlayerAction=null))
    assertTrue(SessionJournal.canRetryOpening(initial))
    val packet=MotorPacket(actions=listOf(MotorAction.Narration("Vocês ouvem um zumbido.")))
    val next=MotorBarbaraFirewall.apply(initial,GmPrivateState(),packet).gameState
    val committed=SessionJournal.commit(initial,next,packet,MotorIntent("adventure_start"))
    assertEquals(1,committed.narrativeJournal.size)
    assertEquals(SessionJournal.OPENING,committed.narrativeJournal.single().action)
    assertFalse(SessionJournal.canRetryOpening(committed))
  }
  @Test fun firstTurnPreservesPreviousVisibleSceneAndRecordsNewScene() {
    val packet=MotorPacket(actions=listOf(MotorAction.Narration("Você escuta o sinal.")))
    val next=MotorBarbaraFirewall.apply(legacy,GmPrivateState(),packet).gameState
    val committed=SessionJournal.commit(legacy,next,packet,MotorIntent("free_action","Examino o rádio"))
    assertEquals(2,committed.narrativeJournal.size)
    assertEquals(SessionJournal.RECOVERED,committed.narrativeJournal.first().action)
    assertEquals("Examino o rádio",committed.narrativeJournal.last().action)
    assertEquals("Você escuta o sinal.",committed.narrativeJournal.last().prose)
  }
  @Test fun rejectedOrNonNarrativePacketsDoNotInventEntries() {
    val s=SessionJournal.recover(legacy)
    assertEquals(s,SessionJournal.commit(s,s,MotorPacket(actions=listOf(MotorAction.Narration("Não aceita")))))
    assertEquals(s,SessionJournal.commit(s,s,MotorPacket(actions=listOf(MotorAction.Message("Status")))))
    assertEquals(s.narrativeJournal,HumanMasterTurn.consultation(s,"gm_question","O que vejo?","Uma porta.").narrativeJournal)
  }
  @Test fun historyIsNotSilentlyTruncatedAndSurvivesBackup() {
    var current=SessionJournal.recover(legacy)
    repeat(105) { i ->
      val packet=MotorPacket(actions=listOf(MotorAction.Narration("Narração $i")))
      val next=MotorBarbaraFirewall.apply(current,GmPrivateState(),packet).gameState
      current=SessionJournal.commit(current,next,packet,MotorIntent("free_action","Ação $i"))
    }
    assertEquals(106,current.narrativeJournal.size)
    val restored=com.braseiro.talesvtt.data.CampaignBackupCodec.decode(com.braseiro.talesvtt.data.CampaignBackupCodec.encode(current,GmPrivateState()))
    assertEquals(current.narrativeJournal,restored.game.narrativeJournal)
  }
  @Test fun emptyNarrationDoesNotFabricateAnEntry() {
    assertTrue(SessionJournal.entries(legacy.copy(scene=legacy.scene.copy(narrative=emptyList()))).isEmpty())
  }
}
