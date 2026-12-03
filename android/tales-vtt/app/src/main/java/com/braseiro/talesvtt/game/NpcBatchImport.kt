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
  data class Pack(val npcs:List<Pair<NpcDirectoryEntry,String?>>,val sites:List<CivicSite> = emptyList())
  fun readZip(source:InputStream):List<Pair<NpcDirectoryEntry,String?>> = readPack(source).npcs
  fun readPack(source:InputStream):Pack {
    val entries=mutableListOf<Pair<NpcDirectoryEntry,String?>>()
    var total=0;var count=0
    val sites=mutableListOf<CivicSite>()
    var manifest=false
    ZipInputStream(source).use { zip ->
      while(true) {
        val item=zip.nextEntry ?: break
        require(++count<=550) { "ZIP contém muitos arquivos." }
        val data=bounded(zip,524288)
        total+=data.size
        require(total<=32*1024*1024) { "ZIP descompactado muito grande." }
        if(!item.isDirectory && item.name.endsWith(".json",true)) {
          val json=JSONObject(data.toString(Charsets.UTF_8))
          if(json.optString("schema")=="braseiro.world-sites/v1"){
            require(!manifest) {"Manifesto duplicado."};manifest=true
            val a=json.getJSONArray("sites")
            require(a.length()<=100)
            for(i in 0 until a.length())sites.add(CivicSite.read(a.getJSONObject(i)))
          } else entries.add(readJson(data.inputStream()))
        }
        zip.closeEntry()
      }
    }
    require(entries.isNotEmpty() && entries.size<=500) { "ZIP deve conter de 1 a 500 NPCs." }
    require(entries.map{HumanMasterTurn.fold(it.first.name)}.distinct().size==entries.size) { "Nomes duplicados no pacote." }
    require(entries.map{it.first.id}.distinct().size==entries.size) { "IDs duplicados no pacote." }
    require(sites.map{it.id}.distinct().size==sites.size) { "Organizações duplicadas." }
    val ids=entries.map{it.first.id}.toSet()
    require(sites.all{it.members.all{member->member in ids}}) { "Organização referencia NPC ausente no pacote." }
    return Pack(entries,sites)
  }
}
