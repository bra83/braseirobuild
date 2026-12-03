package com.braseiro.talesvtt.game
import org.junit.Test
import org.junit.Assert.*

class SocialWorldTest {
  @Test fun privateCognitionRoundTrip() {
    val mind=NpcMind(trust=65,known=mapOf("clue" to 85),memories=listOf("Contato"))
    val social=SocialWorldState(mapOf("a" to mind),mapOf("clue" to SocialFact("clue","Luzes","Escola",60,setOf("b"))))
    assertEquals(social,requireNotNull(GmPrivateSnapshotCodec.decode(GmPrivateSnapshotCodec.encode(GmPrivateState(social=social)))).social)
    assertFalse(GameSnapshotCodec.encode(GameState()).contains("Contato"))
  }
  @Test fun offsceneGoalAccruesEffortNotReward() {
    val n=NpcDirectoryEntry(id="a",name="Karin",goal="Organizar livros",goalLocation="Escola",goalMinutes=60)
    val gm=GmPrivateState(npcs=mapOf("a" to PrivateNpc("a","Karin",location="Escola")))
    val before=GameState(npcDirectory=mapOf("a" to n))
    val after=before.copy(worldElapsedMinutes=60)
    val result=SocialWorld.project(before,gm,after,gm,MotorIntent("world_beat",""),MotorPacket(actions=listOf(MotorAction.Narration("Uma hora passou."))))
    assertEquals(60,result.gm.social.minds.getValue("a").goalMinutes)
    assertTrue(result.game.worldRumors.isEmpty())
    assertEquals(before.kid,result.game.kid)
  }
  @Test fun noTimeNoCognitionMutation() {
    val s=GameState()
    val gm=GmPrivateState(npcs=mapOf("a" to PrivateNpc("a","Karin")))
    assertEquals(gm,SocialWorld.project(s,gm,s,gm,MotorIntent("gm_question",""),MotorPacket(actions=listOf(MotorAction.Narration("Resposta")))).gm)
  }
}
