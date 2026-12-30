package com.braseiro.dnd5e;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.util.Calendar;

/**
 * Orçamento local de chamadas do Gemini. Não tenta adivinhar a cota do Google:
 * impede chamadas duplicadas, limita reparos automáticos e reduz o tamanho dos
 * prompts antes que o aplicativo atinja uma cota diária configurável.
 */
public final class AiQuotaGovernor {
    private final SharedPreferences prefs;
    private static final int DEFAULT_CALL_LIMIT=80;
    private static final int DEFAULT_CHAR_LIMIT=900000;
    private static final int DEFAULT_TTS_LIMIT=150;
    static final String PREF_BUDGET_ENABLED="ai_local_budget_enabled";
    static final String PREF_RECOVERY_POLICY="ai_recovery_policy";
    public static final String RECOVERY_AUTO="auto";
    public static final String RECOVERY_CONFIRM="confirm";
    public static final String RECOVERY_OFF="off";

    public static final class AttemptReservation {
        public final String turnId;
        public final String attemptId;
        public final boolean allowed;
        public final boolean unlimited;
        public final int reservedChars;
        public final int remainingCalls;
        public final long remainingChars;
        public final long deficitChars;
        public final String message;

        AttemptReservation(String turnId,String attemptId,boolean allowed,boolean unlimited,
                           int reservedChars,int remainingCalls,long remainingChars,long deficitChars,String message){
            this.turnId=turnId;this.attemptId=attemptId;this.allowed=allowed;this.unlimited=unlimited;
            this.reservedChars=reservedChars;this.remainingCalls=remainingCalls;
            this.remainingChars=remainingChars;this.deficitChars=deficitChars;this.message=message==null?"":message;
        }
    }

    private static final class PendingAttempt {
        final String turnId;
        final int estimatedChars;
        final int dayKey;
        PendingAttempt(String turnId,int estimatedChars,int dayKey){
            this.turnId=turnId;this.estimatedChars=Math.max(0,estimatedChars);this.dayKey=dayKey;
        }
    }

    private final java.util.LinkedHashMap<String,PendingAttempt> inflight=new java.util.LinkedHashMap<>();
    private final java.util.LinkedHashSet<String> committedAttempts=new java.util.LinkedHashSet<>();
    private java.util.function.IntSupplier dayKeySupplier=AiQuotaGovernor::systemDayKey;

    public AiQuotaGovernor(Context context){
        prefs=context.getApplicationContext().getSharedPreferences("settings",Context.MODE_PRIVATE);
        resetIfNewDay();
    }

    /** Package-private clock hook for deterministic midnight rollover tests. */
    synchronized void setDayKeySupplier(java.util.function.IntSupplier supplier){
        dayKeySupplier=supplier==null?AiQuotaGovernor::systemDayKey:supplier;
        resetIfNewDay();
    }

    public synchronized void resetIfNewDay(){
        int today=dayKey();int stored=prefs.getInt("ai_budget_day",0);
        if(stored!=today){
            inflight.clear();
            committedAttempts.clear();
            prefs.edit()
                .putInt("ai_budget_day",today)
                .putInt("ai_calls_today",0)
                .putInt("ai_input_chars_today",0)
                .putInt("ai_output_chars_today",0)
                .putInt("ai_tts_calls_today",0)
                .putInt("ai_prompt_tokens_today",0)
                .putInt("ai_output_tokens_today",0)
                .putInt("ai_thinking_tokens_today",0)
                .apply();
        }
    }

    public synchronized boolean isLocalBudgetEnabled(){
        return prefs.getBoolean(PREF_BUDGET_ENABLED,true);
    }

    public synchronized void setLocalBudgetEnabled(boolean enabled){
        prefs.edit().putBoolean(PREF_BUDGET_ENABLED,enabled).apply();
    }

    public synchronized String recoveryPolicy(){
        String value=prefs.getString(PREF_RECOVERY_POLICY,RECOVERY_AUTO);
        if(RECOVERY_CONFIRM.equals(value)||RECOVERY_OFF.equals(value))return value;
        return RECOVERY_AUTO;
    }

    public synchronized void setRecoveryPolicy(String policy){
        String clean=RECOVERY_CONFIRM.equals(policy)||RECOVERY_OFF.equals(policy)?policy:RECOVERY_AUTO;
        prefs.edit().putString(PREF_RECOVERY_POLICY,clean).apply();
    }

    private int reservedCalls(){return inflight.size();}
    private long reservedChars(){
        long sum=0L;
        for(PendingAttempt a:inflight.values())sum+=a.estimatedChars;
        return sum;
    }

    public synchronized int remainingCalls(){
        resetIfNewDay();
        if(!isLocalBudgetEnabled())return Integer.MAX_VALUE;
        return Math.max(0,callLimit()-callsToday()-reservedCalls());
    }

    public synchronized long remainingChars(){
        resetIfNewDay();
        if(!isLocalBudgetEnabled())return Long.MAX_VALUE;
        return Math.max(0L,(long)charLimit()-inputCharsToday()-reservedChars());
    }

    public synchronized AttemptReservation reserveAttempt(String turnId,String attemptId,int estimatedInputChars){
        resetIfNewDay();
        String safeTurn=turnId==null?"":turnId.trim();
        String safeAttempt=(attemptId==null||attemptId.trim().isEmpty())?java.util.UUID.randomUUID().toString():attemptId.trim();
        int needed=Math.max(0,estimatedInputChars);
        if(!isLocalBudgetEnabled()){
            inflight.put(safeAttempt,new PendingAttempt(safeTurn,needed,dayKey()));
            return new AttemptReservation(safeTurn,safeAttempt,true,true,needed,Integer.MAX_VALUE,Long.MAX_VALUE,0L,"");
        }
        if(inflight.containsKey(safeAttempt)){
            return new AttemptReservation(safeTurn,safeAttempt,true,false,needed,remainingCalls(),remainingChars(),0L,"");
        }
        int callsLeft=remainingCalls();
        long charsLeft=remainingChars();
        String problem=RemoteMasterTransportPolicy.singleAttemptBudgetProblem(callsLeft,charsLeft,needed);
        if(!problem.isEmpty()){
            long deficit=Math.max(0L,(long)needed-charsLeft);
            return new AttemptReservation(safeTurn,safeAttempt,false,false,0,callsLeft,charsLeft,deficit,problem);
        }
        inflight.put(safeAttempt,new PendingAttempt(safeTurn,needed,dayKey()));
        return new AttemptReservation(safeTurn,safeAttempt,true,false,needed,remainingCalls(),remainingChars(),0L,"");
    }

    public synchronized void confirmAttempt(String attemptId,int actualInputChars,int actualOutputChars,
                                            int promptTokens,int outputTokens,int thinkingTokens){
        resetIfNewDay();
        String safeAttempt=attemptId==null?"":attemptId.trim();
        if(safeAttempt.isEmpty()||committedAttempts.contains(safeAttempt)||!inflight.containsKey(safeAttempt))return;
        PendingAttempt pending=safeAttempt.isEmpty()?null:inflight.remove(safeAttempt);
        if(!safeAttempt.isEmpty()){
            committedAttempts.add(safeAttempt);
            while(committedAttempts.size()>256){
                java.util.Iterator<String> it=committedAttempts.iterator();
                if(it.hasNext()){it.next();it.remove();}else break;
            }
        }
        int recordedIn=actualInputChars>=0?actualInputChars:(pending==null?0:pending.estimatedChars);
        int recordedOut=Math.max(0,actualOutputChars);
        prefs.edit()
            .putInt("ai_calls_today",callsToday()+1)
            .putInt("ai_input_chars_today",inputCharsToday()+Math.max(0,recordedIn))
            .putInt("ai_output_chars_today",outputCharsToday()+recordedOut)
            .putInt("ai_prompt_tokens_today",promptTokensToday()+Math.max(0,promptTokens))
            .putInt("ai_output_tokens_today",outputTokensToday()+Math.max(0,outputTokens))
            .putInt("ai_thinking_tokens_today",thinkingTokensToday()+Math.max(0,thinkingTokens))
            .apply();
    }

    public synchronized void releaseAttempt(String attemptId){
        if(attemptId==null||attemptId.trim().isEmpty())return;
        inflight.remove(attemptId.trim());
    }

    public synchronized boolean canCall(){return canCall(0);}
    public synchronized boolean canCall(int projectedInputChars){
        resetIfNewDay();
        if(!isLocalBudgetEnabled())return true;
        return remainingCalls()>=1&&remainingChars()>=Math.max(0,projectedInputChars);
    }

    public synchronized boolean economyMode(){
        resetIfNewDay();
        if(!isLocalBudgetEnabled())return false;
        return callsToday()>=Math.max(8,(int)(callLimit()*0.60))||inputCharsToday()>=(int)(charLimit()*0.60);
    }

    public synchronized boolean criticalMode(){
        resetIfNewDay();
        if(!isLocalBudgetEnabled())return false;
        return callsToday()>=Math.max(12,(int)(callLimit()*0.85))||inputCharsToday()>=(int)(charLimit()*0.85);
    }

    public synchronized void recordCall(int inputChars,int outputChars){
        if(inputChars<0)return; // already counted at transport level
        resetIfNewDay();prefs.edit().putInt("ai_calls_today",callsToday()+1).putInt("ai_input_chars_today",inputCharsToday()+Math.max(0,inputChars)).putInt("ai_output_chars_today",outputCharsToday()+Math.max(0,outputChars)).apply();
    }

    public synchronized void recordTokens(int promptTokens,int outputTokens,int thinkingTokens){
        resetIfNewDay();
        if(promptTokens<=0&&outputTokens<=0&&thinkingTokens<=0)return;
        prefs.edit()
            .putInt("ai_prompt_tokens_today",promptTokensToday()+Math.max(0,promptTokens))
            .putInt("ai_output_tokens_today",outputTokensToday()+Math.max(0,outputTokens))
            .putInt("ai_thinking_tokens_today",thinkingTokensToday()+Math.max(0,thinkingTokens))
            .apply();
    }

    public synchronized JSONObject diagnostic(){/*BR_JSON_WRAP*/try{
        JSONObject out=new JSONObject();try{
            out.put("budget_enabled",isLocalBudgetEnabled());
            out.put("recovery_policy",recoveryPolicy());
            out.put("calls_today",callsToday());out.put("call_limit",callLimit());
            out.put("input_chars_today",inputCharsToday());out.put("input_char_limit",charLimit());
            out.put("output_chars_today",outputCharsToday());
            out.put("prompt_tokens_today",promptTokensToday());
            out.put("output_tokens_today",outputTokensToday());
            out.put("thinking_tokens_today",thinkingTokensToday());
            out.put("reserved_calls",reservedCalls());out.put("reserved_chars",reservedChars());
            out.put("economy_mode",economyMode());out.put("critical_mode",criticalMode());
            out.put("remaining_calls",isLocalBudgetEnabled()?remainingCalls():-1);
            out.put("remaining_chars",isLocalBudgetEnabled()?remainingChars():-1L);
            out.put("tts_calls_today",ttsCallsToday());out.put("tts_call_limit",ttsCallLimit());
        }catch(Exception ignored){AppLog.ignored("AiQuotaGovernor","Falha tolerada; a execução continuou.",ignored);}return out;
    }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}

    public String systemMarker(){return criticalMode()?"BRAS_QUOTA_CRITICAL":(economyMode()?"BRAS_QUOTA_ECONOMY":"BRAS_QUOTA_NORMAL");}
    public String statusPtBr(){
        if(!isLocalBudgetEnabled()){
            return "Gemini texto hoje: "+callsToday()+" chamadas (orçamento local ilimitado) • TTS: "+ttsCallsToday()+"/"+ttsCallLimit()
                +(promptTokensToday()>0?" • tokens: "+promptTokensToday()+" in / "+outputTokensToday()+" out":"");
        }
        return "Gemini texto hoje: "+callsToday()+"/"+callLimit()+" chamadas • TTS: "+ttsCallsToday()+"/"+ttsCallLimit()+" • "+Math.max(0,(charLimit()-inputCharsToday())/1000)+" mil caracteres de entrada disponíveis"+(economyMode()?" • modo econômico":"");
    }
    public int callsToday(){return prefs.getInt("ai_calls_today",0);}
    public int inputCharsToday(){return prefs.getInt("ai_input_chars_today",0);}
    public int outputCharsToday(){return prefs.getInt("ai_output_chars_today",0);}
    public int promptTokensToday(){return prefs.getInt("ai_prompt_tokens_today",0);}
    public int outputTokensToday(){return prefs.getInt("ai_output_tokens_today",0);}
    public int thinkingTokensToday(){return prefs.getInt("ai_thinking_tokens_today",0);}
    public int callLimit(){return Math.max(10,prefs.getInt("ai_daily_call_limit",DEFAULT_CALL_LIMIT));}
    public int charLimit(){return Math.max(100000,prefs.getInt("ai_daily_char_limit",DEFAULT_CHAR_LIMIT));}


    public synchronized boolean canCallTts(int needed){resetIfNewDay();return !isLocalBudgetEnabled()||ttsCallsToday()+Math.max(1,needed)<=ttsCallLimit();}
    public synchronized void recordTtsCall(){resetIfNewDay();prefs.edit().putInt("ai_tts_calls_today",ttsCallsToday()+1).apply();}
    public int ttsCallsToday(){return prefs.getInt("ai_tts_calls_today",0);}
    public int ttsCallLimit(){return Math.max(2,prefs.getInt("ai_daily_tts_limit",DEFAULT_TTS_LIMIT));}
    public int remainingTtsCalls(){return isLocalBudgetEnabled()?Math.max(0,ttsCallLimit()-ttsCallsToday()):Integer.MAX_VALUE;}

    private int dayKey(){return dayKeySupplier.getAsInt();}
    private static int systemDayKey(){Calendar c=Calendar.getInstance();return c.get(Calendar.YEAR)*1000+c.get(Calendar.DAY_OF_YEAR);}
}
