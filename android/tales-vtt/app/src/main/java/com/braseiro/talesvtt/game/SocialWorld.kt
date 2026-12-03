package com.braseiro.talesvtt.game

import org.json.JSONObject
import org.json.JSONArray
import kotlin.math.abs

/** All cognition and unreported knowledge are GM-private and persist with the campaign. */
data class NpcMind(val trust:Int=50,val fear:Int=0,val suspicion:Int=0,val emotion:String="calmo",
  val goalMinutes:Int=0,val lastContact:String="",val memories:List<String> = emptyList(),val known:Map<String,Int> = emptyMap(),val goalKey:String="",val completedGoal:String="") {
  fun json()=JSONObject().put("trust",trust).put("fear",fear).put("suspicion",suspicion).put("emotion",emotion)
    .put("goalMinutes",goalMinutes).put("lastContact",lastContact).put("memories",JSONArray(memories)).put("known",JSONObject(known)).put("goalKey",goalKey).put("completedGoal",completedGoal)
  companion object {
    fun read(o:JSONObject):NpcMind {
      val k=o.optJSONObject("known")?:JSONObject()
      val m=o.optJSONArray("memories")?:JSONArray()
      return NpcMind(o.optInt("trust",50).coerceIn(0,100),o.optInt("fear").coerceIn(0,100),
        o.optInt("suspicion").coerceIn(0,100),o.optString("emotion","calmo").take(80),
        o.optInt("goalMinutes").coerceAtLeast(0),o.optString("lastContact").take(240),
        (0 until m.length()).map{m.optString(it).take(300)}.takeLast(30),
        k.keys().asSequence().take(100).associateWith{k.optInt(it).coerceIn(0,100)},o.optString("goalKey"),o.optString("completedGoal"))
    }
  }
}
data class SocialFact(val id:String,val text:String,val origin:String,val minute:Long,val witnesses:Set<String>) {
  fun json()=JSONObject().put("id",id).put("text",text).put("origin",origin).put("minute",minute).put("witnesses",JSONArray(witnesses.toList()))
  companion object { fun read(o:JSONObject):SocialFact {
    val a=o.optJSONArray("witnesses")?:JSONArray()
    return SocialFact(o.getString("id"),o.getString("text").take(500),o.getString("origin").take(240),o.getLong("minute"),(0 until a.length()).map{a.getString(it)}.toSet())
  }}
}
data class SocialWorldState(val minds:Map<String,NpcMind> = emptyMap(),val facts:Map<String,SocialFact> = emptyMap()) {
  fun json()=JSONObject().put("minds",JSONObject().apply{minds.forEach{(k,v)->put(k,v.json())}})
    .put("facts",JSONArray(facts.values.map{it.json()}))
  companion object { fun read(o:JSONObject):SocialWorldState {
    val m=o.optJSONObject("minds")?:JSONObject()
    val f=o.optJSONArray("facts")?:JSONArray()
    return SocialWorldState(m.keys().asSequence().take(500).associateWith{NpcMind.read(m.getJSONObject(it))},
      (0 until f.length()).map{SocialFact.read(f.getJSONObject(it))}.takeLast(100).associateBy{it.id})
  }}
}
object SocialWorld {
  fun goalKey(p:NpcDirectoryEntry):String=java.util.UUID.nameUUIDFromBytes((p.id+"|"+p.goal+"|"+p.goalLocation+"|"+p.goalMinutes+"|"+p.goalResult).toByteArray(Charsets.UTF_8)).toString()
  data class Projection(val game:GameState,val gm:GmPrivateState)
  fun project(before:GameState,old:GmPrivateState,after:GameState,gm:GmPrivateState,intent:MotorIntent,packet:MotorPacket):Projection {
    val elapsed=(after.worldElapsedMinutes-before.worldElapsedMinutes).coerceIn(0,1440).toInt()
    if(elapsed==0 || packet.actions.none{it is MotorAction.Narration}) return Projection(after,gm)
    val now=after.worldElapsedMinutes
    val minds=gm.social.minds.filterKeys{it in gm.npcs}.toMutableMap()
    val facts=gm.social.facts.toMutableMap()
    val active=gm.npcs.values.filter{HumanMasterTurn.fold(it.status) in setOf("active","ativo","ativa") && before.npcDirectory[it.id]?.archived!=true}
    val observed=after.scene.presentNpcs.map{it.id}.toSet()
    val actuallyPresent=before.scene.presentNpcs.map{it.id}.toSet().intersect(observed)
    val spoken=intent.text.orEmpty()
    fun location(n:PrivateNpc):String=gm.locations[n.location]?.name ?: n.location
    fun memory(m:NpcMind,s:String)=m.copy(memories=(m.memories+s.take(300)).takeLast(30))
    fun seed(n:PrivateNpc):NpcMind {
      val p=before.npcDirectory[n.id]
      return NpcMind(trust=p?.initialTrust?:50,fear=p?.initialFear?:0,suspicion=p?.initialSuspicion?:0)
    }
    for(n in active) {
      var m=minds[n.id]?:seed(n)
      val profile=before.npcDirectory[n.id]
      if(profile!=null && profile.goal.isNotBlank()){
        val key=goalKey(profile)
        if(m.goalKey!=key)m=m.copy(goalKey=key,goalMinutes=if(m.goalKey.isBlank())m.goalMinutes else 0,completedGoal="")
      }
      // Contact is evidenced by persistent physical presence and a named, social action.
      val contacted=n.id in actuallyPresent && HumanMasterTurn.mentions(spoken,n.name) &&
        Regex("\\b(converso|conversar|falo|pergunto|perguntar|ajudo|ajudar|ameaco|ameacar)\\b").containsMatchIn(HumanMasterTurn.fold(spoken))
      if(contacted) {
        val hostile=Regex("\\b(ameaco|ameacar)\\b").containsMatchIn(HumanMasterTurn.fold(spoken))
        val helpful=Regex("\\b(ajudo|ajudar)\\b").containsMatchIn(HumanMasterTurn.fold(spoken))
        m=m.copy(trust=(m.trust+if(hostile)-8 else if(helpful)2 else 0).coerceIn(0,100),
          fear=(m.fear+if(hostile)10 else 0).coerceIn(0,100),suspicion=(m.suspicion+if(hostile)6 else 0).coerceIn(0,100),
          lastContact=after.scene.location+" • dia "+after.worldDay+" "+after.scene.time)
        m=memory(m,"Contato confirmado com "+before.kid.name+" em "+after.scene.location)
      }
      // Goals accrue effort only, not invented success or mechanical rewards.
      val prior=old.npcs[n.id]
      val stable=prior!=null && prior.location==n.location && prior.status==n.status
      val goalPlace=profile?.goalLocation.orEmpty()
      val start=LocalLivingWorld.minute(before.scene.time)?:0
      val crossed=profile?.let{p->runCatching{LocalLivingWorld.slots(p.schedule).any{slot-> (1..elapsed).any{(start+it)%1440==slot.start} }}.getOrDefault(true)}?:false
      if(stable && !crossed && n.id !in observed && profile!=null && profile.goal.isNotBlank() && goalPlace.isNotBlank() && location(n).equals(goalPlace,true)) {
        val cap=profile.goalMinutes.coerceIn(1,10080)
        val next=(m.goalMinutes+elapsed).coerceAtMost(cap)
        if(m.goalMinutes<cap && next==cap) m=memory(m,if(profile.goalResult.isNotBlank()) "Atividade concluída: "+profile.goalResult else "Tempo planejado dedicado a: "+profile.goal+"; resultado ainda não confirmado.")
        m=m.copy(goalMinutes=next,completedGoal=if(next==cap&&profile.goalResult.isNotBlank())m.goalKey else m.completedGoal)
      }
      m=m.copy(emotion=when{m.fear>=65->"assustado";m.suspicion>=65->"desconfiado";m.trust>=75->"receptivo";else->"calmo"})
      minds[n.id]=m
    }
    // Only a newly revealed clue, explicitly located at this scene, can seed witnessed information.
    for(id in packet.actions.filterIsInstance<MotorAction.RevealClue>().map{it.clueId}.distinct()) {
      val clue=gm.clues[id]?:continue
      val place=gm.locations[clue.location]?.name ?: clue.location
      if(place.isBlank() || !place.equals(after.scene.location,true) || clue.title !in after.revealed.clues || clue.title in before.revealed.clues) continue
      val witnesses=actuallyPresent.intersect(minds.keys)
      if(witnesses.isEmpty() || id in facts) continue
      val fact=SocialFact(id,clue.title.take(500),place,now,witnesses)
      facts[id]=fact
      witnesses.forEach{w->val m=minds.getValue(w);minds[w]=memory(m.copy(known=m.known+(id to 100)),"Presenciou: "+fact.text)}
    }
    // One hop per completed turn. Require real co-location for the entire interval and an hour boundary.
    val knownAtStart=old.social.minds
    val stable=active.filter{n->
      val prior=old.npcs[n.id]
      val p=before.npcDirectory[n.id]
      val start=LocalLivingWorld.minute(before.scene.time)?:0
      val crossed=p?.let{runCatching{LocalLivingWorld.slots(it.schedule).any{slot->(1..elapsed).any{step->(start+step)%1440==slot.start}}}.getOrDefault(true)}?:true
      prior!=null && prior.location==n.location && prior.status==n.status && n.location.isNotBlank() && !crossed
    }
    if(before.worldElapsedMinutes/60<now/60) {
      stable.groupBy{location(it)}.values.forEach{group->
        for(sender in group.sortedBy{it.id}) {
          val profile=before.npcDirectory[sender.id]?:continue
          val knowledge=knownAtStart[sender.id]?.known.orEmpty()
          if(profile.sociability<40) continue
          for(receiver in group.sortedBy{it.id}) {
            if(receiver.id==sender.id) continue
            val m=minds[receiver.id]?:continue
            val factId=knowledge.keys.sorted().firstOrNull{it in facts && it !in m.known && (knowledge[it]?:0)>=35}?:continue
            val gate=(sender.id+"|"+receiver.id+"|"+factId+"|"+(now/60)).hashCode().toLong().let{abs(it)%100}
            if(gate>=profile.sociability) continue
            val confidence=((knowledge[factId]?:100)-15).coerceAtLeast(20)
            minds[receiver.id]=memory(m.copy(known=(m.known+(factId to confidence)).entries.toList().takeLast(100).associate{it.toPair()}),
              "Ouviu relato de "+sender.name+": "+facts.getValue(factId).text)
          }
        }
      }
    }
    val publicReports=mutableListOf<String>()
    if(Regex("\\b(converso|conversar|pergunto|perguntar|falo|rumores|noticias)\\b").containsMatchIn(HumanMasterTurn.fold(spoken))) {
      for(n in active.filter{it.id in actuallyPresent && HumanMasterTurn.mentions(spoken,it.name)}) {
        val m=minds[n.id]?:continue
        if(m.trust<40 || m.fear>=65)continue
        val f=m.known.entries.sortedByDescending{it.value}.firstOrNull{it.key in facts && it.value<100}?:continue
        val fact=facts.getValue(f.key)
        // Facts here are already publicly revealed clues; no secret content is copied.
        publicReports.add(n.name+" ouviu um relato sobre "+fact.text+" (não confirmado).")
      }
    }
    val retained=facts.values.toList().takeLast(100).associateBy{it.id}
    return Projection(after.copy(worldRumors=(after.worldRumors+publicReports).distinct().takeLast(100)),
      gm.copy(social=SocialWorldState(minds.mapValues{(_,m)->m.copy(known=m.known.filterKeys{it in retained})},retained)))
  }
}
