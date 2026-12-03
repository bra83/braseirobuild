package com.braseiro.talesvtt.game
import org.junit.Assert.*
import org.junit.Test

class AgencyStoriesTest {
  @Test fun actualServicePressureOutranksGenericMystery(){
    val npc=PrivateNpc("a","Eva",location="Escola")
    val site=CivicSite(id="s",name="Escola",location="Escola",capacity=10,workload=15)
    val s=GameState(civicSites=mapOf("s" to site),worldElapsedMinutes=20)
    val gm=GmPrivateState(npcs=mapOf("a" to npc))
    assertEquals("service_pressure",AgencyStories.choose(npc,"Escola",s,gm,emptyList())?.kind)
    val old=AgencyLead("x","a","Escola",10,70,kind="service_pressure")
    assertNotEquals("service_pressure",AgencyStories.choose(npc,"Escola",s,gm,listOf(old))?.kind)
  }
  @Test fun genericEventsDoNotRepeatInSamePlaceOnSameDay(){
    val n=PrivateNpc("a","Eva",location="Escola")
    val s=GameState(worldElapsedMinutes=300)
    val gm=GmPrivateState()
    val first=requireNotNull(AgencyStories.choose(n,"Escola",s,gm,emptyList()))
    val prev=AgencyLead("x","a","Escola",20,80,stage=2,kind=first.kind)
    val second=requireNotNull(AgencyStories.choose(n,"Escola",s,gm,listOf(prev)))
    assertNotEquals(first.kind,second.kind)
    assertNotEquals(first.fact,second.fact)
  }
  @Test fun followupIsVisibleOnlyThroughActualPresentNpc(){
    val n=NpcDirectoryEntry(id="a",name="Eva",sociability=100)
    val initial=GameState(scene=SceneState(time="08:00",location="Escola",presentNpcs=listOf(SceneNpc("a","Eva"))),npcDirectory=mapOf("a" to n))
    val gm=GmPrivateState(npcs=mapOf("a" to PrivateNpc("a","Eva",location="Escola")))
    val p=MotorPacket(actions=listOf(MotorAction.Narration("O tempo passa.")))
    val first=WorldRuntime.project(initial,gm,initial,gm,MotorIntent("free_action","Leio por 20 minutos"),p)
    val id=first.gm.civic.agency.leads.keys.single()
    val remote=first.game.copy(scene=first.game.scene.copy(location="Casa",presentNpcs=emptyList()))
    val second=WorldRuntime.project(first.game,first.gm,remote,first.gm,MotorIntent("free_action","Leio por 60 minutos"),p)
    assertEquals(1,second.gm.civic.agency.leads.getValue(id).stage)
    assertEquals(0,second.gm.civic.agency.leads.getValue(id).reportedStage)
    assertEquals(first.game.worldNews,second.game.worldNews)
    val returned=second.game.copy(scene=second.game.scene.copy(location="Escola",presentNpcs=listOf(SceneNpc("a","Eva"))))
    val third=WorldRuntime.project(second.game,second.gm,returned,second.gm,MotorIntent("travel_request","Viajo por 5 minutos"),p)
    assertEquals(1,third.gm.civic.agency.leads.getValue(id).reportedStage)
    assertTrue(third.game.worldNews.any{it.contains("segunda informação")})
  }
}
