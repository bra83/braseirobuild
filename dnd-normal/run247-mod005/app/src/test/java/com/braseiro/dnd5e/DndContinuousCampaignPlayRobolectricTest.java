package com.braseiro.dnd5e;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.SQLiteMode;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * Homologação contínua da campanha Braseiro D&D Normal (Cenários A a K).
 * Testa ponta-a-ponta a Pousada Marco do Percurso em DO40, Kvothe, Kote, Bast,
 * diálogo, GM_HELP, teste de Percepção obrigatório, consumo do dado, entrada no quarto,
 * checkpoint e rewind no Diário, idempotência de retry e integridade Strixhaven.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public final class DndContinuousCampaignPlayRobolectricTest {

    private Context context;
    private AppDb db;
    private String dbName;
    private CampaignSafetyManager safety;

    @Before
    public void setup() throws Exception {
        context = RuntimeEnvironment.getApplication();
        dbName = "continuous_campaign_" + UUID.randomUUID().toString() + ".db";
        db = new AppDb(context, dbName);
        db.setActiveMapProfile("dnd");
        safety = new CampaignSafetyManager(context, db);

        // Instala POIs de Newarre e Pousada Marco do Percurso em DO40
        NewarreAndWaystoneEngine.install(db);

        // Cria herói principal: Kvothe
        long kvotheId = db.addCharacter("Kvothe", "Humano", "Mago", 1, 10, 10, 14, 12, 16, 13, 15, 12, 13, true, "");
        assertTrue(kvotheId > 0);

        // Cria NPCs da Pousada: Kote e Bast
        db.upsertNpcMemoryChecked(new JSONObject().put("name", "Kote").put("role", "estalajadeiro").put("last_seen", "Pousada Marco do Percurso").put("active", 1));
        db.upsertNpcMemoryChecked(new JSONObject().put("name", "Bast").put("role", "ajudante").put("last_seen", "Pousada Marco do Percurso").put("active", 1));
    }

    @After
    public void tearDown() {
        if (db != null) db.close();
        context.deleteDatabase(dbName);
    }

    private List<JSONObject> partyHeroes() {
        List<JSONObject> heroes = new ArrayList<JSONObject>();
        for (JSONObject h : db.listCharacters()) {
            if ("Kvothe".equalsIgnoreCase(h.optString("name", ""))) {
                heroes.add(h);
            }
        }
        return heroes;
    }

    private JSONObject bindTestIdentity(JSONObject check, String action) throws Exception {
        JSONObject test = new JSONObject(check.toString());
        for (String k : new String[]{"test_key", "consequence_key", "action_signature", "scene_fingerprint", "campaign_fingerprint", "target_signature", "source_rule_id", "procedure_id"}) {
            if (!test.has(k) || test.optString(k).isEmpty()) {
                test.put(k, k + "-" + IntegrityHash.sha256(action));
            }
        }
        test.put("action", action);
        return test;
    }

    @Test
    public void fourInPlayHeroesCanDeclareActionsWithLegacyFounderOnly() throws Exception {
        PartyDirector director=new PartyDirector(db);
        director.ensureFounderMembership();
        assertEquals(1,director.activeHeroRoster().size());
        long auri=db.addCharacter("Auri","Elfa","Druida",3,20,20,14,12,16,13,15,12,13,true,"");
        long wilem=db.addCharacter("Wilem","Anão","Bárbaro",3,30,30,14,12,16,13,15,12,13,true,"");
        long simmon=db.addCharacter("Simmon","Golias","Monge",3,25,25,14,12,16,13,15,12,13,true,"");
        assertTrue(auri>0&&wilem>0&&simmon>0);
        assertEquals(4,db.listActiveCharacters().size());
        assertEquals(4,director.activeHeroRoster().size());
        assertEquals(1,db.listPartyMemberships("active",100).size());
        for(JSONObject hero:director.activeHeroRoster())
            assertTrue(director.queueAction(hero.getLong("id"),"Observo o salão.")>0);
        assertEquals(4,director.queuedActions().length());
        db.close();db=new AppDb(context,dbName);db.setActiveMapProfile("dnd");
        assertEquals(4,new PartyDirector(db).activeHeroRoster().size());
        assertEquals(4,new PartyDirector(db).queuedActions().length());
    }

    @Test
    public void testContinuousPlayScenariosAThroughK() throws Exception {
        // =========================================================================
        // SCENARIO A: Abertura na Pousada Marco do Percurso (DO40) com Kvothe, Kote e Bast
        // =========================================================================
        JSONObject scene = db.getSceneState();
        scene.put("location", "Pousada Marco do Percurso")
             .put("hex_id", "DO40")
             .put("weather", "Tempo fresco e céu limpo")
             .put("day_number", 1)
             .put("clock_hour", 14.0)
             .put("time_of_day", "Tarde");
        JSONArray initialNpcs = new JSONArray()
                .put(new JSONObject().put("name", "Kote").put("role", "estalajadeiro"))
                .put(new JSONObject().put("name", "Bast").put("role", "ajudante"));
        scene.put("present_npcs", initialNpcs);
        db.saveSceneStateChecked(scene);

        String openingAction = "ABERTURA DA AVENTURA PRINCIPAL IMPORTADA: local inicial obrigatório Pousada Marco do Percurso no hex DO40. INÍCIO AUTOMÁTICO — ABERTURA DE HISTÓRIA.";
        DndTurnEngine.Request reqA = DndTurnEngine.route(openingAction, "PLAYER_ACTION", db.getSceneState(), partyHeroes());
        assertEquals(DndTurnEngine.Route.OPENING, reqA.route);
        assertFalse(reqA.frozen);

        String openingTurnId = DndTurnEngine.turnId("open-turn-1", false);
        String directCommitIdA = DndTurnEngine.directCommitId(openingTurnId);
        String openingNarration = "Kvothe, você e seus companheiros encontram-se no salão da Pousada Marco do Percurso, em Newarre, no Vale do Dessarin. Kote permanece atrás do balcão, secando pacientemente uma caneca de estanho, enquanto Bast organiza algumas garrafas na prateleira lateral e observa de soslaio. O aroma de pão recém-assado e cidra suave preenche o ambiente acolhedor. O que vocês fazem?";
        String openingOptions = new JSONArray()
                .put(new JSONObject().put("label", "Conversar com Kote sobre notícias").put("description", "Aproximar-se do balcão e perguntar sobre viajantes na estrada."))
                .put(new JSONObject().put("label", "Observar Bast").put("description", "Notar o comportamento quieto do ajudante do estalajadeiro."))
                .put(new JSONObject().put("label", "Subir para o quarto").put("description", "Ir até o corredor superior para acomodar a bagagem."))
                .toString();

        boolean committedA = DndTurnEngine.commitDirectStory(db, directCommitIdA, openingAction, openingNarration, "Salão rústico de madeira com lareira e balcão de carvalho.", openingOptions, "", "[]");
        assertTrue("Abertura deve ser gravada com sucesso", committedA);
        assertTrue(db.isSceneCommitCommitted(directCommitIdA));
        assertEquals(openingNarration, db.getStoryState().optString("last_narration"));

        // Adiciona registro no Diário para checkpoint de cena
        long jA = db.addJournal("Pousada Marco do Percurso — Chegada", "AÇÃO DECLARADA:\n" + openingAction + "\n\nNARRAÇÃO DO MESTRE:\n" + openingNarration, "Cena");
        assertTrue(jA > 0);

        // =========================================================================
        // SCENARIO B: Conversa Livre e Diálogo Direto com NPC
        // =========================================================================
        String dialogueAction = "Kvothe: Pergunto a Kote sobre os viajantes recentes na estrada.";
        DndTurnEngine.Request reqB = DndTurnEngine.route(dialogueAction, "PLAYER_ACTION", db.getSceneState(), partyHeroes());
        assertEquals(DndTurnEngine.Route.DIALOGUE, reqB.route);
        assertFalse(reqB.frozen);

        String dialogueTurnId = DndTurnEngine.turnId("dialogue-turn-2", false);
        String directCommitIdB = DndTurnEngine.directCommitId(dialogueTurnId);
        String dialogueNarration = "Kote pousa a caneca de estanho sobre o carvalho e responde com voz calma:\n— Poucos viajantes cruzaram o vale nos últimos dias, Kvothe. Uma carroça vinda do sul parou ao entardecer de ontem, mas seguiu viagem antes da alvorada. Há murmúrios sobre patrulhas incomuns perto da floresta.\nO que vocês fazem?";
        boolean committedB = DndTurnEngine.commitDirectStory(db, directCommitIdB, dialogueAction, dialogueNarration, "", openingOptions, "", "[]");
        assertTrue(committedB);
        assertTrue(db.isSceneCommitCommitted(directCommitIdB));
        assertEquals(dialogueNarration, db.getStoryState().optString("last_narration"));

        // =========================================================================
        // SCENARIO C: Consulta GM_HELP que NÃO avança a ficção nem o relógio
        // =========================================================================
        double hourBeforeHelp = db.getSceneState().optDouble("clock_hour", 14.0);
        int dayBeforeHelp = db.getSceneState().optInt("day_number", 1);
        String helpQuery = "Como funciona a perícia Percepção quando procuro por alguém escondido?";
        DndTurnEngine.Request reqC = DndTurnEngine.route(helpQuery, "GM_HELP", db.getSceneState(), partyHeroes());
        assertEquals(DndTurnEngine.Route.GM_HELP, reqC.route);
        assertTrue("GM_HELP deve congelar o mundo", reqC.frozen);
        // Verifica que o estado de cena permanece intacto
        assertEquals(hourBeforeHelp, db.getSceneState().optDouble("clock_hour", 14.0), 0.001);
        assertEquals(dayBeforeHelp, db.getSceneState().optInt("day_number", 1));

        // =========================================================================
        // SCENARIO D: Busca Ativa / Percepção na Porta do Quarto
        // =========================================================================
        String searchAction = "Antes de subir pro meu quarto, quero ficar quieto e tentar ouvir se alguém está me vigiando.";
        DndTurnEngine.Request reqD = DndTurnEngine.route(searchAction, "PLAYER_ACTION", db.getSceneState(), partyHeroes());
        assertEquals(DndTurnEngine.Route.SEARCH, reqD.route);

        JSONObject checkPlan = DndTurnEngine.planCheck(reqD, db.getSceneState(), "Kvothe");
        assertTrue(checkPlan.optBoolean("required", false));
        assertEquals("Sabedoria", checkPlan.optString("ability"));
        assertEquals("Percepção", checkPlan.optString("skill"));
        assertEquals(15, checkPlan.optInt("dc"));
        assertEquals("Kvothe", checkPlan.optString("character"));
        assertTrue(checkPlan.has("position_at_interrupt"));

        JSONObject pendingEnvelope = DndTurnEngine.pendingEnvelope(checkPlan);
        assertTrue(DndTurnEngine.matchesCompiledCheck(checkPlan, pendingEnvelope.getJSONObject("pending_test")));
        checkPlan = bindTestIdentity(checkPlan, searchAction);

        // Grava teste pendente no story state
        String pendingId = DndTurnEngine.turnId("pending-turn-4", false);
        String directCommitIdD = DndTurnEngine.directCommitId(pendingId);
        boolean committedD = DndTurnEngine.commitDirectStory(db, directCommitIdD, searchAction, pendingEnvelope.getString("narration"), "", "[]", checkPlan.toString(), "[]");
        assertTrue(committedD);
        assertTrue(DndRollContinuation.pending(db).optBoolean("required", false));

        // =========================================================================
        // SCENARIO E: Rolagem Persistida e Resistente a Reabertura e Adulteração
        // =========================================================================
        JSONObject pendingCheck = DndRollContinuation.pending(db);
        assertTrue(pendingCheck.length() > 0);
        JSONObject rollContext = new JSONObject(pendingCheck.toString())
                .put("actor_name", "Kvothe")
                .put("outcome", "success")
                .put("natural_roll", 16)
                .put("modifier", 2)
                .put("roll_mode", "Normal");

        // Registra o dado: 16 natural + 2 = 18 (Sucesso vs CD 15)
        JSONObject firstRoll = DndRollContinuation.record(db, pendingCheck, "d20+2", "16+2", 18, rollContext);
        assertEquals(18, firstRoll.optInt("total"));

        // Tentativa de substituir por segunda rolagem deve devolver o primeiro dado
        JSONObject secondRoll = DndRollContinuation.record(db, pendingCheck, "d20+2", "5+2", 7, new JSONObject(rollContext.toString()).put("outcome", "failure"));
        assertEquals("O primeiro dado registrado deve prevalecer", firstRoll.getLong("id"), secondRoll.getLong("id"));
        assertEquals(18, secondRoll.optInt("total"));

        // Reabre o banco SQLite e verifica persistência
        db.close();
        db = new AppDb(context, dbName);
        db.setActiveMapProfile("dnd");
        safety = new CampaignSafetyManager(context, db);

        JSONObject recoveredPending = DndRollContinuation.pending(db);
        JSONObject recoveredReceipt = DndRollContinuation.receipt(db, recoveredPending);
        assertEquals(firstRoll.getLong("id"), recoveredReceipt.getLong("id"));
        assertEquals(18, recoveredReceipt.optInt("total"));

        // =========================================================================
        // SCENARIO F: Consumo do Dado e Avanço para Diante da Porta do Quarto (ROOM_THRESHOLD)
        // =========================================================================
        String resolution = DndRollContinuation.resolution(recoveredPending, recoveredReceipt);
        assertTrue(resolution.contains("resultado=success"));
        assertTrue(resolution.contains("total=18"));

        final JSONObject boundReceipt = DndRollContinuation.requireBoundReceipt(db, resolution);
        assertEquals(firstRoll.getLong("id"), boundReceipt.getLong("id"));

        // Adulteração do total deve ser rejeitada
        try {
            DndRollContinuation.requireBoundReceipt(db, resolution.replace("total=18", "total=20"));
            fail("Resolução adulterada deve ser rejeitada.");
        } catch (IllegalStateException expected) {}

        String settleTurnId = DndTurnEngine.turnId("settle-turn-5", false);
        String directCommitIdF = DndTurnEngine.directCommitId(settleTurnId);
        String consequenceNarration = "Kvothe, você sobe silenciosamente as escadas de madeira e para no corredor diante da porta do seu quarto. Concentrando a audição, você nota o sussurro abafado de tecidos e passos leves no interior do aposento. O que vocês fazem?";

        // Atualiza a posição para o umbral da porta (ROOM_THRESHOLD)
        DndPhysicalPosition.Position beforeThreshold = DndPhysicalPosition.read(db.getSceneState());
        String acceptedThresholdLoc = DndPhysicalPosition.acceptedLocalLocation(beforeThreshold, "Diante da porta do quarto", "subo diante da porta do quarto");
        assertEquals("Diante da porta do quarto", acceptedThresholdLoc);

        JSONObject nextScene = db.getSceneState();
        nextScene.put("location", acceptedThresholdLoc);
        db.saveSceneStateChecked(nextScene);

        boolean committedF = DndTurnEngine.commitDirectStory(db, directCommitIdF, resolution, consequenceNarration, "", openingOptions, "", "[]", () -> {
            DndRollContinuation.consumeBoundReceipt(db, boundReceipt);
        });
        assertTrue(committedF);
        // Verifica que o dado foi consumido e o teste pendente foi limpo
        assertTrue(db.getDiceHistoryById(firstRoll.getLong("id")).optLong("consumed_at") > 0);
        assertEquals(0, DndRollContinuation.pending(db).length());

        // =========================================================================
        // SCENARIO G: Entrada no Quarto (ROOM) e Autoridade Topológica
        // =========================================================================
        String roomEntryAction = "Abro a porta e entro no quarto com cuidado.";
        assertTrue(DndPhysicalPosition.explicitRoomEntry(roomEntryAction));

        DndPhysicalPosition.Position beforeRoom = DndPhysicalPosition.read(db.getSceneState());
        assertEquals(DndPhysicalPosition.Point.ROOM_THRESHOLD, beforeRoom.point);

        String enteredRoomLoc = DndPhysicalPosition.acceptedLocalLocation(beforeRoom, "Quarto", roomEntryAction);
        assertEquals("Quarto", enteredRoomLoc);

        // Se uma proposta tentar desviar a localização para fora ou outro hex, DndPhysicalPosition rejeita
        String rejectedDrift = DndPhysicalPosition.acceptedLocalLocation(DndPhysicalPosition.read(db.getSceneState()), "Praça Central de Waterdeep", "abro a porta");
        assertNotEquals("Praça Central de Waterdeep", rejectedDrift);

        JSONObject roomScene = db.getSceneState();
        roomScene.put("location", enteredRoomLoc);
        db.saveSceneStateChecked(roomScene);

        String roomTurnId = DndTurnEngine.turnId("room-turn-6", false);
        String directCommitIdG = DndTurnEngine.directCommitId(roomTurnId);
        String roomNarration = "Kvothe, ao empurrar a porta entreaberta e entrar no quarto, você avista Bast agachado perto do baú de viagem, segurando um livro fechado. Ele ergue os olhos rapidamente, surpreso com a sua aproximação silenciosa. O que vocês fazem?";
        boolean committedG = DndTurnEngine.commitDirectStory(db, directCommitIdG, roomEntryAction, roomNarration, "", openingOptions, "", "[]");
        assertTrue(committedG);
        assertEquals(enteredRoomLoc, db.getSceneState().optString("location"));

        // =========================================================================
        // SCENARIO H: Checkpoint do Diário e Retorno / Rewind Íntegro
        // =========================================================================
        // Cria entrada no Diário para a cena no quarto
        long jRoom = db.addJournal("Quarto na Pousada — Flagrante de Bast", "AÇÃO DECLARADA:\n" + roomEntryAction + "\n\nNARRAÇÃO DO MESTRE:\n" + roomNarration, "Cena");
        assertTrue(jRoom > 0);

        long currentRevision = db.getStoryState().optLong("updated_at", 0L);
        assertTrue(currentRevision > 0);

        // Captura checkpoint da cena
        safety.captureJournalScene(currentRevision);

        // Simula uma mutação indesejada na história
        String accidentalNarration = "Um incêndio acidental destrói o quarto.";
        db.saveStoryState(true, accidentalNarration, "", "[]", "", "fogo");
        assertEquals(accidentalNarration, db.getStoryState().optString("last_narration"));

        JSONObject journalEntryToRestore = null;
        for (JSONObject entry : db.listJournal()) {
            if (entry.optLong("id") == jRoom) {
                journalEntryToRestore = entry;
                break;
            }
        }
        assertNotNull("Registro do Diário deve existir", journalEntryToRestore);
        safety.restoreJournalScene(journalEntryToRestore);

        // Verifica restauração íntegra da narração e da cena
        assertEquals("A história deve ser restaurada exatamente ao ponto do checkpoint", roomNarration, db.getStoryState().optString("last_narration"));
        assertEquals("Quarto", db.getSceneState().optString("location"));

        // =========================================================================
        // SCENARIO I: Contingência Offline e Idempotência de Repetição (Retry)
        // =========================================================================
        String retryTurnId = DndTurnEngine.turnId("retry-turn-7", false);
        String stableRetryTurnId = DndTurnEngine.turnId(retryTurnId, true);
        assertEquals("Mesmo turn_id em repetição", retryTurnId, stableRetryTurnId);

        String directCommitIdI = DndTurnEngine.directCommitId(retryTurnId);
        String stableCommitIdI = DndTurnEngine.directCommitId(stableRetryTurnId);
        assertEquals(directCommitIdI, stableCommitIdI);

        boolean firstAttempt = DndTurnEngine.commitDirectStory(db, directCommitIdI, "Observo Bast", "Bast guarda o livro.", "", "[]", "", "[]");
        assertTrue(firstAttempt);
        boolean duplicateAttempt = DndTurnEngine.commitDirectStory(db, stableCommitIdI, "Observo Bast", "Texto duplicado ignorado.", "", "[]", "", "[]");
        assertFalse("Tentativa duplicada com o mesmo commit ID não pode regravar", duplicateAttempt);
        assertEquals("Bast guarda o livro.", db.getStoryState().optString("last_narration"));

        // =========================================================================
        // SCENARIO J: Integridade da Campanha em Contexto Strixhaven
        // =========================================================================
        // Ativa o perfil Strixhaven na cena para testar compatibilidade de checkpoint
        JSONObject strixScene = db.getSceneState();
        strixScene.put("adventure_profile", "strixhaven_curriculum");
        db.saveSceneStateChecked(strixScene);

        long jStrix = db.addJournal("Strixhaven — Ponto Seguro", "AÇÃO DECLARADA:\nEstudo.\n\nNARRAÇÃO DO MESTRE:\nKvothe estuda na biblioteca.", "Cena");
        assertTrue(jStrix > 0);
        long strixRevision = db.getStoryState().optLong("updated_at", 0L);
        safety.captureJournalScene(strixRevision);

        // =========================================================================
        // SCENARIO K: Ação Longa com Avanço Determinístico de Tempo
        // =========================================================================
        String longAction = "Passo 2 horas no quarto lendo as anotações.";
        double minutes = SceneActionClock.minutesFor(longAction);
        assertEquals(120.0, minutes, 0.001);

        JSONObject preClock = db.getSceneState();
        double startHour = preClock.optDouble("clock_hour", 14.0);
        int startDay = preClock.optInt("day_number", 1);

        double totalHours = startHour + (minutes / 60.0);
        int expectedDay = startDay + (int) Math.floor(totalHours / 24.0);
        double expectedHour = totalHours % 24.0;

        JSONObject postClock = new JSONObject(preClock.toString());
        postClock.put("clock_hour", expectedHour);
        postClock.put("day_number", expectedDay);
        postClock.put("time_of_day", SceneTemporalResolver.labelForHour(expectedHour));
        postClock.put("lighting", SceneTemporalResolver.resolveLighting(SceneTemporalResolver.labelForHour(expectedHour), "", ""));
        db.saveSceneStateChecked(postClock);

        assertEquals(expectedHour, db.getSceneState().optDouble("clock_hour", 0.0), 0.01);
        assertEquals(expectedDay, db.getSceneState().optInt("day_number", 1));

        // Verificação final de integridade do banco: zero falhas de integridade
        JSONObject finalHealth = db.healthCheck();
        assertTrue("O banco de dados deve permanecer 100% íntegro", finalHealth.optBoolean("healthy", false));
    }
}
