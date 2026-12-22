package com.braseiro.dnd5e;

import java.util.Arrays;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class CompanionTableDialogueTest {
    private static JSONObject h(long id,String name,int hp)throws Exception{
        return new JSONObject().put("id",id).put("name",name).put("hp",hp).put("active",1);
    }
    private static JSONObject ctl(long id,String mode)throws Exception{
        return new JSONObject().put("character_id",id).put("mode",mode);
    }
    private static JSONObject opinion(long id,String speech)throws Exception{
        return new JSONObject().put("character_id",id).put("speech",speech);
    }
    private static List<JSONObject> party()throws Exception{
        return Arrays.asList(h(1,"Kvothe",20),h(2,"Auri",25),h(3,"Wilem",30),h(4,"Simmon",0));
    }
    private static JSONArray controls()throws Exception{
        return new JSONArray().put(ctl(1,"manual")).put(ctl(2,"companion")).put(ctl(3,"curated")).put(ctl(4,"companion"));
    }
    private static final String NARRATION="Vocês veem a inscrição na pedra.\n\nO que vocês fazem?";

    @Test public void distinctCompanionsSpeakBeforeTheDecisionAndNothingIsMutated()throws Exception{
        JSONArray proposals=new JSONArray().put(opinion(2,"Eu sugiro observar a inscrição antes de tocá-la.")).put(opinion(3,"Prefiro guardar a entrada para evitar surpresas."));
        String before=proposals.toString();
        String result=CompanionTableDialogue.append(NARRATION,proposals,party(),controls(),new JSONArray().put("Kvothe").put("Auri").put("Willem"));
        assertTrue(result.contains("Auri: — Eu sugiro"));
        assertTrue(result.contains("Wilem: — Prefiro"));
        assertTrue(result.endsWith("O que vocês fazem?"));
        assertEquals(before,proposals.toString());
    }

    @Test public void refusesManualAbsentUnknownAndUnconsciousSpeakers()throws Exception{
        JSONArray proposals=new JSONArray().put(opinion(1,"Eu decido seguir para o norte.")).put(opinion(2,"Eu conheço este caminho."))
                .put(opinion(3,"Posso proteger vocês na passagem.")).put(opinion(4,"Eu sugiro olhar o chão.")).put(opinion(99,"Eu não pertenço a este grupo."));
        String result=CompanionTableDialogue.append(NARRATION,proposals,party(),controls(),new JSONArray().put("Kvothe").put("Wilem").put("Simmon"));
        assertFalse(result.contains("Kvothe:"));
        assertFalse(result.contains("Auri:"));
        assertFalse(result.contains("Simmon:"));
        assertFalse(result.contains("não pertenço"));
        assertTrue(result.contains("Wilem: — Posso"));
    }

    @Test public void duplicatesAndStructuredInstructionLeaksAreDiscarded()throws Exception{
        String narrative="Vocês veem a pedra.\nAuri: — Eu prefiro examiná-la.\n\nO que vocês fazem?";
        JSONArray proposals=new JSONArray().put(opinion(2,"Eu prefiro examiná-la.")).put(opinion(3,"{state_updates: consumo de recurso}"));
        assertEquals(narrative,CompanionTableDialogue.append(narrative,proposals,party(),controls(),new JSONArray().put("Auri").put("Wilem")));
    }

    @Test public void oneOpinionPerCompanionAndNoModelAuthorityOverRoster()throws Exception{
        JSONArray proposals=new JSONArray().put(opinion(2,"Eu sugiro olhar a parede.").put("name","Outro herói"))
            .put(opinion(2,"Eu sugiro examinar também a janela.")).put(opinion(1,"Eu falo pelo jogador.").put("mode","companion"));
        String result=CompanionTableDialogue.append(NARRATION,proposals,party(),controls(),new JSONArray().put("Kvothe").put("Auri"));
        assertTrue(result.contains("Auri: — Eu sugiro olhar a parede."));
        assertFalse(result.contains("Outro herói"));
        assertFalse(result.contains("janela"));
        assertFalse(result.contains("Kvothe:"));
    }

    @Test public void absentOrMalformedOptionalFieldDoesNotBlockTheTurn()throws Exception{
        assertEquals(NARRATION,CompanionTableDialogue.append(NARRATION,null,party(),controls(),new JSONArray().put("Auri")));
        assertEquals(NARRATION,CompanionTableDialogue.append(NARRATION,new JSONArray().put("not an opinion"),party(),controls(),new JSONArray().put("Auri")));
    }
    @Test public void companionReactionDuringPendingRollDoesNotOpenNewDecision()throws Exception{
        String narration="Auri examina a inscrição.\n\nAuri, role Natureza.";
        String result=CompanionTableDialogue.append(narration,new JSONArray().put(opinion(3,"Vou aguardar aqui, atento à entrada.")),party(),controls(),new JSONArray().put("Auri").put("Wilem"),true);
        assertTrue(result,result.contains("Wilem: — Vou aguardar"));
        assertTrue(result,result.endsWith("Auri, role Natureza."));
        assertFalse(result,result.contains("O que vocês fazem?"));
    }
    @Test public void namedOrderUsesActionRouteButQuestionsRemainDialogue()throws Exception{
        assertEquals(FictionTurnIntent.Kind.CHARACTER_ACTION,FictionTurnIntent.classify("Kvothe: Auri, faça o q disse.",new JSONObject(),"PLAYER_ACTION",party()));
        assertEquals(FictionTurnIntent.Kind.CHARACTER_SPEECH,FictionTurnIntent.classify("Auri, o que você acha?",new JSONObject(),"PLAYER_ACTION",party()));
        assertEquals(FictionTurnIntent.Kind.CHARACTER_ACTION,FictionTurnIntent.classify("Auri, examine a pedra.",new JSONObject(),"PLAYER_ACTION",party()));
    }
    @Test public void filtersExplicitMissingResourcesAndCompletedActions()throws Exception{
        JSONObject druid=h(2,"Auri",25).put("spells","Bom Fruto; Fogo Feérico")
            .put("sheet_json",new JSONObject().put("inventory_ledger",new JSONArray().put(new JSONObject().put("name","Poção").put("quantity",0))).toString());
        List<JSONObject> heroes=Arrays.asList(druid);
        JSONArray proposals=new JSONArray().put(opinion(2,"Eu sugiro lançar Invisibilidade.").put("reference_kind","spell").put("reference_name","Invisibilidade"))
            .put(opinion(2,"Eu sugiro usar a poção.").put("reference_kind","item").put("reference_name","Poção"))
            .put(opinion(2,"Eu conjurei um feitiço e já abri passagem."))
            .put(opinion(2,"Posso tentar Fogo Feérico se vocês quiserem.").put("reference_kind","spell").put("reference_name","Fogo Feérico"));
        String result=CompanionTableDialogue.append(NARRATION,proposals,heroes,controls(),new JSONArray().put("Auri"));
        assertFalse(result.contains("Invisibilidade"));
        assertFalse(result.contains("poção"));
        assertFalse(result.contains("conjurei"));
        assertTrue(result.contains("Fogo Feérico"));
    }
}
