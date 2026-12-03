package com.braseiro.talesvtt.game
import org.junit.Assert.*
import org.junit.Test

class WorldOccurrencesTest {
  @Test fun expiredThreatIsDurablePrivateAndUnique() {
    val before=GameState()
    val gm=GmPrivateState(countdowns=mapOf("x" to PrivateCountdown("x","Ameaça",2,2,"PRIVATE_CONSEQUENCE_A91")))
    val after=before.copy(worldElapsedMinutes=60)
    val out=WorldOccurrences.project(before,gm,after,gm,true)
    assertEquals(1,out.gm.civic.occurrences.size)
    assertTrue(out.game.worldNews.isEmpty())
    assertFalse(GameSnapshotCodec.encode(out.game).contains("PRIVATE_CONSEQUENCE_A91"))
    val loaded=requireNotNull(GmPrivateSnapshotCodec.decode(GmPrivateSnapshotCodec.encode(out.gm)))
    val again=WorldOccurrences.project(out.game,loaded,out.game.copy(worldElapsedMinutes=120),loaded,true)
    assertEquals(out.gm.civic.occurrences,again.gm.civic.occurrences)
  }
  @Test fun pressureCreatesOptionalLeadAndRequiresObservation() {
    val site=CivicSite(id="school",name="Escola",location="Escola",capacity=10)
    val before=GameState(civicSites=mapOf(site.id to site))
    val after=before.copy(worldElapsedMinutes=60,civicSites=mapOf(site.id to site.copy(workload=10)),scene=before.scene.copy(location="Casa"))
    val gm=GmPrivateState()
    val remote=WorldOccurrences.project(before,gm,after,gm,true)
    assertEquals(1,remote.gm.civic.occurrences.size)
    assertTrue(remote.game.worldNews.isEmpty())
    val seen=WorldOccurrences.project(remote.game,remote.gm,remote.game.copy(worldElapsedMinutes=65,scene=remote.game.scene.copy(location="Escola")),remote.gm,true)
    assertEquals(1,seen.game.worldNews.size)
    assertEquals(seen.game.worldNews,requireNotNull(GameSnapshotCodec.decode(GameSnapshotCodec.encode(seen.game))).worldNews)
  }
  @Test fun localEconomyDoesNotSpendPlayerResources() {
    val npc=NpcDirectoryEntry(id="a",name="Karin",schedule="08:00-17:00 | Escola")
    val site=CivicSite(id="school",name="Escola",location="Escola",members=setOf("a"),budgetCents=1000,serviceFeeCents=200,stipendCents=100)
    val before=GameState(scene=SceneState(time="08:00"),npcDirectory=mapOf("a" to npc),civicSites=mapOf(site.id to site))
    val gm=GmPrivateState(npcs=mapOf("a" to PrivateNpc("a","Karin",location="Escola")))
    val out=CivicWorld.project(before,gm,before.copy(worldElapsedMinutes=60,scene=before.scene.copy(time="09:00")),gm)
    assertEquals(1100L,out.game.civicSites.getValue(site.id).budgetCents)
    assertEquals(100L,out.gm.civic.npcMoney.getValue("a"))
    assertEquals(before.kid,out.game.kid)
  }
}
