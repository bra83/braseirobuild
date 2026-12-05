package br.com.braseiro.cypher;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.util.AtomicFile;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.util.UUID;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * RC8: porta os contratos do GeminiVoiceUi/GeminiService e da exportação de prompt
 * do Braseiro D&D. A ponte não recebe nem modifica regras do Cypher.
 */
public final class ParityBridge {
    private static final String KEY_ALIAS="braseiro.numenera.tts.aes.v1";
    private final Activity activity;
    private final WebView web;
    private final SharedPreferences prefs;
    private final ExecutorService network=Executors.newSingleThreadExecutor();
    private final AtomicLong epoch=new AtomicLong();
    private volatile HttpURLConnection connection;

    public ParityBridge(Activity activity, WebView web) {
        this.activity=activity;
        this.web=web;
        prefs=activity.getSharedPreferences("numenera_tts_private",Context.MODE_PRIVATE);
        web.addJavascriptInterface(this,"AndroidParity");
    }
    private synchronized SecretKey secret(boolean create) throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if(store.containsAlias(KEY_ALIAS)) return (SecretKey)store.getKey(KEY_ALIAS,null);
        if(!create)throw new IllegalStateException("Chave de armazenamento ausente");
        KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }
    @JavascriptInterface public synchronized boolean setTtsKey(String value) {
        if(value==null||value.trim().length()<20||value.length()>512)return false;
        try {
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,secret(true));
            String iv=Base64.encodeToString(c.getIV(),Base64.NO_WRAP);
            String encrypted=Base64.encodeToString(c.doFinal(value.trim().getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
            return prefs.edit().putString("iv",iv).putString("key",encrypted).commit();
        } catch(Exception ex){return false;}
    }
    private synchronized String key() throws Exception {
        String iv=prefs.getString("iv",""),enc=prefs.getString("key","");
        if(iv.isEmpty()||enc.isEmpty())throw new IllegalStateException("Configure a chave exclusiva do TTS.");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,secret(false),new GCMParameterSpec(128,Base64.decode(iv,Base64.DEFAULT)));
        return new String(c.doFinal(Base64.decode(enc,Base64.DEFAULT)),StandardCharsets.UTF_8);
    }
    @JavascriptInterface public synchronized boolean hasTtsKey(){try{return !key().isEmpty();}catch(Exception e){return false;}}
    @JavascriptInterface public synchronized boolean clearTtsKey(){stopTts();return prefs.edit().clear().commit();}
    @JavascriptInterface public void stopTts(){
        epoch.incrementAndGet();
        HttpURLConnection c=connection;
        if(c!=null)c.disconnect();
    }
    private void emit(String id,String kind,String payload,long generation) {
        if(epoch.get()!=generation)return;
        try{
            JSONObject e=new JSONObject().put("id",id).put("kind",kind).put("payload",payload);
            String js="window.onAndroidParityTts&&window.onAndroidParityTts("+JSONObject.quote(e.toString())+")";
            activity.runOnUiThread(()->{if(epoch.get()==generation&&!activity.isDestroyed())web.evaluateJavascript(js,null);});
        }catch(Exception ignored){}
    }
    @JavascriptInterface public void synthesizeSpeech(String raw) {
        final long generation=epoch.get();
        network.execute(()->{
            String id="";
            HttpURLConnection c=null;
            try{
                if(epoch.get()!=generation)return;
                if(raw==null||raw.length()>40000)throw new IllegalArgumentException("Pedido TTS inválido.");
                JSONObject req=new JSONObject(raw);id=req.getString("id");
                String model=req.getString("model");
                if(!model.matches("[A-Za-z0-9._-]{1,100}")||!model.toLowerCase(java.util.Locale.ROOT).contains("tts"))
                    throw new IllegalArgumentException("Modelo TTS inválido.");
                String route=req.getString("route");
                if(!route.equals("interactions")&&!route.equals("generateContent"))throw new IllegalArgumentException("Rota TTS inválida.");
                JSONObject body=req.getJSONObject("body");
                if(route.equals("interactions"))body.put("model",model);
                String target=route.equals("interactions")?"https://generativelanguage.googleapis.com/v1beta/interactions":
                    "https://generativelanguage.googleapis.com/v1beta/models/"+model+":generateContent";
                String apiKey=key();
                c=(HttpURLConnection)new URL(target).openConnection();
                connection=c;
                if(epoch.get()!=generation)return;
                c.setInstanceFollowRedirects(false);
                c.setRequestMethod("POST");c.setDoOutput(true);c.setConnectTimeout(20000);c.setReadTimeout(65000);
                c.setRequestProperty("Content-Type","application/json; charset=UTF-8");
                c.setRequestProperty("Accept","application/json");c.setRequestProperty("x-goog-api-key",apiKey);
                if(route.equals("interactions"))c.setRequestProperty("Api-Revision","2026-05-20");
                byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);
                try(OutputStream out=c.getOutputStream()){out.write(bytes);}
                int code=c.getResponseCode();
                if(code<200||code>=300){
                    emit(id,"error","Gemini TTS: HTTP "+code+(code==429?" — limite de cota.":code==401||code==403?" — chave ou acesso recusado.":""),generation);
                    return;
                }
                ByteArrayOutputStream b=new ByteArrayOutputStream();
                try(InputStream in=c.getInputStream()){
                    byte[] buf=new byte[8192];int n;
                    while((n=in.read(buf))!=-1){
                        if(epoch.get()!=generation)return;
                        if(b.size()+n>16*1024*1024)throw new IllegalStateException("Resposta TTS grande demais.");
                        b.write(buf,0,n);
                    }
                }
                emit(id,"audio",new String(b.toByteArray(),StandardCharsets.UTF_8),generation);
            }catch(Exception ex){
                if(epoch.get()==generation)emit(id,"error",ex instanceof IllegalArgumentException?ex.getMessage():"TTS indisponível. Confira a chave, modelo e conexão.",generation);
            }finally{
                if(c!=null)c.disconnect();
                if(connection==c)connection=null;
            }
        });
    }

    /** Same-task import, with ClipData fallback as in D&D ShareReceiverActivity. */
    public static Intent normalizeSharedIntent(Intent intent){
        if(intent==null||!Intent.ACTION_SEND.equals(intent.getAction()))return intent;
        String mime=intent.getType();if(mime==null||!mime.startsWith("image/"))return intent;
        try{
            Object src=intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if(!(src instanceof Uri)&&intent.getClipData()!=null&&intent.getClipData().getItemCount()>0){
                Uri uri=intent.getClipData().getItemAt(0).getUri();
                if(uri!=null)intent.putExtra(Intent.EXTRA_STREAM,uri);
            }
        }catch(Exception ignored){}
        return intent;
    }
    private static AtomicFile pendingFile(Context c){return new AtomicFile(new File(c.getFilesDir(),"numenera-rc8-shared-inbox.json"));}
    /** Store an actual copy before the source URI grant expires. Ack only after UI stores it. */
    public static synchronized JSONObject persistShared(Context c, JSONObject obj)throws Exception{
        AtomicFile f=pendingFile(c);
        try { f.readFully(); throw new IllegalStateException("Existe uma imagem pendente. Confirme ou descarte antes de compartilhar outra."); }
        catch(java.io.FileNotFoundException empty) { /* no pending image */ }
        obj.put("sharedId",UUID.randomUUID().toString());FileOutputStream out=null;
        try{out=f.startWrite();out.write(obj.toString().getBytes(StandardCharsets.UTF_8));f.finishWrite(out);return obj;}
        catch(Exception ex){if(out!=null)f.failWrite(out);throw ex;}
    }
    @JavascriptInterface public String peekSharedImage(){
        synchronized(ParityBridge.class){try{return new String(pendingFile(activity).readFully(),StandardCharsets.UTF_8);}catch(Exception e){return "";}}
    }
    @JavascriptInterface public boolean ackSharedImage(String id){
        synchronized(ParityBridge.class){
            try{
                AtomicFile f=pendingFile(activity);
                JSONObject item=new JSONObject(new String(f.readFully(),StandardCharsets.UTF_8));
                if(id==null||!id.equals(item.optString("sharedId")))return false;
                f.delete();return true;
            }catch(Exception ex){return false;}
        }
    }
    public void dispose(){stopTts();network.shutdownNow();}

    @JavascriptInterface public void sharePrompt(String prompt) {
        if(prompt==null||prompt.trim().isEmpty()||prompt.length()>24000)return;
        activity.runOnUiThread(()->{
            ClipboardManager clip=(ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if(clip!=null)clip.setPrimaryClip(ClipData.newPlainText("Prompt de imagem Numenera",prompt));
            // Gemini may or may not accept ACTION_SEND text, depending on its version.
            Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,prompt)
                .setPackage("com.google.android.apps.bard");
            try{activity.startActivity(send);return;}catch(Exception ignored){}
            Toast.makeText(activity,"Prompt copiado. Cole-o no Gemini se necessário.",Toast.LENGTH_LONG).show();
            try{
                Intent launch=activity.getPackageManager().getLaunchIntentForPackage("com.google.android.apps.bard");
                if(launch!=null){activity.startActivity(launch);return;}
            }catch(Exception ignored){}
            try{activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://gemini.google.com/app")));return;}
            catch(Exception ignored){}
            try{activity.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT,prompt),"Enviar prompt de imagem"));}catch(Exception ignored){}
        });
    }
}
