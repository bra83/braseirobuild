package com.braseiro.talesvtt.game

import org.junit.Assert.*
import org.junit.Test

class NpcDeletionTest {
  @Test fun batchDeletesLiveReferencesAndPreservesHistory(){
    val a=NpcDirectoryEntry(id="a",name="Eva")
    val b=NpcDirectoryEntry(id="b",name="Karin")
    val c=NpcDirectoryEntry(id="c",name="Lasse")
    val lead=AgencyLead("thread","a","Escola",0,60)
    val site=CivicSite(id="site",name="Escola",location="Escola",members=setOf("a","b","c"))
    val s=GameState(npcDirectory=listOf(a,b,c).associateBy{it.id},npcPortraits=mapOf("a" to "image","c" to "image"),
      civicSites=mapOf(site.id to site),scene=SceneState(presentNpcs=listOf(SceneNpc("a","Eva"),SceneNpc("b","Karin"),SceneNpc("c","Lasse"))),
      worldNews=listOf("Eva esteve aqui."))
    val gm=GmPrivateState(npcs=listOf(a,b,c).associate{it.id to PrivateNpc(it.id,it.name)},social=SocialWorldState(minds=mapOf("a" to NpcMind(),"c" to NpcMind())),
      civic=CivicPrivate(npcMoney=mapOf("a" to 10L,"c" to 5L),agency=AgencyState(leads=mapOf(lead.id to lead),cooldowns=mapOf("a" to 30L))))
    val r=NpcDeletion.delete(s,gm,setOf("a","b"))
    assertEquals(setOf("c"),r.game.npcDirectory.keys)
    assertEquals(setOf("c"),r.gm.npcs.keys)
    assertEquals(setOf("c"),r.game.npcPortraits.keys)
    assertEquals(setOf("c"),r.game.civicSites.getValue("site").members)
    assertEquals(listOf(SceneNpc("c","Lasse")),r.game.scene.presentNpcs)
    assertEquals(setOf("c"),r.gm.social.minds.keys)
    assertTrue(r.gm.civic.agency.leads.isEmpty())
    assertTrue(r.gm.civic.agency.cooldowns.isEmpty())
    assertEquals(setOf("c"),r.gm.civic.npcMoney.keys)
    assertEquals(s.worldNews,r.game.worldNews);assertEquals(s.kid,r.game.kid);assertEquals(s.group,r.game.group)
    val restored=requireNotNull(GameSnapshotCodec.decode(GameSnapshotCodec.encode(r.game)))
    assertTrue(NpcDeletion.isDeleted(restored,"another-id","Eva"))
    assertTrue(NpcDeletion.isDeleted(restored,"b","Karin"))
    assertFalse(NpcDeletion.isDeleted(restored,"c","Lasse"))
    assertFalse("a" in NpcDeletion.restoreMarkers(restored,listOf(a)))
  }
}
