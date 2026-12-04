package com.braseiro.talesvtt.game

import com.braseiro.talesvtt.data.KidJsonCodec
import org.junit.Assert.*
import org.junit.Test

class GroupRosterTest {
  @Test fun allFourSheetsSupplyIndependentPortraitsAndRealRelationships(){
    val names=listOf("Dustin","Eddie","Steve","Max")
    // Use the valid character factory, with distinct portraits and explicit relationships.
    val kids=names.mapIndexed{i,name->RandomKidFactory.create().copy(name=name,
      portraitImageBase64=null,portraitAssetKey="portrait-"+name,
      relationships=listOf(KidRelationship(names[(i+1)%4],"confia em"))) }
    val members=kids.map{GroupMemberState(it.name,"antigo","kid_portrait_01")}
    val sheets=kids.associate{it.name to KidJsonCodec.encode(RulesProfile.TALES_KIDS,it)}
    var s=GameState(kid=kids.first(),group=GroupState(members=members),characterSheets=sheets)
    fun verify(){
      val v=GroupRoster.view(s)
      assertEquals(names,v.entries.map{it.member.name})
      assertEquals(kids.map{it.portraitAssetKey},v.entries.map{it.portraitAsset})
      assertEquals(kids.map{it.archetype},v.entries.map{it.archetype})
      assertEquals(4,v.relationships.size)
      assertTrue(v.relationships.all{it.left in names&&it.right in names})
      assertFalse(v.relationships.any{it.left=="Lasse"||it.right=="Anita"})
    }
    verify()
    s=s.copy(kid=kids.last())
    verify()
    s=requireNotNull(GameSnapshotCodec.decode(GameSnapshotCodec.encode(GroupRoster.synchronize(s))))
    verify()
  }
  @Test fun missingOrMismatchedSheetNeverBorrowsPortraitOrDefaultRelationship(){
    val a=RandomKidFactory.create().copy(name="Dustin",relationships=listOf(KidRelationship("Lasse","amigo")))
    val wrong=RandomKidFactory.create().copy(name="Wrong")
    val s=GameState(kid=a,group=GroupState(members=listOf(GroupMemberState("Dustin",a.archetype,a.portraitAssetKey),
      GroupMemberState("Max","Rocker","kid_portrait_04"))),characterSheets=mapOf("Max" to KidJsonCodec.encode(RulesProfile.TALES_KIDS,wrong)))
    val v=GroupRoster.view(s)
    assertNull(v.entries.last().sheet)
    assertNull(v.entries.last().portraitImage)
    assertTrue(v.relationships.isEmpty())
    assertTrue(GroupRoster.synchronize(s).group.relationships.isEmpty())
  }
}
