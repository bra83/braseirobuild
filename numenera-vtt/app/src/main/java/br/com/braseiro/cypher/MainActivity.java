package br.com.braseiro.cypher;
import android.app.Activity;import android.app.AlertDialog;import android.os.Bundle;import android.content.Intent;import android.webkit.*;import android.net.Uri;import java.nio.charset.StandardCharsets;import java.io.OutputStream;
public final class MainActivity extends Activity {
 private android.speech.tts.TextToSpeech tts;
 private boolean voiceReady;
 private final class Voice {
  @JavascriptInterface public void say(String words,float rate){runOnUiThread(()->{
   if(!voiceReady){android.widget.Toast.makeText(MainActivity.this,"Voz indisponível. Confira o mecanismo TTS do Android.",0).show();return;}
   tts.setSpeechRate(Math.max(.6f,Math.min(rate,1.6f)));
   tts.speak(words,android.speech.tts.TextToSpeech.QUEUE_FLUSH,null,"mesa");
  });}
  @JavascriptInterface public void stop(){runOnUiThread(()->{if(tts!=null)tts.stop();});}
 }
 @Override protected void onPause(){super.onPause();if(tts!=null)tts.stop();}
 @Override protected void onDestroy(){if(tts!=null){tts.stop();tts.shutdown();}super.onDestroy();}
 private WebView web;private ValueCallback<Uri[]> chooser;private String pendingExport;
 @Override public void onCreate(Bundle b){super.onCreate(b);if(b!=null)pendingExport=b.getString("export");web=new WebView(this);setContentView(web);WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(true);s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);web.addJavascriptInterface(new Object(){@JavascriptInterface public void exportJson(String json){runOnUiThread(()->{pendingExport=json;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").putExtra(Intent.EXTRA_TITLE,"braseiro-cypher-backup.json").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,2);});}},"AndroidBackup");tts=new android.speech.tts.TextToSpeech(this,result->{if(result==android.speech.tts.TextToSpeech.SUCCESS && tts!=null)voiceReady=tts.setLanguage(new java.util.Locale("pt","BR"))>=0;});
 web.addJavascriptInterface(new Voice(),"AndroidVoice");web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}});web.setWebChromeClient(new WebChromeClient(){@Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams p){if(chooser!=null)chooser.onReceiveValue(null);chooser=cb;try{startActivityForResult(p.createIntent(),1);return true;}catch(Exception ex){chooser=null;cb.onReceiveValue(null);return true;}}});web.loadUrl("file:///android_asset/index.html");}
 @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("export",pendingExport);}
 @Override protected void onActivityResult(int r,int result,Intent data){super.onActivityResult(r,result,data);if(r==1&&chooser!=null){chooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result,data));chooser=null;}if(r==2){if(result==RESULT_OK&&data!=null&&pendingExport!=null){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IllegalStateException("Sem destino");out.write(pendingExport.getBytes(StandardCharsets.UTF_8));new AlertDialog.Builder(this).setMessage("Backup exportado.").setPositiveButton("OK",null).show();}catch(Exception ex){new AlertDialog.Builder(this).setMessage("Falha ao exportar: "+ex.getMessage()).setPositiveButton("OK",null).show();}}pendingExport=null;}}
}
