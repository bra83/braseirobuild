package com.braseiro.dnd5e;

import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class PartySuggestionRefreshTest {
    private static final String PLACE="Pousada Marco do Percurso";
    private static final String STORY="Auri e Wilem protegem provisões no salão da pousada. Kvothe conversa com Simmon sobre a chuva. Kote está no balcão.";
    private static List<JSONObject> party()throws Exception{
        List<JSONObject> list=new ArrayList<>();
        String[] names={"Auri","Kvothe","Simmon","Wilem"};
        for(int i=0;i<names.length;i++)list.add(new JSONObject().put("id",i+1).put("name",names[i]).put("hp",20).put("active",1));
        return list;
    }
    private static JSONObject cast()throws Exception{
        return new JSONObject().put("location",PLACE).put("heroes",new JSONArray().put("Auri").put("Kvothe").put("Simmon").put("Wilem"))
            .put("npcs",new JSONArray().put("Kote")).put("activities",new JSONObject().put("Wilem","Conversando com Auri.").put("Simmon","Conversando com Kvothe."));
    }
    private static JSONObject row(int id,String where,String... choices)throws Exception{
        JSONArray a=new JSONArray();for(String choice:choices)a.put(new JSONObject().put("action",choice).put("reference_kind","none"));
        return new JSONObject().put("character_id",id).put("scope","local").put("location",where).put("actions",a);
    }
    @Test public void screenshotWithoutChoicesRecoversAllFourWithoutExecutingATurn()throws Exception{
        List<JSONObject> heroes=party();JSONObject cast=cast();String snapshot=cast.toString(),sheets=heroes.toString();
        JSONArray empty=PartySceneBeats.providerChoices(new JSONArray(),STORY,false);
        JSONArray rows=PartySceneBeats.displayRows(heroes,cast,empty,STORY);
        assertTrue(PartySuggestionRefresh.missing(rows));
        JSONArray perspectives=new JSONObject(PartySuggestionRefresh.prompt(heroes,cast,rows,STORY)).getJSONArray("perspectives");
        assertEquals(4,perspectives.length());assertEquals(PLACE,perspectives.getJSONObject(2).getString("location"));
        JSONArray reply=new JSONArray()
            .put(row(1,PLACE,"Pergunto a Wilem quais ervas precisam ficar secas.","Peço a Kote um espaço seco para guardar as provisões.","Proponho separar os ingredientes mais frágeis."))
            .put(row(2,PLACE,"Pergunto a Kote sobre as rotas para Yartar.","Sugiro aguardar uma trégua da chuva antes de partir.","Peço a Simmon que avalie o risco da estrada."))
            .put(row(3,PLACE,"Pergunto a Kvothe qual rota ele prefere.","Consulto Kote sobre abrigo durante a tempestade.","Sugiro combinar um sinal de alerta para a viagem."))
            .put(row(4,PLACE,"Pergunto a Auri quais ingredientes conservar primeiro.","Proponho repartir as provisões entre as mochilas.","Peço a Kote licença para secar o equipamento."));
        JSONArray merged=PartySceneBeats.mergeRefresh(heroes,cast,empty,reply,STORY);
        JSONArray shown=PartySceneBeats.displayRows(heroes,cast,merged,STORY);
        assertEquals(4,shown.length());assertFalse(PartySuggestionRefresh.missing(shown));
        for(int i=1;i<=4;i++)assertEquals(3,PartySuggestionRefresh.count(PartySceneBeats.opinion(shown,i)));
        JSONArray persisted=new JSONArray(merged.toString());
        assertFalse(PartySuggestionRefresh.missing(PartySceneBeats.displayRows(heroes,cast,persisted,STORY)));
        assertTrue(PartySuggestionRefresh.missing(PartySceneBeats.displayRows(heroes,cast,persisted,"Outra cena.")));
        assertEquals(snapshot,cast.toString());assertEquals(sheets,heroes.toString());
    }
    @Test public void retainsValidOptionsAndRejectsWrongActorOrLocation()throws Exception{
        List<JSONObject> heroes=party();JSONObject cast=cast();
        JSONArray base=PartySceneBeats.providerChoices(new JSONArray(),STORY,false);
        PartySceneBeats.attach(base,PartySceneBeats.build(heroes,cast,new JSONArray()
            .put(row(4,PLACE,"Pergunto a Auri sobre as ervas.")),STORY),STORY);
        JSONArray out=PartySceneBeats.mergeRefresh(heroes,cast,base,new JSONArray()
            .put(row(4,PLACE,"Continuo conversando com Kote.","Auri: Pergunto a Kote sobre o clima.","Proponho proteger a comida."))
            .put(row(1,"Jardim","Procuro ervas entre os arbustos.")),STORY);
        JSONArray shown=PartySceneBeats.displayRows(heroes,cast,out,STORY);
        assertEquals(0,PartySuggestionRefresh.count(PartySceneBeats.opinion(shown,1)));
        JSONObject w=PartySceneBeats.opinion(shown,4);
        assertEquals(2,PartySuggestionRefresh.count(w));
        assertEquals("Pergunto a Auri sobre as ervas.",w.getJSONArray("actions").getString(0));
        assertEquals("Proponho proteger a comida.",w.getJSONArray("actions").getString(1));
    }
    @Test public void parallelPerspectiveDoesNotReceiveForegroundNpcOrStory()throws Exception{
        List<JSONObject> heroes=party();JSONObject cast=cast();
        cast.put("heroes",new JSONArray().put("Auri").put("Kvothe").put("Wilem"))
            .put("away_locations",new JSONObject().put("Simmon","Quarto superior"));
        JSONArray rows=PartySceneBeats.build(heroes,cast,null,STORY);
        JSONArray input=new JSONObject(PartySuggestionRefresh.prompt(heroes,cast,rows,STORY)).getJSONArray("perspectives");
        JSONObject simmon=PartySceneBeats.opinion(input,3);
        assertEquals("parallel",simmon.getString("scope"));assertEquals("Quarto superior",simmon.getString("location"));
        assertFalse(simmon.has("present_npcs"));assertEquals("",simmon.getString("visible_scene"));
    }
    @Test public void creativeFormSuggestionUsesActualAvailableResource()throws Exception{
        List<JSONObject> heroes=party();
        JSONObject resource=new JSONObject().put("current",1).put("max",2).put("label","Forma Selvagem");
        heroes.get(0).put("sheet_json",new JSONObject().put("wild_shape_forms","Gato, Urso Pardo")
            .put("class_resources",new JSONObject().put("wild_shape",resource)));
        JSONObject cast=cast();
        JSONArray empty=PartySceneBeats.providerChoices(new JSONArray(),STORY,false);
        JSONObject candidate=new JSONObject().put("character_id",1).put("location",PLACE).put("scope","local")
            .put("actions",new JSONArray().put(new JSONObject()
                .put("action","Tento usar Forma Selvagem para virar um gato e circular discretamente pelo salão.")
                .put("reference_kind","feature").put("reference_name","wild_shape")));
        JSONArray response=new JSONArray().put(candidate);
        JSONArray rows=PartySceneBeats.displayRows(heroes,cast,PartySceneBeats.mergeRefresh(heroes,cast,empty,response,STORY),STORY);
        assertEquals(1,PartySuggestionRefresh.count(PartySceneBeats.opinion(rows,1)));
        assertTrue(PartySuggestionRefresh.prompt(heroes,cast,rows,STORY).contains("Gato"));
        assertEquals(1,resource.getInt("current"));
        resource.put("current",0);
        rows=PartySceneBeats.displayRows(heroes,cast,PartySceneBeats.mergeRefresh(heroes,cast,empty,response,STORY),STORY);
        assertEquals(0,PartySuggestionRefresh.count(PartySceneBeats.opinion(rows,1)));
    }

}
