package com.braseiro.talesvtt.life
import com.braseiro.talesvtt.game.*
import org.junit.Assert.*
import org.junit.Test
class NpcAgendaTest {
 private val npc=AdventureNpc("eva","Eva",schedule=listOf(NpcScheduleEntry("08:00-17:00","school"),NpcScheduleEntry("17:00-22:00","home"),NpcScheduleEntry("22:00-08:00","home")))
 private val pkg=AdventurePackage("braseiro.adventure/v1","a1","tales-kids","loop","Teste",start=AdventureStart("school"),story=AdventureStory("Mistério"),locations=listOf(AdventureLocation("school","Escola"),AdventureLocation("home","Casa")),npcs=listOf(npc))
 private val state=GameState().let { it.copy(scene=it.scene.copy(location="Escola",time="16:55",presentNpcs=listOf(SceneNpc("eva","Eva")))) }
 private val gm=GmPrivateState(npcs=mapOf("eva" to PrivateNpc("eva","Eva",location="school")))
 @Test fun authoredSchedulesIncludeMidnightAndRejectUnknownPlaces() {
   assertEquals("school",NpcAgenda.scheduledLocation(npc,"16:59",setOf("school","home")))
   assertEquals("home",NpcAgenda.scheduledLocation(npc,"00:30",setOf("school","home")))
   assertNull(NpcAgenda.scheduledLocation(npc,"17:00",setOf("school")))
   assertNull(NpcAgenda.scheduledLocation(npc,"inválido",setOf("school","home")))
 }
 @Test fun clockTransitionMovesNpcButKeepsMemory() {
   val after=state.copy(scene=state.scene.copy(time="17:05"))
   val projected=NpcAgenda.project(state,gm,after,gm,pkg)
   assertEquals("home",projected.privateState.npcs["eva"]?.location)
   assertTrue(projected.game.scene.presentNpcs.isEmpty())
   assertTrue(projected.invalidCast)
   assertEquals("Eva",projected.privateState.npcs["eva"]?.name)
   assertEquals(state.kid,projected.game.kid)
 }
 @Test fun noTimeChangeNoMovementAndExplicitFictionTakesPrecedence() {
   assertEquals(gm,NpcAgenda.project(state,gm,state,gm,pkg).privateState)
   val changed=gm.copy(npcs=mapOf("eva" to gm.npcs.getValue("eva").copy(location="school",status="detida")))
   val after=state.copy(scene=state.scene.copy(time="17:05"))
   assertEquals(changed,NpcAgenda.project(state,gm,after,changed,pkg).privateState)
 }
}
