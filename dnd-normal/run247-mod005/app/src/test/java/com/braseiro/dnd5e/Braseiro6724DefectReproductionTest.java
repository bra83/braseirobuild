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
 * Automated reproductions and acceptance regressions for Braseiro D&D 6.7.24
 * covering confirmed 6.7.23 defects and key scenarios from the 40-case matrix.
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
        long charsLeft = (long) first + retry - 15840L; // 24,160 chars available (> 20,000 needed for 1 call)
        assertEquals("A single call that fits remaining balance must not be blocked",
                "", RemoteMasterTransportPolicy.budgetProblem(1, charsLeft, first, retry));

        // Exact balance for 1 call passes; 1 unit below fails with exact deficit = 1
        assertEquals("", RemoteMasterTransportPolicy.singleAttemptBudgetProblem(1, 20000L, 20000));
        String oneBelow = RemoteMasterTransportPolicy.singleAttemptBudgetProblem(1, 19999L, 20000);
        assertTrue("Expected 'Limite local atingido' and 'faltam 1': " + oneBelow,
                oneBelow.contains("Limite local atingido") && oneBelow.contains("faltam 1 "));

        // Genuine 15,840 deficit for a single attempt reports exact deficit clearly
        String deficit15840 = RemoteMasterTransportPolicy.singleAttemptBudgetProblem(1, 4160L, 20000);
        assertTrue("Expected exact 15840 deficit: " + deficit15840,
                deficit15840.contains("Limite local atingido") && deficit15840.contains("15840"));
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
        assertTrue("gemini-3.x turn must keep >= 16384 output token headroom",
                prepared.getJSONObject("generationConfig").optInt("maxOutputTokens", 0) >= 16384);

        JSONObject prosePrepared = GeminiService.prepareProseTurnBody(base, "gemini-3.5-flash", false);
        assertEquals("text/plain", prosePrepared.getJSONObject("generationConfig").optString("responseMimeType"));
        assertTrue("Prose turn must preserve >= 16384 maxOutputTokens",
                prosePrepared.getJSONObject("generationConfig").optInt("maxOutputTokens", 0) >= 16384);

        GeminiService.applyTurnThinking(prosePrepared, "gemini-3.5-flash");
        assertEquals("LOW", prosePrepared.getJSONObject("generationConfig").getJSONObject("thinkingConfig").getString("thinkingLevel"));

        JSONObject g25 = GeminiService.prepareProseTurnBody(base, "gemini-2.5-flash", false);
        assertTrue("gemini-2.5 turn must keep >= 8192 output token headroom",
                g25.getJSONObject("generationConfig").optInt("maxOutputTokens", 0) >= 8192);
        GeminiService.applyTurnThinking(g25, "gemini-2.5-flash");
        assertEquals(1024, g25.getJSONObject("generationConfig").getJSONObject("thinkingConfig").getInt("thinkingBudget"));
    }

    @Test
    public void defect04_batchResolutionAcceptsNaturalProseAndCrossParagraphKoteReply() throws Exception {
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
        assertTrue("Valid resolved prose must not demand review for Kvothe or Wilem: " + review, review.isEmpty());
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
        assertFalse("Unchanged scene_state must not count as a real scene change",
                SceneReview.hasVisibleChanges(before, unchangedNext));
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
        assertTrue("Should show concrete clock diff 09:36 -> 09:42: " + summary, summary.contains("09:36 → 09:42"));
        assertTrue("Should show Wild Shape cost: " + summary, summary.contains("Forma Selvagem"));
        assertTrue("Should show item received: " + summary, summary.contains("Hortelã silvestre"));
        assertFalse("Must not show generic 'estado da cena': " + summary, summary.toLowerCase().contains("estado da cena"));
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
    public void matrix19_20_21_transportHandles503RetryAfter429QuotaAndLocalBudgetNever403() throws Exception {
        assertEquals(2000L, MasterRemoteRecovery.parseRetryAfterMs("2"));
        assertEquals(15000L, MasterRemoteRecovery.parseRetryAfterMs("120"));
        assertEquals(0L, MasterRemoteRecovery.parseRetryAfterMs(null));

        // LocalBudgetFailure is never HTTP 403 and is never retried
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

        // 02 Question to GM freezes world
        assertTrue(DndTurnEngine.route("Quem está no salão?", "PLAYER_ACTION", inn, party).frozen);
        // 03 Question to Kote is dialogue in scene (does not freeze as GM meta-question)
        assertFalse(DndTurnEngine.route("Pergunto a Kote se a estrada está livre.", "PLAYER_ACTION", inn, party).frozen);
        // 15 Rule consultation freezes world
        assertTrue(DndTurnEngine.route("Qual regra rege Percepção passiva?", "PLAYER_ACTION", inn, party).frozen);
        // 04 Kote species caption resolves to HUMANO
        assertEquals("HUMANO", NpcSpeciesLabel.resolve("Kote", inn, null, null));
    }
}
