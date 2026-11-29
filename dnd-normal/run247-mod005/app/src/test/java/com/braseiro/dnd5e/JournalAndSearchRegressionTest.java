package com.braseiro.dnd5e;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.SQLiteMode;
import java.util.concurrent.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public final class JournalAndSearchRegressionTest {
 @Test public void actualScreenshotSearchRequiresCheck()throws Exception{
   String a="Vou pro meu quarto descansar. Mas não sem antes me espreitar pelo corredor que dá acesso aos cômodos, para ter certeza de que o ajudante do estalajadeiro não está bisbilhotando.";
   String b="Antes de entrar, quero ouvir melhor. Ver se noto a presença de Bast. Achei aquele cara estranho. Parecia espionando.";
   for(String q:new String[]{a,b}){
      assertTrue(q,DndActionCheckPolicy.activePerceptionSearch(q));
      assertEquals(FictionTurnIntent.Kind.CHARACTER_ACTION,FictionTurnIntent.classify(q));
      assertTrue(MasterTestRequestGuard.requiresRemoteCorrection(q,new JSONObject()));
      JSONObject test=new JSONObject().put("required",true).put("ability","SAB").put("skill","Percepção").put("dc",15);
      JSONObject e=new JSONObject().put("protocol_version",1).put("pending_test",test)
        .put("narration","Kvothe, você se concentra nos sons. Faça um teste de Sabedoria (Percepção).");
      assertFalse(MasterTestRequestGuard.requiresRemoteCorrection(q,e));
      e.put("narration","O ar da manhã traz apenas o eco abafado das atividades no piso inferior, sem nenhum sinal de que alguém esteja vigiando o acesso aos cômodos particulares.");
      assertTrue(MasterTestRequestGuard.requiresRemoteCorrection(q,e));
   }
   assertFalse(DndActionCheckPolicy.activePerceptionSearch("Estou ouvindo alguma coisa?"));
   assertFalse(DndActionCheckPolicy.activePerceptionSearch("Vou pro quarto descansar."));
 }
 @Test public void nominalVoiceDoesNotRewriteDialogue(){
   assertEquals("Kvothe, você se aproxima.",NarrativeTurnKernel.addVocative("Você se aproxima.","Kvothe"));
   assertEquals("Kote: — Você está bem?",NarrativeTurnKernel.addVocative("Kote: — Você está bem?","Kvothe"));
   assertEquals("Vocês entram.",NarrativeTurnKernel.addVocative("Vocês entram.","Kvothe"));
 }
 @Test public void initializedSceneReadDoesNotWaitForBackupMonitor()throws Exception{
   android.content.Context c=RuntimeEnvironment.getApplication();
   String file="journal-monitor-"+System.nanoTime()+".db";
   AppDb db=new AppDb(c,file);
   ExecutorService workers=Executors.newFixedThreadPool(2);
   CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
   try{
      db.setActiveMapProfile("dnd");db.getSceneState();db.getMapState();
      Future<?> writer=workers.submit(()->{synchronized(db){entered.countDown();try{release.await();}catch(InterruptedException e){Thread.currentThread().interrupt();}}});
      assertTrue(entered.await(5,TimeUnit.SECONDS));
      Future<JSONObject> reader=workers.submit(()->db.getSceneState());
      assertNotNull(reader.get(2,TimeUnit.SECONDS));
      assertNotNull(workers.submit(()->db.getMapState()).get(2,TimeUnit.SECONDS));
      release.countDown();writer.get(5,TimeUnit.SECONDS);
   }finally{release.countDown();workers.shutdownNow();workers.awaitTermination(5,TimeUnit.SECONDS);db.close();c.deleteDatabase(file);}
 }
}
