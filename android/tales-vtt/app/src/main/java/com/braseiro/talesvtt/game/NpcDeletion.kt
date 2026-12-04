package com.braseiro.talesvtt.game

/** Deletion is scoped to this saved world. Historical narration and evidence remain
 * intact. Suppression markers contain only the removed id and name. */
object NpcDeletion {
  data class Projection(val game:GameState,val gm:GmPrivateState)
  fun isDeleted(s:GameState,id:String,name:String):Boolean =
    id in s.deletedNpcs || s.deletedNpcs.values.any{HumanMasterTurn.fold(it)==HumanMasterTurn.fold(name)}
  fun restoreMarkers(s:GameState,entries:Collection<NpcDirectoryEntry>):Map<String,String> {
    val ids=entries.map{it.id}.toSet()
    val names=entries.map{HumanMasterTurn.fold(it.name)}.toSet()
    return s.deletedNpcs.filterNotEntry{it.key in ids||HumanMasterTurn.fold(it.value) in names}
  }
  private fun <K,V> Map<K,V>.filterNotEntry(predicate:(Map.Entry<K,V>)->Boolean):Map<K,V> =
    entries.filterNot(predicate).associate{it.key to it.value}
  fun delete(s:GameState,gm:GmPrivateState,ids:Set<String>):Projection {
    require(ids.isNotEmpty()&&ids.all{it in s.npcDirectory}){"Seleção de NPCs inválida."}
    require(ids.none{id->s.group.members.any{it.name.equals(s.npcDirectory.getValue(id).name,true)}||
      s.kid.name.equals(s.npcDirectory.getValue(id).name,true)}){"Personagens jogáveis não podem ser excluídos aqui."}
    val deleted=s.deletedNpcs+ids.associateWith{s.npcDirectory.getValue(it).name}
    val directory=s.npcDirectory-ids
    val agency=gm.civic.agency
    val leads=agency.leads.filterValues{it.npcId !in ids}.mapValues{(_,l)->l.copy(witnessIds=l.witnessIds-ids)}
    val facts=gm.social.facts.mapValues{(_,f)->f.copy(witnesses=f.witnesses-ids)}
    val next=s.copy(npcDirectory=directory,npcPortraits=s.npcPortraits-ids,deletedNpcs=deleted,
      civicSites=s.civicSites.mapValues{(_,site)->site.copy(members=site.members-ids)},
      scene=s.scene.copy(presentNpcs=s.scene.presentNpcs.filterNot{it.id in ids}))
    val privateNext=gm.copy(npcs=gm.npcs-ids,social=gm.social.copy(minds=gm.social.minds-ids,facts=facts),
      civic=gm.civic.copy(npcMoney=gm.civic.npcMoney-ids,agency=agency.copy(cooldowns=agency.cooldowns-ids,leads=leads)))
    return Projection(next,privateNext)
  }
}
