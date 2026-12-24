package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
public class MasterSceneConsultationTest {
    @Test public void oneVisibleRosterForConsultationTokensAndProposals()throws Exception{
        assertTrue(MasterSceneConsultation.asksWhoElse("Quem mais está no salão?"));
        assertTrue(MasterSceneConsultation.asksWhoElse("Tem mais alguém na pousada?"));
        assertFalse(MasterSceneConsultation.asksWhoElse("Quem mais estava no salão ontem?"));
        assertFalse(MasterSceneConsultation.asksWhoElse("Quem mais está no salão e o que está fazendo?"));
        String story="A chuva cai.";
        JSONObject scene=new JSONObject().put("location","Pousada Marco do Percurso").put("hex_id","D040");
        JSONArray raw=new JSONArray().put(new JSONObject().put("name","Clientes").put("hidden",true))
            .put(new JSONObject().put("name","Bast").put("visible",false))
            .put(new JSONObject().put("name","Viajante").put("revealed",false));
        scene.put("present_npcs",raw);
        JSONObject old=new JSONObject().put("location",scene.optString("location")).put("hex_id","D040")
            .put("story_hash",SceneActionEvidence.hash(story)).put("npcs",new JSONArray().put("Clientes"));
        JSONArray visible=ScenePresencePolicy.tokenRoster(scene,old,new JSONArray(),story,false);
        assertEquals(0,visible.length());
        assertFalse(MasterSceneConsultation.answerRoster(scene,visible).contains("Clientes"));
        raw.put(new JSONObject().put("name","Kote").put("role","estalajadeiro"));
        visible=ScenePresencePolicy.tokenRoster(scene,old,new JSONArray(),story,false);
        assertEquals(1,visible.length());
        assertTrue(MasterSceneConsultation.answerRoster(scene,visible).contains("Kote"));
        JSONArray options=new JSONArray().put(new JSONObject().put("action","Examinar os clientes")).put(new JSONObject().put("action","Conversar com Kote"));
        PartySceneBeats.filterGroup(options,new JSONObject().put("npcs",visible));
        assertEquals(1,options.length());
        assertEquals("Conversar com Kote",options.getJSONObject(0).getString("action"));
    }
    @Test public void reportedQuestionUsesVisibleSceneWithoutDuplicatingKeeper() throws Exception {
        String q="Quantas pessoas tem na taberna além de nós 4?";
        assertTrue(MasterSceneConsultation.isOtherPeopleCount(q));
        JSONObject scene=new JSONObject().put("location","Pousada Marco do Percurso")
            .put("present_npcs_json",new JSONArray()
                .put(new JSONObject().put("name","Kote").put("role","estalajadeiro"))
                .put(new JSONObject().put("name","Barl").put("role","estalajadeiro"))
                .put(new JSONObject().put("name","Estalajadeiro"))
                .put(new JSONObject().put("name","Homem encapuzado"))
                .put(new JSONObject().put("name","NPC oculto").put("visible",false)).toString());
        String before=scene.toString();
        String answer=MasterSceneConsultation.answerOtherPeopleCount(scene);
        assertTrue(answer,answer.contains("2 pessoas"));
        assertTrue(answer,answer.contains("Kote"));
        assertTrue(answer,answer.contains("Homem encapuzado"));
        assertFalse(answer,answer.contains("Barl"));
        assertFalse(answer,answer.contains("NPC oculto"));
        assertEquals(before,scene.toString());
        assertFalse(MasterSceneConsultation.guardAnswer("Barl serve cerveja.",scene).contains("Barl"));
    }
    @Test public void otherLocationsAndUnknownGroupDoNotInventFacts() throws Exception {
        JSONObject scene=new JSONObject().put("location","Outra taverna")
            .put("present_npcs",new JSONArray().put(new JSONObject().put("name","Barl"))
                .put(new JSONObject().put("name","Clientes").put("group",true)));
        String answer=MasterSceneConsultation.answerOtherPeopleCount(scene);
        assertTrue(answer,answer.contains("pelo menos 1"));
        assertTrue(answer,answer.contains("Barl"));
        assertEquals("Barl",MasterSceneConsultation.guardAnswer("Barl",scene));
        assertFalse(MasterSceneConsultation.isOtherPeopleCount("Quantas pessoas havia ontem além de nós?"));
        assertFalse(MasterSceneConsultation.isOtherPeopleCount("Posso convencer o estalajadeiro?"));
        assertTrue(MasterSceneConsultation.answerOtherPeopleCount(new JSONObject()).contains("não permite"));
    }
}
