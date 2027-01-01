package com.braseiro.dnd5e;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class GeminiService {
    public interface TextCallback { void onSuccess(String text); void onError(String error); }
    public interface StreamingTextCallback { default void onDiscardPreview(){} default String reserveRecovery(int inChars,int retryChars,int partialChars){return "Recuperação desativada.";} default String reserveAttempt(String attemptId,int estimatedInputChars,boolean isRecovery){return "";} default void confirmAttempt(String attemptId,int actualInputChars,int actualOutputChars,int promptTokens,int outputTokens,int thinkingTokens){} default void releaseAttempt(String attemptId){} default void onUsageMetadata(int promptTokens,int outputTokens,int thinkingTokens){} void onPartial(String text); void onSuccess(String text); void onError(String error); }
    public interface GroundedStreamingTextCallback { void onPartial(String text); void onSuccess(String text, JSONArray citations); void onError(String error); }
    public interface RagProgress { void onProgress(String message); }
    public interface FileCallback { void onSuccess(File file, String mime); void onError(String error); }
    public interface UploadCallback { void onSuccess(String fileUri, String fileName, long expiresAt); void onError(String error); }
    public interface VoiceCatalogCallback { void onSuccess(JSONArray voices); void onError(String error); }
    /** Extended voices remain API-authoritative; never infer entitlement from the static studio names. */
    public void listExtendedVoices(final String apiKey, final VoiceCatalogCallback cb) {
        AppExecutors.network().execute(new Runnable(){public void run(){
            try {
                ensureKey(apiKey);
                JSONArray all=new JSONArray();
                String page="";
                int pages=0;
                do {
                    String endpoint="https://generativelanguage.googleapis.com/v1beta/voices?pageSize=100"
                         +(page.isEmpty()?"":"&pageToken="+URLEncoder.encode(page,"UTF-8"));
                    JSONObject response=get(endpoint,apiKey);
                    JSONArray voices=response.optJSONArray("voices");
                    if(voices!=null)for(int i=0;i<voices.length() && all.length()<800;i++)all.put(voices.optJSONObject(i));
                    page=response.optString("nextPageToken","");
                } while(!page.isEmpty() && ++pages<8 && all.length()<800);
                cb.onSuccess(all);
            }catch(Exception e){cb.onError(clean(e));}
        }});
    }
    public static final class SpeechRequest {
        private volatile boolean cancelled;
        private volatile HttpURLConnection connection;
        public void cancel(){cancelled=true;HttpURLConnection current=connection;if(current!=null)current.disconnect();}
        public boolean isCancelled(){return cancelled;}
        private void bind(HttpURLConnection value)throws SpeechCancelledException{if(cancelled){if(value!=null)value.disconnect();throw new SpeechCancelledException();}connection=value;}
        private void unbind(HttpURLConnection value){if(connection==value)connection=null;}
        private void requireActive()throws SpeechCancelledException{if(cancelled)throw new SpeechCancelledException();}
    }
    private enum Kind { TEXT, IMAGE, TTS }
    private static final long TTS_PRIMARY_CIRCUIT_MS=5L*60L*1000L;
    private static final String PREF_TTS_PRIMARY_CIRCUIT_UNTIL="tts_primary_circuit_until";
    private volatile long ttsPrimaryCircuitUntil=0L;
    private final Context context;
    private final SharedPreferences settings;

    public GeminiService(Context context){
        this.context=context.getApplicationContext();
        this.settings=this.context.getSharedPreferences("settings",Context.MODE_PRIVATE);
        // RUN110: o circuito antigo era persistido e fazia o fallback Android sobreviver
        // à troca de cena e até à reinicialização do app. A partir de agora ele é
        // apenas temporário/em memória e vale somente para a narração em curso.
        this.ttsPrimaryCircuitUntil=0L;
        this.settings.edit().remove(PREF_TTS_PRIMARY_CIRCUIT_UNTIL).apply();
    }

    public void generateText(final String apiKey,final String model,final String system,final String prompt,final TextCallback cb){
        generateTextWithFiles(apiKey,model,system,prompt,new ArrayList<String>(),cb);
    }

    public void generateTextWithFiles(final String apiKey,final String model,final String system,final String prompt,final List<String> fileUris,final TextCallback cb){
        AppExecutors.masterText().execute(new Runnable(){public void run(){
            try{
                ensureKey(apiKey);
                final JSONObject body=buildTextBody(system,prompt,fileUris);final boolean singleBudgetCall=isSingleBudgetCall(system);
                List<String> candidates=budgetCandidates(resolveCandidates(apiKey,model,Kind.TEXT),singleBudgetCall);
                ArrayList<String> errors=new ArrayList<String>();
                for(int i=0;i<candidates.size();i++){
                    String candidate=candidates.get(i);
                    try{
                        JSONObject response=postWithRetry(candidate,apiKey,body,singleBudgetCall?0:2);
                        String text=extractText(response);
                        if(text.length()==0)throw new Exception(apiError(response,"A IA não retornou texto."));
                        rememberWorkingModel("last_text_model_ok",candidate);
                        cb.onSuccess(text);return;
                    }catch(AuthException e){
                        errors.add(candidate+": "+shortError(e)); // outra chave/modelo pode ter permissão distinta
                    }catch(Exception e){errors.add(candidate+": "+shortError(e));}
                }
                throw new Exception("Nenhum modelo de texto disponível respondeu. "+joinErrors(errors));
            }catch(Exception e){cb.onError(clean(e));}
        }});
    }

    /** Apenas prévias descartáveis podem pedir uma recuperação direta autorizada. */
    public void generateTextWithFilesStreaming(final String apiKey,final String model,final String system,final String prompt,final List<String> fileUris,final StreamingTextCallback cb){
        generateTextWithFilesStreaming(apiKey,model,system,prompt,fileUris,null,cb);
    }

    public void generateTextWithFilesStreaming(final String apiKey,final String model,final String system,final String prompt,final List<String> fileUris,final JSONArray history,final StreamingTextCallback cb){
        final boolean singleBudgetCall=isSingleBudgetCall(system);
        if(singleBudgetCall){generateMasterRemote(apiKey,model,system,prompt,fileUris,history,cb);return;}
        final long transportId=MASTER_TRANSPORT_SEQUENCE.incrementAndGet();
        final long queued=android.os.SystemClock.elapsedRealtime();
        if(singleBudgetCall)masterTransportLog(transportId,"queued",queued,"");
        Runnable task=new Runnable(){public void run(){
            String result=null, failure=null;
            try{
                if(singleBudgetCall)masterTransportLog(transportId,"worker_started",queued,"");
                ensureKey(apiKey);
                final JSONObject body=buildTextBody(system,prompt,fileUris,history);
                List<String> candidates=budgetCandidates(resolveCandidates(apiKey,model,Kind.TEXT),singleBudgetCall);
                ArrayList<String> errors=new ArrayList<String>();
                final boolean bounded=system!=null&&(system.contains("BRAS_BOUNDED_OPENING")||system.contains("BRAS_BOUNDED_REPAIR"));
                if(bounded&&candidates.size()>2)candidates=new ArrayList<String>(candidates.subList(0,2));
                for(String candidate:candidates){
                    final boolean[] received={false};
                    final StreamingTextCallback tracking=new StreamingTextCallback(){
                        public void onPartial(String value){
                            if(value!=null&&!value.isEmpty()&&!received[0]){
                                received[0]=true;
                                if(singleBudgetCall)masterTransportLog(transportId,"first_fragment",queued,"");
                            }
                            cb.onPartial(value);
                        }
                        public void onSuccess(String value){}
                        public void onError(String error){}
                    };
                    try{
                        if(singleBudgetCall)masterTransportLog(transportId,"stream_start",queued,"");
                        // Do not spend the entire master deadline retrying an empty SSE stream.
                        String value=streamTextWithRetry(candidate,apiKey,body,tracking,(bounded||singleBudgetCall)?0:1);
                        if(value.length()==0)throw new java.io.EOFException("A IA não retornou texto.");
                        if(singleBudgetCall&&!RemoteMasterTransportPolicy.completeEnvelope(value))throw new java.io.EOFException("JSON do Mestre incompleto.");
                        result=value;
                    }catch(AuthException e){
                        errors.add(candidate+": "+shortError(e));
                        if(singleBudgetCall)masterTransportLog(transportId,"authentication_failed",queued,"");
                    }catch(Exception e){
                        errors.add(candidate+": "+shortError(e));
                        if(singleBudgetCall)masterTransportLog(transportId,"stream_failed",queued,transportFailureKind(e));
                        // A non-streaming request can recover both empty and interrupted SSE.
                        // The returned envelope replaces the preview; partial text is never committed.
                        if(RemoteMasterTransportPolicy.tryDirectRecovery(singleBudgetCall,isTransientTextFailure(e))){
                            try{
                                masterTransportLog(transportId,"direct_recovery_start",queued,"");
                                String recovered=extractText(postWithRetry(candidate,apiKey,body,0));
                                if(!RemoteMasterTransportPolicy.completeEnvelope(recovered))throw new java.io.EOFException("Recuperação do Mestre incompleta.");
                                result=recovered;
                            }catch(Exception recovery){
                                errors.add(candidate+": "+shortError(recovery));
                                masterTransportLog(transportId,"direct_recovery_failed",queued,transportFailureKind(recovery));
                            }
                        }
                        // Once a preview was shown, do not start a different story/model.
                        if(result==null&&received[0])throw new Exception("Resposta do Mestre interrompida. "+joinErrors(errors),e);
                    }
                    if(result!=null){rememberWorkingModel("last_text_model_ok",candidate);break;}
                }
                if(result==null)throw new Exception("Nenhum modelo de texto disponível respondeu. "+joinErrors(errors));
            }catch(Exception e){failure=clean(e);}
            // Deliver exactly one terminal callback, outside the transport retry loop.
            if(failure!=null){
                if(singleBudgetCall)masterTransportLog(transportId,"failed",queued,"");
                cb.onError(failure);
            }else{
                if(singleBudgetCall)masterTransportLog(transportId,"response_complete",queued,"");
                cb.onSuccess(result);
            }
        }};
        try{AppExecutors.masterText().execute(task);}
        catch(java.util.concurrent.RejectedExecutionException e){
            if(singleBudgetCall)masterTransportLog(transportId,"queue_rejected",queued,"");
            cb.onError("Executor do Mestre indisponível. A ação deve permanecer preservada para nova tentativa.");
        }
    }

    static boolean streamScene(String system,boolean batch){
        if(system==null)return false;
        String header=system.split("\\n",2)[0];
        return header.contains("BRAS_PROGRESSIVE_MASTER")&&!header.contains("BRAS_DIRECT_TURN")
                &&(!batch||header.contains("BRAS_SCENE_PROSE"));
    }

    /** Independent remote path: SSE first; validate complete JSON before committing. */
    private void generateMasterRemote(final String apiKey,final String model,final String system,
            final String prompt,final List<String> fileUris,final JSONArray history,final StreamingTextCallback cb){
        final long id=MASTER_TRANSPORT_SEQUENCE.incrementAndGet(),queued=android.os.SystemClock.elapsedRealtime();
        masterTransportLog(id,"remote_queued",queued,"");
        try{AppExecutors.masterRemote().execute(()->{
            MasterRemoteRecovery.Result result=null;String failure=null;
            try{
                ensureKey(apiKey);
                final boolean batch=(system!=null&&system.contains("BRAS_PARALLEL_TURN"))||PartyTurnBatch.isBatch(prompt);
                final boolean direct=system!=null&&system.startsWith("BRAS_SINGLE_CALL BRAS_DIRECT_TURN");
                final boolean progressive=streamScene(system,batch);
                final boolean prose=system!=null&&system.startsWith("BRAS_SINGLE_CALL")&&system.split("\\n",2)[0].contains("BRAS_SCENE_PROSE");
                JSONObject body=buildTextBody(!prose&&progressive?system+"\nFORMATO PROGRESSIVO: devolva narration como PRIMEIRO campo do objeto JSON. Escreva em português brasileiro, frases naturais para TTS, sem Markdown, títulos, emojis ou símbolos de formatação dentro de narration. Preserve todas as outras chaves e restrições do contrato.":system,prompt,fileUris,history);
                if(direct){
                    masterTransportLog(id,"direct_ready",queued,"system_chars="+system.length()+" prompt_chars="+prompt.length()+" messages="+body.getJSONArray("contents").length());
                }
                final boolean[] emitted={false};
                final int[] partialChars={0};
                final int[] tries={0};
                MasterRemoteRecovery.Attempt attempt=(candidate,route,timeout)->{
                    int attemptIndex=tries[0]++;
                    boolean retry=attemptIndex>0;
                    String attemptId="turn-"+id+"-a"+attemptIndex;
                    JSONObject request=body;
                    if(direct||progressive){
                        request=(prose&&!retry)?prepareProseTurnBody(body,candidate,false):turnBody(body,candidate,retry);
                    }
                    int estChars=turnChars(request);
                    String unavailable=cb.reserveAttempt(attemptId,estChars,retry);
                    if(!unavailable.isEmpty())throw new MasterRemoteRecovery.LocalBudgetFailure(unavailable);
                    try{
                    if(retry&&(direct||progressive)){
                        unavailable=cb.reserveRecovery(turnChars(body),estChars,partialChars[0]);
                    }
                    if(!unavailable.isEmpty())throw new MasterRemoteRecovery.LocalBudgetFailure(unavailable);
                    masterTransportLog(id,"remote_attempt",queued,"attempt="+attemptId+" route="+route+" model="+candidate+" est_chars="+estChars);
                    try{return masterRemoteRequest(attemptId,candidate,apiKey,request,route,timeout,progressive?value->{if(!emitted[0]){emitted[0]=true;masterTransportLog(id,"remote_first_fragment",queued,"model="+candidate);}partialChars[0]=value.length();if(prose){String visible=SceneReply.preview(value);if(!visible.isEmpty())cb.onPartial("{\"narration\":"+JSONObject.quote(visible)+"}");}else cb.onPartial(value);}:null,cb);}
                    catch(Exception e){masterTransportLog(id,"remote_attempt_failed",queued,"attempt="+attemptId+" route="+route+" model="+candidate+" "+transportFailureKind(e));if(emitted[0]&&route==MasterRemoteRecovery.Route.STREAM&&!(e instanceof MasterRemoteRecovery.LocalBudgetFailure))throw new MasterRemoteRecovery.PartialFailure(e);throw e;}
                    }finally{
                        // Idempotent if confirmed. Also covers preflight exceptions and retry veto.
                        cb.releaseAttempt(attemptId);
                    }
                };
                List<String> models=resolveCandidates(apiKey,model,Kind.TEXT);
                result=prose?MasterRemoteRecovery.sceneTurn(models,attempt,progressive,cb::onDiscardPreview):direct?MasterRemoteRecovery.directTurn(models,attempt,()->true):
                    batch?MasterRemoteRecovery.runBatch(models,attempt):progressive?MasterRemoteRecovery.runPreview(models,attempt,cb::onDiscardPreview):MasterRemoteRecovery.runLegacy(models,attempt);
                rememberWorkingModel("last_text_model_ok",result.model);
            }catch(Exception error){failure=FictionTurnTrace.redact(clean(error));}
            if(result!=null){masterTransportLog(id,"remote_complete",queued,"model="+result.model);cb.onSuccess(result.text);}
            else{masterTransportLog(id,"remote_failed",queued,"");cb.onError(failure==null?"Resposta remota não concluída.":failure);}
        });}catch(java.util.concurrent.RejectedExecutionException e){cb.onError("Fila de transporte remoto indisponível.");}
    }
    private static final java.util.concurrent.ScheduledExecutorService MASTER_HTTP_DEADLINES=
        java.util.concurrent.Executors.newScheduledThreadPool(2,r->{Thread t=new Thread(r,"braseiro-master-http-deadline");t.setDaemon(true);return t;});
    static void applyTurnThinking(JSONObject payload,String model)throws Exception{
        JSONObject config=payload.getJSONObject("generationConfig");
        String name=model==null?"":model.replace("models/","").toLowerCase(Locale.ROOT);
        if(name.startsWith("gemini-3.")){
            config.put("thinkingConfig",new JSONObject().put("thinkingLevel","LOW"));
        }else if(name.startsWith("gemini-2.5-")&&!name.contains("tts")&&!name.contains("image")){
            config.put("thinkingConfig",new JSONObject().put("thinkingBudget",1024));
        }
    }
    static int turnChars(JSONObject body){
        int chars=0;
        JSONArray messages=body.optJSONArray("contents");
        for(int i=-1;i<(messages==null?0:messages.length());i++){
            JSONObject message=i<0?body.optJSONObject("systemInstruction"):messages.optJSONObject(i);
            JSONArray parts=message==null?null:message.optJSONArray("parts");
            for(int j=0;parts!=null&&j<parts.length();j++){
                JSONObject part=parts.optJSONObject(j);
                if(part!=null)chars+=part.optString("text","").length();
            }
        }
        return chars;
    }
    static JSONObject turnBody(JSONObject original,String model,boolean recovery)throws Exception{
        JSONObject payload=recovery?new JSONObject(original.toString()):original;
        JSONObject config=payload.getJSONObject("generationConfig");
        String name=model==null?"":model.replace("models/","").toLowerCase(Locale.ROOT);
        if(name.startsWith("gemini-3."))
            config.put("maxOutputTokens",recovery?32768:16384);
        else if(name.startsWith("gemini-2.5-"))
            config.put("maxOutputTokens",Math.max(config.optInt("maxOutputTokens",4600),recovery?16384:8192));
        if(recovery){
            JSONArray messages=payload.getJSONArray("contents");
            // Keep current action, the most recent complete pair and authoritative system state.
            while(messages.length()>3){messages.remove(0);messages.remove(0);}
            payload.getJSONObject("systemInstruction").getJSONArray("parts").put(new JSONObject()
                .put("text","Finalize o JSON sem repetir a ficha ou estado inalterado. Preserve a narrativa, testes, provas e consequências. Deixe ações opcionais para o painel posterior."));
        }
        return payload;
    }
    static JSONObject prepareProseTurnBody(JSONObject original,String model,boolean recovery)throws Exception{
        JSONObject base=turnBody(new JSONObject(original.toString()),model,recovery);
        JSONObject first=base.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0);
        first.put("text",SceneReply.contract(first.getString("text")));
        base.getJSONObject("generationConfig").put("responseMimeType","text/plain");
        return base;
    }
    private String masterRemoteRequest(String attemptId,String model,String key,JSONObject body,MasterRemoteRecovery.Route route,int timeout,java.util.function.Consumer<String> partial,StreamingTextCallback cb)throws Exception{
        JSONObject payloadBody=prepareBodyForModel(model,body);
        applyTurnThinking(payloadBody,model);
        boolean prose="text/plain".equals(payloadBody.getJSONObject("generationConfig").optString("responseMimeType"));
        boolean stream=route==MasterRemoteRecovery.Route.STREAM;
        String endpoint=stream?"https://generativelanguage.googleapis.com/v1beta/models/"+normalizeModel(model)+":streamGenerateContent?alt=sse":modelEndpoint(model);
        int actualInputChars=turnChars(payloadBody);
        boolean sentToServer=false;
        int actualOutputChars=0;
        final int[] usageTotals={0,0,0};
        HttpURLConnection c=(HttpURLConnection)new URL(endpoint).openConnection();
        c.setRequestMethod("POST");c.setDoOutput(true);c.setUseCaches(false);
        c.setRequestProperty("Content-Type","application/json; charset=UTF-8");
        c.setRequestProperty("Accept",stream?"text/event-stream":"application/json");
        c.setRequestProperty("x-goog-api-key",key.trim());
        c.setConnectTimeout(10000);c.setReadTimeout(stream&&partial!=null?Math.min(timeout,55000):timeout);
        byte[] payload=payloadBody.toString().getBytes("UTF-8");
        c.setFixedLengthStreamingMode(payload.length);
        java.util.concurrent.atomic.AtomicBoolean expired=new java.util.concurrent.atomic.AtomicBoolean();
        java.util.concurrent.ScheduledFuture<?> deadline=MASTER_HTTP_DEADLINES.schedule(()->{
            expired.set(true);c.disconnect();
        },timeout,java.util.concurrent.TimeUnit.MILLISECONDS);
        try{
            try(OutputStream out=c.getOutputStream()){out.write(payload);out.flush();sentToServer=true;}
            int code=c.getResponseCode();
            if(code<200||code>=300){
                String raw=read(c.getErrorStream());String detail="HTTP "+code;
                try{JSONObject error=new JSONObject(raw).optJSONObject("error");if(error!=null)detail+=": "+error.optString("message","");}catch(Exception ignored){}
                long retryAfterMs=MasterRemoteRecovery.parseRetryAfterMs(c.getHeaderField("Retry-After"));
                String lower=detail.toLowerCase(Locale.ROOT);
                boolean quotaExhausted=code==429&&(lower.contains("quota")||lower.contains("exceeded your current")||lower.contains("billing")||lower.contains("daily"));
                throw new MasterRemoteRecovery.Failure(code,detail,retryAfterMs,quotaExhausted);
            }
            if(!stream){
                JSONObject json=new JSONObject(read(c.getInputStream()));
                captureUsage(json,usageTotals);
                String result=MasterRemoteRecovery.visibleText(json);
                actualOutputChars=result.length();
                if(expired.get())throw new java.net.SocketTimeoutException("Prazo da rota direta encerrado");
                return prose?SceneReply.complete(result):result;
            }
            StringBuilder event=new StringBuilder(),full=new StringBuilder();
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(c.getInputStream(),"UTF-8"))){
                String line;
                while((line=reader.readLine())!=null){
                    if(line.isEmpty()){
                        if(event.length()>0){appendMasterStreamEvent(event.toString(),full,partial,usageTotals);event.setLength(0);}
                    }else if(line.startsWith("data:")){
                        String data=line.substring(5).trim();if("[DONE]".equals(data))break;
                        if(event.length()>0)event.append('\n');event.append(data);
                    }
                    if(expired.get())throw new java.net.SocketTimeoutException("Prazo da rota SSE encerrado");
                }
            }
            if(event.length()>0)appendMasterStreamEvent(event.toString(),full,partial,usageTotals);
            actualOutputChars=full.length();
            if(expired.get())throw new java.net.SocketTimeoutException("Prazo da rota SSE encerrado");
            String completed=prose?SceneReply.complete(full.toString()):full.toString();
            if(!RemoteMasterTransportPolicy.completeEnvelope(completed))throw new java.io.EOFException("Envelope SSE incompleto");
            return completed;
        }finally{
            deadline.cancel(false);
            c.disconnect();
            if(cb!=null){
                if(sentToServer)cb.confirmAttempt(attemptId,actualInputChars,actualOutputChars,usageTotals[0],usageTotals[1],usageTotals[2]);

            }
        }
    }

    private static void captureUsage(JSONObject response,int[] totals){
        if(response==null||totals==null||totals.length<3)return;
        int[] usage=MasterRemoteRecovery.extractUsage(response);
        if(usage[0]>totals[0])totals[0]=usage[0];
        if(usage[1]>totals[1])totals[1]=usage[1];
        if(usage[2]>totals[2])totals[2]=usage[2];
    }
    static void appendMasterStreamEvent(String data,StringBuilder full,java.util.function.Consumer<String> partial)throws Exception{
        appendMasterStreamEvent(data,full,partial,null);
    }
    static void appendMasterStreamEvent(String data,StringBuilder full,java.util.function.Consumer<String> partial,int[] usageTotals)throws Exception{
        JSONObject json=new JSONObject(data);
        captureUsage(json,usageTotals);
        String delta=MasterRemoteRecovery.visibleText(json);
        if(delta.isEmpty())return;
        // SSE parts are incremental. Preserve whitespace and JSON escapes verbatim.
        full.append(delta);
        if(partial!=null)partial.accept(full.toString());
    }

    private static final java.util.concurrent.atomic.AtomicLong MASTER_TRANSPORT_SEQUENCE=new java.util.concurrent.atomic.AtomicLong();
    private void masterTransportLog(long id,String phase,long queued,String detail){
        long elapsed=android.os.SystemClock.elapsedRealtime()-queued;
        AppLog.i("MasterTransport","transport="+id+" phase="+phase+" elapsed_ms="+elapsed+(detail.isEmpty()?"":" "+detail));
        try{FictionTurnTrace.append(context,settings,"master_transport",new JSONObject().put("transport_id",id).put("phase",phase).put("elapsed_ms",elapsed).put("detail",detail));}catch(Exception ignored){}
    }
    private static String transportFailureKind(Exception error){
        for(Throwable cause=error;cause!=null;cause=cause.getCause()){
            if(cause instanceof HttpStatusException)return "http="+((HttpStatusException)cause).status;
            if(cause instanceof MasterRemoteRecovery.Failure)return "http="+((MasterRemoteRecovery.Failure)cause).status;
            if(cause.getCause()==cause)break;
        }
        return "type="+error.getClass().getSimpleName();
    }

    private static boolean isSingleBudgetCall(String system){return system!=null&&(system.contains("BRAS_MASTER_ORCHESTRATED")||system.contains("BRAS_SINGLE_CALL"));}
    private static List<String> budgetCandidates(List<String> candidates,boolean single){if(!single||candidates==null||candidates.size()<=3)return candidates;ArrayList<String> failover=new ArrayList<String>();for(int i=0;i<candidates.size()&&failover.size()<3;i++)failover.add(candidates.get(i));return failover;}

    private JSONObject buildTextBody(String system,String prompt,List<String> fileUris)throws Exception{
        return buildTextBody(system,prompt,fileUris,null);
    }
    private JSONObject buildTextBody(String system,String prompt,List<String> fileUris,JSONArray history)throws Exception{/*BR_JSON_WRAP*/try{
        JSONObject body=new JSONObject();
        JSONObject user=new JSONObject(); user.put("role","user");
        JSONArray parts=new JSONArray();
        if(fileUris!=null)for(int i=0;i<fileUris.size();i++){
            String uri=fileUris.get(i);
            if(uri!=null&&uri.length()>0)parts.put(new JSONObject().put("fileData",new JSONObject().put("mimeType","application/pdf").put("fileUri",uri)));
        }
        parts.put(new JSONObject().put("text",prompt)); user.put("parts",parts);
        body.put("contents",MasterConversationHistory.appendCurrent(history,user));
        if(history!=null&&history.length()>0)system=(system==null?"":system)+"\nHISTÓRICO: mensagens anteriores são turnos confirmados do diário. Não execute declarações antigas novamente. O estado atual do aplicativo prevalece sobre números, posição e recursos históricos. Responda apenas à última declaração; não copie a cena anterior.";
        if(system!=null&&system.trim().length()>0){JSONObject si=new JSONObject();si.put("parts",new JSONArray().put(new JSONObject().put("text",system)));body.put("systemInstruction",si);}
        boolean fastNarration=system!=null&&system.contains("BRAS_FAST_NARRATION");boolean economy=system!=null&&system.contains("BRAS_QUOTA_ECONOMY");boolean critical=system!=null&&system.contains("BRAS_QUOTA_CRITICAL");boolean longStory=system!=null&&system.contains("BRAS_LONG_STORY");JSONObject config=new JSONObject();config.put("temperature",longStory?0.66:(fastNarration?0.58:0.64));config.put("topP",fastNarration?0.88:0.90);config.put("candidateCount",1);config.put("maxOutputTokens",longStory?8192:(critical?1800:(economy?2600:(fastNarration?3600:4600))));config.put("responseMimeType","application/json");body.put("generationConfig",config);
        return body;
    }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}


    /**
     * Mantém uma biblioteca RAG persistente. O conteúdo indexado no File Search Store
     * continua disponível entre cenas; o PDF inteiro não precisa ser reenviado.
     */
    public String ensureFileSearchStore(String apiKey,String existingStore)throws Exception{
        return ensureFileSearchStore(apiKey,existingStore,"Braseiro D&D — Biblioteca persistente do Mestre");
    }

    public String ensureFileSearchStore(String apiKey,String existingStore,String displayName)throws Exception{/*BR_JSON_WRAP*/try{
        ensureKey(apiKey);
        if(existingStore!=null&&existingStore.startsWith("fileSearchStores/")){
            try{JSONObject current=get("https://generativelanguage.googleapis.com/v1beta/"+existingStore,apiKey);if(current.optString("name").length()>0)return current.optString("name");}catch(Exception ignored){AppLog.ignored("GeminiService","Falha tolerada; a execução continuou.",ignored);}
        }
        String label=displayName==null||displayName.trim().length()==0?"Braseiro D&D — Biblioteca persistente do Mestre":displayName.trim();
        JSONObject body=new JSONObject().put("displayName",label);
        JSONObject created=postRaw("https://generativelanguage.googleapis.com/v1beta/fileSearchStores",apiKey,body,60000);
        String name=created.optString("name");if(!name.startsWith("fileSearchStores/"))throw new Exception("O Gemini não criou a Biblioteca do Mestre.");return name;
    }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}

    public void deleteFileSearchStore(String apiKey,String storeName)throws Exception{
        if(storeName==null||!storeName.startsWith("fileSearchStores/"))return;
        HttpURLConnection c=(HttpURLConnection)new URL("https://generativelanguage.googleapis.com/v1beta/"+storeName+"?force=true").openConnection();
        c.setRequestMethod("DELETE");c.setRequestProperty("x-goog-api-key",apiKey.trim());c.setConnectTimeout(30000);c.setReadTimeout(60000);parseAndDisconnect(c);
    }

    public void deleteFileSearchDocument(String apiKey,String documentName)throws Exception{
        if(documentName==null||!documentName.contains("/documents/"))return;
        HttpURLConnection c=(HttpURLConnection)new URL("https://generativelanguage.googleapis.com/v1beta/"+documentName+"?force=true").openConnection();
        c.setRequestMethod("DELETE");c.setRequestProperty("x-goog-api-key",apiKey.trim());c.setConnectTimeout(30000);c.setReadTimeout(60000);parseAndDisconnect(c);
    }

    /**
     * Indexa no File Search Store. Tenta o upload direto e, caso o serviço de ingestão
     * esteja instável, usa automaticamente o fluxo mais resiliente Files API -> importFile.
     */
    public String uploadPdfToFileSearchStore(String apiKey,String storeName,File file,String displayName,JSONObject metadata,RagProgress progress)throws Exception{
        Exception directFailure=null;
        try{return uploadPdfDirectToFileSearchStore(apiKey,storeName,file,displayName,metadata,progress);}
        catch(Exception e){directFailure=e;if(progress!=null)progress.onProgress("Upload direto indisponível; tentando importação resiliente de "+displayName+"...");}
        try{return uploadPdfViaFileServiceAndImport(apiKey,storeName,file,displayName,metadata,progress);}
        catch(Exception fallback){
            throw new Exception(friendlyRagFailure(displayName,directFailure,fallback));
        }
    }

    /** Upload direto para o File Search Store, com metadados que retornam junto das citações. */
    private String uploadPdfDirectToFileSearchStore(String apiKey,String storeName,File file,String displayName,JSONObject metadata,RagProgress progress)throws Exception{/*BR_JSON_WRAP*/try{
        ensureKey(apiKey);if(storeName==null||!storeName.startsWith("fileSearchStores/"))throw new Exception("Biblioteca RAG ainda não foi criada.");
        if(file==null||!file.exists())throw new Exception("Arquivo PDF não encontrado.");
        if(file.length()>100L*1024L*1024L)throw new Exception("Este PDF ultrapassa o limite de 100 MB da biblioteca RAG.");
        if(progress!=null)progress.onProgress("Iniciando indexação de "+displayName+"...");
        URL startUrl=new URL("https://generativelanguage.googleapis.com/upload/v1beta/"+storeName+":uploadToFileSearchStore");
        HttpURLConnection start=(HttpURLConnection)startUrl.openConnection();start.setRequestMethod("POST");start.setDoOutput(true);
        start.setRequestProperty("x-goog-api-key",apiKey.trim());start.setRequestProperty("X-Goog-Upload-Protocol","resumable");start.setRequestProperty("X-Goog-Upload-Command","start");
        start.setRequestProperty("X-Goog-Upload-Header-Content-Length",String.valueOf(file.length()));start.setRequestProperty("X-Goog-Upload-Header-Content-Type","application/pdf");
        start.setRequestProperty("Content-Type","application/json; charset=UTF-8");start.setConnectTimeout(30000);start.setReadTimeout(60000);
        JSONObject meta=new JSONObject().put("displayName",displayName).put("mimeType","application/pdf");
        JSONArray custom=new JSONArray();if(metadata!=null){java.util.Iterator<String> keys=metadata.keys();while(keys.hasNext()){String k=keys.next();Object value=metadata.opt(k);JSONObject item=new JSONObject().put("key",k);if(value instanceof Number)item.put("numericValue",((Number)value).doubleValue());else item.put("stringValue",String.valueOf(value));custom.put(item);}}
        if(custom.length()>0)meta.put("customMetadata",custom);
        OutputStream mo=start.getOutputStream();mo.write(meta.toString().getBytes("UTF-8"));mo.close();int sc=start.getResponseCode();String startText=read(sc>=200&&sc<300?start.getInputStream():start.getErrorStream());if(sc<200||sc>=300)throw new Exception("Falha ao iniciar a indexação: "+startText);
        String uploadUrl=start.getHeaderField("X-Goog-Upload-URL");start.disconnect();if(uploadUrl==null||uploadUrl.length()==0)throw new Exception("O Gemini não retornou a URL de indexação.");
        if(progress!=null)progress.onProgress("Enviando "+displayName+" para a Biblioteca do Mestre...");
        HttpURLConnection up=(HttpURLConnection)new URL(uploadUrl).openConnection();up.setRequestMethod("POST");up.setDoOutput(true);up.setRequestProperty("X-Goog-Upload-Offset","0");up.setRequestProperty("X-Goog-Upload-Command","upload, finalize");up.setRequestProperty("Content-Type","application/pdf");up.setFixedLengthStreamingMode(file.length());up.setConnectTimeout(30000);up.setReadTimeout(300000);
        FileInputStream fin=new FileInputStream(file);OutputStream uo=up.getOutputStream();byte[] buf=new byte[65536];int n;long sent=0,lastNotice=0;while((n=fin.read(buf))>0){uo.write(buf,0,n);sent+=n;if(progress!=null&&sent-lastNotice>4L*1024L*1024L){lastNotice=sent;progress.onProgress("Enviando "+displayName+": "+Math.min(99,(sent*100/Math.max(1,file.length())))+"%");}}fin.close();uo.close();
        int uc=up.getResponseCode();String ut=read(uc>=200&&uc<300?up.getInputStream():up.getErrorStream());up.disconnect();if(uc<200||uc>=300)throw new Exception("Falha ao enviar o PDF para o RAG: "+ut);JSONObject op=new JSONObject(ut);String opName=op.optString("name");if(opName.length()==0)throw new Exception("A indexação não retornou uma operação válida.");
        for(int tries=0;tries<240;tries++){
            JSONObject state=get("https://generativelanguage.googleapis.com/v1beta/"+opName,apiKey);
            if(state.optBoolean("done",false)){
                JSONObject error=state.optJSONObject("error");if(error!=null)throw new Exception(error.optString("message","O Gemini não conseguiu indexar o PDF."));
                JSONObject response=state.optJSONObject("response");String document=findDocumentName(response);if(document.length()==0)document=findDocumentByDisplayName(apiKey,storeName,displayName);
                if(progress!=null)progress.onProgress(displayName+" pronto para consulta.");return document;
            }
            if(progress!=null&&tries%4==0)progress.onProgress("Extraindo, dividindo e indexando "+displayName+"...");Thread.sleep(3000);
        }
        throw new Exception("A indexação demorou mais que o esperado. Tente novamente sem apagar os outros livros.");
    }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}

    /** Fluxo de contingência recomendado: envia ao Files API e importa no File Search Store. */
    private String uploadPdfViaFileServiceAndImport(String apiKey,String storeName,File file,String displayName,JSONObject metadata,RagProgress progress)throws Exception{/*BR_JSON_WRAP*/try{
        ensureKey(apiKey);if(storeName==null||!storeName.startsWith("fileSearchStores/"))throw new Exception("Biblioteca RAG ainda não foi criada.");
        if(file==null||!file.exists())throw new Exception("Arquivo PDF não encontrado.");
        if(file.length()>100L*1024L*1024L)throw new Exception("Este PDF ultrapassa o limite de 100 MB da biblioteca RAG.");
        String fileName="";
        try{
            if(progress!=null)progress.onProgress("Enviando "+displayName+" pelo canal alternativo...");
            JSONObject uploaded=uploadFileServiceSync(apiKey,file,displayName,progress);fileName=uploaded.optString("name");
            if(fileName.length()==0)throw new Exception("O Files API não retornou o nome do arquivo.");
            JSONObject body=new JSONObject().put("fileName",fileName);
            JSONArray custom=metadataArray(metadata);if(custom.length()>0)body.put("customMetadata",custom);
            if(progress!=null)progress.onProgress("Importando "+displayName+" para a Biblioteca do Mestre...");
            JSONObject op=postRaw("https://generativelanguage.googleapis.com/v1beta/"+storeName+":importFile",apiKey,body,60000);
            String opName=op.optString("name");if(opName.length()==0)throw new Exception("A importação não retornou uma operação válida.");
            String document=waitForFileSearchOperation(apiKey,storeName,displayName,opName,progress);
            if(document.length()==0)throw new Exception("O documento foi importado, mas não pôde ser localizado na biblioteca.");
            return document;
        }finally{if(fileName.length()>0)try{deleteFileServiceFile(apiKey,fileName);}catch(Exception ignored){AppLog.ignored("GeminiService","Falha tolerada; a execução continuou.",ignored);}}
    }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}

    private JSONObject uploadFileServiceSync(String apiKey,File file,String displayName,RagProgress progress)throws Exception{/*BR_JSON_WRAP*/try{
        URL startUrl=new URL("https://generativelanguage.googleapis.com/upload/v1beta/files");HttpURLConnection start=(HttpURLConnection)startUrl.openConnection();start.setRequestMethod("POST");start.setDoOutput(true);
        start.setRequestProperty("x-goog-api-key",apiKey.trim());start.setRequestProperty("X-Goog-Upload-Protocol","resumable");start.setRequestProperty("X-Goog-Upload-Command","start");
        start.setRequestProperty("X-Goog-Upload-Header-Content-Length",String.valueOf(file.length()));start.setRequestProperty("X-Goog-Upload-Header-Content-Type","application/pdf");start.setRequestProperty("Content-Type","application/json; charset=UTF-8");start.setConnectTimeout(30000);start.setReadTimeout(60000);
        byte[] meta=new JSONObject().put("file",new JSONObject().put("displayName",displayName)).toString().getBytes("UTF-8");OutputStream mo=start.getOutputStream();mo.write(meta);mo.close();int sc=start.getResponseCode();String st=read(sc>=200&&sc<300?start.getInputStream():start.getErrorStream());if(sc<200||sc>=300)throw new Exception("Falha ao iniciar upload alternativo: "+st);
        String uploadUrl=start.getHeaderField("X-Goog-Upload-URL");start.disconnect();if(uploadUrl==null||uploadUrl.length()==0)throw new Exception("O Files API não retornou a URL de upload.");
        HttpURLConnection up=(HttpURLConnection)new URL(uploadUrl).openConnection();up.setRequestMethod("POST");up.setDoOutput(true);up.setRequestProperty("X-Goog-Upload-Offset","0");up.setRequestProperty("X-Goog-Upload-Command","upload, finalize");up.setRequestProperty("Content-Type","application/pdf");up.setFixedLengthStreamingMode(file.length());up.setConnectTimeout(30000);up.setReadTimeout(300000);
        FileInputStream fin=new FileInputStream(file);OutputStream out=up.getOutputStream();byte[] buf=new byte[65536];int n;long sent=0,last=0;while((n=fin.read(buf))>0){out.write(buf,0,n);sent+=n;if(progress!=null&&sent-last>4L*1024L*1024L){last=sent;progress.onProgress("Enviando "+displayName+": "+Math.min(99,(sent*100/Math.max(1,file.length())))+"%");}}fin.close();out.close();
        int uc=up.getResponseCode();String ut=read(uc>=200&&uc<300?up.getInputStream():up.getErrorStream());up.disconnect();if(uc<200||uc>=300)throw new Exception("Falha no upload alternativo: "+ut);JSONObject response=new JSONObject(ut);JSONObject f=response.optJSONObject("file");if(f==null)f=response;String name=f.optString("name");
        if(name.length()==0)throw new Exception("Upload alternativo concluído sem referência do arquivo.");
        for(int tries=0;tries<80;tries++){JSONObject state=getFile(apiKey,name);String value=state.optString("state");if("ACTIVE".equals(value)||value.length()==0)return state;if("FAILED".equals(value))throw new Exception("O Files API não conseguiu processar o PDF.");Thread.sleep(1500);}
        return f;
    }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}

    private JSONArray metadataArray(JSONObject metadata)throws Exception{/*BR_JSON_WRAP*/try{JSONArray custom=new JSONArray();if(metadata==null)return custom;java.util.Iterator<String> keys=metadata.keys();while(keys.hasNext()){String k=keys.next();Object value=metadata.opt(k);JSONObject item=new JSONObject().put("key",k);if(value instanceof Number)item.put("numericValue",((Number)value).doubleValue());else item.put("stringValue",String.valueOf(value));custom.put(item);}return custom;}catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}

    private String waitForFileSearchOperation(String apiKey,String storeName,String displayName,String opName,RagProgress progress)throws Exception{
        for(int tries=0;tries<240;tries++){JSONObject state=get("https://generativelanguage.googleapis.com/v1beta/"+opName,apiKey);if(state.optBoolean("done",false)){JSONObject error=state.optJSONObject("error");if(error!=null)throw new Exception(error.optString("message","O Gemini não conseguiu indexar o PDF."));String document=findDocumentName(state.optJSONObject("response"));if(document.length()==0)document=findDocumentByDisplayName(apiKey,storeName,displayName);if(progress!=null)progress.onProgress(displayName+" pronto para consulta.");return document;}if(progress!=null&&tries%4==0)progress.onProgress("Extraindo, dividindo e indexando "+displayName+"...");Thread.sleep(3000);}throw new Exception("A indexação demorou mais que o esperado.");
    }

    private void deleteFileServiceFile(String apiKey,String fileName)throws Exception{HttpURLConnection c=(HttpURLConnection)new URL("https://generativelanguage.googleapis.com/v1beta/"+fileName).openConnection();c.setRequestMethod("DELETE");c.setRequestProperty("x-goog-api-key",apiKey.trim());c.setConnectTimeout(20000);c.setReadTimeout(60000);parseAndDisconnect(c);}

    private String findDocumentName(JSONObject json){if(json==null)return "";String name=json.optString("name");if(name.contains("/documents/"))return name;JSONObject document=json.optJSONObject("document");if(document!=null&&document.optString("name").contains("/documents/"))return document.optString("name");java.util.Iterator<String> keys=json.keys();while(keys.hasNext()){Object value=json.opt(keys.next());if(value instanceof JSONObject){String nested=findDocumentName((JSONObject)value);if(nested.length()>0)return nested;}}return "";}
    private String findDocumentByDisplayName(String key,String storeName,String displayName)throws Exception{String page="";for(int loops=0;loops<20;loops++){String endpoint="https://generativelanguage.googleapis.com/v1beta/"+storeName+"/documents?pageSize=20"+(page.length()>0?"&pageToken="+URLEncoder.encode(page,"UTF-8"):"");JSONObject result=get(endpoint,key);JSONArray docs=result.optJSONArray("documents");if(docs!=null)for(int i=0;i<docs.length();i++){JSONObject d=docs.optJSONObject(i);if(d!=null&&displayName.equals(d.optString("displayName")))return d.optString("name");}page=result.optString("nextPageToken");if(page.length()==0)break;}return "";}

    /** Geração de cena com recuperação autônoma dos trechos relevantes e citações estruturadas. */
    public void generateTextWithFileSearchStreaming(final String apiKey,final String model,final String system,final String prompt,final String storeName,final GroundedStreamingTextCallback cb){
        AppExecutors.network().execute(new Runnable(){public void run(){try{
            ensureKey(apiKey);if(storeName==null||!storeName.startsWith("fileSearchStores/"))throw new Exception("Biblioteca RAG indisponível.");
            final JSONObject body=buildFileSearchBody(system,prompt,storeName);List<String> candidates=resolveCandidates(apiKey,model,Kind.TEXT);ArrayList<String> errors=new ArrayList<String>();
            for(int i=0;i<candidates.size();i++){String candidate=candidates.get(i);try{JSONArray citations=new JSONArray();String text=streamGroundedText(candidate,apiKey,body,cb,citations);if(text.length()==0)throw new Exception("A IA não retornou texto.");rememberWorkingModel("last_text_model_ok",candidate);cb.onSuccess(text,citations);return;}catch(AuthException e){throw e;}catch(Exception e){errors.add(candidate+": "+shortError(e));}}
            throw new Exception("Nenhum modelo compatível com a Biblioteca do Mestre respondeu. "+joinErrors(errors));
        }catch(Exception e){cb.onError(clean(e));}}});
    }

    private JSONObject buildFileSearchBody(String system,String prompt,String storeName)throws Exception{/*BR_JSON_WRAP*/try{
        JSONObject body=new JSONObject();JSONObject user=new JSONObject().put("role","user").put("parts",new JSONArray().put(new JSONObject().put("text",prompt)));body.put("contents",new JSONArray().put(user));
        if(system!=null&&system.trim().length()>0)body.put("systemInstruction",new JSONObject().put("parts",new JSONArray().put(new JSONObject().put("text",system))));
        body.put("tools",new JSONArray().put(new JSONObject().put("fileSearch",new JSONObject().put("fileSearchStoreNames",new JSONArray().put(storeName)))));
        boolean longStory=system!=null&&system.contains("BRAS_LONG_STORY");body.put("generationConfig",new JSONObject().put("temperature",longStory?0.66:0.68).put("topP",0.90).put("maxOutputTokens",longStory||system!=null&&system.contains("BRAS_PROGRESSIVE_MASTER")?8192:6144).put("responseMimeType","application/json"));return body;
    }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}

    private String streamGroundedText(String model,String key,JSONObject body,GroundedStreamingTextCallback cb,JSONArray citations)throws Exception{/*BR_JSON_WRAP*/try{
        JSONObject payloadBody=prepareBodyForModel(model,body);
        String endpoint="https://generativelanguage.googleapis.com/v1beta/models/"+normalizeModel(model)+":streamGenerateContent?alt=sse";HttpURLConnection c=(HttpURLConnection)new URL(endpoint).openConnection();c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=UTF-8");c.setRequestProperty("Accept","text/event-stream");c.setRequestProperty("x-goog-api-key",key.trim());c.setConnectTimeout(15000);c.setReadTimeout(60000);
        try{
            try(OutputStream out=c.getOutputStream()){out.write(payloadBody.toString().getBytes("UTF-8"));out.flush();}
            int status=c.getResponseCode();if(status<200||status>=300){String error=read(c.getErrorStream());JSONObject parsed;try{parsed=new JSONObject(error);}catch(Exception ignored){parsed=new JSONObject().put("raw",error);}if(status==401||status==403)throw new AuthException(apiError(parsed,error));throw new HttpStatusException(status,"Gemini HTTP "+status+": "+apiError(parsed,error));}
            StringBuilder event=new StringBuilder(),full=new StringBuilder();
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(c.getInputStream(),"UTF-8"))){String line;while((line=reader.readLine())!=null){if(line.length()==0){if(event.length()>0){appendGroundedEvent(event.toString(),full,cb,citations);event.setLength(0);}continue;}if(line.startsWith("data:")){String data=line.substring(5).trim();if("[DONE]".equals(data))break;if(event.length()>0)event.append('\n');event.append(data);}}}
            if(event.length()>0)appendGroundedEvent(event.toString(),full,cb,citations);return full.toString().trim();
        }finally{c.disconnect();}
    }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}
    private void appendGroundedEvent(String data,StringBuilder full,GroundedStreamingTextCallback cb,JSONArray citations)throws Exception{if(data==null||data.trim().length()==0)return;JSONObject event=new JSONObject(data);collectGrounding(event,citations);String chunk=extractText(event);if(chunk.length()==0)return;String merged=mergeStreamText(full.toString(),chunk);full.setLength(0);full.append(merged);cb.onPartial(merged);}
    private void collectGrounding(JSONObject event,JSONArray citations)throws Exception{/*BR_JSON_WRAP*/try{
        JSONArray candidates=event.optJSONArray("candidates");if(candidates==null)return;for(int i=0;i<candidates.length();i++){JSONObject candidate=candidates.optJSONObject(i);JSONObject gm=candidate==null?null:candidate.optJSONObject("groundingMetadata");if(gm==null)continue;JSONArray chunks=gm.optJSONArray("groundingChunks");if(chunks==null)continue;for(int j=0;j<chunks.length();j++){JSONObject rc=chunks.optJSONObject(j)==null?null:chunks.optJSONObject(j).optJSONObject("retrievedContext");if(rc==null)continue;JSONObject citation=new JSONObject().put("book",rc.optString("title","Material consultado")).put("title",rc.optString("title","Material consultado")).put("page",rc.optInt("pageNumber",0)).put("pdf_page",rc.optInt("pageNumber",0)).put("uri",rc.optString("uri")).put("excerpt",compactExcerpt(rc.optString("text"))).put("confirmed",true).put("retrieval","Gemini File Search");JSONArray md=rc.optJSONArray("customMetadata");if(md!=null)for(int k=0;k<md.length();k++){JSONObject item=md.optJSONObject(k);if(item==null)continue;String key=item.optString("key");Object value=item.has("stringValue")?item.optString("stringValue"):item.opt("numericValue");if(key.length()>0&&value!=null)citation.put(key,value);}String dedupe=citation.optString("uri")+"|"+citation.optInt("page")+"|"+citation.optString("excerpt");boolean exists=false;for(int k=0;k<citations.length();k++)if(dedupe.equals(citations.optJSONObject(k).optString("_key")))exists=true;if(!exists){citation.put("_key",dedupe);citations.put(citation);}}}}catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}
    private String compactExcerpt(String text){if(text==null)return "";String clean=text.replaceAll("\\s+"," ").trim();return clean.length()>420?clean.substring(0,417)+"...":clean;}

    public void uploadPdf(final String apiKey,final File file,final String displayName,final UploadCallback cb){/*BR_JSON_WRAP*/try{
        AppExecutors.network().execute(new Runnable(){public void run(){/*BR_JSON_WRAP*/try{
            try{
                ensureKey(apiKey);if(file==null||!file.exists())throw new Exception("Arquivo PDF não encontrado.");if(file.length()>512L*1024L*1024L)throw new Exception("PDF maior que 512 MB.");
                URL startUrl=new URL("https://generativelanguage.googleapis.com/upload/v1beta/files");HttpURLConnection start=(HttpURLConnection)startUrl.openConnection();start.setRequestMethod("POST");start.setDoOutput(true);start.setRequestProperty("x-goog-api-key",apiKey.trim());start.setRequestProperty("X-Goog-Upload-Protocol","resumable");start.setRequestProperty("X-Goog-Upload-Command","start");start.setRequestProperty("X-Goog-Upload-Header-Content-Length",String.valueOf(file.length()));start.setRequestProperty("X-Goog-Upload-Header-Content-Type","application/pdf");start.setRequestProperty("Content-Type","application/json; charset=UTF-8");start.setConnectTimeout(30000);start.setReadTimeout(60000);
                byte[] meta=new JSONObject().put("file",new JSONObject().put("displayName",displayName)).toString().getBytes("UTF-8");OutputStream mo=start.getOutputStream();mo.write(meta);mo.close();int sc=start.getResponseCode();String startText=read(sc>=200&&sc<300?start.getInputStream():start.getErrorStream());if(sc<200||sc>=300)throw new Exception("Falha ao iniciar upload: "+startText);String uploadUrl=start.getHeaderField("X-Goog-Upload-URL");start.disconnect();if(uploadUrl==null||uploadUrl.length()==0)throw new Exception("Gemini não retornou a URL de upload.");
                HttpURLConnection up=(HttpURLConnection)new URL(uploadUrl).openConnection();up.setRequestMethod("POST");up.setDoOutput(true);up.setRequestProperty("X-Goog-Upload-Offset","0");up.setRequestProperty("X-Goog-Upload-Command","upload, finalize");up.setRequestProperty("Content-Type","application/pdf");up.setFixedLengthStreamingMode(file.length());up.setConnectTimeout(30000);up.setReadTimeout(300000);FileInputStream fin=new FileInputStream(file);OutputStream uo=up.getOutputStream();byte[] buf=new byte[65536];int n;while((n=fin.read(buf))>0)uo.write(buf,0,n);fin.close();uo.close();int uc=up.getResponseCode();String ut=read(uc>=200&&uc<300?up.getInputStream():up.getErrorStream());up.disconnect();if(uc<200||uc>=300)throw new Exception("Falha no upload do PDF: "+ut);JSONObject uj=new JSONObject(ut);JSONObject fo=uj.optJSONObject("file");if(fo==null)fo=uj;String name=fo.optString("name"),uri=fo.optString("uri");if(name.length()==0||uri.length()==0)throw new Exception("Upload concluído sem referência do arquivo.");
                for(int tries=0;tries<40;tries++){JSONObject state=getFile(apiKey,name);String st=state.optString("state");if("ACTIVE".equals(st)||st.length()==0){uri=state.optString("uri",uri);cb.onSuccess(uri,name,System.currentTimeMillis()+47L*60L*60L*1000L);return;}if("FAILED".equals(st))throw new Exception("O Gemini não conseguiu processar o PDF.");Thread.sleep(3000);}
                cb.onSuccess(uri,name,System.currentTimeMillis()+46L*60L*60L*1000L);
            }catch(Exception e){cb.onError(clean(e));}
        }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}});
    }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}

    public void generateImage(final String apiKey,final String model,final String prompt,final FileCallback cb){/*BR_JSON_WRAP*/try{
        AppExecutors.network().execute(new Runnable(){public void run(){/*BR_JSON_WRAP*/try{
            try{
                ensureKey(apiKey);
                JSONObject body=new JSONObject(); JSONArray parts=new JSONArray();parts.put(new JSONObject().put("text",prompt));
                JSONObject content=new JSONObject();content.put("role","user");content.put("parts",parts);body.put("contents",new JSONArray().put(content));
                JSONObject cfg=new JSONObject();cfg.put("responseModalities",new JSONArray().put("TEXT").put("IMAGE"));body.put("generationConfig",cfg);
                List<String> candidates=resolveCandidates(apiKey,model,Kind.IMAGE);ArrayList<String> errors=new ArrayList<String>();
                for(int m=0;m<candidates.size();m++){
                    String candidate=candidates.get(m);
                    try{
                        JSONObject response=postWithRetry(candidate,apiKey,body,1);
                        JSONArray c=response.optJSONArray("candidates");
                        if(c!=null)for(int i=0;i<c.length();i++){
                            JSONObject cont=c.getJSONObject(i).optJSONObject("content");JSONArray ps=cont==null?null:cont.optJSONArray("parts");if(ps==null)continue;
                            for(int j=0;j<ps.length();j++){JSONObject p=ps.getJSONObject(j);JSONObject inline=p.optJSONObject("inlineData");if(inline==null)inline=p.optJSONObject("inline_data");if(inline!=null&&inline.optString("data").length()>0){String mime=inline.optString("mimeType",inline.optString("mime_type","image/png"));byte[] bytes=Base64.decode(inline.optString("data"),Base64.DEFAULT);if(bytes.length>ImageStorageManager.MAX_INPUT_BYTES)throw new Exception("Imagem gerada acima do limite seguro de 24 MB.");String ext=mime.contains("jpeg")?"jpg":mime.contains("webp")?"webp":"png";File temp=new File(context.getCacheDir(),"scene_generated_"+System.currentTimeMillis()+"."+ext);FileOutputStream generated=new FileOutputStream(temp);generated.write(bytes);generated.flush();generated.getFD().sync();generated.close();Uri durable=ImageStorageManager.importImage(context,Uri.fromFile(temp),"scene_images","generated_scene",12);if(!temp.delete())AppLog.w("GeminiImage","Falha ao remover imagem temporária.");File f=new File(durable.getPath());rememberWorkingModel("last_image_model_ok",candidate);cb.onSuccess(f,mime);return;}}
                        }
                        throw new Exception(apiError(response,"O modelo não retornou uma imagem."));
                    }catch(AuthException e){throw e;}catch(Exception e){errors.add(candidate+": "+shortError(e));}
                }
                throw new Exception("Nenhum modelo de imagem disponível respondeu. "+joinErrors(errors));
            }catch(Exception e){cb.onError(clean(e));}
        }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}});
    }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}

    public SpeechRequest synthesizeSpeech(final String apiKey,final String model,final String voice,final String text,final FileCallback cb){
        return synthesizeSpeech(apiKey,"",model,voice,text,cb);
    }

    /**
     * TTS com chave principal e chave alternativa opcional. A principal recebe
     * uma repetição para falhas recuperáveis; em 429/quota abre um circuito de
     * cinco minutos e a alternativa é tentada sem expor qualquer chave à UI.
     */
    public SpeechRequest synthesizeSpeech(final String primaryApiKey,final String fallbackApiKey,final String model,final String voice,final String text,final FileCallback cb){
        return synthesizeSpeech(primaryApiKey,fallbackApiKey,model,voice,text,"",cb);
    }

    public SpeechRequest synthesizeSpeech(final String primaryApiKey,final String fallbackApiKey,final String model,final String voice,final String text,final String performanceStyle,final FileCallback cb){/*BR_JSON_WRAP*/try{
        final SpeechRequest request=new SpeechRequest();
        AppExecutors.network().execute(new Runnable(){public void run(){/*BR_JSON_WRAP*/try{
            try{
                request.requireActive();
                String primary=primaryApiKey==null?"":primaryApiKey.trim();
                String fallback=fallbackApiKey==null?"":fallbackApiKey.trim();
                if(primary.length()<20&&fallback.length()<20)throw new Exception("Configure ao menos uma chave da API Gemini em Configurações.");
                String ttsPrompt=PortugueseNarrationSanitizer.sanitize(text==null?"":text).trim();
                JSONObject body=new JSONObject();JSONObject content=new JSONObject();content.put("role","user");content.put("parts",new JSONArray().put(new JSONObject().put("text",ttsPrompt)));body.put("contents",new JSONArray().put(content));
                JSONObject prebuilt=new JSONObject().put("voiceName",voice==null||voice.length()==0?"Charon":voice);
                JSONObject voiceConfig=new JSONObject().put("prebuiltVoiceConfig",prebuilt);
                JSONObject speechConfig=new JSONObject().put("voiceConfig",voiceConfig);
                JSONObject cfg=new JSONObject().put("responseModalities",new JSONArray().put("AUDIO")).put("speechConfig",speechConfig);body.put("generationConfig",cfg);
                long now=System.currentTimeMillis();long circuitUntil=ttsPrimaryCircuitUntil;
                ArrayList<String> keys=new ArrayList<String>();ArrayList<String> labels=new ArrayList<String>();
                if(primary.length()>=20&&now>=circuitUntil){keys.add(primary);labels.add("principal");}
                if(fallback.length()>=20&&!fallback.equals(primary)){keys.add(fallback);labels.add("alternativa");}
                if(keys.isEmpty()){
                    if(primary.length()>=20&&fallback.length()<20)throw new Exception("A chave principal atingiu o limite e está em espera por alguns minutos. A voz Android continua disponível.");
                    throw new Exception("Nenhuma chave TTS disponível neste momento.");
                }
                ArrayList<String> errors=new ArrayList<String>();
                for(int keyIndex=0;keyIndex<keys.size();keyIndex++){
                    String selectedKey=keys.get(keyIndex),keyLabel=labels.get(keyIndex);
                    List<String> candidates=resolveCandidates(selectedKey,model,Kind.TTS);
                    boolean moveToNextKey=false;
                    for(int i=0;i<candidates.size();i++){
                        request.requireActive();
                        String candidate=candidates.get(i);
                        try{
                            AudioData ad;
                            if(isInteractionsTtsModel(candidate))ad=synthesizeWithInteractions(candidate,selectedKey,ttsPrompt,voice,performanceStyle,request);
                            else{JSONObject response=postWithRetry(candidate,selectedKey,body,1,request);ad=extractAudio(response);if(ad==null)throw new Exception(apiError(response,"O modelo não retornou áudio."));}
                            request.requireActive();
                            File wav=new File(context.getCacheDir(),"tts_"+System.currentTimeMillis()+".wav");writeWav(wav,ad.bytes,ad.sampleRate);rememberWorkingModel("last_tts_model_ok",candidate);
                            if(request.isCancelled()){if(!wav.delete())AppLog.w("GeminiTTS","Falha ao remover áudio de uma solicitação cancelada.");return;}
                            if("principal".equals(keyLabel)){ttsPrimaryCircuitUntil=0L;settings.edit().remove(PREF_TTS_PRIMARY_CIRCUIT_UNTIL).apply();}
                            cb.onSuccess(wav,"audio/wav");return;
                        }catch(AuthException e){
                            errors.add(keyLabel+"/"+candidate+": autorização recusada");moveToNextKey=true;break;
                        }catch(Exception e){
                            errors.add(keyLabel+"/"+candidate+": "+shortError(e));
                            if("principal".equals(keyLabel)&&isQuotaFailure(e)){
                                ttsPrimaryCircuitUntil=System.currentTimeMillis()+TTS_PRIMARY_CIRCUIT_MS;
                                moveToNextKey=true;break;
                            }
                        }
                    }
                    if(moveToNextKey)continue;
                }
                throw new Exception("Nenhum modelo TTS disponível respondeu. "+joinErrors(errors));
            }catch(Exception e){if(!request.isCancelled()&&!(e instanceof SpeechCancelledException))cb.onError(clean(e));}
        }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}});
        return request;
    }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}


    /** Gemini 3.1 TTS usa a API Interactions. Modelos 2.5 antigos permanecem no
     * generateContent apenas como fallback de compatibilidade. */
    private boolean isInteractionsTtsModel(String model){
        String value=normalizeModel(model).toLowerCase(Locale.US);
        return (value.contains("gemini-3.1") || value.contains("gemini-3.8")) && value.contains("tts");
    }

    /** Voice metadata is never prepended to the transcript or read aloud. */
    private String vocalStyle(){
        String profile=settings.getString("tts_vocal_profile","Voz brasileira, dicção clara, tom natural");
        String style=settings.getString("tts_vocal_style","Interpretação expressiva, sem exageros nem pausas artificiais");
        String metadata=(profile==null?"":profile.trim())+". "+(style==null?"":style.trim());
        metadata=metadata.replaceAll("[\\r\\n<>]"," ").trim();
        return metadata.length()>600?metadata.substring(0,600):metadata;
    }
    private static String GeminiTtsPerformanceDirection(String raw){
        if(raw==null||raw.trim().isEmpty())return "";
        String clean=raw.replaceAll("[\\r\\n<>]"," ").trim();
        if(clean.length()>260)clean=clean.substring(0,260);
        return ". "+clean;
    }
    private AudioData synthesizeWithInteractions(String model,String key,String ttsPrompt,String voice,String performanceStyle,SpeechRequest request)throws Exception{/*BR_JSON_WRAP*/try{
        JSONObject body=new JSONObject();
        body.put("model",normalizeModel(model));
        // Gemini 3.8 receives a literal transcript and separate voice directions.
        // Legacy Interactions models retain their minimal, transcript-only request.
        boolean metadata38=normalizeModel(model).startsWith("gemini-3.8-");
        if(metadata38){
            JSONObject style=new JSONObject().put("type","speech_metadata")
                     .put("style",((performanceStyle!=null&&performanceStyle.startsWith("Natural "))?"Dicção natural em português brasileiro":vocalStyle())+GeminiTtsPerformanceDirection(performanceStyle));
            JSONObject transcript=new JSONObject().put("type","text").put("text",GeminiTtsPerformance.taggedTranscript(ttsPrompt))
                    .put("annotations",new JSONArray().put(style));
            JSONObject userInput=new JSONObject().put("type","user_input")
                    .put("content",new JSONArray().put(transcript));
            body.put("input",new JSONArray().put(userInput));
            body.put("response_format",new JSONObject().put("type","audio").put("mime_type","audio/wav"));
        }else{
            body.put("input",ttsPrompt);
            body.put("response_format",new JSONObject().put("type","audio"));
        }
        String selectedVoice=voice==null||voice.trim().length()==0?"Charon":voice.trim();
        JSONObject speech=new JSONObject().put("voice",selectedVoice);
        body.put("generation_config",new JSONObject().put("speech_config",new JSONArray().put(speech)));
        JSONObject response=postInteractionsWithRetry(key,body,NarrationPlaybackPolicy.CHARON_RECOVERABLE_RETRIES,request);
        AudioData audio=extractInteractionAudio(response);
        if(audio==null||audio.bytes==null||audio.bytes.length==0)throw new Exception(apiError(response,"O Gemini TTS não retornou áudio válido."));
        return audio;
    }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}

    private JSONObject postInteractionsWithRetry(String key,JSONObject body,int retries,SpeechRequest request)throws Exception{
        int attempts=0;
        while(true){
            if(request!=null)request.requireActive();
            try{return postInteraction(key,body,request);}catch(HttpStatusException e){
                if(e.status==401||e.status==403)throw new AuthException(e.getMessage());
                boolean recoverable=e.status==429||e.status==500||e.status==502||e.status==503||e.status==504;
                if(recoverable&&attempts<retries){attempts++;sleepRetry(900L+1000L*attempts,request);continue;}
                throw e;
            }catch(java.net.SocketTimeoutException e){
                if(request!=null)request.requireActive();if(attempts<retries){attempts++;sleepRetry(900L+1000L*attempts,request);continue;}throw e;
            }catch(java.io.IOException e){
                if(request!=null)request.requireActive();if(attempts<retries){attempts++;sleepRetry(900L+1000L*attempts,request);continue;}throw e;
            }
        }
    }

    private JSONObject postInteraction(String key,JSONObject body,SpeechRequest request)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL("https://generativelanguage.googleapis.com/v1beta/interactions").openConnection();
        if(request!=null)request.bind(c);
        c.setRequestMethod("POST");c.setDoOutput(true);
        c.setRequestProperty("Content-Type","application/json; charset=UTF-8");
        c.setRequestProperty("Accept","application/json");
        c.setRequestProperty("x-goog-api-key",key.trim());
        c.setRequestProperty("Api-Revision","2026-05-20");
        c.setConnectTimeout(NarrationPlaybackPolicy.CHARON_CONNECT_TIMEOUT_MS);c.setReadTimeout(NarrationPlaybackPolicy.CHARON_READ_TIMEOUT_MS);
        try{
            try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes("UTF-8"));out.flush();}
            if(request!=null)request.requireActive();
            return parseResponse(c);
        }finally{c.disconnect();if(request!=null)request.unbind(c);}
    }

    private AudioData extractInteractionAudio(JSONObject response){
        if(response==null)return null;
        JSONObject direct=response.optJSONObject("output_audio");if(direct==null)direct=response.optJSONObject("outputAudio");
        AudioData data=audioFromObject(direct);if(data!=null)return data;
        return findAudioRecursively(response,0);
    }

    private AudioData findAudioRecursively(Object value,int depth){
        if(value==null||depth>10)return null;
        if(value instanceof JSONObject){
            JSONObject object=(JSONObject)value;AudioData direct=audioFromObject(object);if(direct!=null)return direct;
            java.util.Iterator<String> keys=object.keys();
            while(keys.hasNext()){String key=keys.next();AudioData found=findAudioRecursively(object.opt(key),depth+1);if(found!=null)return found;}
        }else if(value instanceof JSONArray){
            JSONArray array=(JSONArray)value;for(int i=0;i<array.length();i++){AudioData found=findAudioRecursively(array.opt(i),depth+1);if(found!=null)return found;}
        }
        return null;
    }

    private AudioData audioFromObject(JSONObject object){
        if(object==null)return null;
        String encoded=object.optString("data","");
        if(encoded.length()==0){JSONObject audio=object.optJSONObject("audio");if(audio!=null)return audioFromObject(audio);return null;}
        String type=object.optString("type",object.optString("mime_type",object.optString("mimeType",""))).toLowerCase(Locale.US);
        boolean audioLike=type.length()==0||type.contains("audio")||object.has("sample_rate")||object.has("sampleRate");
        if(!audioLike)return null;
        try{
            int rate=object.optInt("sample_rate",object.optInt("sampleRate",24000));
            String mime=object.optString("mime_type",object.optString("mimeType",""));
            int pos=mime.indexOf("rate=");if(pos>=0){String raw=mime.substring(pos+5).replaceAll("[^0-9].*$","");try{rate=Integer.parseInt(raw);}catch(Exception ignored){AppLog.ignored("GeminiService","Taxa TTS inválida; usando 24 kHz.",ignored);}}
            return new AudioData(Base64.decode(encoded,Base64.DEFAULT),rate<=0?24000:rate);
        }catch(Exception error){AppLog.w("GeminiTTS","Áudio Interactions inválido.",error);return null;}
    }

    private static boolean isQuotaFailure(Exception error){
        if(error instanceof HttpStatusException&&((HttpStatusException)error).status==429)return true;
        String value=clean(error).toLowerCase(Locale.ROOT);
        return value.contains("429")||value.contains("quota")||value.contains("resource_exhausted")||value.contains("rate limit");
    }

    public List<String> listAvailableTextModels(String apiKey)throws Exception{return resolveCandidates(apiKey,"",Kind.TEXT);}
    public String getLastWorkingTextModel(){return settings.getString("last_text_model_ok","");}
    public String getLastWorkingImageModel(){return settings.getString("last_image_model_ok","");}
    public String getLastWorkingTtsModel(){return settings.getString("last_tts_model_ok","");}
    public long ttsPrimaryCircuitRemainingMs(){return Math.max(0L,ttsPrimaryCircuitUntil-System.currentTimeMillis());}
    public void resetTtsPrimaryCircuit(){ttsPrimaryCircuitUntil=0L;settings.edit().remove(PREF_TTS_PRIMARY_CIRCUIT_UNTIL).apply();}

    private List<String> resolveCandidates(String apiKey,String configured,Kind kind)throws Exception{
        if(kind==Kind.TEXT){
            // A última chamada bem-sucedida nunca deve reordenar o próximo turno.
            // Preferência fixa primeiro; única reserva automática: Flash-Lite.
            return GeminiTextModelPriority.ordered(configured);
        }
        LinkedHashSet<String> ordered=new LinkedHashSet<String>();
        String remembered=settings.getString(kind==Kind.IMAGE?"last_image_model_ok":"last_tts_model_ok","");
        String rememberedClean=normalizeModel(remembered),configuredClean=normalizeModel(configured);
        if(configuredClean.length()>0)ordered.add(configuredClean);
        if(rememberedClean.length()>0)ordered.add(rememberedClean);
        if(kind==Kind.IMAGE){ordered.add("gemini-3.1-flash-image");ordered.add("gemini-3-pro-image");}
        else {ordered.add("gemini-3.8-flash-tts");ordered.add("gemini-3.8-flash-lite-tts");ordered.add("gemini-3.1-flash-tts-preview");ordered.add("gemini-2.5-flash-preview-tts");}

        // Não chama models.list em toda cena. Essa consulta extra era feita antes de cada
        // geração e aumentava sensivelmente o tempo de resposta. Os candidatos são tentados
        // diretamente; o último modelo que funcionou permanece em primeiro lugar.
        ArrayList<String> result=new ArrayList<String>();result.addAll(ordered);
        if(result.isEmpty())throw new Exception("Nenhum modelo compatível foi configurado para "+kind.name().toLowerCase(Locale.US)+".");
        return result;
    }

    private List<String> listModels(String key,Kind kind)throws Exception{
        ArrayList<String> out=new ArrayList<String>();String page="";
        do{
            String endpoint="https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000"+(page.length()>0?"&pageToken="+URLEncoder.encode(page,"UTF-8"):"");
            JSONObject json=get(endpoint,key);JSONArray models=json.optJSONArray("models");
            if(models!=null)for(int i=0;i<models.length();i++){
                JSONObject m=models.optJSONObject(i);if(m==null)continue;String name=normalizeModel(m.optString("name"));if(name.length()==0)continue;
                JSONArray methods=m.optJSONArray("supportedGenerationMethods");boolean gen=false;if(methods!=null)for(int j=0;j<methods.length();j++)if("generateContent".equals(methods.optString(j)))gen=true;if(!gen)continue;
                String low=name.toLowerCase(Locale.US);
                boolean match;
                if(kind==Kind.IMAGE)match=low.contains("image")&&!low.contains("embedding");
                else if(kind==Kind.TTS)match=low.contains("tts");
                else match=!low.contains("image")&&!low.contains("tts")&&!low.contains("live")&&!low.contains("embedding")&&!low.contains("veo")&&!low.contains("imagen")&&(low.contains("flash")||low.contains("pro"));
                if(match&&!out.contains(name))out.add(name);
            }
            page=json.optString("nextPageToken");
        }while(page.length()>0);
        return out;
    }

    /** Retries transient streaming failures only while no visible text has been emitted. */
    private String streamTextWithRetry(String model,String key,JSONObject body,final StreamingTextCallback cb,int retries)throws Exception{
        JSONObject payloadBody=prepareBodyForModel(model,body);
        int attempts=0;
        while(true){
            final int[] emitted={0};
            StreamingTextCallback tracking=new StreamingTextCallback(){
                public void onPartial(String text){emitted[0]=Math.max(emitted[0],text==null?0:text.length());cb.onPartial(text);}
                public void onSuccess(String text){}
                public void onError(String error){}
            };
            try{return streamText(model,key,payloadBody,tracking);}catch(Exception e){
                if(emitted[0]>0)throw e;
                if(!isTransientTextFailure(e)||attempts>=retries)throw e;
                attempts++;sleepRetry(700L+(attempts*900L),null);
            }
        }
    }

    private static boolean isTransientTextFailure(Exception e){
        for(Throwable cause=e;cause!=null;cause=cause.getCause()){
            if(cause instanceof HttpStatusException)return RemoteMasterTransportPolicy.retryableHttp(((HttpStatusException)cause).status);
            if(cause instanceof AuthException)return false;
            if(cause instanceof java.io.IOException||cause instanceof org.json.JSONException)return true;
            if(cause.getCause()==cause)break;
        }
        return false;
    }

    private String streamText(String model,String key,JSONObject body,StreamingTextCallback cb)throws Exception{
        String endpoint="https://generativelanguage.googleapis.com/v1beta/models/"+normalizeModel(model)+":streamGenerateContent?alt=sse";
        HttpURLConnection c=(HttpURLConnection)new URL(endpoint).openConnection();c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=UTF-8");c.setRequestProperty("Accept","text/event-stream");c.setRequestProperty("x-goog-api-key",key.trim());c.setConnectTimeout(15000);c.setReadTimeout(90000);
        try{
            try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes("UTF-8"));out.flush();}
            int status=c.getResponseCode();if(status<200||status>=300){String error=read(c.getErrorStream());JSONObject parsed;try{parsed=new JSONObject(error);}catch(Exception ignored){parsed=new JSONObject().put("raw",error);}if(status==401||status==403)throw new AuthException(apiError(parsed,error));throw new HttpStatusException(status,"Gemini HTTP "+status+": "+apiError(parsed,error));}
            StringBuilder event=new StringBuilder(),full=new StringBuilder();
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(c.getInputStream(),"UTF-8"))){String line;
                while((line=reader.readLine())!=null){
                    if(line.length()==0){if(event.length()>0){appendStreamEvent(event.toString(),full,cb);event.setLength(0);}continue;}
                    if(line.startsWith("data:")){String data=line.substring(5).trim();if("[DONE]".equals(data))break;if(event.length()>0)event.append('\n');event.append(data);}
                }
            }
            if(event.length()>0)appendStreamEvent(event.toString(),full,cb);return full.toString().trim();
        }finally{c.disconnect();}
    }

    private void appendStreamEvent(String data,StringBuilder full,StreamingTextCallback cb)throws Exception{
        if(data==null||data.trim().length()==0)return;JSONObject event=new JSONObject(data);String chunk=extractText(event);if(chunk.length()==0)return;String merged=mergeStreamText(full.toString(),chunk);full.setLength(0);full.append(merged);cb.onPartial(merged);
    }

    /** Alguns modelos enviam fragmentos incrementais; outros podem repetir o prefixo. */
    private static String mergeStreamText(String current,String chunk){
        return PortugueseNarrationSanitizer.mergeStreamingText(current,chunk);
    }

    private JSONObject postWithRetry(String model,String key,JSONObject body,int retries)throws Exception{
        return postWithRetry(model,key,body,retries,null);
    }

    private JSONObject postWithRetry(String model,String key,JSONObject body,int retries,SpeechRequest request)throws Exception{
        JSONObject payloadBody=prepareBodyForModel(model,body);
        int attempts=0;
        while(true){
            if(request!=null)request.requireActive();
            try{return post(modelEndpoint(model),key,payloadBody,request);}catch(HttpStatusException e){
                if(e.status==401||e.status==403)throw new AuthException(e.getMessage());
                boolean recoverable=e.status==429||e.status==500||e.status==502||e.status==503||e.status==504;
                if(recoverable&&attempts<retries){attempts++;sleepRetry(650L+900L*attempts,request);continue;}
                throw e;
            }catch(java.net.SocketTimeoutException e){
                if(request!=null)request.requireActive();if(attempts<retries){attempts++;sleepRetry(650L+900L*attempts,request);continue;}throw e;
            }catch(java.io.IOException e){
                if(request!=null)request.requireActive();if(attempts<retries){attempts++;sleepRetry(650L+900L*attempts,request);continue;}throw e;
            }
        }
    }

    public static boolean isModel38Text(String model){
        if(model==null)return false;
        String m=model.toLowerCase(Locale.ROOT).trim();
        if(m.startsWith("models/"))m=m.substring(7);
        if(!m.contains("3.8"))return false;
        if(m.contains("tts")||m.contains("audio")||m.contains("image"))return false;
        return true;
    }

    public static JSONObject prepareBodyForModel(String candidate,JSONObject originalBody){
        if(originalBody==null)return null;
        try{
            JSONObject body=new JSONObject(originalBody.toString());
            JSONObject genConfig=body.optJSONObject("generationConfig");
            if(isModel38Text(candidate)){
                if(genConfig==null){
                    genConfig=new JSONObject();
                    body.put("generationConfig",genConfig);
                }
                JSONObject thinkingConfig=new JSONObject();
                thinkingConfig.put("thinkingLevel","LOW");
                genConfig.put("thinkingConfig",thinkingConfig);
                genConfig.remove("temperature");
            }else if(genConfig!=null){
                genConfig.remove("thinkingConfig");
            }
            return body;
        }catch(Exception e){
            return originalBody;
        }
    }

    private JSONObject getFile(String key,String name)throws Exception{HttpURLConnection c=(HttpURLConnection)new URL("https://generativelanguage.googleapis.com/v1beta/"+name).openConnection();c.setRequestMethod("GET");c.setRequestProperty("x-goog-api-key",key.trim());c.setConnectTimeout(20000);c.setReadTimeout(60000);return parseAndDisconnect(c);}
    private JSONObject get(String endpoint,String key)throws Exception{HttpURLConnection c=(HttpURLConnection)new URL(endpoint).openConnection();c.setRequestMethod("GET");c.setRequestProperty("x-goog-api-key",key.trim());c.setRequestProperty("Accept","application/json");c.setConnectTimeout(20000);c.setReadTimeout(60000);return parseAndDisconnect(c);}

    private String modelEndpoint(String model){String m=normalizeModel(model);if(m.length()==0)m="gemini-3.5-flash";return "https://generativelanguage.googleapis.com/v1beta/models/"+m+":generateContent";}
    private String normalizeModel(String model){String m=model==null?"":model.trim();if(m.startsWith("models/"))m=m.substring(7);return m;}
    private boolean isLegacyModel(String model){String m=model==null?"":model.toLowerCase(Locale.US);return m.startsWith("gemini-2.0")||m.startsWith("gemini-2.5")||m.contains("preview-05-")||m.contains("preview-09-");}

    private JSONObject postRaw(String endpoint,String key,JSONObject body,int readTimeout)throws Exception{HttpURLConnection c=(HttpURLConnection)new URL(endpoint).openConnection();c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=UTF-8");c.setRequestProperty("x-goog-api-key",key.trim());c.setConnectTimeout(30000);c.setReadTimeout(readTimeout);try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes("UTF-8"));}return parseAndDisconnect(c);}

    private JSONObject post(String endpoint,String key,JSONObject body)throws Exception{
        return post(endpoint,key,body,null);
    }

    private JSONObject post(String endpoint,String key,JSONObject body,SpeechRequest request)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(endpoint).openConnection();c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=UTF-8");c.setRequestProperty("x-goog-api-key",key.trim());c.setConnectTimeout(15000);c.setReadTimeout(90000);
        if(request!=null){request.bind(c);c.setConnectTimeout(NarrationPlaybackPolicy.CHARON_CONNECT_TIMEOUT_MS);c.setReadTimeout(NarrationPlaybackPolicy.CHARON_READ_TIMEOUT_MS);}
        try{
            try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes("UTF-8"));out.flush();}
            if(request!=null)request.requireActive();
            return parseResponse(c);
        }finally{c.disconnect();if(request!=null)request.unbind(c);}
    }

    private static void sleepRetry(long delay,SpeechRequest request)throws Exception{
        long remaining=Math.max(0L,delay);
        while(remaining>0L){
            if(request!=null)request.requireActive();
            long step=Math.min(200L,remaining);Thread.sleep(step);remaining-=step;
        }
    }

    private JSONObject parseAndDisconnect(HttpURLConnection c)throws Exception{try{return parseResponse(c);}finally{if(c!=null)c.disconnect();}}

    private JSONObject parseResponse(HttpURLConnection c)throws Exception{/*BR_JSON_WRAP*/try{
        int status=c.getResponseCode();String text=read(status>=200&&status<300?c.getInputStream():c.getErrorStream());JSONObject result;try{result=new JSONObject(text);}catch(Exception e){result=new JSONObject().put("raw",text);}if(status<200||status>=300)throw new HttpStatusException(status,"Gemini HTTP "+status+": "+apiError(result,text));return result;
    }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}

    /**
     * Preserva exatamente os espaços enviados nos deltas do streaming.
     *
     * Remover o espaço inicial de cada fragmento fazia "a floresta" chegar como
     * "afloresta" quando o servidor dividia a resposta entre as duas palavras.
     * O resultado completo é aparado apenas ao encerrar a resposta.
     */
    private String extractText(JSONObject response){StringBuilder b=new StringBuilder();JSONArray c=response.optJSONArray("candidates");if(c==null)return "";for(int i=0;i<c.length();i++){JSONObject content=c.optJSONObject(i)==null?null:c.optJSONObject(i).optJSONObject("content");JSONArray parts=content==null?null:content.optJSONArray("parts");if(parts==null)continue;for(int j=0;j<parts.length();j++){JSONObject p=parts.optJSONObject(j);if(p==null||p.optBoolean("thought",false))continue;String t=p.optString("text");if(t.length()>0){if(b.length()>0)b.append("\n");b.append(t);}}}return b.toString();}

    private AudioData extractAudio(JSONObject response){JSONArray c=response.optJSONArray("candidates");if(c==null)return null;for(int i=0;i<c.length();i++){JSONObject content=c.optJSONObject(i)==null?null:c.optJSONObject(i).optJSONObject("content");JSONArray parts=content==null?null:content.optJSONArray("parts");if(parts==null)continue;for(int j=0;j<parts.length();j++){JSONObject p=parts.optJSONObject(j);if(p==null)continue;JSONObject in=p.optJSONObject("inlineData");if(in==null)in=p.optJSONObject("inline_data");if(in!=null&&in.optString("data").length()>0){String mime=in.optString("mimeType",in.optString("mime_type","audio/L16;rate=24000"));int rate=24000;int pos=mime.indexOf("rate=");if(pos>=0){String r=mime.substring(pos+5).replaceAll("[^0-9].*$","");try{rate=Integer.parseInt(r);}catch(Exception ignored){AppLog.ignored("GeminiService","Falha tolerada; a execução continuou.",ignored);}}return new AudioData(Base64.decode(in.optString("data"),Base64.DEFAULT),rate);}}}return null;}

    private static void writeWav(File file,byte[] pcm,int sampleRate)throws Exception{FileOutputStream out=new FileOutputStream(file);if(pcm.length>=12&&pcm[0]=='R'&&pcm[1]=='I'&&pcm[2]=='F'&&pcm[3]=='F'&&pcm[8]=='W'&&pcm[9]=='A'&&pcm[10]=='V'&&pcm[11]=='E'){try{out.write(pcm);}finally{out.close();}return;}int dataLen=pcm.length;int total=dataLen+36;int byteRate=sampleRate*2;out.write(new byte[]{'R','I','F','F'});writeIntLE(out,total);out.write(new byte[]{'W','A','V','E','f','m','t',' '});writeIntLE(out,16);writeShortLE(out,1);writeShortLE(out,1);writeIntLE(out,sampleRate);writeIntLE(out,byteRate);writeShortLE(out,2);writeShortLE(out,16);out.write(new byte[]{'d','a','t','a'});writeIntLE(out,dataLen);out.write(pcm);out.close();}
    private static void writeIntLE(FileOutputStream o,int v)throws Exception{o.write(v&255);o.write((v>>8)&255);o.write((v>>16)&255);o.write((v>>24)&255);}private static void writeShortLE(FileOutputStream o,int v)throws Exception{o.write(v&255);o.write((v>>8)&255);}
    private static String read(InputStream in)throws Exception{if(in==null)return "";BufferedReader r=new BufferedReader(new InputStreamReader(in,"UTF-8"));StringBuilder b=new StringBuilder();String line;while((line=r.readLine())!=null)b.append(line).append('\n');r.close();return b.toString();}

    /** Converte respostas técnicas da API em mensagens úteis e integralmente em PT-BR. */
    private static String friendlyRagFailure(String displayName,Exception direct,Exception fallback){
        String raw=(shortError(direct)+" "+shortError(fallback)).toLowerCase(Locale.ROOT);
        if(raw.contains("max_tokens_per_chunk")||raw.contains("maxtokensperchunk")||raw.contains("chunking_config")||raw.contains("chunkingconfig"))
            return "Não foi possível dividir este PDF para indexação. A versão atual usa a divisão automática do Gemini; tente novamente. Os outros livros não foram apagados.";
        if(raw.contains("429")||raw.contains("resource_exhausted")||raw.contains("quota"))
            return "O limite temporário de indexação do Gemini foi atingido. Aguarde alguns minutos e toque em INDEXAR AGORA. Os livros já prontos continuam disponíveis.";
        if(raw.contains("401")||raw.contains("403")||raw.contains("permission_denied")||raw.contains("api key"))
            return "A chave do Gemini não foi autorizada para indexar arquivos. Confira a chave em Configurações e tente novamente.";
        if(raw.contains("100 mb")||raw.contains("too large")||raw.contains("request entity too large")||raw.contains("413"))
            return "Este PDF ultrapassa o limite aceito pela Biblioteca do Mestre. Divida ou reduza o arquivo e tente novamente.";
        if(raw.contains("invalid argument")||raw.contains("invalid_argument")||raw.contains("http 400"))
            return "O Gemini recusou este PDF por formato ou conteúdo inválido. Confirme que o arquivo abre normalmente e tente reindexar. Os demais manuais não foram afetados.";
        if(raw.contains("timeout")||raw.contains("timed out")||raw.contains("demorou mais"))
            return "A indexação demorou mais que o esperado. Toque em INDEXAR AGORA novamente; o aplicativo continuará do ponto seguro.";
        return "Não foi possível indexar "+displayName+". Tente novamente. Os outros livros e a campanha permanecem preservados.";
    }

    private static String apiError(JSONObject json,String fallback){JSONObject e=json.optJSONObject("error");if(e!=null)return e.optString("message",fallback);String block=json.optString("promptFeedback");return block.length()>0?block:fallback;}
    private static void ensureKey(String key)throws Exception{if(key==null||key.trim().length()<20)throw new Exception("Configure sua chave da API Gemini em Configurações.");}
    private void rememberWorkingModel(String key,String model){settings.edit().putString(key,model).apply();}
    private static String shortError(Exception e){String s=clean(e).replaceAll("\\s+"," ").trim();return s.length()>180?s.substring(0,177)+"...":s;}
    private static String joinErrors(List<String> errors){StringBuilder b=new StringBuilder();int start=Math.max(0,errors.size()-3);for(int i=start;i<errors.size();i++){if(b.length()>0)b.append(" | ");b.append(errors.get(i));}return b.toString();}
    private static String clean(Exception e){return e.getMessage()==null?e.toString():e.getMessage();}
    private static class AudioData{final byte[] bytes;final int sampleRate;AudioData(byte[] b,int r){bytes=b;sampleRate=r;}}
    private static class HttpStatusException extends Exception{final int status;HttpStatusException(int status,String message){super(message);this.status=status;}}
    private static class AuthException extends Exception{AuthException(String message){super(message);}}
    private static class SpeechCancelledException extends Exception{SpeechCancelledException(){super("Solicitação de voz cancelada.");}}

    public static List<String> chunkText(String text,int max){ArrayList<String> out=new ArrayList<String>();if(text==null)return out;String[] sentences=text.trim().split("(?<=[.!?…])\\s+");StringBuilder b=new StringBuilder();for(int i=0;i<sentences.length;i++){String s=sentences[i].trim();if(s.length()==0)continue;if(b.length()>0&&b.length()+1+s.length()>max){out.add(b.toString());b.setLength(0);}if(s.length()>max){if(b.length()>0){out.add(b.toString());b.setLength(0);}int p=0;while(p<s.length()){int end=Math.min(s.length(),p+max);out.add(s.substring(p,end));p=end;}}else{if(b.length()>0)b.append(' ');b.append(s);}}if(b.length()>0)out.add(b.toString());return out;}
}
