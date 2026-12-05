package br.com.tutorclinico;
import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.zip.*;
import org.json.JSONObject;
/** Only accepts fixed models matching the trusted manifest embedded at build time. */
final class EcoOptionalAsr {
 static final String[] NAMES={"encoder.int8.onnx","decoder.int8.onnx","joiner.int8.onnx","tokens.txt"};
 static boolean known(String id){return "parakeet".equals(id)||"nemotron".equals(id)||"nemotron-ptbr".equals(id)||"turbo".equals(id);}
 static String[] names(String id){return "turbo".equals(id)?new String[]{"turbo-encoder.int8.onnx","turbo-decoder.int8.onnx","turbo-tokens.txt"}:NAMES;}
 static JSONObject manifest(Context c,String id)throws Exception{
  if(!known(id))throw new IOException("Modelo desconhecido");
  try(InputStream in=c.getAssets().open("asr-optional-manifest.json")){
   byte[] b=new byte[16384];ByteArrayOutputStream out=new ByteArrayOutputStream();int n;
   while((n=in.read(b))!=-1){if(out.size()+n>65536)throw new IOException("Manifesto inválido");out.write(b,0,n);}
   return new JSONObject(out.toString("UTF-8")).getJSONObject(id);
  }
 }
 static File root(Context c,String id){if(!known(id))throw new IllegalArgumentException();return new File(c.getNoBackupFilesDir(),"asr-optional-"+id);}
 static boolean available(Context c,String id){
  try{JSONObject m=manifest(c,id);for(String n:names(id)){File f=new File(root(c,id),n);if(!f.isFile()||f.length()!=m.getJSONObject(n).getLong("size"))return false;}return true;}catch(Exception e){return false;}
 }
 static File verified(Context c,String id)throws Exception{
  JSONObject m=manifest(c,id);File root=root(c,id);
  for(String name:names(id))EcoModelAssets.verifyInstalled(new File(root,name),m.getJSONObject(name).getString("sha256"),()->true);
  return root;
 }
 static void clean(File p){File[] files=p.listFiles();if(files!=null)for(File f:files)f.delete();p.delete();}
 static synchronized String install(Context c,Uri uri,BooleanSupplier active)throws Exception{
  File temp=new File(c.getNoBackupFilesDir(),"asr-stage-"+UUID.randomUUID());
  if(!temp.mkdir())throw new IOException("Sem espaço para modelo");
  try(InputStream input=c.getContentResolver().openInputStream(uri);ZipInputStream z=new ZipInputStream(input)){
   ZipEntry e=z.getNextEntry();
   if(e==null||!"model-id.txt".equals(e.getName()))throw new IOException("Pacote ASR inválido");
   ByteArrayOutputStream ident=new ByteArrayOutputStream();int ch;
   while((ch=z.read())!=-1){if(ident.size()>=32||!active.getAsBoolean())throw new IOException("Pacote inválido");ident.write(ch);}
   String id=ident.toString("UTF-8");JSONObject m=manifest(c,id);File dest=root(c,id);
   if(dest.exists()){verified(c,id);return id;}
   Set<String> names=new HashSet<>(Arrays.asList(names(id)));
   while((e=z.getNextEntry())!=null){
    String name=e.getName();if(e.isDirectory()||!names.remove(name))throw new IOException("Entrada inesperada");
    JSONObject meta=m.getJSONObject(name);long size=meta.getLong("size"),total=0;
    File f=new File(temp,name);
    try(OutputStream out=new FileOutputStream(f)){byte[] buf=new byte[262144];int n;
     while((n=z.read(buf))!=-1){if(!active.getAsBoolean()||(total+=n)>size)throw new IOException("Modelo inválido ou cancelado");out.write(buf,0,n);}
    }
    if(total!=size)throw new IOException("Modelo incompleto");
    EcoModelAssets.verifyInstalled(f,meta.getString("sha256"),active);
   }
   if(!names.isEmpty()||!active.getAsBoolean()||!temp.renameTo(dest))throw new IOException("Instalação incompleta");
   return id;
  }finally{clean(temp);}
 }
}
