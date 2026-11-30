package com.braseiro.talesvtt.game

import org.junit.Assert.*
import org.junit.Test

class HumanMasterTurnTest {
  @Test fun controlChatAndCastRoundTrip() {
    val s=GameState()
    val modified=s.copy(group=s.group.copy(members=s.group.members.map { it.copy(control=CharacterControl.CURATED) }),
      masterChat=listOf(MasterChatEntry("Posso entrar?","Você pode tentar.")), actionDraft="Examino a porta",
      companionProposals=listOf(CompanionProposal(s.kid.name,"Olhar o portão")),
      narrativeJournal=listOf(NarrativeBeat(s.kid.name,"Olhar",s.scene.location,"Você vê a cerca.")),
      scene=s.scene.copy(presentNpcs=listOf(SceneNpc("n1","Eva")),observation="A porta está fechada."))
    val restored=GameSnapshotCodec.decode(GameSnapshotCodec.encode(modified))!!
    assertEquals(CharacterControl.CURATED,HumanMasterTurn.control(restored))
    assertEquals(modified.masterChat,restored.masterChat)
    assertEquals(modified.companionProposals,restored.companionProposals)
    assertEquals(modified.scene.presentNpcs,restored.scene.presentNpcs)
    assertEquals(modified.narrativeJournal,restored.narrativeJournal)
    assertEquals(modified.actionDraft,restored.actionDraft)
    assertEquals(s.kid,restored.kid)
    assertEquals(s.activeTest,restored.activeTest)
  }
  @Test fun consultationAndSpeechAreSeparate() {
    assertTrue(HumanMasterTurn.readOnly("Posso abrir a porta?"))
    assertTrue(HumanMasterTurn.readOnly("Mestre, qual é a regra?"))
    assertFalse(HumanMasterTurn.readOnly("Pergunto a Anita onde ela estava."))
    assertFalse(HumanMasterTurn.readOnly("Investigo a fechadura."))
  }
  @Test fun choicesNeverTargetSelfOrAbsentNpc() {
    val items=listOf(SceneChoice("Conversar","Falar com Lasse"),SceneChoice("Perguntar","Perguntar a Eva"),SceneChoice("Investigar","Examinar a cerca"))
    assertEquals(listOf(items.last()),HumanMasterTurn.choices(items,"Lasse Svensson",listOf("Eva")))
  }
  @Test fun nominalAddress() {
    assertEquals("Lasse, você ouve um rádio.",HumanMasterTurn.prose("Você ouve um rádio.","Lasse Svensson",false))
  }
  @Test(expected=IllegalArgumentException::class) fun ordinarySearchCannotTeleport() {
    HumanMasterTurn.prepare(GameState(),GmPrivateState(),MotorIntent("free_action","Examino a cerca"),MotorPacket(actions=listOf(MotorAction.WorldPatch(location="Outro local"))))
  }
  @Test(expected=IllegalArgumentException::class) fun openingCannotForceTest() {
    HumanMasterTurn.prepare(GameState(),GmPrivateState(),MotorIntent("adventure_start"),MotorPacket(actions=listOf(MotorAction.TestRequest("Investigação",1,"Buscar"))))
  }
  @Test fun castClearsOnMovementButMemoryRemains() {
    val s=GameState().let { it.copy(scene=it.scene.copy(presentNpcs=listOf(SceneNpc("eva","Eva"))),revealed=it.revealed.copy(locations=setOf("Biblioteca"))) }
    val gm=GmPrivateState(npcs=mapOf("eva" to PrivateNpc("eva","Eva",location=s.scene.location)))
    val packet=MotorPacket(actions=listOf(MotorAction.WorldPatch(location="Biblioteca")))
    val checked=HumanMasterTurn.prepare(s,gm,MotorIntent("travel_request","Vou à biblioteca"),packet)
    val out=MotorBarbaraFirewall.apply(s,gm,checked)
    assertEquals("Biblioteca",out.gameState.scene.location)
    assertTrue(out.gameState.scene.presentNpcs.isEmpty())
    assertEquals(gm,out.privateState)
  }
  @Test fun curatedProposalDoesNotExecuteAction() {
    val s=GameState().let { it.copy(group=it.group.copy(members=it.group.members.map { m -> m.copy(control=CharacterControl.CURATED) })) }
    val p=MotorPacket(actions=listOf(MotorAction.CompanionSuggestion(s.kid.name,"Examinar o portão")))
    val out=MotorBarbaraFirewall.apply(s,GmPrivateState(),p)
    assertEquals(s.scene,out.gameState.scene)
    assertEquals(s.kid,out.gameState.kid)
    assertNull(out.gameState.activeTest)
    assertEquals("Examinar o portão",out.gameState.companionProposals.single().action)
  }
  @Test fun gmChatCannotChangeFictionOrPendingTest() {
    val s=GameState()
    val before=s.copy(activeTest=s.kid.testForSkill("Ouvir","Investigação",1))
    val after=HumanMasterTurn.consultation(before,"gm_question","Posso fazer isso?","Você pode tentar após resolver o teste.")
    assertEquals(before,after.copy(masterChat=before.masterChat))
  }
  @Test fun explicitHiddenSearchRequiresCanonicalTrouble() {
    assertEquals("Investigação",HumanMasterTurn.mandatoryTrouble(MotorIntent("free_action","Tento ouvir alguém escondido.")))
    assertNull(HumanMasterTurn.mandatoryTrouble(MotorIntent("free_action","Abro a mochila.")))
    val s=GameState()
    val p=MotorPacket(actions=listOf(MotorAction.Narration("Você se aproxima."),MotorAction.PresentNpcs(emptyList()),MotorAction.TestRequest("Investigação",1,"Ouvir")))
    val checked=HumanMasterTurn.prepare(s,GmPrivateState(),MotorIntent("free_action","Tento ouvir alguém escondido."),p)
    val result=MotorBarbaraFirewall.apply(s,GmPrivateState(),checked)
    assertNotNull(result.gameState.activeTest)
    assertNull(result.gameState.testResolution)
    assertEquals(s.scene.location,result.gameState.scene.location)
  }
  @Test fun portraitLedgerSurvivesNpcDepartureAndBackup() {
    val s=GameState().let { it.copy(scene=it.scene.copy(presentNpcs=listOf(SceneNpc("n1","Eva"))),npcPortraits=mapOf("n1" to "portrait")) }
    val departed=TalesReducer.reduce(s,GameEvent.GmWorldPatch(location="Biblioteca"))
    assertTrue(departed.scene.presentNpcs.isEmpty())
    assertEquals(s.npcPortraits,departed.npcPortraits)
    val restored=com.braseiro.talesvtt.data.CampaignBackupCodec.decode(com.braseiro.talesvtt.data.CampaignBackupCodec.encode(departed,GmPrivateState()))
    assertEquals(s.npcPortraits,restored.game.npcPortraits)
  }
  @Test fun directNpcDialogueIsAcceptedForPresentNpc() {
    val s=GameState()
    val gm=GmPrivateState(npcs=mapOf("eva" to PrivateNpc("eva","Eva",location=s.scene.location)))
    val line="Lasse, você ouve.\\nEva: — O rádio quebrou.".replace("\\n","\n")
    val packet=MotorPacket(actions=listOf(MotorAction.Narration(line),MotorAction.PresentNpcs(listOf("eva"))))
    val out=MotorBarbaraFirewall.apply(s,gm,HumanMasterTurn.prepare(s,gm,MotorIntent("free_action","Pergunto a Eva pelo rádio"),packet))
    assertEquals(line,out.gameState.scene.narrative.single())
    assertEquals(listOf(SceneNpc("eva","Eva")),out.gameState.scene.presentNpcs)
  }
  @Test fun approvedCuratedActionCanMove() {
    assertTrue(HumanMasterTurn.movement(MotorIntent("curated_approved","Vou à biblioteca.")))
  }
}
