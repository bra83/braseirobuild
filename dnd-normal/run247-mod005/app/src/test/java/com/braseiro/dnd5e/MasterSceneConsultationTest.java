package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
public class MasterSceneConsultationTest {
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
