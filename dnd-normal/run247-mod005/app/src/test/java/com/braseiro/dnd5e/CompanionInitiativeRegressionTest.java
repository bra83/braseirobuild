package com.braseiro.dnd5e;

import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class CompanionInitiativeRegressionTest {
    private JSONObject hero(long id,String name)throws Exception{return new JSONObject().put("id",id).put("name",name).put("active",1).put("hp",20);}
    private JSONObject auri(int current)throws Exception{
        return hero(1,"Auri").put("class_name","Druida").put("class_features","Forma Selvagem; Círculo da Lua")
            .put("spells","Truques: Orientação; Preparadas: Passos sem Pegadas; Bom Fruto")
            .put("skills","Natureza +2; Sobrevivência +5")
            .put("sheet_json",new JSONObject().put("class_resources",new JSONObject()
                .put("wild_shape",new JSONObject().put("current",current).put("max",2)))
                .put("wild_shape_forms",new JSONArray().put("Gato")).toString());
    }
    private JSONObject cast(String... names)throws Exception{
        JSONArray here=new JSONArray();for(String n:names)here.put(n);
        return new JSONObject().put("location","Pousada").put("heroes",here).put("away_locations",new JSONObject());
    }
    private JSONObject proposal(String action,String type,String ref)throws Exception{
        return new JSONObject().put("action",action).put("reference_kind",type).put("reference_name",ref)
            .put("reason","O vigia está junto da entrada.").put("cost_risk","Um uso de Forma Selvagem; requer aprovação.");
    }
    @Test public void abilityCatalogIsSeparateFromClippedDisplayAndUsesActualResources()throws Exception{
        JSONObject h=auri(2);
        JSONObject context=CompanionCapabilities.project(h);
        assertTrue(context.getString("class_features").contains("Círculo da Lua"));
        assertTrue(context.getString("wild_shape_forms").contains("Gato"));
        assertTrue(context.getString("spells").contains("Passos sem Pegadas"));
        assertEquals(2,context.getJSONObject("resources").getJSONObject("wild_shape").getInt("current"));
        assertTrue(CompanionCapabilities.referenceAllowed(h,proposal("Assumo forma de gato.","feature","Forma Selvagem")));
        assertFalse(CompanionCapabilities.referenceAllowed(auri(0),proposal("Assumo forma de gato.","feature","Forma Selvagem")));
        assertFalse(CompanionCapabilities.referenceAllowed(h,proposal("Conjuro Invisibilidade.","spell","Invisibilidade")));
        assertTrue(CompanionCapabilities.referenceAllowed(h,proposal("Conjuro Passos sem Pegadas.","spell","Passos sem Pegadas")));
    }
    @Test public void structuredSuggestionRemainsSelectableWithItsReasonCostAndCapability()throws Exception{
        JSONObject h=auri(2);
        String narrative="Auri, você vê o vigia junto da entrada.\nAuri: — Posso tentar me transformar em gato para observar o vigia.\n\nO que vocês fazem?";
        JSONArray opinions=new JSONArray().put(new JSONObject().put("character_id",1).put("scope","local").put("location","Pousada")
            .put("actions",new JSONArray().put(proposal("Assumo forma de gato para observar o vigia.","feature","Forma Selvagem"))));
        JSONArray rows=PartySceneBeats.build(Arrays.asList(h),cast("Auri"),opinions,narrative);
        JSONObject row=rows.getJSONObject(0),detail=row.getJSONArray("suggestions").getJSONObject(0);
        assertEquals("Assumo forma de gato para observar o vigia.",row.getJSONArray("actions").getString(0));
        assertEquals("Forma Selvagem",detail.getString("reference_name"));
        assertTrue(detail.getString("reason").contains("vigia"));assertTrue(detail.getString("cost_risk").contains("aprovação"));
        JSONArray options=PartySceneBeats.providerChoices(new JSONArray(),narrative,true);
        PartySceneBeats.attach(options,rows,narrative);
        assertEquals(detail.toString(),PartySceneBeats.saved(new JSONArray(options.toString()),narrative)
                .getJSONObject(0).getJSONArray("suggestions").getJSONObject(0).toString());
    }
    @Test public void dialogueAlreadySpokenOnAnotherTopicDoesNotSuppressNewInitiative()throws Exception{
        String narrative="Auri: — Que chuva fria.\nO vigia permanece junto da entrada.\n\nO que vocês fazem?";
        JSONObject h=auri(2),p=new JSONObject().put("character_id",1).put("speech","Posso assumir forma de gato e observar o vigia.")
            .put("reference_kind","feature").put("reference_name","Forma Selvagem");
        JSONArray ctl=new JSONArray().put(new JSONObject().put("character_id",1).put("mode","curated"));
        String composed=CompanionTableDialogue.append(narrative,new JSONArray().put(p),Arrays.asList(h),ctl,new JSONArray().put("Auri"));
        assertTrue(composed.contains("Que chuva fria"));assertTrue(composed.contains("Posso assumir forma de gato"));
        assertTrue(composed.endsWith("O que vocês fazem?"));
        assertEquals(narrative,CompanionTableDialogue.append(narrative,new JSONArray().put(p),Arrays.asList(auri(0)),ctl,new JSONArray().put("Auri")));
    }
    @Test public void actualSpokenProposalCanBeSelectedEvenWhenModelOmitsActionField()throws Exception{
        String narrative="Auri, você nota o vigia.\nAuri: — Posso observar o vigia usando Forma Selvagem.\n\nO que vocês fazem?";
        JSONArray rows=PartySceneBeats.build(Arrays.asList(auri(2)),cast("Auri"),null,narrative);
        assertEquals(1,rows.getJSONObject(0).getJSONArray("actions").length());
        assertTrue(rows.getJSONObject(0).getJSONArray("suggestions").getJSONObject(0).getString("label").contains("Posso observar"));
        JSONArray depleted=PartySceneBeats.build(Arrays.asList(auri(0)),cast("Auri"),null,narrative);
        assertEquals(0,depleted.getJSONObject(0).getJSONArray("actions").length());
        JSONArray none=PartySceneBeats.build(Arrays.asList(auri(2)),cast("Auri"),null,"Auri, você está diante da porta.");
        assertEquals(0,none.getJSONObject(0).getJSONArray("actions").length());
    }
    @Test public void pendingChecksDoNotRejectIndependentOrdinaryAction()throws Exception{
        LinkedHashMap<String,String> actions=new LinkedHashMap<>();
        actions.put("Auri","Escuto se alguém está vigiando a entrada.");actions.put("Simmon","Converso com Kote.");actions.put("Wilem","Examino a tigela.");
        String batch=PartyTurnBatch.build(actions);
        JSONObject env=new JSONObject().put("protocol_version",1)
            .put("narration","Auri, você para para escutar. Ainda não sabe se alguém vigia a entrada.\n\nSimmon, você encontra um banco e Kote lhe responde.\n\nWilem, você olha a tigela.\n\nAuri, role Percepção.")
            .put("pending_test",new JSONObject().put("required",true).put("character","Auri").put("type","ability").put("ability","Sabedoria").put("skill","Percepção").put("dc",15));
        assertFalse(DndActionCheckPolicy.missingRequiredResolution(batch,env,false));
        assertTrue(MasterTestRequestGuard.isPreparedPendingCheck(env,batch));
        env.put("narration","Auri, você confirma que ninguém está vigiando.\n\nSimmon, você conversa com Kote.");
        assertTrue(DndActionCheckPolicy.missingRequiredResolution(batch,env,false));
        env.remove("pending_test");assertTrue(DndActionCheckPolicy.missingRequiredResolution(batch,env,false));
    }
    @Test public void normalDirectionRequestsIdeasNotNewCuratedTransactions(){
        String p=TableNarrativeDirector.instruction(false,true);
        assertTrue(p.contains("INICIATIVA TÁTICA DOS PERSONAGENS"));
        assertTrue(p.contains("cost_risk"));
        assertTrue(p.contains("não companion_proposals"));
        assertTrue(p.contains("ação selecionável correspondente"));
    }
}
