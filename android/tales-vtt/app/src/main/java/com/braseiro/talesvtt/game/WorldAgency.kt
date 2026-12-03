package com.braseiro.talesvtt.game

import org.json.JSONObject
import org.json.JSONArray

/** Small, persistent autonomous social simulation. All spontaneous facts originate
 * in a concrete event involving already established NPCs/locations. */
data class AgencyLead(val id:String,val npcId:String,val location:String,val created:Long,
  val due:Long,val stage:Int=0,val witnessIds:Set<String> = emptySet(),val offered:Boolean=false,
  val kind:String="unsigned_notice",val followup:String="decidiu procurar uma segunda informação sobre o aviso sem assinatura.",
  val pause:String="encerrou a busca por ora, sem confirmar a origem do aviso.",val followupDelay:Int=120,val reportedStage:Int=0,val resolutionClue:String="") {
  fun json()=JSONObject().put("id",id).put("npc",npcId).put("location",location).put("created",created)
    .put("due",due).put("stage",stage).put("witnesses",JSONArray(witnessIds.toList())).put("offered",offered).put("kind",kind).put("followup",followup).put("pause",pause)
    .put("followupDelay",followupDelay).put("reportedStage",reportedStage).put("resolutionClue",resolutionClue)
  companion object { fun read(o:JSONObject):AgencyLead {
    val a=o.optJSONArray("witnesses")?:JSONArray()
    return AgencyLead(o.getString("id"),o.getString("npc"),o.getString("location"),o.getLong("created"),
      o.getLong("due"),o.optInt("stage").coerceIn(0,2),(0 until a.length()).map{a.getString(it)}.toSet(),o.optBoolean("offered"),o.optString("kind","unsigned_notice"),o.optString("followup","decidiu procurar uma segunda informação sobre o aviso sem assinatura."),
      o.optString("pause","encerrou a busca por ora, sem confirmar a origem do aviso."),o.optInt("followupDelay",120).coerceIn(15,1440),o.optInt("reportedStage").coerceIn(0,2),o.optString("resolutionClue").take(120))
  }}
}
data class AgencyState(val nextPulse:Long=0L,val cooldowns:Map<String,Long> = emptyMap(),
  val leads:Map<String,AgencyLead> = emptyMap()) {
  fun json()=JSONObject().put("nextPulse",nextPulse).put("cooldowns",JSONObject(cooldowns))
    .put("leads",JSONArray(leads.values.map{it.json()}))
  companion object { fun read(o:JSONObject):AgencyState {
    val c=o.optJSONObject("cooldowns")?:JSONObject();val a=o.optJSONArray("leads")?:JSONArray()
    return AgencyState(o.optLong("nextPulse").coerceAtLeast(0L),c.keys().asSequence().take(500).associateWith{c.optLong(it)},
      (0 until a.length()).map{AgencyLead.read(a.getJSONObject(it))}.takeLast(30).associateBy{it.id})
  }}
}

object WorldAgency {
  data class Projection(val game:GameState,val gm:GmPrivateState)
  fun project(before:GameState,old:GmPrivateState,after:GameState,gm:GmPrivateState,intent:MotorIntent,observable:Boolean):Projection {
    val now=after.worldElapsedMinutes
    if(now<=before.worldElapsedMinutes)return Projection(after,gm)
    val agency=gm.civic.agency
    val cooldowns=agency.cooldowns.toMutableMap()
    val leads=agency.leads.toMutableMap()
    val occurrences=gm.civic.occurrences.toMutableMap()
    val facts=gm.social.facts.toMutableMap()
    val minds=gm.social.minds.toMutableMap()
    val news=after.worldNews.toMutableList()
    val rumors=after.worldRumors.toMutableList()
    val cast=after.scene.presentNpcs.map{it.id}.toSet()
    val active=gm.npcs.values.filter{HumanMasterTurn.fold(it.status) in setOf("active","ativo","ativa") && before.npcDirectory[it.id]?.archived!=true}
    fun place(n:PrivateNpc)=gm.locations[n.location]?.name?:n.location
    fun current(n:PrivateNpc)=place(n).equals(after.scene.location,true)
    fun known(n:PrivateNpc)=n.id in before.npcDirectory || n.id in cast
    fun mind(n:PrivateNpc)=minds[n.id]?:NpcMind(trust=before.npcDirectory[n.id]?.initialTrust?:50)
    fun remember(n:PrivateNpc,description:String,fact:String?=null) {
      val m=mind(n)
      minds[n.id]=m.copy(memories=(m.memories+description.take(300)).takeLast(30),
        known=if(fact==null)m.known else (m.known+(fact to 100)).entries.toList().takeLast(100).associate{it.toPair()})
    }
    fun publish(s:String) {news.add("Dia "+after.worldDay+" "+after.scene.time+" • "+s)}
    // Clock drives the independent thread, without requiring a button or model approval.
    // A missing notice evolves into a second documented fact, not arbitrary injury or loss.
    for(l in leads.values.toList().sortedBy{it.id}) {
      if(l.resolutionClue.isNotBlank()||l.stage>=2||now<l.due)continue
      val n=active.firstOrNull{it.id==l.npcId}
      if(n==null){
        // A GM-confirmed departure/inactivation prevents any fabricated later action.
        leads[l.id]=l.copy(stage=2);continue
      }
      if(l.stage==0){
        val next=l.copy(stage=1,due=l.due+l.followupDelay)
        leads[l.id]=next
        val eventId=l.id+":followup"
        occurrences[eventId]=WorldOccurrence(eventId,"agency_followup",now,place(n),
          n.name+" "+l.followup)
        remember(n,l.followup)
      }else{
        leads[l.id]=l.copy(stage=2)
        val eventId=l.id+":closed"
        occurrences[eventId]=WorldOccurrence(eventId,"agency_followup",now,place(n),
          n.name+" "+l.pause)
        remember(n,l.pause)
      }
    }
    var nextPulse=agency.nextPulse.takeIf{it>0}?: (before.worldElapsedMinutes+15)
    if(now>=nextPulse){
      // Limit initiative to one new occurrence per committed turn and one open mystery.
      // Prefer known NPCs genuinely present, then off-scene co-located witnesses.
      val eligible=active.filter{known(it)&&place(it).isNotBlank()&&now>=(cooldowns[it.id]?:0L)}
        .sortedWith(compareByDescending<PrivateNpc>{observable&&it.id in cast&&current(it)}.thenBy{cooldowns[it.id]?:0L}.thenBy{it.id})
      val n=eligible.firstOrNull()
      if(n!=null){
        val loc=place(n)
        val others=active.filter{it.id!=n.id&&place(it).equals(loc,true)}
        val visible=observable&&n.id in cast&&current(n)
        val social=before.npcDirectory[n.id]?.sociability?:50
        val open=leads.values.any{it.stage<2&&it.location.equals(loc,true)}
        val story=if(!open&&leads.values.count{it.stage<2}<3) AgencyStories.choose(n,loc,after,gm,leads.values) else null
        // Authored, non-supernatural mini-mystery: the simulation creates an actual
        // unsigned notice as a world fact, rather than merely suggesting one to Gemini.
        // A notice is introduced only by an NPC at an established place.
        val id="agency:"+n.id+":"+now
        if(story!=null && social>=40 && (visible||others.isNotEmpty())){
          val text=story.fact
          val witnesses=(others.map{it.id}+n.id).toSet()
          leads[id]=AgencyLead(id,n.id,loc,now,now+story.initialDelay,witnessIds=witnesses,offered=visible,
            kind=story.kind,followup=story.followup,pause=story.pause,followupDelay=story.followupDelay)
          facts[id]=SocialFact(id,text,loc,now,witnesses)
          remember(n,text,id)
          others.forEach{remember(it,text,id)}
          occurrences[id]=WorldOccurrence(id,"agency_mystery",now,loc,text,
            if(visible)n.name+" comenta: — "+story.invitation else "",visible)
          if(visible)publish(occurrences.getValue(id).publicObservation)
        }else if(visible){
          // Direct initiative is a concrete invitation; never assume a reply.
          val m=mind(n)
          val profile=before.npcDirectory[n.id]
          val text=when{
            m.fear>=65 -> n.name+" hesita antes de perguntar: — Vocês viram alguma coisa diferente por aqui?"
            m.trust>=75 && profile?.goal?.isNotBlank()==true -> n.name+" comenta: — Estou cuidando de uma tarefa. Se tiverem um minuto, podemos conversar."
            m.suspicion>=65 -> n.name+" observa vocês por um instante. — O que trouxe vocês até aqui?"
            else -> n.name+" toma a iniciativa: — Ei, vocês têm um minuto? Queria saber o que anda acontecendo por aqui."
          }
          occurrences[id]=WorldOccurrence(id,"agency_contact",now,loc,text,text,true)
          remember(n,"Iniciou conversa com o grupo.")
          publish(text)
        }else if(others.isNotEmpty()){
          val peer=others.sortedBy{it.id}.first()
          val text=n.name+" conversou com "+peer.name+" em "+loc+" sobre acontecimentos locais."
          occurrences[id]=WorldOccurrence(id,"agency_contact",now,loc,text)
          remember(n,text);remember(peer,text)
        }
        cooldowns[n.id]=now+120
      }
      nextPulse=now+30
    }
    // A follow-up becomes visible only through the actual initiating NPC.
    // It is not teleported into the player's knowledge from a remote location.
    if(observable){
      val update=leads.values.filter{it.offered&&it.resolutionClue.isBlank()&&it.stage>it.reportedStage}.sortedBy{it.due}.firstOrNull{l->
        active.any{it.id==l.npcId&&it.id in cast&&current(it)&&mind(it).trust>=40&&mind(it).fear<65}
      }
      if(update!=null){
        val n=active.first{it.id==update.npcId}
        publish(n.name+(if(update.stage==1)" comenta que "+update.followup else " explica que "+update.pause))
        leads[update.id]=update.copy(reportedStage=update.stage)
      }
    }
    // Known reports can reach the group on ordinary turns, without a special
    // rumor query. Exactly one unreported item per pulse; a named speaker
    // must really be present and know the fact. No secrets are sourced here.
    if(observable&&now>= (agency.nextPulse.takeIf{it>0}?:before.worldElapsedMinutes+15)){
      val offered=active.filter{it.id in cast&&current(it)&&known(it)}.sortedBy{it.id}.firstNotNullOfOrNull{n->
        val m=mind(n)
        if(m.trust<40||m.fear>=65)null else m.known.entries.sortedBy{it.key}.firstNotNullOfOrNull{(id,confidence)->
          val lead=leads[id]?:return@firstNotNullOfOrNull null
          if(lead.offered||confidence<35)null else Triple(n,lead,confidence)
        }
      }
      if(offered!=null){
        val(n,l,confidence)=offered
        val fact=facts[l.id]
        if(fact!=null){
          val report=n.name+(if(confidence==100)" conta que presenciou: " else " comenta um relato não confirmado: ")+fact.text
          rumors+=report
          leads[l.id]=l.copy(offered=true)
          remember(n,"Compartilhou notícia com o grupo.")
        }
      }
    }
    val retained=facts.values.toList().takeLast(100).associateBy{it.id}
    val events=(occurrences.values.filter{it.kind=="threat"}+occurrences.values.filter{it.kind!="threat"}.takeLast(100)).associateBy{it.id}
    return Projection(after.copy(worldNews=news.distinct().takeLast(100),worldRumors=rumors.distinct().takeLast(100)),
      gm.copy(social=SocialWorldState(minds.mapValues{(_,m)->m.copy(known=m.known.filterKeys{it in retained})},retained),
        civic=gm.civic.copy(occurrences=events,agency=AgencyState(nextPulse,cooldowns.filterKeys{it in gm.npcs},leads.values.toList().takeLast(30).associateBy{it.id}))))
  }
}
