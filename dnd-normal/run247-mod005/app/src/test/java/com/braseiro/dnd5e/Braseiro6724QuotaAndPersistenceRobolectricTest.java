package com.braseiro.dnd5e;

import android.content.Context;
import android.content.SharedPreferences;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

/**
 * Robolectric verification of AiQuotaGovernor atomic reservations, concurrency,
 * release on unsent failure, midnight rollover, unlimited mode, and token tracking.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class Braseiro6724QuotaAndPersistenceRobolectricTest {

    private Context context;
    private SharedPreferences prefs;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
    }

    @Test
    public void atomicReservationSupportsSingleCallConcurrentConflictReleaseAndRollover() {
        AiQuotaGovernor gov = new AiQuotaGovernor(context);
        final int[] day = {2026360};
        gov.setDayKeySupplier(() -> day[0]);

        prefs.edit()
                .putInt("ai_daily_call_limit", 10)
                .putInt("ai_daily_char_limit", 100000)
                .putInt("ai_calls_today", 9)
                .putInt("ai_input_chars_today", 80000)
                .commit();

        // Remaining: 1 call, 20,000 chars -> exact single call MUST succeed
        AiQuotaGovernor.AttemptReservation r1 = gov.reserveAttempt("turn-1", "att-1", 20000);
        assertTrue("Single call fitting exact balance must succeed", r1.allowed);
        assertEquals(0, gov.remainingCalls());
        assertEquals(0L, gov.remainingChars());

        // Concurrent second request while r1 is in flight MUST be blocked atomically
        AiQuotaGovernor.AttemptReservation r2 = gov.reserveAttempt("turn-2", "att-2", 5000);
        assertFalse("Concurrent request exceeding remaining calls must be blocked", r2.allowed);
        assertTrue(r2.message.contains("Limite local atingido"));

        // Releasing r1 (e.g. unsent network failure) restores exact balance
        gov.releaseAttempt("att-1");
        assertEquals(1, gov.remainingCalls());
        assertEquals(20000L, gov.remainingChars());

        // Confirming attempt once records calls, chars, and usageMetadata tokens idempotently
        AiQuotaGovernor.AttemptReservation r3 = gov.reserveAttempt("turn-1", "att-3", 15000);
        assertTrue(r3.allowed);
        gov.confirmAttempt("att-3", 14800, 1200, 3500, 420, 180);
        gov.confirmAttempt("att-3", 14800, 1200, 3500, 420, 180); // idempotent duplicate
        assertEquals(10, gov.callsToday());
        assertEquals(94800, gov.inputCharsToday());
        assertEquals(3500, gov.promptTokensToday());
        assertEquals(420, gov.outputTokensToday());
        assertEquals(180, gov.thinkingTokensToday());

        // Midnight rollover resets counters cleanly
        day[0] = 2026361;
        gov.resetIfNewDay();
        assertEquals(0, gov.callsToday());
        assertEquals(0, gov.inputCharsToday());
        assertEquals(0, gov.promptTokensToday());
    }

    @Test
    public void unlimitedLocalBudgetAllowsCallsWithoutBlocking() {
        AiQuotaGovernor gov = new AiQuotaGovernor(context);
        prefs.edit()
                .putInt("ai_daily_call_limit", 10)
                .putInt("ai_daily_char_limit", 100000)
                .putInt("ai_daily_tts_limit", 2)
                .putInt("ai_calls_today", 10)
                .putInt("ai_input_chars_today", 100000)
                .putInt("ai_tts_calls_today", 2)
                .commit();

        assertFalse(gov.canCall(1000));
        assertFalse(gov.canCallTts(1));
        assertTrue(gov.economyMode());
        assertTrue(gov.criticalMode());

        gov.setLocalBudgetEnabled(false);
        assertTrue("Unlimited local budget must allow text calls", gov.canCall(500000));
        assertTrue("Unlimited local budget must allow TTS calls", gov.canCallTts(10));
        assertFalse("Unlimited local budget must disable economy throttling", gov.economyMode());
        assertFalse("Unlimited local budget must disable critical throttling", gov.criticalMode());

        AiQuotaGovernor.AttemptReservation res = gov.reserveAttempt("turn-u", "att-u", 500000);
        assertTrue(res.allowed);
        assertTrue(res.unlimited);
        // Unsent release does NOT increment callsToday
        int beforeCalls = gov.callsToday();
        gov.releaseAttempt("att-u");
        assertEquals(beforeCalls, gov.callsToday());
    }

    @Test public void lateCallbackAndNegativeSentinelCannotChargeUnsentRequest(){
        AiQuotaGovernor g=new AiQuotaGovernor(context);
        assertTrue(g.reserveAttempt("t","aborted",300).allowed);
        g.releaseAttempt("aborted");
        g.confirmAttempt("aborted",300,10,0,0,0);
        g.recordCall(-1,220);
        assertEquals(0,g.callsToday());
        assertTrue(g.reserveAttempt("t","sent",300).allowed);
        g.confirmAttempt("sent",300,10,0,0,0);
        g.releaseAttempt("sent");
        assertEquals(1,g.callsToday());
        assertEquals(300,g.inputCharsToday());
    }

    @Test public void durableJournalAndPendingRollSurviveReopen()throws Exception{
        String file="party-reopen-6725.db";
        AppDb db=new AppDb(context,file);
        try{
            db.getStoryState();
            db.saveStoryState(true,"Chuva na pousada","","[]","{\"character\":\"Simmon\"}","Ouvir passos");
            db.addJournalChecked("Pousada","Ervas de Auri","Nota");
            db.close();
            db=new AppDb(context,file);
            assertEquals("Chuva na pousada",db.getStoryState().getString("last_narration"));
            assertEquals("Simmon",new org.json.JSONObject(db.getStoryState().getString("pending_test_json")).getString("character"));
            int count=0;
            for(org.json.JSONObject row:db.listJournal())if("Ervas de Auri".equals(row.optString("body")))count++;
            assertEquals(1,count);
        }finally{db.close();context.deleteDatabase(file);}
    }
}
