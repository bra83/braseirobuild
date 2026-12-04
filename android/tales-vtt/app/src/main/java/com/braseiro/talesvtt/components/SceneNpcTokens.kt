package com.braseiro.talesvtt.components

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import com.braseiro.talesvtt.game.SceneNpc
import com.braseiro.talesvtt.ui.theme.AppTheme

@Composable fun SceneNpcTokens(cast:List<SceneNpc>,portraits:Map<String,String>,onPortrait:(String,Uri)->Unit) {
  var target by rememberSaveable { mutableStateOf("") }
  val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if(uri!=null && target.isNotBlank()) onPortrait(target,uri)
    target=""
  }
  if(cast.isEmpty()) return
  Text("NPCs presentes • toque para importar retrato",style=AppTheme.typography.bodySmall)
  Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("scene_npc_tokens"),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
    cast.forEach { npc -> key(npc.id) {
      val image=remember(portraits[npc.id]) { runCatching { Base64.decode(portraits[npc.id].orEmpty(),Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it,0,it.size)?.asImageBitmap() } }.getOrNull() }
      Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.width(72.dp).clickable { target=npc.id; picker.launch(arrayOf("image/*")) }) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(AppTheme.colors.surfaceSecondary).testTag("npc_token_"+npc.id),contentAlignment=Alignment.Center) {
          if(image!=null) Image(image,"Retrato de "+npc.name,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize().testTag("npc_portrait_"+npc.id))
          else Text(npc.name.split(' ').take(2).joinToString(""){it.take(1).uppercase()},style=AppTheme.typography.cardTitle)
        }
        Text(npc.name,style=AppTheme.typography.caption,maxLines=2)
      }
    }}
  }
}
