package com.braseiro.dnd5e;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.SQLiteMode;
import static org.junit.Assert.*;

/** The production path serializes the local tick as part of the staged scene. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public final class WorldTickSerializationRobolectricTest {
    @Test public void sealSurvivesAndroidJsonRoundTripButRejectsRealChanges() throws Exception {
        JSONObject tick=new JSONObject().put("clock_hour_before",9d)
            .put("clock_hour_after",9.125d).put("hours_requested",0d)
            .put("hours_advanced",0.125d)
            .put("clocks_advanced",new JSONArray().put(new JSONObject()
                .put("id",123L).put("interval_hours",6d).put("accumulated_after",0d)))
            .put("living_world_simulation",new JSONObject().put("progress_hours_after",1d));
        String seal=WorldTickFingerprint.payload(tick);
        JSONObject restored=new JSONObject(tick.toString());
        assertEquals(seal,WorldTickFingerprint.payload(restored));
        restored.getJSONArray("clocks_advanced").getJSONObject(0).put("interval_hours",7d);
        assertNotEquals(seal,WorldTickFingerprint.payload(restored));
        restored=new JSONObject(tick.toString());
        restored.put("clock_hour_after",9.12500000001d);
        assertNotEquals(seal,WorldTickFingerprint.payload(restored));
    }

    @Test public void serializedRealSceneTickCommitsInsideOuterTransactionOnlyOnce() throws Exception {
        Context ctx=RuntimeEnvironment.getApplication();
        String name="qa-world-tick-json-"+System.nanoTime()+".db";
        AppDb db=new AppDb(ctx,name);
        try {
            db.setActiveMapProfile("dnd");
            JSONObject scene=db.getSceneState();
            scene.put("day_number",1).put("clock_hour",9d).put("time_of_day","Manhã")
                .put("location","Pousada");
            db.saveSceneStateChecked(scene);
            WorldStateEngine world=new WorldStateEngine(db);
            JSONObject preview=world.previewNarrativeTurn("Examino a mesa por 5 minutos.");
            assertTrue(preview.toString(),preview.optBoolean("preview_only",false));
            JSONObject staged=new JSONObject(new JSONObject().put("_local_tick",preview).toString()).getJSONObject("_local_tick");
            assertEquals(preview.getString("world_tick_payload_fingerprint"),WorldTickFingerprint.payload(staged));
            double after=staged.getDouble("clock_hour_after");
            assertTrue(after>9d);
            // Reject genuine payload tampering before any state is changed.
            JSONObject changed=new JSONObject(staged.toString()).put("hours_advanced",7d);
            assertFalse(world.commit(changed));
            assertEquals(9d,db.getSceneState().getDouble("clock_hour"),0d);
            db.runInTransactionChecked(new AppDb.CheckedTransaction(){public void run()throws Exception{
                boolean committed=world.commit(staged);
                if(!committed)throw new IllegalStateException(staged.optString("commit_error","Falha desconhecida"));
            }});
            assertEquals(after,db.getSceneState().getDouble("clock_hour"),1e-9);
            assertTrue(staged.optBoolean("committed",false));
            assertFalse(world.commit(staged));
            assertFalse(world.commit(new JSONObject(preview.toString())));
            assertEquals(after,db.getSceneState().getDouble("clock_hour"),1e-9);
        } finally {db.close();ctx.deleteDatabase(name);}
    }
}
