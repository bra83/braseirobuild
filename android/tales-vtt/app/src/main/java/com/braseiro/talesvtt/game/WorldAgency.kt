package com.braseiro.talesvtt.game

import org.json.JSONObject
import org.json.JSONArray

/** Small, persistent autonomous social simulation. All spontaneous facts originate
 * in a concrete event involving already established NPCs/locations. */
data class AgencyLead(val id:String,val npcId:String,val location:String,val created:Long,
  val due:Long,val stage:Int=0,val witnessIds:Set<String> = emptySet(),val offered:Boolean=false) {
  fun json()=JSONObject().put("id",id).put("npc",npcId).put("location",location).put("created",created)
    .put("due",due).put("stage",stage).put("witnesses",JSONArray(witnessIds.toList())).put("offered",offered)
  companion object { fun read(o:JSONObject):AgencyLead {
    val a=o.optJSONArray("witnesses")?:JSONArray()
    return AgencyLead(o.getString("id"),o.getString("npc"),o.getString("location"),o.getLong("created"),
      o.getLong("due"),o.optInt("stage").coerceIn(0,2),(0 until a.length()).map{a.getString(it)}.toSet(),o.optBoolean("offered"))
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
      if(l.stage>=2||now<l.due)continue
      val n=active.firstOrNull{it.id==l.npcId}
      if(n==null){
        // A GM-confirmed departure/inactivation prevents any fabricated later action.
        leads[l.id]=l.copy(stage=2);continue
      }
      if(l.stage==0){
        val next=l.copy(stage=1,due=l.due+120)
        leads[l.id]=next
        val eventId=l.id+":followup"
        occurrences[eventId]=WorldOccurrence(eventId,"agency_followup",now,place(n),
          n.name+" decidiu procurar uma segunda informação sobre o aviso sem assinatura.")
        remember(n,"Decidiu procurar a origem do aviso sem assinatura.")
      }else{
        leads[l.id]=l.copy(stage=2)
        val eventId=l.id+":closed"
        occurrences[eventId]=WorldOccurrence(eventId,"agency_followup",now,place(n),
          n.name+" encerrou a busca por ora, sem confirmar a origem do aviso.")
        remember(n,"Busca interrompida; origem do aviso continua desconhecida.")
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
        val open=leads.values.any{it.stage<2}
        // Authored, non-supernatural mini-mystery: the simulation creates an actual
        // unsigned notice as a world fact, rather than merely suggesting one to Gemini.
        // A notice is introduced only by an NPC at an established place.
        val id="agency:"+n.id+":"+now
        if(!open && social>=40 && (visible||others.isNotEmpty())){
          val text="Um aviso sem assinatura foi encontrado em "+loc+". A origem ainda é desconhecida."
          val witnesses=(others.map{it.id}+n.id).toSet()
          leads[id]=AgencyLead(id,n.id,loc,now,now+60,witnessIds=witnesses,offered=visible)
          facts[id]=SocialFact(id,text,loc,now,witnesses)
          remember(n,text,id)
          others.forEach{remember(it,text,id)}
          occurrences[id]=WorldOccurrence(id,"agency_mystery",now,loc,n.name+" encontrou um aviso sem assinatura. A origem permanece em aberto.",
            if(visible)n.name+" comenta: — Encontrei um aviso sem assinatura aqui. Não sei quem deixou. Se quiserem, podemos conversar sobre isso." else "",visible)
          if(visible)publish(occurrences.getValue(id).publicObservation)
        }else if(visible){
          // Direct initiative is a concrete invitation; never assume a reply.
          val text=if(mind(n).fear>=65) n.name+" hesita antes de perguntar: — Vocês viram alguma coisa diferente por aqui?"
            else n.name+" toma a iniciativa: — Ei, vocês têm um minuto? Queria saber o que anda acontecendo por aqui."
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
