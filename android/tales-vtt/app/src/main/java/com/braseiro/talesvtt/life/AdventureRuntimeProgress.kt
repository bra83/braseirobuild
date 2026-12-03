package com.braseiro.talesvtt.life

import com.braseiro.talesvtt.game.MotorAction
import com.braseiro.talesvtt.game.MotorPacket

/** Only real package-defined IDs may change an active adventure instance. */
object AdventureRuntimeProgress {
  fun validate(instance:AdventureInstance?,pkg:AdventurePackage?,packet:MotorPacket):List<String> {
    val progress=packet.actions.filter { it is MotorAction.ObjectiveComplete || it is MotorAction.EncounterTriggered }
    if(progress.isEmpty()) return emptyList()
    if(instance==null || pkg==null || pkg.id!=instance.packageId || pkg.worldId!=instance.worldId || instance.concluded) return listOf("progresso: nenhuma aventura importada ativa; omita objetivos/encontros não cadastrados")
    return progress.mapNotNull { action -> when(action) {
      is MotorAction.ObjectiveComplete -> if(pkg.objectives.none { it.id==action.objectiveId }) "progresso: objetivo não cadastrado" else null
      is MotorAction.EncounterTriggered -> {
        val encounter=pkg.encounters.firstOrNull { it.id==action.encounterId }
        if(encounter==null || encounter.locationId!=instance.currentLocationId || (!encounter.triggerFlag.isNullOrBlank() && instance.flags[encounter.triggerFlag]!=true)) "progresso: encontro inexistente, fora do local ou condição não cumprida" else null
      }
      else -> null
    } }
  }
  fun apply(instance: AdventureInstance, pkg: AdventurePackage, packet: MotorPacket): AdventureInstance {
    if (pkg.id != instance.packageId || pkg.worldId != instance.worldId || instance.concluded) return instance
    val knownObjectives = pkg.objectives.map { it.id }.toSet()
    val knownEncounters = pkg.encounters.associateBy { it.id }
    var objectives = instance.completedObjectiveIds
    var encounters = instance.triggeredEncounterIds
    for (action in packet.actions) {
      when (action) {
        is MotorAction.ObjectiveComplete -> if (action.objectiveId in knownObjectives) {
          objectives = objectives + action.objectiveId
        }
        is MotorAction.EncounterTriggered -> {
          val encounter = knownEncounters[action.encounterId] ?: continue
          val flagReady = encounter.triggerFlag.isNullOrBlank() || instance.flags[encounter.triggerFlag] == true
          val atLocation = encounter.locationId == instance.currentLocationId
          if (flagReady && atLocation) encounters = encounters + action.encounterId
        }
        else -> Unit
      }
    }
    return instance.copy(completedObjectiveIds = objectives, triggeredEncounterIds = encounters)
  }
}