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
        assertTrue(p.contains("companion_opinions.actions"));assertTrue(p.contains("não inventa outras alternativas"));
        assertFalse(p.contains("500 a 900 palavras"));
    }

    @Test public void doorwayIsNotInteriorAndOpeningDoesNotCrossThreshold()throws Exception{
        JSONObject e=new JSONObject().put("scene_state",new JSONObject().put("location","Quarto"));
        JSONObject safe=NarrativeTurnKernel.bindProposal(e,room(),null,"Abro a porta.","PLAYER_ACTION",false,false);
        assertEquals(room().getString("location"),safe.getJSONObject("scene_state").getString("location"));
        assertEquals("porta do quarto",DndPhysicalPosition.read(room()).evidence().getString("reachable_target"));
        assertEquals("",DndPhysicalPosition.read(room()).evidence().getString("room"));
        assertEquals("Quarto",NarrativeTurnKernel.bindProposal(e,room(),null,"Entro no quarto.","PLAYER_ACTION",false,false).getJSONObject("scene_state").getString("location"));
    }
    @Test public void explicitStopAtDoorRejectsProviderShortcutIntoRoom()throws Exception{
        JSONObject hall=room().put("location","Salão da pousada");
        String action="Subo e paro diante da porta do quarto.";
        JSONObject bad=new JSONObject().put("scene_state",new JSONObject().put("location","Quarto"));
        assertEquals("Salão da pousada",NarrativeTurnKernel.bindProposal(bad,hall,null,action,"PLAYER_ACTION",false,false).getJSONObject("scene_state").getString("location"));
        JSONObject good=new JSONObject().put("scene_state",new JSONObject().put("location","Corredor, diante da porta do quarto"));
        assertEquals("Corredor, diante da porta do quarto",NarrativeTurnKernel.bindProposal(good,hall,null,action,"PLAYER_ACTION",false,false).getJSONObject("scene_state").getString("location"));
    }
    @Test public void interruptedSearchRetainsOriginAndDestinationWithoutAtlasMove()throws Exception{
        JSONObject hall=room().put("location","Salão da pousada");
        String action="Antes de subir pro meu quarto, quero ficar quieto e tentar ouvir se alguém está me vigiando.";
        JSONObject check=DndTurnEngine.planCheck(new DndTurnEngine.Request(action,"PLAYER_ACTION",DndTurnEngine.Route.SEARCH,false),hall,"Kvothe");
        assertEquals("quarto",check.getString("intended_destination"));
        assertEquals("HALL",check.getJSONObject("position_at_interrupt").getString("point"));
        JSONObject e=new JSONObject().put("scene_state",new JSONObject().put("location","Quarto").put("hex_id","DO41"))
            .put("pending_test",check).put("map_updates",new JSONArray().put(new JSONObject().put("current_hex_id","DO41")));
        JSONObject safe=NarrativeTurnKernel.bindProposal(e,hall,null,action,"PLAYER_ACTION",false,false);
        assertEquals("Salão da pousada",safe.getJSONObject("scene_state").getString("location"));
        assertEquals("DO40",safe.getJSONObject("scene_state").getString("hex_id"));
        assertEquals(0,safe.getJSONArray("map_updates").length());
        assertEquals("DO40",safe.getJSONObject("pending_test").getJSONObject("position_at_interrupt").getString("hex_id"));
    }
    @Test public void legacyMissingLocationDoesNotInventRoom()throws Exception{
        JSONObject missing=new JSONObject().put("hex_id","DO40");
        JSONObject e=new JSONObject().put("scene_state",new JSONObject().put("location","Quarto"))
            .put("pending_test",new JSONObject().put("required",true).put("skill","Percepção"));
        JSONObject safe=NarrativeTurnKernel.bindProposal(e,missing,null,"Tento ouvir.","PLAYER_ACTION",false,false);
        assertFalse(safe.getJSONObject("scene_state").has("location"));
        assertEquals("UNKNOWN",DndPhysicalPosition.read(missing).evidence().getString("point"));
    }

    @Test public void restoredInterruptionRejectsDifferentConfirmedPosition()throws Exception{
        JSONObject hall=room().put("location","Salão da pousada");
        JSONObject test=new JSONObject();
        test.put("required",true);
        DndPhysicalPosition.bindInterruption(test,hall,"Antes de subir pro meu quarto, tento ouvir.");
        JSONObject recovered=new JSONObject(test.toString());
        assertTrue(DndPhysicalPosition.stillAtInterruption(recovered,hall));
        assertFalse(DndPhysicalPosition.stillAtInterruption(recovered,room()));
        assertFalse(DndPhysicalPosition.stillAtInterruption(recovered,hall.put("hex_id","DO41")));
        assertTrue(DndPhysicalPosition.stillAtInterruption(new JSONObject(),room()));
    }
}
