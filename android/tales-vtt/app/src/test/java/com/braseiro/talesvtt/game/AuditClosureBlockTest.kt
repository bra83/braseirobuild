package com.braseiro.talesvtt.game

import org.junit.Assert.*
import org.junit.Test
import com.braseiro.talesvtt.data.*
import com.braseiro.talesvtt.life.*
import com.braseiro.talesvtt.audio.NarrationSanitizer
import org.json.JSONObject
import org.json.JSONArray
import kotlin.random.Random

class AuditClosureBlockTest {
  @Test fun pendingTurnSurvivesProcessRecoveryWithoutReroll() {
    val s=GameState().let { it.copy(activeTest=it.kid.testForSkill("Pedalar","Movimentação",1),testResolution=TestResolution(listOf(6,2),1),lastPlayerAction="Pedalar até a casa") }
    val gm=GmPrivateState()
    val intent=MotorIntent("test_result",successes=1,requiredSuccesses=1,correction="preservar o resultado")
    val ticket=PendingMotorTurn.create(intent,s,gm,"inst-123")
    val restored=PendingMotorTurn.decode(ticket.encode())!!
    val state=GameSnapshotCodec.decode(GameSnapshotCodec.encode(s))!!
    assertEquals(intent,restored.intent)
    assertTrue(restored.matches(state,gm,"inst-123"))
    assertFalse(restored.matches(state,gm,"inst-456"))
    assertFalse(restored.matches(state.copy(testResolution=TestResolution(listOf(1,2),0)),gm,"inst-123"))
  }
  @Test fun duplicateRollPreservesExistingDice() {
    val s=GameState().let { it.copy(activeTest=it.kid.testForSkill("Ouvir","Investigação",1),testResolution=TestResolution(listOf(6),1)) }
    val next=TalesReducer.reduce(s,GameEvent.RollResult(listOf(1)))
    assertEquals(s.testResolution,next.testResolution)
    assertNotNull(next.lastError)
  }
  @Test fun failedTravelCannotMoveAfterTest() {
    val s=GameState().let { it.copy(lastPlayerAction="Pedalar à casa",activeTest=it.kid.testForSkill("Pedalar","Movimentação",1),testResolution=TestResolution(listOf(1),0),revealed=it.revealed.copy(locations=setOf("Casa"))) }
    val p=MotorPacket(actions=listOf(MotorAction.Narration("Você chegou."),MotorAction.WorldPatch(location="Casa"),MotorAction.PresentNpcs(emptyList())))
    assertTrue(runCatching { HumanMasterTurn.prepare(s,GmPrivateState(),MotorIntent("test_result",successes=0,requiredSuccesses=1),p) }.isFailure)
  }
  @Test fun activeAdventureBackupRoundTripAndTampering() {
    val raw="""{"schema":"braseiro.adventure/v1","id":"adv-a1","system":"tales-kids","worldId":"loop","title":"Exemplo","story":{"premise":"Uma pista estranha","background":"A escola abriga um transmissor"},"start":{"locationId":"escola"},"locations":[{"id":"escola","name":"Escola"}],"objectives":[{"id":"obj1","description":"Encontrar a pista"}],"encounters":[{"id":"enc1","locationId":"escola"}]}"""
    val pkg=(AdventurePackageValidator.parseAndValidate(raw) as AdventurePackageValidator.ValidationResult.Valid).adventurePackage
    val inst=AdventureInstance("inst-123",pkg.id,pkg.worldId,"timeline-1",1L,"escola",completedObjectiveIds=setOf("obj1"))
    val bundle=ActiveAdventureBackup(pkg,inst,WorldTimelineState(pkg.worldId,inst.timelineId,elapsedFictionalDays=3))
    val state=GameState()
    val encoded=CampaignBackupCodec.encode(state,GmPrivateState(),bundle)
    val out=CampaignBackupCodec.decode(encoded)
    assertEquals(inst,out.activeAdventure!!.instance)
    assertEquals(bundle.timeline,out.activeAdventure!!.timeline)
    assertEquals(pkg.id,out.activeAdventure!!.pkg.id)
    assertTrue(runCatching{CampaignBackupCodec.decode(JSONObject(encoded).put("active_adventure","").toString())}.isFailure)
    assertTrue(AdventureRuntimeProgress.validate(inst,pkg,MotorPacket(actions=listOf(MotorAction.ObjectiveComplete("fake")))).isNotEmpty())
    assertTrue(AdventureRuntimeProgress.validate(inst,pkg,MotorPacket(actions=listOf(MotorAction.EncounterTriggered("enc1")))).isEmpty())
  }
  @Test fun ttsPreservesOrdinaryPortugueseWords() {
    assertEquals("O mestre guarda um segredo.",NarrationSanitizer.sanitizeVisibleText("O mestre guarda um segredo."))
    assertEquals("A porta abriu.",NarrationSanitizer.sanitizeVisibleText("Narrator: [male voice] <sigh> A porta abriu."))
  }
  @Test fun nativeVariantsReachAllFiveHundredWithCapabilities() {
    val base=(0 until 100).map { MatrixManifestation("b$it",it,"social","Título","Possibilidade $it.","social","observe","TALES_KIDS") }
    val rows=JSONArray()
    repeat(500) { i -> rows.put(JSONObject().put("id","v$i").put("domain","social").put("text",base[i/5].description+" Variante "+i%5).put("requiredCapabilities",JSONArray(if(i%5==1) listOf("related_person") else emptyList<String>()))) }
    val variants=LifeManifestationVariants.decode(base,rows)
    val rng=Random(918)
    val reached=(0 until 10000).map { LifeManifestationVariants.select(variants,rng,setOf("related_person")).id }.toSet()
    assertEquals(500,reached.size)
    val solo=Random(918)
    repeat(1000) { val item=LifeManifestationVariants.select(variants,solo,emptySet()); assertTrue(item.id.removePrefix("v").toInt()%5!=1) }
  }
  @Test fun explicitEmptyListsDoNotRecreateDemoData() {
    val s=GameState().let { it.copy(routeHistory=emptyList(),group=it.group.copy(notes=emptyList(),relationships=emptyList()),kid=it.kid.copy(relationships=emptyList(),prideText="",problem="",anchorName="")) }
    val restored=GameSnapshotCodec.decode(GameSnapshotCodec.encode(s))!!
    assertEquals(s.routeHistory,restored.routeHistory)
    assertEquals(s.group,restored.group)
    assertEquals(s.kid,restored.kid)
    assertEquals(PendingMotorTurn.fingerprint(s,GmPrivateState(),null),PendingMotorTurn.fingerprint(restored,GmPrivateState(),null))
  }
}
