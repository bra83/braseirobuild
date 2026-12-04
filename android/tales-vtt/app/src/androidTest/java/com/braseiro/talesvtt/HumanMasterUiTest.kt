package com.braseiro.talesvtt

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.braseiro.talesvtt.components.*
import com.braseiro.talesvtt.game.*
import com.braseiro.talesvtt.ui.theme.TalesVttTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class HumanMasterUiTest {
 @get:Rule val compose=createComposeRule()
 @Test fun controlSelectionChangesActualState() {
   val control=mutableStateOf(CharacterControl.MANUAL)
   compose.setContent { TalesVttTheme { Column { CharacterControlSelector(control.value,false){control.value=it} } } }
   compose.onNodeWithTag("control_CURATED").performClick()
   compose.runOnIdle { assertEquals(CharacterControl.CURATED,control.value) }
   compose.onNodeWithTag("control_MASTER").performClick()
   compose.runOnIdle { assertEquals(CharacterControl.MASTER,control.value) }
 }
 @Test fun chatSendDoesNotInvokeAction() {
   var submitted=""
   val state=GameState()
   compose.setContent { TalesVttTheme { MasterChatDialog(state,MotorRuntimeStatus(),{submitted=it},{}) } }
   compose.onNodeWithTag("master_chat_input").performTextInput("Posso investigar?")
   compose.onNodeWithTag("master_chat_send").performClick()
   compose.runOnIdle { assertEquals("Posso investigar?",submitted); assertNull(state.activeTest) }
 }
 @Test fun departureRemovesTokenNotPortrait() {
   val cast=mutableStateOf(listOf(SceneNpc("eva","Eva")))
   val portraits=mapOf("eva" to "")
   compose.setContent { TalesVttTheme { Column { SceneNpcTokens(cast.value,portraits){_,_->} } } }
   compose.onNodeWithTag("npc_token_eva", useUnmergedTree = true).assertIsDisplayed()
   compose.runOnIdle { cast.value=emptyList() }
   compose.onNodeWithTag("npc_token_eva", useUnmergedTree = true).assertDoesNotExist()
   assertTrue(portraits.containsKey("eva"))
 }
 @Test fun legacySceneAppearsInJournalDialog() {
   val s=GameState().let { it.copy(scene=it.scene.copy(narrative=listOf("Anita, você ouve um rádio.")),narrativeJournal=emptyList()) }
   compose.setContent { TalesVttTheme { SessionJournalDialog(s){} } }
   compose.onNodeWithText(SessionJournal.RECOVERED).assertIsDisplayed()
   compose.onNodeWithText("Anita, você ouve um rádio.").assertIsDisplayed()
 }
 @Test fun livingWorldShowsCivicSiteAndPublicNews() {
   val site=CivicSite(id="school",name="Escola de Teste",location="Centro")
   val state=GameState(civicSites=mapOf(site.id to site),worldNews=listOf("Notícia pública de teste"))
   compose.setContent { TalesVttTheme {
     com.braseiro.talesvtt.screens.LivingWorldScreen(state,true,MotorRuntimeStatus(),{},{},{})
   } }
   compose.onNodeWithText("Escola de Teste • Escola").performScrollTo().assertIsDisplayed()
   compose.onNodeWithText("• Notícia pública de teste").performScrollTo().assertIsDisplayed()
 }
 @Test fun worldIntervalRequiresExplicitSelection() {
   var selected=0
   compose.setContent { TalesVttTheme {
     com.braseiro.talesvtt.screens.LivingWorldScreen(GameState(),true,MotorRuntimeStatus(),{},{},{},onInterval={selected=it;true})
   } }
   compose.onNodeWithText("Intervalo entre sessões").performScrollTo().performClick()
   compose.runOnIdle { assertEquals(0,selected) }
   compose.onNodeWithText("6 hora(s)").performClick()
   compose.runOnIdle { assertEquals(360,selected) }
 }
 @Test fun selectMultipleNpcsAndConfirmDeletion(){
   val a=NpcDirectoryEntry(id="a",name="Eva")
   val b=NpcDirectoryEntry(id="b",name="Karin")
   var deleted=emptySet<String>()
   val state=mutableStateOf(GameState(npcDirectory=mapOf("a" to a,"b" to b)))
   compose.setContent { TalesVttTheme {
     com.braseiro.talesvtt.screens.NpcDirectoryScreen(state.value,"",MotorRuntimeStatus(),{_,_->true},{},{_,_->},{_,_->},{Result.success(a)},{},
       onDelete={ids->deleted=ids;state.value=state.value.copy(npcDirectory=state.value.npcDirectory-ids);true})
   } }
   compose.onNodeWithText("SELECIONAR NPCs PARA EXCLUIR").performScrollTo().performClick()
   compose.onNodeWithText("Selecionar visíveis").performScrollTo().performClick()
   compose.onNodeWithText("EXCLUIR (2)").performScrollTo().performClick()
   compose.onNodeWithText("Excluir definitivamente").performClick()
   compose.runOnIdle{assertEquals(setOf("a","b"),deleted);assertTrue(state.value.npcDirectory.isEmpty())}
 }
}
