package br.com.braseiro.cypher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class MainActivity extends Activity {
    private static final String PREFS = "braseiro_prefs";
    private static final String PREF_ENGINE = "tts_engine_pkg";
    private static final String PREF_VOICE = "tts_voice_name";
    private static final String SHERPA_RELEASE = "com.k2fsa.sherpa.onnx.tts.engine";
    private static final String SHERPA_DEBUG = "com.k2fsa.sherpa.onnx.tts.engine.debug";
    private static final int REQ_FILE_CHOOSER = 1;
    private static final int REQ_EXPORT_BACKUP = 2;
    private static final int REQ_IMPORT_MEDIA = 3;
    private static final int MAX_MEDIA_BYTES = 6 * 1024 * 1024;

    private TextToSpeech tts;
    private volatile boolean voiceReady;
    private volatile String activeEnginePkg = "";
    private volatile String voiceStatus = "Inicializando";
    private long voiceGeneration = 0;
    private long utteranceSequence = 0;
    private SharedPreferences prefs;
    private WebView web;
    private ParityBridge parityBridge;
    private ValueCallback<Uri[]> chooser;
    private String pendingExport;
    private String pendingMediaKind = "scene";
    private String pendingSharedMediaJson;

    private List<JSONObject> queryEngines() {
        List<JSONObject> out = new ArrayList<>();
        PackageManager pm = getPackageManager();
        Intent q = new Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE);
        List<ResolveInfo> rs;
        try {
            rs = pm.queryIntentServices(q, 0);
        } catch (RuntimeException ex) {
            return out;
        }
        if (rs == null) return out;
        Set<String> seen = new HashSet<>();
        for (ResolveInfo r : rs) {
            if (r == null || r.serviceInfo == null) continue;
            String pkg = r.serviceInfo.packageName;
            if (pkg == null || pkg.isEmpty() || !seen.add(pkg)) continue;
            CharSequence lbl = null;
            try { lbl = r.loadLabel(pm); } catch (RuntimeException ignored) {}
            String label = (lbl == null || lbl.length() == 0) ? pkg : lbl.toString();
            boolean kokoro = SHERPA_RELEASE.equals(pkg) || SHERPA_DEBUG.equals(pkg);
            if (SHERPA_RELEASE.equals(pkg)) label = "Braseiro Kokoro PT-BR · neural";
            else if (SHERPA_DEBUG.equals(pkg)) label = "Braseiro Kokoro PT-BR · depuração";
            try {
                JSONObject obj = new JSONObject();
                obj.put("packageName", pkg);
                obj.put("label", label);
                obj.put("kokoro", kokoro);
                out.add(obj);
            } catch (Exception ignored) {}
        }
        Collections.sort(out, (a, b) -> {
            String pa = a.optString("packageName"), pb = b.optString("packageName");
            int ra = SHERPA_DEBUG.equals(pa) ? 0 : SHERPA_RELEASE.equals(pa) ? 1 : 2;
            int rb = SHERPA_DEBUG.equals(pb) ? 0 : SHERPA_RELEASE.equals(pb) ? 1 : 2;
            return ra != rb ? ra - rb : a.optString("label").compareToIgnoreCase(b.optString("label"));
        });
        return out;
    }

    private void initTts(String requestedPkg) {
        final long generation = ++voiceGeneration;
        voiceReady = false;
        voiceStatus = "Inicializando";
        if (tts != null) {
            try { tts.stop(); tts.shutdown(); } catch (Exception ignored) {}
            tts = null;
        }
        String pkg = requestedPkg == null ? "" : requestedPkg.trim();
        if (pkg.isEmpty()) {
            List<JSONObject> engines = queryEngines();
            for (JSONObject e : engines) {
                if (e.optBoolean("kokoro")) { pkg = e.optString("packageName"); break; }
            }
        }
        activeEnginePkg = pkg;
        TextToSpeech.OnInitListener listener = status -> runOnUiThread(() -> {
            if (generation != voiceGeneration) return;
            if (status == TextToSpeech.SUCCESS && tts != null) {
                int langRes = tts.setLanguage(new Locale("pt", "BR"));
                voiceReady = langRes >= 0 || tts.setLanguage(new Locale("pt")) >= 0;
                String savedVoice = prefs.getString(PREF_VOICE + "_" + activeEnginePkg, "");
                if (!savedVoice.isEmpty()) selectVoiceInternal(savedVoice);
                voiceStatus = voiceReady ? "Pronto para português" : "Motor sem voz portuguesa disponível";
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String utteranceId) { emitTtsEvent("start", utteranceId); }
                    @Override public void onDone(String utteranceId) { emitTtsEvent("done", utteranceId); }
                    @Override public void onError(String utteranceId) { emitTtsEvent("error", utteranceId); }
                });
            } else voiceStatus = "Falha ao inicializar o motor TTS";
            if (voiceReady) prefs.edit().putString(PREF_ENGINE,activeEnginePkg).apply();
            emitVoiceStatus();
        });
        tts = pkg.isEmpty() ? new TextToSpeech(this, listener) : new TextToSpeech(this, listener, pkg);
    }

    private void emitVoiceStatus() {
        if(web!=null) web.evaluateJavascript("window.onAndroidVoiceStatus&&window.onAndroidVoiceStatus("+JSONObject.quote(voiceStatus)+")",null);
    }
    private void emitTtsEvent(String ev, String id) {
        if (web == null) return;
        final String js = "window.onAndroidTtsEvent&&window.onAndroidTtsEvent(" + JSONObject.quote(ev) + "," + JSONObject.quote(id == null ? "" : id) + ")";
        runOnUiThread(() -> web.evaluateJavascript(js, null));
    }

    private boolean selectVoiceInternal(String name) {
        if (tts == null || name == null || name.isEmpty()) return false;
        try {
            Set<android.speech.tts.Voice> vs = tts.getVoices();
            if (vs != null) {
                for (android.speech.tts.Voice v : vs) {
                    if (v != null && name.equals(v.getName())) {
                        return tts.setVoice(v)==TextToSpeech.SUCCESS;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private final class Voice {
        @JavascriptInterface public void say(String words, float rate) {
            sayQueued(words, rate, false);
        }

        @JavascriptInterface public void sayQueued(String words, float rate, boolean append) {
            sayWithVoice(words,rate,append,prefs.getString(PREF_VOICE+"_"+activeEnginePkg,""));
        }
        @JavascriptInterface public void sayWithVoice(String words,float rate,boolean append,String name){
            runOnUiThread(() -> {
                if (!voiceReady || tts == null) {
                    emitVoiceStatus();
                    Toast.makeText(MainActivity.this, "Voz indisponível. Confira o mecanismo TTS/Kokoro.", Toast.LENGTH_SHORT).show();
                    return;
                }
                String chosen = name==null||name.isEmpty()?prefs.getString(PREF_VOICE+"_"+activeEnginePkg,""):name;
                if(!selectVoiceInternal(chosen)) tts.setLanguage(new Locale("pt","BR"));
                tts.setSpeechRate(Math.max(0.6f, Math.min(rate, 1.6f)));
                int mode = append ? TextToSpeech.QUEUE_ADD : TextToSpeech.QUEUE_FLUSH;
                if(words==null||words.trim().isEmpty())return;
                int limit=Math.min(3500,TextToSpeech.getMaxSpeechInputLength());
                for(int start=0;start<words.length();){
                    int end=Math.min(start+limit,words.length());
                    if(end<words.length()){int split=words.lastIndexOf(' ',end);if(split>start)end=split;else if(Character.isHighSurrogate(words.charAt(end-1)))end--;}
                    String part=words.substring(start,end).trim();start=end;
                    if(part.isEmpty())continue;
                    String id="mesa-"+voiceGeneration+"-"+(++utteranceSequence);
                    if(tts.speak(part,mode,null,id)!=TextToSpeech.SUCCESS){emitTtsEvent("error",id);break;}
                    mode=TextToSpeech.QUEUE_ADD;
                }
            });
        }

        @JavascriptInterface public void stop() {
            runOnUiThread(() -> { if (tts != null) tts.stop(); });
        }

        @JavascriptInterface public String getEngines() {
            JSONArray arr = new JSONArray();
            for (JSONObject o : queryEngines()) arr.put(o);
            return arr.toString();
        }

        @JavascriptInterface public String getActiveEngine() {
            return activeEnginePkg;
        }

        @JavascriptInterface public void setEngine(String pkg) {
            final String clean = pkg == null ? "" : pkg.trim();
            runOnUiThread(() -> {
                if(!clean.isEmpty() && queryEngines().stream().noneMatch(e->clean.equals(e.optString("packageName")))){voiceStatus="Motor solicitado não está instalado";emitVoiceStatus();return;}
                initTts(clean);
            });
        }

        @JavascriptInterface public String getVoiceStatus() { return voiceStatus; }
        @JavascriptInterface public boolean isVoiceReady() { return voiceReady; }
        @JavascriptInterface public String getVoices() {
            JSONArray arr = new JSONArray();
            if (tts != null && voiceReady) {
                try {
                    Set<android.speech.tts.Voice> vs = tts.getVoices();
                    if (vs != null) {
                        for (android.speech.tts.Voice v : vs) {
                            if (v == null || v.getName() == null) continue;
                            Locale l = v.getLocale();
                            if (l == null || "pt".equalsIgnoreCase(l.getLanguage())) arr.put(v.getName());
                        }
                    }
                } catch (Throwable ignored) {}
            }
            return arr.toString();
        }

        @JavascriptInterface public void setVoice(String name) {
            prefs.edit().putString(PREF_VOICE + "_" + activeEnginePkg, name == null ? "" : name).apply();
            runOnUiThread(() -> selectVoiceInternal(name));
        }
    }

    private File mediaDir() {
        File dir = new File(getFilesDir(), "media");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private static String detectMime(byte[] bytes) {
        if (bytes.length >= 8 && bytes[0] == (byte) 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47) return "image/png";
        if (bytes.length >= 3 && bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xD8 && bytes[2] == (byte) 0xFF) return "image/jpeg";
        if (bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F' && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') return "image/webp";
        return null;
    }

    private JSONObject ingestImageUri(Uri uri) throws Exception {
        if (uri == null) throw new IllegalArgumentException("URI ausente");
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IllegalStateException("Não foi possível abrir o stream da imagem.");
            byte[] chunk = new byte[16384];
            int n, total = 0;
            while ((n = in.read(chunk)) != -1) {
                total += n;
                if (total > MAX_MEDIA_BYTES) throw new IllegalStateException("Imagem excede 6 MB.");
                buf.write(chunk, 0, n);
            }
        }
        byte[] bytes = buf.toByteArray();
        String mime = detectMime(bytes);
        if (mime == null) throw new IllegalStateException("Formato inválido. Use PNG, JPEG ou WebP.");
        String ext = "image/png".equals(mime) ? "png" : "image/webp".equals(mime) ? "webp" : "jpg";
        String id = "media-" + java.util.UUID.randomUUID().toString() + "." + ext;
        File outFile = new File(mediaDir(), id);
        try (FileOutputStream fos = new FileOutputStream(outFile)) { fos.write(bytes); }
        String dataUrl = "data:" + mime + ";base64," + Base64.encodeToString(bytes, Base64.NO_WRAP);
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("mime", mime);
        obj.put("size", bytes.length);
        obj.put("dataUrl", dataUrl);
        return obj;
    }

    // Private, atomic storage; no WebView localStorage quota for atlases or campaigns.
    private final class AndroidStore {
        private File file(String key) throws Exception {
            if (key == null || key.length() > 512 ||
                !(key.equals("braseiro.cypher.save.v1") ||
                  key.equals("braseiro.cypher.campaigns.v1") ||
                  key.equals("braseiro.cypher.campaigns.v2") ||
                  key.matches("braseiro\\.cypher\\.slot\\.v2\\.[a-zA-Z0-9_-]{1,120}") ||
                  key.startsWith("braseiro.atlas.image.v1."))) throw new IllegalArgumentException("Chave inválida");
            File dir = new File(getFilesDir(), "mesa-state");
            if (!dir.isDirectory() && !dir.mkdirs()) throw new java.io.IOException("Diretório indisponível");
            byte[] hash = java.security.MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder name = new StringBuilder();
            for (byte b : hash) name.append(String.format(Locale.ROOT, "%02x", b & 255));
            return new File(dir, name.toString());
        }
        @JavascriptInterface public synchronized String read(String key) {
            try {
                android.util.AtomicFile af = new android.util.AtomicFile(file(key));
                try (FileInputStream in = af.openRead(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    byte[] chunk = new byte[32768]; int n, total = 0;
                    while ((n = in.read(chunk)) != -1) {
                        total += n;
                        if (total > 96 * 1024 * 1024) return "";
                        out.write(chunk, 0, n);
                    }
                    return new String(out.toByteArray(), StandardCharsets.UTF_8);
                }
            } catch (java.io.FileNotFoundException ex) { return ""; }
              catch (Exception ex) { return ""; }
        }
        @JavascriptInterface public synchronized boolean write(String key, String value) {
            if (value == null || value.length() > 32 * 1024 * 1024) return false;
            android.util.AtomicFile af = null; FileOutputStream out = null;
            try {
                af = new android.util.AtomicFile(file(key));
                out = af.startWrite();
                out.write(value.getBytes(StandardCharsets.UTF_8));
                af.finishWrite(out);
                return true;
            } catch (Exception ex) {
                if (af != null && out != null) af.failWrite(out);
                return false;
            }
        }
        @JavascriptInterface public synchronized boolean remove(String key) {
            try { new android.util.AtomicFile(file(key)).delete(); return true; }
            catch (Exception ex) { return false; }
        }
    }

    private final class AndroidMedia {
        @JavascriptInterface public void importImage(String kind) {
            runOnUiThread(() -> {
                pendingMediaKind = (kind == null || kind.isEmpty()) ? "scene" : kind;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
                startActivityForResult(i, REQ_IMPORT_MEDIA);
            });
        }

        @JavascriptInterface public String consumePendingSharedImage() {
            String out = pendingSharedMediaJson;
            pendingSharedMediaJson = null;
            if (out == null && parityBridge != null) out = parityBridge.peekSharedImage();
            return out == null ? "" : out;
        }

        @JavascriptInterface public boolean saveMedia(String id, String dataUrl) {
            if (id == null || !id.matches("^[a-zA-Z0-9._-]{1,120}$") || dataUrl == null) return false;
            try {
                int comma = dataUrl.indexOf(',');
                if (comma < 0) return false;
                byte[] bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT);
                try (FileOutputStream fos = new FileOutputStream(new File(mediaDir(), id))) { fos.write(bytes); }
                return true;
            } catch (Exception ex) {
                return false;
            }
        }

        @JavascriptInterface public String readMedia(String id) {
            if (id == null || !id.matches("^[a-zA-Z0-9._-]{1,120}$")) return "";
            File f = new File(mediaDir(), id);
            if (!f.exists()) return "";
            try (FileInputStream fis = new FileInputStream(f); ByteArrayOutputStream buf = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[16384];
                int n;
                while ((n = fis.read(chunk)) != -1) buf.write(chunk, 0, n);
                byte[] bytes = buf.toByteArray();
                String mime = detectMime(bytes);
                if (mime == null) mime = "image/png";
                return "data:" + mime + ";base64," + Base64.encodeToString(bytes, Base64.NO_WRAP);
            } catch (Exception ex) {
                return "";
            }
        }

        @JavascriptInterface public boolean deleteMedia(String id) {
            if (id == null || !id.matches("^[a-zA-Z0-9._-]{1,120}$")) return false;
            File f = new File(mediaDir(), id);
            return f.exists() && f.delete();
        }
    }

    private void handleIncomingIntent(Intent intent) {
        intent = ParityBridge.normalizeSharedIntent(intent);
        if (intent == null) return;
        if (Intent.ACTION_SEND.equals(intent.getAction()) && intent.getType() != null && intent.getType().startsWith("image/")) {
            Uri uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (uri != null) {
                try {
                    JSONObject obj = ParityBridge.persistShared(this, ingestImageUri(uri));
                    pendingSharedMediaJson = obj.toString();
                    if (web != null) {
                        final String js = "window.onAndroidMediaImported&&window.onAndroidMediaImported('shared'," + JSONObject.quote(obj.toString()) + ")";
                        runOnUiThread(() -> web.evaluateJavascript(js, null));
                    }
                } catch (Exception ex) {
                    Toast.makeText(this, "Falha ao receber imagem: " + ex.getMessage(), Toast.LENGTH_LONG).show();
                }
            }
        }
    }

    @Override public void onBackPressed() {
        // Navigate inside the tabletop before offering to leave the app.
        if (web == null) { super.onBackPressed(); return; }
        web.evaluateJavascript("Boolean(window.braseiroBack && window.braseiroBack())", result -> {
            if (!"true".equals(result)) new AlertDialog.Builder(this)
                .setMessage("Sair do Braseiro? A campanha permanece salva.")
                .setNegativeButton("Continuar", null)
                .setPositiveButton("Sair", (dialog, which) -> finish()).show();
        });
    }

    @Override protected void onPause() { super.onPause(); stopTracks(); if (tts != null) tts.stop(); }
    @Override protected void onDestroy() { if(parityBridge!=null){parityBridge.dispose();parityBridge=null;} voiceGeneration++;voiceReady=false;stopTracks(); if(impactPool!=null){impactPool.release();impactPool=null;} if (tts != null) { tts.stop(); tts.shutdown(); } super.onDestroy(); }
    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); setIntent(intent); handleIncomingIntent(intent); }

    private static final int PICK_AUDIO = 40;
    private static final String[] CHANNELS = {"music","ambience","effect"};
    private final android.media.MediaPlayer[] tracks = new android.media.MediaPlayer[3];
    private int channel(String name) {return java.util.Arrays.asList(CHANNELS).indexOf(name);}
    private void stopTrack(int i) {
        android.media.MediaPlayer player=tracks[i];
        tracks[i]=null;
        if(player!=null)player.release();
    }
    private void stopTracks(){for(int i=0;i<tracks.length;i++)stopTrack(i);}
    private void playTrack(int i) {
        String uri=prefs.getString("audio-uri-"+i,"");
        if(uri.isEmpty())return;
        stopTrack(i);
        android.media.MediaPlayer player=new android.media.MediaPlayer();
        tracks[i]=player;
        try{
            player.setDataSource(this,Uri.parse(uri));
            player.setLooping(i!=2);
            float volume=prefs.getInt("audio-level-"+i,60)/100f;
            player.setVolume(volume,volume);
            player.setOnPreparedListener(p->{if(tracks[i]==p)p.start();});
            player.setOnCompletionListener(p->{if(tracks[i]==p)stopTrack(i);});
            player.setOnErrorListener((p,what,extra)->{if(tracks[i]==p)stopTrack(i);tableStatus.setText("Falha ao reproduzir o áudio selecionado.");return true;});
            player.prepareAsync();
        }catch(Exception error){stopTrack(i);tableStatus.setText("Não foi possível abrir o áudio selecionado.");}
    }
    private android.media.SoundPool impactPool;
    private final java.util.Map<String,Integer> impactSamples = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.Set<Integer> readyImpactSamples = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<Integer,Boolean>());
    private void loadImpactSounds() {
        impactPool=new android.media.SoundPool.Builder().setMaxStreams(5).setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_GAME).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        impactPool.setOnLoadCompleteListener((pool,id,status)->{if(status==0)readyImpactSamples.add(id);});
        String[][] materials={{"metal","metal"},{"madeira","wood"},{"osso","bone"},{"marfim","bone"},{"pedra","stone"},{"obsidiana","stone"},{"cristal","crystal"},{"vidro","glass"},{"couro","leather"}};
        for(String[] m:materials){
            try(android.content.res.AssetFileDescriptor audio=getAssets().openFd("audio/dados/"+m[1]+".wav")){
                impactSamples.put(m[0],impactPool.load(audio,1));
            }catch(java.io.IOException ignored){}
        }
    }
    private final class TableAudio {
        @JavascriptInterface public boolean isImpactReady(String material){Integer id=impactSamples.get(material);return id!=null&&readyImpactSamples.contains(id);}
        @JavascriptInterface public void impact(String material,float strength){
            runOnUiThread(()->{
                Integer id=impactSamples.get(material);
                if(impactPool==null||id==null||!readyImpactSamples.contains(id)||Float.isNaN(strength)||Float.isInfinite(strength))return;
                float gain=Math.min(1f,Math.max(0f,strength))*prefs.getInt("audio-level-2",60)/100f;
                impactPool.play(id,gain,gain,0,0,1f);
            });
        }
        @JavascriptInterface public void choose(String name) {
            int i=channel(name);if(i<0)return;
            runOnUiThread(()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"),PICK_AUDIO+i));
        }
        @JavascriptInterface public String name(String key){int i=channel(key);return i<0?"":prefs.getString("audio-name-"+i,"");}
        @JavascriptInterface public int level(String key){return prefs.getInt("audio-level-"+channel(key),60);}
        @JavascriptInterface public void volume(String key,int value){
            int i=channel(key);if(i<0)return;int n=Math.min(100,Math.max(0,value));
            runOnUiThread(()->{prefs.edit().putInt("audio-level-"+i,n).apply();if(tracks[i]!=null)tracks[i].setVolume(n/100f,n/100f);});
        }
        @JavascriptInterface public void play(String key){int i=channel(key);if(i>=0)runOnUiThread(()->playTrack(i));}
        @JavascriptInterface public void stop(String key){int i=channel(key);if(i>=0)runOnUiThread(()->stopTrack(i));}
        @JavascriptInterface public void stopAll(){runOnUiThread(()->stopTracks());}
    }
    private static final String[] SCREENS = {"Aventura","Mestre IA","Combate","Companhia","Mundo Vivo","Facções","Mapa","Dados","Heróis","Missões","Diário","Manuais","Tokens","Áudio","Config"};
    private final List<android.widget.Button> navigation = new ArrayList<>();
    private android.widget.TextView tableStatus;
    private android.widget.HorizontalScrollView tableNav;
    private android.widget.LinearLayout tableHeader;
    private android.widget.TextView tableBrand;
    private int navGold=0xffd6ab52,navPanel=0xff3a2f27,navInk=0xfff2e8d3,navBg=0xff171311;
    private int dp(int n) {return Math.round(n * getResources().getDisplayMetrics().density);}

    private android.widget.Button control(String label, int color, Runnable click) {
        android.widget.Button b = new android.widget.Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(0xfff2e8d3);
        b.setTextSize(13);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(9),0,dp(9),0);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color));
        b.setOnClickListener(v -> click.run());
        return b;
    }

    private void navigateTable(String page) {
        web.evaluateJavascript("typeof window.openTableScreen==='function' && window.openTableScreen("+JSONObject.quote(page)+")",result->{if(!"true".equals(result))tableStatus.setText("Mesa indisponível. Verifique a mensagem de inicialização.");});
    }

    /* Native shell adapted from D&D Normal MainActivity.buildShell. */
    private android.widget.LinearLayout buildShell() {
        android.widget.LinearLayout root = new android.widget.LinearLayout(this);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        root.setBackgroundColor(0xff171311);
        android.widget.LinearLayout header = new android.widget.LinearLayout(this);
        tableHeader=header;
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        header.setPadding(dp(12),dp(5),dp(8),dp(5));
        header.setBackgroundColor(0xff1e1814);
        android.widget.TextView title = new android.widget.TextView(this);
        tableBrand=title;
        title.setText("BRASEIRO NUMENERA");
        title.setTextColor(0xffd6ab52);
        title.setTextSize(19);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        header.addView(title,new android.widget.LinearLayout.LayoutParams(0,-2,1));
        android.widget.Button volume = control("♫",0xff3a2f27,()->navigateTable("Áudio"));
        volume.setContentDescription("Abrir controles de áudio");
        header.addView(volume,dp(48),dp(44));
        header.addView(control("PARAR",0xff962d28,()->web.evaluateJavascript("window.stopTableAudio && stopTableAudio()",null)),dp(76),dp(44));
        root.addView(header,-1,dp(54));
        tableNav = new android.widget.HorizontalScrollView(this);
        tableNav.setHorizontalScrollBarEnabled(false);
        android.widget.LinearLayout row = new android.widget.LinearLayout(this);
        row.setPadding(dp(4),0,dp(4),0);
        for(String name: SCREENS) {
            android.widget.Button b=control(name,0xff3a2f27,()->navigateTable(name));
            b.setContentDescription("Abrir "+name);
            row.addView(b,-2,dp(48));
            navigation.add(b);
        }
        tableNav.addView(row);
        root.addView(tableNav,-1,dp(50));
        root.addView(web,new android.widget.LinearLayout.LayoutParams(-1,0,1));
        tableStatus = new android.widget.TextView(this);
        tableStatus.setText("Carregando mesa…");
        tableStatus.setTextColor(0xffbbae97);
        tableStatus.setBackgroundColor(0xff120f0d);
        tableStatus.setTextSize(12);
        tableStatus.setMaxLines(2);
        tableStatus.setGravity(android.view.Gravity.CENTER_VERTICAL);
        tableStatus.setPadding(dp(12),0,dp(12),0);
        tableStatus.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(tableStatus,-1,dp(40));
        return root;
    }

    private final class AndroidTable {
        @JavascriptInterface public void palette(String json){
            try{
                JSONArray list=new JSONArray(json);
                if(list.length()!=14)return;
                int[] c=new int[14];
                for(int i=0;i<c.length;i++)c[i]=android.graphics.Color.parseColor(list.getString(i));
                runOnUiThread(()->{
                    navBg=c[0];navPanel=c[2];navGold=c[3];navInk=c[4];
                    tableHeader.setBackgroundColor(c[8]);tableBrand.setTextColor(navGold);
                    tableStatus.setTextColor(c[5]);tableStatus.setBackgroundColor(c[9]);
                    tableNav.setBackgroundColor(navBg);
                    getWindow().setStatusBarColor(c[8]);getWindow().setNavigationBarColor(c[9]);
                });
            }catch(Exception ignored){}
        }

        @JavascriptInterface public void status(String message) {
            runOnUiThread(()->tableStatus.setText(message));
        }
        @JavascriptInterface public void screen(String name, boolean campaign) {
            runOnUiThread(()->{
                for(int i=0;i<navigation.size();i++){
                    android.widget.Button b=navigation.get(i);
                    boolean selected=SCREENS[i].equals(name);
                    b.setEnabled(true); // Explain the campaign requirement instead of leaving dead controls.
                    b.setSelected(selected);
                    b.setTextColor(selected?navBg:navInk);
                    b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(selected?navGold:navPanel));
                    if(selected && !name.equals(tableNav.getTag())){
                        tableNav.setTag(name);
                        tableNav.post(()->tableNav.smoothScrollTo(b.getLeft()-(tableNav.getWidth()-b.getWidth())/2,0));
                    }
                }
            });
        }
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (b != null) {
            pendingExport = b.getString("export");
            pendingMediaKind = b.getString("mediaKind", "scene");
        }
        if(b==null)handleIncomingIntent(getIntent());

        web = new WebView(this);
        web.setBackgroundColor(android.graphics.Color.rgb(13, 23, 30));
        // targetSdk 35 forces edge-to-edge; keep both system bars and IME outside the WebView.
        android.widget.LinearLayout root = buildShell();
        web.addJavascriptInterface(new AndroidTable(), "AndroidTable");
        loadImpactSounds();
        web.addJavascriptInterface(new TableAudio(), "TableAudio");
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets safe = insets.getInsets(
                    android.view.WindowInsets.Type.systemBars()
                    | android.view.WindowInsets.Type.displayCutout()
                    | android.view.WindowInsets.Type.ime());
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return android.view.WindowInsets.CONSUMED;
            });
        }
        setContentView(root);
        root.requestApplyInsets();
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);

        web.addJavascriptInterface(new Object() {
            @JavascriptInterface public void exportJson(String json) {
                runOnUiThread(() -> {
                    pendingExport = json;
                    Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json")
                        .putExtra(Intent.EXTRA_TITLE, "braseiro-cypher-backup.json").addCategory(Intent.CATEGORY_OPENABLE);
                    startActivityForResult(i, REQ_EXPORT_BACKUP);
                });
            }
        }, "AndroidBackup");

        initTts(prefs.getString(PREF_ENGINE, ""));
        web.addJavascriptInterface(new Voice(), "AndroidVoice");
        web.addJavascriptInterface(new AndroidMedia(), "AndroidMedia");
        web.addJavascriptInterface(new AndroidStore(), "AndroidStore");
        parityBridge = new ParityBridge(this, web);

        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
            @Override public void onPageFinished(WebView v,String url){super.onPageFinished(v,url);v.evaluateJavascript("typeof window.openTableScreen === 'function'",result->{if(!"true".equals(result))tableStatus.setText("Falha ao inicializar a mesa. Os dados salvos foram preservados.");});}
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onConsoleMessage(android.webkit.ConsoleMessage msg) {
                if(msg.messageLevel()==android.webkit.ConsoleMessage.MessageLevel.ERROR)android.util.Log.e("NumeneraWeb",msg.message()+" at "+msg.lineNumber());
                return super.onConsoleMessage(msg);
            }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (chooser != null) chooser.onReceiveValue(null);
                chooser = cb;
                try {
                    startActivityForResult(p.createIntent(), REQ_FILE_CHOOSER);
                    return true;
                } catch (Exception ex) {
                    chooser = null;
                    cb.onReceiveValue(null);
                    return true;
                }
            }
        });
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("export", pendingExport);
        b.putString("mediaKind", pendingMediaKind);
    }

    @Override protected void onActivityResult(int r, int result, Intent data) {
        super.onActivityResult(r, result, data);
        if(r>=PICK_AUDIO && r<PICK_AUDIO+CHANNELS.length){
            if(result==RESULT_OK && data!=null && data.getData()!=null){
                int i=r-PICK_AUDIO;
                Uri uri=data.getData();
                try {
                    getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    String name="Faixa selecionada";
                    try(android.database.Cursor cursor=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){
                        if(cursor!=null && cursor.moveToFirst())name=cursor.getString(0);
                    }
                    stopTrack(i);
                    prefs.edit().putString("audio-uri-"+i,uri.toString()).putString("audio-name-"+i,name).apply();
                    web.evaluateJavascript("render()",null);
                } catch(Exception error){tableStatus.setText("Não foi possível manter acesso à faixa.");}
            }
            return;
        }
        if (r == REQ_FILE_CHOOSER && chooser != null) {
            chooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
            chooser = null;
        } else if (r == REQ_EXPORT_BACKUP) {
            if (result == RESULT_OK && data != null && pendingExport != null) {
                try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                    if (out == null) throw new IllegalStateException("Sem destino");
                    out.write(pendingExport.getBytes(StandardCharsets.UTF_8));
                    new AlertDialog.Builder(this).setMessage("Backup exportado.").setPositiveButton("OK", null).show();
                } catch (Exception ex) {
                    new AlertDialog.Builder(this).setMessage("Falha ao exportar: " + ex.getMessage()).setPositiveButton("OK", null).show();
                }
            }
            pendingExport = null;
        } else if (r == REQ_IMPORT_MEDIA) {
            if (result == RESULT_OK && data != null && data.getData() != null) {
                try {
                    JSONObject obj = ingestImageUri(data.getData());
                    final String js = "window.onAndroidMediaImported&&window.onAndroidMediaImported(" + JSONObject.quote(pendingMediaKind) + "," + JSONObject.quote(obj.toString()) + ")";
                    if (web != null) web.evaluateJavascript(js, null);
                } catch (Exception ex) {
                    new AlertDialog.Builder(this).setMessage("Falha ao importar imagem: " + ex.getMessage()).setPositiveButton("OK", null).show();
                }
            }
        }
    }
}
