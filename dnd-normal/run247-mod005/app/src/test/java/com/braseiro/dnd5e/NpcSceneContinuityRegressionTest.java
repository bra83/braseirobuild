package com.braseiro.dnd5e;
import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public final class NpcSceneContinuityRegressionTest {
    private static final String PLACE="Pousada Marco do Percurso";
    private static final String LATEST="Kvothe, você se vira para Simmon, que observa a chuva. Wilem conversa com Auri.";
    private JSONObject scene()throws Exception{return new JSONObject().put("location",PLACE).put("hex_id","DO40").put("day_number",1);}
    private JSONObject npc(String name,String place)throws Exception{return new JSONObject().put("name",name).put("last_seen",place).put("hex_id","DO40").put("active",1).put("token_uri","file:///"+name+".png");}
    private JSONObject beat(String place,String text)throws Exception{return new JSONObject().put("title","Dia 1 • 09:00 • "+place).put("body","AÇÃO DECLARADA:\nObservo.\n\nNARRAÇÃO DO MESTRE:\n"+text);}
    @Test public void legacyKoteReturnsFromConfirmedDialogueWithoutInventingOtherNpcs()throws Exception{
        JSONArray known=new JSONArray().put(npc("Kote",PLACE)).put(npc("Bast",PLACE)).put(npc("Abenthy","Bosque"));
        JSONArray recovered=ScenePresencePolicy.recoverLegacy(scene(),known,Arrays.asList(beat(PLACE,LATEST),beat(PLACE,"— Kote: — É melhor aguardar a chuva passar. Bast foi mencionado.")),LATEST,new JSONArray().put("Kvothe"));
        assertEquals(1,recovered.length());assertEquals("Kote",recovered.getJSONObject(0).getString("name"));
        assertEquals("file:///Kote.png",recovered.getJSONObject(0).getString("token_uri"));
        assertTrue(recovered.getJSONObject(0).getBoolean("present"));
        assertEquals(0,ScenePresencePolicy.roster(scene()).length());
    }
    @Test public void legacyRecoveryStopsAtDepartureOrDifferentLocation()throws Exception{
        JSONArray known=new JSONArray().put(npc("Kote",PLACE));
        JSONObject previous=beat(PLACE,"Kote responde à pergunta.");
        assertEquals(0,ScenePresencePolicy.recoverLegacy(scene(),known,Arrays.asList(beat(PLACE,"Kote deixa a pousada."),previous),LATEST,new JSONArray()).length());
        assertEquals(0,ScenePresencePolicy.recoverLegacy(scene(),known,Arrays.asList(beat("Bosque","Auri olha a árvore."),previous),LATEST,new JSONArray()).length());
    }
    @Test public void silentNpcSurvivesPhysicalFocusFilter()throws Exception{
        JSONObject room=scene().put("present_npcs",new JSONArray().put(new JSONObject().put("name","Kote").put("present",true)));
        JSONArray npcs=ScenePhysicalCast.filterNpcs(ScenePresencePolicy.roster(room),new JSONArray().put("Simmon"),true,LATEST,null,room);
        assertEquals(1,npcs.length());
    }
    @Test public void copiedConfirmedRosterDoesNotTeleportSilentNpc()throws Exception{
        JSONObject inn=scene().put("present_npcs",new JSONArray().put(new JSONObject().put("name","Kote").put("present",true)));
        JSONObject e=new JSONObject().put("narration","Wilem examina a árvore.").put("scene_state",new JSONObject().put("location","Bosque").put("hex_id","DO40").put("present_npcs",inn.getJSONArray("present_npcs")));
        assertEquals(0,ScenePresencePolicy.reconcile(inn,e).length());
    }
}
