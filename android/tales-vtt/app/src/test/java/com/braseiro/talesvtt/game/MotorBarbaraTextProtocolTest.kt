package com.braseiro.talesvtt.game

import org.junit.Assert.*
import org.junit.Test

class MotorBarbaraTextProtocolTest {
  @Test fun previewNeverIncludesDirectives() {
    assertEquals("O rádio chia.", MotorBarbaraTextProtocol.preview("O rádio chia.\n---DIRE"))
    assertEquals("O rádio chia.", MotorBarbaraTextProtocol.preview("O rádio chia.\n---DIRETIVAS---\n@secret_npc_upsert|privado"))
    assertEquals("", MotorBarbaraTextProtocol.preview("{\"actions\":[]}"))
  }

  @Test fun textAndActionsStayTyped() {
    val result = MotorBarbaraTextProtocol.parse("Você ouve um ruído.\n---DIRETIVAS---\n@choice|Olhar|Examinar o rádio\n@test_request|Investigação|2|Examinar|standard|-\n@end", MotorProfile.FLOOD_TEENS)
    assertEquals(MotorProfile.FLOOD_TEENS, result.packet.profile)
    assertEquals("Você ouve um ruído.", (result.packet.actions[0] as MotorAction.Narration).text)
    assertEquals(2, (result.packet.actions[1] as MotorAction.TestRequest).requiredSuccesses)
  }

  @Test(expected = IllegalArgumentException::class) fun truncatedStreamCannotCommit() {
    MotorBarbaraTextProtocol.parse("Texto\n---DIRETIVAS---\n@choice|A|B", MotorProfile.TALES_KIDS)
  }

  @Test(expected = IllegalArgumentException::class) fun malformedDirectiveCannotCommit() {
    MotorBarbaraTextProtocol.parse("Texto\n---DIRETIVAS---\n@test_request|Investigação|99|Teste\n@end", MotorProfile.TALES_KIDS)
  }
}
