package com.braseiro.talesvtt.game
import org.junit.Assert.*
import org.junit.Test

class WorldNarrativeBridgeTest {
  @Test fun localObservationIsNarratedAndJournaledExactlyOnce(){
    val before=GameState(scene=SceneState(time="08:00",location="Escola",narrative=listOf("Chegada.")))
    val after=before.copy(worldElapsedMinutes=60,scene=before.scene.copy(time="09:00",narrative=listOf("Você termina a leitura.")),worldNews=listOf("Dia 1 09:00 • A escola enfrenta dificuldades no atendimento."))
    val packet=MotorPacket(actions=listOf(MotorAction.Narration("Você termina a leitura.")))
    val result=WorldNarrativeBridge.render(before,after,packet)
    val text=result.game.scene.narrative.single()
    assertTrue(text.contains("Você termina a leitura."))
    assertTrue(text.contains("A escola enfrenta dificuldades no atendimento."))
    assertEquals(text,SessionJournal.commit(before,result.game,result.packet).narrativeJournal.last().prose)
    val again=WorldNarrativeBridge.render(result.game,result.game,result.packet)
    assertEquals(result,again)
    assertEquals(before.kid,result.game.kid)
  }
  @Test fun noElapsedTimeNoInterruption(){
    val before=GameState()
    val after=before.copy(scene=before.scene.copy(narrative=listOf("Faça o teste.")),worldNews=listOf("Nova notícia"))
    val p=MotorPacket(actions=listOf(MotorAction.Narration("Faça o teste.")))
    assertEquals(after,WorldNarrativeBridge.render(before,after,p).game)
  }
  @Test fun contextualViewDoesNotRevealPrivateFactText(){
    val before=GameState(scene=SceneState(location="Escola"))
    val gm=GmPrivateState(civic=CivicPrivate(occurrences=mapOf("x" to WorldOccurrence("x","threat",0,"Escola","PRIVATE_MARKER_73"))))
    val json=WorldNarrativeBridge.context(before,gm,MotorIntent("world_beat","")).toString()
    assertFalse(json.contains("PRIVATE_MARKER_73"))
  }
}
