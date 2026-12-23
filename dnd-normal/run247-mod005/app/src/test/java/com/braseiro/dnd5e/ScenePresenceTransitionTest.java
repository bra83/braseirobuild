package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ScenePresenceTransitionTest {
    private JSONObject hall() throws Exception {
        return new JSONObject().put("location","Salão da pousada").put("hex_id","DO40")
            .put("present_npcs_json",new JSONArray().put(new JSONObject().put("name","Kote").put("token_uri","file:///kote.png")).put("Bast").toString());
    }
    private JSONObject scene(String location) throws Exception {
        return new JSONObject().put("scene_state",new JSONObject().put("location",location).put("hex_id","DO40"));
    }
    @Test public void roomDoesNotInheritHallTokensWhenRosterOmitted() throws Exception {
        assertEquals(0,ScenePresencePolicy.reconcile(hall(),scene("Quarto")).length());
    }
    @Test public void sameRoomRetainsSilentNpcAndPortrait() throws Exception {
        JSONArray cast=ScenePresencePolicy.reconcile(hall(),scene("Salão da pousada"));
        assertEquals(2,cast.length());
        assertEquals("file:///kote.png",cast.getJSONObject(0).getString("token_uri"));
    }
    @Test public void emptyModelRosterDoesNotEraseConfirmedSameLocation() throws Exception {
        JSONObject e=scene("Salão da pousada");
        e.getJSONObject("scene_state").put("present_npcs",new JSONArray());
        assertEquals(2,ScenePresencePolicy.reconcile(hall(),e).length());
    }
    @Test public void confirmedDepartureClearsOnlyThatNpc() throws Exception {
        JSONObject e=scene("Salão da pousada").put("npc_updates",new JSONArray().put(new JSONObject().put("name","Kote").put("present",false)));
        e.getJSONObject("scene_state").put("present_npcs",new JSONArray());
        JSONArray cast=ScenePresencePolicy.reconcile(hall(),e);
        assertEquals(1,cast.length());assertEquals("Bast",cast.getJSONObject(0).getString("name"));
    }
    @Test public void partialRosterPreservesSilentNpcAndPortraitInParallelConversation() throws Exception {
        JSONObject e=scene("Salão da pousada").put("narration","Kvothe se vira para Simmon. Wilem conversa com Auri.");
        e.getJSONObject("scene_state").put("present_npcs",new JSONArray().put("Bast"));
        JSONArray cast=ScenePresencePolicy.reconcile(hall(),e);
        assertEquals(2,cast.length());assertEquals("file:///kote.png",cast.getJSONObject(0).getString("token_uri"));
        assertTrue(cast.getJSONObject(0).getBoolean("present"));
    }
    @Test public void explicitEmptyRoomNarrationClearsSameLocation() throws Exception {
        JSONObject e=scene("Salão da pousada").put("narration","Não há mais ninguém além de vocês.");
        e.getJSONObject("scene_state").put("present_npcs",new JSONArray());
        assertEquals(0,ScenePresencePolicy.reconcile(hall(),e).length());
    }
    @Test public void actualNarratedDepartureAndOrdinaryServingAreDifferent() throws Exception {
        JSONObject e=scene("Salão da pousada").put("narration","Kote deixa uma caneca sobre a mesa.");
        assertEquals(2,ScenePresencePolicy.reconcile(hall(),e).length());
        e.put("narration","Kote deixa o salão e Bast permanece ao balcão.");
        JSONArray cast=ScenePresencePolicy.reconcile(hall(),e);
        assertEquals(1,cast.length());assertEquals("Bast",cast.getJSONObject(0).getString("name"));
    }
    @Test public void newLocationIncludesOnlyExplicitlyPresentNpc() throws Exception {
        JSONObject e=scene("Corredor").put("npc_updates",new JSONArray()
            .put(new JSONObject().put("name","Kote").put("summary","Memória"))
            .put(new JSONObject().put("name","Bast").put("present",true)));
        JSONArray cast=ScenePresencePolicy.reconcile(hall(),e);
        assertEquals(1,cast.length());assertEquals("Bast",cast.getJSONObject(0).getString("name"));
    }
    @Test public void rejectedMovementDoesNotClearCast() throws Exception {
        assertEquals(2,ScenePresencePolicy.reconcile(hall(),scene("Quarto"),hall()).length());
    }
    @Test public void acceptedHexChangeDoesNotInheritCast() throws Exception {
        JSONObject e=scene("Salão da pousada");
        JSONObject finalPosition=new JSONObject().put("location","Salão da pousada").put("hex_id","DO41");
        assertEquals(0,ScenePresencePolicy.reconcile(hall(),e,finalPosition).length());
    }
    @Test public void returnUsesExplicitRosterWithoutMutatingPriorMemory() throws Exception {
        JSONObject before=hall();
        JSONObject e=scene("Quarto");
        assertEquals(0,ScenePresencePolicy.reconcile(before,e).length());
        assertEquals(2,ScenePresencePolicy.roster(before).length());
        JSONObject back=scene("Salão da pousada");
        back.getJSONObject("scene_state").put("present_npcs",new JSONArray().put("Kote"));
        JSONArray cast=ScenePresencePolicy.reconcile(new JSONObject().put("location","Quarto"),back);
        assertEquals(1,cast.length());assertEquals("Kote",cast.getJSONObject(0).getString("name"));
    }
}
