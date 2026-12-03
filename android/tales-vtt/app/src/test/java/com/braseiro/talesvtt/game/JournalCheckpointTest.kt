package com.braseiro.talesvtt.game
import org.junit.Assert.*
import org.junit.Test
class JournalCheckpointTest {
 @Test fun restoreKeepsExactDiceResourcesAndPrivateFacts() {
   val first=PartyPosition.initialize(GameState()).let { it.copy(activeTest=it.kid.testForSkill("Ouvir","Investigação",1),testResolution=TestResolution(listOf(6,2),1),narrativeJournal=listOf(NarrativeBeat("Mestre","Teste","Escola","Você escuta."))) }
   val gm=GmPrivateState(worldFacts=mapOf("x" to PrivateWorldFact("x","pista","original")))
   val saved=gm.copy(journalCheckpoints=JournalCheckpoints.capture(first,gm,null,null))
   val next=first.copy(kid=first.kid.copy(luck=0),activeTest=null,testResolution=null,narrativeJournal=first.narrativeJournal+NarrativeBeat("Mestre","Depois","Bosque","Você chegou."))
   val newer=saved.copy(worldFacts=emptyMap())
   val restored=JournalCheckpoints.restore(next,newer,null,0)
   assertEquals(first.kid,restored.game.kid)
   assertEquals(first.testResolution,restored.game.testResolution)
   assertEquals(first.activeTest,restored.game.activeTest)
   assertEquals(first.narrativeJournal,restored.game.narrativeJournal)
   assertEquals(gm.worldFacts,restored.gmPrivate.worldFacts)
   assertEquals(setOf(0),restored.game.journalRestorePoints)
   val roundTrip=GmPrivateSnapshotCodec.decode(GmPrivateSnapshotCodec.encode(saved))!!
   assertEquals(saved.journalCheckpoints,roundTrip.journalCheckpoints)
 }
 @Test fun alteredHistoryOrOtherAdventureCannotRestore() {
   val s=GameState().copy(narrativeJournal=listOf(NarrativeBeat("Mestre","A","Escola","Original")))
   val gm=GmPrivateState()
   val stored=gm.copy(journalCheckpoints=JournalCheckpoints.capture(s,gm,null,null))
   assertTrue(JournalCheckpoints.available(s,stored,"other").isEmpty())
   val changed=s.copy(narrativeJournal=listOf(s.narrativeJournal.single().copy(prose="Mudado")))
   assertTrue(JournalCheckpoints.available(changed,stored,null).isEmpty())
   assertTrue(runCatching{JournalCheckpoints.restore(changed,stored,null,0)}.isFailure)
 }
 @Test fun boundedCheckpointHistoryDoesNotTruncateJournal() {
   var s=GameState();var gm=GmPrivateState()
   repeat(15) { i ->
     s=s.copy(narrativeJournal=s.narrativeJournal+NarrativeBeat("Mestre","Ação $i","Escola","Cena $i"))
     gm=gm.copy(journalCheckpoints=JournalCheckpoints.capture(s,gm,null,null))
   }
   assertEquals(15,s.narrativeJournal.size)
   assertEquals(12,gm.journalCheckpoints.size)
   assertEquals((3..14).toSet(),JournalCheckpoints.available(s,gm,null))
 }
}
