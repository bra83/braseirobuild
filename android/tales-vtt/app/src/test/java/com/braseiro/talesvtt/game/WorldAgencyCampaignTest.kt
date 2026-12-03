package com.braseiro.talesvtt.game

import org.junit.Assert.*
import org.junit.Test

class WorldAgencyCampaignTest {
  @Test fun normalTurnsProduceIndependentMysteryAndPreserveContinuity(){
    val a=NpcDirectoryEntry(id="a",name="Karin",sociability=100)
    val b=NpcDirectoryEntry(id="b",name="Eva",sociability=100)
    var s=GameState(scene=SceneState(time="08:00",location="Escola",presentNpcs=listOf(SceneNpc("a","Karin"),SceneNpc("b","Eva"))),
      npcDirectory=mapOf("a" to a,"b" to b))
    var gm=GmPrivateState(npcs=mapOf("a" to PrivateNpc("a","Karin",location="Escola"),"b" to PrivateNpc("b","Eva",location="Escola")))
    val originalKid=s.kid
    val originalGroup=s.group
    fun turn(minutes:Int){
      val text="Você continua lendo."
      val packet=MotorPacket(actions=listOf(MotorAction.Narration(text)))
      val after=s.copy(scene=s.scene.copy(narrative=listOf(text)))
      val p=WorldRuntime.project(s,gm,after,gm,MotorIntent("free_action","Leio por "+minutes+" minutos"),packet)
      val rendered=WorldNarrativeBridge.render(s,p.game,packet)
      s=SessionJournal.commit(s,rendered.game,rendered.packet)
      gm=p.gm
    }
    turn(10);assertTrue(gm.civic.agency.leads.isEmpty())
    turn(10);assertEquals(1,gm.civic.agency.leads.size)
    assertTrue(s.scene.narrative.single().contains("aviso sem assinatura"))
    assertTrue(s.narrativeJournal.last().prose.contains("aviso sem assinatura"))
    val key=gm.civic.agency.leads.keys.single()
    assertEquals(100,gm.social.minds.getValue("b").known[key])
    val beforeSave=s
    s=requireNotNull(GameSnapshotCodec.decode(GameSnapshotCodec.encode(s)))
    gm=requireNotNull(GmPrivateSnapshotCodec.decode(GmPrivateSnapshotCodec.encode(gm)))
    assertEquals(beforeSave.worldNews,s.worldNews)
    turn(60);assertEquals(1,gm.civic.agency.leads.getValue(key).stage)
    assertTrue(gm.civic.occurrences.containsKey(key+":followup"))
    turn(120);assertEquals(2,gm.civic.agency.leads.getValue(key).stage)
    assertTrue(gm.civic.occurrences.containsKey(key+":closed"))
    assertEquals(originalKid,s.kid);assertEquals(originalGroup,s.group)
  }
  @Test fun privateOffSceneDiscoveryDoesNotLeakAndCanBeSharedLater(){
    val a=NpcDirectoryEntry(id="a",name="Karin",sociability=100)
    val b=NpcDirectoryEntry(id="b",name="Eva",sociability=100)
    val s=GameState(scene=SceneState(time="08:00",location="Casa"),npcDirectory=mapOf("a" to a,"b" to b))
    val gm=GmPrivateState(npcs=mapOf("a" to PrivateNpc("a","Karin",location="Escola"),"b" to PrivateNpc("b","Eva",location="Escola")))
    val packet=MotorPacket(actions=listOf(MotorAction.Narration("O tempo passa.")))
    val p=WorldRuntime.project(s,gm,s,gm,MotorIntent("free_action","Leio por 20 minutos"),packet)
    assertEquals(1,p.gm.civic.agency.leads.size);assertTrue(p.game.worldNews.isEmpty());assertTrue(p.game.worldRumors.isEmpty())
    val arrival=p.game.copy(scene=p.game.scene.copy(location="Escola",presentNpcs=listOf(SceneNpc("a","Karin"))))
    val q=WorldRuntime.project(p.game,p.gm,arrival,p.gm,MotorIntent("travel_request","Viajo por 30 minutos"),packet)
    assertTrue(q.game.worldRumors.any{it.contains("aviso sem assinatura")})
  }
}
