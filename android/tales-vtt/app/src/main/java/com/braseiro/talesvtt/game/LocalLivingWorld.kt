package com.braseiro.talesvtt.game

import java.util.Locale

/** Local design estimates, not official RPG mechanics. Only confirmed narrative turns tick. */
object LocalLivingWorld {
  fun minute(time:String):Int? {
    val m=Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(time.trim()) ?: return null
    val h=m.groupValues[1].toIntOrNull() ?: return null
    val n=m.groupValues[2].toIntOrNull() ?: return null
    return if(h in 0..23 && n in 0..59) h*60+n else null
  }
  fun hhmm(minute:Int):String=String.format(Locale.ROOT,"%02d:%02d",minute%1440/60,minute%60)
  fun duration(before:GameState,intent:MotorIntent):Int {
    if(intent.type=="inter_session") return intent.text.orEmpty().substringBefore(' ').toIntOrNull()?.coerceIn(0,1440)?:0
    if(intent.type !in setOf("free_action","curated_approved","travel_request","test_result","extended_test_result","world_beat","master_turn")) return 0
    if(intent.type=="master_turn") return 2
    if(intent.type=="world_beat") return 10
    val text=if(intent.type in setOf("test_result","extended_test_result")) before.lastPlayerAction.orEmpty().ifBlank { before.activeTest?.reason.orEmpty() } else intent.text.orEmpty()
    if(text.isBlank() || HumanMasterTurn.readOnly(text)) return 0
    val f=HumanMasterTurn.fold(text)
    // Conditional or negated actions are not treated as committed elapsed duration.
    if(Regex("^(se |nao |talvez |e se )").containsMatchIn(f)) return 0
    val explicit=Regex("\\b(\\d{1,4})\\s*(horas?|h|minutos?|min)\\b").find(f)
    if(explicit!=null) {
      val n=explicit.groupValues[1].toInt()
      return (if(explicit.groupValues[2].startsWith("h")) n*60 else n).coerceIn(0,1440)
    }
    return when {
      Regex("\\b(durmo|dormir|sono)\\b").containsMatchIn(f)->480
      Regex("\\b(estudo|estudar|trabalho|trabalhar|aula|aulas)\\b").containsMatchIn(f)->60
      Regex("\\b(investigar|investigo|pesquisar|pesquiso|procurar|procuro)\\b").containsMatchIn(f)->30
      intent.type=="travel_request" || HumanMasterTurn.movement(intent)->15
      Regex("\\b(conversar|converso|pergunto|falo|observar|observo)\\b").containsMatchIn(f)->5
      else->2
    }
  }
  data class Clock(val day:Int,val time:String,val elapsed:Int)
  fun forecast(before:GameState,intent:MotorIntent,completed:Boolean):Clock {
    val initial=minute(before.scene.time) ?: return Clock(before.worldDay,before.scene.time,0)
    val delta=if(completed) duration(before,intent) else 0
    val end=initial+delta
    return Clock(before.worldDay+end/1440,hhmm(end),delta)
  }
  data class Slot(val start:Int,val end:Int,val location:String) {
    fun contains(t:Int)=if(start<end) t in start until end else t>=start || t<end
  }
  /** Author supplies unambiguous ranges and places, never infer coordinates from prose. */
  fun slots(raw:String):List<Slot> = raw.lineSequence().filter{it.isNotBlank()}.map { line ->
    val p=line.split('|',limit=2)
    require(p.size==2) { "Agenda: use HH:mm-HH:mm | Local." }
    val times=p[0].trim().split('-',limit=2)
    require(times.size==2) { "Agenda: intervalo inválido." }
    val a=minute(times[0]) ?: error("Agenda: hora inicial inválida.")
    val b=minute(times[1]) ?: error("Agenda: hora final inválida.")
    val loc=p[1].trim()
    require(a!=b && loc.isNotBlank() && loc.length<=240) { "Agenda: intervalo ou local inválido." }
    Slot(a,b,loc)
  }.toList().also { all ->
    require(all.size<=24) { "Máximo de 24 intervalos." }
    require((0 until 1440).none { m->all.count{it.contains(m)}>1 }) { "Agenda contém horários sobrepostos." }
  }
  fun destination(n:NpcDirectoryEntry,time:String):String? {
    val m=minute(time) ?: return null
    return runCatching { slots(n.schedule).singleOrNull{it.contains(m)}?.location }.getOrNull()
  }
  data class Projection(val game:GameState,val gm:GmPrivateState,val invalidCast:Boolean)
  fun project(before:GameState,old:GmPrivateState,after:GameState,gm:GmPrivateState,intent:MotorIntent,packet:MotorPacket):Projection {
    val completed=packet.actions.any { it is MotorAction.Narration } &&
      packet.actions.none { it is MotorAction.TestRequest } && after.activeTest==null
    val clock=forecast(before,intent,completed)
    val daylight=WorldClimate.daylight(clock.time)?:before.scene.daylight
    val climate=WorldClimate.at(before,before.worldElapsedMinutes+clock.elapsed)
    val next=gm.npcs.toMutableMap()
    val moved=mutableSetOf<String>()
    val log=mutableListOf<String>()
    if(clock.elapsed>0) for(n in before.npcDirectory.values) {
      if(n.archived) continue
      val previous=old.npcs[n.id]?:continue
      val now=next[n.id]?:continue
      if(now.location!=previous.location || now.status!=previous.status || HumanMasterTurn.fold(now.status) !in setOf("active","ativo","ativa")) continue
      // Explicitly updated NPCs take precedence even when the GM confirms the same place.
      if(packet.actions.filterIsInstance<MotorAction.SecretNpcUpsert>().any{it.npc.id==n.id})continue
      val slots=runCatching { slots(n.schedule) }.getOrDefault(emptyList())
      var loc=now.location
      val start=minute(before.scene.time)?:continue
      // Walk crossed schedule boundaries, including midnight; no movement in undefined gaps.
      for(step in 1..clock.elapsed) {
        val at=(start+step)%1440
        val dest=slots.singleOrNull{it.start==at}?.location ?: continue
        if(!loc.equals(dest,true)) {
          loc=dest; moved+=n.id
          log.add("Dia "+(before.worldDay+(start+step)/1440)+" "+hhmm(at)+": "+n.name+" foi para "+dest)
        }
      }
      if(n.id in moved) next[n.id]=now.copy(location=loc)
    }
    val finalLoc=after.scene.location
    val finalId=gm.locations.values.firstOrNull{it.name.equals(finalLoc,true)}?.id
    val cast=after.scene.presentNpcs.filter { before.npcDirectory[it.id]?.archived!=true && (it.id !in moved || next[it.id]?.let { n->n.location.equals(finalLoc,true)||n.location==finalId }==true) }
    val historyId="local-world-agenda-log"
    val facts=if(log.isEmpty()) gm.worldFacts else {
      val history=(gm.worldFacts[historyId]?.value.orEmpty().lines()+log).filter{it.isNotBlank()}.takeLast(30).joinToString("\n").takeLast(4000)
      gm.worldFacts+(historyId to PrivateWorldFact(historyId,"npc_schedule_history",history,"world"))
    }
    return Projection(after.copy(worldDay=clock.day,worldElapsedMinutes=before.worldElapsedMinutes+clock.elapsed,
      weatherUntilMinute=climate.until,weatherSequence=climate.sequence,
      scene=after.scene.copy(time=clock.time,daylight=daylight,weather=climate.weather,presentNpcs=cast)),gm.copy(npcs=next,worldFacts=facts),cast.size!=after.scene.presentNpcs.size)
  }
}
