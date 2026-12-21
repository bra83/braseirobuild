package com.braseiro.dnd5e;
import android.content.Context;
import org.json.JSONObject;
import org.json.JSONArray;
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
public final class DndPendingNpcSaveRobolectricTest {
    private JSONObject npc(String name,JSONObject stats)throws Exception{
        return new JSONObject().put("name",name).put("active",1).put("stats_json",stats.toString());
    }
    private JSONObject scene(String... names)throws Exception{
        JSONArray people=new JSONArray();for(String name:names)people.put(new JSONObject().put("name",name));
        return new JSONObject().put("location","Salão").put("hex_id","DO40").put("present_npcs",people);
    }
    private JSONObject check(String name)throws Exception{
        JSONObject t=new JSONObject().put("required",true).put("character",name).put("type","save").put("ability","Força")
            .put("dc",14).put("target","agarrão").put("action","Simmon tenta agarrar o vigia.").put("mode","Normal");
        for(String k:new String[]{"test_key","consequence_key","action_signature","scene_fingerprint","campaign_fingerprint","target_signature","source_rule_id","procedure_id"})t.put(k,k+"-npc-fixture");
        return t;
    }
    private JSONObject context(JSONObject test,JSONObject proof)throws Exception{
        return new JSONObject(test.toString()).put("actor_name",proof.getString("name")).put("actor_character_id",0)
            .put("modifier",proof.getInt("modifier")).put("modifier_source",proof.getString("source"))
            .put("natural_roll",10).put("roll_mode","Normal").put("rolls_json","[10]").put("render_mode","math").put("outcome","success");
    }
    @Test public void npcSavePersistsWithoutHeroIdAndRejectsWrongActorBonusAndManualDie()throws Exception{
        Context c=RuntimeEnvironment.getApplication();String file="npc-save-"+System.nanoTime()+".db";AppDb db=new AppDb(c,file);
        try{
            db.setActiveMapProfile("dnd");db.upsertNpcMemory(npc("Vigia",new JSONObject().put("save_bonuses",new JSONObject().put("str",4))));
            db.saveSceneState(scene("Vigia"));
            JSONObject test=check("Vigia");DndPendingNpcSave.bind(db,test);
            JSONObject proof=test.getJSONObject(DndPendingNpcSave.FIELD);
            assertEquals(4,proof.getInt("modifier"));
            db.saveStoryState(true,"O vigia tenta resistir.","","[]",test.toString(),test.getString("action"));
            JSONObject good=context(test,proof);
            try{DndRollContinuation.record(db,test,"d20+4","[10]+4",14,new JSONObject(good.toString()).put("actor_character_id",1));fail("hero substitution");}catch(IllegalStateException expected){}
            try{DndRollContinuation.record(db,test,"d20+4","[10]+4",14,new JSONObject(good.toString()).put("modifier",99));fail("invented modifier");}catch(IllegalStateException expected){}
            try{DndRollContinuation.record(db,test,"d20+4","[10]+4",14,new JSONObject(good.toString()).put("render_mode","manual_user"));fail("manual NPC die");}catch(IllegalStateException expected){}
            assertEquals(0,db.listDiceHistory().size());
            JSONObject first=DndRollContinuation.record(db,test,"d20+4","[10]+4",14,good);
            assertEquals(0,first.getLong("actor_character_id"));assertEquals("Vigia",first.getString("actor_name"));
            db.close();db=new AppDb(c,file);db.setActiveMapProfile("dnd");
            JSONObject recovered=DndRollContinuation.pending(db),receipt=DndRollContinuation.receipt(db,recovered);
            assertEquals(first.getLong("id"),receipt.getLong("id"));
            assertTrue(DndRollContinuation.resolution(recovered,receipt).contains("O NPC Vigia fez Salvaguarda"));
            assertTrue(DndRollContinuation.resolution(recovered,receipt).contains("resultado=success"));
            JSONObject second=DndRollContinuation.record(db,recovered,"d20+4","[2]+4",6,new JSONObject(good.toString()).put("outcome","failure"));
            assertEquals(first.getLong("id"),second.getLong("id"));assertEquals(14,second.getInt("total"));
            assertEquals(1,db.listDiceHistory().size());
        }finally{db.close();c.deleteDatabase(file);}
    }
    @Test public void absentDeadOrChangedNpcAndUnspecifiedStatsDoNotProduceDice()throws Exception{
        Context c=RuntimeEnvironment.getApplication();String file="npc-save-block-"+System.nanoTime()+".db";AppDb db=new AppDb(c,file);
        try{
            db.setActiveMapProfile("dnd");db.upsertNpcMemory(npc("Vigia",new JSONObject().put("save_str_bonus",2)));
            db.upsertNpcMemory(npc("Visitante",new JSONObject()));
            db.saveSceneState(scene("Visitante"));
            try{DndPendingNpcSave.bind(db,check("Vigia"));fail("absent");}catch(IllegalArgumentException expected){}
            try{DndPendingNpcSave.bind(db,check("Visitante"));fail("missing stats");}catch(IllegalArgumentException expected){}
            db.saveSceneState(scene("Vigia"));JSONObject pending=check("Vigia");DndPendingNpcSave.bind(db,pending);
            db.upsertNpcMemory(npc("Vigia",new JSONObject().put("save_str_bonus",3)));
            try{DndPendingNpcSave.requireCurrent(db,pending);fail("changed stats");}catch(IllegalStateException expected){}
            db.markNpcDead(db.findNpcMemoryByName("Vigia").getLong("id"));
            try{DndPendingNpcSave.bind(db,check("Vigia"));fail("dead");}catch(IllegalArgumentException expected){}
            assertEquals(0,db.listDiceHistory().size());
        }finally{db.close();c.deleteDatabase(file);}
    }
}
