package com.braseiro.talesvtt.game

import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject

/** One continuous campaign, using the actual local turn pipeline and public journal. */
class LivingWorldReleaseScenarioTest {
  @Test fun ordinaryPlayInvestigationDeadlineSaveAndReturn(){
    val eva=NpcDirectoryEntry(id="a",name="Eva",sociability=100)
    val karin=NpcDirectoryEntry(id="b",name="Karin",sociability=100)
    val site=CivicSite(id="shop",name="Loja",location="Loja",reserve=10)
    var s=GameState(scene=SceneState(time="08:00",location="Escola",presentNpcs=listOf(SceneNpc("a","Eva"),SceneNpc("b","Karin"))),
      npcDirectory=mapOf("a" to eva,"b" to karin),civicSites=mapOf(site.id to site),revealed=RevealedState(clues=emptySet()))
    val countdown=PrivateCountdown("x","Falta de material",0,1,"SECRET_CAUSE_TEST_91")
    val effect=PrivateWorldFact("effect-x",ThreatConsequences.SUBJECT,JSONObject().put("threat","x").put("kind","site_supply_loss").put("target","shop").put("amount",4).toString(),"world")
    var gm=GmPrivateState(npcs=mapOf("a" to PrivateNpc("a","Eva",location="Escola"),"b" to PrivateNpc("b","Karin",location="Escola")),
      countdowns=mapOf("x" to countdown),worldFacts=mapOf(effect.id to effect),civic=CivicPrivate(timers=mapOf("x" to ThreatTimer("x",60,60))))
    val original=s.kid;val group=s.group
    fun turn(intent:MotorIntent,packet:MotorPacket,next:GameState=s,privateNext:GmPrivateState=gm){
      val prose=packet.actions.filterIsInstance<MotorAction.Narration>().last().text
      val preview=WorldRuntime.project(s,gm,next.copy(scene=next.scene.copy(narrative=listOf(prose))),privateNext,intent,packet)
      assertTrue(preview.errors.joinToString(),preview.errors.isEmpty())
      assertFalse(preview.invalidCast)
      val rendered=WorldNarrativeBridge.render(s,preview.game,packet)
      s=SessionJournal.commit(s,rendered.game,rendered.packet);gm=preview.gm
    }
    val ordinary=MotorPacket(actions=listOf(MotorAction.Narration("Vocês leem em silêncio.")))
    turn(MotorIntent("free_action","Leio por 20 minutos"),ordinary)
    val thread=gm.civic.agency.leads.values.single()
    assertTrue(thread.offered)
    assertTrue(s.narrativeJournal.last().prose.contains("aviso sem assinatura"))
    val clue=PrivateClue("proof","Aviso de manutenção assinado","Eva apresenta a cópia assinada do aviso.","Escola")
    val mark=PrivateWorldFact(thread.id,AgencyResolution.SUBJECT,clue.id)
    val investigation=MotorPacket(actions=listOf(MotorAction.Narration("Eva apresenta a cópia assinada."),MotorAction.SecretClueAdd(clue),MotorAction.RevealClue(clue.id),MotorAction.SecretWorldFactUpsert(mark)))
    turn(MotorIntent("free_action","Investigo o aviso por 20 minutos"),investigation,s.copy(revealed=s.revealed.copy(clues=setOf(clue.title))),
      gm.copy(clues=gm.clues+(clue.id to clue),worldFacts=gm.worldFacts+(mark.id to mark)))
    assertEquals(clue.id,gm.civic.agency.leads.getValue(thread.id).resolutionClue)
    assertTrue(s.narrativeJournal.last().prose.contains(clue.title))
    turn(MotorIntent("free_action","Leio por 20 minutos"),ordinary)
    assertEquals(6,s.civicSites.getValue("shop").reserve)
    assertFalse(s.worldNews.any{it.contains("falta de material")})
    val receipt=gm.civic.occurrences.getValue("threat:x")
    s=requireNotNull(GameSnapshotCodec.decode(GameSnapshotCodec.encode(s)))
    gm=requireNotNull(GmPrivateSnapshotCodec.decode(GmPrivateSnapshotCodec.encode(gm)))
    val arrival=s.copy(scene=s.scene.copy(location="Loja",presentNpcs=emptyList()))
    turn(MotorIntent("travel_request","Viajo por 5 minutos"),MotorPacket(actions=listOf(MotorAction.Narration("Vocês chegam à loja."))),arrival)
    assertTrue(s.narrativeJournal.last().prose.contains("falta de material"))
    assertEquals(receipt.copy(discovered=true),gm.civic.occurrences.getValue("threat:x"))
    assertEquals(6,s.civicSites.getValue("shop").reserve)
    assertEquals(original,s.kid);assertEquals(group,s.group)
    assertFalse(GameSnapshotCodec.encode(s).contains("SECRET_CAUSE_TEST_91"))
    assertEquals(clue.id,gm.civic.agency.leads.getValue(thread.id).resolutionClue)
  }
}
