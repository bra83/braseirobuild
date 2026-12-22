package com.braseiro.dnd5e;

import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PartyActionOwnershipRegressionTest {
    private JSONObject hero(long id,String name)throws Exception{
        return new JSONObject().put("id",id).put("name",name).put("active",1).put("hp",20);
    }
    private List<JSONObject> heroes()throws Exception{
        return Arrays.asList(hero(1,"Auri"),hero(2,"Simmon"),hero(3,"Wilem"));
    }
    private JSONObject cast()throws Exception{
        return new JSONObject().put("location","Pousada")
            .put("heroes",new JSONArray().put("Auri").put("Simmon").put("Wilem"))
            .put("activities",new JSONObject().put("Auri","Conversar com Wilem sobre as ervas.")
                .put("Simmon","Conversar com Kote sobre as rotas.")
                .put("Wilem","Organizar os utensílios e responder a Auri sobre as provisões."))
            .put("away_locations",new JSONObject());
    }
    private static final String STORY="Simmon, você conversa com Kote sobre as rotas da região.\n\nWilem, você organiza as provisões com Auri. Auri: — Wilem, vamos cuidar das ervas.\n\nO que vocês fazem?";
    private JSONObject op(long id,JSONArray actions)throws Exception{
        return new JSONObject().put("character_id",id).put("location","Pousada").put("scope","local").put("actions",actions);
    }
    @Test public void sixDistinctChoicesSurviveForOneHeroAndOnlyHisPrefixIsRemoved()throws Exception{
        JSONArray a=new JSONArray().put("Wilem: Conversar com Auri sobre as provisões.")
            .put("Wilem: Separar os ingredientes sensíveis à umidade.")
            .put("Pedir um pano seco para proteger as ervas.")
            .put("Ajudar Auri com a conservação.")
            .put("Avaliar quanto alimento resta.")
            .put("Combinar com Auri a preparação da refeição.")
            .put("Simmon: Continuar a conversa com Kote.")
            .put("Propor uma pausa para comer.");
        JSONArray rows=PartySceneBeats.build(heroes(),cast(),new JSONArray().put(op(3,a)),STORY);
        JSONArray choices=PartySceneBeats.opinion(rows,3).getJSONArray("actions");
        assertEquals(6,choices.length());
        assertEquals("Conversar com Auri sobre as provisões.",choices.getString(0));
        assertFalse(choices.toString().contains("Kote"));
        assertFalse(choices.toString().contains("Wilem:"));
    }
    @Test public void aSharedRoomDoesNotMakeEveryHeroPartOfTheSameConversation()throws Exception{
        JSONArray rows=PartySceneBeats.build(heroes(),cast(),new JSONArray()
            .put(op(3,new JSONArray().put("Continuar a conversa com Kote.").put("Aproximar-me de Kote para iniciar uma conversa.").put("Simmon: Perguntar a Kote sobre o caminho.")))
            .put(op(2,new JSONArray().put("Continuar a conversa com Kote."))),STORY);
        assertEquals(1,PartySceneBeats.opinion(rows,3).getJSONArray("actions").length());
        assertEquals("Aproximar-me de Kote para iniciar uma conversa.",PartySceneBeats.opinion(rows,3).getJSONArray("actions").getString(0));
        assertEquals("Continuar a conversa com Kote.",PartySceneBeats.opinion(rows,2).getJSONArray("actions").getString(0));
        assertFalse(PartyActionOwnership.continuationAllowed("Continuar conversando com Kote.","Observa Simmon conversar com Kote."));
    }
    @Test public void oldUnownedConversationCanOnlyBeRecoveredByItsUniqueActor()throws Exception{
        JSONArray source=new JSONArray().put(new JSONObject().put("label","Continuar a conversa com Kote").put("action","Continuo a conversa com Kote."))
            .put(new JSONObject().put("label","Ajudar Wilem com as provisões").put("action","Ajudo Wilem com as provisões."));
        JSONArray options=PartySceneBeats.providerChoices(source,STORY,true);
        JSONArray rows=PartySceneBeats.displayRows(heroes(),cast(),options,STORY);
        assertEquals(1,PartySceneBeats.opinion(rows,2).getJSONArray("actions").length());
        assertEquals(0,PartySceneBeats.opinion(rows,3).getJSONArray("actions").length());
        assertEquals(0,PartySceneBeats.opinion(rows,1).getJSONArray("actions").length());
        assertEquals(1,PartySceneBeats.visibleSceneChoices(options,heroes()).length()); // wait only
        JSONObject ambiguous=cast();ambiguous.getJSONObject("activities").put("Wilem","Conversar com Kote.");
        assertEquals(0,PartySceneBeats.opinion(PartySceneBeats.displayRows(heroes(),ambiguous,options,STORY),2).getJSONArray("actions").length());
    }
    @Test public void explicitCollectiveIntentIsNotAnIndividualShortcut()throws Exception{
        JSONObject all=new JSONObject().put("scope","group").put("action","O grupo decide permanecer na pousada.");
        JSONObject wrong=new JSONObject().put("scope","group").put("action","Continuar a conversa com Kote.");
        assertTrue(PartyActionOwnership.group(all,heroes()));
        assertFalse(PartyActionOwnership.group(wrong,heroes()));
        assertFalse(PartyActionOwnership.group(new JSONObject().put("action","O grupo permanece na pousada."),heroes()));
    }
    @Test public void savedRowsAreRevalidatedAndDoublePrefixesDoNotReachGemini()throws Exception{
        JSONArray rows=PartySceneBeats.build(heroes(),cast(),null,STORY);
        JSONObject w=PartySceneBeats.opinion(rows,3);
        w.put("actions",new JSONArray().put("Wilem: Continuar a conversa com Kote.").put("Wilem: Conversar com Auri sobre as ervas."));
        JSONArray options=PartySceneBeats.providerChoices(null,STORY,true);
        PartySceneBeats.attach(options,rows,STORY);
        JSONArray visible=PartySceneBeats.displayRows(heroes(),cast(),options,STORY);
        assertEquals("Conversar com Auri sobre as ervas.",PartySceneBeats.opinion(visible,3).getJSONArray("actions").getString(0));
        assertEquals(1,PartySceneBeats.opinion(visible,3).getJSONArray("actions").length());
        LinkedHashMap<String,String> declarations=new LinkedHashMap<>();
        declarations.put("Wilem","Wilem: Wilem: Conversar com Auri.");
        declarations.put("Simmon","Simmon: Falar com Kote.");
        String batch=PartyTurnBatch.build(declarations);
        assertEquals("Conversar com Auri.",PartyTurnBatch.parse(batch).get("Wilem"));
        assertEquals("Falar com Kote.",PartyTurnBatch.parse(batch).get("Simmon"));
        assertTrue(PartyActionOwnership.actionFor("Simmon: Conversar com Kote.","Wilem",heroes()).isEmpty());
    }
    @Test public void promptRequestsVarietyWithoutForcingFiller(){
        String p=TableNarrativeDirector.instruction(false,true);
        assertTrue(p.contains("quatro a seis alternativas"));
        assertTrue(p.contains("scope=group"));
        assertTrue(p.contains("interlocutores"));
        assertTrue(p.contains("sem prefixo de nome"));
    }
}
