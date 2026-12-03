package com.braseiro.talesvtt.game

/** A legacy save has no individual positions: initialize all members at its last
 * confirmed scene. Subsequent movement affects only the explicitly declared actors. */
object PartyPosition {
  fun location(s:GameState,m:GroupMemberState):String = m.location.ifBlank { s.scene.location }
  fun present(s:GameState):List<GroupMemberState> = s.group.members.filter { location(s,it).equals(s.scene.location,true) }
  fun isPresent(s:GameState,name:String)=present(s).any { it.name.equals(name,true) }
  fun initialize(s:GameState)=s.copy(group=s.group.copy(members=s.group.members.map { it.copy(location=s.scene.location) }))
  fun migrate(s:GameState)=s.copy(group=s.group.copy(members=s.group.members.map { it.copy(location=location(s,it)) }))
  fun move(before:GameState,after:GameState,intent:MotorIntent?):GameState {
    if(before.scene.location.equals(after.scene.location,true)) return after
    val declared=if(intent?.type in setOf("test_result","extended_test_result")) before.lastPlayerAction.orEmpty() else intent?.text.orEmpty()
    val collective=HumanMasterTurn.fold(declared).let { Regex("^(?:nos |todos nos |todos juntos |vamos |nosso grupo |quero que todos |quero que nos )").containsMatchIn(it) }
    val members=after.group.members.map { m ->
      val old=before.group.members.firstOrNull { it.name.equals(m.name,true) } ?: m
      val from=location(before,old)
      val moves=m.name.equals(before.kid.name,true) || (collective && old.control==CharacterControl.MANUAL && from.equals(before.scene.location,true))
      m.copy(location=if(moves) after.scene.location else from)
    }
    return after.copy(group=after.group.copy(members=members),companionProposals=after.companionProposals.filter { proposal -> members.any { it.name.equals(proposal.actor,true) && it.location.equals(after.scene.location,true) } })
  }
  fun focus(s:GameState,kid:KidState):GameState {
    val member=s.group.members.firstOrNull { it.name.equals(kid.name,true) } ?: return s
    val destination=location(s,member)
    if(destination.equals(s.scene.location,true)) return s.copy(kid=kid,lastError=null)
    // Do not replay old prose as if it were happening now, or move the rest of the party.
    return migrate(s).copy(kid=kid,scene=s.scene.copy(location=destination,presentNpcs=emptyList(),importedImageUri=null,
      observation="",narrative=listOf("${kid.name}, você está em $destination. O que pretende fazer?"),choices=emptyList()),
      lastPlayerAction=null,actionDraft="",lastError=null)
  }
}

data class MapPosition(val x:Float,val y:Float) {
  init { require(x.isFinite() && y.isFinite() && x in 0f..1f && y in 0f..1f) }
}
object RevealedGeography {
  fun assign(s:GameState,location:String,x:Float,y:Float):GameState {
    val known=places(s).firstOrNull { it.equals(location,true) } ?: error("Local não descoberto.")
    return s.copy(mapPositions=s.mapPositions+(known to MapPosition(x,y)))
  }
  fun places(s:GameState):List<String> = (s.revealed.locations+s.routeHistory+s.scene.location+ s.group.members.map { PartyPosition.location(s,it) }).filter { it.isNotBlank() }.distinctBy { HumanMasterTurn.fold(it) }
  fun routeSegments(s:GameState):List<Pair<String,String>> = s.routeHistory.zipWithNext().filter { (a,b) -> !a.equals(b,true) }
}
