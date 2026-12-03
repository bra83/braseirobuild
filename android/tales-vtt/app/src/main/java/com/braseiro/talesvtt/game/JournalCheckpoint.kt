package com.braseiro.talesvtt.game

import com.braseiro.talesvtt.data.ActiveAdventureBackup
import com.braseiro.talesvtt.data.CampaignBackupCodec
import com.braseiro.talesvtt.data.CampaignBackupPayload
import java.security.MessageDigest
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.GZIPInputStream
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** Private checkpoints are nonrecursive and bounded. Public UI receives indices only. */
data class JournalCheckpoint(val index:Int,val anchor:String,val instanceId:String?,val compressed:String)
@OptIn(ExperimentalEncodingApi::class)
object JournalCheckpoints {
  const val RETENTION=12
  private const val MAX_TOTAL=6_000_000
  private const val MAX_UNCOMPRESSED=20_000_000
  fun anchor(beat:NarrativeBeat):String {
    val value=listOf(beat.actor,beat.action,beat.location,beat.prose).joinToString(""){"${it.length}:$it"}
    return MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it.toInt() and 255)}
  }
  fun available(s:GameState,gm:GmPrivateState,instanceId:String?):Set<Int> =
    gm.journalCheckpoints.filter { c -> c.instanceId==instanceId && s.narrativeJournal.getOrNull(c.index)?.let(::anchor)==c.anchor }.map{it.index}.toSet()
  fun capture(s:GameState,gm:GmPrivateState,bundle:ActiveAdventureBackup?,instanceId:String?):List<JournalCheckpoint> {
    val i=s.narrativeJournal.lastIndex
    if(i<0) return emptyList()
    require(bundle?.instance?.instanceId==instanceId)
    val valid=gm.journalCheckpoints.filter { it.index<i && it.instanceId==instanceId && s.narrativeJournal.getOrNull(it.index)?.let(::anchor)==it.anchor }
    val existing=gm.journalCheckpoints.firstOrNull { it.index==i && it.instanceId==instanceId && it.anchor==anchor(s.narrativeJournal[i]) }
    if(existing!=null) return (valid+existing).takeLast(RETENTION)
    val raw=CampaignBackupCodec.encode(s.copy(narrativeJournal=emptyList(),journalRestorePoints=emptySet()),gm.copy(journalCheckpoints=emptyList()),bundle).toByteArray(Charsets.UTF_8)
    require(raw.size<=MAX_UNCOMPRESSED){"Cena grande demais para ponto de retorno."}
    val compressed=ByteArrayOutputStream().use { out -> GZIPOutputStream(out).use { it.write(raw) }; Base64.Default.encode(out.toByteArray()) }
    require(compressed.length<=MAX_TOTAL){"Cena grande demais para ponto de retorno."}
    val list=(valid+JournalCheckpoint(i,anchor(s.narrativeJournal[i]),instanceId,compressed)).takeLast(RETENTION).toMutableList()
    while(list.sumOf { it.compressed.length }>MAX_TOTAL && list.size>1) list.removeAt(0)
    return list
  }
  fun restore(s:GameState,gm:GmPrivateState,instanceId:String?,index:Int):CampaignBackupPayload {
    require(index in available(s,gm,instanceId)){"Este registro não possui estado recuperável."}
    val c=gm.journalCheckpoints.single { it.index==index && it.instanceId==instanceId && it.anchor==anchor(s.narrativeJournal[index]) }
    require(c.compressed.length<=MAX_TOTAL)
    val raw=GZIPInputStream(Base64.Default.decode(c.compressed).inputStream()).use { input ->
      ByteArrayOutputStream().use { out ->
        val buffer=ByteArray(8192)
        while(true) { val n=input.read(buffer);if(n<0)break;require(out.size()+n<=MAX_UNCOMPRESSED);out.write(buffer,0,n) }
        out.toString("UTF-8")
      }
    }
    val restored=CampaignBackupCodec.decode(raw)
    require(restored.activeAdventure?.instance?.instanceId==instanceId && restored.game.rulesProfile==s.rulesProfile)
    val prefix=s.narrativeJournal.take(index+1)
    val checkpoints=gm.journalCheckpoints.filter { it.index<=index && it.instanceId==instanceId && prefix.getOrNull(it.index)?.let(::anchor)==it.anchor }
    val privateState=restored.gmPrivate.copy(journalCheckpoints=checkpoints)
    val publicState=restored.game.copy(narrativeJournal=prefix,journalRestorePoints=checkpoints.map{it.index}.toSet())
    return restored.copy(game=publicState,gmPrivate=privateState)
  }
}
