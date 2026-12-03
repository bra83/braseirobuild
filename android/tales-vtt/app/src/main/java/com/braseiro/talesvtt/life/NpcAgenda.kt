package com.braseiro.talesvtt.life
import com.braseiro.talesvtt.game.*

/** Authored schedules, not randomly invented destinations. Only confirmed clock transitions
 * advance routines. Explicit changes to a NPC's location/status take precedence. */
object NpcAgenda {
  fun minute(time:String):Int? {
    val m=Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(time.trim()) ?: return null
    val h=m.groupValues[1].toIntOrNull()?:return null
    val n=m.groupValues[2].toIntOrNull()?:return null
    return if(h in 0..23 && n in 0..59) h*60+n else null
  }
  fun period(time:String):String?=minute(time)?.let { when(it) {
    in 360..719 -> "morning"
    in 720..1079 -> "afternoon"
    in 1080..1319 -> "evening"
    else -> "night"
  } }
  private fun matches(raw:String,time:String):Boolean {
    val value=HumanMasterTurn.fold(raw).trim()
    val target=when(value) {
      "manha","morning" -> "morning"
      "tarde","afternoon" -> "afternoon"
      "anoitecer","crepusculo","evening" -> "evening"
      "noite","madrugada","night" -> "night"
      else -> null
    }
    if(target!=null) return target==period(time)
    val parts=raw.trim().split(Regex("\\s*[-–—]\\s*"))
    if(parts.size!=2) return false
    val start=minute(parts[0])?:return false;val end=minute(parts[1])?:return false;val now=minute(time)?:return false
    return if(start<end) now in start until end else if(start>end) now>=start || now<end else false
  }
  fun scheduledLocation(npc:AdventureNpc,time:String,locations:Set<String>):String? =
    npc.schedule.filter { matches(it.period,time) && it.locationId in locations }.map{it.locationId}.distinct().singleOrNull()
  data class Projection(val game:GameState,val privateState:GmPrivateState,val invalidCast:Boolean)
  fun project(before:GameState,old:GmPrivateState,after:GameState,gm:GmPrivateState,pkg:AdventurePackage?):Projection {
    if(pkg==null) return Projection(after,gm,false)
    val start=minute(before.scene.time)?:return Projection(after,gm,false)
    val end=minute(after.scene.time)?:return Projection(after,gm,false)
    val canonical=(after.worldElapsedMinutes-before.worldElapsedMinutes).coerceIn(0,1440).toInt()
    // Legacy standalone callers may provide an explicit new clock without elapsed minutes.
    val delta=if(canonical>0)canonical else (end-start+1440)%1440
    if(delta==0)return Projection(after,gm,false)
    val valid=pkg.locations.map{it.id}.toSet()
    val next=gm.npcs.toMutableMap()
    val moved=mutableSetOf<String>()
    for(npc in pkg.npcs) {
      val current=gm.npcs[npc.id]?:continue
      val previous=old.npcs[npc.id]?:continue
      if(current.location!=previous.location || current.status!=previous.status || HumanMasterTurn.fold(current.status) !in setOf("active","ativo","ativa")) continue
      // A locally authored executable directory schedule takes precedence.
      if(before.npcDirectory[npc.id]?.schedule?.isNotBlank()==true || before.npcDirectory[npc.id]?.archived==true)continue
      var last=scheduledLocation(npc,before.scene.time,valid)
      var dest=current.location
      for(step in 1..delta){
        val scheduled=scheduledLocation(npc,LocalLivingWorld.hhmm((start+step)%1440),valid)
        if(scheduled!=null&&scheduled!=last)dest=scheduled
        last=scheduled
      }
      if(dest==current.location)continue
      next[npc.id]=current.copy(location=dest);moved+=npc.id
    }
    val finalId=pkg.locations.firstOrNull{it.name.equals(after.scene.location,true)}?.id
    val cast=after.scene.presentNpcs.filter { it.id !in moved || next[it.id]?.let { n -> n.location==finalId || n.location.equals(after.scene.location,true) }==true }
    return Projection(after.copy(scene=after.scene.copy(presentNpcs=cast)),gm.copy(npcs=next),cast.size!=after.scene.presentNpcs.size)
  }
}
