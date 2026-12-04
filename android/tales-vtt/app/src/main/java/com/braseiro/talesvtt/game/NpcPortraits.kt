package com.braseiro.talesvtt.game

/** Stable ID wins. For legacy saves with a duplicate ID created by the GM,
 * reuse an existing portrait only when there is exactly one matching image.
 * Never borrow from a different name or an archived/deleted profile. */
object NpcPortraits {
  fun resolve(s:GameState,id:String,name:String):String? {
    if(NpcDeletion.isDeleted(s,id,name)||s.npcDirectory[id]?.archived==true)return null
    s.npcPortraits[id]?.takeIf{it.isNotBlank()}?.let{return it}
    val folded=HumanMasterTurn.fold(name)
    if(folded.isBlank())return null
    return s.npcDirectory.values.filter{!it.archived&&HumanMasterTurn.fold(it.name)==folded}
      .mapNotNull{s.npcPortraits[it.id]?.takeIf{p->p.isNotBlank()}}.distinct().singleOrNull()
  }
  fun forScene(s:GameState):Map<String,String> = s.scene.presentNpcs.mapNotNull{n->
    resolve(s,n.id,n.name)?.let{n.id to it}
  }.toMap()
}
