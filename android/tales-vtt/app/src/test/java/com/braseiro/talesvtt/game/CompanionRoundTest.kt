package com.braseiro.talesvtt.game
import org.junit.Assert.*
import org.junit.Test
class CompanionRoundTest {
 @Test fun planExcludesManualAbsentBrokenAndPendingProposal() {
   val s=PartyPosition.initialize(GameState()).let { state -> state.copy(group=state.group.copy(members=state.group.members.mapIndexed { i,m -> when(i){1->m.copy(control=CharacterControl.MASTER);2->m.copy(control=CharacterControl.CURATED);3->m.copy(control=CharacterControl.MASTER,location="Casa");else->m} })) }
   val round=CompanionRound.plan(s)!!
   assertEquals(listOf(s.group.members[1].name,s.group.members[2].name),round.remaining)
   val resumed=GameSnapshotCodec.decode(GameSnapshotCodec.encode(s.copy(companionRound=round)))!!
   assertEquals(round,resumed.companionRound)
   assertEquals(listOf(s.group.members[2].name),round.complete(s.group.members[1].name).remaining)
   assertTrue(runCatching{round.complete(s.group.members[2].name)}.isFailure)
   assertEquals(listOf(s.group.members[1].name),CompanionRound.plan(s.copy(companionProposals=listOf(CompanionProposal(s.group.members[2].name,"Espero."))))!!.remaining)
 }
}
