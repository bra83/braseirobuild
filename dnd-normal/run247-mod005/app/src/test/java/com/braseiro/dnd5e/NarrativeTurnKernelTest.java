package com.braseiro.dnd5e;

import org.json.JSONObject;
import org.json.JSONArray;
import org.junit.Test;
import static org.junit.Assert.*;

public final class NarrativeTurnKernelTest {
    private JSONObject room()throws Exception{
        return new JSONObject().put("location","Corredor, diante da porta do quarto")
            .put("hex_id","DO40").put("day_number",3).put("clock_hour",21.5)
            .put("time_of_day","Noite").put("weather","Garoa");
    }
    @Test public void simpleSpeechCannotTeleportOrInventClock()throws Exception{
        JSONObject prior=room();
        JSONObject proposed=new JSONObject().put("narration","Auri: — Estou aqui.")
            .put("scene_state",new JSONObject().put("location","Entrada da taverna")
                .put("clock_hour",9).put("day_number",5).put("weather","Sol"));
        JSONObject safe=NarrativeTurnKernel.bindProposal(proposed,prior,null,"Auri, você está bem?","PLAYER_ACTION",false,false);
        JSONObject s=safe.getJSONObject("scene_state");
        assertEquals(prior.getString("location"),s.getString("location"));
        assertFalse(s.has("clock_hour"));assertFalse(s.has("day_number"));assertFalse(s.has("weather"));
        assertEquals("Entrada da taverna",proposed.getJSONObject("scene_state").getString("location"));
    }
    @Test public void unresolvedPerceptionDoesNotMoveToRoom()throws Exception{
        JSONObject prior=room();
        JSONObject e=new JSONObject().put("scene_state",new JSONObject().put("location","Quarto"))
            .put("pending_test",new JSONObject().put("required",true).put("skill","Percepção"));
        assertEquals(prior.getString("location"),NarrativeTurnKernel.bindProposal(e,prior,null,
            "Antes de ir pro meu quarto, tento ouvir se alguém me vigia.","PLAYER_ACTION",false,false)
            .getJSONObject("scene_state").getString("location"));
    }
    @Test public void explicitMovementAllowsActualSublocation()throws Exception{
        JSONObject e=new JSONObject().put("scene_state",new JSONObject().put("location","Quarto"));
        assertEquals("Quarto",NarrativeTurnKernel.bindProposal(e,room(),null,"Entro no quarto.","PLAYER_ACTION",false,false)
            .getJSONObject("scene_state").getString("location"));
    }
    @Test public void onlyLocalWeatherPlanChangesWeather()throws Exception{
        JSONObject p=room();
        JSONObject plan=new JSONObject().put("_state_commit",new JSONObject().put("scene_update",
            new JSONObject().put("apply",true).put("weather","Chuva forte")));
        assertEquals("Chuva forte",NarrativeTurnKernel.weatherAfter(p,plan,false,false));
        assertEquals("Garoa",NarrativeTurnKernel.weatherAfter(p,plan,true,false));
        assertEquals("Garoa",NarrativeTurnKernel.weatherAfter(p,plan,false,true));
    }
    @Test public void ordinaryTurnIsNotEightHourRest()throws Exception{
        assertTrue(NarrativeTurnKernel.vagueSleep("Vamos tomar café e subir para dormir um pouco."));
        assertFalse(NarrativeTurnKernel.vagueSleep("Durmo 8 horas."));
        assertEquals(0d,NarrativeTurnKernel.shortActionHours("Vou dormir um pouco."),.0001);
        assertEquals(21.5,NarrativeTurnKernel.hour(room()),.0001);
    }
    @Test public void promptCarriesExactSublocationAndHostWeather()throws Exception{
        String p=NarrativeTurnKernel.prompt("Observo a porta.","Observo a porta.",room(),"PLAYER_ACTION",false,false,false,
            new JSONObject().put("time_after","Noite"),new JSONObject(),java.util.Collections.emptyList());
        assertTrue(p.contains("Corredor, diante da porta do quarto"));assertTrue(p.contains("Garoa"));
        assertTrue(p.contains("segunda pessoa"));assertTrue(p.contains("três decisões"));
        assertFalse(p.contains("500 a 900 palavras"));
    }
}
