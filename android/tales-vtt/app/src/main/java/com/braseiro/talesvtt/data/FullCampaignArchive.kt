package com.braseiro.talesvtt.data

import android.content.Context
import android.net.Uri
import com.braseiro.talesvtt.game.*
import java.io.*
import java.security.MessageDigest
import java.util.zip.*
import org.json.JSONObject

/** Manual archive: complete imported library, adventure repository and portable game state.
 * Never include credentials/preferences. Validate all entries before swapping repositories. */
object CampaignArchiveFiles {
  val roots=setOf("manual_library","adventures")
  const val STATE="campaign.json"
  private const val MANIFEST="manifest.json"
  private const val LIMIT=2L*1024*1024*1024
  fun validPath(name:String):Boolean {
    if(name==STATE || name==MANIFEST) return true
    val parts=name.split('/')
    return parts.size>=3 && parts.first() in roots && parts.all { it.matches(Regex("[A-Za-z0-9_.-]{1,200}")) && it!="." && it!=".." }
  }
  private fun hash(input:InputStream,output:OutputStream,remaining:Long):Pair<Long,String> {
    val digest=MessageDigest.getInstance("SHA-256");val buffer=ByteArray(65536);var count=0L
    while(true){val n=input.read(buffer);if(n<0)break;count+=n;require(count<=remaining){"Arquivo excede limite de 2 GiB."};digest.update(buffer,0,n);output.write(buffer,0,n)}
    return count to digest.digest().joinToString(""){"%02x".format(it.toInt() and 255)}
  }
  fun write(source:File, state:File, target:OutputStream) {
    val records=JSONObject();var total=0L
    ZipOutputStream(target.buffered()).use { zip ->
      fun add(name:String,file:File) {
        require(validPath(name) && !records.has(name) && file.isFile)
        zip.putNextEntry(ZipEntry(name))
        val (n,sha)=file.inputStream().use{hash(it,zip,LIMIT-total)}
        zip.closeEntry();total+=n;records.put(name,JSONObject().put("size",n).put("sha256",sha))
      }
      add(STATE,state)
      for(root in roots) {
        val dir=File(source,root)
        if(dir.isDirectory) for(file in dir.walkTopDown().filter{it.isFile}.sortedBy{it.path}) {
          val name=file.relativeTo(source).invariantSeparatorsPath
          require(file.canonicalPath.startsWith(dir.canonicalPath+File.separator)){"Arquivo fora do repositório."}
          add(name,file)
        }
      }
      zip.putNextEntry(ZipEntry(MANIFEST));zip.write(JSONObject().put("format","braseiro.full-campaign/v1").put("files",records).toString().toByteArray(Charsets.UTF_8));zip.closeEntry()
    }
  }
  fun extract(input:InputStream,stage:File) {
    require(stage.isDirectory && stage.list().orEmpty().isEmpty())
    val found=JSONObject();var total=0L;var manifest:JSONObject?=null
    ZipInputStream(input.buffered()).use { zip ->
      while(true) {
        val entry=zip.nextEntry?:break
        val name=entry.name
        require(!entry.isDirectory && validPath(name) && !found.has(name) && manifest==null && found.length()<30000){"Entrada inválida no backup."}
        if(name==MANIFEST) {
          val bytes=ByteArrayOutputStream();hash(zip,bytes,4L*1024*1024);manifest=JSONObject(bytes.toString("UTF-8"))
        } else {
          val file=File(stage,name);require(file.canonicalPath.startsWith(stage.canonicalPath+File.separator));file.parentFile?.mkdirs()
          val (n,sha)=file.outputStream().use{hash(zip,it,LIMIT-total)}
          total+=n;found.put(name,JSONObject().put("size",n).put("sha256",sha))
        }
        zip.closeEntry()
      }
    }
    val expected=requireNotNull(manifest){"Manifesto ausente."}
    require(expected.getString("format")=="braseiro.full-campaign/v1")
    val files=expected.getJSONObject("files")
    require(files.length()==found.length() && found.has(STATE))
    for(name in found.keys()) {
      val a=found.getJSONObject(name);val b=files.getJSONObject(name)
      require(a.getLong("size")==b.getLong("size") && a.getString("sha256")==b.getString("sha256")){"Checksum inválido: $name"}
    }
  }
}

class FullCampaignArchive(private val context:Context) {
  private val portable=PortableCampaignBackup(context)
  data class Prepared(val payload:CampaignBackupPayload,val stage:File?)
  fun write(uri:Uri,game:GameState,gm:GmPrivateState,active:ActiveAdventureBackup?) {
    val work=File.createTempFile("full-campaign-",".tmp",context.cacheDir)
    try {
      portable.write(Uri.fromFile(work),game,gm,active)
      val output=requireNotNull(context.contentResolver.openOutputStream(uri,"wt"))
      CampaignArchiveFiles.write(context.filesDir,work,output)
      val verify=File(context.cacheDir,"verify-"+java.util.UUID.randomUUID()).apply{mkdirs()}
      try {
        requireNotNull(context.contentResolver.openInputStream(uri)).use{CampaignArchiveFiles.extract(it,verify)}
        CampaignBackupCodec.decode(File(verify,CampaignArchiveFiles.STATE).readText())
      } finally { verify.deleteRecursively() }
    } finally { work.delete() }
  }
  fun prepare(uri:Uri):Prepared {
    val zip=requireNotNull(context.contentResolver.openInputStream(uri)).use { it.read()==0x50 && it.read()==0x4b }
    if(!zip)return Prepared(portable.read(uri),null)
    val stage=File(context.filesDir,"restore-stage-"+java.util.UUID.randomUUID()).apply{mkdirs()}
    try {
      requireNotNull(context.contentResolver.openInputStream(uri)).use { CampaignArchiveFiles.extract(it,stage) }
      return Prepared(portable.read(Uri.fromFile(File(stage,CampaignArchiveFiles.STATE))),stage)
    } catch(e:Exception){stage.deleteRecursively();throw e}
  }
  /** Both directories are swapped before publishing game state. Roll back on ordinary failures. */
  fun install(prepared:Prepared,applyState:()->Unit) {
    val stage=prepared.stage
    if(stage==null){applyState();return}
    val old=File(context.filesDir,"restore-old-"+java.util.UUID.randomUUID()).apply{mkdirs()}
    val moved=mutableListOf<String>();val installed=mutableListOf<String>()
    try {
      for(name in CampaignArchiveFiles.roots) {
        val dest=File(context.filesDir,name)
        if(dest.exists()){require(dest.renameTo(File(old,name))){"Falha ao preservar $name"};moved+=name}
        val fresh=File(stage,name).apply{mkdirs()}
        require(fresh.renameTo(dest)){"Falha ao restaurar $name"};installed+=name
      }
      applyState()
      old.deleteRecursively()
    } catch(e:Exception) {
      for(name in installed)File(context.filesDir,name).deleteRecursively()
      for(name in moved)require(File(old,name).renameTo(File(context.filesDir,name))){"Falha no rollback: $old"}
      old.deleteRecursively();throw e
    } finally {stage.deleteRecursively()}
  }
}
