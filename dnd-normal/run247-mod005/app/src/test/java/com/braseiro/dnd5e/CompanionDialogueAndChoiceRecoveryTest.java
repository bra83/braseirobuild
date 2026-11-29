package com.braseiro.dnd5e;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import java.util.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
public class CompanionDialogueAndChoiceRecoveryTest {
    @Test public void partyDialogueIsNotAnObservationOrRuleQuery()throws Exception{
        JSONObject scene=new JSONObject().put("present_npcs",new JSONArray().put(new JSONObject().put("name","Kote")));
        List<JSONObject> heroes=Arrays.asList(new JSONObject().put("name","Kvothe"),new JSONObject().put("name","Wilem"));
        for(String q:new String[]{"Wilem, você não acabou de falar que estava chovendo?","Kvothe: Wilem, por que falou de chuva?","Mas você acabou de falar da chuva!","Wilem, se está sol por que falou em chuva?"}){
            FictionTurnIntent.Kind kind=FictionTurnIntent.classify(q,scene,"PLAYER_ACTION",heroes);
            assertEquals(q,FictionTurnIntent.Kind.CHARACTER_SPEECH,kind);
            assertFalse(FictionTurnIntent.freezesWorld(kind,q,scene));
        }
        assertEquals(FictionTurnIntent.Kind.RULES_HELP,FictionTurnIntent.classify("Wilem, por quê?",scene,"GM_HELP",heroes));
        assertEquals(FictionTurnIntent.Kind.FICTION_OBSERVATION,FictionTurnIntent.classify("Como está o clima?",scene,"PLAYER_ACTION",heroes));
        assertEquals(FictionTurnIntent.Kind.MIXED_CONDITIONAL,FictionTurnIntent.classify("Se chover, posso entrar?",scene,"PLAYER_ACTION",heroes));
    }
    @Test public void leadingRainConditionUsesCommittedWeather()throws Exception{
        String q="Se chover, posso entrar?";
        JSONObject scene=new JSONObject().put("weather","Céu limpo");
        FictionTurnIntent.Kind k=FictionTurnIntent.classify(q,scene,"PLAYER_ACTION");
        assertEquals(FictionTurnIntent.Kind.MIXED_CONDITIONAL,k);
        assertEquals(FictionTurnIntent.Condition.FALSE,FictionTurnIntent.condition(q,scene));
        assertTrue(FictionTurnIntent.freezesWorld(k,q,scene));
        scene.put("weather","Chuva");
        assertEquals(FictionTurnIntent.Condition.TRUE,FictionTurnIntent.condition(q,scene));
        assertFalse(FictionTurnIntent.freezesWorld(k,q,scene));
        assertEquals(FictionTurnIntent.Condition.UNKNOWN,FictionTurnIntent.condition(q,new JSONObject()));
        assertTrue(FictionTurnIntent.freezesWorld(k,q,new JSONObject()));
        assertEquals(FictionTurnIntent.Kind.MIXED_CONDITIONAL,FictionTurnIntent.classify("Se chover, entro."));
    }
    @Test public void visibleCompanionsOfferDistinctDecisionsWithoutInventingProps()throws Exception{
        JSONObject scene=new JSONObject().put("_option_party_roster",new JSONArray()
            .put(new JSONObject().put("name","Wilem")).put(new JSONObject().put("name","Auri"))
            .put(new JSONObject().put("name","Simmon")).put(new JSONObject().put("name","Kvothe")));
        String narration="Wilem ergue o olhar da bota. Wilem: — Descansar agora? Auri desvia a atenção das folhas, enquanto Simmon encolhe os ombros.";
        JSONArray out=new JSONArray();
        SceneChoiceRecovery.fill(out,new ArrayList<JSONObject>(),new JSONArray(),narration,"",scene);
        assertEquals(out.toString(),3,out.length());
        for(int i=0;i<out.length();i++)assertTrue(SceneActionEvidence.ticketMatches(out.getJSONObject(i),narration));
        assertFalse(out.toString().contains("Kvothe"));
    }
}
