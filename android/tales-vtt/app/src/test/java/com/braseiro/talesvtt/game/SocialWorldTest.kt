package com.braseiro.talesvtt.game
import org.junit.Test
import org.junit.Assert.*

class SocialWorldTest {
  @Test fun privateCognitionRoundTrip() {
    val privateMarker="GM_PRIVATE_MEMORY_8F42"
    val mind=NpcMind(trust=65,known=mapOf("clue" to 85),memories=listOf(privateMarker))
    val social=SocialWorldState(mapOf("a" to mind),mapOf("clue" to SocialFact("clue","Luzes","Escola",60,setOf("b"))))
    assertEquals(social,requireNotNull(GmPrivateSnapshotCodec.decode(GmPrivateSnapshotCodec.encode(GmPrivateState(social=social)))).social)
    val gm=GmPrivateState(npcs=mapOf("a" to PrivateNpc("a","Karin",location="Escola")),social=social)
    val before=GameState()
    val projected=SocialWorld.project(before,gm,before.copy(worldElapsedMinutes=60),gm,MotorIntent("world_beat",""),MotorPacket(actions=listOf(MotorAction.Narration("Uma hora passou."))))
    assertTrue(projected.gm.social.minds.getValue("a").memories.contains(privateMarker))
    assertFalse(GameSnapshotCodec.encode(projected.game).contains(privateMarker))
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
  @Test fun rumorRequiresCoLocationAndDoesNotAutomaticallyBecomePublic() {
    val a=NpcDirectoryEntry(id="a",name="Karin",sociability=100)
    val b=NpcDirectoryEntry(id="b",name="Lars")
    val c=NpcDirectoryEntry(id="c",name="Marta")
    val before=GameState(npcDirectory=listOf(a,b,c).associateBy{it.id})
    val fact=SocialFact("clue","Luzes","Escola",0,setOf("a"))
    val gm=GmPrivateState(npcs=mapOf("a" to PrivateNpc("a","Karin",location="Escola"),"b" to PrivateNpc("b","Lars",location="Escola"),"c" to PrivateNpc("c","Marta",location="Casa")),social=SocialWorldState(mapOf("a" to NpcMind(known=mapOf("clue" to 100))),mapOf("clue" to fact)))
    val projected=SocialWorld.project(before,gm,before.copy(worldElapsedMinutes=60),gm,MotorIntent("world_beat",""),MotorPacket(actions=listOf(MotorAction.Narration("Uma hora passou."))))
    assertEquals(85,projected.gm.social.minds.getValue("b").known.getValue("clue"))
    assertFalse(projected.gm.social.minds.getValue("c").known.containsKey("clue"))
    assertTrue(projected.game.worldRumors.isEmpty())
  }
  @Test fun noTimeNoCognitionMutation() {
    val s=GameState()
    val gm=GmPrivateState(npcs=mapOf("a" to PrivateNpc("a","Karin")))
    assertEquals(gm,SocialWorld.project(s,gm,s,gm,MotorIntent("gm_question",""),MotorPacket(actions=listOf(MotorAction.Narration("Resposta")))).gm)
  }
}
