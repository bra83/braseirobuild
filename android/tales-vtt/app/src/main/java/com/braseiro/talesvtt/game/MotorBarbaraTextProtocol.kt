package com.braseiro.talesvtt.game

/** Text-first GM protocol. Directives are never rendered, and all actions remain subject to the firewall. */
object MotorBarbaraTextProtocol {
  const val MARKER = "---DIRETIVAS---"
  fun preview(raw: String): String {
    val start = raw.trimStart()
    if (start.startsWith("{") || start.startsWith("```") || start.startsWith("@")) return ""
    val marker = start.indexOf(MARKER)
    if (marker >= 0) return start.substring(0, marker).trimEnd()
    // Do not display a split separator while it arrives across SSE chunks.
    val partial = (1 until MARKER.length).lastOrNull { start.endsWith(MARKER.take(it)) } ?: 0
    return start.dropLast(partial).trimEnd()
  }

  fun parse(raw: String, profile: MotorProfile): MotorParseResult {
    val parts = raw.split(MARKER, limit = 2)
    MotorTurnRecovery.requireValid(parts.size == 2 && parts[1].trimEnd().endsWith("@end"),"envelope","Finalize com ---DIRETIVAS--- e @end em linhas próprias.")
    val narrative = parts[0].trim()
    require(narrative.isEmpty() || preview(narrative) == narrative) { "Formato de narração inválido." }
    val choices = mutableListOf<SceneChoice>()
    val actions = mutableListOf<MotorAction>()
    val rejected = mutableListOf<String>()
    val lines = parts[1].trim().lines().filter { it.isNotBlank() }
    require(lines.last() == "@end" && lines.dropLast(1).none { it == "@end" }) { "O Mestre respondeu de forma incompleta." }
    for ((index, line) in lines.dropLast(1).withIndex()) {
      val fields = line.split('|').map { it.trim() }
      val type = fields.first()
      val args = fields.drop(1)
      if (type == "@choice") {
        if (args.size == 2 && args.all { it.isNotBlank() } && choices.size < 3) choices += SceneChoice(args[0], args[1])
        // Escolhas opcionais malformadas ou excedentes não invalidam a mecânica.
        continue
      }
      val action = runCatching { directive(type, args) }.getOrNull()
      if (action == null) rejected += "diretiva ${index + 1}: formato inválido (${type.take(40).filter { it.isLetterOrDigit() || it == '@' || it == '_' }})"
      else actions += action
    }
    if (narrative.isNotBlank()) actions.add(0, MotorAction.Narration(narrative, choices))
    MotorTurnRecovery.requireValid(actions.isNotEmpty() && rejected.isEmpty(),"directive_format",if(rejected.isEmpty()) "Envie uma resposta válida." else rejected.joinToString("; ").take(180))
    return MotorParseResult(MotorPacket(profile, actions), rejected)
  }

  private fun directive(type: String, f: List<String>): MotorAction? {
    fun s(i: Int): String = f.getOrElse(i) { "" }
    fun required(i: Int): String = s(i).also { require(it.isNotBlank()) }
    fun n(i: Int): Int = required(i).toInt()
    fun optional(i: Int): String? = s(i).takeIf { it.isNotBlank() && it != "-" }
    fun condition(value: String): Condition = Condition.valueOf(value.uppercase())
    return when (type) {
      "@scene_visual" -> MotorAction.WorldPatch(visualAssetKey = required(0).removeSuffix(".png"))
      "@world_patch" -> MotorAction.WorldPatch(location=optional(0), weather=optional(1), time=optional(2), daylight=optional(3))
      "@test_request" -> MotorAction.TestRequest(required(0), n(1).also { require(it in 1..3) }, required(2), optional(3)?.let { TestPurpose.valueOf(it.uppercase()) } ?: TestPurpose.STANDARD, optional(4))
      "@test_clear" -> MotorAction.TestClear
      "@help_approve" -> MotorAction.ApproveHelp(required(0))
      "@iconic_item_approve" -> MotorAction.ApproveIconicItem
      "@mystery_item_approve" -> MotorAction.ApproveMysteryItem(required(0), n(1).also { require(it in 1..3) })
      "@item_add" -> MotorAction.GiveItem(KidItemState(required(0), s(1), n(2), KidItemKind.valueOf(required(3).uppercase())))
      "@item_remove" -> MotorAction.RemoveItem(required(0))
      "@condition" -> if (required(0) == "broken") MotorAction.BreakKid else MotorAction.ApplyCondition(condition(required(0)))
      "@recovery" -> MotorAction.Recovery(required(0).toBooleanStrict(), RecoveryKind.valueOf(required(1).uppercase()), optional(2)?.let { condition(it) })
      "@secret_clue_add" -> MotorAction.SecretClueAdd(PrivateClue(required(0), required(1), s(2), s(3)))
      "@secret_connection_add" -> MotorAction.SecretConnectionAdd(PrivateConnection(required(0), required(1), required(2)))
      "@secret_location_add" -> MotorAction.SecretLocationAdd(PrivateLocation(required(0), required(1)))
      "@secret_npc_upsert" -> MotorAction.SecretNpcUpsert(PrivateNpc(required(0), required(1), s(2), s(3), s(4), optional(5) ?: "active"))
      "@secret_world_fact_upsert" -> MotorAction.SecretWorldFactUpsert(PrivateWorldFact(required(0), required(1), required(2), optional(3) ?: "campaign"))
      "@secret_countdown_upsert" -> MotorAction.SecretCountdownUpsert(PrivateCountdown(required(0), required(1), n(2), n(3), s(4)))
      "@reveal_clue" -> MotorAction.RevealClue(required(0))
      "@reveal_connection" -> MotorAction.RevealConnection(required(0))
      "@reveal_location" -> MotorAction.RevealLocation(required(0))
      "@extended_start" -> {
        val scenes = f.drop(2)
        require(scenes.isNotEmpty() && scenes.size % 2 == 0 && scenes.all { it.isNotBlank() })
        MotorAction.StartExtendedTrouble(required(0), ThreatLevel.valueOf(required(1).uppercase()), scenes.chunked(2).map { it[0] to it[1] })
      }
      "@extended_end" -> MotorAction.EndExtendedTrouble
      "@extended_scene_result" -> MotorAction.ExtendedSceneResult(required(0), n(1).also { require(it >= 0) })
      "@session_end" -> MotorAction.SessionEnd
      "@mystery_end" -> MotorAction.MysteryEnd
      "@objective_complete" -> MotorAction.ObjectiveComplete(required(0))
      "@encounter_trigger" -> MotorAction.EncounterTriggered(required(0))
      "@present_npcs" -> MotorAction.PresentNpcs(f.filter { it.isNotBlank() && it != "-" })
      "@companion_proposal" -> MotorAction.CompanionSuggestion(required(0),required(1))
      "@message" -> MotorAction.Message(required(0))
      else -> null
    }
  }
}
