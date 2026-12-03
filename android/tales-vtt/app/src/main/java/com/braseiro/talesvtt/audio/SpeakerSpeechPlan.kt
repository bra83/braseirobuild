package com.braseiro.talesvtt.audio
import java.util.Locale
data class SpeakerSpeech(val speaker:String?,val text:String)
object SpeakerSpeechPlan {
  fun key(name:String)=name.trim().lowercase(Locale.ROOT).replace(Regex("\\s+")," ")
  fun parse(text:String):List<SpeakerSpeech> {
    val result=mutableListOf<SpeakerSpeech>()
    val dialogue=Regex("^\\s*([^:\\n]{1,100}):\\s*[—–-]\\s*(.+)$")
    val narration=StringBuilder()
    fun flush(){ val value=NarrationSanitizer.sanitizeVisibleText(narration.toString());if(value.isNotBlank())result+=SpeakerSpeech(null,value);narration.clear() }
    for(line in text.substringBefore("---DIRETIVAS---").lines()) {
      val match=dialogue.matchEntire(line)
      if(match==null) { narration.appendLine(line);continue }
      flush()
      val spoken=NarrationSanitizer.sanitizeVisibleText(match.groupValues[2])
      if(spoken.isNotBlank()) result+=SpeakerSpeech(match.groupValues[1].trim(),spoken)
    }
    flush()
    return result
  }
  fun voice(segment:SpeakerSpeech,assignments:Map<String,String>,narrator:String,available:Set<String>):String =
    segment.speaker?.let{assignments[key(it)]}?.takeIf{it in available} ?: narrator
}
