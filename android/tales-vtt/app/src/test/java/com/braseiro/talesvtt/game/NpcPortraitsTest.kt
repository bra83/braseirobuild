package com.braseiro.talesvtt.game
import org.junit.Assert.*
import org.junit.Test

class NpcPortraitsTest {
  @Test fun legacySceneIdCanUseKnownPhotoWithoutInventingPresence(){
    val profile=NpcDirectoryEntry(id="local-1",name="Joyce Byers")
    val s=GameState(npcDirectory=mapOf(profile.id to profile),npcPortraits=mapOf(profile.id to "photo"),scene=SceneState(presentNpcs=listOf(SceneNpc("gm-1","Joyce Byers"),SceneNpc("gm-2","Hopper"))))
    assertEquals(mapOf("gm-1" to "photo"),NpcPortraits.forScene(s))
    val restored=requireNotNull(GameSnapshotCodec.decode(GameSnapshotCodec.encode(s)))
    assertEquals(NpcPortraits.forScene(s),NpcPortraits.forScene(restored))
    assertTrue(NpcPortraits.forScene(s.copy(scene=s.scene.copy(presentNpcs=emptyList()))).isEmpty())
  }
  @Test fun exactIdWinsAndAmbiguousLegacyPortraitIsNotGuessed(){
    val a=NpcDirectoryEntry(id="a",name="Eva")
    val b=NpcDirectoryEntry(id="b",name="Eva")
    val s=GameState(npcDirectory=mapOf("a" to a,"b" to b),npcPortraits=mapOf("a" to "one","b" to "two"))
    assertEquals("one",NpcPortraits.resolve(s,"a","Eva"))
    assertNull(NpcPortraits.resolve(s,"c","Eva"))
    assertNull(NpcPortraits.resolve(s.copy(deletedNpcs=mapOf("a" to "Eva")),"a","Eva"))
  }
}
