package com.braseiro.talesvtt.game

import org.junit.Assert.*
import org.junit.Test

class NpcDirectoryTest {
  @Test fun directoryAndPublicArchiveSurviveSave() {
    val n=NpcDirectoryEntry(name="Karin",role="Bibliotecária",routine="Escola pela manhã",notes="Conhecida do grupo")
    val before=GameState(npcDirectory=mapOf(n.id to n),worldArchive=listOf("Um mistério anterior | com símbolos ~"))
    val after=requireNotNull(GameSnapshotCodec.decode(GameSnapshotCodec.encode(before)))
    assertEquals(n,after.npcDirectory[n.id])
    assertEquals(before.worldArchive,after.worldArchive)
  }
  @Test fun onlyPresentNpcIsObserved() {
    val s=GameState(scene=SceneState(location="Escola",presentNpcs=listOf(SceneNpc("known","Karin"))))
    val known=NpcDirectoryEntry.observe(s)
    assertEquals(setOf("known"),known.keys)
    assertEquals("Escola",known.getValue("known").lastSeen)
    assertEquals("",known.getValue("known").description)
  }
  @Test fun rejectsBlankName() {
    assertTrue(runCatching { NpcDirectoryEntry(name="  ").validate() }.isFailure)
  }
}
