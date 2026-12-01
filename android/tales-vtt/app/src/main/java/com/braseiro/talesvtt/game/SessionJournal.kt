package com.braseiro.talesvtt.game

/** Record accepted public prose; never reconstruct missing history by invention. */
object SessionJournal {
  const val RECOVERED = "Cena recuperada do salvamento"
  const val LOCAL_OPENING = "Abertura local"
  const val OPENING = "Abertura da aventura"

  private fun seed(state:GameState,label:String):GameState {
    if(state.narrativeJournal.isNotEmpty()) return state
    val text=state.scene.narrative.filter { it.isNotBlank() }.joinToString("\n\n")
    if(text.isBlank()) return state
    return state.copy(narrativeJournal=listOf(NarrativeBeat("Mestre",label,state.scene.location,text)))
  }
  fun recover(state:GameState)=seed(state,RECOVERED)
  fun begin(state:GameState)=seed(state,LOCAL_OPENING)
  fun canRetryOpening(state:GameState):Boolean =
    state.activeTest==null && state.lastPlayerAction==null && state.narrativeJournal.singleOrNull()?.action==LOCAL_OPENING
  fun entries(state:GameState)=recover(state).narrativeJournal

  fun commit(before:GameState,after:GameState,packet:MotorPacket,intent:MotorIntent?=null):GameState {
    val accepted=packet.actions.filterIsInstance<MotorAction.Narration>().lastOrNull { it.text.trim().isNotBlank() && after.scene.narrative==listOf(it.text.trim()) } ?: return after
    val opening=intent?.type=="adventure_start"
    val label=when(intent?.type) {
      "adventure_start" -> OPENING
      "world_beat" -> "Iniciativa do mundo"
      "test_result","extended_test_result" -> "Resolução do teste: ${before.activeTest?.reason.orEmpty()}"
      else -> intent?.text?.takeIf { it.isNotBlank() } ?: "Narração do Mestre"
    }
    val history=if(opening && canRetryOpening(before)) emptyList() else recover(before).narrativeJournal
    val beat=NarrativeBeat(if(opening) "Mestre" else before.kid.name,label,after.scene.location,accepted.text.trim())
    return after.copy(narrativeJournal=history+beat)
  }
}
