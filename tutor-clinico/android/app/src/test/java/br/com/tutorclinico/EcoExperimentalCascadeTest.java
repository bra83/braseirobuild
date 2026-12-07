package br.com.tutorclinico;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import android.content.Context;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class EcoExperimentalCascadeTest {
 @Test public void releaseRemainsDisabledAndMemoryPolicyIsConservative(){
  assertFalse(LocalLlmEngine.PERSPECTIVE_RELEASE_ENABLED);
  long g=EcoExperimentalCascade.GIB;
  assertFalse(EcoExperimentalCascade.memoryAllowed(3*g,g,false,true));
  assertTrue(EcoExperimentalCascade.memoryAllowed(4*g,g,false,true));
  assertFalse(EcoExperimentalCascade.memoryAllowed(6*g,g,true,true));
  assertFalse(EcoExperimentalCascade.memoryAllowed(3*g,4*g,false,false));
  assertTrue(EcoExperimentalCascade.memoryAllowed(2*g,g,false,false));
 }
 @Test public void rejectedOutputsNeverReturnedAndLimitIsSeven()throws Exception{
  List<Boolean> order=new ArrayList<>();
  EcoExperimentalCascade.Result r=EcoExperimentalCascade.route("",()->true,()->0L,(large,i,left,error)->{order.add(large);return "raw";},raw->"Rejected");
  assertEquals(Arrays.asList(true,true,true,true,false,false,false),order);
  assertEquals(7,r.calls);assertNull(r.raw);assertEquals("rejected",r.status);
 }
 @Test public void fallbackKeepsOnlyCompleteAcceptedResponse()throws Exception{
  EcoExperimentalCascade.Result r=EcoExperimentalCascade.route("",()->true,()->0L,(large,i,left,error)->large?"bad":"good",raw->raw.equals("good")?null:"Rejected");
  assertEquals("good",r.raw);assertEquals("1.5b",r.model);assertEquals(5,r.calls);
 }
 @Test public void safetyCancellationAndDeadlineFailClosed()throws Exception{
  EcoExperimentalCascade.Result stop=EcoExperimentalCascade.route("Pedido de pausa",()->true,()->0L,(l,i,t,e)->{throw new AssertionError();},raw->{throw new AssertionError();});
  assertEquals("safety_abstention",stop.status);assertEquals(0,stop.calls);
  try{EcoExperimentalCascade.route(null,()->true,()->0L,(l,i,t,e)->{throw new AssertionError();},raw->null);fail();}catch(IOException expected){}
  try{EcoExperimentalCascade.route("",()->false,()->0L,(l,i,t,e)->{throw new AssertionError();},raw->null);fail();}catch(CancellationException expected){}
  long[] time={0};
  EcoExperimentalCascade.Result r=EcoExperimentalCascade.route("",()->true,()->time[0],(l,i,t,e)->{time[0]=180001;return "late";},raw->{throw new AssertionError();});
  assertNull(r.raw);assertEquals("budget_exhausted",r.status);
 }
 @Test public void malformedImportDoesNotOverwriteExistingModels()throws Exception{
  Context c=RuntimeEnvironment.getApplication();
  File target=EcoExperimentalCascade.largeFile(c),small=LocalLlmEngine.advancedFile(c);
  byte[] original={1,2,3},other={4,5,6};
  try{
   try(FileOutputStream out=new FileOutputStream(target)){out.write(original);}
   try(FileOutputStream out=new FileOutputStream(small)){out.write(other);}
   try{EcoExperimentalCascade.installLarge(c,new ByteArrayInputStream(new byte[]{'P','K',3,4}),()->true,n->{});fail();}catch(IOException expected){}
   assertArrayEquals(original,java.nio.file.Files.readAllBytes(target.toPath()));
   assertArrayEquals(other,java.nio.file.Files.readAllBytes(small.toPath()));
   try{EcoExperimentalCascade.installLarge(c,new ByteArrayInputStream(new byte[]{'G','G','U','F'}),()->false,n->{});fail();}catch(CancellationException expected){}
   assertArrayEquals(original,java.nio.file.Files.readAllBytes(target.toPath()));
  }finally{target.delete();small.delete();}
 }
}
