package br.com.tutorclinico;

import android.app.Activity;
import android.Manifest;
import android.content.pm.PackageManager;
import android.app.AlertDialog;
import android.print.PrintManager;
import android.print.PrintAttributes;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.os.Bundle;
import android.content.res.Configuration;
import android.util.Log;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.Toast;

import org.json.JSONObject;
import org.json.JSONArray;

import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public final class MainActivity extends Activity {
    // Clean orphaned temporary recordings only once per app process.
    // Activity recreation must not delete audio still being processed by the old instance.
    private static final java.util.concurrent.atomic.AtomicBoolean audioCleanedThisProcess =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    private static final int MIC_PERMISSION = 903;
    private static final int PRIVATE_LIBRARY_CODE=915;
    private static final int DIVA_STUDY_CODE=916;
    private boolean divaStudyPickerPending=false;
    private final java.util.concurrent.atomic.AtomicBoolean divaStudyBusy=new java.util.concurrent.atomic.AtomicBoolean(false);
    private boolean privateLibraryPickerPending=false;
    private final java.util.concurrent.atomic.AtomicBoolean privateLibraryBusy=new java.util.concurrent.atomic.AtomicBoolean(false);
    private static final int AUDIO_FILE_CODE = 904;
    private static final int TRANSCRIPT_FILE_CODE = 905;
    private static final int ATTACHMENT_IMPORT_CODE = 906, ATTACHMENT_EXPORT_CODE = 907;
    private String pendingAttachmentCase,pendingAttachmentTitle,pendingAttachmentClass;
    private byte[] pendingAttachmentExport;
    private String pendingTranscriptToken;
    private static final int TRANSCRIPT_EXPORT_CODE=914;
    private byte[] pendingTranscriptExport;
    private boolean transcriptExportAuthPending;
    private void clearPendingTranscriptExport(){
        if(pendingTranscriptExport!=null)java.util.Arrays.fill(pendingTranscriptExport,(byte)0);
        pendingTranscriptExport=null;transcriptExportAuthPending=false;
    }
    private MlSessionEngine ml;
    private final java.util.concurrent.ExecutorService semanticWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private final java.util.concurrent.atomic.AtomicBoolean semanticBusy=new java.util.concurrent.atomic.AtomicBoolean(false);
    private volatile long semanticEpoch=0;
    private volatile long accessEpoch=0;
    private final EcoEmbeddingCache embeddingCache=new EcoEmbeddingCache();
    // Accessed exclusively by semanticWorker. The loaded model contains no patient data.
    private NeuralSemanticEngine warmSemanticEngine;
    private long warmSemanticLastUsed;
    private void closeWarmSemantic(){
        NeuralSemanticEngine engine=warmSemanticEngine;warmSemanticEngine=null;
        if(engine!=null)try{engine.close();}catch(Exception ignored){}
    }
    private void releaseWarmSemantic(){try{semanticWorker.execute(this::closeWarmSemantic);}catch(java.util.concurrent.RejectedExecutionException ignored){}}
    private void scheduleWarmRelease(){
        main.postDelayed(()->{try{semanticWorker.execute(()->{if(android.os.SystemClock.elapsedRealtime()-warmSemanticLastUsed>=30000L)closeWarmSemantic();});}catch(java.util.concurrent.RejectedExecutionException ignored){}},31000L);
    }
    private volatile String semanticJobId="";
    private String selectedAsrModel="small";
    private String selectedMicEngine="whisper-base";
    private static final int EXPORT_CODE = 901;
    private static final int IMPORT_CODE = 902;
    private static final int ARCHIVE_EXPORT_CODE=908, ARCHIVE_IMPORT_CODE=909, VAULT_EXPORT_CODE=910, VAULT_IMPORT_CODE=911, LOCAL_VAULT_EXPORT_CODE=912, ADVANCED_LLM_CODE=913;
    private boolean backupPickerPending=false;
    private Uri pendingBackupUri;
    private boolean modelPickerPending=false;
    private Uri pendingModelUri;
    private int pendingModelKind=0;
    private int pendingCheckpointSlot=-1;
    private boolean pendingVaultDiary=false;
    private final java.util.concurrent.atomic.AtomicBoolean archiveBusy=new java.util.concurrent.atomic.AtomicBoolean(false);
    private volatile java.util.concurrent.atomic.AtomicBoolean archiveCancel;
    private WebView web;
    private SecureStore store;
    private SharedPreferences pref;
    private byte[] pendingExport;
    private String pendingPassword;
    private void clearPendingBackup(){
        if(archiveCancel!=null)archiveCancel.set(true);
        if(pendingExport!=null)java.util.Arrays.fill(pendingExport,(byte)0);
        pendingExport=null;pendingPassword=null;pendingVaultDiary=false;pendingCheckpointSlot=-1;
    }
    private boolean privateOperationAuthorized(){
        if(!unlocked||isFinishing()||isDestroyed())return false;
        if(backgroundAt>0&&System.currentTimeMillis()-backgroundAt>120000){
            requestUnlock();return false;
        }
        return true;
    }
    private final java.util.concurrent.atomic.AtomicBoolean automaticCheckpointRunning=new java.util.concurrent.atomic.AtomicBoolean(false);
    private volatile java.util.concurrent.atomic.AtomicBoolean automaticCheckpointCancel;
    private volatile boolean foreground=true;
    private volatile boolean largeVaultMode=false;
    private volatile boolean unlocked = false;
    private boolean showingLock = false;
    private long backgroundAt = 0;
    private boolean initialUnlockDone=false;
    private boolean startupReady=false, startupFailed=false;
    private volatile boolean journalWhileLocked=false;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
        store = new SecureStore(this);
        // On a new process, purge files abandoned by prior crashes. This must NOT
        // run again on an Activity recreation while a previous worker is still alive.
        if(audioCleanedThisProcess.compareAndSet(false,true)){
            WhisperFileEngine.cleanupAbandonedAudio(this);
            LocalLlmEngine.cleanupAbandonedInstall(this);
            WhisperLiveEngine.clearStaleFiles(this);
            SessionRecorder.cleanAbandoned(this);
        }
        ml = TranscriptionService.engine(this);
        ml.attach(this,new MlSessionEngine.Events(){
            @Override public void state(String s){jsCallback("nativeMlState",s);}
            @Override public void segment(String s){jsCallback("nativeMlSegment",s);}
            @Override public void segmentDetailed(String s,long startMs,long endMs){segmentWithSpeaker(s,startMs,endMs,"");}
            @Override public void segmentWithSpeaker(String s,long startMs,long endMs,String cluster){
                try {
                    JSONObject v=new JSONObject();
                    v.put("text",s);v.put("startMs",startMs);v.put("endMs",endMs);v.put("cluster",cluster);
                    String jobId = ml.getCurrentJobId();
                    v.put("jobId", jobId);v.put("caseId", ml.getCurrentCaseId());v.put("sessionId", ml.getCurrentSessionId());
                    v.put("id", (jobId != null && !jobId.isEmpty()) ? SeparatedVoiceEvidence.segmentId(jobId,startMs,endMs,cluster) : "");
                    jsCallback("nativeMlSegmentDetailed",v.toString());
                }catch(Exception e){jsCallback("nativeMlState","ERRO METADADOS DO TRECHO");}
            }
            @Override public void partial(String s){jsCallback("nativeMlPartial",s);}
            @Override public void acoustic(String json){jsCallback("nativeMlAcoustic",json);}
        });
        pref = getSharedPreferences("tutor-lock", MODE_PRIVATE);
        WebView.setWebContentsDebuggingEnabled(false);
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(246,248,246));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(false);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setBlockNetworkLoads(true);
        hardenPrivateWebView(web);
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                if(startupFailed||startupReady||!"https://app.local/".equals(url))return;
                view.evaluateJavascript("window.ecoStartupReady === true && typeof window.appUnlock === 'function'",ready->{
                    if(startupFailed||startupReady||isFinishing()||isDestroyed())return;
                    if(!"true".equals(ready)){showStartupFailure();return;}
                    startupReady=true;requestUnlock();
                });
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) { return true; }
            @Override public boolean shouldOverrideUrlLoading(WebView view, android.webkit.WebResourceRequest request) { return true; }
        });
        web.addJavascriptInterface(new Bridge(), "NativeVault");
        web.setVisibility(View.INVISIBLE);
        setContentView(web);
        try (InputStream in = getAssets().open("index.html")) {
            String html = readStartupHtml(in);
            try (InputStream icon = getAssets().open("eco_logo.png")) {
                String iconUri = "data:image/png;base64," + android.util.Base64.encodeToString(readLimited(icon,100000),android.util.Base64.NO_WRAP);
                html = html.replace("{{ECO_APP_ICON}}", iconUri);
            }
            web.loadDataWithBaseURL("https://app.local/", html, "text/html", "UTF-8", null);
        } catch (Exception e) {
            // A failed interface load must not show a PIN dialog over a blank WebView.
            android.util.Log.e("ECOStartup","Falha ao carregar recurso local da interface",e);
            showStartupFailure();
            return;
        }
        main.postDelayed(()->{if(!startupReady&&!startupFailed&&!isFinishing()&&!isDestroyed())showStartupFailure();},30000L);
    }
    private void showStartupFailure(){
        if(startupFailed||isFinishing()||isDestroyed())return;
        startupFailed=true;unlocked=false;
        new AlertDialog.Builder(this).setTitle("Não foi possível abrir o ECO").setMessage("Falha ao iniciar a interface local. Seus registros não foram apagados. Não desinstale nem limpe os dados; instale uma atualização compatível.").setCancelable(false).setPositiveButton("Fechar",(d,w)->finish()).show();
    }
    private static void hardenPrivateWebView(WebView view){
        android.webkit.WebSettings settings=view.getSettings();
        settings.setSaveFormData(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        view.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        if(android.os.Build.VERSION.SDK_INT>=29)view.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
    }
    private void deliverDivaStudyBatch(java.util.ArrayList<String> payload,String token,long epoch,int index){
        if(!privateOperationAuthorized()||accessEpoch!=epoch||web==null){divaStudyBusy.set(false);return;}
        try{
            if(index==payload.size()){
                web.evaluateJavascript("window.nativeDivaStudyBatchFinish("+JSONObject.quote(token)+")",v->{divaStudyBusy.set(false);});
                return;
            }
            String raw=payload.get(index);
            web.evaluateJavascript("window.nativeDivaStudyBatchAppend("+JSONObject.quote(token)+","+JSONObject.quote(raw)+")",v->{
                if("true".equals(v))deliverDivaStudyBatch(payload,token,epoch,index+1);else divaStudyBusy.set(false);
            });
        }catch(Exception ignored){divaStudyBusy.set(false);}
    }
    static final int STARTUP_HTML_MAX_BYTES=4*1024*1024;
    static String readStartupHtml(InputStream in)throws Exception{
        String html=new String(readLimited(in,STARTUP_HTML_MAX_BYTES),StandardCharsets.UTF_8);
        if(!html.contains("window.appUnlock")||!html.contains("{{ECO_APP_ICON}}"))throw new java.io.IOException("Interface local incompleta");
        return html;
    }
    private static byte[] readLimited(InputStream in, int max) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192]; int n;
        while ((n=in.read(chunk)) != -1) {
            if (out.size() + n > max) throw new IllegalArgumentException("Arquivo grande demais");
            out.write(chunk,0,n);
        }
        return out.toByteArray();
    }
    private void showToast(String msg) { main.post(() -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show()); }
    private EditText passwordInput(String hint) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setSingleLine(true); input.setHint(hint);
        int d = (int)(22 * getResources().getDisplayMetrics().density);
        input.setPadding(d, d, d, d);
        return input;
    }
    private boolean checkExistingPin(String pin) throws Exception {
        if(System.currentTimeMillis()<pref.getLong("blocked_until",0))return false;
        if(!pref.contains("pin_hash")||!pin.matches("[0-9]{6,}"))return false;
        boolean ok=SecureStore.equalHash(pref.getString("pin_hash",""),SecureStore.hashPin(pin,pref.getString("pin_salt","")));
        if(ok){pref.edit().putInt("failed",0).putLong("blocked_until",0).apply();return true;}
        int failures=pref.getInt("failed",0)+1;SharedPreferences.Editor editor=pref.edit().putInt("failed",failures);
        if(failures>=5)editor.putLong("blocked_until",System.currentTimeMillis()+60000).putInt("failed",0);
        editor.apply();return false;
    }
    private void reauthenticate(String purpose,Runnable authorized){reauthenticate(purpose,authorized,()->{});}
    private void reauthenticate(String purpose,Runnable authorized,Runnable cancelled){
        if(!unlocked||isFinishing()||isDestroyed()){cancelled.run();return;}
        final long authorizationEpoch=accessEpoch;
        EditText input=passwordInput("PIN do ECO");
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(purpose).setMessage("Confirme o PIN antes de continuar.").setView(input)
            .setPositiveButton("Confirmar",null).setNegativeButton("Cancelar",null).create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{
            try{if(!unlocked||accessEpoch!=authorizationEpoch||!checkExistingPin(input.getText().toString())){input.setError("PIN inválido ou temporariamente bloqueado");return;}
                input.setText("");dialog.dismiss();authorized.run();
            }catch(Exception e){input.setError("Não foi possível autenticar");}
        }));
        dialog.setOnCancelListener(d->cancelled.run());
        dialog.setOnDismissListener(d->cancelled.run());
        dialog.show();
    }
    private boolean strongBiometricsAvailable(){
        if(android.os.Build.VERSION.SDK_INT<30)return false;
        android.hardware.biometrics.BiometricManager manager=getSystemService(android.hardware.biometrics.BiometricManager.class);
        return manager!=null&&manager.canAuthenticate(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG)==android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS;
    }
    private void finishUnlock(AlertDialog dialog){
        unlocked=true;journalWhileLocked=false;showingLock=false;backgroundAt=0;
        web.setVisibility(View.VISIBLE);dialog.dismiss();
        if(!initialUnlockDone){initialUnlockDone=true;web.evaluateJavascript("window.appUnlock && window.appUnlock()",null);}
        else web.evaluateJavascript("window.nativeSemanticUnlocked && window.nativeSemanticUnlocked()",null);
        resumeSelectedModelImport();resumeSelectedBackupImport();
    }
    private void authenticateBiometric(AlertDialog dialog){
        if(!showingLock||!pref.getBoolean("biometric_enabled",false)||!strongBiometricsAvailable())return;
        android.hardware.biometrics.BiometricPrompt prompt=new android.hardware.biometrics.BiometricPrompt.Builder(this)
            .setTitle("Desbloquear ECO").setSubtitle("Biometria forte do aparelho")
            .setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButton("Usar PIN",getMainExecutor(),(d,w)->{}).build();
        prompt.authenticate(new android.os.CancellationSignal(),getMainExecutor(),new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
            @Override public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt.AuthenticationResult result){
                if(showingLock&&!isFinishing()&&!isDestroyed())finishUnlock(dialog);
            }
        });
    }
    private void requestUnlock() {
        if (!startupReady || startupFailed || showingLock || isFinishing()) return;
        stopAutomaticCheckpoint();clearPendingBackup(); showingLock = true; accessEpoch++; journalWhileLocked=initialUnlockDone&&ml!=null&&ml.isTranscribing(); unlocked = false; clearPendingTranscriptExport(); pendingTranscriptToken = null; pendingAttachmentCase=null; pendingAttachmentTitle=null;pendingAttachmentClass=null;if(pendingAttachmentExport!=null)java.util.Arrays.fill(pendingAttachmentExport,(byte)0);pendingAttachmentExport=null; semanticEpoch++; embeddingCache.clear(); releaseWarmSemantic(); web.setVisibility(View.INVISIBLE);
        boolean needsCreate = !pref.contains("pin_hash");
        EditText input = passwordInput(needsCreate ? "Crie um PIN com 6 ou mais dígitos" : "Digite seu PIN");
        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle(needsCreate ? "Proteger o ECO" : "Desbloquear ECO")
            .setMessage(needsCreate ? "Os registros serão criptografados neste aparelho. Guarde seu PIN e faça cópias protegidas." : "Insira o PIN local para abrir os dados clínicos.")
            .setView(input).setCancelable(false)
            .setPositiveButton(needsCreate ? "Criar PIN" : "Desbloquear", null)
            .setNegativeButton("Fechar", (d,w) -> finish())
            .setNeutralButton(!needsCreate&&pref.getBoolean("biometric_enabled",false)&&strongBiometricsAvailable()?"Biometria":"",(d,w)->{}).create();
        dialog.setOnShowListener(d -> {
            android.widget.Button bio=dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
            if(bio!=null){if(!needsCreate&&pref.getBoolean("biometric_enabled",false)&&strongBiometricsAvailable())bio.setOnClickListener(v->authenticateBiometric(dialog));else bio.setVisibility(View.GONE);}
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String pin = input.getText().toString();
            try {
                if (!pin.matches("[0-9]{6,}")) { input.setError("Use pelo menos 6 dígitos"); return; }
                if (System.currentTimeMillis() < pref.getLong("blocked_until", 0)) {
                    showToast("Muitas tentativas. Aguarde 60 segundos."); return;
                }
                if (needsCreate) {
                    String salt = SecureStore.newSalt();
                    pref.edit().putString("pin_salt", salt).putString("pin_hash", SecureStore.hashPin(pin,salt)).apply();
                } else {
                    String expected = pref.getString("pin_hash", "");
                    String actual = SecureStore.hashPin(pin, pref.getString("pin_salt", ""));
                    if (!SecureStore.equalHash(expected, actual)) {
                        int failures = pref.getInt("failed", 0) + 1;
                        SharedPreferences.Editor editor = pref.edit().putInt("failed", failures);
                        if (failures >= 5) editor.putLong("blocked_until", System.currentTimeMillis()+60000).putInt("failed",0);
                        editor.apply(); showToast("PIN incorreto"); return;
                    }
                }
                pref.edit().putInt("failed",0).putLong("blocked_until",0).apply();
                finishUnlock(dialog);
            } catch (Exception e) { showToast("Falha ao verificar PIN"); }
        });});
        dialog.show();
    }
    // Rotation must NOT destroy the WebView, recorder, or transcription worker.
    // The manifest opts into these configuration changes; onCreate is not called
    // and the existing unlocked session remains in memory.
    @Override public void onBackPressed(){
        // System back is internal navigation; never finish the Activity or discard a job.
        if(!unlocked||web==null)return;
        web.evaluateJavascript("window.ecoAndroidBack && window.ecoAndroidBack()",null);
    }
    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if(web!=null)web.requestLayout();
    }

    private void stopAutomaticCheckpoint(){if(automaticCheckpointCancel!=null)automaticCheckpointCancel.set(true);}
    private void maybeAutomaticCheckpoint(){
        if(!unlocked||archiveBusy.get()||semanticBusy.get()||ml==null||ml.isRecording()||ml.isTranscribing()||ml.isPaused()||ml.hasPendingAudio()||!store.fullCheckpointDue())return;
        if(!automaticCheckpointRunning.compareAndSet(false,true))return;
        final java.util.concurrent.atomic.AtomicBoolean cancel=new java.util.concurrent.atomic.AtomicBoolean(false);automaticCheckpointCancel=cancel;
        new Thread(()->{
            try{store.fullCheckpoint(false,()->unlocked&&!foreground&&!cancel.get());}
            catch(Exception ignored){/* AtomicFile retains the previous completed snapshot; retry on next pause. */}
            finally{automaticCheckpointCancel=null;automaticCheckpointRunning.set(false);}
        },"eco-auto-checkpoint").start();
    }
    @Override protected void onPause() {
        // A system file picker, permissions dialog or app switch invokes onPause.
        // Do not cancel a Whisper decoder or release a microphone from the UI thread.
        if(ml!=null)ml.onHostPause();
        backgroundAt = System.currentTimeMillis();foreground=false;
        if(pendingPassword==null&&pendingExport==null&&pendingTranscriptExport==null&&!transcriptExportAuthPending&&!modelPickerPending&&pendingModelUri==null&&!backupPickerPending&&pendingBackupUri==null)maybeAutomaticCheckpoint();
        super.onPause();
    }
    @Override protected void onResume() {
        super.onResume();foreground=true;stopAutomaticCheckpoint();
        if (unlocked && backgroundAt > 0 && System.currentTimeMillis()-backgroundAt > 120000) requestUnlock();
        else {backgroundAt=0;resumeSelectedModelImport();resumeSelectedBackupImport();}
    }
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_MODERATE) {
            embeddingCache.clear();
            releaseWarmSemantic();
            TagarelaEngine.Companion.releaseCached();
        }
    }
    @Override protected void onDestroy() { backupPickerPending=false;pendingBackupUri=null;modelPickerPending=false;pendingModelUri=null;stopAutomaticCheckpoint();accessEpoch++;semanticEpoch++; embeddingCache.clear(); releaseWarmSemantic(); semanticWorker.shutdown(); clearPendingBackup(); clearPendingTranscriptExport(); if(ml!=null)TranscriptionService.detach(this); if (web != null) web.destroy(); super.onDestroy(); }
    private void jsCallback(String fn, String arg) {
        main.post(() -> { if (!isFinishing() && !isDestroyed() && web != null) web.evaluateJavascript("window."+fn+"("+JSONObject.quote(arg)+")",null); });
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code==608){AgendaReminderReceiver.refresh(this);jsCallback("nativeAgendaReminderChanged","");return;}
        if(code==MIC_PERMISSION){
            if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED&&unlocked&&!semanticBusy.get()){embeddingCache.clear();releaseWarmSemantic();ml.start(selectedMicEngine);}
            else jsCallback("nativeMlState","MICROFONE NEGADO");
        }
    }
    private void beginCapture(){
        if(!unlocked)return;
        if(semanticBusy.get()){jsCallback("nativeMlState","ERRO: análise semântica em andamento");return;}
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC_PERMISSION);
            return;
        }
        embeddingCache.clear();releaseWarmSemantic();ml.start(selectedMicEngine);
    }
    private static final int OPTIONAL_ASR_CODE=28491;
    private boolean optionalAsrPickerPending=false;
    private void chooseAudioFile(){
        if(!unlocked){jsCallback("nativeMlState","ERRO ARQUIVO: app bloqueado");return;}
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{
                "audio/mpeg","audio/mp3","audio/wav","audio/x-wav",
                "audio/mp4","audio/x-m4a","audio/flac","audio/x-flac","audio/ogg","audio/aac"
        });
        try{startActivityForResult(intent,AUDIO_FILE_CODE);}
        catch(Exception e){jsCallback("nativeMlState","ERRO ARQUIVO: seletor indisponível");}
    }
    private void openAudioSaf(Uri uri){
        if(!unlocked){jsCallback("nativeMlState","ERRO ARQUIVO: app bloqueado");return;}
        if(semanticBusy.get()){jsCallback("nativeMlState","ERRO: análise semântica em andamento");return;}
        try(Cursor cur=getContentResolver().query(uri,new String[]{OpenableColumns.SIZE},null,null,null)){
            if(cur!=null && cur.moveToFirst()){
                int col=cur.getColumnIndex(OpenableColumns.SIZE);
                if(col>=0&&!cur.isNull(col)&&cur.getLong(col)>AudioFileTranscriber.MAX_FILE_BYTES){
                    jsCallback("nativeMlState","ERRO ARQUIVO: tamanho acima de 650 MB");
                    return;
                }
            }
        }catch(Exception ignored){ /* Some providers do not expose length; decoder enforces duration. */ }
        embeddingCache.clear();releaseWarmSemantic();ml.importFile(uri,selectedAsrModel);
    }
    private final class Bridge {
        @JavascriptInterface public boolean privateLibraryInstalled(){return unlocked&&EcoPrivateLibrary.installed(getApplicationContext());}
        @JavascriptInterface public boolean privateLibraryVerifyCitation(String ref,String title,String author,String quote){
            if(!unlocked)return false;
            final long epoch=accessEpoch;
            try{return EcoPrivateLibrary.verify(getApplicationContext(),ref,title,author,quote)&&unlocked&&epoch==accessEpoch;}
            catch(Exception e){return false;}
        }
        @JavascriptInterface public String privateLibrarySearch(String query){return privateLibrarySearchForAuthor(query,"");}
        @JavascriptInterface public String privateLibrarySearchForAuthor(String query,String author){
            if(!unlocked)return "{\"error\":\"ECO bloqueado\"}";
            final long epoch=accessEpoch;
            try{
                JSONArray hits=EcoPrivateLibrary.search(getApplicationContext(),query,author);
                if(!unlocked||accessEpoch!=epoch)return "{\"error\":\"ECO bloqueado\"}";
                return new JSONObject().put("rows",hits).toString();
            }catch(Exception e){return "{\"error\":\"Pesquisa bibliográfica indisponível\"}";}
        }
        @JavascriptInterface public void importDivaStudy(){
            if(!unlocked)return;
            main.post(()->reauthenticate("Importar cartões educacionais do Divã",()->{
                if(!privateOperationAuthorized()||divaStudyPickerPending||divaStudyBusy.get()||archiveBusy.get()||semanticBusy.get()||ml.isRecording()||ml.isTranscribing()||ml.isPaused()||ml.hasPendingAudio()){
                    showToast("Finalize o processamento atual.");return;
                }
                Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
                try{divaStudyPickerPending=true;startActivityForResult(picker,DIVA_STUDY_CODE);}
                catch(Exception e){divaStudyPickerPending=false;showToast("Seletor indisponível.");}
            }));
        }
        @JavascriptInterface public void importPrivateLibrary(){
            if(!unlocked)return;
            main.post(()->reauthenticate("Importar biblioteca privada",()->{
                if(!unlocked||privateLibraryBusy.get()||semanticBusy.get()||archiveBusy.get()||ml.isRecording()||ml.isTranscribing()){showToast("Finalize o processamento atual.");return;}
                Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                try{privateLibraryPickerPending=true;startActivityForResult(picker,PRIVATE_LIBRARY_CODE);}catch(Exception e){privateLibraryPickerPending=false;showToast("Seletor indisponível.");}
            }));
        }
        @JavascriptInterface public void setDiarization(boolean enabled){if(unlocked)ml.setDiarization(enabled);}
        @JavascriptInterface public void clearSemanticCache(){embeddingCache.clear();}
        @JavascriptInterface public String cancelSemantic(String id){
            if(id!=null&&id.equals(semanticJobId)){semanticEpoch++;embeddingCache.clear();return "OK";}
            return "INATIVO";
        }
        @JavascriptInterface public void installAdvancedLlm(){selectLlm(0);}
        @JavascriptInterface public void installExperimentalLlm(){selectLlm(1);}
        @JavascriptInterface public void installQwen3Llm(){if(EcoExperimentalCascade.qwen3Runtime(getApplicationContext()))selectLlm(2);}
        private void selectLlm(int kind){
            main.post(()->reauthenticate("Importar modelo de IA offline",()->{
                if(!unlocked||archiveBusy.get()||semanticBusy.get()||ml.isRecording()||ml.isTranscribing()||ml.isPaused()||ml.hasPendingAudio()){showToast("Finalize o processamento atual.");return;}
                Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                try{if(modelPickerPending||pendingModelUri!=null)return;pendingModelKind=kind;modelPickerPending=true;startActivityForResult(picker,ADVANCED_LLM_CODE);}catch(Exception e){modelPickerPending=false;showToast("Seletor indisponível.");}
            }));
        }
        @JavascriptInterface public String analyzeSemantic(String json){
            if(!unlocked)return "ECO bloqueado";
            if(ml.isRecording()||ml.isTranscribing())return "Motor de áudio ocupado";
            if(json==null||json.length()>500000)return "Solicitação acima do limite";
            final JSONObject req;
            try{req=new JSONObject(json);}catch(Exception e){return "Solicitação inválida";}
            final String id=req.optString("id");
            if(id.isEmpty())return "Identificador inválido";
            if(!semanticBusy.compareAndSet(false,true))return "Motor ocupado; aguarde o encerramento da execução anterior.";
            semanticJobId=id;
            final long epoch=semanticEpoch;
            try{semanticWorker.execute(()->{
                JSONObject result=new JSONObject();
                java.util.function.BooleanSupplier active=()->unlocked&&semanticEpoch==epoch&&!Thread.currentThread().isInterrupted();
                final long started=android.os.SystemClock.elapsedRealtime();
                final long[] last={0};
                NeuralSemanticEngine.Progress progress=(done,total,stage)->{
                    if(!active.getAsBoolean())return;
                    long now=android.os.SystemClock.elapsedRealtime();
                    if(done>0&&done<total&&now-last[0]<500)return;
                    last[0]=now;
                    try{
                        String data=new JSONObject().put("id",id).put("done",done).put("total",total).put("stage",stage).put("elapsedMs",now-started).toString();
                        main.post(()->{if(unlocked&&semanticEpoch==epoch&&!isDestroyed()&&!isFinishing())web.evaluateJavascript("window.nativeSemanticProgress("+JSONObject.quote(data)+")",null);});
                    }catch(Exception ignored){}
                };
                try{
                    TagarelaEngine.Companion.releaseCached();
                    String mode=req.optString("mode");
                    if("generate".equals(mode)||"cascadeTrial".equals(mode)||"qwen3Trial".equals(mode)||"perspectiveHybrid".equals(mode)||"rerank".equals(mode)||"nli".equals(mode)){closeWarmSemantic();System.gc();}
                    if("qwen3Trial".equals(mode)){
                        progress.report(0,1,"Teste fictício Qwen3 offline");
                        result=EcoExperimentalCascade.qwen3Trial(getApplicationContext(),req,active);
                    }else if("perspectiveHybrid".equals(mode)){
                        progress.report(0,1,"Minuta experimental local; revisão obrigatória");
                        result=EcoExperimentalCascade.sessionDraft(getApplicationContext(),req,active);
                    }else if("cascadeTrial".equals(mode)){
                        progress.report(0,1,"Experimento local com caso fictício");
                        result=EcoExperimentalCascade.trial(getApplicationContext(),req,active);
                    }else if("generate".equals(mode)){
                        result=LocalLlmEngine.analyze(getApplicationContext(),req,active,progress);
                    }else if("rerank".equals(req.optString("mode"))){
                        int count=req.getJSONArray("rows").length();
                        progress.report(0,count,"Carregando reranker mMARCO");
                        try(RerankEngine engine=new RerankEngine(getApplicationContext(),active)){result=engine.analyze(req,active,progress);}
                    }else if("nli".equals(req.optString("mode"))){
                        int count=req.getJSONArray("pairs").length();
                        if(count<1||count>12)throw new java.io.IOException("Limite NLI");
                        progress.report(0,count,"Carregando BERTimbau NLI");
                        try(NliEngine engine=new NliEngine(getApplicationContext(),active)){result=engine.analyze(req,active,progress);}
                    }else{
                        int count=req.getJSONArray("rows").length();
                        progress.report(0,count,"Carregando modelo ONNX");
                        if(!active.getAsBoolean())throw new java.util.concurrent.CancellationException();
                        if(warmSemanticEngine==null)warmSemanticEngine=new NeuralSemanticEngine(getApplicationContext());
                        warmSemanticEngine.setCache(embeddingCache,embeddingCache.open(req.optString("cacheScope",""),NeuralSemanticEngine.MODEL));
                        if(!active.getAsBoolean())throw new java.util.concurrent.CancellationException();
                        result=warmSemanticEngine.analyze(req,active,progress);
                        warmSemanticLastUsed=android.os.SystemClock.elapsedRealtime();scheduleWarmRelease();
                    }
                }catch(Throwable e){
                    closeWarmSemantic();
                    // Only a safe category, never patient text or a stack trace in JS/logs.
                    String detail=e instanceof java.util.concurrent.CancellationException?"Análise cancelada":e instanceof OutOfMemoryError?"Memória insuficiente":e instanceof LinkageError?"Runtime neural incompatível":e instanceof ai.onnxruntime.OrtException?"Falha de inferência ONNX":e instanceof java.io.IOException?"Falha de leitura ou entrada do modelo":"Falha interna do motor";
                    try{result=new JSONObject().put("error",detail+"; nenhuma inferência simulada.");}catch(Exception ignored){}
                }finally{semanticJobId="";semanticBusy.set(false);}
                try{result.put("id",id);}catch(Exception ignored){}
                final String response=result.toString();
                main.post(()->{if(unlocked&&semanticEpoch==epoch&&!isDestroyed()&&!isFinishing())web.evaluateJavascript("window.nativeSemanticResult("+JSONObject.quote(response)+")",null);});
            });}catch(java.util.concurrent.RejectedExecutionException e){semanticJobId="";semanticBusy.set(false);return "Motor encerrado";}
            return "OK";
        }

        @JavascriptInterface public String listAttachments(String caseId){
            if(!unlocked)return "{\"__loadError\":\"Bloqueado\"}";
            try{return store.listAttachments(caseId).toString();}catch(Exception e){return "{\"__loadError\":\"Anexos indisponíveis\"}";}
        }
        @JavascriptInterface public void selectAttachment(String caseId,String title,String classification,boolean authorized){
            if(!unlocked||!authorized||caseId==null||caseId.isEmpty()||title==null||title.trim().isEmpty()||title.length()>200||classification==null||classification.length()>100)return;
            main.post(()->{
                if(!unlocked||pendingAttachmentCase!=null)return;
                pendingAttachmentCase=caseId;pendingAttachmentTitle=title;pendingAttachmentClass=classification;
                try{
                    Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                    intent.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/pdf","image/png","image/jpeg"});
                    startActivityForResult(intent,ATTACHMENT_IMPORT_CODE);
                }catch(RuntimeException e){pendingAttachmentCase=null;pendingAttachmentTitle=null;pendingAttachmentClass=null;showToast("Seletor indisponível");}
            });
        }
        @JavascriptInterface public String previewAttachmentImage(String caseId,String id){
            if(!unlocked)return "";
            try{
                JSONObject meta=store.attachmentMeta(caseId,id);String mime=meta.getString("mime");
                if(!"image/png".equals(mime)&&!"image/jpeg".equals(mime))return "";
                byte[] data=store.attachmentBytes(caseId,id);
                try{return "data:"+mime+";base64,"+android.util.Base64.encodeToString(data,android.util.Base64.NO_WRAP);}finally{java.util.Arrays.fill(data,(byte)0);}
            }catch(Exception e){return "";}
        }
        @JavascriptInterface public void exportAttachment(String caseId,String id){
            if(!unlocked)return;
            main.post(()->reauthenticate("Exportar anexo em arquivo não cifrado",()->{
                try{
                    if(pendingAttachmentExport!=null)return;
                    JSONObject meta=store.attachmentMeta(caseId,id);pendingAttachmentExport=store.attachmentBytes(caseId,id);
                    String mime=meta.getString("mime"),ext="application/pdf".equals(mime)?".pdf":"image/png".equals(mime)?".png":".jpg";
                    Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime);
                    intent.putExtra(Intent.EXTRA_TITLE,"eco-anexo"+ext);
                    startActivityForResult(intent,ATTACHMENT_EXPORT_CODE);
                }catch(Exception e){if(pendingAttachmentExport!=null)java.util.Arrays.fill(pendingAttachmentExport,(byte)0);pendingAttachmentExport=null;showToast("Anexo não exportado");}
            }));
        }
        @JavascriptInterface public void exportTranscriptTxt(String text,String mode,String date){
            if(!unlocked||text==null||text.length()>1_000_000||text.trim().isEmpty()||text.indexOf(0)>=0)return;
            if(!"manual".equals(mode)&&!"original".equals(mode)&&!"revisada".equals(mode)&&!"falantes".equals(mode))return;
            final String suffix=date!=null&&date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")?"-"+date:"";
            final long epoch=accessEpoch;
            main.post(()->{
                if(!privateOperationAuthorized()||epoch!=accessEpoch||pendingTranscriptExport!=null||transcriptExportAuthPending)return;
                transcriptExportAuthPending=true;
                reauthenticate("Exportar transcrição TXT não cifrada",()->{
                    transcriptExportAuthPending=false;
                    if(!privateOperationAuthorized()||epoch!=accessEpoch||pendingTranscriptExport!=null)return;
                    try{
                        pendingTranscriptExport=text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain");
                        intent.putExtra(Intent.EXTRA_TITLE,"eco-transcricao-"+mode+suffix+".txt");
                        startActivityForResult(intent,TRANSCRIPT_EXPORT_CODE);
                    }catch(Exception e){clearPendingTranscriptExport();showToast("Não foi possível abrir o destino TXT.");}
                },()->transcriptExportAuthPending=false);
            });
        }
        @JavascriptInterface public void selectTranscriptFile(String token) {
            if(!unlocked || token == null || token.isEmpty() || token.length() > 200) return;
            main.post(() -> {
                if(!unlocked || pendingTranscriptToken != null) return;
                pendingTranscriptToken = token;
                try {
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("text/plain");
                    startActivityForResult(intent, TRANSCRIPT_FILE_CODE);
                } catch(RuntimeException e) { pendingTranscriptToken = null; showToast("Não foi possível abrir o seletor de texto."); }
            });
        }
        @JavascriptInterface public void importOptionalAsr(){
            if(!unlocked)return;
            main.post(()->reauthenticate("Instalar motor de transcrição offline",()->{
                if(!privateOperationAuthorized()||optionalAsrPickerPending||privateLibraryBusy.get()||archiveBusy.get()||semanticBusy.get()||ml.isRecording()||ml.isTranscribing()||ml.hasPendingAudio()){showToast("Finalize a operação atual.");return;}
                try{optionalAsrPickerPending=true;startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),OPTIONAL_ASR_CODE);}
                catch(Exception e){optionalAsrPickerPending=false;showToast("Seletor indisponível.");}
            }));
        }
        @JavascriptInterface public void selectAudioFileWithModel(boolean confirmed,String model){
            if(!unlocked||!confirmed){jsCallback("nativeMlState","AUTORIZAÇÃO NÃO CONFIRMADA");return;}
            main.post(()->{
                String chosen=MlSessionEngine.normalizeAsr(model);
                if(chosen==null||(EcoOptionalAsr.known(chosen)&&!EcoOptionalAsr.available(getApplicationContext(),chosen))){jsCallback("nativeMlState","ERRO: motor ASR indisponível; instale o pacote em Configurações");return;}
                selectedAsrModel=chosen;
                chooseAudioFile();
            });
        }
        @JavascriptInterface public void selectAudioFile(boolean confirmed){
            if(!unlocked||!confirmed){jsCallback("nativeMlState","AUTORIZAÇÃO NÃO CONFIRMADA");return;}
            main.post(()->chooseAudioFile());
        }
        @JavascriptInterface public void startMlCaptureWithEngine(boolean confirmed,String engine){
            if(!unlocked||!confirmed){jsCallback("nativeMlState","AUTORIZAÇÃO NÃO CONFIRMADA");return;}
            main.post(()->{
                String chosen=MlSessionEngine.normalizeAsr(engine);
                if(chosen==null||(EcoOptionalAsr.known(chosen)&&!EcoOptionalAsr.available(getApplicationContext(),chosen))){jsCallback("nativeMlState","ERRO: motor ASR indisponível; instale o pacote em Configurações");return;}
                selectedMicEngine=chosen;
                beginCapture();
            });
        }
        @JavascriptInterface public void startMlCapture(boolean confirmed){
            if(!unlocked||!confirmed){jsCallback("nativeMlState","AUTORIZAÇÃO NÃO CONFIRMADA");return;}
            main.post(()->beginCapture());
        }
        @JavascriptInterface public void stopMlCapture(){if(unlocked)main.post(()->{if(unlocked)ml.stop();});}
        @JavascriptInterface public void pauseMlTranscription(){if(unlocked)main.post(()->{if(unlocked)ml.pauseTranscription();});}
        @JavascriptInterface public void resumeMlTranscription(){if(unlocked)main.post(()->{if(unlocked)ml.resumeTranscription();});}
        @JavascriptInterface public void discardMlAudio(){if(unlocked)main.post(()->{if(unlocked)ml.discardRemainingAudio();});}

        private String activeJobCaseId = "";

        @JavascriptInterface public boolean setJobContext(String jobId, String caseId, String sessionId) {
            if (!unlocked) {
                jsCallback("nativeMlState", "ERRO: aplicativo bloqueado");
                return false;
            }
            if (jobId == null || jobId.trim().isEmpty() || caseId == null || caseId.trim().isEmpty() || sessionId == null || sessionId.trim().isEmpty()) {
                jsCallback("nativeMlState", "ERRO: parâmetros de contexto incompletos");
                return false;
            }
            if (ml.isTranscribing() || ml.isRecording() || ml.isPaused() || ml.hasPendingAudio()) {
                jsCallback("nativeMlState", "ERRO: operação de áudio ativa ou pausada (gravação/transcrição) com outro contexto");
                return false;
            }
            try {
                for(JSONObject queued:store.getDbHelper().listRecoverableJobs()){
                    if(caseId.equals(queued.optString("case_id"))&&sessionId.equals(queued.optString("session_id"))){
                        jsCallback("nativeMlState","ERRO · EXISTE ÁUDIO PENDENTE PARA ESTA SESSÃO; RETOME A FILA");
                        return false;
                    }
                }
                store.getDbHelper().createJob(jobId, caseId, sessionId, "", null);
                activeJobCaseId = caseId;
                ml.setJobContext(jobId, caseId, sessionId);
                return true;
            } catch (Exception e) {
                Log.e("MainActivity", "Erro ao inicializar contexto do job: " + e.getMessage(), e);
                jsCallback("nativeMlState", "ERRO CONTEXTO: " + e.getMessage());
                return false;
            }
        }

        @Deprecated
        @JavascriptInterface public boolean setJobContext(String jobId, String caseId) {
            Log.w("MainActivity", "setJobContext chamado sem sessionId obrigatório");
            return false;
        }

        @JavascriptInterface public boolean acknowledgePersistence(String jobId) {
            if (!unlocked) return false;
            if (jobId == null || jobId.trim().isEmpty()) return false;
            return ml.acknowledgePersistence(jobId);
        }

        @JavascriptInterface public boolean confirmSpeaker(String segmentId, String caseId, String sessionId, String newSpeaker) {
            if (!unlocked) return false;
            return store.getDbHelper().confirmSpeaker(segmentId, caseId, sessionId, newSpeaker);
        }

        @JavascriptInterface public boolean confirmSpeaker(String segmentId, String newSpeaker) {
            if (!unlocked) return false;
            return false; // require patient and session scope
        }

        @JavascriptInterface public String getEngineInfo() {
            try {
                JSONObject info = new JSONObject();
                android.content.pm.PackageInfo installed=getPackageManager().getPackageInfo(getPackageName(),0);
                info.put("versionName",installed.versionName);
                info.put("versionCode",installed.getLongVersionCode());
                info.put("packageName",getPackageName());
                info.put("manufacturer",android.os.Build.MANUFACTURER);
                info.put("deviceModel",android.os.Build.MODEL);
                android.content.res.Configuration config=getResources().getConfiguration();
                info.put("tablet",config.smallestScreenWidthDp>=600);
                info.put("smallestWidthDp",config.smallestScreenWidthDp);
                android.app.ActivityManager memory=(android.app.ActivityManager)getSystemService(Context.ACTIVITY_SERVICE);
                if(memory!=null){
                    android.app.ActivityManager.MemoryInfo m=new android.app.ActivityManager.MemoryInfo();
                    memory.getMemoryInfo(m);
                    info.put("totalRamMiB",m.totalMem/(1024L*1024L));
                    info.put("availableRamMiB",m.availMem/(1024L*1024L));
                    info.put("lowMemory",m.lowMemory);
                }
                info.put("abi", "arm64-v8a");
                info.put("debuggable",(getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0);
                try{
                    android.content.pm.PackageInfo pkg=getPackageManager().getPackageInfo(getPackageName(),android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
                    android.content.pm.Signature[] signers=pkg.signingInfo.getApkContentsSigners();
                    if(signers.length==1){
                        byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray());
                        StringBuilder hex=new StringBuilder();for(byte v:digest)hex.append(String.format(java.util.Locale.ROOT,"%02x",v&255));info.put("signerSha256",hex.toString());
                    }
                }catch(Exception ignored){info.put("signerSha256","");}
                info.put("micEngine", selectedMicEngine);
                info.put("tagarelaAvailable", true);
                info.put("parakeetAvailable",EcoOptionalAsr.available(getApplicationContext(),"parakeet"));
                info.put("nemotronAvailable",EcoOptionalAsr.available(getApplicationContext(),"nemotron"));
                info.put("nemotronPtbrAvailable",EcoOptionalAsr.available(getApplicationContext(),"nemotron-ptbr"));
                info.put("turboAvailable",EcoOptionalAsr.available(getApplicationContext(),"turbo"));
                info.put("whisperAvailable", true);
                info.put("voskAvailable", true);
                info.put("overlapAvailable",NeuralOverlapEngine.available(getApplicationContext()));
                info.put("overlapModel",NeuralOverlapEngine.MODEL);
                info.put("overlapExperimental",true);
                info.put("semanticModel", "DistilUSE-multilingual-cased-v2-U8U8");
                info.put("semanticAvailable", true);
                info.put("nliAvailable", NliEngine.available(getApplicationContext()));
                info.put("nliModel", NliEngine.MODEL);
                info.put("nliExperimental", true);
                info.put("rerankerAvailable", RerankEngine.available(getApplicationContext()));
                info.put("rerankerModel", RerankEngine.MODEL);
                info.put("llmAvailable", LocalLlmEngine.available(getApplicationContext()));
                info.put("llmAdvancedAvailable",LocalLlmEngine.advancedAvailable(getApplicationContext()));
                info.put("llmPerspectiveReleaseEnabled",LocalLlmEngine.PERSPECTIVE_RELEASE_ENABLED);
                info.put("llmCascadeTrialAvailable",EcoExperimentalCascade.largeAvailable(getApplicationContext())&&LocalLlmEngine.advancedAvailable(getApplicationContext()));
                info.put("llmLargeAvailable",EcoExperimentalCascade.largeAvailable(getApplicationContext()));
                info.put("llmHybridDraftAvailable",EcoExperimentalCascade.sessionDraftAvailable(getApplicationContext()));
                info.put("llmQwen3Runtime",EcoExperimentalCascade.qwen3Runtime(getApplicationContext()));
                info.put("llmQwen3Available",EcoExperimentalCascade.qwen3Available(getApplicationContext()));
                info.put("llmModel", LocalLlmEngine.advancedAvailable(getApplicationContext())?LocalLlmEngine.ADVANCED_MODEL:LocalLlmEngine.MODEL);
                info.put("databaseType", "SQLite-Transactional-AES-GCM-v5");
                return info.toString();
            } catch (Exception e) {
                return "{}";
            }
        }

        @JavascriptInterface public String activeAudioJob(){
            if(!unlocked||ml==null)return "{}";
            String snapshot=ml.activeSnapshot();
            try{JSONObject data=new JSONObject(snapshot);if(data.has("jobId"))activeJobCaseId=data.getString("caseId");}catch(Exception ignored){}
            return snapshot;
        }

        @JavascriptInterface public String listRecoverableJobs() {
            if (!unlocked) return "[]";
            try {
                java.util.List<JSONObject> jobs = store.getDbHelper().listRecoverableJobs();
                JSONArray arr = new JSONArray();
                for (JSONObject j : jobs) { j.remove("audio_path"); arr.put(j); }
                return arr.toString();
            } catch (Exception e) {
                return "{\"__loadError\":\"Falha ao consultar gravações pendentes\"}";
            }
        }

        @JavascriptInterface public boolean parkPausedJob(){
            if(!unlocked||ml==null)return false;
            if(!ml.parkPausedJob())return false;
            activeJobCaseId="";
            return true;
        }

        @JavascriptInterface public boolean resumeJob(String jobId) {
            if (!unlocked || ml == null || semanticBusy.get()) return false;
            if (ml.isRecording() || ml.isTranscribing() || ml.isPaused()) return false;
            JSONObject job = store.getDbHelper().getJob(jobId);
            if (job == null) return false;
            activeJobCaseId = job.optString("case_id");
            return ml.resumeJob(jobId);
        }

        @JavascriptInterface public String savePrivateDiary(String caseId, String json) {
            if (!unlocked) return "Bloqueado";
            try { store.savePrivateDiary(caseId, json); return "OK"; }
            catch (Exception e) { android.util.Log.w("ECO", "Falha ao persistir cofre local"); return "Falha ao persistir diário privado"; }
        }

        @JavascriptInterface public String loadPrivateDiary(String caseId) {
            if (!unlocked) return "[]";
            try { return store.readPrivateDiary(caseId); }
            catch (Exception e) { return "{\"__loadError\":\"Falha ao ler diário privado\"}"; }
        }

        @JavascriptInterface public String saveCaseDraft(String caseId, String json) {
            if (!unlocked) return "Bloqueado";
            try { store.saveCaseDraft(caseId, json); return "OK"; }
            catch (Exception e) { return "ERRO: " + e.getMessage(); }
        }

        @JavascriptInterface public String loadCaseDraft(String caseId) {
            if (!unlocked) return "{\"__loadError\":\"Bloqueado\"}";
            try { return store.readCaseDraft(caseId); }
            catch (Exception e) { return "{\"__loadError\":\"Falha ao ler rascunho.\"}"; }
        }

        @JavascriptInterface public String agendaReminderStatus(){
            if(!unlocked)return "locked";
            return !AgendaReminderReceiver.enabled(MainActivity.this)?"off":AgendaReminderReceiver.permitted(MainActivity.this)?"on":"permission";
        }
        @JavascriptInterface public void setAgendaReminders(boolean enabled){
            if(!unlocked)return;
            main.post(()->{if(!unlocked)return;AgendaReminderReceiver.setEnabled(MainActivity.this,enabled);
                if(enabled&&android.os.Build.VERSION.SDK_INT>=33&&!AgendaReminderReceiver.permitted(MainActivity.this))requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},608);
                jsCallback("nativeAgendaReminderChanged","");});
        }
        @JavascriptInterface public String loadState() {
            if (!unlocked) return "{\"__loadError\":\"Bloqueado\"}";
            try { largeVaultMode=store.vaultReadBudget().getBoolean("large"); if(largeVaultMode)return new JSONObject().put("__loadError","Volume elevado: consulta paginada e edição de textos revisados disponíveis abaixo.").put("largeVault",true).toString(); return store.read(); }
            catch (Exception e) { return "{\"__loadError\":\"Falha ao abrir dados criptografados. Não sobrescreva o arquivo.\"}"; }
        }
        @JavascriptInterface public String saveState(String json) {
            if (!unlocked||archiveBusy.get()||largeVaultMode) return "Cofre bloqueado, backup em andamento ou modo paginado";
            try { store.save(json); AgendaReminderReceiver.refresh(MainActivity.this); return "OK"; }
            catch (Exception e) { return "ERRO: " + e.getMessage(); }
        }
        @JavascriptInterface public String browseVault(String kind,String caseId,String sessionId,String cursor,String field,int offset){
            if(!unlocked||archiveBusy.get())return "{\"__loadError\":\"Cofre indisponível\"}";
            try{
                switch(kind){
                    case "cases":return store.casePage(cursor).toString();
                    case "sessions":return store.sessionPage(caseId,cursor).toString();
                    case "text":return store.sessionTextPage(caseId,sessionId,field,offset).toString();
                    case "segments":return store.segmentPage(caseId,sessionId,cursor).toString();
                    case "module":return store.caseModulePage(caseId,field,offset).toString();
                    case "appointments":return store.appointmentPage(caseId,cursor).toString();
                    case "segmentText":return store.segmentTextPage(caseId,sessionId,field,offset).toString();
                    default:throw new IllegalArgumentException("Consulta inválida");
                }
            }catch(Exception e){return "{\"__loadError\":\"Consulta indisponível ou registro inválido\"}";}
        }
        @JavascriptInterface public String editVaultPage(String caseId,String sessionId,String field,int start,int end,String revision,String replacement){
            if(!unlocked||archiveBusy.get()||automaticCheckpointRunning.get()||semanticBusy.get()||ml.isRecording()||ml.isTranscribing()||ml.isPaused()||ml.hasPendingAudio())
                return "{\"__loadError\":\"Cofre ocupado\"}";
            try{
                // Normal workspace keeps a global snapshot; do not let a parallel
                // editor make it stale. Scoped writes are restricted to large mode.
                if(!largeVaultMode||!store.vaultReadBudget().getBoolean("large"))throw new SecurityException("Use a edição normal do prontuário");
                if(sessionId.isEmpty())return store.editCaseModulePage(caseId,field,start,end,revision,replacement).toString();
                return store.editSessionTextPage(caseId,sessionId,field,start,end,revision,replacement).toString();
            }catch(Exception e){return "{\"__loadError\":\"Edição recusada; recarregue a página ou confira o atendimento pendente\"}";}
        }
        @JavascriptInterface public String fullRecoveryCheckpoints(){
            if(!unlocked)return "[]";
            try{return store.fullCheckpointList().toString();}catch(Exception e){return "[]";}
        }
        @JavascriptInterface public void createFullCheckpoint(){
            main.post(()->{
                if(!unlocked||archiveBusy.get()||semanticBusy.get()||ml.isRecording()||ml.isTranscribing()||ml.isPaused()||ml.hasPendingAudio()){showToast("Finalize o processamento antes do checkpoint.");return;}
                reauthenticate("Criar checkpoint integral local",()->{
                    if(!unlocked||!archiveBusy.compareAndSet(false,true))return;
                    final java.util.concurrent.atomic.AtomicBoolean cancelled=new java.util.concurrent.atomic.AtomicBoolean(false);
                    archiveCancel=cancelled;
                    final AlertDialog progress=new AlertDialog.Builder(MainActivity.this).setTitle("Checkpoint integral")
                        .setMessage("Salvando cópia local cifrada. O diário privado não será incluído.")
                        .setCancelable(false).setNegativeButton("Cancelar",(d,w)->cancelled.set(true)).create();
                    progress.show();progress.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{cancelled.set(true);v.setEnabled(false);progress.setMessage("Cancelando…");});
                    new Thread(()->{
                        boolean ok=false;try{ok=store.fullCheckpoint(true,()->unlocked&&!cancelled.get());}catch(Exception ignored){}
                        finally{archiveCancel=null;}
                        final boolean saved=ok;
                        main.post(()->{archiveBusy.set(false);if(!isFinishing()&&!isDestroyed()){progress.dismiss();showToast(saved?"Checkpoint integral salvo.":"Checkpoint não criado; cópia anterior preservada.");if(unlocked)jsCallback("nativeFullCheckpointChanged","");}});
                    },"eco-full-checkpoint").start();
                });
            });
        }
        @JavascriptInterface public void exportFullRecoveryCheckpoint(int slot,String password){
            if(!unlocked||!SecureStore.validFullCheckpointSlot(slot)||password==null||password.length()<10||archiveBusy.get())return;
            main.post(()->reauthenticate("Exportar checkpoint integral",()->{
                if(!unlocked||archiveBusy.get())return;
                clearPendingBackup();pendingPassword=password;pendingCheckpointSlot=slot;
                Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream");
                intent.putExtra(Intent.EXTRA_TITLE,"eco-checkpoint-integral-"+slot+".ecobkp");
                try{startActivityForResult(intent,LOCAL_VAULT_EXPORT_CODE);}catch(Exception e){clearPendingBackup();showToast("Destino indisponível.");}
            }));
        }
        @JavascriptInterface public String recoveryCheckpoints(){
            if(!unlocked)return "[]";
            try{return store.checkpointList().toString();}catch(Exception e){return "[]";}
        }
        @JavascriptInterface public void exportRecoveryCheckpoint(String slot,String password){
            if(!unlocked||password==null||password.length()<10)return;
            main.post(()->reauthenticate("Exportar cópia de recuperação",()->{
                try{
                    String json=store.readCheckpoint(Integer.parseInt(slot));
                    pendingExport=SecureStore.encryptBackup(json,password);
                    if(pendingExport.length>50_000_000)throw new java.io.IOException("Cópia acima do limite");
                    Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json");
                    intent.putExtra(Intent.EXTRA_TITLE,"eco-recuperacao.psicbackup");startActivityForResult(intent,EXPORT_CODE);
                }catch(Exception e){pendingExport=null;showToast("Não foi possível exportar a cópia de recuperação.");}
            }));
        }
        @JavascriptInterface public String databaseDiagnostics() {
            if(!unlocked)return "{\"__loadError\":\"Bloqueado\"}";
            try{return store.diagnostics();}catch(Exception e){return "{\"__loadError\":\"Diagnóstico indisponível\"}";}
        }
        @JavascriptInterface public String createLocalCheckpoint() {
            if(!unlocked)return "Bloqueado";
            try{store.checkpoint(true);return "OK";}catch(Exception e){return "Falha no checkpoint";}
        }
        @JavascriptInterface public String loadLocalCheckpoint(String slot) {
            if(!unlocked)return "{\"__loadError\":\"Bloqueado\"}";
            try{return store.readCheckpoint(Integer.parseInt(slot));}catch(Exception e){return "{\"__loadError\":\"Checkpoint indisponível ou alterado\"}";}
        }
        @JavascriptInterface public String saveClinicalDraft(String caseId,String kind,String json) {
            if(!unlocked)return "Bloqueado";
            try{store.saveClinicalDraft(caseId,kind,json);return "OK";}catch(Exception e){return "Falha ao gravar rascunho clínico";}
        }
        @JavascriptInterface public String readSelfAnalysis(){
            if(!unlocked||archiveBusy.get())return "{\"__loadError\":\"Registro pessoal indisponível\"}";
            try{return store.readSelfAnalysis().toString();}catch(Exception e){return "{\"__loadError\":\"Não foi possível abrir o registro pessoal\"}";}
        }
        @JavascriptInterface public String saveSelfAnalysis(String revision,String json){
            if(!unlocked||archiveBusy.get()||automaticCheckpointRunning.get())return "Registro pessoal indisponível; tente novamente.";
            try{store.saveSelfAnalysis(revision,json);return "OK";}catch(Exception e){return "Não foi possível salvar. Confira o limite ou recarregue; registros anteriores preservados.";}
        }
        @JavascriptInterface public String loadClinicalDraft(String caseId,String kind) {
            if(!unlocked)return "{\"__loadError\":\"Bloqueado\"}";
            try{return store.readClinicalDraft(caseId,kind);}catch(Exception e){return "{\"__loadError\":\"Rascunho clínico indisponível\"}";}
        }
        @JavascriptInterface public String clearClinicalDraft(String caseId,String kind,String id) {
            if(!unlocked)return "Bloqueado";
            try{store.clearClinicalDraft(caseId,kind,id);return "OK";}catch(Exception e){return "Falha ao limpar rascunho";}
        }
        @JavascriptInterface public String saveEditorDraft(String slot,String json) {
            if(!unlocked)return "Bloqueado";
            try{store.saveEditorDraft(slot,json);return "OK";}catch(Exception e){return "Falha ao gravar rascunho do editor";}
        }
        @JavascriptInterface public String loadEditorDraft(String slot) {
            if(!unlocked)return "{\"__loadError\":\"Bloqueado\"}";
            try{return store.readEditorDraft(slot);}catch(Exception e){return "{\"__loadError\":\"Rascunho não pôde ser autenticado\"}";}
        }
        @JavascriptInterface public String clearEditorDraft(String slot,String id) {
            if(!unlocked)return "Bloqueado";
            try{store.clearEditorDraft(slot,id);return "OK";}catch(Exception e){return "Falha ao limpar rascunho";}
        }
        @JavascriptInterface public String saveFormDraft(String caseId,String json) {
            if(!unlocked)return "Bloqueado";
            try{store.saveFormDraft(caseId,json);return "OK";}catch(Exception e){return "Falha ao gravar rascunho";}
        }
        @JavascriptInterface public String loadFormDraft(String caseId) {
            if(!unlocked)return "{\"__loadError\":\"Bloqueado\"}";
            try{return store.readFormDraft(caseId);}catch(Exception e){return "{\"__loadError\":\"Rascunho não pôde ser autenticado\"}";}
        }
        @JavascriptInterface public String clearFormDraft(String caseId,String sessionId) {
            if(!unlocked)return "Bloqueado";
            try{store.clearFormDraft(caseId,sessionId);return "OK";}catch(Exception e){return "Falha ao limpar rascunho";}
        }
        @JavascriptInterface public String listSessionVersions(String caseId,String sessionId) {
            if(!unlocked)return "{\"__loadError\":\"Bloqueado\"}";
            try{return store.sessionVersions(caseId,sessionId);}catch(Exception e){return "{\"__loadError\":\"Histórico indisponível\"}";}
        }
        @JavascriptInterface public String loadSessionVersion(String caseId,String sessionId,String seq) {
            if(!unlocked)return "{\"__loadError\":\"Bloqueado\"}";
            try{return store.sessionVersion(caseId,sessionId,Long.parseLong(seq));}catch(Exception e){return "{\"__loadError\":\"Versão indisponível\"}";}
        }
        @JavascriptInterface public String saveDraft(String json) {
            if(!unlocked){
                if(!journalWhileLocked)return "Bloqueado";
                try {
                    JSONObject obj = new JSONObject(json);
                    String draftCase = obj.optString("caseId");
                    if(activeJobCaseId.isEmpty() || !activeJobCaseId.equals(draftCase) || ml==null || !ml.getCurrentSessionId().equals(obj.optJSONObject("session")==null?"":obj.optJSONObject("session").optString("id"))) return "Bloqueado: sessão não autorizada durante bloqueio";
                } catch(Exception ignored){return "Rascunho inválido";}
            }
            try{store.saveDraft(json);return "OK";}
            catch(Exception e){return "ERRO: "+e.getMessage();}
        }
        @JavascriptInterface public String loadDraft() {
            if(!unlocked)return "{\"__loadError\":\"Bloqueado\"}";
            try{return store.readDraft();}
            catch(Exception e){return "{\"__loadError\":\"Rascunho cifrado não pode ser lido. Não desinstale o ECO.\"}";}
        }
        @JavascriptInterface public void clearDraft() {
            if(!unlocked)return;
            store.clearDraft();
        }

        @JavascriptInterface public void exportBackup(String password) {
            exportBackupWithOptions(password, false);
        }
        @JavascriptInterface public String biometricStatus(){return unlocked&&strongBiometricsAvailable()?(pref.getBoolean("biometric_enabled",false)?"enabled":"available"):"unavailable";}
        @JavascriptInterface public void configureBiometric(boolean enabled){if(!unlocked)return;main.post(()->reauthenticate("Configurar biometria",()->{if(enabled&&!strongBiometricsAvailable()){showToast("Biometria forte indisponível");return;}pref.edit().putBoolean("biometric_enabled",enabled).apply();showToast(enabled?"Biometria habilitada":"Biometria desativada");}));}
        @JavascriptInterface public void exportBackupWithOptions(String password, boolean includePrivateDiary) {
            if(!unlocked)return;
            main.post(()->reauthenticate("Exportar backup protegido",()->exportBackupAuthorized(password,includePrivateDiary)));
        }
        @JavascriptInterface public void exportClinicalBackupOnly(String password,boolean includePrivateDiary){
            if(!unlocked||password==null||password.length()<10)return;
            main.post(()->reauthenticate("Exportar backup clínico sem anexos",()->exportBackupAuthorized(password,includePrivateDiary,false)));
        }
        private void exportBackupAuthorized(String password, boolean includePrivateDiary) {
            exportBackupAuthorized(password,includePrivateDiary,true);
        }
        private void exportBackupAuthorized(String password, boolean includePrivateDiary,boolean includeAttachments) {
            if (!unlocked) return;
            try {
                JSONObject export=includeAttachments?store.exportPortableSnapshot(includePrivateDiary):store.exportPortableSnapshot(includePrivateDiary,false);
                pendingExport = SecureStore.encryptBackup(export.toString(), password);
                if(pendingExport.length>50_000_000){pendingExport=null;throw new java.io.IOException("Backup acima de 50 MB; não foi criado arquivo incompleto");}
            }
            catch (Exception e) { showToast("Erro no backup: " + e.getMessage()); return; }
            main.post(() -> {
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("application/json");
                intent.putExtra(Intent.EXTRA_TITLE, includeAttachments?"tutor-clinico-backup.psicbackup":"eco-clinico-sem-anexos.psicbackup");
                startActivityForResult(intent, EXPORT_CODE);
            });
        }
        private boolean archiveIdle(){
            return unlocked&&!archiveBusy.get()&&!semanticBusy.get()&&ml!=null&&!ml.isRecording()&&!ml.isTranscribing()&&!ml.isPaused()&&!ml.hasPendingAudio();
        }
        @JavascriptInterface public void fullVaultArchive(String password,boolean export,boolean diary){
            if(!export){main.post(()->selectBackupImport());return;}
            if(password==null||password.length()<10)return;
            main.post(()->{
                if(!archiveIdle()){showToast("Finalize o atendimento ou processamento antes do backup integral.");return;}
                reauthenticate(export?"Exportar cofre integral":"Restaurar cofre integral",()->{
                    if(!archiveIdle())return;
                    clearPendingBackup();pendingPassword=password;pendingVaultDiary=export&&diary;
                    Intent intent=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType(export?"application/octet-stream":"*/*");
                    if(export)intent.putExtra(Intent.EXTRA_TITLE,"eco-cofre-integral-"+new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",java.util.Locale.ROOT).format(new java.util.Date())+".ecobkp");
                    try{startActivityForResult(intent,export?VAULT_EXPORT_CODE:VAULT_IMPORT_CODE);}
                    catch(Exception e){clearPendingBackup();showToast("Seletor de arquivos indisponível.");}
                });
            });
        }
        @JavascriptInterface public void attachmentArchive(String password,boolean export){
            if(!unlocked||password==null||password.length()<10||archiveBusy.get())return;
            main.post(()->reauthenticate(export?"Exportar arquivo de anexos":"Restaurar arquivo de anexos",()->{
                if(!unlocked||archiveBusy.get())return;
                clearPendingBackup();pendingPassword=password;
                Intent intent=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType(export?"application/octet-stream":"*/*");
                if(export)intent.putExtra(Intent.EXTRA_TITLE,"eco-anexos.ecobkp");
                startActivityForResult(intent,export?ARCHIVE_EXPORT_CODE:ARCHIVE_IMPORT_CODE);
            }));
        }
        @JavascriptInterface public void importBackup(String password) {
            main.post(()->selectBackupImport());
        }
        @JavascriptInterface public void printReport(String html) {
            if (!unlocked || html == null || html.trim().isEmpty()) return;
            final long printEpoch=accessEpoch;
            main.post(() -> reauthenticate("Imprimir documento fora do cofre",()->{
                if (!unlocked || accessEpoch!=printEpoch || isFinishing() || isDestroyed()) return;
                WebView printView = new WebView(MainActivity.this);
                printView.getSettings().setBlockNetworkLoads(true);
                printView.getSettings().setJavaScriptEnabled(false);
                printView.getSettings().setAllowFileAccess(false);
                printView.getSettings().setAllowContentAccess(false);
                hardenPrivateWebView(printView);
                printView.setWebViewClient(new WebViewClient() {
                    private boolean submitted = false;
                    @Override public boolean shouldOverrideUrlLoading(WebView view,String url){return true;}
                    @Override public boolean shouldOverrideUrlLoading(WebView view,android.webkit.WebResourceRequest request){return true;}
                    @Override public void onPageFinished(WebView view, String url) {
                        if (submitted) return;
                        submitted = true;
                        PrintManager manager = (PrintManager)getSystemService(Context.PRINT_SERVICE);
                        if (!unlocked || accessEpoch!=printEpoch || !"https://app.local/".equals(url) || manager == null || isFinishing() || isDestroyed()) { view.destroy(); return; }
                        PrintAttributes attrs = new PrintAttributes.Builder()
                            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                            .build();
                        android.print.PrintDocumentAdapter delegate = view.createPrintDocumentAdapter("Documento ECO");
                        try {
                            manager.print("Documento ECO", new android.print.PrintDocumentAdapter() {
                                @Override public void onStart() { delegate.onStart(); }
                                @Override public void onLayout(PrintAttributes oldAttrs, PrintAttributes newAttrs,
                                        android.os.CancellationSignal cancel, LayoutResultCallback callback, android.os.Bundle extras) {
                                    delegate.onLayout(oldAttrs, newAttrs, cancel, callback, extras);
                                }
                                @Override public void onWrite(android.print.PageRange[] pages, android.os.ParcelFileDescriptor destination,
                                        android.os.CancellationSignal cancel, WriteResultCallback callback) {
                                    delegate.onWrite(pages, destination, cancel, callback);
                                }
                                @Override public void onFinish() {
                                    try { delegate.onFinish(); }
                                    finally { main.post(() -> { view.stopLoading(); view.destroy(); }); }
                                }
                            }, attrs);
                        } catch (RuntimeException e) {
                            view.destroy();
                        }
                    }
                });
                printView.loadDataWithBaseURL("https://app.local/", html, "text/html", "UTF-8", null);
            }));
        }
    }
    private void runAttachmentArchive(Uri uri,char[] password,boolean export){runArchive(uri,password,export,false,false);}
    private void runArchive(Uri uri,char[] password,boolean export,boolean full,boolean diary){runArchive(uri,password,export,full,diary,-1);}
    private void runArchive(Uri uri,char[] password,boolean export,boolean full,boolean diary,int localSlot){
        if(!archiveBusy.compareAndSet(false,true)){java.util.Arrays.fill(password,(char)0);return;}
        final java.util.concurrent.atomic.AtomicBoolean cancelled=new java.util.concurrent.atomic.AtomicBoolean(false);
        archiveCancel=cancelled;
        final AlertDialog progress=new AlertDialog.Builder(this)
            .setTitle(full?(export?"Backup integral do cofre":"Restauração integral do cofre"):(export?"Backup de anexos":"Restauração de anexos"))
            .setMessage("Processamento cifrado em blocos. Não feche o ECO. Cancelar não altera os registros locais.")
            .setCancelable(false).setNegativeButton("Cancelar",(dialog,which)->cancelled.set(true)).create();
        progress.show();
        progress.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{
            cancelled.set(true);progress.setMessage("Cancelando com segurança…");v.setEnabled(false);
        });
        new Thread(()->{
            String message;boolean restored=false,committed=false;
            java.util.function.BooleanSupplier active=()->unlocked&&!cancelled.get();
            try{
                int count;
                if(export){
                    try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                        if(out==null)throw new java.io.IOException("Destino indisponível");
                        if(localSlot>=2){store.exportFullCheckpoint(localSlot,out,password,active);count=0;}
                        else count=full?store.exportFullVault(out,password,diary,active):store.exportAttachmentArchive(out,password,active);
                    }
                    message=localSlot>=2?"Checkpoint integral exportado.":full?"Backup integral salvo: "+count+" registros.":"Backup de anexos salvo: "+count+" arquivo(s).";
                }else{
                    try(InputStream in=getContentResolver().openInputStream(uri)){
                        if(in==null)throw new java.io.IOException("Arquivo indisponível");
                        count=full?store.restoreFullVault(in,password,active):store.restoreAttachmentArchive(in,password,active);
                        committed=true;restored=full;
                    }
                    message=full?"Cofre restaurado: "+count+" registros. Desbloqueie novamente.":"Restauração concluída: "+count+" anexo(s) novo(s).";
                }
            }catch(Exception e){
                message=committed?"Dados restaurados; houve falha ao fechar o arquivo de origem. Confira os registros.":export?"Backup não concluído; descarte o arquivo incompleto.":full?"Restauração integral recusada: confira senha, integridade e se o cofre está vazio. Nenhum registro foi alterado.":"Restauração não concluída: confira senha, integridade e casos cadastrados. Nenhum anexo foi mesclado.";
            }finally{
                java.util.Arrays.fill(password,(char)0);archiveCancel=null;
            }
            final String result=message;final boolean reload=restored;
            main.post(()->{try{if(!isDestroyed()&&!isFinishing()){progress.dismiss();showToast(result);if(reload){initialUnlockDone=false;requestUnlock();AgendaReminderReceiver.refresh(this);}}}finally{archiveBusy.set(false);}});
        },"eco-attachment-archive").start();
    }
    private boolean backupImportIdle(){
        return unlocked&&!archiveBusy.get()&&!semanticBusy.get()&&ml!=null&&!ml.isRecording()&&!ml.isTranscribing()&&!ml.isPaused()&&!ml.hasPendingAudio();
    }
    private void selectBackupImport(){
        if(!backupImportIdle()){showToast("Finalize o atendimento ou processamento antes de importar.");return;}
        if(backupPickerPending||pendingBackupUri!=null)return;
        reauthenticate("Importar backup clínico",()->{
            if(!backupImportIdle())return;
            clearPendingBackup();
            Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            try{backupPickerPending=true;startActivityForResult(intent,IMPORT_CODE);}
            catch(Exception e){backupPickerPending=false;showToast("Seletor de arquivos indisponível.");}
        });
    }
    private void resumeSelectedBackupImport(){
        if(pendingBackupUri==null||!foreground||!unlocked||isFinishing()||isDestroyed())return;
        if(!privateOperationAuthorized())return;
        final Uri uri=pendingBackupUri;pendingBackupUri=null;
        if(!backupImportIdle()){showToast("Finalize o processamento e selecione o backup novamente.");return;}
        final long epoch=accessEpoch;
        EditText input=new EditText(this);input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint("Senha original do backup");
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Abrir backup selecionado")
            .setMessage("Digite a senha original do backup, não o PIN. Deixe em branco apenas para JSON sem criptografia. O ECO detecta o formato automaticamente. O cofre integral exige destino vazio; backups antigos são mesclados sem sobrescrever.")
            .setView(input).setNegativeButton("Cancelar",null).setNeutralButton("Só verificar",null).setPositiveButton("Verificar e importar",null).create();
        dialog.setOnShowListener(d->{
            for(int which:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEUTRAL}){
                dialog.getButton(which).setOnClickListener(v->{
                    if(!backupImportIdle()||accessEpoch!=epoch||!foreground){dialog.dismiss();showToast("Importação interrompida. Selecione novamente.");return;}
                    char[] password=input.getText().toString().toCharArray();input.setText("");dialog.dismiss();runSelectedBackupImport(uri,password,epoch,which==AlertDialog.BUTTON_NEUTRAL);
                });
            }
        });
        dialog.setOnDismissListener(d->input.setText(""));dialog.show();
    }
    private static String backupImportFailure(Exception e){
        if(e instanceof java.util.concurrent.CancellationException)return "Importação cancelada ou interrompida pelo bloqueio do ECO.";
        String message=e.getMessage();
        if(message!=null){
            if(message.contains("Conflito entre registros pessoais"))return "O arquivo contém uma versão divergente de um registro pessoal. Nenhum dado foi substituído. Preserve ambos os backups.";
            if(message.contains("cofre vazio")||message.contains("Cofre contém"))return "O cofre atual contém registros ou rascunhos. O backup integral exige um destino vazio. Não apague os dados atuais.";
            if(message.contains("senha")||message.contains("Senha"))return "Confira a senha original do backup. O arquivo também pode estar incompleto ou corrompido.";
            if(message.contains("grande demais"))return "Backup JSON acima do limite de 50 MB. A importação deste formato não foi concluída.";
            if(message.contains("Formato")||message.contains("não reconhecido"))return "Formato não reconhecido. Selecione um backup ECO (.ecobkp, .psicbackup ou .json).";
            if(message.contains("Arquivo indisponível")||message.contains("Arquivo inacessível"))return "Arquivo inacessível. Copie o backup para o armazenamento local e tente novamente.";
        }
        return "Não foi possível validar o backup. Verifique a integridade do arquivo e a compatibilidade com o ECO.";
    }
    private void runSelectedBackupImport(Uri uri,char[] password,long epoch,boolean verifyOnly){
        if(!archiveBusy.compareAndSet(false,true)){java.util.Arrays.fill(password,(char)0);showToast("Operação em andamento.");return;}
        final java.util.concurrent.atomic.AtomicBoolean cancel=new java.util.concurrent.atomic.AtomicBoolean(false);archiveCancel=cancel;
        final AlertDialog progress=new AlertDialog.Builder(this).setTitle("Verificando backup").setMessage("Identificando formato e autenticando o arquivo. Nenhum registro existente será sobrescrito.").setCancelable(false).setNegativeButton("Cancelar",null).create();
        progress.show();progress.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{cancel.set(true);v.setEnabled(false);progress.setMessage("Cancelando…");});
        new Thread(()->{
            String content=null,message=null;boolean restored=false,verified=false;int count=0;
            java.util.function.BooleanSupplier active=()->unlocked&&accessEpoch==epoch&&!cancel.get()&&!Thread.currentThread().isInterrupted();
            try{
                EcoBackupImportFormat.Kind kind;
                try(InputStream in=getContentResolver().openInputStream(uri)){
                    if(in==null)throw new java.io.IOException("Arquivo indisponível");
                    kind=EcoBackupImportFormat.detect(in,password);
                }
                if(!active.getAsBoolean())throw new java.util.concurrent.CancellationException();
                if(verifyOnly){
                    try(InputStream in=getContentResolver().openInputStream(uri)){
                        if(in==null)throw new java.io.IOException("Arquivo indisponível");
                        if(kind==EcoBackupImportFormat.Kind.LEGACY_JSON){
                            byte[] bytes=readLimited(in,50_000_000);
                            try{
                                String text=SecureStore.decryptBackup(bytes,new String(password)).trim();
                                if(text.startsWith("["))new JSONArray(text);
                                else {JSONObject obj=new JSONObject(text);if(obj.optInt("version")!=1||!(obj.opt("cases") instanceof JSONArray))throw new java.io.IOException("Formato não reconhecido");}
                            }finally{java.util.Arrays.fill(bytes,(byte)0);}
                        }else{
                            try(EcoBackupStream.Reader reader=new EcoBackupStream.Reader(in,password,8L*1024*1024*1024)){
                                byte[] buffer=new byte[EcoBackupStream.FRAME_BYTES];
                                try{while(reader.read(buffer)!=-1){if(!active.getAsBoolean())throw new java.util.concurrent.CancellationException();}}
                                finally{java.util.Arrays.fill(buffer,(byte)0);}
                            }
                        }
                    }
                    if(!active.getAsBoolean())throw new java.util.concurrent.CancellationException();
                    verified=true;
                }else if(kind==EcoBackupImportFormat.Kind.ATTACHMENTS)throw new java.io.IOException("Arquivo de anexos");
                else if(kind==EcoBackupImportFormat.Kind.INTEGRAL){
                    main.post(()->{if(!isFinishing()&&!isDestroyed())progress.setMessage("Restaurando cofre integral em transação segura…");});
                    try(InputStream in=getContentResolver().openInputStream(uri)){
                        if(in==null)throw new java.io.IOException("Arquivo indisponível");
                        count=store.restoreFullVault(in,password,active);restored=true;
                    }
                }else{
                    if(largeVaultMode)throw new java.io.IOException("Modo paginado");
                    try(InputStream in=getContentResolver().openInputStream(uri)){
                        if(in==null)throw new java.io.IOException("Arquivo indisponível");
                        byte[] bytes=readLimited(in,50_000_000);
                        try{content=SecureStore.decryptBackup(bytes,new String(password));}finally{java.util.Arrays.fill(bytes,(byte)0);}
                    }
                    if(!active.getAsBoolean())throw new java.util.concurrent.CancellationException();
                }
            }catch(Exception e){
                if(restored)message="Cofre restaurado; confira os registros.";
                else if(cancel.get()||!active.getAsBoolean())message="Importação interrompida. Nenhum registro foi alterado.";
                else if("Arquivo de anexos".equals(e.getMessage()))message="Este arquivo contém somente anexos. Use Restaurar anexos em Configurações.";
                else if("Modo paginado".equals(e.getMessage()))message="O volume do cofre atual exige acesso paginado; a mesclagem JSON não está disponível neste modo.";
                else message=backupImportFailure(e);
            }finally{java.util.Arrays.fill(password,(char)0);archiveCancel=null;}
            final String decoded=content,notice=message;final boolean done=restored,checked=verified;final int restoredCount=count;
            main.post(()->{
                archiveBusy.set(false);
                if(isDestroyed()||isFinishing())return;
                progress.dismiss();
                if(done){initialUnlockDone=false;requestUnlock();AgendaReminderReceiver.refresh(this);showToast("Cofre restaurado: "+restoredCount+" registros. Desbloqueie o ECO.");return;}
                if(!unlocked||accessEpoch!=epoch)return;
                if(checked){new AlertDialog.Builder(this).setTitle("Verificação concluída").setMessage("Arquivo lido até o final; senha e autenticação conferidas quando cifrado. Nenhum registro foi alterado. Esta verificação não substitui um teste de restauração.").setPositiveButton("OK",null).show();return;}
                if(notice!=null){new AlertDialog.Builder(this).setTitle("Importação não concluída").setMessage(notice+" Os dados atuais foram preservados.").setPositiveButton("OK",null).show();return;}
                if(decoded!=null&&!cancel.get())web.evaluateJavascript("window.nativeImportResult("+JSONObject.quote(decoded)+")",null);
            });
        },"eco-backup-import").start();
    }
    private void resumeSelectedModelImport(){
        if(pendingModelUri==null||!foreground||!unlocked||isFinishing()||isDestroyed())return;
        if(!privateOperationAuthorized())return;
        final Uri uri=pendingModelUri;pendingModelUri=null;final int kind=pendingModelKind;pendingModelKind=0;
        if(archiveBusy.get()||ml.isRecording()||ml.isTranscribing()||ml.isPaused()||ml.hasPendingAudio()||!semanticBusy.compareAndSet(false,true)){
            showToast("Finalize o processamento e selecione o modelo novamente.");return;
        }
        final long epoch=accessEpoch;
        final java.util.concurrent.atomic.AtomicBoolean cancel=new java.util.concurrent.atomic.AtomicBoolean(false);
        final AlertDialog progress=new AlertDialog.Builder(this).setTitle("Instalando modelo offline").setMessage("Abrindo GGUF ou ZIP oficial…").setCancelable(false).setNegativeButton("Cancelar",(d,w)->cancel.set(true)).create();
        progress.show();progress.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{cancel.set(true);v.setEnabled(false);progress.setMessage("Cancelando; modelo anterior preservado…");});
        new Thread(()->{
            String message;boolean success=false;final long[] last={0};
            try(InputStream input=getContentResolver().openInputStream(uri)){
                if(input==null)throw new EcoGgufImport.Refused("Arquivo indisponível. Copie o download para o armazenamento local.");
                java.util.function.BooleanSupplier active=()->unlocked&&accessEpoch==epoch&&!cancel.get();
                java.util.function.LongConsumer copied=bytes->{
                    long now=android.os.SystemClock.elapsedRealtime();if(now-last[0]<500)return;last[0]=now;
                    main.post(()->{if(!isFinishing()&&!isDestroyed()&&!cancel.get())progress.setMessage("Copiando e verificando: "+(bytes/1_000_000L)+" MB.");});
                };
                if(kind==2)EcoExperimentalCascade.installQwen3(getApplicationContext(),input,active,copied);else if(kind==1)EcoExperimentalCascade.installLarge(getApplicationContext(),input,active,copied);else LocalLlmEngine.installAdvanced(getApplicationContext(),input,active,copied);
                success=true;message=kind==2?"Qwen3 1,7B instalado para o laboratório fictício.":kind==1?"Qwen 2.5 3B instalado para o laboratório fictício.":"Modelo Qwen 1.5B instalado e selecionado automaticamente.";
            }catch(EcoGgufImport.Refused e){message=e.getMessage();}
            catch(java.util.concurrent.CancellationException e){message=cancel.get()?"Importação cancelada.":"Importação interrompida pelo bloqueio do ECO. Desbloqueie e tente novamente.";}
            catch(SecurityException e){message="Sem acesso ao arquivo selecionado. Baixe o pacote localmente e selecione novamente.";}
            catch(java.io.IOException e){message="Falha de leitura ou gravação. Verifique o download e o espaço interno livre.";}
            catch(Exception e){message="Não foi possível instalar o modelo. Verifique o armazenamento e tente novamente.";}
            finally{semanticBusy.set(false);}
            final boolean installed=success;final String result=message;
            main.post(()->{if(!isFinishing()&&!isDestroyed()){progress.dismiss();if(unlocked){new AlertDialog.Builder(this).setTitle(installed?"Modelo instalado":"Importação não concluída").setMessage(result+(installed?"":" O modelo anterior permanece intacto.")).setPositiveButton("OK",null).show();jsCallback("nativeFullCheckpointChanged","");}}});
        },"eco-install-advanced-llm").start();
    }
    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code,result,data);
        if(code==OPTIONAL_ASR_CODE){
            boolean expected=optionalAsrPickerPending;optionalAsrPickerPending=false;
            if(!expected||result!=RESULT_OK||data==null||data.getData()==null||!privateOperationAuthorized()||!privateLibraryBusy.compareAndSet(false,true))return;
            final long epoch=accessEpoch;final Uri uri=data.getData();
            showToast("Verificando pacote de transcrição offline…");
            new Thread(()->{
                String id=null;
                try{id=EcoOptionalAsr.install(getApplicationContext(),uri,()->unlocked&&accessEpoch==epoch&&!isDestroyed());}
                catch(Exception ignored){}
                finally{privateLibraryBusy.set(false);}
                final String installed=id;
                main.post(()->{if(unlocked&&accessEpoch==epoch){showToast(installed==null?"Pacote inválido ou incompleto.":"Motor offline instalado: "+installed);if(web!=null)web.evaluateJavascript("window.render&&render()",null);}});
            },"eco-asr-install").start();return;
        }
        if(code==DIVA_STUDY_CODE){
            boolean expected=divaStudyPickerPending;divaStudyPickerPending=false;
            if(!expected||result!=RESULT_OK||data==null||!privateOperationAuthorized()||!divaStudyBusy.compareAndSet(false,true))return;
            final java.util.ArrayList<Uri> uris=new java.util.ArrayList<>();
            if(data.getClipData()!=null){
                android.content.ClipData clip=data.getClipData();
                if(clip.getItemCount()>240){divaStudyBusy.set(false);showToast("Selecione no máximo 240 arquivos.");return;}
                for(int n=0;n<clip.getItemCount();n++){Uri u=clip.getItemAt(n).getUri();if(u==null){divaStudyBusy.set(false);showToast("Seleção inválida.");return;}uris.add(u);}
            }else if(data.getData()!=null)uris.add(data.getData());
            if(uris.isEmpty()){divaStudyBusy.set(false);return;}
            final long epoch=accessEpoch;
            new Thread(()->{
                java.util.ArrayList<String> payload=new java.util.ArrayList<>();int total=0;
                try{
                    for(Uri uri:uris){
                        byte[] bytes=null;
                        try(InputStream in=getContentResolver().openInputStream(uri)){
                            if(in==null)throw new java.io.IOException("Arquivo indisponível");
                            bytes=readLimited(in,1_000_004);
                            String raw=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
                            if(raw.startsWith("\uFEFF"))raw=raw.substring(1);
                            total+=raw.length();
                            if(raw.length()>250000||total>8000000||raw.indexOf(0)>=0)throw new java.io.IOException("Arquivo inválido");
                            JSONObject p=new JSONObject(raw);
                            String schema=p.optString("schema");
                            if(!"do-zero-ao-diva.educacional.v1".equals(schema)&&!"do-zero-ao-diva.material.v1".equals(schema))throw new java.io.IOException("Esquema inválido");
                            payload.add(raw);
                        }finally{if(bytes!=null)java.util.Arrays.fill(bytes,(byte)0);}
                    }
                }catch(Exception ignored){payload.clear();}
                main.post(()->{
                    if(!privateOperationAuthorized()||accessEpoch!=epoch||web==null){divaStudyBusy.set(false);return;}
                    if(payload.isEmpty()){divaStudyBusy.set(false);showToast("Lote inválido. Nenhum cartão importado.");return;}
                    final String token=java.util.UUID.randomUUID().toString();
                    try{web.evaluateJavascript("window.nativeDivaStudyBatchStart("+JSONObject.quote(token)+","+payload.size()+")",v->{
                        if("true".equals(v))deliverDivaStudyBatch(payload,token,epoch,0);else divaStudyBusy.set(false);
                    });}catch(Exception ignored){divaStudyBusy.set(false);}
                });
            },"eco-diva-study-import").start();return;
        }
        if(code==PRIVATE_LIBRARY_CODE){
            boolean expected=privateLibraryPickerPending;privateLibraryPickerPending=false;
            if(!expected||result!=RESULT_OK||data==null||data.getData()==null||!privateOperationAuthorized()||!privateLibraryBusy.compareAndSet(false,true))return;
            final Uri uri=data.getData();final long epoch=accessEpoch;
            showToast("Importando biblioteca privada…");
            new Thread(()->{
                boolean ok=false;
                try{EcoPrivateLibrary.install(getApplicationContext(),uri,()->unlocked&&accessEpoch==epoch&&!isDestroyed());ok=true;}catch(Exception ignored){}
                finally{privateLibraryBusy.set(false);}
                final boolean success=ok;
                main.post(()->{if(unlocked&&!isDestroyed()){showToast(success?"Biblioteca privada importada.":"Importação não concluída; biblioteca anterior preservada.");web.evaluateJavascript("window.ecoPrivateLibraryRefresh?.()",null);}});
            },"eco-private-library-import").start();return;
        }
        if(code==IMPORT_CODE){
            boolean expected=backupPickerPending;backupPickerPending=false;
            if(!expected||result!=RESULT_OK||data==null||data.getData()==null)return;
            pendingBackupUri=data.getData();main.post(this::resumeSelectedBackupImport);return;
        }
        if(code==ADVANCED_LLM_CODE){
            boolean expected=modelPickerPending;modelPickerPending=false;
            if(!expected||result!=RESULT_OK||data==null||data.getData()==null)return;
            // The chosen URI contains model data, not clinical records. Hold only in
            // memory until foreground and PIN unlock; never bypass the vault lock.
            pendingModelUri=data.getData();
            main.post(this::resumeSelectedModelImport);return;
        }
        if((code==EXPORT_CODE||code==IMPORT_CODE||code==ATTACHMENT_IMPORT_CODE||code==ATTACHMENT_EXPORT_CODE||code==TRANSCRIPT_FILE_CODE||code==AUDIO_FILE_CODE||code==ARCHIVE_EXPORT_CODE||code==ARCHIVE_IMPORT_CODE||code==VAULT_EXPORT_CODE||code==VAULT_IMPORT_CODE||code==LOCAL_VAULT_EXPORT_CODE)&&!privateOperationAuthorized()){
            clearPendingBackup();pendingTranscriptToken=null;pendingAttachmentCase=null;pendingAttachmentTitle=null;pendingAttachmentClass=null;
            if(pendingAttachmentExport!=null)java.util.Arrays.fill(pendingAttachmentExport,(byte)0);pendingAttachmentExport=null;
            return;
        }
        if(code==LOCAL_VAULT_EXPORT_CODE){
            String pass=pendingPassword;int slot=pendingCheckpointSlot;clearPendingBackup();
            if(!unlocked||archiveBusy.get()||pass==null||!SecureStore.validFullCheckpointSlot(slot)||result!=RESULT_OK||data==null||data.getData()==null)return;
            runArchive(data.getData(),pass.toCharArray(),true,true,false,slot);return;
        }
        if(code==VAULT_EXPORT_CODE||code==VAULT_IMPORT_CODE){
            String pass=pendingPassword;boolean diary=pendingVaultDiary;clearPendingBackup();
            if(!unlocked||archiveBusy.get()||pass==null||pass.length()<10||result!=RESULT_OK||data==null||data.getData()==null)return;
            if(ml.isRecording()||ml.isTranscribing()||ml.isPaused()||ml.hasPendingAudio()||semanticBusy.get()){showToast("Finalize o processamento antes de continuar.");return;}
            final Uri archiveUri=data.getData();
            if(code==VAULT_EXPORT_CODE)runArchive(archiveUri,pass.toCharArray(),true,true,diary);
            else new AlertDialog.Builder(this).setTitle("Restaurar cofre integral")
                .setMessage("Somente um cofre vazio aceita esta restauração. Nenhum registro existente será apagado. O arquivo pode conter diário privado, se autorizado na exportação.")
                .setNegativeButton("Cancelar",null)
                .setPositiveButton("Restaurar",(d,w)->{if(privateOperationAuthorized()&&!archiveBusy.get())runArchive(archiveUri,pass.toCharArray(),false,true,false);}).show();
            return;
        }
        if(code==ARCHIVE_EXPORT_CODE||code==ARCHIVE_IMPORT_CODE){
            String pass=pendingPassword;clearPendingBackup();
            if(!unlocked||pass==null||pass.length()<10||result!=RESULT_OK||data==null||data.getData()==null)return;
            final Uri archiveUri=data.getData();final boolean export=code==ARCHIVE_EXPORT_CODE;
            if(export)runAttachmentArchive(archiveUri,pass.toCharArray(),true);
            else new AlertDialog.Builder(this).setTitle("Restaurar anexos")
                .setMessage("Os casos do arquivo precisam existir neste aparelho. O ECO mescla apenas anexos novos e cancela tudo se houver conflito ou arquivo inválido.")
                .setNegativeButton("Cancelar",null)
                .setPositiveButton("Restaurar",(d,w)->{if(privateOperationAuthorized())runAttachmentArchive(archiveUri,pass.toCharArray(),false);}).show();
            return;
        }
        if(code==ATTACHMENT_IMPORT_CODE){
            String caseId=pendingAttachmentCase,title=pendingAttachmentTitle,classification=pendingAttachmentClass;
            pendingAttachmentCase=null;pendingAttachmentTitle=null;pendingAttachmentClass=null;
            if(!unlocked||caseId==null||result!=RESULT_OK||data==null||data.getData()==null)return;
            byte[] bytes=null;
            try(InputStream in=getContentResolver().openInputStream(data.getData())){
                if(in==null)throw new java.io.IOException("Arquivo indisponível");
                bytes=readLimited(in,8_000_000);store.addAttachment(caseId,title,classification,bytes);
                jsCallback("nativeAttachmentSaved",caseId);showToast("Anexo armazenado com integridade verificada");
            }catch(Exception e){showToast("Anexo não importado: confira o formato e o limite de 8 MB.");}
            finally{if(bytes!=null)java.util.Arrays.fill(bytes,(byte)0);}
            return;
        }
        if(code==ATTACHMENT_EXPORT_CODE){
            byte[] bytes=pendingAttachmentExport;pendingAttachmentExport=null;
            if(bytes==null)return;
            try{
                if(!unlocked||result!=RESULT_OK||data==null||data.getData()==null)return;
                try(OutputStream out=getContentResolver().openOutputStream(data.getData())){
                    if(out==null)throw new java.io.IOException("Destino indisponível");
                    out.write(bytes);out.flush();
                }showToast("Anexo exportado fora do cofre. Proteja o arquivo.");
            }catch(Exception e){showToast("Exportação não concluída; confira o destino.");}
            finally{java.util.Arrays.fill(bytes,(byte)0);}return;
        }
        if(code==TRANSCRIPT_EXPORT_CODE){
            byte[] bytes=pendingTranscriptExport;pendingTranscriptExport=null;transcriptExportAuthPending=false;
            if(bytes==null)return;
            try{
                if(!privateOperationAuthorized()||result!=RESULT_OK||data==null||data.getData()==null)return;
                try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
                    if(out==null)throw new java.io.IOException("Destino indisponível");
                    out.write(bytes);out.flush();
                }
                showToast("Transcrição TXT exportada fora do cofre. Proteja o arquivo.");
            }catch(Exception e){showToast("Exportação não concluída; descarte eventual arquivo incompleto.");}
            finally{java.util.Arrays.fill(bytes,(byte)0);}
            return;
        }
        if(code == TRANSCRIPT_FILE_CODE) {
            final String token = pendingTranscriptToken; pendingTranscriptToken = null;
            if(!unlocked || token == null || result != RESULT_OK || data == null || data.getData() == null) return;
            try(InputStream in = getContentResolver().openInputStream(data.getData())) {
                if(in == null) throw new java.io.IOException("Arquivo indisponível");
                byte[] bytes = readLimited(in, 4_000_004);
                String text = java.nio.charset.StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
                if(text.startsWith("\uFEFF")) text=text.substring(1);
                if(text.length()>1000000 || text.indexOf(0)>=0 || text.trim().isEmpty()) throw new java.io.IOException("Texto inválido ou acima do limite");
                jsCallback("nativeTranscriptImport", new JSONObject().put("token",token).put("text",text).toString());
            } catch(Exception e) { showToast("Importação não concluída: use TXT UTF-8 de até 1 milhão de caracteres."); }
            return;
        }
        if (result != RESULT_OK || data == null || data.getData() == null) {
            if (code == EXPORT_CODE||code==IMPORT_CODE) clearPendingBackup();
            if (code == AUDIO_FILE_CODE) jsCallback("nativeMlState","IMPORTAÇÃO CANCELADA");
            return;
        }
        Uri uri = data.getData();
        try {
            if (code == AUDIO_FILE_CODE) {
                openAudioSaf(uri);
            } else if (code == EXPORT_CODE && pendingExport != null) {
                try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                    if (out == null) throw new IllegalStateException("Destino inacessível");
                    out.write(pendingExport); out.flush();
                }
                showToast("Backup criptografado salvo");
            } else if (code == IMPORT_CODE) {
                byte[] bytes;
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IllegalStateException("Arquivo inacessível");
                    bytes = readLimited(in, 50_000_000);
                }
                if (bytes.length > 50_000_000) throw new IllegalArgumentException("Arquivo acima do limite de 50 MB");
                String content = SecureStore.decryptBackup(bytes, pendingPassword == null ? "" : pendingPassword);
                jsCallback("nativeImportResult", content);
            }
        } catch (Exception e) {
            android.util.Log.w("ECO", "Falha de operação local: " + code);
            showToast((code == IMPORT_CODE ? "Falha ao abrir backup: " : "Operação não concluída: ") + e.getMessage());
            if (code == AUDIO_FILE_CODE) jsCallback("nativeMlState","ERRO ARQUIVO: " + e.getMessage());
        }
        finally { clearPendingBackup(); }
    }
}
