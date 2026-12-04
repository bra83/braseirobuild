package com.braseiro.talesvtt.game

import android.app.Application
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import android.util.Base64
import com.braseiro.talesvtt.data.KidJsonCodec
import com.braseiro.talesvtt.life.AdventureRuntimeProgress
import com.braseiro.talesvtt.life.AdventurePackage
import com.braseiro.talesvtt.life.AdventureRepository
import com.braseiro.talesvtt.life.OffSceneEvent
import com.braseiro.talesvtt.life.WorldTimelineState
import com.braseiro.talesvtt.life.AdventurePackageValidator
import com.braseiro.talesvtt.life.PersistentLifeEngine
import com.braseiro.talesvtt.life.CharacterIdentityKey
import com.braseiro.talesvtt.life.CharacterLegacyRecord
import com.braseiro.talesvtt.life.ConfirmedDeed
import com.braseiro.talesvtt.data.ManualLibraryRepository
import com.braseiro.talesvtt.data.ManualLibraryStatus
import com.braseiro.talesvtt.data.PortableCampaignBackup
import com.braseiro.talesvtt.data.SceneImageExchange
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.random.Random
import org.json.JSONObject

data class MotorRuntimeStatus(
  val firewallReady: Boolean = true,
  val transportConnected: Boolean = false,
  val busy: Boolean = false,
  val lastAcceptedActions: Int = 0,
  val lastRejectedActions: Int = 0,
  val lastMessage: String = "Firewall de eventos pronto; transporte do Mestre ainda não conectado.",
  val streamingNarrative: String = "",
  val questionBusy: Boolean = false,
  val questionPreview: String = "",
  val questionError: String = "",
  val retryAvailable:Boolean=false,
  val lastValidation:String="",
  val servedModel:String="",
  val firstTextMs:Long=-1,
  val totalMs:Long=-1
)

class GameViewModel(application: Application) : AndroidViewModel(application) {

  val adventureRepo by lazy { AdventureRepository(getApplication()) }
  val lifeEngine by lazy { PersistentLifeEngine(getApplication()) }
  private val prefs = application.getSharedPreferences("tftl_game_state", 0)

  private val restoredAutosave = (prefs.getString(KEY_AUTOSAVE, null) ?: prefs.getString(KEY_AUTOSAVE_V1, null))?.let(GameSnapshotCodec::decode)
  private val _state = MutableStateFlow((restoredAutosave ?: GameState()).let { s ->
    val restored=PartyPosition.migrate(s.copy(actionDraft=prefs.getString(KEY_DRAFT,s.actionDraft).orEmpty()))
    if(restoredAutosave!=null && prefs.getBoolean(KEY_ADVENTURE_STARTED,false)) SessionJournal.recover(restored) else restored
  })
  val state: StateFlow<GameState> = _state.asStateFlow()

  // GM-private facts are intentionally not exposed to Compose/player UI.
  private var gmPrivateState: GmPrivateState = prefs.getString(KEY_GM_AUTOSAVE, null)
    ?.let(GmPrivateSnapshotCodec::decode)
    ?: GmPrivateState()

  private val _hasManualSave = MutableStateFlow(prefs.contains(KEY_MANUAL_SAVE) || prefs.contains(KEY_MANUAL_SAVE_V1))
  val hasManualSave: StateFlow<Boolean> = _hasManualSave.asStateFlow()

  private val _motorStatus = MutableStateFlow(MotorRuntimeStatus())
  val motorStatus: StateFlow<MotorRuntimeStatus> = _motorStatus.asStateFlow()

  private val _motorConfig = MutableStateFlow(MotorTransportConfig(false, false, ""))
  val motorConfig: StateFlow<MotorTransportConfig> = _motorConfig.asStateFlow()

  private val _motorRoute = MutableStateFlow(MotorRouteHint.NONE)
  val motorRoute: StateFlow<MotorRouteHint> = _motorRoute.asStateFlow()

  private val motorTransport = MotorBarbaraTransport(application)
  private val portableBackup = PortableCampaignBackup(application)
  private val fullArchive=com.braseiro.talesvtt.data.FullCampaignArchive(application)
  private var archiveBusy=false
  private val manualLibrary = ManualLibraryRepository(application)
  private val _dataStatus = MutableStateFlow("Dados locais prontos.")
  val dataStatus: StateFlow<String> = _dataStatus.asStateFlow()
  private val _manualLibraryStatus = MutableStateFlow(ManualLibraryStatus(manuals = manualLibrary.listManuals()))
  val manualLibraryStatus: StateFlow<ManualLibraryStatus> = _manualLibraryStatus.asStateFlow()
  private val _adventureStarted = MutableStateFlow(prefs.getBoolean(KEY_ADVENTURE_STARTED, false))
  val adventureStarted: StateFlow<Boolean> = _adventureStarted.asStateFlow()
  private var currentAdventureInstanceId: String? = prefs.getString(KEY_ACTIVE_INSTANCE_ID, null)

  private var autoBackupRunning=false
  private var pendingTurn:PendingMotorTurn?=PendingMotorTurn.decode(prefs.getString(KEY_PENDING_TURN,null))
  private var rejectedTurn:Triple<MotorIntent,GameState,GmPrivateState>?=null

  init {
    _motorConfig.value = motorTransport.currentConfig()
    if(restoredAutosave!=null && _state.value.narrativeJournal!=restoredAutosave.narrativeJournal) {
      prefs.edit().putString(KEY_AUTOSAVE,GameSnapshotCodec.encode(_state.value)).apply()
    }
    if (_motorConfig.value.apiKeyConfigured) {
      _motorStatus.value = _motorStatus.value.copy(lastMessage = "Firewall pronto; configuração do Motor disponível.")
    }
    _state.value=_state.value.copy(journalRestorePoints=JournalCheckpoints.available(_state.value,gmPrivateState,currentAdventureInstanceId))
    val pending=pendingTurn
    if(pending!=null && pending.matches(_state.value,gmPrivateState,currentAdventureInstanceId)) {
      rejectedTurn=Triple(pending.intent,_state.value,gmPrivateState)
      _motorStatus.value=_motorStatus.value.copy(retryAvailable=true,lastValidation=pending.intent.correction.orEmpty(),lastMessage="Turno interrompido recuperado. Repita o mesmo turno; nenhuma nova rolagem é necessária.")
    } else if(pending!=null) { pendingTurn=null; prefs.edit().remove(KEY_PENDING_TURN).apply() }
    if(restoredAutosave==null) {
      _state.value=newRoster(_state.value.rulesProfile,_state.value.kid)
      persistAutosave()
    }
  }

  fun resumeDestination():String {
    if(!_adventureStarted.value) return com.braseiro.talesvtt.model.AppDestination.MENU.route
    val s=_state.value
    return when {
      s.activeTest!=null -> com.braseiro.talesvtt.navigation.InternalRoutes.TROUBLE
      s.extended.active -> com.braseiro.talesvtt.navigation.InternalRoutes.CLIMAX
      s.endingMode!=EndingMode.NONE -> com.braseiro.talesvtt.navigation.InternalRoutes.ENDING
      else -> com.braseiro.talesvtt.model.AppDestination.SCENE.route
    }
  }

  fun dispatch(event: GameEvent) {
    if(archiveBusy || _motorStatus.value.busy || _motorStatus.value.questionBusy) { _dataStatus.value="Finalize o turno do Mestre ou backup antes de alterar o jogo."; return }
    _state.value = TalesReducer.reduce(_state.value, event)
    persistAutosave()
  }

  fun declareAction(text: String) = dispatch(GameEvent.PlayerActionDeclared(text))

  fun submitPlayerIntent(text: String) {
    if(archiveBusy || text.isBlank() || _motorStatus.value.busy || _motorStatus.value.questionBusy) return
    if(_state.value.companionRound!=null){_dataStatus.value="Conclua ou encerre a rodada dos companheiros.";return}
    val s=_state.value
    if(HumanMasterTurn.readOnly(text)) { requestReadOnly("observation",text); return }
    if(s.activeTest!=null) { _dataStatus.value="Resolva o teste pendente antes de outra ação."; return }
    if(HumanMasterTurn.control(s)!=CharacterControl.MANUAL) { _dataStatus.value="Use o turno do Mestre ou aprove uma proposta."; return }
    if(HumanMasterTurn.selfTalk(text,s.kid.name)) { _dataStatus.value="Escolha um interlocutor diferente do ator."; return }
    executePlayerIntent(text)
  }

  private fun executePlayerIntent(text:String,type:String="free_action") {
    dispatch(GameEvent.PlayerActionDeclared(text))
    if(_state.value.lastError==null) requestMotor(MotorIntent(type,text))
  }

  fun updateActionDraft(text:String) {
    if(archiveBusy || _motorStatus.value.busy || _motorStatus.value.questionBusy) return
    _state.value=_state.value.copy(actionDraft=text.take(8000))
    prefs.edit().putString(KEY_DRAFT,_state.value.actionDraft).apply()
  }

  fun setCharacterControl(mode:CharacterControl) {
    if(archiveBusy || pendingTurn!=null || _state.value.companionRound!=null || _motorStatus.value.busy || _motorStatus.value.questionBusy || _state.value.activeTest!=null) return
    val s=_state.value
    _state.value=s.copy(group=s.group.copy(members=s.group.members.map { if(it.name.equals(s.kid.name,true)) it.copy(control=mode) else it }),
      companionProposals=s.companionProposals.filterNot { it.actor.equals(s.kid.name,true) })
    persistAutosave()
  }

  fun submitMasterQuestion(text:String)=requestReadOnly("gm_question",text)

  private fun requestReadOnly(kind:String,text:String) {
    if(archiveBusy || text.isBlank() || _motorStatus.value.busy || _motorStatus.value.questionBusy) return
    if(!motorTransport.hasApiKey()) { _motorStatus.value=_motorStatus.value.copy(questionError="Configure a chave Gemini."); return }
    val snapshot=_state.value
    _motorStatus.value=_motorStatus.value.copy(questionBusy=true,questionPreview="",questionError="")
    viewModelScope.launch {
      var completed=false
      motorTransport.request(MotorIntent(kind,text),snapshot,GmPrivateState()) { preview ->
        _motorStatus.value=_motorStatus.value.copy(questionPreview=preview)
      }.onSuccess { result ->
        val answer=(result.parsed.packet.actions.singleOrNull() as? MotorAction.Message)?.text
        if(answer!=null && _state.value==snapshot) {
          val next=runCatching { HumanMasterTurn.consultation(snapshot,kind,text,answer) }.getOrNull()
          if(next!=null) {
            val round=next.companionRound
            completed=kind=="curated_plan" && round?.remaining?.firstOrNull()?.equals(snapshot.kid.name,true)==true
            _state.value=if(completed)next.copy(companionRound=round!!.complete(snapshot.kid.name)) else next
            persistAutosave()
          }
          else _motorStatus.value=_motorStatus.value.copy(questionError="Resposta incompatível com o modo solicitado.")
        } else _motorStatus.value=_motorStatus.value.copy(questionError="A sessão mudou; consulta não aplicada.")
      }.onFailure { _motorStatus.value=_motorStatus.value.copy(questionError="Não foi possível responder. Tente novamente.") }
      _motorStatus.value=_motorStatus.value.copy(questionBusy=false,questionPreview="")
      if(completed)continueCompanionRound()
    }
  }

  fun startCompanionRound() {
    if(archiveBusy || _motorStatus.value.busy || _motorStatus.value.questionBusy || pendingTurn!=null || _state.value.activeTest!=null || !motorTransport.hasApiKey())return
    if(_state.value.companionRound==null) {
      val plan=CompanionRound.plan(_state.value)?:return
      _state.value=_state.value.copy(companionRound=plan)
      persistAutosave()
    }
    continueCompanionRound()
  }
  fun cancelCompanionRound() {
    if(archiveBusy || _motorStatus.value.busy || _motorStatus.value.questionBusy || pendingTurn!=null || _state.value.activeTest!=null)return
    val round=_state.value.companionRound?:return
    _state.value=_state.value.copy(companionRound=null)
    selectGroupKid(round.origin)
    persistAutosave()
  }
  private fun continueCompanionRound() {
    if(archiveBusy || _motorStatus.value.busy || _motorStatus.value.questionBusy || pendingTurn!=null || _state.value.activeTest!=null || !motorTransport.hasApiKey())return
    val round=_state.value.companionRound?:return
    if(round.remaining.isEmpty() || _state.value.extended.active || _state.value.endingMode!=EndingMode.NONE) {
      cancelCompanionRound();return
    }
    val name=round.remaining.first()
    val member=_state.value.group.members.firstOrNull{it.name.equals(name,true)}
    if(member==null || member.broken || member.control==CharacterControl.MANUAL) {
      _state.value=_state.value.copy(companionRound=round.complete(name));persistAutosave();continueCompanionRound();return
    }
    selectGroupKidInternal(name)
    if(!_state.value.kid.name.equals(name,true)) {
      _dataStatus.value="Rodada pausada: ficha de $name indisponível.";return
    }
    requestCompanionTurn()
  }

  fun requestNamedCompanionTurn(name:String) {
    if(_state.value.companionRound!=null || _motorStatus.value.busy || _motorStatus.value.questionBusy || _state.value.activeTest!=null) return
    val member=_state.value.group.members.firstOrNull { it.name.equals(name,true) } ?: return
    if(member.control==CharacterControl.MANUAL) return
    selectGroupKid(member.name)
    if(_state.value.kid.name.equals(member.name,true)) requestCompanionTurn()
  }

  fun requestCompanionTurn() {
    val s=_state.value
    if(archiveBusy || pendingTurn!=null || _motorStatus.value.busy || _motorStatus.value.questionBusy || s.activeTest!=null) return
    if(s.companionRound!=null && s.companionRound.remaining.firstOrNull()?.equals(s.kid.name,true)!=true) return
    when(HumanMasterTurn.control(s)) {
      CharacterControl.MANUAL -> return
      CharacterControl.CURATED -> requestReadOnly("curated_plan","Proponha uma ação para ${s.kid.name}.")
      CharacterControl.MASTER -> requestMotor(MotorIntent("master_turn","É a vez de ${s.kid.name}, sob controle do Mestre."))
    }
  }

  fun acceptCompanionProposal(proposal:CompanionProposal) {
    if(_state.value.companionRound!=null || _motorStatus.value.busy || _motorStatus.value.questionBusy || _state.value.activeTest!=null || proposal !in _state.value.companionProposals) return
    selectGroupKid(proposal.actor)
    if(!_state.value.kid.name.equals(proposal.actor,true) || HumanMasterTurn.control(_state.value)!=CharacterControl.CURATED) return
    executePlayerIntent(proposal.action,"curated_approved")
  }
  fun rejectCompanionProposal(proposal:CompanionProposal) {
    if(_motorStatus.value.busy || _motorStatus.value.questionBusy) return
    _state.value=_state.value.copy(companionProposals=_state.value.companionProposals-proposal)
    persistAutosave()
  }
  fun saveCivicSite(site:CivicSite):Boolean {
    if(archiveBusy||pendingTurn!=null||_motorStatus.value.busy||_motorStatus.value.questionBusy)return false
    return runCatching {
      val s=_state.value
      val n=site.validate()
      require(s.civicSites.size<100||n.id in s.civicSites)
      require(n.members.all{it in s.npcDirectory}) { "Membro não cadastrado." }
      val existing=s.civicSites[n.id]
      val saved=n.copy(open=CivicWorld.isOpen(n,s.scene.time),lastDay=s.worldDay,
        reserve=existing?.reserve?:n.reserve,workload=existing?.workload?:0,visits=existing?.visits?:0)
      _state.value=s.copy(civicSites=s.civicSites+(n.id to saved))
      persistAutosave();_dataStatus.value="Organização salva.";true
    }.getOrElse{_dataStatus.value=it.message?:"Organização inválida.";false}
  }

  /** Explicit inter-session interval, local only. Never runs against wall time without permission. */
  fun advanceInterSession(minutes:Int):Boolean {
    if(minutes !in 1..1440||!_adventureStarted.value||archiveBusy||pendingTurn!=null||_motorStatus.value.busy||_motorStatus.value.questionBusy||_state.value.activeTest!=null||_state.value.companionRound!=null||_state.value.extended.active||_state.value.endingMode!=EndingMode.NONE)return false
    val before=_state.value;val old=gmPrivateState
    val intent=MotorIntent("inter_session",""+minutes+" minutos")
    val packet=MotorPacket(actions=listOf(MotorAction.Narration("Intervalo de campanha autorizado.")))
    val inst=currentAdventureInstanceId?.let(adventureRepo::loadInstance)
    val pkg=inst?.let{adventureRepo.getPackage(it.packageId)}
    val events=WorldRuntime.project(before,old,before.copy(scene=before.scene.copy(presentNpcs=emptyList())),old,intent,packet,pkg,false)
    if(events.errors.isNotEmpty()){_dataStatus.value=events.errors.joinToString("; ");return false}
    gmPrivateState=events.gm
    _state.value=events.game.copy(narrativeJournal=before.narrativeJournal+NarrativeBeat("Mestre","Intervalo autorizado",before.scene.location,"Passaram "+minutes+" minutos. Nenhuma ação dos personagens foi presumida."))
    persistAutosave();_dataStatus.value="Intervalo concluído.";return true
  }

  fun advanceWorld() {
    if(archiveBusy || _state.value.companionRound!=null || pendingTurn!=null || _motorStatus.value.busy || _motorStatus.value.questionBusy || _state.value.activeTest!=null) return
    requestMotor(MotorIntent("world_beat","Uma reação causal nova do mundo sem decidir pelos personagens."))
  }

  fun assignMapPosition(name:String,x:Float,y:Float) {
    if(_motorStatus.value.busy || _motorStatus.value.questionBusy) return
    runCatching { RevealedGeography.assign(_state.value,name,x,y) }.onSuccess { _state.value=it; persistAutosave() }.onFailure { _dataStatus.value=it.message.orEmpty() }
  }

  fun submitTravelIntent(text: String) {
    if(archiveBusy || _state.value.companionRound!=null || pendingTurn!=null || _motorStatus.value.busy || _motorStatus.value.questionBusy || _state.value.activeTest!=null || HumanMasterTurn.control(_state.value)!=CharacterControl.MANUAL) return
    dispatch(GameEvent.PlayerActionDeclared(text))
    if (_state.value.lastError == null) requestMotor(MotorIntent(type = "travel_request", text = text))
  }

  fun submitTestResultToMotor() {
    if(archiveBusy || _motorStatus.value.busy || _motorStatus.value.questionBusy) return
    val saved=pendingTurn
    if(saved!=null && saved.intent.type in setOf("test_result","extended_test_result") && saved.matches(_state.value,gmPrivateState,currentAdventureInstanceId)) { retryRejectedTurn();return }
    val test = _state.value.activeTest ?: return
    val result = _state.value.testResolution ?: return
    if (result.reportedToGm || _motorStatus.value.busy || _motorStatus.value.questionBusy) return

    val extendedIndex = test.extendedSceneIndex
    if (extendedIndex != null) {
      val extScene = _state.value.extended.scenes.getOrNull(extendedIndex) ?: return
      if (extScene.successes == null) {
        dispatch(GameEvent.FinalizeExtendedKidSceneFromTest)
        if (_state.value.lastError != null) return
      }
    }

    if (!_motorConfig.value.apiKeyConfigured) {
      markMotorTransportOffline("Resultado pronto, mas a chave Gemini não está configurada para enviar ao Mestre.")
      return
    }
    // Only acknowledge after the model returned a validated narration. This prevents
    // a permanently disabled button when network/model processing fails.
    val extScene = extendedIndex?.let { _state.value.extended.scenes.getOrNull(it) }
    requestMotor(MotorIntent(
      type = if (extendedIndex != null) "extended_test_result" else "test_result",
      successes = result.successes,
      requiredSuccesses = test.requiredSuccesses,
      extendedKid = extScene?.kid,
      extendedSkill = extScene?.skill,
      extendedSceneIndex = extendedIndex,
      bonusEffects = result.bonusEffects.map { it.effectId + (it.target?.let { target -> ":$target" } ?: "") }
    ))
  }

  /**
   * Single entry point for every authoritative response produced by Motor Barbara.
   * Transport/network code must call this method rather than dispatching GameEvents itself.
   */
  fun applyMotorPacket(packet:MotorPacket,wireRejected:List<String> = emptyList()):MotorApplyResult {
    val result=MotorBarbaraFirewall.apply(_state.value,gmPrivateState,packet)
    if(result.rejected.isNotEmpty() || wireRejected.isNotEmpty()) return result.copy(gameState=_state.value,privateState=gmPrivateState,routeHint=MotorRouteHint.NONE,acceptedActions=0,rejected=result.rejected+wireRejected)
    return commitMotorResult(packet,wireRejected,result)
  }

  private fun commitMotorResult(packet:MotorPacket,wireRejected:List<String>,rawResult:MotorApplyResult,intent:MotorIntent?=null):MotorApplyResult {
    val result=if(rawResult.acceptedActions>0) rawResult.copy(gameState=SessionJournal.commit(_state.value,PartyPosition.move(_state.value,rawResult.gameState,intent),packet,intent)) else rawResult
    _state.value = result.gameState
    gmPrivateState = result.privateState
    _motorRoute.value = result.routeHint
    // Persist imported encounter/objective progress through a local whitelist.
    if (result.acceptedActions > 0 && result.rejected.none { it.contains("Perfil mecânico incompatível") }) {
      val instanceId = currentAdventureInstanceId
      val inst = instanceId?.let(adventureRepo::loadInstance)
      val pkg = inst?.let { adventureRepo.getPackage(it.packageId) }
      if (inst != null && pkg != null) {
        val sceneLoc = pkg.locations.firstOrNull { it.name == result.gameState.scene.location }?.id
          ?: inst.currentLocationId
        val current = inst.copy(currentLocationId = sceneLoc,
          discoveredClues = result.gameState.revealed.clues.toList())
        val updated = AdventureRuntimeProgress.apply(current, pkg, packet)
        if (updated != inst) adventureRepo.saveInstance(updated)
      }
    }
    val rejectedCount = result.rejected.size + wireRejected.size
    _motorStatus.value = MotorRuntimeStatus(
      firewallReady = true,
      transportConnected = true,
      busy = false,
      lastAcceptedActions = result.acceptedActions,
      lastRejectedActions = rejectedCount,
      lastMessage = if (rejectedCount == 0) {
        "Resposta do Mestre validada: ${result.acceptedActions} evento(s) aceito(s)."
      } else {
        "Resposta filtrada: ${result.acceptedActions} aceito(s), $rejectedCount rejeitado(s)."
      }
    )
    persistAutosave()
    return result
  }

  fun markMotorTransportOffline(message: String = "Transporte do Mestre indisponível.") {
    _motorStatus.value = _motorStatus.value.copy(transportConnected = false, busy = false, lastMessage = message, streamingNarrative = "")
  }

  fun retryRejectedTurn() {
    if(archiveBusy || _motorStatus.value.busy || _motorStatus.value.questionBusy) return
    val saved=rejectedTurn ?: return
    if(pendingTurn?.matches(_state.value,gmPrivateState,currentAdventureInstanceId)!=true) {
      rejectedTurn=null; pendingTurn=null; prefs.edit().remove(KEY_PENDING_TURN).apply()
      _motorStatus.value=_motorStatus.value.copy(retryAvailable=false,lastMessage="A sessão mudou; declare uma nova ação.")
      return
    }
    requestMotor(saved.first)
  }
  private fun rejectOrRepair(intent:MotorIntent,state:GameState,gm:GmPrivateState,correction:String,repair:Boolean) {
    if(_state.value!=state || gmPrivateState!=gm) {
      markMotorTransportOffline("A sessão mudou; nenhuma consequência foi aplicada.")
      return
    }
    val nextIntent=intent.copy(correction=correction)
    pendingTurn=PendingMotorTurn.create(nextIntent,state,gm,currentAdventureInstanceId)
    prefs.edit().putString(KEY_PENDING_TURN,pendingTurn!!.encode()).apply()
    if(repair) {
      _motorStatus.value=_motorStatus.value.copy(busy=false,streamingNarrative="",lastMessage="Mestre corrigindo o mesmo turno…",lastValidation=correction)
      requestMotor(nextIntent,false)
    } else {
      rejectedTurn=Triple(nextIntent,state,gm)
      _motorStatus.value=_motorStatus.value.copy(busy=false,transportConnected=true,streamingNarrative="",retryAvailable=true,lastValidation=correction,lastMessage="Turno não confirmado. Nenhuma consequência aplicada.")
    }
  }
  private fun requestMotor(intent: MotorIntent, retryIncomplete: Boolean = true) {
    if (archiveBusy || _motorStatus.value.busy || _motorStatus.value.questionBusy) return
    if (!motorTransport.hasApiKey()) {
      pendingTurn=PendingMotorTurn.create(intent,_state.value,gmPrivateState,currentAdventureInstanceId)
      rejectedTurn=Triple(intent,_state.value,gmPrivateState)
      prefs.edit().putString(KEY_PENDING_TURN,pendingTurn!!.encode()).apply()
      markMotorTransportOffline("Motor Barbara pronto, mas a chave Gemini não está configurada nesta build.")
      _motorStatus.value=_motorStatus.value.copy(retryAvailable=true)
      return
    }
    rejectedTurn=null
    _motorStatus.value = _motorStatus.value.copy(transportConnected = true, busy = true, lastMessage = if(intent.correction!=null) "Mestre corrigindo o mesmo turno…" else "Mestre pensando…", streamingNarrative = "",retryAvailable=false,lastValidation=intent.correction.orEmpty())
    val stateSnapshot = _state.value
    val privateSnapshot = gmPrivateState
    pendingTurn=PendingMotorTurn.create(intent,stateSnapshot,privateSnapshot,currentAdventureInstanceId)
    // Commit the replay ticket with its exact state before sending the network request.
    prefs.edit().putString(KEY_AUTOSAVE,GameSnapshotCodec.encode(stateSnapshot)).putString(KEY_GM_AUTOSAVE,GmPrivateSnapshotCodec.encode(privateSnapshot)).putString(KEY_PENDING_TURN,pendingTurn!!.encode()).apply()
    viewModelScope.launch {
      val agenda=currentAdventureInstanceId?.let(adventureRepo::loadInstance)?.let { adventureRepo.getPackage(it.packageId) }?.npcs.orEmpty()
      motorTransport.request(intent, stateSnapshot, privateSnapshot,agenda) { preview ->
        _motorStatus.value = _motorStatus.value.copy(streamingNarrative = preview, lastMessage = "Mestre narrando…")
      }
        .onSuccess { transport ->
          if(_state.value!=stateSnapshot || gmPrivateState!=privateSnapshot) {
            markMotorTransportOffline("A sessão mudou; nenhuma consequência foi aplicada.")
            return@onSuccess
          }
          val rawTrial=MotorBarbaraFirewall.apply(stateSnapshot,privateSnapshot,transport.parsed.packet)
          val inst=currentAdventureInstanceId?.let(adventureRepo::loadInstance)
          val pkg=inst?.let { adventureRepo.getPackage(it.packageId) }
          val events=WorldRuntime.project(stateSnapshot,privateSnapshot,rawTrial.gameState,rawTrial.privateState,intent,transport.parsed.packet,pkg)
          val trial=rawTrial.copy(gameState=events.game,privateState=events.gm)
          val atFinal=inst?.let { it.copy(currentLocationId=pkg?.locations?.firstOrNull { l -> l.name==trial.gameState.scene.location }?.id ?: it.currentLocationId) }
          val progressErrors=events.errors+AdventureRuntimeProgress.validate(atFinal,pkg,transport.parsed.packet)+(if(events.invalidCast) listOf("Elenco: a agenda confirmada deslocou um NPC; respeite o novo horário ou justifique explicitamente sua permanência.") else emptyList())
          if(trial.rejected.isNotEmpty() || transport.parsed.rejectedWireActions.isNotEmpty() || progressErrors.isNotEmpty()) {
            rejectOrRepair(intent,stateSnapshot,privateSnapshot,MotorTurnRecovery.correction(trial.rejected+transport.parsed.rejectedWireActions)+(if(progressErrors.isNotEmpty()) "; "+progressErrors.joinToString("; ") else ""),retryIncomplete)
            return@onSuccess
          }
          val narration=transport.parsed.packet.actions.filterIsInstance<MotorAction.Narration>().lastOrNull()
          var next=if(narration==null) trial.gameState else trial.gameState.copy(actionDraft="",companionProposals=trial.gameState.companionProposals.filterNot { intent.type=="curated_approved" && it.actor.equals(stateSnapshot.kid.name,true) && it.action==intent.text })
          val round=next.companionRound
          if(narration!=null && next.activeTest==null && round?.remaining?.firstOrNull()?.equals(stateSnapshot.kid.name,true)==true && intent.type in setOf("master_turn","test_result","extended_test_result")) next=next.copy(companionRound=round.complete(stateSnapshot.kid.name))
          pendingTurn=null; rejectedTurn=null
          val rendered=WorldNarrativeBridge.render(stateSnapshot,next,transport.parsed.packet)
          commitMotorResult(rendered.packet,transport.parsed.rejectedWireActions,trial.copy(gameState=rendered.game),intent)
          _motorStatus.value=_motorStatus.value.copy(servedModel=transport.servedModel,firstTextMs=transport.firstTextMs,totalMs=transport.totalMs)
          // MASTER uses actual local dice; the narration cannot invent a roll.
          if(HumanMasterTurn.control(_state.value)==CharacterControl.MASTER && _state.value.activeTest!=null && _state.value.testResolution==null && intent.type !in setOf("help_request","item_proposal")) {
            roll()
            if(_state.value.testResolution!=null) submitTestResultToMotor()
          } else if(narration!=null && _state.value.activeTest==null && _state.value.endingMode==EndingMode.NONE && !_state.value.extended.active) {
            if(_state.value.companionRound!=null)continueCompanionRound()
            else if(intent.type in setOf("free_action","travel_request","test_result","extended_test_result") && HumanMasterTurn.control(_state.value)==CharacterControl.MANUAL) startCompanionRound()
          }
        }
        .onFailure { error ->
          val rawMessage = error.message.orEmpty()
          val validation=error as? MotorTurnRejected
          if(validation!=null || rawMessage.contains("respondeu de forma incompleta",ignoreCase=true) || rawMessage.contains("Formato de narração inválido")) {
            rejectOrRepair(intent,stateSnapshot,privateSnapshot,validation?.guidance ?: "Revise agência, continuidade, elenco, teste e formato. Use apenas diretivas necessárias.",retryIncomplete)
          } else {
            if(intent.type in setOf("test_result","extended_test_result") && _state.value==stateSnapshot && _state.value.testResolution?.reportedToGm==true) dispatch(GameEvent.SetTestResultReported(false))
            val safeMessage = if (rawMessage.contains('{') || rawMessage.length > 220 || rawMessage.contains("character ", ignoreCase = true)) {
              "O Mestre não conseguiu concluir a resposta. Tente a ação novamente."
            } else rawMessage.ifBlank { "Falha ao acionar o Motor Barbara." }
            markMotorTransportOffline(safeMessage)
            if(_state.value==stateSnapshot && gmPrivateState==privateSnapshot) {
              rejectedTurn=Triple(intent,stateSnapshot,privateSnapshot)
              _motorStatus.value=_motorStatus.value.copy(retryAvailable=true)
            }
            _dataStatus.value = safeMessage
          }
        }
    }
  }

  fun consumeMotorRoute() {
    _motorRoute.value = MotorRouteHint.NONE
  }

  fun applyGroupHelp(memberName: String) {
    val current = _state.value
    if (current.activeTest == null || current.testResolution != null) {
      _dataStatus.value = "A ajuda precisa ser definida antes da rolagem."
      return
    }
    val member = current.group.members.firstOrNull { it.name.equals(memberName, ignoreCase = true) }
    if (member == null || member.broken || !PartyPosition.isPresent(current,member.name) || member.name.equals(current.kid.name, ignoreCase = true)) {
      _dataStatus.value = "Ajudante inválido ou indisponível."
      return
    }
    dispatch(GameEvent.ApplyHelp(member.name))
    _dataStatus.value = if (_state.value.lastError == null) "Ajuda de ${member.name}: +1 dado antes da rolagem." else _state.value.lastError.orEmpty()
  }

  private fun rememberCurrentKid() {
    val state = _state.value
    val old = runCatching { JSONObject(prefs.getString(KEY_KID_ROSTER, "{}") ?: "{}") }.getOrDefault(JSONObject())
    old.put(state.rulesProfile.name + "|" + state.kid.name, KidJsonCodec.encode(state.rulesProfile, state.kid))
    prefs.edit().putString(KEY_KID_ROSTER, old.toString()).apply()
  }

  fun selectGroupKid(memberName: String) {
    if(archiveBusy || _state.value.companionRound!=null || pendingTurn!=null) { _dataStatus.value="Finalize a rodada ou retome o turno pendente antes de trocar de personagem."; return }
    selectGroupKidInternal(memberName)
  }
  private fun selectGroupKidInternal(memberName: String) {
    val current = _state.value
    val member = current.group.members.firstOrNull { it.name.equals(memberName, ignoreCase = true) } ?: return
    if (member.name.equals(current.kid.name, ignoreCase = true)) return
    if(current.activeTest!=null || _motorStatus.value.busy || _motorStatus.value.questionBusy) {
      _dataStatus.value="Finalize o turno ou teste antes de trocar o personagem ativo."
      return
    }
    rememberCurrentKid()
    val roster = runCatching { JSONObject(prefs.getString(KEY_KID_ROSTER, "{}") ?: "{}") }.getOrDefault(JSONObject())
    val stored = current.characterSheets[member.name] ?: roster.optString(current.rulesProfile.name + "|" + member.name)
    val selected = stored.takeIf { it.isNotBlank() }?.let { runCatching { KidJsonCodec.decodeForProfile(it, current.rulesProfile) }.getOrNull() }
    if(selected==null || !selected.name.equals(member.name,true)) { _dataStatus.value="Ficha de ${member.name} indisponível ou inválida. Restaure a ficha original; nenhuma ficha aleatória foi criada."; return }
    val previous=KidJsonCodec.encode(current.rulesProfile,current.kid)
    _state.value = PartyPosition.focus(current.copy(characterSheets=current.characterSheets+(current.kid.name to previous)),selected.copy(conditions=member.conditions,broken=member.broken))
    persistAutosave()
    _dataStatus.value = "Ficha individual selecionada: ${selected.name}."
  }

  fun submitHelpProposal() {
    val test = _state.value.activeTest ?: return
    if (_state.value.testResolution != null || test.helperKid != null) return
    requestMotor(MotorIntent(type = "help_request", text = "Quero pedir ajuda de um Kid do grupo que possa contribuir de forma plausível com esta ação."))
  }

  fun submitIconicItemProposal() {
    val test = _state.value.activeTest ?: return
    if (_state.value.testResolution != null || test.approvedItemBonus != 0) return
    requestMotor(MotorIntent(type = "item_proposal", text = "Proponho usar meu Item Icônico: ${_state.value.kid.iconicItemName}."))
  }

  fun submitMysteryItemProposal(itemName: String) {
    val test = _state.value.activeTest ?: return
    if (_state.value.testResolution != null || test.approvedItemBonus != 0) return
    val item = _state.value.kid.items.firstOrNull { it.name.equals(itemName.trim(), ignoreCase = true) } ?: return
    if (item.kind != KidItemKind.MYSTERY || !RulesProfiles.validItem(_state.value.rulesProfile,item)) {
      _dataStatus.value = "Este objeto não possui bônus mecânico de Item no perfil ativo."
      return
    }
    requestMotor(MotorIntent(type = "item_proposal", text = "Proponho usar o Item '${item.name}', cujo bônus registrado no estado é +${item.bonus}."))
  }

  fun roll() {
    if(_motorStatus.value.busy || _motorStatus.value.questionBusy) return
    val current = _state.value
    if(current.activeTest==null || current.testResolution!=null) return
    val count = current.finalPool()
    if (!current.kid.broken && current.activeTest != null && count <= 0) {
      dispatch(GameEvent.RollResult(emptyList()))
      _dataStatus.value = currentStateErrorOr("Pool Tales 0: caso bloqueado pelo firewall Tales/Flood.")
      return
    }
    val dice = List(count) { Random.nextInt(1, 7) }
    dispatch(GameEvent.RollResult(dice))
  }

  private fun currentStateErrorOr(fallback: String): String = _state.value.lastError?.takeIf { it.isNotBlank() } ?: fallback

  fun spendLuck() {
    val result = _state.value.testResolution ?: return
    val rerolled = List(result.dice.count { it != 6 }) { Random.nextInt(1, 7) }
    dispatch(GameEvent.SpendLuck(rerolled))
  }

  fun push(condition: Condition?) {
    val result = _state.value.testResolution ?: return
    val rerolled = List(result.dice.count { it != 6 }) { Random.nextInt(1, 7) }
    dispatch(GameEvent.PushRoll(condition, rerolled))
  }

  fun usePride() = dispatch(GameEvent.UsePride)
  fun useShame() = dispatch(GameEvent.UseShame)
  fun useScar(index:Int) = dispatch(GameEvent.UseScar(index))
  fun recordFloodScar(text:String) {
    val count=_state.value.kid.scars.size+1
    val roll=if(count in 2..5) Random.nextInt(1,7) else null
    dispatch(GameEvent.RecordFloodScar(text,roll))
  }
  fun healFloodScar(index:Int) = dispatch(GameEvent.HealAcceptedScar(index,true))
  fun setFloodFriction(text:String) = dispatch(GameEvent.SetFriction(text))
  fun resolveFloodFriction(troubleOccurred:Boolean) = dispatch(GameEvent.ResolveFriction(troubleOccurred))
  fun applyInformationBonus() = dispatch(GameEvent.ApplyInformationBonus)
  fun applyContactItemBonus() = dispatch(GameEvent.ApplyContactItemBonus)
  fun applyLeadershipComfort(condition:Condition) = dispatch(GameEvent.ApplyLeadershipComfort(condition))
  fun purchaseBonusEffect(effectId:String,target:String?) = dispatch(GameEvent.PurchaseBonusEffect(effectId,target))
  fun assignLeadershipDice(kid:String) = dispatch(GameEvent.AssignLeadershipDice(kid,1))
  fun promoteMysteryItemToIconic(itemName:String) = dispatch(GameEvent.PromoteMysteryItemToIconic(itemName))
  fun setXpAnswer(index: Int, yes: Boolean) = dispatch(GameEvent.SetXpAnswer(index, yes))
  fun confirmMysteryEnd() = dispatch(GameEvent.ConfirmMysteryEnd)
  fun improveSkill(skill: String) = dispatch(GameEvent.ImproveSkill(skill))
  fun startExtendedKidScene(): Boolean {
    val current = _state.value
    val index = current.extended.nextUnresolvedIndex ?: return false
    if (current.activeTest?.extendedSceneIndex == index) return true
    dispatch(GameEvent.BeginExtendedKidScene)
    return _state.value.lastError == null && _state.value.activeTest?.extendedSceneIndex == index
  }

  fun acceptExtendedCompromise(marks: List<CompromiseMark>) {
    dispatch(GameEvent.AcceptCompromise(marks))
    if (_state.value.lastError == null) requestMotor(MotorIntent(type = "extended_compromise_accepted"))
  }

  fun declineExtendedCompromise() {
    dispatch(GameEvent.DeclineCompromise)
    if (_state.value.lastError == null) requestMotor(MotorIntent(type = "extended_compromise_declined"))
  }

  fun setBirthdayPassed(passed: Boolean) = dispatch(GameEvent.SetBirthdayPassed(passed))
  fun applyBirthdayAttribute(attribute: String) = dispatch(GameEvent.ApplyBirthdayAttribute(attribute))

  fun saveBetweenMysteryChanges(problem: String, drive: String, pride: String, iconic: String, relationshipsText: String) {
    val relationships = relationshipsText.lineSequence()
      .map { it.trim() }
      .filter { it.isNotBlank() }
      .mapNotNull { line ->
        val separator = when {
          " — " in line -> " — "
          " - " in line -> " - "
          else -> null
        }
        if (separator == null) null else {
          val name = line.substringBefore(separator).trim()
          val description = line.substringAfter(separator).trim()
          if (name.isBlank() || description.isBlank()) null else KidRelationship(name, description)
        }
      }.toList()
    if (relationships.isEmpty()) {
      _dataStatus.value = "Relacionamentos: use uma linha por pessoa no formato Nome — descrição."
      return
    }
    val flood=_state.value.rulesProfile==RulesProfile.FLOOD_TEENS
    dispatch(GameEvent.ApplyBetweenMysteryChanges(
      problem=problem,
      drive=if(flood) null else drive,
      prideText=if(flood) null else pride,
      shameText=if(flood) pride else null,
      iconicItemName=iconic,
      relationships=relationships
    ))
  }

  fun confirmBetweenMysteryReview() = dispatch(GameEvent.ConfirmBetweenMysteryReview)
  fun startNextSession() = dispatch(GameEvent.StartNextSession)


  private fun newRoster(profile:RulesProfile,primary:KidState):GameState {
    val used=mutableSetOf(primary.name.lowercase())
    val others=List(3){ index ->
      val raw=if(profile==RulesProfile.FLOOD_TEENS) RandomTeenFactory.create() else RandomKidFactory.create()
      var name=raw.name; var suffix=2
      while(!used.add(name.lowercase())) { name=raw.name+" "+suffix; suffix++ }
      raw.copy(name=name)
    }
    val characters=listOf(primary)+others
    val members=characters.map { GroupMemberState(it.name,it.archetype,it.portraitAssetKey,it.conditions,it.broken) }
    val group=GroupState(
      members=members,
      relationships=emptyList(),
      hideoutName=if(profile==RulesProfile.FLOOD_TEENS) "Ponto de encontro" else "Cabana no bosque",
      hideoutDescription=if(profile==RulesProfile.FLOOD_TEENS) "Um lugar recorrente onde os Teens se encontram; Friction continua sendo uma regra separada." else "O esconderijo do grupo: um lugar seguro que os Kids mantêm em segredo.",
      notes=emptyList()
    )
    return GameState(rulesProfile=profile,kid=primary,group=group,characterSheets=characters.associate { it.name to KidJsonCodec.encode(profile,it) })
  }

  fun selectRulesProfile(profile:RulesProfile) {
    if (_adventureStarted.value) {
      _dataStatus.value="Encerre ou reinicie a campanha antes de trocar Tales/Kids por Flood/Teens."
      return
    }
    if (_state.value.rulesProfile==profile) return
    prefs.edit().remove(KEY_KID_ROSTER).apply() // Separate incompatible Tales/Flood rosters.
    val character=if(profile==RulesProfile.FLOOD_TEENS) RandomTeenFactory.create() else RandomKidFactory.create()
    _state.value=newRoster(profile,character)
    gmPrivateState=GmPrivateState()
    persistAutosave()
    _dataStatus.value=if(profile==RulesProfile.FLOOD_TEENS) "Things from the Flood / Teens selecionado." else "Tales from the Loop / Kids selecionado."
  }

  fun createRandomKid() {
    if(_motorStatus.value.busy || _motorStatus.value.questionBusy || _state.value.activeTest!=null) return
    val profile=_state.value.rulesProfile
    val kid=if(profile==RulesProfile.FLOOD_TEENS) RandomTeenFactory.create() else RandomKidFactory.create()
    check(if(profile==RulesProfile.FLOOD_TEENS) RandomTeenFactory.validateCreation(kid) else RandomKidFactory.validateCreation(kid)) { "Factory de personagem gerou ficha fora das regras do perfil ativo." }
    val members = _state.value.group.members.toMutableList()
    if (members.isEmpty()) {
      members += GroupMemberState(kid.name, kid.archetype, kid.portraitAssetKey)
    } else {
      val index = members.indexOfFirst { it.name.equals(_state.value.kid.name, ignoreCase = true) }.takeIf { it >= 0 } ?: 0
      members[index] = members[index].copy(
        name = kid.name,
        archetype = kid.archetype,
        portraitAssetKey = kid.portraitAssetKey,
        conditions = emptySet(),
        broken = false
      )
    }
    _state.value = _state.value.copy(
      kid = kid,
      group = _state.value.group.copy(members = members),
      activeTest = null,
      testResolution = null,
      lastError = null
    )
    persistAutosave()
    _dataStatus.value = if(profile==RulesProfile.FLOOD_TEENS) "Teen aleatório criado pelas regras Flood/Teens: ${kid.name}, ${kid.age} anos, ${kid.archetype}." else "Kid aleatório criado dentro dos limites de criação de Tales/Kids: ${kid.name}, ${kid.age} anos, ${kid.archetype}."
  }


  fun startAdventureFromPackage(pkg: AdventurePackage) {
    if (archiveBusy || _motorStatus.value.busy || _motorStatus.value.questionBusy) return
    pendingTurn=null; rejectedTurn=null
    val targetProfile = if (pkg.isFloodTeens()) RulesProfile.FLOOD_TEENS else RulesProfile.TALES_KIDS
    val keepDirectory = _state.value.rulesProfile==targetProfile && worldIdNow()==pkg.worldId.ifBlank { "malaren-islands" }
    val previousWorld = _state.value
    val previousGm=gmPrivateState
    if(_state.value.rulesProfile!=targetProfile) {
      prefs.edit().remove(KEY_KID_ROSTER).apply()
      val actor=if(targetProfile==RulesProfile.FLOOD_TEENS) RandomTeenFactory.create() else RandomKidFactory.create()
      _state.value=newRoster(targetProfile,actor)
    }

    val systemId = if (targetProfile == RulesProfile.FLOOD_TEENS) "flood-teens" else "tales-kids"
    val worldId = pkg.worldId.ifBlank { "malaren-islands" }
    val timelineId = "timeline-default"
    val currentKid = _state.value.kid
    val charId = currentKid.id.ifBlank { currentKid.name.lowercase().replace(" ", "-") }

    val identityKey = CharacterIdentityKey(
      systemId = systemId,
      worldId = worldId,
      timelineId = timelineId,
      characterId = charId
    )

    // Load existing character legacy and living world timeline (Scenario A -> B Continuity)
    val existingLegacy = adventureRepo.loadLegacy(identityKey)
    val existingTimeline = adventureRepo.loadTimeline(worldId, timelineId)

    // Merge persistent relationships from previous adventures
    val mergedRelationships = if (existingLegacy != null && existingLegacy.durableRelationships.isNotEmpty()) {
      val relMap = currentKid.relationships.associate { it.name to it.description }.toMutableMap()
      existingLegacy.durableRelationships.forEach { (name, desc) -> relMap[name] = desc }
      relMap.map { KidRelationship(it.key, it.value) }
    } else {
      currentKid.relationships
    }

    val refreshedKid = when (targetProfile) {
      RulesProfile.TALES_KIDS -> currentKid.copy(
        luck = currentKid.maxLuck,
        conditions = emptySet(),
        broken = false,
        prideAvailable = true,
        relationships = mergedRelationships
      )
      RulesProfile.FLOOD_TEENS -> currentKid.copy(
        luck = 0,
        conditions = emptySet(),
        broken = false,
        prideAvailable = false,
        shameAvailable = true,
        scarPending = false,
        relationships = mergedRelationships
      )
    }

    val locName = pkg.locations.firstOrNull { it.id == pkg.start.locationId }?.name ?: pkg.start.locationId
    val startNarrative = listOf(
      "=== ${pkg.title.uppercase()} ===",
      pkg.story.playerIntroduction.ifEmpty { pkg.story.premise },
      "Local inicial: $locName. O que vocês fazem a seguir?"
    )

    val season = existingTimeline?.seasonYear ?: if (targetProfile == RulesProfile.FLOOD_TEENS) "Outono de 1995" else "Outono de 1986"
    val weather = existingTimeline?.currentWeather ?: "Nublado com vento frio"

    _state.value = GameState(
      rulesProfile = targetProfile,
      kid = refreshedKid,
      group = _state.value.group,
      characterSheets = _state.value.characterSheets,
      npcDirectory = if(keepDirectory) previousWorld.npcDirectory else emptyMap(),
      deletedNpcs = if(keepDirectory) previousWorld.deletedNpcs else emptyMap(),
      npcPortraits = if(keepDirectory) previousWorld.npcPortraits.filterKeys { it in previousWorld.npcDirectory } else emptyMap(),
      worldArchive = if(keepDirectory) archivePublicWorld(previousWorld) else emptyList(),
      worldDay=if(keepDirectory) previousWorld.worldDay else 1,
      worldElapsedMinutes=if(keepDirectory) previousWorld.worldElapsedMinutes else 0L,
      worldRumors=if(keepDirectory) previousWorld.worldRumors else emptyList(),
      civicSites=if(keepDirectory) previousWorld.civicSites else emptyMap(),
      worldNews=if(keepDirectory) previousWorld.worldNews else emptyList(),
      weatherUntilMinute=if(keepDirectory) previousWorld.weatherUntilMinute else 0L,
      weatherSequence=if(keepDirectory) previousWorld.weatherSequence else 0,
      scene = SceneState(
        title = pkg.title,
        chapter = if (targetProfile == RulesProfile.FLOOD_TEENS) "MISTÉRIO IMPORTADO • FLOOD" else "MISTÉRIO IMPORTADO • TALES",
        seasonYear = if(keepDirectory) previousWorld.scene.seasonYear else season,
        location = locName,
        weather = if(keepDirectory) previousWorld.scene.weather else weather,
        time = if(keepDirectory && previousWorld.worldElapsedMinutes>0) previousWorld.scene.time else "16:30",
        daylight = WorldClimate.daylight(if(keepDirectory && previousWorld.worldElapsedMinutes>0) previousWorld.scene.time else "16:30")?:"Dia",
        visualAssetKey = "approved_scene_outono_loop",
        narrative = startNarrative,
        choices = SceneChoiceDefaults.standard()
      ),
      revealed = RevealedState(
        clues = emptySet(),
        locations = setOf(locName),
        connections = emptySet()
      ),
      routeHistory = listOf(locName)
    )

    _state.value=SessionJournal.begin(PartyPosition.initialize(_state.value))

    // Store GM-only secrets and world timeline knowledge in private state
    val gmFacts = pkg.secrets.filter { it.visibility.equals("gm_only", ignoreCase = true) }
      .associate { it.id to PrivateWorldFact(id = it.id, subject = "secret", value = it.truth, scope = "adventure") }
      .toMutableMap()

    // Structured goals/encounter IDs for the GM; the local engine validates each ID.
    pkg.objectives.forEach { obj ->
      gmFacts["objective-${obj.id}"] = PrivateWorldFact(
        id = "objective-${obj.id}", subject = "active_objective",
        value = "ID=${obj.id}; ${obj.description}; opcional=${obj.optional}", scope = "adventure")
    }
    pkg.encounters.forEach { enc ->
      gmFacts["encounter-${enc.id}"] = PrivateWorldFact(
        id = "encounter-${enc.id}", subject = "available_encounter",
        value = "ID=${enc.id}; local=${enc.locationId}; alternativas=${enc.alternatives.joinToString("; ")}", scope = "adventure")
    }

    // Add facts from existing legacy deeds
    existingLegacy?.confirmedDeeds?.forEach { d ->
      gmFacts["legacy-${d.id}"] = PrivateWorldFact(id = "legacy-${d.id}", subject = "deed", value = d.summary, scope = "world")
    }

    // Add facts from living world timeline events
    existingTimeline?.offSceneEventsJournal?.forEach { e ->
      gmFacts["timeline-${e.id}"] = PrivateWorldFact(id = "timeline-${e.id}", subject = "event", value = e.description, scope = "world")
    }

    val gmLocations = pkg.locations.associate { it.id to PrivateLocation(id = it.id, name = it.name) }
    val gmNpcs = pkg.npcs.filterNot{NpcDeletion.isDeleted(_state.value,it.id,it.name)}.associate { npc ->
      val defaultLoc = com.braseiro.talesvtt.life.NpcAgenda.scheduledLocation(npc,_state.value.scene.time,pkg.locations.map{it.id}.toSet()).orEmpty()
      val desc = npc.goals.joinToString("; ")
      npc.id to PrivateNpc(id = npc.id, name = npc.name, role = npc.role, description = desc, location = defaultLoc)
    }
    gmPrivateState = GmPrivateState(
      locations = gmLocations,
      npcs = directoryPrivateNpcs(_state.value.npcDirectory)+(if(keepDirectory) previousGm.npcs.filterKeys{it in _state.value.npcDirectory} else emptyMap())+gmNpcs,
      worldFacts = (if(keepDirectory) previousGm.worldFacts.filterValues{it.scope=="world"} else emptyMap())+gmFacts,
      social=if(keepDirectory) previousGm.social else SocialWorldState(),
      civic=if(keepDirectory) previousGm.civic else CivicPrivate(),
      countdowns=if(keepDirectory) previousGm.countdowns else emptyMap()
    )

    // Create and save active adventure playthrough instance
    if(existingTimeline==null) adventureRepo.saveTimeline(WorldTimelineState(worldId,timelineId,seasonYear=season,currentWeather=weather))
    val instance = adventureRepo.createInstance(pkg, timelineId = timelineId)
    currentAdventureInstanceId = instance.instanceId
    prefs.edit().putString(KEY_ACTIVE_INSTANCE_ID, instance.instanceId).apply()

    // Persist and navigate
    _adventureStarted.value = true
    prefs.edit().putBoolean(KEY_ADVENTURE_STARTED, true).apply()
    _dataStatus.value = "Mistério '${pkg.title}' iniciado com sucesso."
    persistAutosave()
    _motorRoute.value = MotorRouteHint.SCENE
    // Imported mysteries must request their first real Gemini narration too.
    if (motorTransport.hasApiKey()) {
      requestMotor(MotorIntent(type = "adventure_start", text =
        "Abra '${pkg.title}' em '${locName}' para o jogador. Premissa pública: ${pkg.story.playerIntroduction.ifBlank { pkg.story.premise }}. " +
        "Gancho: ${pkg.start.hook}. Produza uma abertura longa, sensorial, três ações e preserve todos os segredos."))
    } else {
      markMotorTransportOffline("Mistério importado iniciado com texto local: configure a chave Gemini para gerar a abertura.")
    }
  }

  fun retryOpeningNarration() {
    if (_motorStatus.value.busy) return
    if(!SessionJournal.canRetryOpening(_state.value)) { _dataStatus.value="A abertura já foi aceita. Continue a cena."; return }
    val pkg=currentAdventureInstanceId?.let(adventureRepo::loadInstance)?.let { adventureRepo.getPackage(it.packageId) }
    val opening=pkg?.let { "Premissa pública: ${it.story.playerIntroduction.ifBlank { it.story.premise }}. Gancho: ${it.start.hook}." } ?: _state.value.scene.narrative.joinToString("\n")
    requestMotor(MotorIntent("adventure_start","Abertura fiel a '${_state.value.scene.title}', em '${_state.value.scene.location}'. $opening"))
  }

  suspend fun generateAdventureWithAi(
    profile: RulesProfile,
    onSuccess: (AdventurePackage, Boolean) -> Unit,
    onError: (String) -> Unit = {}
  ) {
    if (!motorTransport.hasApiKey()) {
      val fallbackPkg = AdventureFactory.createProceduralAdventurePackage(profile.name)
      adventureRepo.savePackage(fallbackPkg)
      onSuccess(fallbackPkg, false)
      return
    }

    try {
      val result = motorTransport.generateAdventurePackage(profile)
      if (result.isSuccess) {
        val jsonText = result.getOrThrow()
        val validation = AdventurePackageValidator.parseAndValidate(jsonText)
        if (validation is AdventurePackageValidator.ValidationResult.Valid) {
          adventureRepo.savePackage(validation.adventurePackage)
          onSuccess(validation.adventurePackage, true)
          return
        }
      }
      val fallbackPkg = AdventureFactory.createProceduralAdventurePackage(profile.name)
      adventureRepo.savePackage(fallbackPkg)
      onSuccess(fallbackPkg, false)
    } catch (e: Exception) {
      val fallbackPkg = AdventureFactory.createProceduralAdventurePackage(profile.name)
      adventureRepo.savePackage(fallbackPkg)
      onSuccess(fallbackPkg, false)
    }
  }

  fun concludeCurrentAdventure(summary: String = "Mistério concluído com sucesso") {
    val currentId = currentAdventureInstanceId ?: prefs.getString(KEY_ACTIVE_INSTANCE_ID, null)
    if (currentId != null && adventureRepo.loadInstance(currentId)?.concluded == true) {
      _adventureStarted.value = false
      prefs.edit().putBoolean(KEY_ADVENTURE_STARTED, false).apply()
      _dataStatus.value = "Esse mistério já foi concluído; legado e relógio preservados sem duplicação."
      return
    }
    _adventureStarted.value = false
    prefs.edit().putBoolean(KEY_ADVENTURE_STARTED, false).apply()

    // 1. Update and save AdventureInstance
    val activeInstId = currentAdventureInstanceId ?: prefs.getString(KEY_ACTIVE_INSTANCE_ID, null)
    if (activeInstId != null) {
      val inst = adventureRepo.loadInstance(activeInstId)
      if (inst != null) {
        val concludedInst = inst.copy(
          concluded = true,
          outcomeSummary = summary,
          discoveredClues = _state.value.revealed.clues.toList()
        )
        adventureRepo.saveInstance(concludedInst)
      }
    }

    // 2. Build and save CharacterLegacyRecord with ConfirmedDeed (Idempotent)
    val currentKid = _state.value.kid
    val currentProfileStr = if (_state.value.rulesProfile == RulesProfile.FLOOD_TEENS) "FLOOD_TEENS" else "TALES_KIDS"
    val systemId = if (_state.value.rulesProfile == RulesProfile.FLOOD_TEENS) "flood-teens" else "tales-kids"
    val activeInstance = activeInstId?.let { adventureRepo.loadInstance(it) }
    val worldId = activeInstance?.worldId?.ifBlank { "malaren-islands" } ?: "malaren-islands"
    val timelineId = activeInstance?.timelineId?.ifBlank { "timeline-default" } ?: "timeline-default"
    val charId = currentKid.id.ifBlank { currentKid.name.lowercase().replace(" ", "-") }

    val identityKey = CharacterIdentityKey(
      systemId = systemId,
      worldId = worldId,
      timelineId = timelineId,
      characterId = charId
    )

    val existingLegacy = adventureRepo.loadLegacy(identityKey) ?: CharacterLegacyRecord(
      identityKey = identityKey,
      characterName = currentKid.name,
      profile = currentProfileStr
    )

    // Deterministic IDEMPOTENT deed id
    val deedId = "deed-${activeInstId ?: _state.value.scene.title.hashCode().toUInt().toString(16)}"
    val newDeed = ConfirmedDeed(
      id = deedId,
      adventureId = activeInstId ?: "adventure-completed",
      timestamp = System.currentTimeMillis(),
      locationId = _state.value.scene.location,
      summary = summary,
      witnesses = listOfNotNull(currentKid.anchorName.takeIf { it.isNotBlank() }),
      consequences = listOf("Investigação concluída")
    )

    val existingDeedIndex = existingLegacy.confirmedDeeds.indexOfFirst { it.id == deedId }
    val updatedDeeds = if (existingDeedIndex >= 0) {
      existingLegacy.confirmedDeeds.toMutableList().apply { set(existingDeedIndex, newDeed) }
    } else {
      existingLegacy.confirmedDeeds + newDeed
    }

    val relMap = existingLegacy.durableRelationships.toMutableMap()
    currentKid.relationships.forEach { r ->
      relMap[r.name] = r.description
    }

    val scarList = (existingLegacy.permanentScarsOrMarks + currentKid.scars.map { it.text }).distinct()

    val updatedLegacy = existingLegacy.copy(
      confirmedDeeds = updatedDeeds.distinctBy { it.id },
      completedAdventures = (existingLegacy.completedAdventures + (_state.value.scene.title)).distinct(),
      durableRelationships = relMap,
      permanentScarsOrMarks = scarList,
      lastUpdatedTimestamp = System.currentTimeMillis()
    )
    adventureRepo.saveLegacy(updatedLegacy)

    // Update Living World Timeline (B08)
    val currentTimeline = adventureRepo.loadTimeline(worldId, timelineId) ?: WorldTimelineState(
      worldId = worldId,
      timelineId = timelineId,
      seasonYear = _state.value.scene.seasonYear.ifBlank { if(_state.value.rulesProfile==RulesProfile.FLOOD_TEENS) "Outono de 1995" else "Outono de 1986" },
      currentWeather = _state.value.scene.weather
    )
    val offSceneEvent = OffSceneEvent(
      id = "event-${deedId}",
      day = _state.value.worldDay,
      locationId = _state.value.scene.location,
      description = "Conclusão do mistério '${_state.value.scene.title}': $summary",
      involvedNpcIds = listOfNotNull(currentKid.anchorName.takeIf { it.isNotBlank() }),
      worldStateChange = "Mistério ${_state.value.scene.title} finalizado com sucesso.",
      scheduledConsequence = "Repercussão da conclusão em "+_state.value.scene.location,
      consequenceTriggerDays = 3,
      consequenceReason = "Resolução dos fatos anômalos no local"
    )
    val updatedTimeline = currentTimeline.copy(
      elapsedFictionalDays=(_state.value.worldDay-1).coerceAtLeast(0),
      elapsedFictionalHours=(LocalLivingWorld.minute(_state.value.scene.time)?:0)/60,
      currentWeather=_state.value.scene.weather,seasonYear=_state.value.scene.seasonYear,
      npcKnowledgeGraph=gmPrivateState.social.minds.mapValues{it.value.known.keys.toList()}
    ).recordOffSceneEvent(offSceneEvent)
    adventureRepo.saveTimeline(updatedTimeline)

    // 3. Sample a life event via lifeEngine
    val outcome = runCatching {
      lifeEngine.sampleLifeEvent(
        profile = currentProfileStr,
        turnCount = _state.value.routeHistory.size,
        currentLocation = _state.value.scene.location
      )
    }.getOrNull()
    _dataStatus.value = "Mistério encerrado. Legado e linha do tempo do mundo persistidos." +
      if (outcome?.passedCoherenceFilter == true) " Desdobramento proposto: ${outcome.manifestation.description}"
      else if (outcome == null) " Matriz de vida indisponível; nenhum acontecimento foi inventado."
      else ""
    persistAutosave()
  }

  fun startRandomAdventure() {
    if (archiveBusy || _motorStatus.value.busy || _motorStatus.value.questionBusy) return
    val history = prefs.getString(KEY_ADVENTURE_HISTORY, "").orEmpty()
      .split("\n").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    val profile=_state.value.rulesProfile
    if(profile==RulesProfile.FLOOD_TEENS && _state.value.kid.removedFromPlay) {
      _dataStatus.value="Este Teen deixou o jogo. Crie um novo Teen antes de iniciar outro Mistério."
      return
    }
    val previousWorld=_state.value
    val previousGm=gmPrivateState
    val keepDirectory=worldIdNow()=="malaren-islands"
    pendingTurn=null; rejectedTurn=null
    currentAdventureInstanceId=null
    prefs.edit().remove(KEY_ACTIVE_INSTANCE_ID).apply()
    val seed = AdventureFactory.create(history)
    val activeSeed = if(profile==RulesProfile.FLOOD_TEENS) seed.copy(seasonYear="Outono, 1995") else seed
    val nextHistory = (history + "${profile.wireName}|${seed.signature}").joinToString("\n")
    prefs.edit().putString(KEY_ADVENTURE_HISTORY, nextHistory).apply()

    val refreshedKid = when(profile) {
      RulesProfile.TALES_KIDS -> _state.value.kid.copy(luck=_state.value.kid.maxLuck,conditions=emptySet(),broken=false,prideAvailable=true)
      RulesProfile.FLOOD_TEENS -> _state.value.kid.copy(luck=0,conditions=emptySet(),broken=false,prideAvailable=false,shameAvailable=true,scarPending=false)
    }
    val refreshedMembers = _state.value.group.members.map { member ->
      if (member.name.equals(_state.value.kid.name, ignoreCase = true)) {
        member.copy(
          name = refreshedKid.name,
          archetype = refreshedKid.archetype,
          portraitAssetKey = refreshedKid.portraitAssetKey,
          conditions = emptySet(),
          broken = false
        )
      } else member.copy(conditions = emptySet(), broken = false)
    }
    _state.value = GameState(
      rulesProfile = profile,
      kid = refreshedKid,
      group = _state.value.group.copy(members = refreshedMembers),
      characterSheets = _state.value.characterSheets,
      npcDirectory = if(keepDirectory) previousWorld.npcDirectory else emptyMap(),
      deletedNpcs = if(keepDirectory) previousWorld.deletedNpcs else emptyMap(),
      npcPortraits = if(keepDirectory) previousWorld.npcPortraits.filterKeys { it in previousWorld.npcDirectory } else emptyMap(),
      worldArchive = if(keepDirectory) archivePublicWorld(previousWorld) else emptyList(),
      worldDay=if(keepDirectory) previousWorld.worldDay else 1,
      worldElapsedMinutes=if(keepDirectory) previousWorld.worldElapsedMinutes else 0L,
      worldRumors=if(keepDirectory) previousWorld.worldRumors else emptyList(),
      civicSites=if(keepDirectory) previousWorld.civicSites else emptyMap(),
      worldNews=if(keepDirectory) previousWorld.worldNews else emptyList(),
      weatherUntilMinute=if(keepDirectory) previousWorld.weatherUntilMinute else 0L,
      weatherSequence=if(keepDirectory) previousWorld.weatherSequence else 0,
      scene = SceneState(
        title = activeSeed.title,
        chapter = if(profile==RulesProfile.FLOOD_TEENS) "NOVO MISTÉRIO • FLOOD" else "NOVA AVENTURA",
        seasonYear = if(keepDirectory) previousWorld.scene.seasonYear else activeSeed.seasonYear,
        location = activeSeed.location,
        weather = if(keepDirectory) previousWorld.scene.weather else activeSeed.weather,
        time = if(keepDirectory && previousWorld.worldElapsedMinutes>0) previousWorld.scene.time else activeSeed.time,
        daylight = WorldClimate.daylight(if(keepDirectory && previousWorld.worldElapsedMinutes>0) previousWorld.scene.time else activeSeed.time)?:activeSeed.daylight,
        visualAssetKey = activeSeed.visualAsset,
        narrative = activeSeed.localOpeningNarrative(),
        choices = SceneChoiceDefaults.standard()
      ),
      revealed = RevealedState(clues = emptySet(), locations = setOf(activeSeed.location), connections = emptySet()),
      routeHistory = listOf(activeSeed.location)
    )
    _state.value=SessionJournal.begin(PartyPosition.initialize(_state.value))
    gmPrivateState = GmPrivateState(npcs=directoryPrivateNpcs(_state.value.npcDirectory)+(if(keepDirectory) previousGm.npcs.filterKeys{it in _state.value.npcDirectory} else emptyMap()),social=if(keepDirectory) previousGm.social else SocialWorldState(),civic=if(keepDirectory) previousGm.civic else CivicPrivate(),countdowns=if(keepDirectory) previousGm.countdowns else emptyMap(),worldFacts=if(keepDirectory) previousGm.worldFacts.filterValues{it.scope=="world"} else emptyMap())

    // The player's explicit tap is the authoritative start. Gemini enriches the opening,
    // but a network/model failure can no longer trap the user on MENU.
    _adventureStarted.value = true
    prefs.edit().putBoolean(KEY_ADVENTURE_STARTED, true).apply()
    _dataStatus.value = if (motorTransport.hasApiKey()) {
      "Aventura criada. O Mestre está enriquecendo a cena inicial…"
    } else {
      "Aventura criada em modo local. Configure a chave Gemini para o Mestre continuar a narrar."
    }
    persistAutosave()
    _motorRoute.value = MotorRouteHint.SCENE

    if (motorTransport.hasApiKey()) {
      requestMotor(MotorIntent(type = "adventure_start", text = activeSeed.motorBrief()))
    } else {
      markMotorTransportOffline("Aventura iniciada; Motor Barbara offline até uma chave Gemini ser configurada.")
    }
  }

  fun saveMotorConfig(apiKey: String?, model: String, ttsModel: String, ttsVoice: String, ttsMode: String) {
    if(_motorStatus.value.busy || _motorStatus.value.questionBusy) return
    motorTransport.saveConfig(apiKey, model, ttsModel, ttsVoice, ttsMode)
    _motorConfig.value = motorTransport.currentConfig()
    _motorStatus.value = _motorStatus.value.copy(
      transportConnected = false,
      busy = false,
      lastMessage = if (_motorConfig.value.apiKeyConfigured) {
        "Configuração salva. A próxima ação validará a conexão com o Mestre."
      } else {
        "Modelo salvo, mas ainda falta configurar a chave Gemini."
      }
    )
  }

  fun clearMotorLocalApiKey() {
    if(_motorStatus.value.busy || _motorStatus.value.questionBusy) return
    motorTransport.clearLocalApiKey()
    _motorConfig.value = motorTransport.currentConfig()
    _motorStatus.value = _motorStatus.value.copy(
      transportConnected = false,
      busy = false,
      lastMessage = if (_motorConfig.value.apiKeyConfigured) {
        "Override local removido; usando a chave injetada pela build."
      } else {
        "Override local removido; nenhuma chave Gemini disponível nesta build."
      }
    )
  }

  private fun captureActiveAdventure():com.braseiro.talesvtt.data.ActiveAdventureBackup? {
    val id=currentAdventureInstanceId ?: return null
    val inst=requireNotNull(adventureRepo.loadInstance(id)){"Instância ativa indisponível; backup não pode ser declarado completo."}
    val pkg=requireNotNull(adventureRepo.getPackage(inst.packageId)){"Pacote ativo indisponível."}
    return com.braseiro.talesvtt.data.ActiveAdventureBackup(pkg,inst,adventureRepo.loadTimeline(inst.worldId,inst.timelineId)).validate(_state.value)
  }
  private fun restoreActiveAdventure(bundle:com.braseiro.talesvtt.data.ActiveAdventureBackup?) {
    if(bundle!=null) {
      require(adventureRepo.savePackage(bundle.pkg)){"Falha ao restaurar pacote."}
      bundle.timeline?.let { require(adventureRepo.saveTimeline(it)){"Falha ao restaurar linha temporal."} }
      require(adventureRepo.saveInstance(bundle.instance)){"Falha ao restaurar instância."}
    }
    currentAdventureInstanceId=bundle?.instance?.instanceId
    pendingTurn=null; rejectedTurn=null
    _motorStatus.value=_motorStatus.value.copy(retryAvailable=false,lastValidation="",streamingNarrative="")
  }
  fun exportCampaignBackup(uri: Uri) {
    if(archiveBusy || _motorStatus.value.busy || _motorStatus.value.questionBusy || _manualLibraryStatus.value.busy) return
    archiveBusy=true
    viewModelScope.launch {
      val game=_state.value; val gm=gmPrivateState
      runCatching { val active=captureActiveAdventure(); kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { fullArchive.write(uri,game,gm,active) } }
        .onSuccess { _dataStatus.value = "Backup ZIP completo: campanha, aventuras, legados, PDFs e índices verificados." }
        .onFailure { _dataStatus.value = "Falha no backup: ${it.message}" }
      archiveBusy=false
    }
  }

  fun importCampaignBackup(uri: Uri) {
    if(archiveBusy || _motorStatus.value.busy || _motorStatus.value.questionBusy || _manualLibraryStatus.value.busy || autoBackupRunning) return
    archiveBusy=true
    val before=_state.value
    viewModelScope.launch {
      runCatching {
        val prepared=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){fullArchive.prepare(uri)}
        val payload=prepared.payload
        if(_state.value!=before || _motorStatus.value.busy || _motorStatus.value.questionBusy) {prepared.stage?.deleteRecursively();error("Sessão mudou durante a importação.")}
        fullArchive.install(prepared){restoreActiveAdventure(payload.activeAdventure)}
        _manualLibraryStatus.value=ManualLibraryStatus(manuals=manualLibrary.listManuals())
        payload
      }.onSuccess { payload ->
          if(payload.game.characterSheets.isNotEmpty()) prefs.edit().remove(KEY_KID_ROSTER).apply()
          _state.value = SessionJournal.recover(PartyPosition.migrate(payload.game))
          gmPrivateState = payload.gmPrivate
          _adventureStarted.value = true
          prefs.edit().putBoolean(KEY_ADVENTURE_STARTED, true).apply()
          persistAutosave()
          _dataStatus.value = if(payload.activeAdventure!=null) "Backup restaurado com a instância da aventura e linha temporal disponível." else "Estado restaurado sem vínculo com outra aventura; backup antigo ou aventura local."
        }
        .onFailure { _dataStatus.value = "Backup rejeitado: ${it.message}" }
      archiveBusy=false
    }
  }

  fun configureAutomaticBackup(treeUri: Uri) {
    viewModelScope.launch {
      runCatching {
        portableBackup.configureAutomaticDirectory(treeUri)
        val game=_state.value; val gm=gmPrivateState; val active=captureActiveAdventure()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){portableBackup.createAutomaticBackup(game,gm,activeAdventure=active)}
      }.onSuccess { name -> _dataStatus.value = "Backup automático configurado${name?.let { ": $it" } ?: "."}" }
        .onFailure { _dataStatus.value = "Falha ao configurar backup automático: ${it.message}" }
    }
  }

  fun automaticBackupConfigured(): Boolean = portableBackup.automaticDirectory() != null

  private fun worldIdNow():String = currentAdventureInstanceId?.let(adventureRepo::loadInstance)?.worldId?.ifBlank { "malaren-islands" } ?: "malaren-islands"
  private fun archivePublicWorld(s:GameState):List<String> = (s.worldArchive + s.narrativeJournal.map {
    s.scene.title + " • " + it.location + " • " + it.action + ": " + it.prose.take(1600)
  }).takeLast(300)
  private fun directoryPrivateNpcs(entries:Map<String,NpcDirectoryEntry>):Map<String,PrivateNpc> =
    entries.values.associate { n -> n.id to PrivateNpc(n.id,n.name,n.role,n.privateDescription(),LocalLivingWorld.destination(n,_state.value.scene.time) ?: n.lastSeen.ifBlank { n.residence },if(n.archived) "archived" else "active") }

  /** Explicit player-authored entries; no hidden NPCs or secret facts are returned. */
  fun saveDirectoryNpc(entry:NpcDirectoryEntry, portrait:String?=null):Boolean {
    if(archiveBusy || pendingTurn!=null || _motorStatus.value.busy || _motorStatus.value.questionBusy) {
      _dataStatus.value="Finalize o turno do Mestre ou backup antes de editar NPCs."; return false
    }
    return runCatching {
      val n=entry.validate()
      val s=_state.value
      require(s.group.members.none { it.name.equals(n.name,true) }) { "Este nome pertence a um personagem do grupo." }
      require(n.id in s.npcDirectory || (n.id.startsWith("local-npc-") && n.id !in gmPrivateState.npcs)) { "Identificador não disponível." }
      require(s.npcDirectory.size<500 || n.id in s.npcDirectory) { "Limite de 500 NPCs." }
      if(portrait!=null) {
        require(portrait.length<=400000)
        val bytes=Base64.decode(portrait,Base64.DEFAULT)
        require(bytes.size<=300000 && bytes.isNotEmpty())
        val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
        require(opts.outWidth in 1..512 && opts.outHeight in 1..512) { "Retrato inválido ou acima de 512 px." }
      }
      val existing=gmPrivateState.npcs[n.id]
      require(gmPrivateState.npcs.size<500 || existing!=null) { "Limite de NPCs do Mestre atingido." }
      val privateNpc=NpcDirectoryEntry.mergePrivate(n,existing,s.scene.time)
      gmPrivateState=gmPrivateState.copy(npcs=gmPrivateState.npcs+(n.id to privateNpc))
      _state.value=s.copy(npcDirectory=s.npcDirectory+(n.id to n),deletedNpcs=NpcDeletion.restoreMarkers(s,listOf(n)),
        scene=s.scene.copy(presentNpcs=s.scene.presentNpcs.filterNot{n.archived&&it.id==n.id}.map{if(it.id==n.id)it.copy(name=n.name) else it}),
        npcPortraits=if(portrait==null) s.npcPortraits else s.npcPortraits+(n.id to portrait))
      persistAutosave()
      _dataStatus.value="NPC salvo no cadastro."
      true
    }.getOrElse { _dataStatus.value=it.message ?: "NPC inválido."; false }
  }

  fun deleteDirectoryNpcs(ids:Set<String>):Boolean {
    if(archiveBusy || pendingTurn!=null || _motorStatus.value.busy || _motorStatus.value.questionBusy || _state.value.activeTest!=null || _state.value.companionRound!=null){
      _dataStatus.value="Finalize o turno ou teste antes de excluir NPCs.";return false
    }
    return runCatching {
      val next=NpcDeletion.delete(_state.value,gmPrivateState,ids)
      gmPrivateState=next.gm
      _state.value=next.game
      persistAutosave()
      _dataStatus.value="${ids.size} NPC(s) excluído(s)."
      true
    }.getOrElse{_dataStatus.value=it.message?:"Não foi possível excluir os NPCs.";false}
  }

  fun importDirectoryNpc(uri:Uri) {
    val campaign=currentAdventureInstanceId
    val profile=_state.value.rulesProfile
    val world=worldIdNow()
    viewModelScope.launch {
      runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val resolver=getApplication<Application>().contentResolver
        resolver.openInputStream(uri)?.buffered()?.use { source ->
          source.mark(4)
          val isZip=source.read()==80 && source.read()==75
          source.reset()
          if(isZip) NpcBatchImport.readPack(source) else NpcBatchImport.Pack(listOf(NpcBatchImport.readJson(source)))
        } ?: error("Arquivo indisponível.")
      }}.onSuccess { pack ->
        val entries=pack.npcs
        if(campaign!=currentAdventureInstanceId || profile!=_state.value.rulesProfile || world!=worldIdNow()) {
          _dataStatus.value="Campanha mudou durante a importação."; return@onSuccess
        }
        if(archiveBusy || pendingTurn!=null || _motorStatus.value.busy || _motorStatus.value.questionBusy) {
          _dataStatus.value="Finalize o turno antes de importar NPCs."; return@onSuccess
        }
        runCatching {
          val s=_state.value
          val directory=s.npcDirectory.toMutableMap()
          val portraits=s.npcPortraits.toMutableMap()
          val privateNpcs=gmPrivateState.npcs.toMutableMap()
          val remap=mutableMapOf<String,String>()
          for((source,portrait) in entries) {
            val same=directory.values.filter { HumanMasterTurn.fold(it.name)==HumanMasterTurn.fold(source.name) }
            require(same.size<=1) { "NPC ambíguo: "+source.name }
            val old=directory[source.id] ?: same.singleOrNull()
            val id=old?.id ?: "local-npc-"+java.util.UUID.nameUUIDFromBytes((world+"|"+profile.name+"|"+source.id).toByteArray(Charsets.UTF_8))
            require(old!=null || id !in privateNpcs) { "Identificador indisponível." }
            require(s.group.members.none{it.name.equals(source.name,true)}) { "Nome de personagem jogável: "+source.name }
            val n=source.copy(id=id,lastSeen=old?.lastSeen?:source.lastSeen).validate()
            if(portrait!=null) {
              require(portrait.length<=400000)
              val bytes=Base64.decode(portrait,Base64.DEFAULT)
              require(bytes.size in 1..300000)
              val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
              BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
              require(opts.outWidth in 1..512 && opts.outHeight in 1..512) { "Retrato inválido." }
              portraits[id]=portrait
            }
            directory[id]=n
            remap[source.id]=id
            val existing=privateNpcs[id]
            privateNpcs[id]=NpcDirectoryEntry.mergePrivate(n,existing,s.scene.time)
          }
          require(directory.size<=500 && privateNpcs.size<=500) { "Limite de 500 NPCs." }
          val sites=s.civicSites.toMutableMap()
          for(site in pack.sites){
            val id="civic-"+java.util.UUID.nameUUIDFromBytes((world+"|"+profile.name+"|"+site.id).toByteArray(Charsets.UTF_8))
            val prior=sites[id]
            val n=site.copy(id=id,members=site.members.map{remap.getValue(it)}.toSet(),open=CivicWorld.isOpen(site,s.scene.time),lastDay=s.worldDay,
              budgetCents=prior?.budgetCents?:site.budgetCents,reserve=prior?.reserve?:site.reserve,workload=prior?.workload?:0,visits=prior?.visits?:0).validate()
            sites[id]=n
          }
          require(sites.size<=100) { "Limite de 100 organizações." }
          gmPrivateState=gmPrivateState.copy(npcs=privateNpcs)
          _state.value=s.copy(npcDirectory=directory,npcPortraits=portraits,civicSites=sites,deletedNpcs=NpcDeletion.restoreMarkers(s,entries.map{it.first}),
            scene=s.scene.copy(presentNpcs=s.scene.presentNpcs.filterNot{directory[it.id]?.archived==true}.map{npc->directory[npc.id]?.let{npc.copy(name=it.name)}?:npc}))
          persistAutosave()
          _dataStatus.value="${entries.size} NPC(s) e ${pack.sites.size} organização(ões) importados."
        }.onFailure { _dataStatus.value=it.message ?: "Importação rejeitada." }
      }.onFailure { _dataStatus.value=it.message ?: "Falha na importação." }
    }
  }

  fun exportDirectoryNpc(id:String,uri:Uri) {
    val n=_state.value.npcDirectory[id] ?: return
    val o=JSONObject().put("schema","braseiro.npc/v1").put("npc",n.toJson())
    _state.value.npcPortraits[id]?.let { o.put("portrait",it) }
    viewModelScope.launch {
      runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(o.toString(2).toByteArray()) }
          ?: error("Não foi possível abrir o destino.")
      }}.onSuccess { _dataStatus.value="NPC exportado." }.onFailure { _dataStatus.value=it.message ?: "Falha ao exportar NPC." }
    }
  }

  suspend fun suggestDirectoryNpc():Result<NpcDirectoryEntry> =
    motorTransport.generateNpcProfile(_state.value.rulesProfile,_state.value.scene.location).mapCatching {
      NpcDirectoryEntry.fromJson(JSONObject(it)).copy(id="local-npc-"+java.util.UUID.randomUUID())
    }

  fun setNpcPortrait(npcId:String,uri:Uri) {
    val initial=_state.value
    val name=initial.npcDirectory[npcId]?.name?:initial.scene.presentNpcs.firstOrNull{it.id==npcId}?.name?:gmPrivateState.npcs[npcId]?.name
    if(name==null||NpcDeletion.isDeleted(initial,npcId,name)){_dataStatus.value="NPC não disponível para importar foto.";return}
    val campaign=currentAdventureInstanceId
    viewModelScope.launch {
      runCatching {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
          val resolver=getApplication<Application>().contentResolver
          val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
          resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,bounds) }
          require(bounds.outWidth>0 && bounds.outHeight>0)
          val ratio=(maxOf(bounds.outWidth,bounds.outHeight)/512).coerceAtLeast(1)
          val opts=BitmapFactory.Options().apply { inSampleSize=Integer.highestOneBit(ratio) }
          val bitmap=resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,opts) } ?: error("Imagem inválida.")
          val scale=minOf(1f,512f/maxOf(bitmap.width,bitmap.height))
          val scaled=if(scale<1f) Bitmap.createScaledBitmap(bitmap,(bitmap.width*scale).toInt().coerceAtLeast(1),(bitmap.height*scale).toInt().coerceAtLeast(1),true) else bitmap
          val bytes=ByteArrayOutputStream().use { out -> require(scaled.compress(Bitmap.CompressFormat.JPEG,84,out)); out.toByteArray() }
          require(bytes.size<=300000)
          Base64.encodeToString(bytes,Base64.NO_WRAP)
        }
      }.onSuccess { encoded ->
        val current=_state.value
        val currentName=current.npcDirectory[npcId]?.name?:current.scene.presentNpcs.firstOrNull{it.id==npcId}?.name?:gmPrivateState.npcs[npcId]?.name
        if(campaign!=currentAdventureInstanceId || currentName!=name || NpcDeletion.isDeleted(current,npcId,name)){_dataStatus.value="NPC ou campanha mudou; foto não aplicada.";return@onSuccess}
        _state.value=current.copy(npcPortraits=current.npcPortraits+(npcId to encoded))
        persistAutosave()
        _dataStatus.value="Retrato de $name importado e salvo."
      }.onFailure { _dataStatus.value="Retrato do NPC não importado: ${it.message}" }
    }
  }

  fun setKidPortrait(uri: Uri) {
    val portraitActor=_state.value.kid.id
    viewModelScope.launch {
      runCatching {
        val resolver = getApplication<Application>().contentResolver
        val original = resolver.openInputStream(uri).use { input ->
          requireNotNull(input) { "Imagem não pôde ser aberta." }
          requireNotNull(BitmapFactory.decodeStream(input)) { "Formato de imagem inválido." }
        }
        val maxSide = 512
        val scale = minOf(1f, maxSide.toFloat() / maxOf(original.width, original.height).toFloat())
        val normalized = if (scale < 1f) {
          Bitmap.createScaledBitmap(original, (original.width * scale).toInt().coerceAtLeast(1), (original.height * scale).toInt().coerceAtLeast(1), true)
        } else original
        val bytes = ByteArrayOutputStream().use { out ->
          require(normalized.compress(Bitmap.CompressFormat.JPEG, 86, out)) { "Falha ao preparar retrato." }
          out.toByteArray()
        }
        require(bytes.size <= 1_000_000) { "Imagem do retrato ficou grande demais." }
        Base64.encodeToString(bytes, Base64.NO_WRAP)
      }.onSuccess { encoded ->
        if(_state.value.kid.id!=portraitActor) { _dataStatus.value="Ficha alterada; retrato não aplicado."; return@onSuccess }
        _state.value = _state.value.copy(kid = _state.value.kid.copy(portraitImageBase64 = encoded))
        persistAutosave()
        _dataStatus.value = "Retrato do Kid atualizado."
      }.onFailure { _dataStatus.value = "Falha ao trocar retrato: ${it.message}" }
    }
  }

  fun exportKid(uri: Uri) {
    viewModelScope.launch {
      runCatching {
        val text = KidJsonCodec.encode(_state.value.rulesProfile,_state.value.kid)
        getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8).use { out ->
          requireNotNull(out) { "Destino da ficha indisponível." }
          out.write(text); out.flush()
        }
      }.onSuccess { _dataStatus.value = "Ficha do Kid exportada em JSON." }
        .onFailure { _dataStatus.value = "Falha ao exportar ficha: ${it.message}" }
    }
  }

  fun importKid(uri: Uri) {
    if(_motorStatus.value.busy || _motorStatus.value.questionBusy || _state.value.activeTest!=null) return
    viewModelScope.launch {
      runCatching {
        val text = getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8).use { input ->
          requireNotNull(input) { "Ficha não pôde ser aberta." }
          input.readText()
        }
        KidJsonCodec.decodeForProfile(text,_state.value.rulesProfile).also { kid -> require(_state.value.group.members.none { !it.name.equals(_state.value.kid.name,true) && it.name.equals(kid.name,true) }){"Já existe outro personagem com esse nome."} }
      }.onSuccess { kid ->
        val members = _state.value.group.members.toMutableList()
        if (members.isNotEmpty()) {
          val index = members.indexOfFirst { it.name.equals(_state.value.kid.name, ignoreCase = true) }.takeIf { it >= 0 } ?: 0
          members[index] = members[index].copy(
          name = kid.name, archetype = kid.archetype, portraitAssetKey = kid.portraitAssetKey,
          conditions = kid.conditions, broken = kid.broken
        )
        }
        _state.value = _state.value.copy(kid = kid, group = _state.value.group.copy(members = members), activeTest = null, testResolution = null, lastError = null)
        persistAutosave()
        _dataStatus.value = "Ficha ${kid.name} importada e validada para ${_state.value.rulesProfile.wireName}."
      }.onFailure { _dataStatus.value = "Ficha rejeitada: ${it.message}" }
    }
  }

  fun importManuals(uris: List<Uri>) {
    if(archiveBusy) return
    if (uris.isEmpty()) return
    viewModelScope.launch {
      _manualLibraryStatus.value = _manualLibraryStatus.value.copy(busy = true, progress = "Preparando indexação…", lastError = null)
      var failure: Throwable? = null
      for (uri in uris) {
        runCatching {
          manualLibrary.importAndIndex(uri) { message ->
            _manualLibraryStatus.value = _manualLibraryStatus.value.copy(busy = true, progress = message)
          }
        }.onFailure { failure = it; return@onFailure }
        if (failure != null) break
      }
      _manualLibraryStatus.value = ManualLibraryStatus(
        manuals = manualLibrary.listManuals(), busy = false,
        progress = if (failure == null) "Indexação concluída. PDFs permanecem locais no aparelho." else "Indexação interrompida.",
        results = _manualLibraryStatus.value.results,
        lastError = failure?.message
      )
    }
  }

  fun searchManuals(query: String) {
    viewModelScope.launch {
      val hits = runCatching { manualLibrary.search(query, 12) }.getOrElse { emptyList() }
      _manualLibraryStatus.value = _manualLibraryStatus.value.copy(results = hits, progress = if (query.isBlank()) "Digite uma busca." else "${hits.size} resultado(s) locais.")
    }
  }

  fun removeManual(id: String) {
    if(archiveBusy) return
    manualLibrary.removeManual(id)
    _manualLibraryStatus.value = _manualLibraryStatus.value.copy(manuals = manualLibrary.listManuals(), results = _manualLibraryStatus.value.results.filterNot { it.manualId == id })
  }

  fun consumeSharedSceneImage(token: String): Boolean {
    return runCatching {
      val uri = SceneImageExchange.acceptImportedToken(getApplication(), token, _state.value)
      dispatch(GameEvent.SetSceneImportedImage(uri))
      _dataStatus.value = "Imagem vinculada à cena atual."
      true
    }.getOrElse {
      _dataStatus.value = "Imagem não vinculada: ${it.message}"
      false
    }
  }

  fun restoreJournalScene(index:Int) {
    if(_motorStatus.value.busy || _motorStatus.value.questionBusy || !_adventureStarted.value) return
    runCatching {
      val currentBundle=captureActiveAdventure()
      val restored=JournalCheckpoints.restore(_state.value,gmPrivateState,currentAdventureInstanceId,index)
      require(currentBundle?.timeline==null || restored.activeAdventure?.timeline!=null){"O registro anterior não contém a linha temporal necessária."}
      restoreActiveAdventure(restored.activeAdventure)
      _state.value=PartyPosition.migrate(restored.game)
      gmPrivateState=restored.gmPrivate
      prefs.edit().remove(KEY_KID_ROSTER).apply()
      _motorRoute.value=if(_state.value.activeTest!=null) MotorRouteHint.TROUBLE else MotorRouteHint.SCENE
      persistAutosave()
      _dataStatus.value="Cena restaurada. Ações e consequências posteriores foram descartadas."
    }.onFailure { _dataStatus.value="Retorno não realizado: ${it.message}" }
  }

  fun saveNow() {
    if(_motorStatus.value.busy || _motorStatus.value.questionBusy) return
    val active=runCatching { captureActiveAdventure()?.encode().orEmpty() }.getOrElse { _dataStatus.value=it.message.orEmpty(); return }
    prefs.edit()
      .putString(KEY_MANUAL_INSTANCE,active)
      .putString(KEY_MANUAL_SAVE, GameSnapshotCodec.encode(_state.value))
      .putString(KEY_GM_MANUAL_SAVE, GmPrivateSnapshotCodec.encode(gmPrivateState))
      .putBoolean(KEY_MANUAL_SAVE_ADVENTURE, _adventureStarted.value)
      .apply()
    _hasManualSave.value = true
  }

  fun loadManualSave(): Boolean {
    if(_motorStatus.value.busy || _motorStatus.value.questionBusy) return false
    val text = prefs.getString(KEY_MANUAL_SAVE, null) ?: prefs.getString(KEY_MANUAL_SAVE_V1, null) ?: return false
    val restored = GameSnapshotCodec.decode(text) ?: return false
    val restoredPrivate = prefs.getString(KEY_GM_MANUAL_SAVE, null)?.let(GmPrivateSnapshotCodec::decode) ?: GmPrivateState()
    val restoredAdventure=runCatching { prefs.getString(KEY_MANUAL_INSTANCE,null)?.takeIf { it.isNotBlank() }?.let { com.braseiro.talesvtt.data.ActiveAdventureBackup.decode(it,restored) } }.getOrElse { _dataStatus.value=it.message.orEmpty(); return false }
    runCatching { restoreActiveAdventure(restoredAdventure) }.getOrElse { _dataStatus.value=it.message.orEmpty(); return false }
    if(restored.characterSheets.isNotEmpty()) prefs.edit().remove(KEY_KID_ROSTER).apply()
    val restoredAdventureStarted = prefs.getBoolean(KEY_MANUAL_SAVE_ADVENTURE, true)
    _state.value = PartyPosition.migrate(if(restoredAdventureStarted) SessionJournal.recover(restored) else restored)
    gmPrivateState = restoredPrivate
    _adventureStarted.value = restoredAdventureStarted
    prefs.edit().putBoolean(KEY_ADVENTURE_STARTED, restoredAdventureStarted).apply()
    persistAutosave()
    return true
  }

  private fun persistAutosave() {
    val snapshot = _state.value
    val updatedMembers = snapshot.group.members.map { member ->
      if (member.name.equals(snapshot.kid.name, ignoreCase = true)) member.copy(
        archetype = snapshot.kid.archetype, portraitAssetKey = snapshot.kid.portraitAssetKey,
        conditions = snapshot.kid.conditions, broken = snapshot.kid.broken
      ) else member
    }
    val legacy=runCatching { JSONObject(prefs.getString(KEY_KID_ROSTER,"{}") ?: "{}") }.getOrDefault(JSONObject())
    val sheets=updatedMembers.mapNotNull { member ->
      val stored=if(member.name.equals(snapshot.kid.name,true)) KidJsonCodec.encode(snapshot.rulesProfile,snapshot.kid)
      else snapshot.characterSheets[member.name] ?: legacy.optString(snapshot.rulesProfile.name+"|"+member.name).takeIf { it.isNotBlank() }
      stored?.let { member.name to it }
    }.toMap()
    _state.value=GroupRoster.synchronize(snapshot.copy(group=snapshot.group.copy(members=updatedMembers),characterSheets=sheets,npcDirectory=NpcDirectoryEntry.observe(snapshot)))
    rememberCurrentKid()
    if(pendingTurn!=null && pendingTurn!!.matches(_state.value,gmPrivateState,currentAdventureInstanceId).not()) {
      pendingTurn=null; rejectedTurn=null
      _motorStatus.value=_motorStatus.value.copy(retryAvailable=false)
    }
    if(_adventureStarted.value && _state.value.narrativeJournal.isNotEmpty() && pendingTurn==null) {
      val current=_state.value
      if(current.narrativeJournal.lastIndex !in JournalCheckpoints.available(current,gmPrivateState,currentAdventureInstanceId)) {
        runCatching { JournalCheckpoints.capture(current,gmPrivateState,captureActiveAdventure(),currentAdventureInstanceId) }.onSuccess { gmPrivateState=gmPrivateState.copy(journalCheckpoints=it) }.onFailure { _dataStatus.value="Diário salvo; ponto de retorno indisponível: ${it.message}" }
      }
    }
    _state.value=_state.value.copy(journalRestorePoints=JournalCheckpoints.available(_state.value,gmPrivateState,currentAdventureInstanceId))
    prefs.edit()
      .apply { if(pendingTurn!=null && pendingTurn!!.matches(_state.value,gmPrivateState,currentAdventureInstanceId)) putString(KEY_PENDING_TURN,pendingTurn!!.encode()) else remove(KEY_PENDING_TURN) }
      .putString(KEY_DRAFT,_state.value.actionDraft)
      .putString(KEY_AUTOSAVE, GameSnapshotCodec.encode(_state.value))
      .putString(KEY_GM_AUTOSAVE, GmPrivateSnapshotCodec.encode(gmPrivateState))
      .apply { if(currentAdventureInstanceId!=null) putString(KEY_ACTIVE_INSTANCE_ID,currentAdventureInstanceId) else remove(KEY_ACTIVE_INSTANCE_ID) }
      .putBoolean(KEY_ADVENTURE_STARTED,_adventureStarted.value)
      .apply()
    if (portableBackup.shouldAutoBackup() && !autoBackupRunning && !archiveBusy) {
      val game = _state.value
      val gm = gmPrivateState
      val active=runCatching { captureActiveAdventure() }.getOrElse { _dataStatus.value=it.message.orEmpty(); return }
      autoBackupRunning=true
      viewModelScope.launch {
        runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){portableBackup.createAutomaticBackup(game,gm,activeAdventure=active)} }
          .onSuccess { name -> if (name != null) _dataStatus.value = "Autosave local + backup portátil: $name" }
          .onFailure { _dataStatus.value = "Autosave local OK; backup portátil falhou: ${it.message}" }
        autoBackupRunning=false
      }
    }
  }

  companion object {
    private const val KEY_PENDING_TURN = "pending_motor_turn_v1"
    private const val KEY_DRAFT = "action_draft_v1"
    private const val KEY_AUTOSAVE = "autosave_v2"
    private const val KEY_MANUAL_INSTANCE = "manual_active_adventure_v3"
    private const val KEY_MANUAL_SAVE = "manual_save_v2"
    private const val KEY_GM_AUTOSAVE = "gm_autosave_v1"
    private const val KEY_GM_MANUAL_SAVE = "gm_manual_save_v1"
    private const val KEY_AUTOSAVE_V1 = "autosave_v1"
    private const val KEY_MANUAL_SAVE_V1 = "manual_save_v1"
    private const val KEY_MANUAL_SAVE_ADVENTURE = "manual_save_adventure_v1"
    private const val KEY_ADVENTURE_STARTED = "adventure_started_v1"
    private const val KEY_ADVENTURE_HISTORY = "adventure_history_v1"
    private const val KEY_ACTIVE_INSTANCE_ID = "active_instance_id_v1"
    private const val KEY_KID_ROSTER = "kid_roster_v1"
  }
}