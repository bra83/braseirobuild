package com.braseiro.talesvtt.game

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import org.json.JSONObject

object NpcBatchImport {
  private fun bounded(source:InputStream,limit:Int):ByteArray {
    val out=ByteArrayOutputStream()
    val buffer=ByteArray(8192)
    while(true) {
      val count=source.read(buffer)
      if(count<0) break
      require(out.size()+count<=limit) { "Arquivo acima do limite permitido." }
      out.write(buffer,0,count)
    }
    return out.toByteArray()
  }
  fun readJson(source:InputStream):Pair<NpcDirectoryEntry,String?> {
    val o=JSONObject(bounded(source,524288).toString(Charsets.UTF_8))
    require(o.optString("schema")=="braseiro.npc/v1") { "Formato esperado: braseiro.npc/v1." }
    return NpcDirectoryEntry.fromJson(o.getJSONObject("npc")) to o.optString("portrait").takeIf{it.isNotBlank()}
  }
  fun readZip(source:InputStream):List<Pair<NpcDirectoryEntry,String?>> {
    val entries=mutableListOf<Pair<NpcDirectoryEntry,String?>>()
    var total=0;var count=0
    ZipInputStream(source).use { zip ->
      while(true) {
        val item=zip.nextEntry ?: break
        require(++count<=550) { "ZIP contém muitos arquivos." }
        val data=bounded(zip,524288)
        total+=data.size
        require(total<=32*1024*1024) { "ZIP descompactado muito grande." }
        if(!item.isDirectory && item.name.endsWith(".json",true)) entries.add(readJson(data.inputStream()))
        zip.closeEntry()
      }
    }
    require(entries.isNotEmpty() && entries.size<=500) { "ZIP deve conter de 1 a 500 NPCs." }
    require(entries.map{HumanMasterTurn.fold(it.first.name)}.distinct().size==entries.size) { "Nomes duplicados no pacote." }
    require(entries.map{it.first.id}.distinct().size==entries.size) { "IDs duplicados no pacote." }
    return entries
  }
}
