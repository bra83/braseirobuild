package com.braseiro.talesvtt.game
import org.junit.Assert.*
import org.junit.Test

class MotorTurnRecoveryTest {
  @Test fun fastPresetUsesRealStreamingAndLow() {
    val model=MotorTextSettings.FAST_MODEL
    assertEquals("gemini-3.8-flash",model)
    assertTrue(MotorTextSettings.endpoint(model).endsWith(":streamGenerateContent?alt=sse"))
    val config=MotorTextSettings.generation(model,8192)
    assertEquals("LOW",config.getJSONObject("thinkingConfig").getString("thinkingLevel"))
    assertFalse(config.getJSONObject("thinkingConfig").getBoolean("includeThoughts"))
    assertEquals("text/plain",config.getString("responseMimeType"))
  }
  @Test fun shortcutIsMovementNotTeleport() {
    assertTrue(HumanMasterTurn.movement(MotorIntent("free_action","CORTAR CAMINHO PELA TRILHA DO BOSQUE: Tentar cortar caminho por entre as árvores")))
    assertFalse(HumanMasterTurn.movement(MotorIntent("free_action","Examino o rádio")))
  }
  @Test fun explicitDestinationRegistrationPrecedesMovement() {
    val s=GameState()
    val p=MotorPacket(actions=listOf(MotorAction.Narration("Você chega à trilha."),MotorAction.WorldPatch(location="bosque"),MotorAction.RevealLocation("bosque"),MotorAction.SecretLocationAdd(PrivateLocation("bosque","Trilha do bosque")),MotorAction.PresentNpcs(emptyList())))
    val accepted=HumanMasterTurn.prepare(s,GmPrivateState(),MotorIntent("free_action","Cortar caminho pela trilha do bosque"),p)
    val out=MotorBarbaraFirewall.apply(s,GmPrivateState(),accepted)
    assertTrue(out.rejected.toString(),out.rejected.isEmpty())
    assertEquals("Trilha do bosque",out.gameState.scene.location)
  }
  @Test fun invalidDestinationStillRejectedAndProducesCorrection() {
    val s=GameState()
    val p=MotorPacket(actions=listOf(MotorAction.WorldPatch(location="Desconhecido")))
    val checked=HumanMasterTurn.prepare(s,GmPrivateState(),MotorIntent("free_action","Pedalar"),p)
    val out=MotorBarbaraFirewall.apply(s,GmPrivateState(),checked)
    assertTrue(out.rejected.isNotEmpty())
    assertEquals(s.scene.location,out.gameState.scene.location)
    assertTrue(MotorTurnRecovery.correction(out.rejected).contains("local_destino"))
  }
  @Test fun missingCastProvidesSpecificCorrectiveInstruction() {
    val e=runCatching { HumanMasterTurn.prepare(GameState(),GmPrivateState(),MotorIntent("free_action","Olho"),MotorPacket(actions=listOf(MotorAction.Narration("Você olha.")))) }.exceptionOrNull() as MotorTurnRejected
    assertEquals("missing_cast",e.code)
    assertTrue(e.guidance.contains("@present_npcs"))
  }
  @Test fun malformedOptionalChoiceDoesNotDiscardNarration() {
    val p=MotorBarbaraTextProtocol.parse("Você vê o rádio.\n---DIRETIVAS---\n@choice|Inválida\n@present_npcs\n@end",MotorProfile.TALES_KIDS)
    assertTrue(p.rejectedWireActions.isEmpty())
    assertTrue(p.packet.actions.any { it is MotorAction.Narration })
  }
}
