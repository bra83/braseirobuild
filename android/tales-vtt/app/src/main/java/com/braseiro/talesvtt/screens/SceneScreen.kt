package com.braseiro.talesvtt.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import com.braseiro.talesvtt.R
import com.braseiro.talesvtt.data.SceneImageExchange
import com.braseiro.talesvtt.components.AppIcons
import com.braseiro.talesvtt.components.AppShell
import com.braseiro.talesvtt.components.ChoiceCard
import com.braseiro.talesvtt.components.FreeActionPrompt
import com.braseiro.talesvtt.components.NarrativePanel
import com.braseiro.talesvtt.components.NarrationTtsController
import com.braseiro.talesvtt.components.SceneImageSlot
import com.braseiro.talesvtt.components.SectionHeader
import com.braseiro.talesvtt.game.GameState
import com.braseiro.talesvtt.game.SceneChoiceDefaults
import com.braseiro.talesvtt.game.MotorRuntimeStatus
import com.braseiro.talesvtt.game.SceneIllustrationSelector
import com.braseiro.talesvtt.game.SceneState
import com.braseiro.talesvtt.model.AppDestination
import com.braseiro.talesvtt.model.ContextIconType
import com.braseiro.talesvtt.model.ContextItemData
import com.braseiro.talesvtt.model.WorldStatusData
import com.braseiro.talesvtt.ui.theme.AppTheme
import com.braseiro.talesvtt.ui.theme.Dimens

@Composable
fun SceneScreen(
  onNavigate: (AppDestination) -> Unit,
  gameState: GameState,
  motorStatus: MotorRuntimeStatus,
  onDeclareAction: (String) -> Unit,
  onRetryOpening: () -> Unit = {},
  narrationTts: NarrationTtsController,
  onQuestion: (String) -> Unit = {},
  onDraft: (String) -> Unit = {},
  onCompanionTurn: () -> Unit = {},
  onApprove: (com.braseiro.talesvtt.game.CompanionProposal) -> Unit = {},
  onReject: (com.braseiro.talesvtt.game.CompanionProposal) -> Unit = {},
  onWorldBeat: () -> Unit = {},
  onNpcPortrait: (String,android.net.Uri) -> Unit = {_,_->},
  onRetryTurn: () -> Unit = {},
  onNamedCompanionTurn:(String)->Unit={},
  onRestoreJournal:(Int)->Unit={},
  onStartCompanionRound:()->Unit={},
  onCancelCompanionRound:()->Unit={},
  modifier: Modifier = Modifier
) {
  val scene = gameState.scene
  val context = LocalContext.current
  val tts = narrationTts
  val control=com.braseiro.talesvtt.game.HumanMasterTurn.control(gameState)
  val locked=motorStatus.busy || motorStatus.questionBusy || gameState.activeTest!=null
  var journalOpen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
  val contextItems = listOf(
    ContextItemData(
      id = "loc",
      label = "Local Atual",
      value = scene.location,
      iconType = ContextIconType.LOCATION
    ),
    ContextItemData(
      id = "kids",
      label = if(gameState.rulesProfile==com.braseiro.talesvtt.game.RulesProfile.FLOOD_TEENS) "Teens presentes" else "Kids presentes",
      value = "${com.braseiro.talesvtt.game.PartyPosition.present(gameState).size} presentes",
      iconType = ContextIconType.CHARACTERS,
      isHighlighted = true
    ),
    ContextItemData(
      id = "light",
      label = "Luz do Dia",
      value = scene.daylight,
      iconType = ContextIconType.DAYLIGHT
    )
  )

  AppShell(
    currentDestination = AppDestination.SCENE,
    screenTitle = scene.title,
    chapterLabel = scene.chapter,
    sceneLabel = scene.location,
    worldStatus = WorldStatusData(
      seasonYear = gameState.scene.seasonYear,
      weather = scene.weather,
      time = scene.time
    ),
    contextItems = contextItems,
    onNavigate = onNavigate,
    modifier = modifier
  ) {
    SceneImageSlot(
      imageRes = sceneDrawable(scene),
      locationName = scene.location.uppercase(),
      sceneTone = scene.daylight,
      onTtsClick = { tts.speakVisibleNarrative(scene.narrative) },
      onIllustrationClick = {
        val share = SceneImageExchange.prepareShare(context, gameState)
        context.startActivity(Intent.createChooser(share, "Enviar prompt da cena para o Gemini"))
      },
      onCharactersClick = { onNavigate(AppDestination.GROUP) },
      onLocationClick = { onNavigate(AppDestination.MAP) },
      imageUri = scene.importedImageUri
    )

    Spacer(modifier = Modifier.height(Dimens.spacing12))
    Text("Personagem ativo: ${gameState.kid.name} • ${control.label}",style=AppTheme.typography.bodySmall)
    com.braseiro.talesvtt.components.SceneNpcTokens(scene.presentNpcs,com.braseiro.talesvtt.game.NpcPortraits.forScene(gameState),onNpcPortrait)
    var companionsOpen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.material3.OutlinedButton(onClick={companionsOpen=!companionsOpen},modifier=Modifier.fillMaxWidth()){Text("COMPANHEIROS • POSIÇÕES E TURNOS")}
    if(companionsOpen || gameState.companionRound!=null) {
      val round=gameState.companionRound
      androidx.compose.material3.OutlinedButton(onClick=onStartCompanionRound,enabled=!locked,modifier=Modifier.fillMaxWidth()){Text(if(round==null) "RODADA DOS COMPANHEIROS" else "RETOMAR RODADA • ${round.remaining.size} restante(s)")}
      if(round!=null) androidx.compose.material3.TextButton(onClick=onCancelCompanionRound,enabled=!locked){Text("Encerrar rodada")}
    }
    if(companionsOpen) gameState.group.members.forEach { member ->
      Text("${member.name} • ${com.braseiro.talesvtt.game.PartyPosition.location(gameState,member)} • ${member.control.label}",style=AppTheme.typography.bodySmall)
      if(member.control!=com.braseiro.talesvtt.game.CharacterControl.MANUAL && !member.name.equals(gameState.kid.name,true)) androidx.compose.material3.TextButton(onClick={onNamedCompanionTurn(member.name)},enabled=!locked){Text(if(member.control==com.braseiro.talesvtt.game.CharacterControl.CURATED) "Pedir proposta" else "Executar turno do Mestre")}
    }
    androidx.compose.material3.OutlinedButton(onClick={journalOpen=true},modifier=Modifier.fillMaxWidth()){Text("DIÁRIO DA SESSÃO")}
    if(journalOpen) com.braseiro.talesvtt.components.SessionJournalDialog(gameState,onRestore=onRestoreJournal,canRestore=!motorStatus.busy && !motorStatus.questionBusy){journalOpen=false}
    if(motorStatus.busy && motorStatus.streamingNarrative.isNotBlank()) Text("PRÉVIA DO MESTRE • aguardando validação",style=AppTheme.typography.bodySmall)
    NarrativePanel(
      title = "Narrativa do Mestre",
      paragraphs = if (motorStatus.busy && motorStatus.streamingNarrative.isNotBlank()) motorStatus.streamingNarrative.split("\n\n") else scene.narrative,
      enableInternalScroll = true,
      maxScrollHeight = 380
    )

    if(scene.observation.isNotBlank()) Text(scene.observation,style=AppTheme.typography.body)
    gameState.companionProposals.forEach { proposal ->
      Text("${proposal.actor} propõe: ${proposal.action}")
      androidx.compose.material3.OutlinedButton(onClick={onApprove(proposal)},enabled=!locked){Text("Aprovar")}
      androidx.compose.material3.OutlinedButton(onClick={onReject(proposal)},enabled=!locked){Text("Recusar")}
    }
    if(control!=com.braseiro.talesvtt.game.CharacterControl.MANUAL) androidx.compose.material3.OutlinedButton(onClick=onCompanionTurn,enabled=!locked,modifier=Modifier.fillMaxWidth()){
      Text(if(control==com.braseiro.talesvtt.game.CharacterControl.CURATED) "O QUE O PERSONAGEM PROPÕE?" else "TURNO DO MESTRE")
    }
    if(motorStatus.questionBusy) Text(motorStatus.questionPreview.ifBlank{"Mestre pensando…"})
    if(motorStatus.questionError.isNotBlank()) Text(motorStatus.questionError)
    Spacer(modifier = Modifier.height(Dimens.spacing16))

    SectionHeader(
      title = "O QUE VOCÊ FAZ?",
      color = AppTheme.colors.accentCyan
    )

    Spacer(modifier = Modifier.height(Dimens.spacing6))

    Column {
      (if(control==com.braseiro.talesvtt.game.CharacterControl.MANUAL) com.braseiro.talesvtt.game.HumanMasterTurn.choices(scene.choices,gameState.kid.name) else emptyList()).forEachIndexed { index, choice ->
        ChoiceCard(
          number = index + 1,
          title = choice.title,
          description = choice.description,
          icon = when (index) {
            0 -> AppIcons.ActionLook
            1 -> AppIcons.ActionMove
            else -> AppIcons.Group
          },
          accentColor = when (index) {
            0 -> AppTheme.colors.accentCyan
            1 -> AppTheme.colors.accentOlive
            else -> AppTheme.colors.accentAmber
          },
          onClick = { if (!locked) onDeclareAction("${choice.title}: ${choice.description}") }
        )
        Spacer(modifier = Modifier.height(Dimens.spacing8))
      }
    }

    if(com.braseiro.talesvtt.game.SessionJournal.canRetryOpening(gameState)) androidx.compose.material3.OutlinedButton(
      enabled = !locked,
      onClick = onRetryOpening,
      modifier = Modifier.fillMaxWidth()
    ) { Text("Gerar abertura com Gemini") }

    androidx.compose.material3.OutlinedButton(onClick=onWorldBeat,enabled=!locked,modifier=Modifier.fillMaxWidth()){Text("DEIXAR O MUNDO AGIR")}
    if(control==com.braseiro.talesvtt.game.CharacterControl.MANUAL) FreeActionPrompt(
      onSubmit={text -> if(!locked) onDeclareAction(text)},externalText=gameState.actionDraft,onExternalChange=onDraft,enabled=!locked
    )
    Spacer(modifier = Modifier.height(Dimens.spacing6))
    Text(
      text = motorStatus.lastMessage,
      style = AppTheme.typography.bodySmall.copy(
        color = if (motorStatus.busy) AppTheme.colors.accentAmber else if (motorStatus.transportConnected) AppTheme.colors.accentCyan else AppTheme.colors.textSecondary
      )
    )

    if(motorStatus.retryAvailable) {
      if(motorStatus.lastValidation.isNotBlank()) Text(motorStatus.lastValidation,style=AppTheme.typography.bodySmall)
      androidx.compose.material3.OutlinedButton(onClick=onRetryTurn,enabled=!motorStatus.busy && !motorStatus.questionBusy,modifier=Modifier.fillMaxWidth()){Text("REPETIR O MESMO TURNO")}
    }
    Spacer(modifier = Modifier.height(Dimens.spacing24))
  }
}

private fun sceneDrawable(scene: SceneState): Int = when (SceneIllustrationSelector.choose(scene)) {
  "scene_family_kitchen" -> R.drawable.scene_family_kitchen
  "scene_living_room" -> R.drawable.scene_living_room
  "scene_teen_bedroom" -> R.drawable.scene_teen_bedroom
  "scene_school_corridor" -> R.drawable.scene_school_corridor
  "scene_classroom" -> R.drawable.scene_classroom
  "scene_library" -> R.drawable.scene_library
  "scene_hideout" -> R.drawable.scene_hideout
  "scene_forest_path" -> R.drawable.scene_forest_path
  "scene_lakeshore" -> R.drawable.scene_lakeshore
  "scene_farm" -> R.drawable.scene_farm
  "scene_quarry" -> R.drawable.scene_quarry
  "scene_scrapyard" -> R.drawable.scene_scrapyard
  "scene_town_square" -> R.drawable.scene_town_square
  "scene_bus_stop" -> R.drawable.scene_bus_stop
  "scene_convenience_shop" -> R.drawable.scene_convenience_shop
  "scene_gas_station" -> R.drawable.scene_gas_station
  "scene_hospital" -> R.drawable.scene_hospital
  "scene_police_station" -> R.drawable.scene_police_station
  "scene_maintenance_corridor" -> R.drawable.scene_maintenance_corridor
  "scene_control_room" -> R.drawable.scene_control_room
  "scene_reactor_hall" -> R.drawable.scene_reactor_hall
  "scene_antenna_field" -> R.drawable.scene_antenna_field
  "scene_flooded_tunnel" -> R.drawable.scene_flooded_tunnel
  "scene_home_arrival_rain" -> R.drawable.scene_home_arrival_rain
  "scene_kitchen_empty_rain" -> R.drawable.scene_kitchen_empty_rain
  "scene_bedroom_after_school" -> R.drawable.scene_bedroom_after_school
  "scene_homework_rain" -> R.drawable.scene_homework_rain
  "scene_bedroom_music_rain" -> R.drawable.scene_bedroom_music_rain
  "scene_family_argument" -> R.drawable.scene_family_argument
  "scene_bedroom_insomnia" -> R.drawable.scene_bedroom_insomnia
  "scene_bedroom_morning_winter" -> R.drawable.scene_bedroom_morning_winter
  "scene_kitchen_quiet_night" -> R.drawable.scene_kitchen_quiet_night
  "scene_bedroom_empty_retro" -> R.drawable.scene_bedroom_empty_retro
  "scene_bedroom_late_study" -> R.drawable.scene_bedroom_late_study
  "scene_bedroom_journal_dusk" -> R.drawable.scene_bedroom_journal_dusk
  "scene_home_return_evening" -> R.drawable.scene_home_return_evening
  "scene_home_arrival_sunset" -> R.drawable.scene_home_arrival_sunset
  "scene_home_return_heavy_rain" -> R.drawable.scene_home_return_heavy_rain
  "scene_school_arrival_rain" -> R.drawable.scene_school_arrival_rain
  "scene_school_corridor_busy" -> R.drawable.scene_school_corridor_busy
  "scene_classroom_after_hours" -> R.drawable.scene_classroom_after_hours
  "scene_school_yard_rain" -> R.drawable.scene_school_yard_rain
  "scene_library_study_rain" -> R.drawable.scene_library_study_rain
  "scene_school_lab_rain" -> R.drawable.scene_school_lab_rain
  "scene_locker_room_empty" -> R.drawable.scene_locker_room_empty
  "scene_principal_office_rain" -> R.drawable.scene_principal_office_rain
  "scene_school_exit_rain" -> R.drawable.scene_school_exit_rain
  "scene_school_yard_evening" -> R.drawable.scene_school_yard_evening
  "scene_bus_shelter_rain" -> R.drawable.scene_bus_shelter_rain
  "scene_neighborhood_bike_sunset" -> R.drawable.scene_neighborhood_bike_sunset
  "scene_convenience_store_rain" -> R.drawable.scene_convenience_store_rain
  "scene_group_bikes_sunset" -> R.drawable.scene_group_bikes_sunset
  "scene_neighborhood_loop_sunset" -> R.drawable.scene_neighborhood_loop_sunset
  "scene_home_loop_rain" -> R.drawable.scene_home_loop_rain
  "scene_loop_towers_sunset" -> R.drawable.scene_loop_towers_sunset
  "scene_hideout_planning_rain" -> R.drawable.scene_hideout_planning_rain
  "scene_lakeshore_bikes_mist" -> R.drawable.scene_lakeshore_bikes_mist
  "scene_quarry_overlook" -> R.drawable.scene_quarry_overlook
  "scene_abandoned_radar_facility" -> R.drawable.scene_abandoned_radar_facility
  "scene_abandoned_amusement_park" -> R.drawable.scene_abandoned_amusement_park
  "scene_abandoned_river_factory" -> R.drawable.scene_abandoned_river_factory
  "scene_group_bikes_ring_sunset" -> R.drawable.scene_group_bikes_ring_sunset
  "scene_064_basement_party_lights" -> R.drawable.scene_064_basement_party_lights
  "scene_065_teen_porch" -> R.drawable.scene_065_teen_porch
  "scene_066_suburb_dusk" -> R.drawable.scene_066_suburb_dusk
  "scene_067_kids_loop_dusk" -> R.drawable.scene_067_kids_loop_dusk
  "scene_068_anchor_dinner" -> R.drawable.scene_068_anchor_dinner
  "scene_069_teen_room_rain_mystery" -> R.drawable.scene_069_teen_room_rain_mystery
  "scene_070_winter_suburb_bike" -> R.drawable.scene_070_winter_suburb_bike
  "scene_071_diner_rain" -> R.drawable.scene_071_diner_rain
  "scene_072_schoolyard_dusk" -> R.drawable.scene_072_schoolyard_dusk
  "scene_073_garage_dusk" -> R.drawable.scene_073_garage_dusk
  "scene_074_distant_towers" -> R.drawable.scene_074_distant_towers
  "scene_075_waiting_room_comfort" -> R.drawable.scene_075_waiting_room_comfort
  "scene_076_forest_dawn" -> R.drawable.scene_076_forest_dawn
  "scene_077_industrial_tunnel" -> R.drawable.scene_077_industrial_tunnel
  "scene_078_teen_room_snow" -> R.drawable.scene_078_teen_room_snow
  "scene_079_laundromat_rain" -> R.drawable.scene_079_laundromat_rain
  "scene_080_teen_meeting_dusk" -> R.drawable.scene_080_teen_meeting_dusk
  "scene_081_bus_rain_dusk" -> R.drawable.scene_081_bus_rain_dusk
  "scene_082_teens_rain_dusk" -> R.drawable.scene_082_teens_rain_dusk
  "scene_083_departure_dome" -> R.drawable.scene_083_departure_dome
  "scene_084_schoolyard_towers" -> R.drawable.scene_084_schoolyard_towers
  "scene_085_diner_dusk" -> R.drawable.scene_085_diner_dusk
  "scene_086_winter_suburb_tower" -> R.drawable.scene_086_winter_suburb_tower
  "scene_087_substation_teens" -> R.drawable.scene_087_substation_teens
  "scene_088_basement_party" -> R.drawable.scene_088_basement_party
  "scene_089_workshop_dusk" -> R.drawable.scene_089_workshop_dusk
  "scene_090_kids_bikes_fog" -> R.drawable.scene_090_kids_bikes_fog
  "scene_091_teen_room_moon" -> R.drawable.scene_091_teen_room_moon
  "scene_092_railway_tunnel" -> R.drawable.scene_092_railway_tunnel
  "scene_093_waiting_room_cold" -> R.drawable.scene_093_waiting_room_cold
  "scene_094_teen_loop_dusk" -> R.drawable.scene_094_teen_loop_dusk
  "scene_095_bus_sunset" -> R.drawable.scene_095_bus_sunset
  "scene_096_kids_bikes_loop" -> R.drawable.scene_096_kids_bikes_loop
  "scene_097_kiosk_ring" -> R.drawable.scene_097_kiosk_ring
  "scene_098_youth_frozen_loop" -> R.drawable.scene_098_youth_frozen_loop
  "scene_099_suburb_edge_mystery" -> R.drawable.scene_099_suburb_edge_mystery
  "scene_100_teen_room_rain_loop" -> R.drawable.scene_100_teen_room_rain_loop
  else -> R.drawable.scene_loop_gate
}