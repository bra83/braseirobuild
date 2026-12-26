package com.braseiro.dnd5e;
import java.util.List;
import java.util.ArrayList;
import org.json.JSONArray;
import org.json.JSONObject;

/** Remote-only failover. Only complete envelopes leave the transport. */
final class MasterRemoteRecovery {
    enum Route { DIRECT, STREAM }
    interface Attempt { String request(String model, Route route, int timeoutMs) throws Exception; }
    static class Failure extends Exception {
        final int status;
        final long retryAfterMs;
        final boolean quotaExhausted;
        final boolean localBudget;
        Failure(int status,String message){this(status,message,0L,false,false);}
        Failure(int status,String message,long retryAfterMs,boolean quotaExhausted){
            this(status,message,retryAfterMs,quotaExhausted,false);
        }
        Failure(int status,String message,long retryAfterMs,boolean quotaExhausted,boolean localBudget){
            super(message);
            this.status=status;
            this.retryAfterMs=Math.max(0L,retryAfterMs);
            this.quotaExhausted=quotaExhausted;
            this.localBudget=localBudget;
        }
    }
    /** Local budget guard failure — never impersonates HTTP 403. */
    static final class LocalBudgetFailure extends Failure {
        LocalBudgetFailure(String message){super(0,message,0L,false,true);}
    }
    /** Truncation due to MAX_TOKENS while preserving any visible prose received so far. */
    static final class MaxTokensFailure extends Failure {
        final String partialText;
        MaxTokensFailure(String partialText){
            super(0,"Gemini encerrou: MAX_TOKENS");
            this.partialText=partialText==null?"":partialText;
        }
    }
    static final class Result {
        final String model,text;
        Result(String model,String text){this.model=model;this.text=text;}
    }
    static long parseRetryAfterMs(String headerValue){
        if(headerValue==null)return 0L;
        String trimmed=headerValue.trim();
        if(trimmed.isEmpty())return 0L;
        try{
            long seconds=Long.parseLong(trimmed);
            if(seconds<=0L)return 500L;
            return Math.min(15000L,Math.max(500L,seconds*1000L));
        }catch(NumberFormatException ignored){return 0L;}
    }
    static long computeBackoffMs(int attemptIndex,long retryAfterMs,int remainingBudgetMs){
        long base=retryAfterMs>0L?retryAfterMs:(900L*(attemptIndex+1));
        long jitter=(System.nanoTime()&0xFFL); // bounded 0..255ms jitter
        long desired=base+jitter;
        long cap=Math.max(0L,remainingBudgetMs-4500L);
        return Math.min(desired,Math.min(15000L,cap));
    }
    /** No SSE on this path, including the single optional recovery.
     * The caller owns the request generation and the local call budget. */
    static Result directTurn(List<String> models,Attempt attempt,java.util.function.BooleanSupplier reserve)throws Exception{
        if(models==null||models.isEmpty())throw new Failure(0,"Nenhum modelo configurado.");
        String model=models.get(0);
        for(int pass=0;pass<2;pass++){
            try{
                String text=attempt.request(model,Route.DIRECT,pass==0?60000:75000);
                if(!RemoteMasterTransportPolicy.completeEnvelope(text))throw new java.io.EOFException("JSON da cena incompleto");
                return new Result(model,text);
            }catch(Exception error){
                if(error instanceof LocalBudgetFailure)throw error;
                int code=status(error);
                boolean exhausted=error instanceof Failure&&((Failure)error).quotaExhausted;
                boolean temporary=error instanceof java.io.IOException||error instanceof org.json.JSONException
                    ||(error instanceof Failure&&(code==0||code==408||code==500||code==502||code==503||code==504||(code==429&&!exhausted)));
                boolean alternate=models.size()>1&&(code==404||(code==429&&!exhausted)||code==503);
                if(pass>0||(!temporary&&!alternate)||Thread.currentThread().isInterrupted()||!reserve.getAsBoolean())
                    throw new Failure(code,"Resposta direta de "+model+" não concluída. "+describe(error));
                if(alternate)model=models.get(1);
            }
        }
        throw new Failure(0,"Resposta direta indisponível.");
    }

    /** At most two attempts, including a retry of an interrupted preview. */
    static Result sceneTurn(List<String> models,Attempt attempt,boolean stream,Runnable discard)throws Exception{
        if(models==null||models.isEmpty())throw new Failure(0,"Nenhum modelo configurado.");
        String model=models.get(0);
        long start=System.nanoTime();
        for(int i=0;i<2;i++){
            Route route=i==0&&stream?Route.STREAM:Route.DIRECT;
            int remaining=60000-(int)((System.nanoTime()-start)/1000000L);
            if(remaining<4000)throw new Failure(408,"O tempo de resposta da cena se esgotou.");
            try{
                String body=attempt.request(model,route,Math.min(remaining,i==0?35000:28000));
                if(!RemoteMasterTransportPolicy.completeEnvelope(body))throw new java.io.EOFException("Resposta incompleta");
                return new Result(model,body);
            }catch(Exception failure){
                if(route==Route.STREAM)discard.run();
                if(failure instanceof LocalBudgetFailure)throw failure;
                Exception cause=failure instanceof PartialFailure?(Exception)failure.getCause():failure;
                if(cause instanceof LocalBudgetFailure)throw cause;
                int code=status(cause);
                boolean exhausted=cause instanceof Failure&&((Failure)cause).quotaExhausted;
                long retryAfter=cause instanceof Failure?((Failure)cause).retryAfterMs:0L;
                boolean alternate=models.size()>1&&(code==503||(code==429&&!exhausted)||code==404);
                boolean temporary=cause instanceof java.io.IOException||cause instanceof org.json.JSONException||
                    (cause instanceof Failure&&(code==0||code==408||code==500||code==502||code==503||code==504||(code==429&&!exhausted)));
                if(i>0||(!alternate&&!temporary)||Thread.currentThread().isInterrupted()){
                    if(code==503)throw new Failure(503,"Gemini sobrecarregado (HTTP 503). Tente novamente em alguns instantes. A cena não avançou.");
                    if(code==429&&exhausted)throw new Failure(429,"Cota da API Gemini esgotada (HTTP 429). Verifique seu plano ou aguarde a renovação da cota no provedor.",retryAfter,true);
                    throw cause;
                }
                if(alternate)model=models.get(1);
                if(code==503||code==429||code==500||code==502||code==504){
                    int left=60000-(int)((System.nanoTime()-start)/1000000L);
                    long delay=computeBackoffMs(i,retryAfter,left);
                    if(delay>0L)Thread.sleep(delay);
                }
            }
        }
        throw new Failure(0,"Resposta indisponível.");
    }
    // SSE is the primary path. No retry or model switch after visible content.
    static final class PartialFailure extends Exception {
        PartialFailure(Exception cause){super("Fluxo interrompido após texto visível",cause);}
    }
    // Only a revocable UI preview may be replaced. Never join two stories.
    static Result runPreview(List<String> models,Attempt attempt,Runnable discard)throws Exception{
        String[] current={null};
        try{
            return run(models,(model,route,timeout)->{
                current[0]=model;
                return attempt.request(model,route,timeout);
            });
        }catch(PartialFailure partial){
            discard.run();
            Exception cause=(Exception)partial.getCause();
            int code=status(cause);
            if(!(cause instanceof java.io.IOException || cause instanceof org.json.JSONException ||
                 (cause instanceof Failure && (code==0||code==408||code>=500))))throw cause;
            if(Thread.currentThread().isInterrupted())throw partial;
            try{
                String replacement=attempt.request(current[0],Route.DIRECT,80000);
                if(!RemoteMasterTransportPolicy.completeEnvelope(replacement))throw new Failure(0,"JSON incompleto");
                return new Result(current[0],replacement);
            }catch(Exception second){
                throw new Failure(status(second),"Prévia descartada ("+describe(cause)+"). Resposta completa indisponível: "+describe(second));
            }
        }
    }
    static Result run(List<String> models,Attempt attempt) throws Exception {
        ArrayList<String> errors=new ArrayList<>();
        for(int i=0;i<models.size()&&i<2;i++){
            String model=models.get(i);
            try {
                String text=attempt.request(model,Route.STREAM,90000);
                if(!RemoteMasterTransportPolicy.completeEnvelope(text))throw new Failure(0,"envelope SSE incompleto");
                return new Result(model,text);
            }catch(PartialFailure e){throw e;}
            catch(Exception e){
                errors.add(model+"/SSE: "+describe(e));
                int status=status(e);
                if(status==400||status==401||status==403)throw new Failure(status,String.join(" | ",errors));
                // Only recover unsupported/empty transport, never a second story
                // after a fragment was displayed, nor spend quota on a 429.
                if(i==0&&status==0&&!(e instanceof java.net.SocketTimeoutException)){
                    try{
                        String text=attempt.request(model,Route.DIRECT,55000);
                        if(!RemoteMasterTransportPolicy.completeEnvelope(text))throw new Failure(0,"envelope direto incompleto");
                        return new Result(model,text);
                    }catch(Exception alternate){
                        errors.add(model+"/direto: "+describe(alternate));
                        int altStatus=status(alternate);
                        if(altStatus==401||altStatus==403)throw new Failure(altStatus,String.join(" | ",errors));
                    }
                }
            }
        }
        throw new Failure(0,"Nenhuma rota remota concluiu a resposta: "+String.join(" | ",errors));
    }
    /** Concurrent declarations use buffered SSE: no draft leaves the
     * transport until a complete envelope is available. One bounded recovery
     * is allowed; the same original declarations and host turn ID are reused. */
    static Result runBatch(List<String> models,Attempt attempt)throws Exception{
        if(models==null||models.isEmpty())throw new Failure(0,"Nenhum modelo configurado.");
        String model=models.get(0);
        try{
            String text=attempt.request(model,Route.STREAM,110000);
            if(!RemoteMasterTransportPolicy.completeEnvelope(text))throw new Failure(0,"envelope SSE incompleto");
            return new Result(model,text);
        }catch(Exception first){
            int code=status(first);
            if(code==401||code==403||code==400)throw first;
            boolean reserve=(code==429||code==503||code==404)&&models.size()>1;
            if((code==429||code==404)&&!reserve)throw first;
            String retryModel=reserve?models.get(1):model;
            try{
                String text=attempt.request(retryModel,Route.DIRECT,100000);
                if(!RemoteMasterTransportPolicy.completeEnvelope(text))throw new Failure(0,"envelope direto incompleto");
                return new Result(retryModel,text);
            }catch(Exception second){
                throw new Failure(status(second),"Rodada simultânea preservada: "+describe(first)+" | recuperação: "+describe(second));
            }
        }
    }
    static Result runLegacy(List<String> models,Attempt attempt) throws Exception {
        ArrayList<String> errors=new ArrayList<>();
        for(int i=0;i<models.size()&&i<2;i++){
            String model=models.get(i);
            try {
                String text=attempt.request(model,Route.DIRECT,55000);
                if(!RemoteMasterTransportPolicy.completeEnvelope(text))throw new Failure(0,"envelope JSON incompleto");
                return new Result(model,text);
            }catch(Exception e){
                errors.add(model+"/direto: "+describe(e));
                int status=status(e);
                if(status==401||status==403)throw new Failure(status,String.join(" | ",errors));
                if(i==0&&status==0){
                    try{
                        String text=attempt.request(model,Route.STREAM,35000);
                        if(!RemoteMasterTransportPolicy.completeEnvelope(text))throw new Failure(0,"envelope SSE incompleto");
                        return new Result(model,text);
                    }catch(Exception alternate){
                        errors.add(model+"/SSE: "+describe(alternate));
                        int altStatus=status(alternate);
                        if(altStatus==401||altStatus==403)throw new Failure(altStatus,String.join(" | ",errors));
                    }
                }
            }
        }
        throw new Failure(0,"Nenhuma rota remota concluiu a resposta: "+String.join(" | ",errors));
    }
    private static int status(Exception e){return e instanceof Failure?((Failure)e).status:0;}
    private static String describe(Exception e){
        String message=e.getMessage();
        if(message==null)message=e.getClass().getSimpleName();
        message=FictionTurnTrace.redact(message).replaceAll("\\s+"," ");
        return message.length()>220?message.substring(0,220):message;
    }
    static int[] extractUsage(JSONObject response){
        if(response==null)return new int[]{0,0,0};
        JSONObject meta=response.optJSONObject("usageMetadata");
        if(meta==null)return new int[]{0,0,0};
        return new int[]{
            Math.max(0,meta.optInt("promptTokenCount",0)),
            Math.max(0,meta.optInt("candidatesTokenCount",0)),
            Math.max(0,meta.optInt("thoughtsTokenCount",0))
        };
    }
    static String visibleText(JSONObject response)throws Exception {
        JSONObject error=response.optJSONObject("error");
        if(error!=null)throw new Failure(error.optInt("code",0),error.optString("message","erro remoto"));
        JSONArray candidates=response.optJSONArray("candidates");
        if(candidates==null||candidates.length()==0){
            JSONObject feedback=response.optJSONObject("promptFeedback");
            if(feedback!=null&&!feedback.optString("blockReason","").isEmpty())
                throw new Failure(400,"Solicitação bloqueada: "+feedback.optString("blockReason"));
            return "";
        }
        JSONObject candidate=candidates.optJSONObject(0);
        if(candidate==null)return "";
        JSONObject content=candidate.optJSONObject("content");
        JSONArray parts=content==null?null:content.optJSONArray("parts");
        StringBuilder text=new StringBuilder();
        if(parts!=null)for(int i=0;i<parts.length();i++){
            JSONObject part=parts.optJSONObject(i);
            if(part!=null&&!part.optBoolean("thought",false))text.append(part.optString("text",""));
        }
        String finish=candidate.optString("finishReason","");
        if(!finish.isEmpty()&&!"STOP".equals(finish)&&!"FINISH_REASON_UNSPECIFIED".equals(finish)){
            if("MAX_TOKENS".equals(finish))throw new MaxTokensFailure(text.toString());
            throw new Failure(400,"Gemini encerrou: "+finish);
        }
        return text.toString();
    }
}
