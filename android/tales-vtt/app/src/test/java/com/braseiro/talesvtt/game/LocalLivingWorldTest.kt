package com.braseiro.talesvtt.game
import org.junit.Test
import org.junit.Assert.*

class LocalLivingWorldTest {
  @Test fun midnightAndPendingTest() {
    val s=GameState(scene=SceneState(time="23:58"),worldDay=2)
    val action=MotorIntent("free_action","Investigo por 4 minutos")
    assertEquals(LocalLivingWorld.Clock(3,"00:02",4),LocalLivingWorld.forecast(s,action,true))
    assertEquals(LocalLivingWorld.Clock(2,"23:58",0),LocalLivingWorld.forecast(s,action,false))
    assertEquals(0,LocalLivingWorld.duration(s,MotorIntent("gm_question","Quanto tempo?")))
  }
  @Test fun scheduleCrossesMidnight() {
    val n=NpcDirectoryEntry(name="Karin",schedule="22:00-06:00 | Casa\n08:00-12:00 | Escola").validate()
    assertEquals("Casa",LocalLivingWorld.destination(n,"02:30"))
    assertEquals("Escola",LocalLivingWorld.destination(n,"09:00"))
    assertNull(LocalLivingWorld.destination(n,"07:00"))
    assertTrue(runCatching{n.copy(schedule="08:00-12:00 | A\n11:00-14:00 | B").validate()}.isFailure)
  }
  @Test fun batchAndSave() {
    val n=NpcDirectoryEntry(name="Karin",schedule="08:00-12:00 | Escola")
    val bytes=java.io.ByteArrayOutputStream()
    java.util.zip.ZipOutputStream(bytes).use { z ->
      z.putNextEntry(java.util.zip.ZipEntry("npc.json"))
      z.write(org.json.JSONObject().put("schema","braseiro.npc/v1").put("npc",n.toJson()).toString().toByteArray())
      z.closeEntry()
    }
    assertEquals(n,NpcBatchImport.readZip(bytes.toByteArray().inputStream()).single().first)
    val s=GameState(worldDay=3,worldElapsedMinutes=123,npcDirectory=mapOf(n.id to n))
    val restored=requireNotNull(GameSnapshotCodec.decode(GameSnapshotCodec.encode(s)))
    assertEquals(3,restored.worldDay)
    assertEquals(123L,restored.worldElapsedMinutes)
    assertEquals(n,restored.npcDirectory[n.id])
  }
}
