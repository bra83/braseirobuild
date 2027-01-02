package com.braseiro.dnd5e;
import org.json.JSONObject;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class GroupSpeechRoutingTest {
 @Test public void groupConversationUsesTheScene() throws Exception {
    List<JSONObject> heroes=Collections.singletonList(new JSONObject().put("name","Kvothe"));
    JSONObject scene=new JSONObject().put("location","Pousada");
    for(String line:new String[]{"Kvothe: Vocês querem sair nessa chuva?", "Kvothe: Pessoal, vamos esperar aqui?", "Kvothe: O que vocês acham de ficar aqui?", "Kvothe: Pergunto ao grupo se estiver chovendo, vamos sair?", FictionTurnIntent.spokenLine("Kvothe","Se chover, vamos sair?")}) {
        DndTurnEngine.Request request=DndTurnEngine.route(line,"PLAYER_ACTION",scene,heroes);
        assertEquals(line,DndTurnEngine.Route.DIALOGUE,request.route);
        assertFalse(request.frozen);
        assertFalse(FictionTurnIntent.contract(line,scene,"PLAYER_ACTION",heroes).getBoolean("non_advancing"));
        assertTrue(DndTurnEngine.route(line,"GM_HELP",scene,heroes).frozen);
    }
    String query="Kvothe: Quem está no salão?";
    assertTrue(DndTurnEngine.route(query,"PLAYER_ACTION",scene,heroes).frozen);
    String prompt=NarrativeTurnKernel.prompt(query,query,scene,"PLAYER_ACTION",true,false,false,null,null,heroes);
    assertFalse(prompt.contains("MUNDO VIVO:"));
    assertTrue(prompt.contains("Sem encenar"));
 }
 @Test public void wordsStayWhole(){
    String line="Onde está o mapa? Vocês estão no salão.";
    assertEquals(line,PortugueseNarrationSanitizer.sanitize(line));
    assertEquals("estão prontos",PortugueseNarrationSanitizer.mergeStreamingText("estã","o prontos"));
 }
}