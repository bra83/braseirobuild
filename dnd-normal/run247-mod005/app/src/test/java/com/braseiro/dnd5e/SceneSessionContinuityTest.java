package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public final class SceneSessionContinuityTest {
    @Test public void gatherMoreDoesNotTeleportToInn() throws Exception {
        JSONObject prior=new JSONObject().put("location","Bosque próximo à pousada").put("hex_id","DO40");
        assertEquals("Bosque próximo à pousada",DndPhysicalPosition.acceptedLocalLocation(DndPhysicalPosition.read(prior),"Atrás da taverna","Wilem: Vou buscar mais ingredientes."));
        assertEquals("Atrás da taverna",DndPhysicalPosition.acceptedLocalLocation(DndPhysicalPosition.read(prior),"Atrás da taverna","Wilem: Volto para a taverna."));
    }
    @Test public void selfConversationIsExcludedButOtherHeroIsNot() throws Exception {
        JSONArray heroes=new JSONArray().put("Wilem").put("Auri");
        String actor=SceneSessionContinuity.actor("Willem: Vou buscar ingredientes.",heroes);
        assertEquals("Wilem",actor);
        JSONArray choices=new JSONArray()
            .put(new JSONObject().put("label","CONVERSAR COM WILLEM").put("action","Aproximo-me de Willem."))
            .put(new JSONObject().put("label","CONVERSAR COM AURI").put("action","Falo com Auri."));
        JSONArray safe=SceneSessionContinuity.filterOptions(choices,actor);
        assertEquals(1,safe.length());assertEquals("CONVERSAR COM AURI",safe.getJSONObject(0).getString("label"));
    }
    @Test public void copiedInnCastDoesNotFollowIntoForest() throws Exception {
        JSONObject current=new JSONObject().put("location","Salão da pousada")
            .put("present_npcs",new JSONArray().put("Kote").put("Bast"));
        JSONObject e=new JSONObject().put("narration","Wilem, você encontra raízes entre as árvores.")
            .put("scene_state",new JSONObject().put("location","Bosque").put("present_npcs",new JSONArray().put("Kote").put("Bast")));
        assertEquals(0,ScenePresencePolicy.reconcile(current,e).length());
        assertEquals(2,ScenePresencePolicy.roster(current).length());
    }
    @Test public void actualCompanionNpcCanFollow() throws Exception {
        JSONObject prior=new JSONObject().put("location","Salão").put("present_npcs",new JSONArray().put("Bast"));
        JSONObject e=new JSONObject().put("narration","Bast acompanha vocês até o bosque.")
            .put("scene_state",new JSONObject().put("location","Bosque").put("present_npcs",new JSONArray().put("Bast")));
        assertEquals(1,ScenePresencePolicy.reconcile(prior,e).length());
    }
}
