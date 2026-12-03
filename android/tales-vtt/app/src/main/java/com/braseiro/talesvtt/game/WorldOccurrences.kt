package com.braseiro.talesvtt.game

import org.json.JSONObject
import org.json.JSONArray

/** Durable causal occurrences, distinct from narration, clues and mechanical effects. */
data class WorldOccurrence(val id:String,val kind:String,val minute:Long,val location:String,
  val detail:String,val publicObservation:String="",val discovered:Boolean=false) {
  fun json()=JSONObject().put("id",id).put("kind",kind).put("minute",minute).put("location",location)
    .put("detail",detail).put("publicObservation",publicObservation).put("discovered",discovered)
  companion object { fun read(o:JSONObject)=WorldOccurrence(o.getString("id"),o.getString("kind"),o.getLong("minute"),
    o.optString("location").take(240),o.optString("detail").take(4000),o.optString("publicObservation").take(500),o.optBoolean("discovered")) }
}

object WorldOccurrences {
  data class Projection(val game:GameState,val gm:GmPrivateState)
  fun project(before:GameState,old:GmPrivateState,after:GameState,gm:GmPrivateState,observable:Boolean):Projection {
    val events=gm.civic.occurrences.toMutableMap()
    val now=after.worldElapsedMinutes
    val progressed=now>before.worldElapsedMinutes
    if(progressed) {
      // Exactly one durable consequence per authored threat, not one per subsequent turn.
      for(c in gm.countdowns.values.sortedBy{it.id}) {
        if(c.stage<c.maxStage || c.consequence.isBlank())continue
        val id="threat:"+c.id
        if(id !in events)events[id]=WorldOccurrence(id,"threat",now,"",c.consequence.take(4000))
      }
      // A configured routine result is a private fact, never a clue/reward or an unearned success.
      for(n in before.npcDirectory.values.sortedBy{it.id}){
        val m=gm.social.minds[n.id]?:continue
        val key=SocialWorld.goalKey(n)
        if(n.archived||n.goalResult.isBlank()||m.completedGoal!=key||old.social.minds[n.id]?.completedGoal==key)continue
        val id="goal:"+key
        if(id !in events)events[id]=WorldOccurrence(id,"npc_activity",now,n.goalLocation,n.name+": "+n.goalResult)
      }
      // A new lead arises from a real transition of a local service, not a random invented incident.
      for(site in after.civicSites.values.sortedBy{it.id}) {
        val previous=before.civicSites[site.id]?:continue
        val reason=when{
          site.workload>=site.capacity && previous.workload<site.capacity -> "demanda acumulada acima da capacidade"
          site.reserve==0 && previous.reserve>0 -> "recursos operacionais esgotados"
          else->null
        }?:continue
        val id="site:"+site.id+":"+after.worldDay+":"+reason
        if(id !in events)events[id]=WorldOccurrence(id,"civic_lead",now,site.location,
          site.name+": "+reason+". Uma investigação ou ajuda é opcional.",
          site.name+": há sinais de dificuldades no atendimento.")
      }
    }
    // A concrete visit or a confirmed turn in the same location is the only automatic disclosure.
    // Hidden threats without an explicitly observable manifestation remain private.
    val news=after.worldNews.toMutableList()
    if(observable)for(e in events.values.toList()){
      if(!e.discovered&&e.publicObservation.isNotBlank()&&e.location.isNotBlank()&&e.location.equals(after.scene.location,true)){
        news.add("Dia "+after.worldDay+" "+after.scene.time+" • "+e.publicObservation)
        events[e.id]=e.copy(discovered=true)
      }
    }
    // Keep completed threat receipts indefinitely within the existing 100-threat cap.
    val retained=events.values.filter{it.kind=="threat"}+events.values.filter{it.kind!="threat"}.takeLast(100)
    return Projection(after.copy(worldNews=news.distinct().takeLast(100)),
      gm.copy(civic=gm.civic.copy(occurrences=retained.associateBy{it.id})))
  }
}
