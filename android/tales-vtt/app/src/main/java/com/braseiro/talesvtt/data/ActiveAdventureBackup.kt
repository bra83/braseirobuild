package com.braseiro.talesvtt.data

import com.braseiro.talesvtt.life.*
import com.braseiro.talesvtt.game.*
import org.json.JSONObject

/** An exact active playthrough, not a pointer to whichever adventure is currently open. */
data class ActiveAdventureBackup(val pkg:AdventurePackage,val instance:AdventureInstance,val timeline:WorldTimelineState?=null) {
  fun encode():String=JSONObject().put("package",pkg.rawJson).put("instance",instance.toJson()).put("timeline",timeline?.toJson()).toString()
  fun validate(game:GameState):ActiveAdventureBackup {
    require(pkg.id==instance.packageId && pkg.worldId==instance.worldId){"Aventura e instância divergentes."}
    require((game.rulesProfile==RulesProfile.FLOOD_TEENS && pkg.isFloodTeens()) || (game.rulesProfile==RulesProfile.TALES_KIDS && pkg.isTalesKids())){"Perfil da aventura incompatível."}
    require(instance.instanceId.matches(Regex("[A-Za-z0-9_-]{3,100}")) && instance.timelineId.matches(Regex("[A-Za-z0-9_-]{3,100}"))){"Identidade da instância inválida."}
    require(pkg.locations.any { it.id==instance.currentLocationId }){"Local da instância inválido."}
    require(instance.completedObjectiveIds.all { id -> pkg.objectives.any { it.id==id } } && instance.triggeredEncounterIds.all { id -> pkg.encounters.any { it.id==id } }){"Progresso da aventura inválido."}
    require(timeline==null || (timeline.worldId==instance.worldId && timeline.timelineId==instance.timelineId)){"Linha temporal divergente."}
    return this
  }
  companion object {
    fun decode(raw:String,game:GameState):ActiveAdventureBackup {
      val j=JSONObject(raw)
      val result=AdventurePackageValidator.parseAndValidate(j.getString("package"))
      val pkg=(result as? AdventurePackageValidator.ValidationResult.Valid)?.adventurePackage ?: error("Pacote de aventura inválido.")
      val instance=AdventureInstance.fromJson(j.getJSONObject("instance"))
      val timeline=j.optJSONObject("timeline")?.let { requireNotNull(WorldTimelineState.fromJson(it)) }
      return ActiveAdventureBackup(pkg,instance,timeline).validate(game)
    }
  }
}
