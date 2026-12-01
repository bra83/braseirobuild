package com.braseiro.talesvtt.game

class MotorTurnRejected(val code:String,val guidance:String):IllegalArgumentException("Turno não validado: $guidance")

object MotorTurnRecovery {
  fun requireValid(ok:Boolean,code:String,guidance:String) {
    if(!ok) throw MotorTurnRejected(code,guidance)
  }
  fun correction(rejected:List<String>):String = rejected.map { r ->
    when {
      r.contains("world_patch") && r.contains("local") -> "local_destino: use nome exato de local revelado ou cadastre e revele o destino fisicamente alcançado antes de world_patch"
      r.contains("world_patch") -> "estado_mundo: use somente assets canônicos e campos necessários"
      r.contains("test_request") -> "teste: perícia canônica, 1–3 sucessos e finalidade compatível"
      r.contains("test_clear") -> "teste: preserve o teste pendente até a resolução"
      r.contains("secret_location_add") -> "local: reutilize ID existente; não duplique cadastro"
      r.contains("reveal_location") -> "local: revele somente ID existente"
      r.contains("secret_clue_add") || r.contains("reveal_clue") -> "pista: use ID válido sem duplicar cadastro"
      r.contains("Elenco físico") -> "presença: IDs de NPCs fisicamente presentes, nunca Kids/Teens"
      r.contains("Proposta inválida") -> "curadoria: proponha somente para personagem CURATED"
      r.contains("recovery") -> "recuperação: respeite perfil e condições locais"
      r.contains("item") -> "item: respeite inventário, tipo e bônus reais"
      r.contains("help") -> "ajuda: outro membro do grupo, antes da rolagem"
      r.contains("extended") -> "problema estendido: respeite fase e resultados locais"
      else -> "diretiva incompatível: omita comandos opcionais sem fundamento e siga o contrato local"
    }
  }.distinct().joinToString("; ").take(700)

  // Normalize names and order explicit location dependencies before use. Never invent a destination.
  fun normalizeLocations(s:GameState,gm:GmPrivateState,intent:MotorIntent,packet:MotorPacket):MotorPacket {
    val actions=packet.actions
    val locations=gm.locations+actions.filterIsInstance<MotorAction.SecretLocationAdd>().associate { it.location.id to it.location }
    val allowed=s.revealed.locations+s.scene.location+actions.filterIsInstance<MotorAction.RevealLocation>().mapNotNull { locations[it.locationId]?.name }
    val normalized=actions.map { a ->
      if(a is MotorAction.WorldPatch && a.location!=null) {
        val value=a.location
        a.copy(location=allowed.firstOrNull { HumanMasterTurn.fold(it)==HumanMasterTurn.fold(value) } ?: locations[value]?.name ?: value)
      } else a
    }.toMutableList()
    if(HumanMasterTurn.movement(intent)) {
      val target=normalized.filterIsInstance<MotorAction.WorldPatch>().lastOrNull { it.location!=null }?.location
      val loc=locations.values.firstOrNull { it.name.equals(target,true) }
      if(loc!=null) {
        val dependency=normalized.filter { (it is MotorAction.SecretLocationAdd && it.location.id==loc.id) || (it is MotorAction.RevealLocation && it.locationId==loc.id) }
        if(dependency.isNotEmpty()) {
          normalized.removeAll(dependency.toSet())
          normalized.addAll(normalized.indexOfFirst { it is MotorAction.WorldPatch && it.location!=null }.coerceAtLeast(0),dependency.sortedBy { if(it is MotorAction.SecretLocationAdd) 0 else 1 })
        }
      }
    }
    return packet.copy(actions=normalized)
  }
}

object MotorTextSettings {
  const val FAST_MODEL="gemini-3.8-flash"
  fun low(model:String)=model.startsWith("gemini-3")
  fun endpoint(model:String)="https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse"
  fun generation(model:String,maxTokens:Int)=org.json.JSONObject()
    .put("temperature",0.65).put("maxOutputTokens",maxTokens).put("responseMimeType","text/plain")
    .apply { if(low(model)) put("thinkingConfig",org.json.JSONObject().put("thinkingLevel","LOW").put("includeThoughts",false)) }
}
