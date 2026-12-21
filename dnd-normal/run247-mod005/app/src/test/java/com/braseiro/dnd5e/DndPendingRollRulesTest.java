package com.braseiro.dnd5e;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public final class DndPendingRollRulesTest {
    private final DndRulesEngine engine=new DndRulesEngine();

    @Test public void savingThrowUsesSaveProficiencyNotSkillEvenWhenProviderIncludesSkill()throws Exception{
        JSONObject a=new JSONObject().put("level",5).put("str",16).put("saving_throws","Força")
            .put("skills","Atletismo").put("rules_source",DndRulesEngine.PROFILE_2024);
        JSONObject save=new JSONObject().put("type","save").put("ability","Força").put("skill","Atletismo");
        assertEquals(6,DndPendingRollRules.modifier(engine,a,save,new JSONObject()));
        assertEquals("sheet_save:Força",DndPendingRollRules.modifierSource(save));
        assertEquals("Salvaguarda de Força",DndPendingRollRules.label(save));
        assertEquals(6,DndPendingRollRules.modifier(engine,a,new JSONObject(save.toString()).put("ability","STR"),new JSONObject()));
        assertEquals(6,DndPendingRollRules.modifier(engine,a,new JSONObject(save.toString()).put("ability","Strength"),new JSONObject()));
        a.put("saving_throws","Destreza");
        assertEquals(3,DndPendingRollRules.modifier(engine,a,save,new JSONObject()));
        assertEquals("",DndPendingRollRules.skill(save));
    }
    @Test public void abilityTestDoesNotBorrowSaveProficiencyAndKeepsExhaustion()throws Exception{
        JSONObject a=new JSONObject().put("level",5).put("wis",14).put("saving_throws","Sabedoria")
            .put("rules_source",DndRulesEngine.PROFILE_2024).put("exhaustion",1);
        JSONObject check=new JSONObject().put("type","ability").put("ability","Sabedoria");
        assertEquals(0,DndPendingRollRules.modifier(engine,a,check,new JSONObject()));
        assertEquals("sheet_ability:Sabedoria",DndPendingRollRules.modifierSource(check));
        check.put("type","saving_throw");
        assertEquals(3,DndPendingRollRules.modifier(engine,a,check,new JSONObject()));
    }
    @Test public void sameAbilityAndTargetCanRequireDistinctCheckAndSave()throws Exception{
        JSONObject a=new JSONObject().put("character","Auri").put("type","ability").put("ability","Força")
            .put("target","rede").put("dc",14).put("test_key","a").put("action","Auri tenta atravessar a rede.");
        JSONObject receipt=new JSONObject().put("id",1).put("test_key","a").put("actor_name","Auri").put("total",15).put("outcome","success");
        JSONObject b=new JSONObject(a.toString()).put("type","save").put("skill","Atletismo");
        JSONObject next=DndRollContinuation.followingCheck(b,a,receipt);
        assertEquals("save",next.getString("type"));
        next.put("test_key","b");
        JSONObject second=new JSONObject(receipt.toString()).put("id",2).put("test_key","b");
        try{DndRollContinuation.followingCheck(new JSONObject(b.toString()).put("type","saving throw").put("skill",""),next,second);fail("Repeated saving throw");}
        catch(IllegalArgumentException expected){assertTrue(expected.getMessage().contains("já foi resolvido"));}
    }
}
