package com.braseiro.talesvtt.screens

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.braseiro.talesvtt.game.*
import kotlinx.coroutines.launch

@Composable
private fun WorldPage(title:String,onBack:()->Unit,content:@Composable ColumnScope.()->Unit) {
  Scaffold { padding ->
    Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
      verticalArrangement=Arrangement.spacedBy(10.dp)) {
      TextButton(onClick=onBack) { Text("‹ VOLTAR") }
      Text(title,style=MaterialTheme.typography.headlineMedium)
      content()
    }
  }
}

@Composable
fun LivingWorldScreen(state:GameState,started:Boolean,motor:MotorRuntimeStatus,onAdvance:()->Unit,onNpcs:()->Unit,onBack:()->Unit,
  onSaveSite:(CivicSite)->Boolean={false},onInterval:(Int)->Boolean={false}) {
  var siteDraft by remember{mutableStateOf<CivicSite?>(null)}
  var intervalOpen by remember{mutableStateOf(false)}
  var error by remember{mutableStateOf("")}
  val locked=motor.busy||motor.questionBusy||motor.retryAvailable
  WorldPage("Mundo Vivo",onBack) {
    Text(if(started) state.scene.title else "Nenhuma aventura ativa",style=MaterialTheme.typography.titleMedium)
    if(started) {
      Text("Dia ${state.worldDay} • ${state.scene.seasonYear} • ${state.scene.time} • ${state.scene.weather}")
      Text("Local: "+state.scene.location)
      Text("Luz: "+state.scene.daylight)
    }
    Button(onClick=onNpcs,modifier=Modifier.fillMaxWidth()) { Text("NPCs conhecidos • ${state.npcDirectory.size}") }
    Button(onClick=onAdvance,enabled=started && !motor.busy && !motor.questionBusy && state.activeTest==null && state.companionRound==null && !motor.retryAvailable,modifier=Modifier.fillMaxWidth()) { Text("Deixar o mundo reagir") }
    Text("O Mestre conduz as reações e revela apenas os acontecimentos perceptíveis. Não avança escolhas dos personagens.",style=MaterialTheme.typography.bodySmall)
    if(started) {
      Text("Locais conhecidos",style=MaterialTheme.typography.titleLarge)
      state.revealed.locations.sorted().forEach { Text("• "+it) }
      Text("Deslocamentos registrados",style=MaterialTheme.typography.titleLarge)
      if(state.routeHistory.isEmpty()) Text("Nenhum deslocamento registrado.")
      state.routeHistory.takeLast(40).forEach { Text("• "+it) }
      Text("Pistas e notícias conhecidas",style=MaterialTheme.typography.titleLarge)
      if(state.revealed.clues.isEmpty()) Text("Nenhuma pista revelada.")
      state.revealed.clues.sorted().forEach { Text("• "+it) }
      Text("Conexões conhecidas",style=MaterialTheme.typography.titleLarge)
      state.revealed.connections.forEach { Text(it.first+" ↔ "+it.second) }
    }
    Text("Organizações e serviços",style=MaterialTheme.typography.titleLarge)
    OutlinedButton(onClick={siteDraft=CivicSite();error=""},enabled=!locked) {Text("Cadastrar organização")}
    state.civicSites.values.sortedBy{it.name}.forEach { site ->
      Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){
        Text(site.name+" • "+site.kind,style=MaterialTheme.typography.titleMedium)
        Text(site.location+" • Horários: "+site.hours.replace("\n","; "))
        Text("Membros cadastrados: "+site.members.mapNotNull{state.npcDirectory[it]?.name}.joinToString())
        TextButton(onClick={siteDraft=site;error=""},enabled=!locked){Text("Editar")}
      }}
    }
    if(started) OutlinedButton(onClick={intervalOpen=true},enabled=!locked&&state.activeTest==null&&state.companionRound==null&&!state.extended.active){Text("Intervalo entre sessões")}
    if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
    if(intervalOpen) AlertDialog(onDismissRequest={intervalOpen=false},title={Text("Avançar tempo ficcional")},text={Column{
      Text("Escolha um intervalo. O mundo avança sem presumir ações, descanso ou recompensas dos personagens.")
      listOf(60,360,720,1440).forEach{m->TextButton(onClick={if(onInterval(m)){intervalOpen=false;error=""}else error="Intervalo bloqueado pelo estado atual."}){Text("${m/60} hora(s)")}}
    }},confirmButton={TextButton(onClick={intervalOpen=false}){Text("Cancelar")}})
    siteDraft?.let { n ->
      AlertDialog(onDismissRequest={siteDraft=null},title={Text("Organização")},text={Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState())){
        OutlinedTextField(n.name,{siteDraft=n.copy(name=it)},label={Text("Nome")})
        OutlinedTextField(n.location,{siteDraft=n.copy(location=it)},label={Text("Local")})
        OutlinedTextField(n.hours,{siteDraft=n.copy(hours=it)},label={Text("Horários HH:mm-HH:mm")})
        Text("Tipo: "+n.kind)
        listOf("Escola","Comércio","Polícia","Laboratório","Serviço","Clube","Família","Outro").forEach{kind->TextButton(onClick={siteDraft=n.copy(kind=kind)}){Text(kind)}}
        Text("Capacidade de demanda: "+n.capacity)
        Slider(n.capacity.toFloat().coerceIn(1f,100f),{siteDraft=n.copy(capacity=it.toInt())},valueRange=1f..100f)
        Text("Reposição diária: "+n.dailySupply)
        Slider(n.dailySupply.toFloat().coerceIn(0f,100f),{siteDraft=n.copy(dailySupply=it.toInt())},valueRange=0f..100f)
        Text("Economia opcional (centavos da moeda da campanha)",style=MaterialTheme.typography.titleSmall)
        OutlinedTextField(n.budgetCents.toString(),{v->v.toLongOrNull()?.takeIf{it in 0L..1000000000L}?.let{siteDraft=n.copy(budgetCents=it)}},label={Text("Saldo da organização")})
        OutlinedTextField(n.serviceFeeCents.toString(),{v->v.toIntOrNull()?.takeIf{it in 0..100000}?.let{siteDraft=n.copy(serviceFeeCents=it)}},label={Text("Receita por atendimento")})
        OutlinedTextField(n.stipendCents.toString(),{v->v.toIntOrNull()?.takeIf{it in 0..100000}?.let{siteDraft=n.copy(stipendCents=it)}},label={Text("Pagamento por ciclo de serviço")})
        OutlinedTextField(n.dailyCostCents.toString(),{v->v.toIntOrNull()?.takeIf{it in 0..100000}?.let{siteDraft=n.copy(dailyCostCents=it)}},label={Text("Custo diário")})
        Row{Checkbox(n.weatherSensitive,{siteDraft=n.copy(weatherSensitive=it)});Text("Serviço sensível ao clima adverso")}
        Text("Membros")
        state.npcDirectory.values.filter{!it.archived}.sortedBy{it.name}.forEach{npc->Row{
          Checkbox(npc.id in n.members,{checked->siteDraft=n.copy(members=if(checked)n.members+npc.id else n.members-npc.id)})
          Text(npc.name)
        }}
      }},confirmButton={TextButton(onClick={if(onSaveSite(n)){siteDraft=null;error=""}else error="Verifique campos e horários."}){Text("Salvar")}},dismissButton={TextButton(onClick={siteDraft=null}){Text("Cancelar")}})
    }
    Text("Acontecimentos percebidos",style=MaterialTheme.typography.titleLarge)
    if(state.worldNews.isEmpty())Text("Nenhum acontecimento local percebido.")
    state.worldNews.asReversed().forEach{Text("• "+it)}
    Text("Rumores ouvidos",style=MaterialTheme.typography.titleLarge)
    if(state.worldRumors.isEmpty()) Text("Nenhum rumor ouvido.")
    state.worldRumors.asReversed().forEach{Text("• "+it)}
    Text("Cronologia pública",style=MaterialTheme.typography.titleLarge)
    if(state.narrativeJournal.isEmpty() && state.worldArchive.isEmpty()) Text("Nenhum acontecimento registrado.")
    state.narrativeJournal.takeLast(40).asReversed().forEach { beat ->
      Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
        Text(beat.location+" • "+beat.actor,style=MaterialTheme.typography.titleSmall)
        Text(beat.action)
        Text(beat.prose,style=MaterialTheme.typography.bodySmall)
      }}
    }
    if(state.worldArchive.isNotEmpty()) {
      Text("Mistérios anteriores",style=MaterialTheme.typography.titleLarge)
      state.worldArchive.takeLast(60).asReversed().forEach { Text(it,style=MaterialTheme.typography.bodySmall) }
    }
  }
}

@Composable
fun NpcDirectoryScreen(state:GameState,dataStatus:String,motor:MotorRuntimeStatus,
  onSave:(NpcDirectoryEntry,String?)->Boolean,onImport:(Uri)->Unit,onExport:(String,Uri)->Unit,
  onPortrait:(String,Uri)->Unit,onSuggest:suspend ()->Result<NpcDirectoryEntry>,onBack:()->Unit,
  onDelete:(Set<String>)->Boolean={false}) {
  val context=LocalContext.current
  val scope=rememberCoroutineScope()
  var draft by remember { mutableStateOf<NpcDirectoryEntry?>(null) }
  var query by remember { mutableStateOf("") }
  var generating by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf("") }
  var exportId by remember { mutableStateOf("") }
  var portraitId by rememberSaveable { mutableStateOf("") }
  var selecting by remember { mutableStateOf(false) }
  var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
  var confirmDelete by remember { mutableStateOf(false) }
  val importLauncher=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(onImport) }
  val exportLauncher=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> if(uri!=null && exportId.isNotBlank()) onExport(exportId,uri) }
  val portraitLauncher=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if(uri!=null && portraitId.isNotBlank()) onPortrait(portraitId,uri)
    portraitId=""
  }
  val locked=motor.busy || motor.questionBusy || motor.retryAvailable
  WorldPage("NPCs",onBack) {
    Text("Cadastro público de personagens não jogáveis. Criar um NPC não o coloca automaticamente na cena.")
    Text(dataStatus,style=MaterialTheme.typography.bodySmall)
    if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
    if(draft==null) {
      Button(onClick={draft=NpcDirectoryEntry();error=""},enabled=!locked&&!generating,modifier=Modifier.fillMaxWidth()) { Text("CRIAR NPC") }
      OutlinedButton(onClick={
        generating=true; error=""
        scope.launch {
          try { onSuggest().onSuccess { draft=it }.onFailure { error=it.message ?: "Falha na geração." } }
          finally { generating=false }
        }
      },enabled=!locked&&!generating,modifier=Modifier.fillMaxWidth()) { Text(if(generating) "Gerando..." else "GERAR NPC COM BÁRBARA") }
      OutlinedButton(onClick={importLauncher.launch(arrayOf("application/json","text/plain","application/octet-stream","application/zip","application/x-zip-compressed"))},enabled=!locked,modifier=Modifier.fillMaxWidth()) { Text("IMPORTAR NPC JSON / PACOTE ZIP") }
      OutlinedTextField(query,{query=it},label={Text("Buscar NPC")},modifier=Modifier.fillMaxWidth(),singleLine=true)
      val entries=state.npcDirectory.values.filter { it.name.contains(query,true)||it.role.contains(query,true) }.sortedWith(compareBy<NpcDirectoryEntry>{it.archived}.thenBy{it.name})
      val deletionLocked=locked||generating||state.activeTest!=null||state.companionRound!=null
      val validSelected=selected.intersect(state.npcDirectory.keys)
      if(!selecting){
        OutlinedButton(onClick={selecting=true;selected=emptySet()},enabled=!deletionLocked&&entries.isNotEmpty(),
          modifier=Modifier.fillMaxWidth()){Text("SELECIONAR NPCs PARA EXCLUIR")}
      }else{
        Text("${validSelected.size} selecionado(s)",style=MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
          TextButton(onClick={selected=selected+entries.map{it.id}},enabled=!deletionLocked){Text("Selecionar visíveis")}
          TextButton(onClick={selecting=false;selected=emptySet()}){Text("Cancelar")}
        }
        Button(onClick={confirmDelete=true},enabled=validSelected.isNotEmpty()&&!deletionLocked,
          colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error,contentColor=MaterialTheme.colorScheme.onError),
          modifier=Modifier.fillMaxWidth()){Text("EXCLUIR (${validSelected.size})")}
      }
      if(confirmDelete)AlertDialog(onDismissRequest={confirmDelete=false},title={Text("Excluir ${validSelected.size} NPC(s)?")},
        text={Text("Esta ação remove as fichas, retratos, tokens e vínculos desses NPCs do mundo atual. O histórico da aventura será mantido. NPCs essenciais ao mistério podem afetar sua continuidade.")},
        confirmButton={TextButton(onClick={if(onDelete(validSelected)){selecting=false;selected=emptySet();confirmDelete=false}else{confirmDelete=false;error="Não foi possível excluir os NPCs."}},
          enabled=validSelected.isNotEmpty()&&!deletionLocked){Text("Excluir definitivamente",color=MaterialTheme.colorScheme.error)}},
        dismissButton={TextButton(onClick={confirmDelete=false}){Text("Cancelar")}})
      if(entries.isEmpty()) Text("Nenhum NPC encontrado.")
      entries.forEach { n ->
        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
          NpcPortraitPreview(n.name,NpcPortraits.resolve(state,n.id,n.name),n.id)
          if(selecting)Row{Checkbox(n.id in selected,{checked->selected=if(checked)selected+n.id else selected-n.id},enabled=!deletionLocked);Text(n.name,style=MaterialTheme.typography.titleMedium)}
          else Text(n.name,style=MaterialTheme.typography.titleMedium)
          Text(listOf(n.role,if(n.archived) "Arquivado" else if(state.scene.presentNpcs.any { it.id==n.id }) "Presente na cena" else "Fora da cena",n.lastSeen.takeIf { it.isNotBlank() }?.let { "Último local conhecido: "+it }.orEmpty()).filter{it.isNotBlank()}.joinToString(" • "))
          if(n.description.isNotBlank()) Text(n.description)
          OutlinedButton(onClick={draft=n;error=""},enabled=!locked&&!selecting) { Text("ABRIR FICHA") }
          Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            TextButton(onClick={portraitId=n.id;portraitLauncher.launch(arrayOf("image/*"))},enabled=!locked) { Text("Importar foto") }
            TextButton(onClick={exportId=n.id;exportLauncher.launch("NPC_"+n.name.replace(Regex("[^a-zA-Z0-9_-]"),"_")+".json")}) { Text("Exportar") }
          }
          TextButton(onClick={
            val prompt="Retrato quadrado, personagem fictício, estilo cinematográfico retrofuturista anos 80/90, sem texto. Nome: "+n.name+". "+n.role+". "+n.description
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,prompt),"Gerar retrato em outro aplicativo"))
          }) { Text("Gerar foto em outro app") }
          Text("Após gerar, salve a foto e toque em Importar foto. O retrato aparece na ficha e no token quando o NPC estiver presente.",style=MaterialTheme.typography.bodySmall)
        }}
      }
    } else {
      val n=draft!!
      Text(if(n.id in state.npcDirectory) "Editar NPC" else "Novo NPC",style=MaterialTheme.typography.titleLarge)
      NpcPortraitPreview(n.name,NpcPortraits.resolve(state,n.id,n.name),n.id)
      if(n.id in state.npcDirectory) OutlinedButton(onClick={portraitId=n.id;portraitLauncher.launch(arrayOf("image/*"))},enabled=!locked){Text("IMPORTAR / TROCAR FOTO")}
      else Text("Salve a ficha para importar um retrato.",style=MaterialTheme.typography.bodySmall)
      OutlinedTextField(n.name,{draft=n.copy(name=it)},label={Text("Nome")},modifier=Modifier.fillMaxWidth(),singleLine=true)
      OutlinedTextField(n.role,{draft=n.copy(role=it)},label={Text("Papel / profissão")},modifier=Modifier.fillMaxWidth())
      OutlinedTextField(n.description,{draft=n.copy(description=it)},label={Text("Aparência, personalidade e motivações públicas")},modifier=Modifier.fillMaxWidth(),minLines=3)
      OutlinedTextField(n.residence,{draft=n.copy(residence=it)},label={Text("Residência")},modifier=Modifier.fillMaxWidth())
      OutlinedTextField(n.routine,{draft=n.copy(routine=it)},label={Text("Rotina diária (descrição)")},modifier=Modifier.fillMaxWidth(),minLines=2)
      OutlinedTextField(n.schedule,{draft=n.copy(schedule=it)},label={Text("Agenda automática")},placeholder={Text("08:00-12:00 | Escola")},modifier=Modifier.fillMaxWidth(),minLines=3)
      Text("Um intervalo por linha, sem sobreposição. Ex.: 22:00-06:00 | Casa.",style=MaterialTheme.typography.bodySmall)
      OutlinedTextField(n.goal,{draft=n.copy(goal=it)},label={Text("Objetivo individual")},modifier=Modifier.fillMaxWidth())
      OutlinedTextField(n.goalLocation,{draft=n.copy(goalLocation=it)},label={Text("Local do objetivo")},modifier=Modifier.fillMaxWidth())
      OutlinedTextField(n.goalResult,{draft=n.copy(goalResult=it)},label={Text("Resultado rotineiro autorizado (opcional)")},modifier=Modifier.fillMaxWidth())
      Text("Tempo planejado: ${n.goalMinutes} minutos"); Slider(value=n.goalMinutes.toFloat().coerceIn(15f,480f),onValueChange={draft=n.copy(goalMinutes=it.toInt())},valueRange=15f..480f)
      Text("Sociabilidade: ${n.sociability}"); Slider(value=n.sociability.toFloat(),onValueChange={draft=n.copy(sociability=it.toInt())},valueRange=0f..100f)
      Text("Confiança inicial: ${n.initialTrust}"); Slider(value=n.initialTrust.toFloat(),onValueChange={draft=n.copy(initialTrust=it.toInt())},valueRange=0f..100f)
      Text("Medo inicial: ${n.initialFear}"); Slider(value=n.initialFear.toFloat(),onValueChange={draft=n.copy(initialFear=it.toInt())},valueRange=0f..100f)
      Text("Suspeita inicial: ${n.initialSuspicion}"); Slider(value=n.initialSuspicion.toFloat(),onValueChange={draft=n.copy(initialSuspicion=it.toInt())},valueRange=0f..100f)
      OutlinedTextField(n.relationships,{draft=n.copy(relationships=it)},label={Text("Relações")},modifier=Modifier.fillMaxWidth(),minLines=2)
      OutlinedTextField(n.specialAttributes,{draft=n.copy(specialAttributes=it)},label={Text("Atributos especiais / capacidades conhecidas")},modifier=Modifier.fillMaxWidth())
      OutlinedTextField(n.lastSeen,{draft=n.copy(lastSeen=it)},label={Text("Último local conhecido")},modifier=Modifier.fillMaxWidth())
      OutlinedTextField(n.notes,{draft=n.copy(notes=it)},label={Text("Memória e anotações")},modifier=Modifier.fillMaxWidth(),minLines=3)
      Row { Checkbox(n.archived,{draft=n.copy(archived=it)}); Text("Arquivado") }
      Button(onClick={if(onSave(n,null)) draft=null},enabled=n.name.isNotBlank()&&!locked,modifier=Modifier.fillMaxWidth()) { Text("SALVAR NPC") }
      OutlinedButton(onClick={draft=null},modifier=Modifier.fillMaxWidth()) { Text("CANCELAR") }
    }
  }
}

@Composable
private fun NpcPortraitPreview(name:String,encoded:String?,id:String){
  val image=remember(encoded){runCatching{encoded?.let{val bytes=Base64.decode(it,Base64.DEFAULT);BitmapFactory.decodeByteArray(bytes,0,bytes.size)?.asImageBitmap()}}.getOrNull()}
  Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
    Surface(shape=CircleShape,color=MaterialTheme.colorScheme.surfaceVariant,modifier=Modifier.size(84.dp)){
      Box(contentAlignment=Alignment.Center){
        if(image!=null)Image(image,"Retrato de "+name,Modifier.fillMaxSize().testTag("directory_portrait_"+id),contentScale=ContentScale.Crop)
        else Text(name.split(' ').filter{it.isNotBlank()}.take(2).joinToString(""){it.take(1).uppercase()}.ifBlank{"?"})
      }
    }
    Text(if(image!=null)"Retrato salvo" else "Sem foto importada",style=MaterialTheme.typography.bodySmall)
  }
}
