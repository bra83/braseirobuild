package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class DndSequentialRollContinuationTest {
    private static final String ACTION="Kvothe investiga o símbolo; Auri observa o corredor e Simmon examina os rastros.";
    private static JSONObject check(String actor,String skill,String target)throws Exception{
        return new JSONObject().put("required",true).put("type","ability").put("ability","Sabedoria")
            .put("character",actor).put("skill",skill).put("target",target).put("dc",14)
            .put("test_key","key-"+actor).put("action",ACTION);
    }
    private static JSONObject receipt(JSONObject check,int id,int total)throws Exception{
        return new JSONObject().put("id",id).put("test_key",check.optString("test_key"))
            .put("actor_name",check.optString("character")).put("total",total)
            .put("outcome",total>=check.optInt("dc")?"success":"failure");
    }

    @Test public void emptyOrDisabledCheckNeverPausesTheTable()throws Exception{
        assertFalse(DndRollContinuation.requiresCheck(null));
        assertFalse(DndRollContinuation.requiresCheck(new JSONObject()));
        assertFalse(DndRollContinuation.requiresCheck(new JSONObject().put("required",false)));
        assertTrue(DndRollContinuation.requiresCheck(check("Kvothe","Investigação","símbolo")));
    }

    @Test public void preservesOriginalIntentAndOnlyHostOutcomesAcrossThreeChecks()throws Exception{
        JSONObject a=check("Kvothe","Investigação","símbolo");
        JSONObject b=check("Auri","Percepção","corredor").put("action","texto técnico inventado")
            .put("resolved_checks",new JSONArray().put(new JSONObject().put("total",99))).put("previous_roll_id",999);
        JSONObject next=DndRollContinuation.followingCheck(b,a,receipt(a,10,19));
        assertEquals(ACTION,next.getString("action"));
        assertFalse(next.has("test_key"));
        assertEquals(10,next.getLong("previous_roll_id"));
        assertEquals(1,next.getJSONArray("resolved_checks").length());
        assertEquals(19,next.getJSONArray("resolved_checks").getJSONObject(0).getInt("total"));
        next.put("test_key","host-b");
        JSONObject c=DndRollContinuation.followingCheck(check("Simmon","Sobrevivência","rastros"),next,receipt(next,11,7));
        c.put("test_key","host-c");
        assertEquals(ACTION,c.getString("action"));
        assertEquals(2,c.getJSONArray("resolved_checks").length());
        assertEquals("failure",c.getJSONArray("resolved_checks").getJSONObject(1).getString("outcome"));
        String message=DndRollContinuation.resolution(c,receipt(c,12,18));
        assertTrue(message.contains(ACTION));
        assertTrue(message.contains("Kvothe: Investigação"));
        assertTrue(message.contains("Auri: Percepção"));
        assertTrue(message.contains("falha"));
        assertFalse(message.contains("texto técnico inventado"));
    }

    @Test public void refusesSameCheckEvenIfDcOrKeyChanges()throws Exception{
        JSONObject a=check("Kvothe","Investigação","símbolo");
        JSONObject repeat=check("KVOTHE","Investigacao","simbolo").put("dc",17).put("test_key","other");
        try{DndRollContinuation.followingCheck(repeat,a,receipt(a,10,19));fail("Same check repeated");}
        catch(IllegalArgumentException good){assertTrue(good.getMessage().contains("já foi resolvido"));}
    }

    @Test public void refusesReturningToAnEarlierCheckAfterAnotherHeroRolls()throws Exception{
        JSONObject a=check("Kvothe","Investigação","símbolo");
        JSONObject b=DndRollContinuation.followingCheck(check("Auri","Percepção","corredor"),a,receipt(a,10,19));
        b.put("test_key","host-b");
        try{DndRollContinuation.followingCheck(a,b,receipt(b,11,7));fail("Earlier check repeated");}
        catch(IllegalArgumentException good){assertTrue(good.getMessage().contains("já foi resolvido"));}
    }

    @Test public void allowsSameSkillForDifferentActorOrExplicitDifferentTarget()throws Exception{
        JSONObject a=check("Kvothe","Investigação","símbolo");
        JSONObject b=DndRollContinuation.followingCheck(check("Auri","Investigação","símbolo"),a,receipt(a,10,19));
        assertEquals("Auri",b.getString("character"));
        JSONObject c=DndRollContinuation.followingCheck(check("Kvothe","Investigação","livro"),a,receipt(a,10,19));
        assertEquals("livro",c.getString("target"));
    }

    @Test public void requiresVerifiedReceiptAndExplicitNextActorAndTarget()throws Exception{
        JSONObject a=check("Kvothe","Investigação","símbolo");
        JSONObject b=check("Auri","Percepção","corredor");
        try{DndRollContinuation.followingCheck(b,a,receipt(a,10,19).put("test_key","wrong"));fail();}
        catch(IllegalArgumentException good){}
        try{DndRollContinuation.followingCheck(b.put("character",""),a,receipt(a,10,19));fail();}
        catch(IllegalArgumentException good){}
        try{DndRollContinuation.followingCheck(b.put("character","Auri").put("target",""),a,receipt(a,10,19));fail();}
        catch(IllegalArgumentException good){}
    }

    @Test public void firstProposalCannotInjectEarlierReceipts()throws Exception{
        JSONObject proposal=check("Auri","Percepção","corredor").put("resolved_checks",new JSONArray().put("fake")).put("previous_roll_id",999);
        JSONObject clean=DndRollContinuation.cleanProposal(proposal);
        assertFalse(clean.has("resolved_checks"));
        assertFalse(clean.has("previous_roll_id"));
        assertEquals(ACTION,clean.getString("action"));
    }
}
