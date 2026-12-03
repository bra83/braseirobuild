package com.braseiro.talesvtt.data
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.nio.file.Files
import java.util.zip.*
class CampaignArchiveFilesTest {
 @Test fun archivesAllRepositoriesAndRejectsTraversal() {
  val dir=Files.createTempDirectory("archive-test").toFile()
  try {
   File(dir,"manual_library/pdf/book.pdf").apply{parentFile.mkdirs();writeText("pdf")}
   File(dir,"adventures/legacy/hero.json").apply{parentFile.mkdirs();writeText("legacy")}
   File(dir,"secrets/key").apply{parentFile.mkdirs();writeText("secret")}
   val state=File(dir,"state").apply{writeText("campaign")}
   val zip=ByteArrayOutputStream();CampaignArchiveFiles.write(dir,state,zip)
   val stage=File(dir,"stage").apply{mkdirs()};CampaignArchiveFiles.extract(zip.toByteArray().inputStream(),stage)
   assertEquals("pdf",File(stage,"manual_library/pdf/book.pdf").readText())
   assertEquals("legacy",File(stage,"adventures/legacy/hero.json").readText())
   assertFalse(File(stage,"secrets/key").exists())
   assertFalse(CampaignArchiveFiles.validPath("manual_library/../secret"))
   val invalid=ByteArrayOutputStream();ZipOutputStream(invalid).use{it.putNextEntry(ZipEntry("../evil"));it.write(1);it.closeEntry()}
   assertTrue(runCatching{CampaignArchiveFiles.extract(invalid.toByteArray().inputStream(),File(dir,"bad").apply{mkdirs()})}.isFailure)
  } finally {dir.deleteRecursively()}
 }
}
