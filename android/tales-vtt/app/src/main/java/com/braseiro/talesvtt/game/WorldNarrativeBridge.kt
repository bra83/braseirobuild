package com.braseiro.talesvtt.game

import org.json.JSONObject
import org.json.JSONArray

/** Bridges only confirmed, perceptible consequences into the public narrative.
 * No random filler, secret details, player decisions, or new mechanical effects. */
object WorldNarrativeBridge {
  data class Rendered(val game:GameState,val packet:MotorPacket)
  fun render(before:GameState,after:GameState,packet:MotorPacket):Rendered {
    if(after.activeTest!=null || after.worldElapsedMinutes<=before.worldElapsedMinutes ||
      packet.actions.any{it is MotorAction.TestRequest})return Rendered(after,packet)
    val index=packet.actions.indexOfLast{it is MotorAction.Narration}
    if(index<0)return Rendered(after,packet)
    val narration=packet.actions[index] as MotorAction.Narration
    if(after.scene.narrative!=listOf(narration.text.trim()))return Rendered(after,packet)
    val observations=mutableListOf<String>()
    // These entries are already public and were disclosed by the local simulation in this turn.
    (after.worldNews-before.worldNews.toSet()).forEach{observations+=it.substringAfter(" • ",it)}
    (after.worldRumors-before.worldRumors.toSet()).forEach{observations+=it}
    if(before.scene.weather!=after.scene.weather)
      observations+="O tempo mudou: "+after.scene.weather.replaceFirstChar{it.lowercase()}+"."
    val samePlace=before.scene.location.equals(after.scene.location,true)
    if(samePlace){
      for(site in after.civicSites.values.sortedBy{it.id}){
        val prior=before.civicSites[site.id]?:continue
        if(!site.location.equals(after.scene.location,true)||site.open==prior.open)continue
        observations+=site.name+(if(site.open)" está no horário de funcionamento." else " está fora do horário de funcionamento.")
      }
      // Only mention people previously visible to the player, never their hidden destinations.
      val current=after.scene.presentNpcs.map{it.id}.toSet()
      for(n in before.scene.presentNpcs.filter{it.id !in current})
        observations+=n.name+" já não está presente."
    }
    val folded=HumanMasterTurn.fold(narration.text)
    val fresh=observations.map{it.trim()}.filter{it.isNotBlank()}
      .distinct().filterNot{HumanMasterTurn.fold(it) in folded}
    if(fresh.isEmpty())return Rendered(after,packet)
    val prose=narration.text.trim()+"\n\n"+fresh.joinToString(" ")
    val actions=packet.actions.toMutableList()
    actions[index]=narration.copy(text=prose)
    return Rendered(after.copy(scene=after.scene.copy(narrative=listOf(prose))),packet.copy(actions=actions))
  }
  /** The model receives a concise, scene-specific view instead of having to infer
   * relevant facts from the entire private database. No state is mutated. */
  fun context(s:GameState,gm:GmPrivateState,intent:MotorIntent):JSONObject {
    val clock=LocalLivingWorld.forecast(s,intent,true)
    val loc=s.scene.location
    fun matches(value:String)=value.isNotBlank()&&(value.equals(loc,true)||gm.locations[value]?.name?.equals(loc,true)==true)
    val nearby=gm.npcs.values.filter{HumanMasterTurn.fold(it.status) in setOf("active","ativo","ativa")&&s.npcDirectory[it.id]?.archived!=true}.mapNotNull{n->
      val p=s.npcDirectory[n.id]
      val scheduled=p?.let{LocalLivingWorld.destination(it,clock.time)}
      if(!matches(n.location)&&!matches(scheduled.orEmpty()))null else JSONObject().put("id",n.id).put("name",n.name)
        .put("current_location_matches",matches(n.location)).put("possible_end_location_matches",matches(scheduled?:n.location))
        .put("already_present",s.scene.presentNpcs.any{it.id==n.id})
    }.take(30)
    val sites=s.civicSites.values.filter{matches(it.location)}.map{site->JSONObject().put("name",site.name).put("open_now",CivicWorld.isOpen(site,s.scene.time)).put("open_if_completed",CivicWorld.isOpen(site,clock.time))}.take(20)
    val visible=gm.civic.occurrences.values.filter{!it.discovered&&matches(it.location)&&it.publicObservation.isNotBlank()}.map{it.publicObservation}.take(10)
    val threads=gm.civic.agency.leads.values.filter{it.offered&&it.resolutionClue.isBlank()&&(matches(it.location)||s.scene.presentNpcs.any{n->n.id==it.npcId})}.map{l->
      JSONObject().put("id",l.id).put("kind",l.kind).put("fact",gm.social.facts[l.id]?.text.orEmpty()).put("stage",l.stage).put("status",if(l.stage>=2)"pausado, ainda investigável" else "ativo").put("npc_id",l.npcId)
    }.take(5)
    return JSONObject().put("location",loc).put("nearby_npcs",JSONArray(nearby)).put("local_services",JSONArray(sites)).put("available_threads",JSONArray(threads))
      .put("observable_pending",JSONArray(visible)).put("recent_public_news",JSONArray(s.worldNews.takeLast(5)))
  }
}
