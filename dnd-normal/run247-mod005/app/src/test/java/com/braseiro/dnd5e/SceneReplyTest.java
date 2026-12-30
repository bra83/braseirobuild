package com.braseiro.dnd5e;
import org.json.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class SceneReplyTest {
    static final String STORY="Kvothe, você aponta a estrada.\nKote: — A ponte cedeu ontem.";
    static final String RAW=STORY+"\n"+SceneReply.END+"\n{\"protocol_version\":1,\"pending_test\":null,\"scene_state\":{},\"combat\":{\"action\":\"none\"},\"state_updates\":[],\"npc_updates\":[],\"options\":[],\"companion_opinions\":[]}";
    @Test public void oneStoryWithNoMetadataOnScreen()throws Exception{
        assertEquals(STORY,SceneReply.preview(RAW));
        assertEquals(STORY,SceneReply.preview(STORY+"\n<<<BRAS"));
        JSONObject env=new JSONObject(SceneReply.complete(RAW));
        assertEquals(STORY,env.getString("narration"));
        assertTrue(env.isNull("pending_test"));
        assertTrue(RemoteMasterTransportPolicy.completeEnvelope(env.toString()));
    }
    @Test public void noDraftOrSecondStoryAccepted(){
        for(String draft:new String[]{STORY,RAW+"{}",RAW+RAW,RAW.substring(0,RAW.length()-1),RAW.replace("\"pending_test\":null,",""),RAW.replace("\"options\":[]","\"narration\":\"outra\"")}){
            try{SceneReply.complete(draft);fail();}catch(Exception expected){}
        }
    }
    @Test public void simultaneousDialogueNeedsAnAnswer()throws Exception{
        Map<String,String> actions=new LinkedHashMap<>();
        actions.put("Auri","Pergunto sobre a fauna.");
        actions.put("Kvothe","Pergunto a Kote sobre a estrada.");
        String batch=PartyTurnBatch.build(actions);
        JSONObject env=new JSONObject().put("narration","Auri, você pergunta sobre a fauna.\nKote: — As raposas estão nas matas.\n"+STORY);
        assertEquals("",PartyResolution.problem(batch,env,null));
        env.put("narration","Auri, você recebe a resposta.\nKvothe, você pergunta sobre a estrada.");
        assertTrue(PartyResolution.problem(batch,env,null).contains("Kvothe"));
    }
    @Test public void anInvitationIsNotASideQuestion()throws Exception{
        List<JSONObject> party=Collections.singletonList(new JSONObject().put("name","Kvothe"));
        String line="Kvothe: Acalmo os ânimos e convido Simmon para ver o mapa. Vamos?";
        assertFalse(DndTurnEngine.route(line,"PLAYER_ACTION",new JSONObject(),party).frozen);
        assertTrue(DndTurnEngine.route(line,"GM_HELP",new JSONObject(),party).frozen);
        assertTrue(DndTurnEngine.route("Quem está no salão?","PLAYER_ACTION",new JSONObject(),party).frozen);
    }
    @Test public void sceneReviewShowsRealChangesWithoutSecrets()throws Exception{
        JSONObject prior=new JSONObject().put("location","Pousada").put("clock_hour",9);
        JSONObject scene=new JSONObject().put("location","Pousada").put("clock_hour",9.5).put("present_npcs",new JSONArray().put("Kote").put(new JSONObject().put("name","Espião").put("hidden",true)));
        String view=SceneReview.describe(prior,scene);
        assertTrue(view.contains("09:00 → 09:30"));
        assertTrue(view.contains("Kote"));
        assertFalse(view.contains("Espião"));
        assertFalse(view.contains("Pousada → Pousada"));
    }
    @Test public void overloadRecoversOnceAndDiscardsUnconfirmedPreview()throws Exception{
        List<String> calls=new ArrayList<>();
        MasterRemoteRecovery.Result result=MasterRemoteRecovery.sceneTurn(Arrays.asList("flash","lite"),(model,route,timeout)->{
            calls.add(model+"/"+route);
            if("flash".equals(model))throw new MasterRemoteRecovery.Failure(503,"high demand");
            return SceneReply.complete(RAW);
        },true,()->calls.add("discard"));
        assertEquals(Arrays.asList("flash/STREAM","discard","lite/DIRECT"),calls);
        assertEquals(STORY,new JSONObject(result.text).getString("narration"));
    }

    @Test public void concurrentSceneUsesChosenStreamOnly(){
        assertTrue(GeminiService.streamScene("BRAS_SINGLE_CALL BRAS_PROGRESSIVE_MASTER BRAS_SCENE_PROSE",true));
        assertFalse(GeminiService.streamScene("BRAS_SINGLE_CALL BRAS_DIRECT_TURN BRAS_SCENE_PROSE",true));
        assertFalse(GeminiService.streamScene("BRAS_SINGLE_CALL\nBRAS_PROGRESSIVE_MASTER BRAS_SCENE_PROSE",true));
    }
    @Test public void foreignEvidenceAndPendingTestsAreNotOutcomes()throws Exception{
        Map<String,String> m=new LinkedHashMap<>();
        m.put("Kvothe","Mostro a estrada.");m.put("Wilem","Guardo as ervas.");
        String batch=PartyTurnBatch.build(m);
        JSONObject item=new JSONObject().put("character","Wilem").put("status","success").put("evidence","a rota fica marcada no mapa");
        JSONObject env=new JSONObject().put("narration","Kvothe, você confirma que a rota fica marcada no mapa.\nWilem, você tenta guardar as ervas.")
            .put("individual_results",new JSONArray().put(item));
        assertTrue(PartyResolution.problem(batch,env,null).contains("Wilem"));
        item.put("status","pending_check");
        assertTrue(PartyResolution.blocker(batch,env,null,new ArrayList<>()).contains("pending_test"));
        item.remove("status");
        assertEquals(PartyResolution.OutcomeStatus.UNKNOWN,PartyResolution.parseStructuredOutcomes(batch,env).values().iterator().next().status);
    }

    @Test public void isolatedProbeChecksBothPerspectivesAndNoSpuriousRoll()throws Exception{
        String batch=SceneProbe.batch();
        assertTrue(GeminiService.streamScene(SceneProbe.system(batch,true),true));
        assertFalse(GeminiService.streamScene(SceneProbe.system(batch,false),true));
        JSONObject data=new JSONObject().put("narration","Lia, o pão custa dois cobres.\nIvo, o mapa está guardado.");
        JSONArray results=new JSONArray();
        results.put(new JSONObject().put("character","Lia").put("status","success").put("evidence","o pão custa dois cobres"));
        results.put(new JSONObject().put("character","Ivo").put("status","success").put("evidence","o mapa está guardado"));
        data.put("individual_results",results);
        assertEquals("",SceneProbe.problem(batch,data));
        data.put("pending_test",new JSONObject().put("required",true).put("skill","Percepção").put("dc",12).put("type","ability"));
        assertFalse(SceneProbe.problem(batch,data).isEmpty());
        data.remove("pending_test");
        results.getJSONObject(1).put("evidence","o pão custa dois cobres");
        assertFalse(SceneProbe.problem(batch,data).isEmpty());
    }
}
