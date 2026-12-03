package com.braseiro.talesvtt.game
import org.junit.Assert.*
import org.junit.Test
class FinalTurnContractTest {
 @Test fun riskyObstacleRequiresCorrectSkillNotTrivialAction() {
   val cases=mapOf("Tento passar sem ser visto pelos guardas" to "Furtividade","Forço a porta trancada" to "Força","Escalo o muro alto" to "Movimentação","Invado o terminal" to "Programação","Conserto o rádio quebrado" to "Mecânica")
   for((text,skill) in cases) assertEquals(text,skill,HumanMasterTurn.mandatoryTrouble(MotorIntent("free_action",text)))
   for(text in listOf("Abro a porta","Pedalo para casa","Posso consertar o rádio quebrado?","Olho pela janela")) assertNull(text,HumanMasterTurn.mandatoryTrouble(MotorIntent("free_action",text)))
 }
 @Test fun supportCannotChangeWorldOrInventory() {
   val s=GameState().let{it.copy(activeTest=it.kid.testForSkill("Examinar","Investigação",1))}
   val malicious=MotorPacket(actions=listOf(MotorAction.Message("Ajuda"),MotorAction.SecretWorldFactUpsert(PrivateWorldFact("x","local","falso"))))
   assertTrue(runCatching{HumanMasterTurn.prepare(s,GmPrivateState(),MotorIntent("help_request"),malicious)}.isFailure)
   val valid=MotorPacket(actions=listOf(MotorAction.Message("Ajuda"),MotorAction.ApproveHelp(s.group.members[1].name)))
   assertEquals(valid,HumanMasterTurn.prepare(s,GmPrivateState(),MotorIntent("help_request"),valid))
 }
}
