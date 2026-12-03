package com.braseiro.talesvtt.game

import org.json.JSONObject
import org.json.JSONArray
import java.security.MessageDigest

/** Durable replay ticket, bound to the confirmed public/private state and adventure. */
data class PendingMotorTurn(val intent:MotorIntent,val fingerprint:String) {
  fun encode():String=JSONObject().put("fingerprint",fingerprint).put("type",intent.type)
    .put("text",intent.text).put("successes",intent.successes).put("required",intent.requiredSuccesses)
    .put("kid",intent.extendedKid).put("skill",intent.extendedSkill).put("index",intent.extendedSceneIndex)
    .put("effects",JSONArray(intent.bonusEffects)).put("correction",intent.correction).toString()
  fun matches(s:GameState,gm:GmPrivateState,instance:String?)=fingerprint==fingerprint(s,gm,instance)
  companion object {
    fun fingerprint(s:GameState,gm:GmPrivateState,instance:String?):String {
      val raw=GameSnapshotCodec.encode(PartyPosition.migrate(s.copy(actionDraft="",masterChat=emptyList(),journalRestorePoints=emptySet())))+"\n--GM--\n"+GmPrivateSnapshotCodec.encode(gm.copy(journalCheckpoints=emptyList()))+"\n--INSTANCE--\n"+instance.orEmpty()
      return MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it.toInt() and 255)}
    }
    fun create(intent:MotorIntent,s:GameState,gm:GmPrivateState,instance:String?)=PendingMotorTurn(intent,fingerprint(s,gm,instance))
    fun decode(raw:String?):PendingMotorTurn?=runCatching {
      val j=JSONObject(requireNotNull(raw))
      fun str(k:String)=j.optString(k).takeIf{!j.isNull(k)&&it.isNotBlank()}
      fun int(k:String)=if(j.has(k)&&!j.isNull(k))j.getInt(k) else null
      val effects=j.optJSONArray("effects")?:JSONArray()
      val fp=j.getString("fingerprint");require(fp.matches(Regex("[0-9a-f]{64}")))
      PendingMotorTurn(MotorIntent(j.getString("type"),str("text"),int("successes"),int("required"),str("kid"),str("skill"),int("index"),(0 until effects.length()).map{effects.getString(it)},str("correction")),fp)
    }.getOrNull()
  }
}
