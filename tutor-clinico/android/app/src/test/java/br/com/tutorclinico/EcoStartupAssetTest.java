package br.com.tutorclinico;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class EcoStartupAssetTest {
 @Test public void exactReleaseHtmlFitsNativeStartupReader()throws Exception{
  Path path=Paths.get("src/main/assets/index.html");
  if(!Files.isRegularFile(path))path=Paths.get("app/src/main/assets/index.html");
  assertTrue("Actual startup asset missing: "+path,Files.isRegularFile(path));
  byte[] bytes=Files.readAllBytes(path);
  assertTrue("Regression fixture must exceed previous one-million-byte cap",bytes.length>1000000);
  try(InputStream in=new ByteArrayInputStream(bytes)){
   assertEquals(new String(bytes,StandardCharsets.UTF_8),MainActivity.readStartupHtml(in));
  }
 }
 @Test public void oversizedOrIncompleteHtmlIsRejected()throws Exception{
  try{MainActivity.readStartupHtml(new ByteArrayInputStream(new byte[MainActivity.STARTUP_HTML_MAX_BYTES+1]));fail("Oversize accepted");}catch(IllegalArgumentException expected){}
  try{MainActivity.readStartupHtml(new ByteArrayInputStream("<html>incomplete</html>".getBytes(StandardCharsets.UTF_8)));fail("Incomplete accepted");}catch(IOException expected){}
 }
}
