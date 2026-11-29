package com.braseiro.dnd5e;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
public class SceneWeatherContinuityTest {
    @Test public void reportedDialogueAndObservationAgreeWithClearWeather()throws Exception{
        JSONObject prior=new JSONObject().put("weather","Céu limpo");
        String before=prior.toString();
        JSONObject env=new JSONObject().put("narration","Wilem: — Descansem, mas não espere quietude enquanto o vento continuar arrastando telhas.").put("scene_state",new JSONObject().put("weather","Tempestade"));
        SceneWeatherContinuity.reconcile(env,prior,"Converso com Wilem.",false);
        assertEquals("Céu limpo",env.getJSONObject("scene_state").getString("weather"));
        assertFalse(env.getString("narration").contains("arrastando telhas"));
        assertTrue(env.getString("narration").contains("Descansem"));
        assertTrue(SceneWeatherContinuity.isWeatherQuestion("Como está o clima?"));
        assertEquals("Neste momento, o clima registrado é: Céu limpo.",SceneWeatherContinuity.answer(prior));
        assertEquals(before,prior.toString());
    }
    @Test public void weatherCanChangeAndConditionalSpeechSurvives()throws Exception{
        JSONObject prior=new JSONObject().put("weather","Céu limpo");
        JSONObject env=new JSONObject().put("narration","A chuva começa.").put("scene_state",new JSONObject().put("weather","Chuva"));
        SceneWeatherContinuity.reconcile(env,prior,"Espero uma hora.",false);
        assertEquals("Chuva",env.getJSONObject("scene_state").getString("weather"));
        assertEquals("A chuva começa.",env.getString("narration"));
        assertEquals("Se chover, entraremos.",SceneWeatherContinuity.repair("Se chover, entraremos.","Céu limpo"));
        assertFalse(SceneWeatherContinuity.isWeatherQuestion("Kote, como está o clima?"));
        assertFalse(SceneWeatherContinuity.isWeatherQuestion("Está chovendo? Se não, vamos sair."));
    }
}
