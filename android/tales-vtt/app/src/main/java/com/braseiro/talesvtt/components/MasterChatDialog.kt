package com.braseiro.talesvtt.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import com.braseiro.talesvtt.game.GameState
import com.braseiro.talesvtt.game.MotorRuntimeStatus
import com.braseiro.talesvtt.ui.theme.AppTheme

val LocalOpenMasterChat = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable fun MasterChatDialog(state:GameState,status:MotorRuntimeStatus,onQuestion:(String)->Unit,onDismiss:()->Unit) {
  var question by rememberSaveable { mutableStateOf("") }
  AlertDialog(onDismissRequest=onDismiss,title={Text("Chat com o Mestre")},text={
    Column(Modifier.fillMaxWidth()) {
      Text("Dúvidas sobre regras ou situação atual, sem avançar a cena.",style=AppTheme.typography.bodySmall)
      val scroll=rememberScrollState()
      LaunchedEffect(state.masterChat.size,status.questionPreview) { scroll.scrollTo(scroll.maxValue) }
      Column(Modifier.heightIn(max=280.dp).verticalScroll(scroll)) {
        state.masterChat.forEach { e -> Text("Você: ${e.question}"); Text("Mestre: ${e.answer}"); Spacer(Modifier.height(8.dp)) }
        if(status.questionBusy) Text(status.questionPreview.ifBlank { "Mestre pensando…" })
        if(status.questionError.isNotBlank()) Text(status.questionError)
      }
      OutlinedTextField(value=question,onValueChange={question=it},label={Text("Sua dúvida")},modifier=Modifier.fillMaxWidth().testTag("master_chat_input"),maxLines=4)
    }
  },confirmButton={
    TextButton(enabled=question.isNotBlank() && !status.busy && !status.questionBusy,onClick={onQuestion(question);question=""},modifier=Modifier.testTag("master_chat_send")){Text("Enviar")}
  },dismissButton={TextButton(onClick=onDismiss){Text("Fechar")}})
}
