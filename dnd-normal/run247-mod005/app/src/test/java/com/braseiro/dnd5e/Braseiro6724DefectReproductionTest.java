package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * Automated reproductions and 40-scenario acceptance regressions for Braseiro D&D 6.7.24.
 */
public final class Braseiro6724DefectReproductionTest {

    private static final String VALID_STORY = "Kvothe, você aponta a estrada.\nKote: — A ponte cedeu ontem.";
    private static final String VALID_RAW = VALID_STORY + "\n" + SceneReply.END
            + "\n{\"protocol_version\":1,\"pending_test\":null,\"scene_state\":{},\"combat\":{\"action\":\"none\"},"
            + "\"state_updates\":[],\"npc_updates\":[],\"options\":[],\"companion_opinions\":[]}";

    @Test
    public void defect01_singleCallAllowedWhenBalanceCoversOneCallAndReproduces15840Deficit() {
        int first = 20000;
        int retry = 20000;
        long charsLeft = (long) first + retry - 15840L;
        assertEquals("", RemoteMasterTransportPolicy.budgetProblem(1, charsLeft, first, retry));

        assertEquals("", RemoteMasterTransportPolicy.singleAttemptBudgetProblem(1, 20000L, 20000));
        String oneBelow = RemoteMasterTransportPolicy.singleAttemptBudgetProblem(1, 19999L, 20000);
        assertTrue(oneBelow.contains("Limite local atingido") && oneBelow.contains("faltam 1 "));

        String deficit15840 = RemoteMasterTransportPolicy.singleAttemptBudgetProblem(1, 4160L, 20000);
        assertTrue(deficit15840.contains("Limite local atingido") && deficit15840.contains("15840"));
    }

    @Test
    public void defect02_sceneReplyHandlesAngleBracketsInProseAndFencedJsonMetadata() throws Exception {
        String story = "Kvothe, você marca o trecho <norte> da estrada.\nKote: — A ponte cedeu ontem.";
        String fenced = story + "\n" + SceneReply.END + "\n```json\n"
                + "{\"protocol_version\":1,\"pending_test\":null,\"scene_state\":{},\"combat\":{\"action\":\"none\"},"
                + "\"state_updates\":[],\"npc_updates\":[],\"options\":[],\"companion_opinions\":[]}\n```";
        assertEquals(story, SceneReply.preview(fenced));
        JSONObject env = new JSONObject(SceneReply.complete(fenced));
        assertEquals(story, env.getString("narration"));
    }

    @Test
    public void defect03_proseTurnBodyPreservesMaxOutputTokensHeadroomAndThinkingConfig() throws Exception {
        JSONObject base = new JSONObject()
                .put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", "Base"))))
                .put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", new JSONArray().put(new JSONObject().put("text", "Ação")))))
                .put("generationConfig", new JSONObject().put("maxOutputTokens", 1800).put("responseMimeType", "application/json"));
        JSONObject prepared = GeminiService.turnBody(base, "gemini-3.5-flash", false);
        assertTrue(prepared.getJSONObject("generationConfig").optInt("maxOutputTokens", 0) >= 16384);

        JSONObject prosePrepared = GeminiService.prepareProseTurnBody(base, "gemini-3.5-flash", false);
        assertEquals("text/plain", prosePrepared.getJSONObject("generationConfig").optString("responseMimeType"));
        assertTrue(prosePrepared.getJSONObject("generationConfig").optInt("maxOutputTokens", 0) >= 16384);

        GeminiService.applyTurnThinking(prosePrepared, "gemini-3.5-flash");
        assertEquals("LOW", prosePrepared.getJSONObject("generationConfig").getJSONObject("thinkingConfig").getString("thinkingLevel"));

        JSONObject g25 = GeminiService.prepareProseTurnBody(base, "gemini-2.5-flash", false);
        assertTrue(g25.getJSONObject("generationConfig").optInt("maxOutputTokens", 0) >= 8192);
        GeminiService.applyTurnThinking(g25, "gemini-2.5-flash");
        assertEquals(1024, g25.getJSONObject("generationConfig").getJSONObject("thinkingConfig").getInt("thinkingBudget"));
    }

    @Test
    public void defect04_structuredPerActorOutcomesPassWithoutVerbRegexDependency() throws Exception {
        Map<String, String> actions = new LinkedHashMap<>();
        actions.put("Kvothe", "Troco um olhar silencioso com o estalajadeiro.");
        actions.put("Wilem", "Permaneço em vigília discreta junto ao pilar.");
        actions.put("Auri", "Deixo a pétala sobre o peitoril.");
        actions.put("Simmon", "Anoto o trajeto no verso do pergaminho.");
        String batch = PartyTurnBatch.build(actions);

        // Prose intentionally avoids hardcoded regex verb list; resolution is verified via structured individual_results!
        String narration = "Kvothe cruza o olhar com Kote por um instante calmo.\n"
                + "Wilem mantém a postura firme junto ao pilar de carvalho.\n"
                + "Auri pousa a pétala seca na madeira úmida da janela.\n"
                + "Simmon rabisca as curvas do rio no verso do mapa.";
        JSONArray results = new JSONArray()
                .put(new JSONObject().put("character", "Kvothe").put("status", "partial")
                        .put("summary", "Kote retribui o olhar sem falar").put("evidence", "cruza o olhar com Kote"))
                .put(new JSONObject().put("character", "Wilem").put("status", "no_effect")
                        .put("summary", "Nenhuma ameaça visível no salão").put("evidence", "mantém a postura firme"))
                .put(new JSONObject().put("character", "Auri").put("status", "success")
                        .put("summary", "Pétala deixada no peitoril").put("evidence", "pousa a pétala seca"))
                .put(new JSONObject().put("character", "Simmon").put("status", "success")
                        .put("summary", "Trajeto registrado no pergaminho").put("evidence", "rabisca as curvas do rio"));

        JSONObject env = new JSONObject().put("narration", narration).put("individual_results", results);
        List<String> review = new ArrayList<>();
        assertEquals("", PartyResolution.blocker(batch, env, null, review));
        assertTrue("Structured per-actor outcomes must resolve cleanly without review: " + review, review.isEmpty());

        // Attempt-only structured summary is still rejected!
        JSONArray fakeResults = new JSONArray()
                .put(new JSONObject().put("character", "Kvothe").put("status", "success")
                        .put("summary", "Vou tentar verificar depois").put("evidence", "vou verificar"));
        JSONObject fakeEnv = new JSONObject().put("narration", "Kvothe vai verificar depois.").put("individual_results", fakeResults);
        assertFalse(PartyResolution.blocker(batch, fakeEnv, null, review).isEmpty());
    }

    @Test
    public void defect04b_batchResolutionAcceptsNaturalProseAndCrossParagraphKoteReply() throws Exception {
        Map<String, String> actions = new LinkedHashMap<>();
        actions.put("Kvothe", "Pergunto a Kote se a estrada está livre.");
        actions.put("Wilem", "Acomodo o caldeirão perto da lareira.");
        String batch = PartyTurnBatch.build(actions);

        String narration = "Perto do balcão, Kvothe faz a pergunta sobre a estrada de Newarre.\n"
                + "Kote: — A estrada ao sul está limpa, Kvothe, mas a ponte do riacho alagou.\n"
                + "Junto à lareira, Wilem firma o caldeirão nas pedras quentes e o caldo começa a aquecer.";
        JSONObject env = new JSONObject().put("narration", narration);
        List<String> review = new ArrayList<>();
        assertEquals("", PartyResolution.blocker(batch, env, null, review));
        assertTrue(review.isEmpty());
    }

    @Test
    public void defect05_unchangedSceneStateIsNotReportedAsGenericEstadoDaCena() throws Exception {
        JSONObject before = new JSONObject()
                .put("location", "Pousada Marco do Percurso")
                .put("weather", "Tempestade")
                .put("clock_hour", 9.6);
        JSONObject unchangedNext = new JSONObject()
                .put("location", "Pousada Marco do Percurso")
                .put("weather", "Tempestade")
                .put("clock_hour", 9.6);
        assertFalse(SceneReview.hasVisibleChanges(before, unchangedNext));
    }

    @Test
    public void defect06_concreteReviewShowsHeroResourceAndItemDiffs() throws Exception {
        JSONObject before = new JSONObject().put("location", "Pousada Marco do Percurso").put("clock_hour", 9.6);
        JSONObject next = new JSONObject().put("location", "Pousada Marco do Percurso").put("clock_hour", 9.7);
        JSONObject env = new JSONObject()
                .put("scene_state", next)
                .put("state_updates", new JSONArray()
                        .put(new JSONObject().put("character", "Auri").put("resource_name", "Forma Selvagem").put("resource_delta", -1))
                        .put(new JSONObject().put("character", "Wilem").put("add_item", "Hortelã silvestre")));
        String summary = SceneReview.describeEnvelope(before, env);
        assertTrue(summary.contains("09:36 → 09:42"));
        assertTrue(summary.contains("Forma Selvagem"));
        assertTrue(summary.contains("Hortelã silvestre"));
        assertFalse(summary.toLowerCase().contains("estado da cena"));
    }

    @Test
    public void matrix18_maxTokensPreservesPartialProseAndExtractsUsageMetadata() throws Exception {
        JSONObject response = new JSONObject()
                .put("usageMetadata", new JSONObject()
                        .put("promptTokenCount", 4200)
                        .put("candidatesTokenCount", 1250)
                        .put("thoughtsTokenCount", 310))
                .put("candidates", new JSONArray().put(new JSONObject()
                        .put("finishReason", "MAX_TOKENS")
                        .put("content", new JSONObject().put("parts", new JSONArray()
                                .put(new JSONObject().put("text", "A chuva açoita as janelas da Pousada Marco do Percurso."))))));
        int[] usage = MasterRemoteRecovery.extractUsage(response);
        assertArrayEquals(new int[]{4200, 1250, 310}, usage);
        try {
            MasterRemoteRecovery.visibleText(response);
            fail("Expected MaxTokensFailure");
        } catch (MasterRemoteRecovery.MaxTokensFailure ex) {
            assertEquals("A chuva açoita as janelas da Pousada Marco do Percurso.", ex.partialText);
        }
    }

    @Test
    public void matrix19_20_21_transportHandles503RetryAfter429QuotaAndModelPriorityPolicy() throws Exception {
        assertEquals(2000L, MasterRemoteRecovery.parseRetryAfterMs("2"));
        assertEquals(15000L, MasterRemoteRecovery.parseRetryAfterMs("120"));
        assertEquals(0L, MasterRemoteRecovery.parseRetryAfterMs(null));

        // Preferred model is always first; sole automatic fallback is flash-lite (never more expensive)
        List<String> order = GeminiTextModelPriority.ordered("gemini-3.5-flash");
        assertEquals(Arrays.asList("gemini-3.5-flash", "gemini-3.5-flash-lite"), order);

        // LocalBudgetFailure is never HTTP 403 and never retries
        List<String> localCalls = new ArrayList<>();
        try {
            MasterRemoteRecovery.sceneTurn(Arrays.asList("flash", "lite"), (m, r, t) -> {
                localCalls.add(m);
                throw new MasterRemoteRecovery.LocalBudgetFailure("Limite local atingido");
            }, true, () -> {});
            fail("Expected LocalBudgetFailure");
        } catch (MasterRemoteRecovery.LocalBudgetFailure ex) {
            assertEquals(0, ex.status);
            assertTrue(ex.localBudget);
            assertEquals(Collections.singletonList("flash"), localCalls);
        }

        // 429 quota exhausted does not retry on single model
        List<String> quotaCalls = new ArrayList<>();
        try {
            MasterRemoteRecovery.sceneTurn(Collections.singletonList("flash"), (m, r, t) -> {
                quotaCalls.add(m);
                throw new MasterRemoteRecovery.Failure(429, "Quota exceeded", 0L, true);
            }, false, () -> {});
            fail("Expected 429 Failure");
        } catch (MasterRemoteRecovery.Failure ex) {
            assertEquals(429, ex.status);
            assertTrue(ex.quotaExhausted);
            assertEquals(1, quotaCalls.size());
        }

        // 503 followed by success recovers cleanly with Retry-After respected
        List<String> calls503 = new ArrayList<>();
        MasterRemoteRecovery.Result recovered = MasterRemoteRecovery.sceneTurn(Arrays.asList("gemini-3.5-flash", "gemini-3.5-flash-lite"), (m, r, t) -> {
            calls503.add(m + "/" + r);
            if ("gemini-3.5-flash".equals(m)) throw new MasterRemoteRecovery.Failure(503, "Service Unavailable", 500L, false);
            return SceneReply.complete(VALID_RAW);
        }, true, () -> calls503.add("discard"));
        assertEquals("gemini-3.5-flash-lite", recovered.model);
        assertEquals(Arrays.asList("gemini-3.5-flash/STREAM", "discard", "gemini-3.5-flash-lite/DIRECT"), calls503);

        // Persistent 503 reports clear overload message
        try {
            MasterRemoteRecovery.sceneTurn(Collections.singletonList("flash"), (m, r, t) -> {
                throw new MasterRemoteRecovery.Failure(503, "Service Unavailable", 500L, false);
            }, false, () -> {});
            fail("Expected 503 Failure");
        } catch (MasterRemoteRecovery.Failure ex) {
            assertEquals(503, ex.status);
            assertTrue(ex.getMessage().contains("503"));
        }
    }

    @Test
    public void matrix02_03_04_15_intentAndWaystoneCastRules() throws Exception {
        JSONObject inn = new JSONObject()
                .put("location", "Pousada Marco do Percurso")
                .put("hex_id", "DO40")
                .put("present_npcs", new JSONArray().put(new JSONObject().put("name", "Kote").put("role", "Estalajadeiro")));
        List<JSONObject> party = Arrays.asList(
                new JSONObject().put("name", "Auri"),
                new JSONObject().put("name", "Kvothe"),
                new JSONObject().put("name", "Simmon"),
                new JSONObject().put("name", "Wilem")
        );

        assertTrue(DndTurnEngine.route("Quem está no salão?", "PLAYER_ACTION", inn, party).frozen);
        assertFalse(DndTurnEngine.route("Pergunto a Kote se a estrada está livre.", "PLAYER_ACTION", inn, party).frozen);
        assertFalse(DndTurnEngine.route("Kvothe: Acalmo os ânimos e convido Simmon para examinar o mapa. Vamos?", "PLAYER_ACTION", inn, party).frozen);
        assertTrue(DndTurnEngine.route("Qual regra rege Percepção passiva?", "PLAYER_ACTION", inn, party).frozen);
        assertEquals("HUMANO", NpcSpeciesLabel.resolve("Kote", inn, null, null));
    }
}
