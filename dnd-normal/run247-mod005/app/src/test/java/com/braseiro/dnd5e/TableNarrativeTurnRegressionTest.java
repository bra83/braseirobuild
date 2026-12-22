package com.braseiro.dnd5e;

import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class TableNarrativeTurnRegressionTest {
    private List<JSONObject> party()throws Exception{
        List<JSONObject> out=new ArrayList<>();
        String[] names={"Auri","Kvothe","Simmon","Wilem"};
        for(int i=0;i<names.length;i++)out.add(new JSONObject().put("id",i+1).put("name",names[i]).put("active",1).put("hp",20));
        return out;
    }
    private JSONObject scene(String location)throws Exception{return new JSONObject().put("location",location).put("hex_id","DO40");}
    private JSONObject prior()throws Exception{
        return new JSONObject().put("location","Salão").put("hex_id","DO40").put("focused",true)
            .put("heroes",new JSONArray().put("Kvothe").put("Simmon")).put("npcs",new JSONArray())
            .put("away_locations",new JSONObject().put("Auri","Pátio").put("Wilem","Estrada"));
    }
    private String batch() {
        LinkedHashMap<String,String> m=new LinkedHashMap<>();
        m.put("Auri","Vou até o jardim.");m.put("Kvothe","Converso com Kote.");m.put("Wilem","Examino a estrada.");
        return PartyTurnBatch.build(m);
    }
    @Test public void directBatchSurvivesRollContinuationAndIsOneSharedInterval()throws Exception{
        String raw=batch();
        assertEquals(3,PartyTurnBatch.parse(raw).size());
        assertEquals("Vou até o jardim.",PartyTurnBatch.declarationFor(raw,"Auri"));
        assertEquals("Kvothe: Converso com Kote.",PartyTurnBatch.focusAction(raw,prior().getJSONArray("heroes")));
        assertEquals(DndTurnEngine.Route.ACTION,DndTurnEngine.route(raw,"PLAYER_ACTION",scene("Salão"),party()).route);
        String resume="MECANICA_LOCAL_VERIFICADA: roll_id=8. "+raw+". Continue exatamente deste ponto.";
        assertTrue(PartyTurnBatch.isBatch(resume));
        assertEquals(PartyTurnBatch.parse(raw),PartyTurnBatch.parse(resume));
        assertEquals(NarrativeTurnKernel.shortActionHours("Converso com Kote."),NarrativeTurnKernel.shortActionHours(raw),0.000001d);
    }
    @Test public void conditionalQuestionInOneDeclarationDoesNotFreezeTheRest()throws Exception{
        LinkedHashMap<String,String> m=new LinkedHashMap<>();m.put("Auri","Está chovendo? Se estiver, fico sob o beiral.");m.put("Wilem","Examino a estrada.");
        String raw=PartyTurnBatch.build(m);
        assertEquals(FictionTurnIntent.Kind.CHARACTER_ACTION,FictionTurnIntent.classify(raw,scene("Salão"),"PLAYER_ACTION",party()));
        JSONObject c=FictionTurnIntent.contract(raw,scene("Salão"),"PLAYER_ACTION",party());
        assertFalse(c.getBoolean("non_advancing"));assertTrue(c.getBoolean("shared_interval"));
        assertEquals(2,c.getJSONArray("simultaneous_declarations").length());
        assertTrue(FictionTurnDirective.forTurn(raw,scene("Salão"),"PLAYER_ACTION",party()).contains("AÇÕES SIMULTÂNEAS"));
        assertEquals(FictionTurnIntent.Kind.RULES_HELP,FictionTurnIntent.classify(raw,scene("Salão"),"GM_HELP",party()));
    }
    @Test public void independentMovementUpdatesOnlyItsOwnSubgroup()throws Exception{
        String narration="Kvothe, você conversa com Kote no Salão.\n\nEnquanto isso · Auri · Jardim\nAuri, você chega ao Jardim e vê uma fonte de pedra.\n\nEnquanto isso · Wilem · Estrada\nWilem, você observa as marcas na Estrada.\n\nO que vocês fazem?";
        JSONArray opinions=new JSONArray()
            .put(new JSONObject().put("character_id",1).put("scope","parallel").put("location","Jardim").put("activity","Diante da fonte de pedra.")
                .put("actions",new JSONArray().put(new JSONObject().put("action","Examino a fonte de pedra.")).put(new JSONObject().put("action","Escuto se há água correndo na fonte."))))
            .put(new JSONObject().put("character_id",2).put("scope","local").put("location","Salão").put("activity","Conversando com Kote.")
                .put("action","Pergunto a Kote sobre a estrada."))
            .put(new JSONObject().put("character_id",4).put("scope","parallel").put("location","Estrada").put("activity","Observando marcas na estrada."));
        JSONObject now=PartySceneBeats.physical(scene("Salão"),prior(),party(),batch(),narration,opinions,false);
        assertEquals("Jardim",PartySceneBeats.where(now,"Auri"));
        assertEquals("Estrada",PartySceneBeats.where(now,"Wilem"));
        assertEquals("Salão",PartySceneBeats.where(now,"Simmon"));
        assertEquals(2,now.getJSONArray("heroes").length());
        JSONArray rows=PartySceneBeats.build(party(),now,opinions,narration);
        assertEquals(4,rows.length());assertEquals(2,rows.getJSONObject(0).getJSONArray("actions").length());
        assertEquals("Diante da fonte de pedra.",rows.getJSONObject(0).getString("activity"));
        assertEquals(0,rows.getJSONObject(2).getJSONArray("actions").length());
        assertEquals(0,rows.getJSONObject(3).getJSONArray("actions").length());
        JSONArray cards=PartySceneBeats.providerChoices(new JSONArray(),narration,true);
        PartySceneBeats.attach(cards,rows,narration);
        assertNotNull(PartySceneBeats.saved(cards,narration));
        assertNull(PartySceneBeats.saved(cards,"Nova cena"));
    }
    @Test public void unresolvedMovementDoesNotTeleportOrAdvanceGroup()throws Exception{
        String narration="Kvothe, você conversa no Salão.\n\nEnquanto isso · Auri · Jardim\nAuri, você caminha em direção ao Jardim.";
        JSONArray opinions=new JSONArray().put(new JSONObject().put("character_id",1).put("scope","parallel").put("location","Jardim"));
        JSONObject p=prior();
        JSONObject after=PartySceneBeats.physical(scene("Salão"),p,party(),batch(),narration,opinions,false);
        assertEquals("Pátio",PartySceneBeats.where(after,"Auri"));
        JSONObject waiting=PartySceneBeats.physical(scene("Salão"),p,party(),batch(),narration,opinions,true);
        assertEquals("Pátio",PartySceneBeats.where(waiting,"Auri"));
        assertEquals("Estrada",PartySceneBeats.where(waiting,"Wilem"));
    }
    @Test public void remoteMovementCannotRelocatePrimaryScene()throws Exception{
        LinkedHashMap<String,String> m=new LinkedHashMap<>();m.put("Auri","Vou até o jardim.");m.put("Kvothe","Converso com Kote.");
        String raw=PartyTurnBatch.build(m);
        JSONObject response=new JSONObject().put("narration","Kvothe, você conversa com Kote.").put("scene_state",scene("Jardim"));
        JSONObject bound=NarrativeTurnKernel.bindProposal(response,scene("Salão"),new JSONObject(),raw,"PLAYER_ACTION",false,false,prior());
        assertEquals("Salão",bound.getJSONObject("scene_state").getString("location"));
    }
    @Test public void oldSyntheticRowsDoNotReappear()throws Exception{
        JSONArray options=new JSONArray().put(new JSONObject().put("table_declarations_v1",new JSONObject().put("scene",SceneActionEvidence.hash("Cena")).put("rows",new JSONArray())));
        assertNull(PartySceneBeats.saved(options,"Cena"));
        JSONArray rows=PartySceneBeats.build(party(),prior(),null,"Cena");
        for(int i=0;i<rows.length();i++)assertEquals("",rows.getJSONObject(i).optString("action"));
    }
}
