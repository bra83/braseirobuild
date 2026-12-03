package com.braseiro.talesvtt.game

/** The GM may resolve a presented thread only with newly revealed evidence
 * in a completed player investigation. The host commits the result, not the prompt. */
object AgencyResolution {
  const val SUBJECT="agency_resolution"
  data class Projection(val game:GameState,val gm:GmPrivateState,val errors:List<String> = emptyList())
  fun project(before:GameState,old:GmPrivateState,after:GameState,gm:GmPrivateState,
    intent:MotorIntent,packet:MotorPacket):Projection {
    val requests=packet.actions.filterIsInstance<MotorAction.SecretWorldFactUpsert>()
      .map{it.fact}.filter{it.subject.trim()==SUBJECT}
    if(requests.isEmpty())return Projection(after,gm)
    fun reject(reason:String)=Projection(before,old,listOf("Mistério secundário: "+reason))
    if(requests.size!=1)return reject("resolva no máximo um fio por ação.")
    val f=requests.single()
    val lead=old.civic.agency.leads[f.id.trim()]?:return reject("identificador de fio desconhecido.")
    if(!lead.offered||lead.resolutionClue.isNotBlank())return reject("fio não apresentado ou já resolvido.")
    if(intent.type !in setOf("free_action","curated_approved","test_result","extended_test_result") ||
      after.worldElapsedMinutes<=before.worldElapsedMinutes || after.activeTest!=null ||
      packet.actions.any{it is MotorAction.TestRequest} || packet.actions.none{it is MotorAction.Narration})
      return reject("aguarde uma investigação concluída do jogador.")
    if(intent.type in setOf("test_result","extended_test_result") && (before.testResolution?.successes?:0)<(before.activeTest?.requiredSuccesses?:1))
      return reject("teste sem sucesso confirmado.")
    val action=if(intent.type in setOf("test_result","extended_test_result"))before.lastPlayerAction.orEmpty() else intent.text.orEmpty()
    val folded=HumanMasterTurn.fold(action)
    if(HumanMasterTurn.readOnly(action)||!Regex("\\b(investig\\w*|examin\\w*|procur\\w*|pesquis\\w*|verific\\w*|confer\\w*|pergunt\\w*|convers\\w*|compar\\w*|analis\\w*|rastrei\\w*|descobr\\w*)\\b").containsMatchIn(folded))
      return reject("a ação precisa investigar ou consultar a evidência.")
    val npcPresent=after.scene.presentNpcs.any{it.id==lead.npcId||it.id in lead.witnessIds}
    if(!after.scene.location.equals(lead.location,true)&&!npcPresent)return reject("nenhuma ligação local ou testemunha presente.")
    val clueId=f.value.trim()
    val clue=gm.clues[clueId]?:return reject("pista inexistente.")
    val loc=gm.locations[clue.location]?.name?:clue.location
    if(!loc.equals(after.scene.location,true)||clue.title.isBlank()||clue.text.isBlank()||
      packet.actions.filterIsInstance<MotorAction.RevealClue>().none{it.clueId==clueId}||
      clue.title in before.revealed.clues||clue.title !in after.revealed.clues)
      return reject("é necessária uma pista nova, revelada e situada na cena.")
    // Do not let the same piece of evidence conclude unrelated threads.
    if(old.civic.agency.leads.values.any{it.resolutionClue==clueId})return reject("pista já utilizada em outro encerramento.")
    val leadAfter=gm.civic.agency.leads[lead.id]?:lead
    val closed=leadAfter.copy(stage=2,resolutionClue=clueId,reportedStage=2)
    val eventId=lead.id+":resolved"
    val summary="O acontecimento foi esclarecido: "+clue.title+"."
    val e=WorldOccurrence(eventId,"agency_resolved",after.worldElapsedMinutes,after.scene.location,clue.text,summary,true)
    val state=gm.civic.agency.copy(leads=gm.civic.agency.leads+(lead.id to closed))
    val news=(after.worldNews+("Dia "+after.worldDay+" "+after.scene.time+" • "+summary)).distinct().takeLast(100)
    // Marker is a command receipt, not an additional free-form private fact.
    val next=gm.copy(worldFacts=gm.worldFacts-f.id,civic=gm.civic.copy(agency=state,occurrences=gm.civic.occurrences+(eventId to e)))
    return Projection(after.copy(worldNews=news),next)
  }
}
