package com.braseiro.dnd5e;

import org.json.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class PartyResolutionTest {
    @Test public void ordinaryProseCanBeReviewedWithoutRegeneratingTheTurn()throws Exception{
        Map<String,String> actions=new LinkedHashMap<>();
        actions.put("Kvothe","Mostro a rota a Simmon.");
        actions.put("Wilem","Guardo as provisões.");
        String batch=PartyTurnBatch.build(actions);
        JSONObject reply=new JSONObject().put("narration","Kvothe, a rota fica marcada no mapa.\nWilem, as provisões estão secas dentro do caldeirão.");
        List<String> review=new ArrayList<>();
        assertTrue(PartyResolution.problem(batch,reply,null).contains("Kvothe"));
        assertEquals("",PartyResolution.blocker(batch,reply,null,review));
        assertEquals(Arrays.asList("Kvothe","Wilem"),review);
        reply.put("narration","Kvothe, você confirma a rota.");
        assertTrue(PartyResolution.blocker(batch,reply,null,review).contains("Wilem"));
        assertTrue(review.isEmpty());
        assertFalse(PartyResolution.blocker(batch(),new JSONObject().put("narration",DRAFT),null,review).isEmpty());
        assertTrue(review.isEmpty());
    }
    @Test public void npcCaptionUsesSheetAndKeeperIdentity()throws Exception{
        JSONObject inn=new JSONObject().put("location","Pousada Marco do Percurso");
        JSONObject legacy=new JSONObject().put("stats_json","{}");
        assertEquals("HUMANO",NpcSpeciesLabel.resolve("Kote",inn,null,legacy));
        assertEquals("HUMANO",NpcSpeciesLabel.resolve("Estalajadeiro",inn,null,null));
        assertEquals("",NpcSpeciesLabel.resolve("Outro",inn,null,null));
        assertEquals("",NpcSpeciesLabel.resolve("Kote",new JSONObject(),null,null));
        assertEquals("ELFO",NpcSpeciesLabel.resolve("Outro",inn,null,legacy.put("stats_json","{\"race\":\"Elfo\"}")));
    }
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
    @Test public void individualSkillChecksMustMatchTheSelectedHero()throws Exception{
        for(Map.Entry<String,String> a:PartyTurnBatch.parse(batch()).entrySet()){
            String action=a.getKey()+": "+a.getValue();
            String skill=PartyResolution.requested(a.getValue());
            assertEquals(skill,PartyResolution.singleSkill(action));
            assertTrue(MasterTestRequestGuard.requiresRemoteCorrection(action,envelope(null)));
            JSONObject correct=check(a.getKey(),skill);
            assertFalse(MasterTestRequestGuard.requiresRemoteCorrection(action,envelope(correct)));
            assertTrue(MasterTestRequestGuard.requiresRemoteCorrection(action,envelope(correct.put("character","Outro"))));
            assertTrue(MasterTestRequestGuard.requiresRemoteCorrection(action,envelope(check(a.getKey(),skill).put("dc",0))));
            assertTrue(MasterTestRequestGuard.requiresRemoteCorrection(action,envelope(check(a.getKey(),skill).put("ability","Força"))));
            assertFalse(DndActionCheckPolicy.missingRequiredResolution(action,envelope(null),true));
        }
        for(String s:new String[]{"Simmon: Posso usar Percepção para ouvir passos?","Wilem: Vou guardar o caldeirão.","Auri: Não vou usar Natureza para identificar plantas.","RESULTADO DE ROLAGEM: Vou usar Natureza para identificar ervas."})
            assertEquals("",PartyResolution.singleSkill(s));
    }
    @Test public void noAudienceInAnEmptyInnOrWithInnkeeperAlone()throws Exception{
        JSONArray npcs=new JSONArray();
        JSONObject audience=new JSONObject().put("action","Vou avaliar a reação dos clientes restantes diante da chuva.");
        JSONObject search=new JSONObject().put("action","Vou varrer o salão com o olhar para checar se alguém mais demonstrou interesse no mapa.");
        JSONObject talk=new JSONObject().put("action","Vou conversar com Kote.");
        assertFalse(PartySceneBeats.grounded(talk,npcs));
        assertFalse(PartySceneBeats.grounded(audience,npcs));
        assertFalse(PartySceneBeats.grounded(search,npcs));
        npcs.put(new JSONObject().put("name","Kote"));
        assertTrue(PartySceneBeats.grounded(talk,npcs));
        assertFalse(PartySceneBeats.grounded(audience,npcs));
        JSONObject watch=new JSONObject().put("action","Vou vigiar a entrada para ver se alguém se aproxima.");
        JSONObject row=new JSONObject().put("local",true).put("actions",new JSONArray().put("a").put("b")).put("suggestions",new JSONArray().put(search).put(watch));
        PartySceneBeats.filterLocal(new JSONArray().put(row),new JSONObject().put("npcs",npcs));
        assertEquals("b",row.optString("action"));
        assertEquals(1,row.getJSONArray("suggestions").length());
        npcs.put(new JSONObject().put("name","Clientes"));
        assertTrue(PartySceneBeats.grounded(audience,npcs));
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
