package com.braseiro.dnd5e;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;
public final class WilemNarrativeForageTest {
    @Test public void declaredCollectionRoutesToCookbook() throws Exception {
        assertTrue(WilemNarrativeForage.request("Wilem continua colhendo ervas e catalogando as espécies encontradas.","Wilem"));
        assertFalse(WilemNarrativeForage.request("Posso coletar ervas?","Wilem"));
        assertFalse(WilemNarrativeForage.request("Vou colher ervas","Auri"));
        assertTrue(WilemNarrativeForage.travelFirst("Wilem: Vou na floresta buscar ingredientes."));
        assertFalse(WilemNarrativeForage.travelFirst("Wilem: Vou buscar mais ingredientes."));
    }
    @Test public void namedActorOverridesSelectedAndAliasWorks(){
        JSONArray roster=new JSONArray().put("Auri").put("Wilem");
        assertEquals("Wilem",WilemNarrativeForage.explicitActor("Willem continua colhendo ervas",roster,"Auri"));
        assertEquals("Auri",WilemNarrativeForage.explicitActor("Auri: Vou colher ervas",roster,"Wilem"));
    }
    @Test public void explicitPlantDoesNotBecomeGenericStock()throws Exception{
        JSONArray offers=new JSONArray().put(new JSONObject().put("ingredient_id","ervas").put("name","Ervas"))
            .put(new JSONObject().put("ingredient_id","raiz_forte").put("name","Raiz-forte"));
        assertEquals("raiz_forte",WilemNarrativeForage.candidates(offers,"colher raiz-forte").getJSONObject(0).getString("ingredient_id"));
        assertEquals(0,WilemNarrativeForage.candidates(offers,"colher erva-de-são-joão").length());
    }
    @Test public void blueQuestionsNeverInventResourcesOrConsumeTheScene()throws Exception{
        assertTrue(WilemNarrativeForage.availabilityQuestion("Posso colher mais?","Wilem"));
        assertTrue(WilemNarrativeForage.availabilityQuestion("Ainda tem mais ervas aqui?","Wilem"));
        assertFalse(WilemNarrativeForage.availabilityQuestion("Posso colher mais e voltar para a pousada?","Wilem"));
        assertFalse(WilemNarrativeForage.availabilityQuestion("Posso colher mais?","Auri"));
        JSONArray offers=new JSONArray().put(new JSONObject().put("ingredient_id","ervas").put("name","Ervas").put("quantity",2));
        String before=offers.toString();
        assertTrue(WilemNarrativeForage.availabilityAnswer(offers,"Posso colher mais ervas?").contains("até 2 un."));
        assertEquals(before,offers.toString());
        assertTrue(WilemNarrativeForage.availabilityAnswer(new JSONArray(),"Posso colher mais?").contains("não há porção"));
        assertTrue(WilemNarrativeForage.availabilityAnswer(offers,"Posso colher mais raiz-forte?").contains("não há porção"));
    }
}
