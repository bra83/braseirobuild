package com.braseiro.dnd5e;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;
public final class ScenePhysicalCastTest {
    private JSONArray party(){return new JSONArray().put("Auri").put("Kvothe").put("Simmon").put("Wilem");}
    private JSONObject forest()throws Exception{return new JSONObject().put("location","Bosque").put("hex_id","DO40").put("present_npcs",new JSONArray().put("Kote").put("Bast").put("Auri"));}
    @Test public void reportedForestSceneShowsOnlyWilem()throws Exception{
        JSONObject c=ScenePhysicalCast.resolve(forest(),null,party(),"Wilem: Vou buscar mais ingredientes.","Wilem, você procura as ervas que Auri costuma utilizar.");
        assertTrue(c.getBoolean("focused"));assertEquals("[\"Wilem\"]",c.getJSONArray("heroes").toString());assertEquals(0,c.getJSONArray("npcs").length());
    }
    @Test public void selectedActorAloneDoesNotSplitPartyDuringOrdinaryConversation()throws Exception{
        JSONObject c=ScenePhysicalCast.resolve(new JSONObject().put("location","Salão"),null,party(),"Wilem: Pergunto o preço.","Wilem, você está diante de Kote.");
        assertEquals(4,c.getJSONArray("heroes").length());
    }
    @Test public void presentCompanionAndNpcAreKept()throws Exception{
        JSONObject c=ScenePhysicalCast.resolve(forest(),null,party(),"Wilem: Vou buscar ingredientes.","Wilem, você segue pela trilha. Auri acompanha você. Bast chega pela estrada.");
        assertEquals("[\"Auri\",\"Wilem\"]",c.getJSONArray("heroes").toString());assertEquals("Bast",c.getJSONArray("npcs").getJSONObject(0).getString("name"));
    }
    @Test public void focusSurvivesNextBeatAndReload()throws Exception{
        JSONObject first=ScenePhysicalCast.resolve(forest(),null,party(),"Wilem: Vou buscar ingredientes.","Wilem, você encontra ervas.");
        String narration="Wilem, você examina a folha.";
        JSONObject next=ScenePhysicalCast.resolve(forest(),first,party(),"Wilem: Examino a folha.",narration);
        assertEquals("[\"Wilem\"]",next.getJSONArray("heroes").toString());
        assertEquals(next.toString(),ScenePhysicalCast.forDisplay(forest(),new JSONObject(next.toString()),party(),"Wilem: Examino a folha.",narration).toString());
    }
    @Test public void reunionRestoresParty()throws Exception{
        JSONObject first=ScenePhysicalCast.resolve(forest(),null,party(),"Wilem: Vou buscar ingredientes.","Wilem, você encontra ervas.");
        JSONObject next=ScenePhysicalCast.resolve(new JSONObject().put("location","Salão"),first,party(),"Wilem: Reencontro todos os companheiros.","Wilem, você reencontra seus amigos.");
        assertEquals(4,next.getJSONArray("heroes").length());
    }
}
