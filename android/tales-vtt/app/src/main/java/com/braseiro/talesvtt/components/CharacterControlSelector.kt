package com.braseiro.talesvtt.components
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.braseiro.talesvtt.game.CharacterControl
import com.braseiro.talesvtt.ui.theme.AppTheme
@Composable fun CharacterControlSelector(control:CharacterControl,locked:Boolean,onChange:(CharacterControl)->Unit) {
  CharacterControl.entries.forEach { mode ->
    OutlinedButton(onClick={onChange(mode)},enabled=!locked,modifier=Modifier.fillMaxWidth().testTag("control_"+mode.name)){
      Text((if(control==mode) "✓ " else "")+mode.label)
    }
  }
  Text(when(control) {
    CharacterControl.MANUAL -> "Você declara as ações."
    CharacterControl.MASTER -> "O Mestre decide as ações; os testes usam as regras locais."
    CharacterControl.CURATED -> "O Mestre propõe; você aprova ou recusa antes da ação."
  },style=AppTheme.typography.bodySmall)
}
