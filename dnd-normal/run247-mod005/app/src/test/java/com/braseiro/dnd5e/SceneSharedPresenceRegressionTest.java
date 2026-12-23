package com.braseiro.dnd5e;

import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class SceneSharedPresenceRegressionTest {
    private static final String PLACE="Pousada Marco do Percurso";
    private static final String STORY="Kvothe, você se vira para Simmon, que observa a chuva. Wilem conversa com Auri perto do caldeirão.";
    private List<JSONObject> roster()throws Exception{
        List<JSONObject> list=new ArrayList<>();
        String[] names={"Auri","Kvothe","Simmon","Wilem"};
        for(int i=0;i<names.length;i++)list.add(new JSONObject().put("id",i+1).put("name",names[i]).put("active",1).put("hp",20));
        return list;
    }
    private JSONObject scene()throws Exception{return new JSONObject().put("location",PLACE).put("hex_id","DO40");}
    private JSONObject bad(String where)throws Exception{
        return new JSONObject().put("location",PLACE).put("hex_id","DO40").put("focused",true).put("parallel_context_v2",true)
            .put("heroes",new JSONArray().put("Auri").put("Kvothe").put("Wilem"))
            .put("npcs",new JSONArray()).put("away_locations",new JSONObject().put("Simmon",where))
            .put("activities",new JSONObject().put("Simmon","Conversando com Kvothe."))
            .put("story_hash",SceneActionEvidence.hash(STORY));
    }
    @Test public void screenshotSamePlaceRepairsHeaderAndRetainsActivity()throws Exception{
        JSONObject legacy=bad(PLACE);
        JSONObject fixed=ScenePhysicalCast.forDisplay(scene(),legacy,ScenePhysicalCast.heroes(roster()),"",STORY);
        assertEquals(4,fixed.getJSONArray("heroes").length());
        assertTrue(SceneSessionContinuity.containsName(fixed.getJSONArray("heroes"),"Simmon"));
        assertFalse(fixed.getBoolean("focused"));
        assertEquals("Conversando com Kvothe.",fixed.getJSONObject("activities").getString("Simmon"));
        assertFalse(fixed.getJSONObject("away_locations").has("Simmon"));
        assertEquals(3,legacy.getJSONArray("heroes").length());
    }
    @Test public void actuallySeparatedHeroStaysAwayEvenInSameHex()throws Exception{
        JSONObject fixed=ScenePhysicalCast.forDisplay(scene(),bad("Quarto superior"),ScenePhysicalCast.heroes(roster()),"",STORY);
        assertEquals(3,fixed.getJSONArray("heroes").length());
        assertEquals("Quarto superior",PartySceneBeats.where(fixed,"Simmon"));
    }
    @Test public void modelScopeCannotHideSamePlaceSuggestions()throws Exception{
        JSONObject cast=ScenePhysicalCast.reconcileSharedLocation(bad(PLACE),ScenePhysicalCast.heroes(roster()));
        JSONArray proposals=new JSONArray().put(new JSONObject().put("character_id",3)
            .put("scope","parallel").put("location",PLACE).put("actions",new JSONArray()
                .put(new JSONObject().put("action","Observo a chuva.").put("reference_kind","none").put("reference_name","Nenhum"))
                .put(new JSONObject().put("action","Pergunto a Kvothe sobre a viagem."))));
        JSONArray rows=PartySceneBeats.build(roster(),cast,proposals,STORY);
        JSONObject simmon=PartySceneBeats.opinion(rows,3);
        assertTrue(simmon.getBoolean("local"));assertEquals(2,simmon.getJSONArray("actions").length());
        assertEquals("local",PartySceneBeats.opinion(PartySceneBeats.scopedOpinions(proposals,roster(),cast),3).getString("scope"));
    }
    @Test public void presentationCleanupPreservesValidTicketButNotUnrelatedScene()throws Exception{
        JSONObject cast=ScenePhysicalCast.reconcileSharedLocation(bad(PLACE),ScenePhysicalCast.heroes(roster()));
        JSONArray rows=PartySceneBeats.build(roster(),cast,new JSONArray().put(new JSONObject()
            .put("character_id",3).put("location",PLACE).put("scope","local").put("action","Observo a chuva.")),STORY);
        JSONObject simmon=PartySceneBeats.opinion(rows,3);
        assertEquals(1,simmon.getJSONArray("actions").length());
        simmon.put("local",false); // otherwise valid legacy row
        JSONArray options=PartySceneBeats.providerChoices(new JSONArray(),STORY,true);
        PartySceneBeats.attach(options,rows,STORY);
        String display=STORY.replace("caldeirão","caldeirão de ferro");
        JSONArray restored=PartySceneBeats.restoreChoices(options,STORY,display,true);
        JSONObject shown=PartySceneBeats.opinion(PartySceneBeats.displayRows(roster(),cast,restored,display),3);
        assertTrue(shown.getBoolean("local"));assertEquals(1,shown.getJSONArray("actions").length());
        assertNull(PartySceneBeats.saved(PartySceneBeats.restoreChoices(options,"Outra cena",display,true),display));
        assertNull(PartySceneBeats.saved(PartySceneBeats.restoreChoices(options,STORY,display,false),display));
    }
}
