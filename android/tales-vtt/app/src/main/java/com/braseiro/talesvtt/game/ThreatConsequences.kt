package com.braseiro.talesvtt.game

import org.json.JSONObject

/** An effect is authored BEFORE the deadline. The clock, not a model suggestion,
 * applies it exactly once to established NPCs or civic resources.
 * Legacy unstructured countdowns retain their private occurrence behavior. */
object ThreatConsequences {
  const val SUBJECT="threat_effect"
  data class Effect(val threat:String,val kind:String,val target:String,val amount:Int,val destination:String)
  data class Projection(val game:GameState,val gm:GmPrivateState,val errors:List<String> = emptyList())
  private fun read(f:PrivateWorldFact):Effect {
    val o=JSONObject(f.value)
    val e=Effect(o.getString("threat"),o.getString("kind"),o.getString("target"),
      o.optInt("amount",0),o.optString("destination"))
    require(f.id=="effect-"+e.threat && e.threat.isNotBlank() && e.target.isNotBlank())
    require(e.kind in setOf("npc_unavailable","site_supply_loss","site_backlog"))
    if(e.kind=="npc_unavailable")require(e.amount==0) else require(e.amount in 1..1000 && e.destination.isBlank())
    return e
  }
  fun project(before:GameState,old:GmPrivateState,after:GameState,gm:GmPrivateState,
    packet:MotorPacket):Projection {
    fun reject(reason:String)=Projection(before,old,listOf("Consequência de ameaça: "+reason))
    val commands=packet.actions.filterIsInstance<MotorAction.SecretWorldFactUpsert>().map{it.fact}
    for(f in commands){
      val existing=old.worldFacts[f.id.trim()]
      if(existing?.subject==SUBJECT && existing!=f)return reject("configuração previamente registrada é imutável.")
      if(f.subject.trim()!=SUBJECT)continue
      val e=runCatching{read(f)}.getOrElse{return reject("formato inválido.")}
      val countdown=gm.countdowns[e.threat]?:return reject("ameaça não cadastrada.")
      if(existing==null && (countdown.stage>=countdown.maxStage || "threat:"+e.threat in old.civic.occurrences))
        return reject("registre a consequência antes do vencimento.")
      if(e.kind=="npc_unavailable"){
        val n=gm.npcs[e.target]?:return reject("NPC não cadastrado.")
        if(after.group.members.any{it.name.equals(n.name,true)})return reject("personagem jogável não pode ser alvo.")
        if(e.destination.isNotBlank()&&e.destination !in gm.locations)return reject("destino privado não cadastrado.")
      }else if(e.target !in after.civicSites)return reject("organização não cadastrada.")
    }
    if(after.worldElapsedMinutes<=before.worldElapsedMinutes)return Projection(after,gm)
    val npcs=gm.npcs.toMutableMap()
    val sites=after.civicSites.toMutableMap()
    val cast=after.scene.presentNpcs.toMutableList()
    val events=gm.civic.occurrences.toMutableMap()
    val log=gm.civic.siteLog.toMutableList()
    val minds=gm.social.minds.toMutableMap()
    // Only an already committed configuration may fire, including after save/reload.
    for(f in old.worldFacts.values.filter{it.subject==SUBJECT}.sortedBy{it.id}){
      val e=runCatching{read(f)}.getOrNull()?:continue
      val c=gm.countdowns[e.threat]?:continue
      val key="threat:"+e.threat
      if(c.stage<c.maxStage||key in events)continue
      var location=""
      var observation=""
      var detail=""
      when(e.kind){
        "npc_unavailable"->{
          val n=npcs[e.target]
          if(n==null||HumanMasterTurn.fold(n.status) !in setOf("active","ativo","ativa")||
            after.group.members.any{it.name.equals(n.name,true)}){
            detail="Efeito não aplicado: alvo indisponível ou incompatível."
          }else if(e.destination.isNotBlank()&&e.destination !in gm.locations){
            detail="Efeito não aplicado: destino não está mais cadastrado."
          }else{
            val wasVisible=cast.any{it.id==n.id}
            val dest=e.destination.ifBlank{n.location}
            npcs[n.id]=n.copy(location=dest,status="unavailable")
            cast.removeAll{it.id==n.id}
            val m=minds[n.id]?:NpcMind()
            minds[n.id]=m.copy(memories=(m.memories+"A ameaça interrompeu minhas atividades.").takeLast(30))
            location=gm.locations[n.location]?.name?:n.location
            detail=n.name+" ficou indisponível em consequência da ameaça "+c.title+"."
            // Only observable disappearance, never its hidden cause or destination.
            if(wasVisible&&location.equals(after.scene.location,true))observation=n.name+" já não está disponível no local."
          }
        }
        "site_supply_loss","site_backlog"->{
          val site=sites[e.target]
          if(site==null)detail="Efeito não aplicado: organização não está mais cadastrada."
          else{
            val next=if(e.kind=="site_supply_loss")site.copy(reserve=(site.reserve-e.amount).coerceAtLeast(0))
              else site.copy(workload=(site.workload+e.amount).coerceAtMost(10000))
            sites[site.id]=next
            location=site.location
            detail=site.name+": "+if(e.kind=="site_supply_loss") "estoque reduzido em "+(site.reserve-next.reserve)+" unidade(s)." else "demanda acumulada aumentou em "+(next.workload-site.workload)+" unidade(s)."
            if(next!=site)observation=site.name+(if(e.kind=="site_supply_loss")" apresenta sinais de falta de material." else " está com dificuldades para atender à demanda.")
          }
        }
      }
      val description=(c.consequence+"\n"+detail).trim().take(4000)
      events[key]=WorldOccurrence(key,"threat",after.worldElapsedMinutes,location,description,observation)
      log.add("Consequência "+e.threat+": "+detail)
    }
    return Projection(after.copy(civicSites=sites,scene=after.scene.copy(presentNpcs=cast)),
      gm.copy(npcs=npcs,social=gm.social.copy(minds=minds),civic=gm.civic.copy(occurrences=events,siteLog=log.takeLast(100))))
  }
}
