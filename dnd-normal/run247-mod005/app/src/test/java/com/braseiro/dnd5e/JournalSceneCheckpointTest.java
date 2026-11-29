package com.braseiro.dnd5e;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
public class JournalSceneCheckpointTest {
 @Test public void exactJournalIdentityAndStoryAreRequired()throws Exception{
    JSONObject row=new JSONObject().put("id",7).put("created_at",99).put("kind","Cena")
        .put("body","AÇÃO DECLARADA:\nEscuto.\n\nNARRAÇÃO DO MESTRE:\nKvothe, você escuta.");
    JSONObject story=new JSONObject().put("last_narration","Kvothe, você escuta.");
    JSONObject backup=new JSONObject().put("storyState",story).put("journal",new JSONArray().put(row));
    assertTrue(JournalSceneCheckpoint.matches(backup,row));
    assertFalse(JournalSceneCheckpoint.matches(backup,new JSONObject(row.toString()).put("id",8)));
    assertFalse(JournalSceneCheckpoint.matches(backup,new JSONObject(row.toString()).put("created_at",100)));
    story.put("last_narration","Outra cena.");assertFalse(JournalSceneCheckpoint.matches(backup,row));
 }
}
