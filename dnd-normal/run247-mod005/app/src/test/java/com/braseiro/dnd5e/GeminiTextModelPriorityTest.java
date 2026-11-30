package com.braseiro.dnd5e;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public final class GeminiTextModelPriorityTest {
    @Test public void preferred36FirstAndLiteSecond() {
        List<String> models=GeminiTextModelPriority.ordered("gemini-3.6-flash");
        assertEquals(2,models.size());
        assertEquals("gemini-3.6-flash",models.get(0));
        assertEquals("gemini-3.5-flash-lite",models.get(1));
    }

    @Test public void rememberedWorkingLiteMustNeverPreemptPreference() {
        // Priority is independent of last_text_model_ok; the service must not
        // use old successful models when selecting the current request.
        assertEquals("gemini-3.6-flash",GeminiTextModelPriority.ordered("models/gemini-3.6-flash").get(0));
        assertTrue(GeminiTextModelPriority.isFallback("gemini-3.6-flash","gemini-3.5-flash-lite"));
        assertFalse(GeminiTextModelPriority.isFallback("gemini-3.6-flash","gemini-3.6-flash"));
    }

    @Test public void litePreferenceDoesNotMakeDuplicateCall() {
        List<String> models=GeminiTextModelPriority.ordered("gemini-3.5-flash-lite");
        assertEquals(1,models.size());
        assertEquals("gemini-3.5-flash-lite",models.get(0));
    }

    @Test public void emptyPreferenceUsesLiteAsSafeDefault() {
        List<String> models=GeminiTextModelPriority.ordered("");
        assertEquals(1,models.size());
        assertEquals("gemini-3.5-flash-lite",models.get(0));
    }

    @Test public void model38DetectionDistinguishesTextFromTts() {
        assertTrue(GeminiService.isModel38Text("gemini-3.8-flash"));
        assertTrue(GeminiService.isModel38Text("models/gemini-3.8-flash"));
        assertTrue(GeminiService.isModel38Text("gemini-3.8"));
        assertTrue(GeminiService.isModel38Text("gemini-3.8-pro"));
        assertFalse(GeminiService.isModel38Text("gemini-3.8-flash-tts"));
        assertFalse(GeminiService.isModel38Text("gemini-3.8-flash-lite-tts"));
        assertFalse(GeminiService.isModel38Text("gemini-3.5-flash-lite"));
        assertFalse(GeminiService.isModel38Text("gemini-2.5-flash"));
        assertFalse(GeminiService.isModel38Text(null));
    }

    @Test public void prepareBodyForModelConfiguresThinkingLowExclusivelyFor38() throws Exception {
        org.json.JSONObject original=new org.json.JSONObject();
        org.json.JSONObject config=new org.json.JSONObject();
        config.put("temperature",0.64);
        config.put("topP",0.90);
        config.put("maxOutputTokens",4600);
        config.put("responseMimeType","application/json");
        original.put("generationConfig",config);

        // Model 3.8 receives thinkingConfig: {"thinkingLevel": "LOW"} and removes temperature
        org.json.JSONObject body38=GeminiService.prepareBodyForModel("gemini-3.8-flash",original);
        assertNotNull(body38);
        org.json.JSONObject config38=body38.getJSONObject("generationConfig");
        assertNotNull(config38.optJSONObject("thinkingConfig"));
        assertEquals("LOW",config38.getJSONObject("thinkingConfig").getString("thinkingLevel"));
        assertFalse(config38.has("temperature"));
        assertEquals(0.90,config38.getDouble("topP"),0.001);
        assertEquals(4600,config38.getInt("maxOutputTokens"));

        // Other models (e.g. 3.5 flash-lite) retain temperature and DO NOT have thinkingConfig
        org.json.JSONObject bodyLite=GeminiService.prepareBodyForModel("gemini-3.5-flash-lite",original);
        assertNotNull(bodyLite);
        org.json.JSONObject configLite=bodyLite.getJSONObject("generationConfig");
        assertNull(configLite.optJSONObject("thinkingConfig"));
        assertTrue(configLite.has("temperature"));
        assertEquals(0.64,configLite.getDouble("temperature"),0.001);

        // Fallback from 3.8 to Lite does not leak thinkingConfig to Lite
        org.json.JSONObject bodyFallback=GeminiService.prepareBodyForModel("gemini-3.5-flash-lite",body38);
        assertNotNull(bodyFallback);
        org.json.JSONObject configFallback=bodyFallback.getJSONObject("generationConfig");
        assertNull(configFallback.optJSONObject("thinkingConfig"));
    }
}
