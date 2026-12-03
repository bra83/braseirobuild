package com.braseiro.talesvtt.game
import com.braseiro.talesvtt.life.*
import org.junit.Assert.*
import org.junit.Test

class WorldContinuityIntegrationTest {
  @Test fun entireDayProcessesImportedAgendaAndPreservesHero() {
    val npc=AdventureNpc("eva","Eva",schedule=listOf(NpcScheduleEntry("08:00-17:00","school"),NpcScheduleEntry("17:00-08:00","home")))
    val pkg=AdventurePackage("braseiro.adventure/v1","a1","tales-kids","loop","Teste",start=AdventureStart("school"),story=AdventureStory("Mistério"),locations=listOf(AdventureLocation("school","Escola"),AdventureLocation("home","Casa")),npcs=listOf(npc))
    val s=GameState(scene=SceneState(time="10:00",location="Escola"))
    val gm=GmPrivateState(npcs=mapOf("eva" to PrivateNpc("eva","Eva",location="home")),countdowns=mapOf("x" to PrivateCountdown("x","Ameaça",0,2,"Fato privado XYZ")))
    val packet=MotorPacket(actions=listOf(MotorAction.Narration("Intervalo")))
    val out=WorldRuntime.project(s,gm,s,gm,MotorIntent("inter_session","1440 minutos"),packet,pkg,false)
    assertEquals(2,out.game.worldDay)
    assertEquals("10:00",out.game.scene.time)
    assertEquals("school",out.gm.npcs.getValue("eva").location)
    assertEquals(s.kid,out.game.kid)
    assertEquals(2,out.gm.countdowns.getValue("x").stage)
    assertTrue("threat:x" in out.gm.civic.occurrences)
    assertFalse(GameSnapshotCodec.encode(out.game).contains("Fato privado XYZ"))
    val reloaded=requireNotNull(GameSnapshotCodec.decode(GameSnapshotCodec.encode(out.game)))
    val privateReloaded=requireNotNull(GmPrivateSnapshotCodec.decode(GmPrivateSnapshotCodec.encode(out.gm)))
    val next=WorldRuntime.project(reloaded,privateReloaded,reloaded,privateReloaded,MotorIntent("inter_session","60 minutos"),packet,pkg,false)
    assertEquals(1500L,next.game.worldElapsedMinutes)
    assertEquals(1,next.gm.civic.occurrences.values.count{it.kind=="threat"})
  }
  @Test fun publicEditPreservesPrivateIdentityAndDoesNotTeleport() {
    val n=NpcDirectoryEntry(id="local-npc-a",name="Eva",residence="Casa",schedule="08:00-17:00 | Escola")
    val existing=PrivateNpc(n.id,n.name,description="PRIVATE_MARK_981",location="Laboratório",status="detida")
    val edited=NpcDirectoryEntry.mergePrivate(n.copy(notes="Anotação"),existing,"09:00")
    assertEquals(existing,edited)
    val archived=NpcDirectoryEntry.mergePrivate(n.copy(archived=true),existing,"09:00")
    assertEquals("Laboratório",archived.location)
    assertEquals("archived",archived.status)
  }
  @Test fun sameTimeReplayPreviewIsDeterministic() {
    val s=GameState(scene=SceneState(time="23:58"))
    val gm=GmPrivateState()
    val p=MotorPacket(actions=listOf(MotorAction.Narration("O tempo passa.")))
    val i=MotorIntent("free_action","Investigo por 4 minutos")
    assertEquals(WorldRuntime.project(s,gm,s,gm,i,p),WorldRuntime.project(s,gm,s,gm,i,p))
    assertEquals(2,WorldRuntime.project(s,gm,s,gm,i,p).game.worldDay)
  }
}
