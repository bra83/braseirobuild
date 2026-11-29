package com.braseiro.dnd5e;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;
public class WorldTurnRetrievalBudgetTest {
    @Test public void heartbeatDoesNotRequireManualEvidence() throws Exception{
        assertTrue(LivingWorldSimulationEngine.isBookkeepingOnly(new JSONObject().put("cursor_only",true)));
        assertTrue(LivingWorldSimulationEngine.isBookkeepingOnly(new JSONObject().put("pressure_only",true)));
        assertFalse(LivingWorldSimulationEngine.isBookkeepingOnly(new JSONObject().put("cursor_only",true).put("mechanical",true)));
        assertFalse(LivingWorldSimulationEngine.isBookkeepingOnly(new JSONObject().put("pressure_only",true).put("consequence_json",new JSONObject().put("gold_delta",1))));
        assertFalse(LivingWorldSimulationEngine.isBookkeepingOnly(new JSONObject().put("summary","Kote serve o café")));
    }
    @Test public void allAutonomousQueriesShareOneDeadline(){
        long started=1000000L;
        assertFalse(RuleRetrievalEngine.worldSearchBudgetExhausted(started,started+7999000000L));
        assertTrue(RuleRetrievalEngine.worldSearchBudgetExhausted(started,started+8000000000L));
        assertFalse(RuleRetrievalEngine.worldSearchBudgetExhausted(0,Long.MAX_VALUE));
    }
}
