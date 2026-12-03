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
    private String activeEnginePkg = "";
    private SharedPreferences prefs;
    private WebView web;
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
        voiceReady = false;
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
        TextToSpeech.OnInitListener listener = status -> {
            if (status == TextToSpeech.SUCCESS && tts != null) {
                int langRes = tts.setLanguage(new Locale("pt", "BR"));
                voiceReady = langRes >= 0 || tts.setLanguage(new Locale("pt")) >= 0;
                String savedVoice = prefs.getString(PREF_VOICE + "_" + activeEnginePkg, "");
                if (!savedVoice.isEmpty()) selectVoiceInternal(savedVoice);
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String utteranceId) { emitTtsEvent("start", utteranceId); }
                    @Override public void onDone(String utteranceId) { emitTtsEvent("done", utteranceId); }
                    @Override public void onError(String utteranceId) { emitTtsEvent("error", utteranceId); }
                });
            }
        };
        tts = pkg.isEmpty() ? new TextToSpeech(this, listener) : new TextToSpeech(this, listener, pkg);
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
                        tts.setVoice(v);
                        return true;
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
            runOnUiThread(() -> {
                if (!voiceReady || tts == null) {
                    Toast.makeText(MainActivity.this, "Voz indisponível. Confira o mecanismo TTS/Kokoro.", Toast.LENGTH_SHORT).show();
                    return;
                }
                tts.setSpeechRate(Math.max(0.6f, Math.min(rate, 1.6f)));
                int mode = append ? TextToSpeech.QUEUE_ADD : TextToSpeech.QUEUE_FLUSH;
                tts.speak(words, mode, null, "mesa-" + System.currentTimeMillis());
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
            prefs.edit().putString(PREF_ENGINE, clean).apply();
            runOnUiThread(() -> initTts(clean));
        }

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
        String id = "media-" + System.currentTimeMillis() + "." + ext;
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
        if (intent == null) return;
        if (Intent.ACTION_SEND.equals(intent.getAction()) && intent.getType() != null && intent.getType().startsWith("image/")) {
            Uri uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (uri != null) {
                try {
                    JSONObject obj = ingestImageUri(uri);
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

    @Override protected void onPause() { super.onPause(); if (tts != null) tts.stop(); }
    @Override protected void onDestroy() { if (tts != null) { tts.stop(); tts.shutdown(); } super.onDestroy(); }
    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); setIntent(intent); handleIncomingIntent(intent); }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (b != null) {
            pendingExport = b.getString("export");
            pendingMediaKind = b.getString("mediaKind", "scene");
        }
        handleIncomingIntent(getIntent());

        web = new WebView(this);
        web.setBackgroundColor(android.graphics.Color.rgb(13, 23, 30));
        // targetSdk 35 forces edge-to-edge; keep both system bars and IME outside the WebView.
        android.widget.FrameLayout root = new android.widget.FrameLayout(this);
        root.setBackgroundColor(android.graphics.Color.rgb(13, 23, 30));
        root.addView(web, new android.widget.FrameLayout.LayoutParams(-1, -1));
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

        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
        });
        web.setWebChromeClient(new WebChromeClient() {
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
