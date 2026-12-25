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
}