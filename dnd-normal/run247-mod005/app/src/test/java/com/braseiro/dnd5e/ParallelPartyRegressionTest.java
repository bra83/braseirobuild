package com.braseiro.dnd5e;
import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ParallelPartyRegressionTest {
    private List<JSONObject> roster()throws Exception{
        List<JSONObject> rows=new ArrayList<>();
        String[] names={"Auri","Kvothe","Simmon","Wilem"},roles={"Druida","Mago","Monge","Bárbaro"};
        for(int i=0;i<4;i++)rows.add(new JSONObject().put("name",names[i]).put("id",i+1).put("hp",20).put("active",1).put("class_name",roles[i]));
        return rows;
    }
    private JSONObject room()throws Exception{return new JSONObject().put("location","Pousada Marco do Percurso").put("hex_id","DO40");}
    private JSONObject field()throws Exception{return new JSONObject().put("location","Arredores").put("hex_id","DO40");}
    private JSONObject split()throws Exception{
        JSONArray names=ScenePhysicalCast.heroes(roster());
        JSONObject before=ScenePhysicalCast.resolve(room(),null,names,"","Vocês estão no salão.");
        return ScenePhysicalCast.resolve(field(),before,names,"Wilem: Vou colher ervas sozinho.","Wilem, você examina a estrada.");
    }
    @Test public void oneModelLineStillGivesEveryActiveHeroAnEditableAction()throws Exception{
        JSONObject physical=split();
        assertEquals(1,physical.getJSONArray("heroes").length());
        JSONArray suggestions=new JSONArray().put(new JSONObject().put("character_id",1).put("scope","parallel").put("action","Escuto os sons do pátio."));
        JSONArray rows=PartySceneBeats.build(roster(),physical,suggestions,"Wilem, você examina a estrada.");
        assertEquals(4,rows.length());
        Set<String> actions=new HashSet<>();
        for(int i=0;i<4;i++){
            JSONObject row=rows.getJSONObject(i);
            assertEquals(i==3,row.getBoolean("local"));
            if(i<3)assertEquals("Pousada Marco do Percurso",row.getString("location"));
            if(i==0)assertTrue(actions.add(row.getString("action")));
            else assertEquals("",row.getString("action"));
        }
        assertEquals("Escuto os sons do pátio.",rows.getJSONObject(0).getString("action"));
        JSONArray stored=new JSONArray().put(new JSONObject());
        PartySceneBeats.attach(stored,rows,"Cena confirmada.");
        assertEquals(4,PartySceneBeats.saved(new JSONArray(stored.toString()),"Cena confirmada.").length());
        assertNull(PartySceneBeats.saved(stored,"Outra cena."));
    }
    @Test public void separatePerspectivesDoNotGrantPresenceOrManualSpeech()throws Exception{
        JSONObject physical=split();
        JSONArray opinions=new JSONArray(),controls=new JSONArray();
        for(int i=1;i<=3;i++){
            controls.put(new JSONObject().put("character_id",i).put("mode",i==2?"manual":"curated"));
            opinions.put(new JSONObject().put("character_id",i).put("scope","parallel")
                .put("speech",i==1?"Posso observar a janela.":i==2?"Eu já decidi por você.":"Prefiro guardar a entrada."));
        }
        String story=CompanionTableDialogue.compose("Wilem, você observa a trilha.\n\nO que vocês fazem?",opinions,roster(),controls,physical.getJSONArray("heroes"),false,physical.getJSONObject("away_locations"));
        assertTrue(story,story.contains("Enquanto isso · Auri"));
        assertTrue(story,story.contains("Enquanto isso · Simmon"));
        assertFalse(story,story.contains("decidi por você"));
        assertTrue(story.endsWith("O que vocês fazem?"));
        JSONObject after=ScenePhysicalCast.resolve(field(),physical,ScenePhysicalCast.heroes(roster()),"Wilem: examino a trilha.",story);
        assertEquals("[\"Wilem\"]",after.getJSONArray("heroes").toString());
        JSONObject other=ScenePhysicalCast.resolve(room(),after,ScenePhysicalCast.heroes(roster()),"Simmon: Vigio a entrada.","Simmon, você observa o salão.");
        assertEquals(3,other.getJSONArray("heroes").length());
        assertFalse(SceneSessionContinuity.containsName(other.getJSONArray("heroes"),"Wilem"));
    }
    @Test public void returnFromScreenshotReunitesPartyAndGenericButtonsDoNotCrowdItOut()throws Exception{
        String t="Wilem, você cruza de volta o limiar da Pousada Marco do Percurso. Auri e Simmon erguem os olhos da mesa onde conversavam, enquanto Kvothe ajusta a posição.";
        JSONObject reunited=ScenePhysicalCast.resolve(room(),split(),ScenePhysicalCast.heroes(roster()),"Wilem: Volto à pousada.",t);
        assertEquals(4,reunited.getJSONArray("heroes").length());
        JSONArray cards=new JSONArray().put(new JSONObject().put("label","OBSERVAR • OBSERVAR AURI").put("action","Observo Auri."))
            .put(new JSONObject().put("label","AGIR • FALAR COM AURI").put("action","Dirijo-me a Auri."))
            .put(new JSONObject().put("label","Explorar o balcão").put("action","Aproximo-me do balcão."));
        assertEquals(0,PartySceneBeats.visibleSceneChoices(cards,roster()).length());
        JSONArray vetted=PartySceneBeats.providerChoices(new JSONArray().put(new JSONObject().put("label","Aproximar do balcão").put("action","Aproximo-me do balcão.")),"O balcão está diante de vocês.",true);
        assertEquals(1,PartySceneBeats.visibleSceneChoices(vetted,roster()).length());
        // Only an explicitly collective declaration is safe in the general menu.
        JSONArray collective=PartySceneBeats.providerChoices(new JSONArray().put(new JSONObject()
            .put("scope","group").put("label","Aproximarem-se juntos").put("action","O grupo se aproxima do balcão.")),
            "O balcão está diante de vocês.",true);
        assertEquals(2,PartySceneBeats.visibleSceneChoices(collective,roster()).length());
    }
}
