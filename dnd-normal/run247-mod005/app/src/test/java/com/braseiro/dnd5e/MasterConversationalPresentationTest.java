package com.braseiro.dnd5e;

import java.util.Arrays;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class MasterConversationalPresentationTest {
    @Test public void oldTechnicalQuestionsNeverAppearInBlueConversation() throws Exception{
        String leaked="O QUE OS COMPANHEIROS ACHAM? Consulte somente personagens presentes e suas informações reveladas. "
            +"RUN189 — COMPANHEIROS COM AGÊNCIA\nELENCO CONTROLÁVEL E FATOS PERCEBIDOS\nFicha registrada: PV 24/24";
        JSONArray raw=new JSONArray().put(new JSONObject().put("question","Qual é a CD?").put("answer","A CD depende da tentativa."))
            .put(new JSONObject().put("question",leaked).put("answer","Os ausentes possivelmente fariam isso.").put("actionable",true))
            .put(new JSONObject().put("question","Posso usar o cajado?").put("answer","Pode tentar.").put("turn_id","real-turn"));
        String original=raw.toString();
        JSONArray visible=MasterConsultationPresentation.visibleHistory(raw);
        assertEquals(2,visible.length());
        assertEquals("Qual é a CD?",visible.getJSONObject(0).getString("question"));
        assertEquals("real-turn",visible.getJSONObject(1).getString("turn_id"));
        assertFalse(visible.toString().contains("RUN189"));
        assertEquals(original,raw.toString());
    }
    @Test public void leakedAnswerIsHiddenButRealQuestionPreserved()throws Exception{
        JSONArray visible=MasterConsultationPresentation.visibleHistory(new JSONArray().put(new JSONObject()
            .put("question","O que eu vejo?").put("answer","PRESENÇA FÍSICA NO INÍCIO DA BATIDA: [Wilem]")));
        assertEquals(1,visible.length());
        assertEquals("O que eu vejo?",visible.getJSONObject(0).getString("question"));
        assertFalse(visible.toString().contains("PRESENÇA FÍSICA"));
    }
    @Test public void summaryModesNeverChangeFullSheet()throws Exception{
        JSONObject hero=new JSONObject().put("name","Auri").put("class_name","Druida").put("level",3).put("hp",24).put("max_hp",24).put("ac",15)
            .put("wis",17).put("spells","Bom Fruto; Fogo Feérico");
        String original=hero.toString();
        assertEquals("",MasterTableSummary.displayDetails(hero,"curated",0));
        assertEquals("",MasterTableSummary.displayDetails(hero,"curated",99));
        String brief=MasterTableSummary.displayDetails(hero,"curated",1);
        assertTrue(brief.contains("PV 24/24"));assertFalse(brief.contains("Bom Fruto"));
        assertTrue(MasterTableSummary.displayDetails(hero,"curated",2).contains("Bom Fruto"));
        assertEquals(original,hero.toString());
    }
    @Test public void companionQuestionIsFictionNotGmHelpAndNeverAdvances(){
        String question=CompanionTableDialogue.REQUEST;
        assertTrue(CompanionTableDialogue.isRequest(question));
        assertTrue(CompanionTableDialogue.isRequest("Wilem: O que os companheiros acham?"));
        assertFalse(CompanionTableDialogue.isRequest("Auri, faça o que disse."));
        JSONObject scene=new JSONObject();
        DndTurnEngine.Request turn=DndTurnEngine.route(question,"PLAYER_ACTION",scene,java.util.Collections.emptyList());
        assertEquals(DndTurnEngine.Route.OBSERVATION,turn.route);assertTrue(turn.frozen);
        assertEquals(DndTurnEngine.Route.GM_HELP,DndTurnEngine.route(question,"GM_HELP",scene,java.util.Collections.emptyList()).route);
    }
    @Test public void directOpinionsSpeakOnlyForPresentAndNonManualHeroes()throws Exception{
        List<JSONObject> heroes=Arrays.asList(new JSONObject().put("id",1).put("name","Wilem").put("hp",32),
            new JSONObject().put("id",2).put("name","Auri").put("hp",24));
        JSONArray modes=new JSONArray().put(new JSONObject().put("character_id",1).put("mode","manual"))
            .put(new JSONObject().put("character_id",2).put("mode","curated"));
        JSONArray opinions=new JSONArray().put(new JSONObject().put("character_id",1).put("speech","Eu prefiro investigar esse ruído."))
            .put(new JSONObject().put("character_id",2).put("speech","Eu posso examinar as folhas que vimos."));
        assertEquals("",CompanionTableDialogue.append("",opinions,heroes,modes,new JSONArray().put("Wilem")));
        String dialogue=CompanionTableDialogue.append("",opinions,heroes,modes,new JSONArray().put("Wilem").put("Auri"));
        assertTrue(dialogue.startsWith("Auri: — Eu posso examinar"));
        assertFalse(dialogue.contains("Wilem:"));assertTrue(dialogue.endsWith("O que vocês fazem?"));
    }
    @Test public void protocolVersionPreservesStructuredSpeech()throws Exception{
        JSONObject response=new JSONObject().put("protocol_version",1).put("narration","Vocês aguardam.")
            .put("companion_opinions",new JSONArray().put(new JSONObject().put("character_id",2).put("speech","Eu sugiro observar antes de agir.")));
        assertEquals(1,MasterProtocolV1.enforce(response).getJSONArray("companion_opinions").length());
    }
    @Test public void frozenCompanionRequestCannotCarryWorldUpdates()throws Exception{
        JSONObject envelope=new JSONObject().put("narration","Eles discutem.")
            .put("state_updates",new JSONArray().put(new JSONObject().put("hp",0)))
            .put("scene_state",new JSONObject().put("clock_hour",12))
            .put("companion_proposals",new JSONArray().put(new JSONObject().put("character_id",2).put("action","Avançar")))
            .put("companion_opinions",new JSONArray().put(new JSONObject().put("character_id",2).put("speech","Eu sugiro observar antes de agir.")));
        JSONObject safe=BraseiroNarrativeDirector.freezeEnvelope(envelope,CompanionTableDialogue.REQUEST,"PLAYER_ACTION");
        assertEquals(0,safe.getJSONArray("state_updates").length());
        assertEquals(0,safe.getJSONObject("scene_state").length());
        assertEquals(0,safe.getJSONArray("companion_proposals").length());
        assertEquals(1,safe.getJSONArray("companion_opinions").length());
        assertTrue(safe.optBoolean("_non_advancing"));
    }
}
