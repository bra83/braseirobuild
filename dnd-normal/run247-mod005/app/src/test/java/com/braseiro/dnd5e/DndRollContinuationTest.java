package com.braseiro.dnd5e;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.SQLiteMode;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public final class DndRollContinuationTest {
 @Test public void oneRecordedDieSurvivesDatabaseReopenAndCannotBeReplaced()throws Exception{
    android.content.Context c=RuntimeEnvironment.getApplication();
    String file="roll-continuation-"+System.nanoTime()+".db";
    AppDb db=new AppDb(c,file);
    try{
      db.setActiveMapProfile("dnd");
      JSONObject test=new JSONObject().put("required",true).put("dc",15).put("character","Kvothe").put("action","Tento ouvir se alguém me vigia.");
      for(String k:new String[]{"test_key","consequence_key","action_signature","scene_fingerprint","campaign_fingerprint","target_signature","source_rule_id","procedure_id"})test.put(k,k+"-fixture");
      db.saveStoryState(true,"Kvothe, faça um teste de Percepção.","","[]",test.toString(),test.getString("action"));
      JSONObject context=new JSONObject(test.toString()).put("actor_name","Kvothe").put("outcome","success").put("natural_roll",18).put("modifier",0).put("roll_mode","Normal");
      JSONObject first=DndRollContinuation.record(db,test,"d20+0","18",18,context);
      JSONObject second=DndRollContinuation.record(db,test,"d20+0","1",1,new JSONObject(context.toString()).put("outcome","failure"));
      assertEquals(first.getLong("id"),second.getLong("id"));
      assertEquals(18,second.getInt("total"));
      db.close();db=new AppDb(c,file);db.setActiveMapProfile("dnd");
      JSONObject recovered=DndRollContinuation.pending(db);
      JSONObject roll=DndRollContinuation.receipt(db,recovered);
      assertEquals(first.getLong("id"),roll.getLong("id"));
      assertTrue(DndRollContinuation.resolution(recovered,roll).contains("resultado=success"));
      assertEquals(1,db.listDiceHistory().size());
      JSONObject old=new JSONObject(test.toString()).put("test_key","stale");
      try{DndRollContinuation.record(db,old,"d20+0","20",20,context);fail("stale roll");}catch(IllegalStateException expected){}
      assertEquals(1,db.listDiceHistory().size());
    }finally{db.close();c.deleteDatabase(file);}
 }

 @Test public void directSceneCommitSurvivesReopenAndRejectsDuplicate()throws Exception{
    android.content.Context c=RuntimeEnvironment.getApplication();
    String file="direct-scene-"+System.nanoTime()+".db";
    AppDb db=new AppDb(c,file);
    try{
      db.setActiveMapProfile("dnd");
      String id=DndTurnEngine.directCommitId("fixture-turn-1");
      assertTrue(DndTurnEngine.commitDirectStory(db,id,"Ouço atrás da porta","Kvothe, você ouve passos.","","[]","", "[\"primeira\"]"));
      db.close();db=new AppDb(c,file);db.setActiveMapProfile("dnd");
      assertTrue(db.isSceneCommitCommitted(id));
      assertFalse(DndTurnEngine.commitDirectStory(db,id,"Ouço atrás da porta","Texto duplicado.","","[]","", "[\"segunda\"]"));
      assertEquals("Kvothe, você ouve passos.",db.getStoryState().optString("last_narration"));
      assertEquals("[\"primeira\"]",db.getSceneOptionHistory());
      assertTrue(DndTurnEngine.commitDirectStory(db,DndTurnEngine.directCommitId("fixture-turn-2"),"Abro a porta","A porta abre.","","[]","",null));
      assertEquals("A porta abre.",db.getStoryState().optString("last_narration"));
    }finally{db.close();c.deleteDatabase(file);}
 }
 @Test public void providerCannotUnfreezeHostConsultation(){
    assertTrue(DndTurnEngine.freezesResponse(true,false));
    assertTrue(DndTurnEngine.freezesResponse(true,true));
    assertFalse(DndTurnEngine.freezesResponse(false,false));
    assertTrue(DndTurnEngine.freezesResponse(false,true));
 }

 @Test public void directSceneEffectsRollbackTogetherAndRunOnlyOnce()throws Exception{
    android.content.Context c=RuntimeEnvironment.getApplication();
    String file="direct-atomic-"+System.nanoTime()+".db";
    AppDb db=new AppDb(c,file);
    try{
      db.setActiveMapProfile("dnd");
      db.saveStoryState(true,"Cena anterior","","[]","","Ação anterior");
      db.saveSceneOptionHistory("[\"anterior\"]");
      final String id=DndTurnEngine.directCommitId("atomic-effects-fixture");
      try{
        DndTurnEngine.commitDirectStory(db,id,"Abro a porta","A porta abre.","","[]","","[\"nova\"]",()->{
          db.saveSceneOptionHistory("[\"efeito parcial\"]");
          throw new IllegalStateException("fixture rollback");
        });
        fail("partial effect must rollback");
      }catch(IllegalStateException expected){assertEquals("fixture rollback",expected.getMessage());}
      assertFalse(db.isSceneCommitCommitted(id));
      assertEquals("Cena anterior",db.getStoryState().optString("last_narration"));
      assertEquals("[\"anterior\"]",db.getSceneOptionHistory());
      final int[] calls={0};
      assertTrue(DndTurnEngine.commitDirectStory(db,id,"Abro a porta","A porta abre.","","[]","","[\"nova\"]",()->{
        calls[0]++;
        db.saveSceneOptionHistory("[\"efeito confirmado\"]");
      }));
      assertFalse(DndTurnEngine.commitDirectStory(db,id,"Abro a porta","A porta abre.","","[]","","[\"duplicada\"]",()->calls[0]++));
      assertEquals(1,calls[0]);
      assertEquals("A porta abre.",db.getStoryState().optString("last_narration"));
      assertEquals("[\"efeito confirmado\"]",db.getSceneOptionHistory());
    }finally{db.close();c.deleteDatabase(file);}
 }

 @Test public void hostReceiptSettlesNarrativeOnlyRollOnceAndSurvivesRollback()throws Exception{
    android.content.Context c=RuntimeEnvironment.getApplication();
    String file="host-roll-settlement-"+System.nanoTime()+".db";
    AppDb db=new AppDb(c,file);
    try{
      db.setActiveMapProfile("dnd");
      JSONObject test=new JSONObject().put("required",true).put("dc",15).put("character","Kvothe").put("action","Tento ouvir.");
      for(String k:new String[]{"test_key","consequence_key","action_signature","scene_fingerprint","campaign_fingerprint","target_signature","source_rule_id","procedure_id"})test.put(k,k+"-settlement");
      db.saveStoryState(true,"Faça Percepção.","","[]",test.toString(),test.getString("action"));
      JSONObject context=new JSONObject(test.toString()).put("actor_name","Kvothe").put("outcome","failure").put("natural_roll",4).put("modifier",0).put("roll_mode","Normal");
      JSONObject die=DndRollContinuation.record(db,test,"d20+0","4",4,context);
      String action=DndRollContinuation.resolution(test,die);
      final JSONObject bound=DndRollContinuation.requireBoundReceipt(db,action);
      try{DndRollContinuation.requireBoundReceipt(db,action.replace("total=4","total=20"));fail("forged resolution");}catch(IllegalStateException expected){}
      String id=DndTurnEngine.directCommitId("settle-test");
      try{
        DndTurnEngine.commitDirectStory(db,id,action,"Você não distingue os passos.","","[]","",null,()->{
          DndRollContinuation.consumeBoundReceipt(db,bound);
          throw new IllegalStateException("rollback");
        });
        fail("rollback expected");
      }catch(IllegalStateException expected){assertEquals("rollback",expected.getMessage());}
      assertEquals(0,db.getDiceHistoryById(die.getLong("id")).optLong("consumed_at"));
      assertEquals(test.getString("test_key"),DndRollContinuation.pending(db).getString("test_key"));
      assertTrue(DndTurnEngine.commitDirectStory(db,id,action,"Você não distingue os passos.","","[]","",null,()->DndRollContinuation.consumeBoundReceipt(db,bound)));
      assertTrue(db.getDiceHistoryById(die.getLong("id")).optLong("consumed_at")>0);
      assertEquals(0,DndRollContinuation.pending(db).length());
      assertFalse(DndTurnEngine.commitDirectStory(db,id,action,"Duplicada.","","[]","",null,()->DndRollContinuation.consumeBoundReceipt(db,bound)));
      assertEquals("Você não distingue os passos.",db.getStoryState().optString("last_narration"));
    }finally{db.close();c.deleteDatabase(file);}
 }
}
