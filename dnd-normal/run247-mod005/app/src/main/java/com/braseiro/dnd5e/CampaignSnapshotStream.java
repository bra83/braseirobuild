package com.braseiro.dnd5e;

import android.util.AtomicFile;
import android.util.JsonReader;
import android.util.JsonToken;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import org.json.*;

/** A single campaign graph. Never stringify the campaign, its escaped copy and
 * the outer envelope simultaneously. Retain the old canonical BACKUP21 digest. */
final class CampaignSnapshotStream {
    private CampaignSnapshotStream(){}
    private static final OutputStream DISCARD=new OutputStream(){
        public void write(int b){}
        public void write(byte[] b,int off,int len){}
    };
    static String digest(JSONObject backup,boolean omitSeal)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        Writer out=new BufferedWriter(new OutputStreamWriter(new DigestOutputStream(DISCARD,md),StandardCharsets.UTF_8));
        write(out,backup,omitSeal);
        out.flush();
        return hex(md.digest());
    }
    private static String hex(byte[] data){
        StringBuilder b=new StringBuilder();
        for(byte v:data)b.append(String.format(Locale.US,"%02x",v&255));
        return b.toString();
    }
    private static void write(Writer w,Object x,boolean omitSeal)throws Exception{
        if(x instanceof JSONObject){
            JSONObject o=(JSONObject)x;
            ArrayList<String> keys=new ArrayList<>();
            Iterator<String> it=o.keys();
            while(it.hasNext()){
                String k=it.next();
                if(!omitSeal||!Backup21IntegrityEnvelope.KEY.equals(k))keys.add(k);
            }
            Collections.sort(keys);
            w.write('{');
            boolean first=true;
            for(String k:keys){
                if(!first)w.write(',');
                first=false;
                quoted(w,k);w.write(':');write(w,o.opt(k),false);
            }
            w.write('}');
        }else if(x instanceof JSONArray){
            JSONArray a=(JSONArray)x;
            w.write('[');
            for(int i=0;i<a.length();i++){if(i>0)w.write(',');write(w,a.opt(i),false);}
            w.write(']');
        }else if(x instanceof String)quoted(w,(String)x);
        else if(x instanceof Number && !(x instanceof Integer || x instanceof Long)){
            // Match new JSONObject(root.toString()) for Android and desktop org.json.
            Object normalized=new JSONArray(new JSONArray().put(x).toString()).get(0);
            w.write(CanonicalJson.stringify(normalized));
        }else w.write(CanonicalJson.stringify(x));
    }
    private static void quoted(Writer w,String s)throws IOException{
        w.write('"');
        int start=0;
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i);
            if(c>=32&&c!='\\'&&c!='"')continue;
            if(i>start)w.write(s,start,i-start);
            switch(c){
                case '\\':w.write("\\\\");break;
                case '"':w.write("\\\"");break;
                case '\n':w.write("\\n");break;
                case '\r':w.write("\\r");break;
                case '\t':w.write("\\t");break;
                case '\b':w.write("\\b");break;
                case '\f':w.write("\\f");break;
                default:w.write(String.format(Locale.US,"\\u%04x",(int)c));
            }
            start=i+1;
        }
        if(start<s.length())w.write(s,start,s.length()-start);
        w.write('"');
    }
    static void save(File file,JSONObject backup,String reason)throws Exception{
        File dir=file.getParentFile();
        if(dir!=null&&!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Pasta de segurança indisponível.");
        JSONObject env=new JSONObject().put("format","braseiro-safe-snapshot").put("format_version",2)
            .put("created_at",System.currentTimeMillis()).put("app_version",BuildConfig.VERSION_NAME)
            .put("reason",reason==null?"Snapshot manual":reason)
            .put("payload_sha256",digest(backup,false)).put("backup",backup);
        AtomicFile atomic=new AtomicFile(file);
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        FileOutputStream stream=atomic.startWrite();
        boolean done=false;
        try{
            Writer out=new BufferedWriter(new OutputStreamWriter(new DigestOutputStream(stream,md),StandardCharsets.UTF_8));
            write(out,env,false);out.flush();stream.getFD().sync();
            atomic.finishWrite(stream);done=true;
        }finally{if(!done)atomic.failWrite(stream);}
        // Verify exact bytes on disk without retaining a second object graph.
        if(!MessageDigest.isEqual(md.digest(),diskDigest(file)))throw new IOException("Gravação do snapshot incompleta.");
    }
    static byte[] diskDigest(File file)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream input=new FileInputStream(file)){
            byte[] buf=new byte[32768];int n;
            while((n=input.read(buf))!=-1)md.update(buf,0,n);
        }
        return md.digest();
    }
    static JSONObject read(File file)throws Exception{
        try(JsonReader reader=new JsonReader(new BufferedReader(new InputStreamReader(new FileInputStream(file),StandardCharsets.UTF_8)))){
            JSONObject env=(JSONObject)readValue(reader,0);
            if(reader.peek()!=JsonToken.END_DOCUMENT)throw new IOException("Dados após o fim do snapshot.");
            return env;
        }
    }
    private static Object readValue(JsonReader r,int depth)throws Exception{
        if(depth>256)throw new IOException("Snapshot excede a profundidade suportada.");
        switch(r.peek()){
            case BEGIN_OBJECT:
                r.beginObject();JSONObject o=new JSONObject();
                while(r.hasNext()){
                    String k=r.nextName();
                    if(o.has(k))throw new IOException("Campo duplicado no snapshot.");
                    // Old snapshots write the exact signed payload first, then a redundant object.
                    if(depth==0&&"backup".equals(k)&&o.optInt("format_version",1)==1&&!o.optString("payload","").isEmpty()){
                        r.skipValue();continue;
                    }
                    o.put(k,readValue(r,depth+1));
                }
                r.endObject();return o;
            case BEGIN_ARRAY:
                r.beginArray();JSONArray a=new JSONArray();
                while(r.hasNext())a.put(readValue(r,depth+1));
                r.endArray();return a;
            case NULL:r.nextNull();return JSONObject.NULL;
            case STRING:return r.nextString();
            case NUMBER:return new JSONTokener(r.nextString()).nextValue();
            case BOOLEAN:return r.nextBoolean();
            default:throw new IOException("Conteúdo de snapshot inválido.");
        }
    }
}
