package com.braseiro.talesvtt.audio
import org.junit.Assert.*
import org.junit.Test
class SpeakerSpeechPlanTest {
 @Test fun dialogueAndNarratorStaySeparate() {
   val segments=SpeakerSpeechPlan.parse("Você entra.\nEva: — Olá!\nLasse: — Vamos.\nA porta fecha.\n---DIRETIVAS---\n@end")
   assertEquals(listOf(null,"Eva","Lasse",null),segments.map{it.speaker})
   assertEquals(listOf("Você entra.","Olá!","Vamos.","A porta fecha."),segments.map{it.text})
   assertEquals("Puck",SpeakerSpeechPlan.voice(segments[1],mapOf("eva" to "Puck"),"Kore",setOf("Puck","Kore")))
   assertEquals("Kore",SpeakerSpeechPlan.voice(segments[2],mapOf("lasse" to "Unavailable"),"Kore",setOf("Kore")))
 }
}
