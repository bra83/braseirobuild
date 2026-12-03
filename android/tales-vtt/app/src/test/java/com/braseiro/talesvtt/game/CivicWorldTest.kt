package com.braseiro.talesvtt.game
import org.junit.Assert.*
import org.junit.Test

class CivicWorldTest {
  @Test fun siteDemandAndStaffing() {
    val n=NpcDirectoryEntry(id="a",name="Karin")
    val site=CivicSite(id="school",name="Escola",location="Escola",members=setOf("a"),capacity=20)
    val s=GameState(scene=SceneState(time="08:00"),npcDirectory=mapOf("a" to n),civicSites=mapOf(site.id to site))
    val gm=GmPrivateState(npcs=mapOf("a" to PrivateNpc("a","Karin",location="Escola")))
    val out=CivicWorld.project(s,gm,s.copy(scene=s.scene.copy(time="09:00"),worldElapsedMinutes=60),gm)
    val c=out.game.civicSites.getValue("school")
    assertEquals(9,c.reserve);assertEquals(1,c.workload);assertEquals(1,c.visits)
    assertEquals(s.kid,out.game.kid)
    assertEquals(c,requireNotNull(GameSnapshotCodec.decode(GameSnapshotCodec.encode(out.game))).civicSites.getValue("school"))
  }
  @Test fun countdownAdvancesAndRemainsPrivate() {
    val s=GameState(scene=SceneState(time="08:00"))
    val gm=GmPrivateState(countdowns=mapOf("x" to PrivateCountdown("x","SEGREDO_CIVIC_123",0,2,"Consequência")),civic=CivicPrivate(timers=mapOf("x" to ThreatTimer("x",60,60))))
    val out=CivicWorld.project(s,gm,s.copy(worldElapsedMinutes=120,scene=s.scene.copy(time="10:00")),gm)
    assertEquals(2,out.gm.countdowns.getValue("x").stage)
    assertTrue(out.gm.civic.timers.getValue("x").due)
    assertFalse(GameSnapshotCodec.encode(out.game).contains("SEGREDO_CIVIC_123"))
    assertEquals(out.gm.civic,requireNotNull(GmPrivateSnapshotCodec.decode(GmPrivateSnapshotCodec.encode(out.gm))).civic)
    assertEquals(out.gm,CivicWorld.project(out.game,out.gm,out.game,out.gm).gm)
  }
}
