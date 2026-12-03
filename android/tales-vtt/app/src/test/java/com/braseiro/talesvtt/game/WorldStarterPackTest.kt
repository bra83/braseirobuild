package com.braseiro.talesvtt.game
import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject
import org.json.JSONArray

class WorldStarterPackTest {
  @Test fun mixedPackWithSitesAndNpcReferences() {
    val n=NpcDirectoryEntry(id="a",name="Karin",goal="Catalogar",goalLocation="Biblioteca",goalResult="Catálogo atualizado.")
    val site=CivicSite(id="library",name="Biblioteca",location="Biblioteca",members=setOf("a"))
    val bytes=java.io.ByteArrayOutputStream()
    java.util.zip.ZipOutputStream(bytes).use{z->
      for((name,json) in listOf("npc.json" to JSONObject().put("schema","braseiro.npc/v1").put("npc",n.toJson()),"sites.json" to JSONObject().put("schema","braseiro.world-sites/v1").put("sites",JSONArray(listOf(site.json()))))){
        z.putNextEntry(java.util.zip.ZipEntry(name));z.write(json.toString().toByteArray());z.closeEntry()
      }
    }
    val pack=NpcBatchImport.readPack(bytes.toByteArray().inputStream())
    assertEquals(n,pack.npcs.single().first)
    assertEquals(site,pack.sites.single())
  }
  @Test fun authoredGoalCreatesOnePrivateOccurrence() {
    val n=NpcDirectoryEntry(id="a",name="Karin",goal="Catalogar",goalLocation="Biblioteca",goalMinutes=60,goalResult="Catálogo atualizado.")
    val s=GameState(scene=SceneState(time="08:00"),npcDirectory=mapOf("a" to n))
    val gm=GmPrivateState(npcs=mapOf("a" to PrivateNpc("a","Karin",location="Biblioteca")))
    val p=MotorPacket(actions=listOf(MotorAction.Narration("O tempo passa.")))
    val first=WorldRuntime.project(s,gm,s,gm,MotorIntent("inter_session","60 minutos"),p,null,false)
    assertEquals(1,first.gm.civic.occurrences.values.count{it.kind=="npc_activity"})
    assertTrue(first.game.worldNews.isEmpty())
    val second=WorldRuntime.project(first.game,first.gm,first.game,first.gm,MotorIntent("inter_session","60 minutos"),p,null,false)
    assertEquals(1,second.gm.civic.occurrences.values.count{it.kind=="npc_activity"})
    assertEquals(s.kid,second.game.kid)
  }
}
