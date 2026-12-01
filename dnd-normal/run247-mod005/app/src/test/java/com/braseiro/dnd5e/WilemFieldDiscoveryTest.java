package com.braseiro.dnd5e;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;
public final class WilemFieldDiscoveryTest {
    private JSONObject scene()throws Exception{return new JSONObject().put("location","Pousada Marco do Percurso").put("hex_id","DO40").put("clues_json","[]");}
    private JSONObject story(String text)throws Exception{return new JSONObject().put("last_action","Wilem continua colhendo ervas e catalogando as espécies encontradas.").put("last_narration",text);}
    @Test public void reportedSceneCreatesFiniteOffersAndRepairsLocalPosition()throws Exception{
        JSONObject s=scene(),story=story("Wilem, você permanece atento aos taludes e margens úmidas nos arredores do povoado. Você identifica algumas folhas de raiz-forte e ramos de erva-de-são-joão.");
        JSONObject repaired=WilemFieldDiscovery.repair(s,story);
        assertEquals("Arredores de Pousada Marco do Percurso",repaired.getString("location"));
        JSONArray nodes=repaired.getJSONArray("clues");assertEquals(2,nodes.length());
        assertEquals(3,nodes.getJSONObject(0).getInt("quantity"));
        assertEquals(repaired.toString(),WilemFieldDiscovery.repair(repaired,story).toString());
        assertFalse(s.has("clues"));
    }
    @Test public void memoryOrFailedSearchDoesNotCreateStock()throws Exception{
        for(String n:new String[]{"Wilem, você lembra de raiz-forte que Auri utilizava na floresta.","Wilem, você procura nos taludes, mas não encontra raiz-forte.","Auri, você identifica raiz-forte na floresta."})
            assertEquals(scene().toString(),WilemFieldDiscovery.repair(scene(),story(n)).toString());
    }
    @Test public void noIndoorTeleport()throws Exception{
        JSONObject room=scene().put("location","Quarto da pousada");
        assertEquals(room.toString(),WilemFieldDiscovery.repair(room,story("Wilem, você identifica raiz-forte nos taludes.")).toString());
    }
}
