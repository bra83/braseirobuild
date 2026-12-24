package com.braseiro.dnd5e;

import org.json.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class PartyResolutionTest {
    static String batch(){
        Map<String,String> actions=new LinkedHashMap<>();
        actions.put("Auri","Vou usar Natureza para identificar se há ervas úteis crescendo perto da fundação da pousada.");
        actions.put("Simmon","Posso usar Percepção para escutar através da chuva se há alguém se aproximando da pousada.");
        actions.put("Wilem","Vou usar Sobrevivência para estimar quanto tempo essa tempestade vai durar com base no vento e na umidade.");
        return PartyTurnBatch.build(actions);
    }
    static final String DRAFT="Auri, você busca traços de ervas úteis na fundação.\nSimmon, você tenta captar qualquer som sutil de passos.\nWilem, você observa o vento, avaliando a velocidade do temporal.\nAuri: — Vou verificar se há alguma planta medicinal.";
    static JSONObject check(String name,String skill)throws Exception{
        return new JSONObject().put("type","ability").put("character",name).put("ability",PartyResolution.ability(skill))
            .put("skill",skill).put("dc",14).put("required",true).put("target",PartyTurnBatch.declarationFor(batch(),name));
    }
    static JSONObject envelope(JSONObject next)throws Exception{
        return new JSONObject().put("protocol_version",1).put("pending_test",next).put("narration","A chuva encobre os sons. Role o dado.");
    }
    static JSONObject roll(JSONObject check,int id)throws Exception{
        return new JSONObject().put("id",id).put("test_key",check.optString("test_key")).put("actor_name",check.optString("character"))
            .put("total",id==2?8:18).put("outcome",id==2?"failure":"success");
    }
    @Test public void screenshotAttemptOnlyMustNeverCloseTheTurn()throws Exception{
        JSONObject draft=new JSONObject().put("narration",DRAFT);
        assertTrue(PartyResolution.problem(batch(),draft,null).contains("Auri"));
        assertEquals(3,PartyResolution.remaining(batch(),null).size());
        assertEquals("Percepção",PartyResolution.remaining(batch(),null).get("Simmon"));
        assertEquals("Sobrevivência",PartyResolution.remaining(batch(),null).get("Wilem"));
        assertEquals("",PartyResolution.requested("Converso com o estalajadeiro sobre a natureza da estrada."));
    }
    @Test public void checkedOrderPersistsThroughThreeReceiptsAndReload()throws Exception{
        JSONObject a=check("Auri","Natureza").put("test_key","a").put("action",batch());
        JSONObject b=check("Simmon","Percepção"),c=check("Wilem","Sobrevivência");
        assertEquals("",PartyResolution.problem(batch(),envelope(a),null));
        assertFalse(PartyResolution.problem(batch(),envelope(b),null).isEmpty());
        String first=DndRollContinuation.resolution(a,roll(a,1));
        assertEquals("",PartyResolution.problem(first,envelope(b),a));
        assertTrue(PartyResolution.problem(first,new JSONObject().put("narration",DRAFT),a).contains("Simmon"));
        b=DndRollContinuation.followingCheck(b,a,roll(a,1)).put("test_key","b");
        b=new JSONObject(b.toString());
        String second=DndRollContinuation.resolution(b,roll(b,2));
        assertEquals("",PartyResolution.problem(second,envelope(c),b));
        c=DndRollContinuation.followingCheck(c,b,roll(b,2)).put("test_key","c");
        String last=DndRollContinuation.resolution(c,roll(c,3));
        assertEquals(batch(),c.getString("action"));assertEquals(2,c.getJSONArray("resolved_checks").length());
        assertTrue(PartyResolution.remaining(last,c).isEmpty());
        assertFalse(PartyResolution.problem(last,envelope(a),c).isEmpty());
        assertFalse(PartyResolution.problem(last,new JSONObject().put("narration",DRAFT),c).isEmpty());
        String results="Auri, você identifica hortelã junto à fundação.\nSimmon, você não consegue distinguir passos sob o temporal.";
        assertTrue(PartyResolution.problem(last,new JSONObject().put("narration",results),c).contains("Wilem"));
        assertEquals("",PartyResolution.problem(last,new JSONObject().put("narration",results+"\nWilem, você estima que ainda restam duas horas de chuva."),c));
    }
    @Test public void mismatchedSkillTargetAndPrematureClaimAreBlocked()throws Exception{
        assertFalse(PartyResolution.problem(batch(),envelope(check("Auri","Percepção")),null).isEmpty());
        assertFalse(PartyResolution.problem(batch(),envelope(check("Auri","Natureza").put("target","")),null).isEmpty());
        assertFalse(PartyResolution.problem(batch(),envelope(check("Auri","Natureza")).put("narration","Auri, você identifica a erva."),null).isEmpty());
    }
    @Test public void ordinaryActionsMayResolveWithoutRollingButEachNeedsAnAnswer()throws Exception{
        Map<String,String> m=new LinkedHashMap<>();m.put("Lia","Peço pão.");m.put("Ivo","Pergunto o preço.");
        String action=PartyTurnBatch.build(m);
        JSONObject result=new JSONObject().put("narration","Lia, você recebe o pão.\nIvo, você pergunta o preço.");
        assertTrue(PartyResolution.problem(action,result,null).contains("Ivo"));
        result.put("narration","Lia, você recebe o pão.\nIvo, o pão custa três cobres.");
        result.put("individual_results",new JSONArray().put(new JSONObject().put("character","Ivo").put("evidence","o pão custa três cobres")));
        assertEquals("",PartyResolution.problem(action,result,null));
    }
}
