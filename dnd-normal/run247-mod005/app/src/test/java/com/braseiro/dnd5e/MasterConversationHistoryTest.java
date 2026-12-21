package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class MasterConversationHistoryTest {
    private static JSONObject row(long id,String kind,String archived,String action,String prose)throws Exception{
        return new JSONObject().put("id",id).put("kind",kind).put("adventure_archive_key",archived)
                .put("body","AÇÃO DECLARADA:\n"+action+"\n\nNARRAÇÃO DO MESTRE:\n"+prose);
    }
    private static String message(JSONArray history,int i)throws Exception{
        return history.getJSONObject(i).getJSONArray("parts").getJSONObject(0).getString("text");
    }

    @Test public void preservesExactDialogueClueAtEndAndChronologicalRoles()throws Exception{
        JSONObject first=row(4,"Cena","","A companheira observa a janela.",
                "Ela olha o jardim. O sino toca. A chuva aumenta.\nNo fim, encontra uma fita vermelha.");
        JSONObject second=row(5,"Cena","","Pergunto o que ela viu.","Ela responde: \"Uma fita vermelha\".");
        JSONArray history=MasterConversationHistory.fromJournal(Arrays.asList(second,first,first),12,42000);
        assertEquals(4,history.length());
        assertEquals("user",history.getJSONObject(0).getString("role"));
        assertEquals("model",history.getJSONObject(1).getString("role"));
        assertEquals("No fim, encontra uma fita vermelha.",new JSONObject(message(history,1)).getString("narration").split("\n")[1]);
        assertTrue(message(history,2).contains("Pergunto"));
        assertTrue(new JSONObject(message(history,3)).getString("narration").contains("Uma fita vermelha"));
    }

    @Test public void excludesArchivedAndAuxiliaryChatAndUnstructuredNotes()throws Exception{
        JSONArray history=MasterConversationHistory.fromJournal(Arrays.asList(
                row(1,"Cena","older","Falo ao antigo NPC.","Segredo antigo."),
                row(2,"Mestre","","Pergunta de regra","Resposta de consulta"),
                new JSONObject().put("id",3).put("kind","Cena").put("body","Uma anotação livre."),
                row(4,"Cena","","Abro a porta.","A porta range.")),12,42000);
        assertEquals(2,history.length());
        assertTrue(message(history,0).contains("Abro a porta"));
        assertFalse(history.toString().contains("Segredo antigo"));
        assertFalse(history.toString().contains("Resposta de consulta"));
    }

    @Test public void preservesRollRecordAndAppendsNewUserExactlyOnce()throws Exception{
        JSONObject scene=new JSONObject().put("id",1).put("kind","Cena").put("body",
                "AÇÃO DECLARADA:\nProcuro uma pista.\n\nROLAGEM / RESOLUÇÃO MECÂNICA:\nMECANICA_LOCAL_VERIFICADA: 17\n\nNARRAÇÃO DO MESTRE:\nVocê acha uma marca.");
        JSONArray history=MasterConversationHistory.fromJournal(Collections.singletonList(scene),12,42000);
        assertTrue(message(history,0).contains("MECANICA_LOCAL_VERIFICADA: 17"));
        JSONObject current=MasterConversationHistory.message("user","O que a marca significa?");
        JSONArray request=MasterConversationHistory.appendCurrent(history,current);
        assertEquals(3,request.length());
        assertEquals("O que a marca significa?",message(request,2));
        assertEquals(2,history.length());
        assertEquals("user",request.getJSONObject(2).getString("role"));
        assertEquals(1,MasterConversationHistory.appendCurrent(null,current).length());
    }

    @Test public void budgetNeverSplitsPairOrSkipsNewestForOlder()throws Exception{
        JSONObject a=row(10,"Cena","","A","Primeira narração");
        JSONObject b=row(11,"Cena","","B","Segunda narração");
        JSONArray all=MasterConversationHistory.fromJournal(Arrays.asList(a,b),1,42000);
        assertEquals(2,all.length());
        assertTrue(message(all,0).contains("B"));
        JSONArray none=MasterConversationHistory.fromJournal(Arrays.asList(a,b),12,10);
        assertEquals(0,none.length());
    }

    @Test public void ignoresMalformedHistoryPair()throws Exception{
        JSONArray invalid=new JSONArray().put(MasterConversationHistory.message("model","error"))
                .put(MasterConversationHistory.message("user","error"));
        JSONArray request=MasterConversationHistory.appendCurrent(invalid,MasterConversationHistory.message("user","now"));
        assertEquals(1,request.length());
        assertEquals("now",message(request,0));
    }
}
