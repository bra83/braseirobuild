package com.braseiro.talesvtt.game

import com.braseiro.talesvtt.data.KidJsonCodec

/** The selected character is only the current focus. Each other member has its
 * own saved sheet. Never substitute another character's image or relationships. */
object GroupRoster {
  data class Entry(val member:GroupMemberState,val sheet:KidState?) {
    val archetype:String get()=sheet?.archetype?:member.archetype
    val portraitAsset:String get()=sheet?.portraitAssetKey?:member.portraitAssetKey
    val portraitImage:String? get()=sheet?.portraitImageBase64
  }
  data class View(val entries:List<Entry>,val relationships:List<GroupRelationshipState>)
  fun view(s:GameState):View {
    val entries=s.group.members.map { m ->
      val sheet=if(m.name.equals(s.kid.name,true))s.kid else s.characterSheets.entries
        .singleOrNull{it.key.equals(m.name,true)}?.value?.let{raw->
          runCatching{KidJsonCodec.decodeForProfile(raw,s.rulesProfile)}.getOrNull()?.takeIf{it.name.equals(m.name,true)}
        }
      Entry(m,sheet)
    }
    fun resolve(name:String):String? {
      val key=HumanMasterTurn.fold(name.trim())
      if(key.isBlank())return null
      val full=entries.filter{HumanMasterTurn.fold(it.member.name)==key}
      if(full.size==1)return full.single().member.name
      return entries.filter{HumanMasterTurn.fold(it.member.name.substringBefore(' '))==key}.singleOrNull()?.member?.name
    }
    val derived=entries.flatMap{e->
      e.sheet?.relationships.orEmpty().mapNotNull{r->
        val target=resolve(r.name)?:return@mapNotNull null
        if(target.equals(e.member.name,true)||r.description.isBlank())null
        else GroupRelationshipState(e.member.name,r.description.trim(),target)
      }
    }
    return View(entries,derived.distinctBy{HumanMasterTurn.fold(it.left+"|"+it.relation+"|"+it.right)})
  }
  fun synchronize(s:GameState):GameState {
    val v=view(s)
    return s.copy(group=s.group.copy(members=v.entries.map{e->
      e.member.copy(archetype=e.archetype,portraitAssetKey=e.portraitAsset)
    },relationships=v.relationships))
  }
}
