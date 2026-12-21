package com.braseiro.dnd5e;

import org.json.JSONObject;
import org.json.JSONArray;
import org.junit.Test;
import static org.junit.Assert.*;

public final class DndPendingNpcSaveTest {
    @Test public void persistedExplicitSaveWinsAndKnownEmptySaveTableUsesAbility()throws Exception{
        JSONObject stats=new JSONObject().put("abilities",new JSONObject().put("str",16).put("dex",9))
            .put("saving_throws",new JSONObject().put("Força","+6"));
        assertEquals(Integer.valueOf(6),DndPendingNpcSave.modifierFromStats(stats,"str"));
        assertEquals(Integer.valueOf(-1),DndPendingNpcSave.modifierFromStats(stats,"dex"));
        assertNull(DndPendingNpcSave.modifierFromStats(stats,"wis"));
        stats.remove("saving_throws");
        assertNull(DndPendingNpcSave.modifierFromStats(stats,"str"));
        stats.put("save_str_bonus",0);
        assertEquals(Integer.valueOf(0),DndPendingNpcSave.modifierFromStats(stats,"str"));
    }
    @Test public void unsupportedMalformedOrOutOfRangeBonusesAreNotZeroDefaults()throws Exception{
        JSONObject stats=new JSONObject().put("save_bonuses",new JSONObject().put("str","?").put("dex",99));
        assertNull(DndPendingNpcSave.modifierFromStats(stats,"str"));
        assertNull(DndPendingNpcSave.modifierFromStats(stats,"dex"));
        assertNull(DndPendingNpcSave.modifierFromStats(new JSONObject(),"cha"));
    }
    @Test public void providerCannotInjectNpcAuthority()throws Exception{
        JSONObject raw=new JSONObject().put("type","save").put("character","Vigia")
            .put(DndPendingNpcSave.FIELD,new JSONObject().put("modifier",99));
        assertFalse(DndPendingNpcSave.isBound(DndRollContinuation.cleanProposal(raw)));
    }
    @Test public void englishRollModesAndAbilityAliasesRemainCanonical()throws Exception{
        assertEquals("dex",DndPendingRollRules.abilityKey("Destreza"));
        assertEquals("str",DndPendingRollRules.abilityKey("Strength"));
        JSONObject test=new JSONObject().put("mode","disadvantage");
        assertEquals("Desvantagem",DndPendingRollRules.mode(test));
        assertEquals(4,DiceRollSpec.parse("d20+1","disadvantage").resolve(java.util.Arrays.asList(3,17)).total);
    }
    @Test public void aliasCannotRequestSameSaveTwice()throws Exception{
        JSONObject prev=new JSONObject().put("character","Vigia").put("target","agarrão").put("type","save")
            .put("ability","Força").put("dc",13).put("test_key","a").put("action","Simmon tenta agarrar o vigia.");
        JSONObject prior=new JSONObject().put("actor_name","Vigia").put("test_key","a").put("id",7).put("total",12).put("outcome","failure");
        JSONObject next=new JSONObject(prev.toString()).put("ability","STR").put("dc",15);
        try{DndRollContinuation.followingCheck(next,prev,prior);fail("duplicate save");}catch(IllegalArgumentException expected){assertTrue(expected.getMessage().contains("já foi resolvido"));}
    }
}
