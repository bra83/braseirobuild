package com.braseiro.talesvtt.game

/** Sequential commits, one initiative per eligible companion per round.
 * Curated companions only propose; manual companions are never scheduled. */
data class CompanionRound(val origin:String,val remaining:List<String>) {
  companion object {
    fun plan(s:GameState):CompanionRound? {
      if(s.activeTest!=null || s.extended.active || s.endingMode!=EndingMode.NONE)return null
      val eligible=PartyPosition.present(s).filter{!it.name.equals(s.kid.name,true) && !it.broken && it.control!=CharacterControl.MANUAL && (it.control!=CharacterControl.CURATED || s.companionProposals.none{p->p.actor.equals(it.name,true)})}.map{it.name}.distinct()
      return if(eligible.isEmpty())null else CompanionRound(s.kid.name,eligible)
    }
  }
  fun complete(name:String):CompanionRound {
    require(remaining.firstOrNull()?.equals(name,true)==true)
    return copy(remaining=remaining.drop(1))
  }
}
