package com.braseiro.talesvtt.components
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.braseiro.talesvtt.game.GameState
import com.braseiro.talesvtt.game.SessionJournal
import com.braseiro.talesvtt.ui.theme.AppTheme

@Composable fun SessionJournalDialog(state:GameState,onRestore:(Int)->Unit={},canRestore:Boolean=true,onDismiss:()->Unit) {
  var confirm by rememberSaveable { mutableStateOf<Int?>(null) }
  val entries=SessionJournal.entries(state)
  if(confirm!=null) AlertDialog(onDismissRequest={confirm=null},title={Text("Voltar a esta cena?")},text={Text("O estado mecânico, as fichas e a memória do Mestre serão restaurados. Ações posteriores serão descartadas. Faça um backup antes, se quiser preservá-las.")},confirmButton={TextButton(onClick={val i=confirm;confirm=null;if(i!=null){onRestore(i);onDismiss()}}){Text("Restaurar cena")}},dismissButton={TextButton(onClick={confirm=null}){Text("Cancelar")}})
  else AlertDialog(onDismissRequest=onDismiss,title={Text("Diário da sessão")},text={
    if(entries.isEmpty()) Text("Ainda não há uma narração registrada nesta sessão.")
    else LazyColumn(modifier=Modifier.fillMaxWidth().heightIn(max=420.dp).testTag("session_journal"),verticalArrangement=Arrangement.spacedBy(12.dp)) {
      itemsIndexed(entries.asReversed()) { index,beat ->
        Column(Modifier.fillMaxWidth().testTag("journal_entry_"+index),verticalArrangement=Arrangement.spacedBy(5.dp)) {
          Text(beat.action,style=AppTheme.typography.cardTitle,color=AppTheme.colors.accentCyan)
          Text("${beat.actor} • ${beat.location}",style=AppTheme.typography.bodySmall)
          if(beat.action==SessionJournal.RECOVERED) Text("Texto existente no salvamento. As cenas anteriores não registradas não podem ser recuperadas.",style=AppTheme.typography.caption)
          Text(beat.prose,style=AppTheme.typography.body)
          val original=entries.lastIndex-index
          if(original in state.journalRestorePoints) TextButton(onClick={confirm=original},enabled=canRestore && original<entries.lastIndex,modifier=Modifier.testTag("restore_scene_"+original)){Text(if(original==entries.lastIndex) "Cena atual" else "VOLTAR A ESTA CENA")}
          else Text("Registro de leitura • sem ponto de retorno",style=AppTheme.typography.caption)
          if(index<entries.lastIndex) HorizontalDivider()
        }
      }
    }
  },confirmButton={TextButton(onClick=onDismiss){Text("Fechar")}})
}
