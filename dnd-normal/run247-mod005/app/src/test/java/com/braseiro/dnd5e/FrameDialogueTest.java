package com.braseiro.dnd5e;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class FrameDialogueTest {
    @Test public void innFrameContainsPhysicalActionsOnce()throws Exception{
        String prose="Simmon, você confirma que os três pontos de Foco estão íntegros.\nWilem, você ajusta as correias do caldeirão, distribuindo o peso.\nKote limpa um copo com um pano limpo.\nKote: — Vejo que estão se preparando para o pior.\nAuri: — O vento vai acalmar daqui a pouco.";
        String image=SceneFrameBrief.build(prose,prose,new JSONObject().put("location","Pousada").put("weather","Chuva"),Arrays.asList(new JSONObject().put("name","Wilem").put("species","Anão")));
        assertTrue(image,image.contains("Wilem ajusta")&&image.contains("Kote limpa")&&image.contains("Anão"));
        assertEquals(image.indexOf("caldeirão"),image.lastIndexOf("caldeirão"));
        for(String s:new String[]{"Foco","Vejo","vento","distribuindo","—"})assertFalse(image,image.contains(s));
    }
    @Test public void dialogueOnlyKeepsLocationAndDropsSpeech()throws Exception{
        String image=SceneFrameBrief.build("— Auri: — Vamos partir!","Kote: — Sim!",new JSONObject().put("location","Pousada"),Collections.emptyList());
        assertTrue(image,image.contains("Pousada")&&!image.contains("Vamos")&&!image.contains("Sim!"));
    }
    @Test public void namedSpeakersStaySeparate()throws Exception{
        Map<String,String> cast=new LinkedHashMap<>();
        for(String name:new String[]{"Kote","Auri"})cast.put(name,DialogueVoice.profile(new JSONObject().put("name",name),"Charon"));
        List<String> out=NpcVoiceDirector.split("Kote limpa um copo.\nKote: — A chuva vem. — Auri: — O vento vai acalmar.",cast,"Charon");
        assertEquals(out.toString(),3,out.size());
        assertEquals("Narrador",NpcVoiceDirector.speaker(out.get(0)));
        assertEquals("Kote",NpcVoiceDirector.speaker(out.get(1)));
        assertEquals("Auri",NpcVoiceDirector.speaker(out.get(2)));
        String p=NpcVoiceDirector.voice(out.get(2),"Charon");
        assertEquals("Leda",DialogueVoice.voice("Charon",p,"Auri",50));
        assertTrue(DialogueVoice.direction(p,"Auri",50).contains("female"));
        assertEquals("Charon",DialogueVoice.voice("Charon",p,"Auri",0));
    }
    @Test public void separateOverridesAndNpcGender()throws Exception{
        JSONObject npc=new JSONObject().put("name","Jo").put("stable_id","n1").put("stats_json",new JSONObject().put("sexo","feminino"));
        assertTrue(DialogueVoice.profile(npc,"Charon").startsWith("F/"));
        assertEquals("M/Puck",DialogueVoice.resolve(npc,"M","Puck","Charon"));
        assertEquals("Puck",DialogueVoice.voice("Charon","M/Puck","Jo",25));
        assertFalse(DialogueVoice.key("a",npc,true).equals(DialogueVoice.key("a",npc,false)));
        assertFalse(DialogueVoice.key("a",npc,false).equals(DialogueVoice.key("b",npc,false)));
    }
    @Test public void sheetWinsAndUnknownNamesStayWithNarrator()throws Exception{
        assertTrue(DialogueVoice.profile(new JSONObject().put("name","Lia").put("sheet_json","{\"gender\":\"Feminino\"}"),"Charon").startsWith("F/"));
        assertTrue(DialogueVoice.profile(new JSONObject().put("name","Auri").put("sex","masculino"),"Charon").startsWith("M/"));
        assertEquals("Narrador",NpcVoiceDirector.speaker(NpcVoiceDirector.split("Mauri: — Bom dia.",Collections.singletonMap("Auri","F/Leda"),"Charon").get(0)));
    }
}