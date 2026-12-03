package com.braseiro.talesvtt.game

import org.junit.Assert.*
import org.junit.Test

class AgencyResolutionTest {
  private val lead=AgencyLead("agency:a:20","a","Escola",20,80,stage=2,offered=true)
  private val initial=GameState(worldElapsedMinutes=200,scene=SceneState(location="Escola",time="11:20"),revealed=RevealedState(clues=emptySet()))
  private val gm=GmPrivateState(civic=CivicPrivate(agency=AgencyState(leads=mapOf(lead.id to lead))))
  private val clue=PrivateClue("evidence","Aviso de manutenção confirmado","A responsável mostrou a cópia assinada do aviso.","Escola")
  private val marker=PrivateWorldFact(lead.id,AgencyResolution.SUBJECT,clue.id)
  private val packet=MotorPacket(actions=listOf(MotorAction.Narration("Vocês conferem a cópia assinada."),MotorAction.SecretClueAdd(clue),MotorAction.RevealClue(clue.id),MotorAction.SecretWorldFactUpsert(marker)))
  private val after=initial.copy(worldElapsedMinutes=205,revealed=initial.revealed.copy(clues=setOf(clue.title)))
  private val trial=gm.copy(clues=mapOf(clue.id to clue),worldFacts=mapOf(marker.id to marker))
  @Test fun pausedThreadCanBeResolvedWithEvidenceAndSurvivesSave(){
    val r=AgencyResolution.project(initial,gm,after,trial,MotorIntent("free_action","Investigo o aviso"),packet)
    assertTrue(r.errors.isEmpty())
    assertEquals(clue.id,r.gm.civic.agency.leads.getValue(lead.id).resolutionClue)
    assertTrue(r.game.worldNews.any{it.contains(clue.title)})
    val restored=requireNotNull(GmPrivateSnapshotCodec.decode(GmPrivateSnapshotCodec.encode(r.gm)))
    assertEquals(clue.id,restored.civic.agency.leads.getValue(lead.id).resolutionClue)
    assertFalse(AgencyResolution.project(r.game,r.gm,r.game.copy(worldElapsedMinutes=210),r.gm,MotorIntent("free_action","Investigo o aviso"),packet).errors.isEmpty())
    assertEquals(initial.kid,r.game.kid)
  }
  @Test fun arbitraryActionOrUnrevealedEvidenceCannotCloseThread(){
    val r=AgencyResolution.project(initial,gm,after,trial,MotorIntent("free_action","Leio um livro"),packet)
    assertTrue(r.errors.isNotEmpty());assertEquals(initial,r.game);assertEquals(gm,r.gm)
    val noEvidence=AgencyResolution.project(initial,gm,after.copy(revealed=initial.revealed),trial,MotorIntent("free_action","Investigo o aviso"),packet)
    assertTrue(noEvidence.errors.isNotEmpty())
  }
  @Test fun rejectedResolutionRollsBackWorldRuntime(){
    val r=WorldRuntime.project(initial,gm,after,trial,MotorIntent("free_action","Leio por 5 minutos"),packet)
    assertTrue(r.errors.isNotEmpty());assertEquals(initial,r.game);assertEquals(gm,r.gm)
  }
}
