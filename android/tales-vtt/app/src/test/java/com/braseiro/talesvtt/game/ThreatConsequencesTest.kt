package com.braseiro.talesvtt.game

import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject

class ThreatConsequencesTest {
  private val c=PrivateCountdown("x","Ameaça",0,1,"PRIVATE_CAUSE_914")
  private fun fact(kind:String,target:String,amount:Int=0)=PrivateWorldFact("effect-x",ThreatConsequences.SUBJECT,
    JSONObject().put("threat","x").put("kind",kind).put("target",target).put("amount",amount).toString(),"world")
  private val packet=MotorPacket(actions=listOf(MotorAction.Narration("O tempo passa.")))
  @Test fun deadlineChangesNpcAndRemovesTokenWithoutDisclosingCause(){
    val n=NpcDirectoryEntry(id="a",name="Eva")
    val s=GameState(scene=SceneState(location="Escola",time="08:00",presentNpcs=listOf(SceneNpc("a","Eva"))),npcDirectory=mapOf("a" to n))
    val f=fact("npc_unavailable","a")
    val gm=GmPrivateState(npcs=mapOf("a" to PrivateNpc("a","Eva",location="Escola")),countdowns=mapOf(c.id to c),
      worldFacts=mapOf(f.id to f),civic=CivicPrivate(timers=mapOf("x" to ThreatTimer("x",60,60))))
    val r=WorldRuntime.project(s,gm,s,gm,MotorIntent("free_action","Leio por 60 minutos"),packet)
    assertTrue(r.errors.isEmpty())
    assertEquals("unavailable",r.gm.npcs.getValue("a").status)
    assertTrue(r.game.scene.presentNpcs.isEmpty())
    assertTrue(r.game.worldNews.any{it.contains("Eva")})
    assertFalse(GameSnapshotCodec.encode(r.game).contains("PRIVATE_CAUSE_914"))
    val privateReloaded=requireNotNull(GmPrivateSnapshotCodec.decode(GmPrivateSnapshotCodec.encode(r.gm)))
    val again=WorldRuntime.project(r.game,privateReloaded,r.game,privateReloaded,MotorIntent("free_action","Leio por 60 minutos"),packet)
    assertEquals(r.gm.civic.occurrences.getValue("threat:x"),again.gm.civic.occurrences.getValue("threat:x"))
    assertEquals(s.kid,again.game.kid)
  }
  @Test fun resourceLossAppliesOnceAndCanBeObservedLater(){
    val site=CivicSite(id="shop",name="Loja",location="Loja",reserve=10)
    val s=GameState(scene=SceneState(location="Casa",time="08:00"),civicSites=mapOf(site.id to site))
    val f=fact("site_supply_loss","shop",4)
    val gm=GmPrivateState(countdowns=mapOf(c.id to c),worldFacts=mapOf(f.id to f),civic=CivicPrivate(timers=mapOf("x" to ThreatTimer("x",60,60))))
    val r=WorldRuntime.project(s,gm,s,gm,MotorIntent("free_action","Leio por 60 minutos"),packet)
    assertEquals(6,r.game.civicSites.getValue("shop").reserve)
    assertTrue(r.game.worldNews.isEmpty())
    val visited=r.game.copy(scene=r.game.scene.copy(location="Loja"))
    val q=WorldRuntime.project(r.game,r.gm,visited,r.gm,MotorIntent("travel_request","Viajo por 5 minutos"),packet)
    assertEquals(6,q.game.civicSites.getValue("shop").reserve)
    assertTrue(q.game.worldNews.any{it.contains("falta de material")})
  }
  @Test fun invalidOrLateConfigurationCannotCommit(){
    val s=GameState()
    val f=fact("npc_unavailable","missing")
    val gm=GmPrivateState(countdowns=mapOf(c.id to c))
    val p=packet.copy(actions=packet.actions+MotorAction.SecretWorldFactUpsert(f))
    val r=WorldRuntime.project(s,gm,s,gm.copy(worldFacts=mapOf(f.id to f)),MotorIntent("free_action","Leio por 5 minutos"),p)
    assertTrue(r.errors.isNotEmpty());assertEquals(s,r.game);assertEquals(gm,r.gm)
  }
}
