package com.braseiro.talesvtt.game

import org.json.JSONObject
import java.util.UUID

/** Player-visible facts only; never project the private NPC record into the directory. */
data class NpcDirectoryEntry(
  val id: String = "local-npc-" + UUID.randomUUID().toString(),
  val name: String = "",
  val role: String = "",
  val description: String = "",
  val residence: String = "",
  val routine: String = "",
  val relationships: String = "",
  val specialAttributes: String = "",
  val lastSeen: String = "",
  val notes: String = "",
  val archived: Boolean = false,
  val schedule:String=""
) {
  fun toJson(): JSONObject = JSONObject().put("id",id).put("name",name).put("role",role)
    .put("description",description).put("residence",residence).put("routine",routine)
    .put("relationships",relationships).put("specialAttributes",specialAttributes)
    .put("lastSeen",lastSeen).put("notes",notes).put("archived",archived).put("schedule",schedule)
  fun validate(): NpcDirectoryEntry {
    require(id.isNotBlank() && id.length<=120 && name.trim().isNotEmpty() && name.length<=180) { "Informe um nome válido." }
    require(role.length<=240 && residence.length<=240 && lastSeen.length<=240) { "Papel ou local muito longo." }
    require(listOf(description,routine,relationships,specialAttributes,notes).all { it.length<=2000 }) { "Limite de 2000 caracteres por campo." }
    require(schedule.length<=8000) { "Agenda muito longa." }
    LocalLivingWorld.slots(schedule)
    return copy(name=name.trim(),role=role.trim())
  }
  fun privateDescription(): String = listOf(description, "Residência: "+residence, "Rotina: "+routine,
    "Relações: "+relationships,"Atributos especiais: "+specialAttributes,"Notas públicas: "+notes)
    .filter { it.isNotBlank() }.joinToString("\n").take(4000)
  companion object {
    fun fromJson(o:JSONObject):NpcDirectoryEntry = NpcDirectoryEntry(
      id=o.optString("id").ifBlank { "local-npc-"+UUID.randomUUID().toString() },
      name=o.optString("name"),role=o.optString("role"),description=o.optString("description"),
      residence=o.optString("residence"),routine=o.optString("routine"),relationships=o.optString("relationships"),
      specialAttributes=o.optString("specialAttributes"),lastSeen=o.optString("lastSeen"),
      notes=o.optString("notes"),archived=o.optBoolean("archived",false),schedule=o.optString("schedule")).validate()
    fun observe(state:GameState): Map<String,NpcDirectoryEntry> {
      val known=state.npcDirectory.toMutableMap()
      state.scene.presentNpcs.forEach { npc ->
        if(npc.id.isNotBlank() && npc.name.isNotBlank()) {
          val old=known[npc.id] ?: NpcDirectoryEntry(id=npc.id,name=npc.name)
          known[npc.id]=old.copy(lastSeen=state.scene.location,archived=false)
        }
      }
      return known
    }
  }
}
