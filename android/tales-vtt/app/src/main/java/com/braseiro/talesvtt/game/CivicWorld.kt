package com.braseiro.talesvtt.game

import org.json.JSONObject
import org.json.JSONArray
import java.util.UUID

/** User-authored civic sites. Values are simulation parameters, not RPG bonuses or player money. */
data class CivicSite(val id:String="civic-"+UUID.randomUUID(),val name:String="",val kind:String="Escola",
  val location:String="",val hours:String="08:00-17:00",val capacity:Int=10,val dailySupply:Int=10,
  val members:Set<String> = emptySet(),val reserve:Int=10,val workload:Int=0,val open:Boolean=false,val visits:Int=0,
  val lastDay:Int=1) {
  fun validate():CivicSite {
    require(id.isNotBlank()&&id.length<=120&&name.isNotBlank()&&name.length<=160&&location.isNotBlank()&&location.length<=240)
    require(kind in listOf("Escola","Comércio","Polícia","Laboratório","Serviço","Clube","Família","Outro"))
    LocalLivingWorld.slots(hours.lines().filter{it.isNotBlank()}.joinToString("\n"){it+" | "+location})
    require(capacity in 1..1000&&dailySupply in 0..1000&&reserve in 0..10000&&workload in 0..10000&&visits>=0&&lastDay>=1&&members.size<=500)
    return this
  }
  fun json()=JSONObject().put("id",id).put("name",name).put("kind",kind).put("location",location).put("hours",hours)
    .put("capacity",capacity).put("dailySupply",dailySupply).put("members",JSONArray(members.toList()))
    .put("reserve",reserve).put("workload",workload).put("open",open).put("visits",visits).put("lastDay",lastDay)
  companion object {
    fun read(o:JSONObject):CivicSite {
      val a=o.optJSONArray("members")?:JSONArray()
      return CivicSite(o.getString("id"),o.getString("name"),o.optString("kind","Escola"),o.getString("location"),
        o.optString("hours","08:00-17:00"),o.optInt("capacity",10),o.optInt("dailySupply",10),
        (0 until a.length()).map{a.getString(it)}.toSet(),o.optInt("reserve",10),o.optInt("workload"),o.optBoolean("open"),o.optInt("visits"),o.optInt("lastDay",1)).validate()
    }
  }
}
data class ThreatTimer(val id:String,val nextMinute:Long,val interval:Int=360,val due:Boolean=false) {
  fun json()=JSONObject().put("id",id).put("nextMinute",nextMinute).put("interval",interval).put("due",due)
  companion object { fun read(o:JSONObject)=ThreatTimer(o.getString("id"),o.getLong("nextMinute"),o.optInt("interval",360).coerceIn(60,10080),o.optBoolean("due")) }
}
data class CivicPrivate(val timers:Map<String,ThreatTimer> = emptyMap(),val siteLog:List<String> = emptyList()) {
  fun json()=JSONObject().put("timers",JSONArray(timers.values.map{it.json()})).put("siteLog",JSONArray(siteLog))
  companion object { fun read(o:JSONObject):CivicPrivate {
    val a=o.optJSONArray("timers")?:JSONArray();val b=o.optJSONArray("siteLog")?:JSONArray()
    return CivicPrivate((0 until a.length()).map{ThreatTimer.read(a.getJSONObject(it))}.take(100).associateBy{it.id},
      (0 until b.length()).map{b.getString(it).take(500)}.takeLast(100))
  }}
}
object CivicWorld {
  data class Projection(val game:GameState,val gm:GmPrivateState)
  fun isOpen(site:CivicSite,time:String):Boolean {
    val m=LocalLivingWorld.minute(time)?:return false
    return LocalLivingWorld.slots(site.hours.lines().filter{it.isNotBlank()}.joinToString("\n"){it+" | "+site.location}).any{it.contains(m)}
  }
  fun project(before:GameState,old:GmPrivateState,after:GameState,gm:GmPrivateState):Projection {
    val elapsed=(after.worldElapsedMinutes-before.worldElapsedMinutes).coerceIn(0,1440).toInt()
    if(elapsed==0)return Projection(after,gm)
    val sites=before.civicSites.toMutableMap()
    val log=gm.civic.siteLog.toMutableList()
    val start=LocalLivingWorld.minute(before.scene.time)?:return Projection(after,gm)
    for(site in sites.values.toList()) {
      var reserve=site.reserve;var work=site.workload;var visits=site.visits
      val staffing=site.members.mapNotNull{gm.npcs[it]}.count{n->
        val prior=old.npcs[n.id]
        val location=gm.locations[n.location]?.name?:n.location
        val p=before.npcDirectory[n.id]
        val crossed=p?.let{runCatching{LocalLivingWorld.slots(it.schedule).any{slot->(1..elapsed).any{step->(start+step)%1440==slot.start}}}.getOrDefault(true)}?:true
        prior!=null&&prior.location==n.location&&prior.status==n.status&&!crossed&&location.equals(site.location,true)&&HumanMasterTurn.fold(n.status) in setOf("active","ativo","ativa")&&p?.archived!=true
      }
      // Each complete fictional hour represents one demand unit per configured capacity band.
      for(step in 1..elapsed) {
        val t=(start+step)%1440
        if(t==0)reserve=(reserve+site.dailySupply).coerceAtMost(10000)
        if(t%60!=0||!isOpen(site,LocalLivingWorld.hhmm(t)))continue
        val demand=(site.capacity/10).coerceAtLeast(1)
        val handled=minOf(reserve,staffing,demand+work)
        reserve-=handled
        work=(work+demand-handled).coerceIn(0,10000)
        visits=(visits.toLong()+handled).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
      }
      val open=isOpen(site,after.scene.time)
      if(open!=site.open)log.add("Dia "+after.worldDay+" "+after.scene.time+": "+site.name+(if(open)" abriu." else " fechou."))
      if(work>=site.capacity&&site.workload<site.capacity)log.add(site.name+": demanda acumulada acima da capacidade.")
      sites[site.id]=site.copy(reserve=reserve,workload=work,visits=visits,open=open,lastDay=after.worldDay)
    }
    val timers=gm.civic.timers.filterKeys{it in gm.countdowns}.toMutableMap()
    val countdowns=gm.countdowns.toMutableMap()
    for(c in gm.countdowns.values) {
      val prev=old.countdowns[c.id]
      val timer=timers[c.id]?:ThreatTimer(c.id,after.worldElapsedMinutes+360)
      // A changed countdown is an explicit GM decision; don't add a second advance.
      if(prev==null||prev.stage!=c.stage) {
        timers[c.id]=timer.copy(nextMinute=after.worldElapsedMinutes+timer.interval,due=c.stage==c.maxStage)
        continue
      }
      if(c.stage>=c.maxStage){timers[c.id]=timer.copy(due=true);continue}
      if(after.worldElapsedMinutes>=timer.nextMinute){
        val steps=(1+(after.worldElapsedMinutes-timer.nextMinute)/timer.interval).coerceAtMost((c.maxStage-c.stage).toLong()).toInt()
        val stage=c.stage+steps
        countdowns[c.id]=c.copy(stage=stage)
        timers[c.id]=timer.copy(nextMinute=timer.nextMinute+steps.toLong()*timer.interval,due=stage==c.maxStage)
        log.add("Ameaça "+c.id+": estágio "+stage+"/"+c.maxStage+".")
      } else timers[c.id]=timer
    }
    // Site operational details and threat logs stay private; public UI shows authored places and opening hours only.
    return Projection(after.copy(civicSites=sites),gm.copy(countdowns=countdowns,civic=CivicPrivate(timers,log.takeLast(100))))
  }
}
