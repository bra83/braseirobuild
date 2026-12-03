package br.com.tutorclinico;

import android.content.Context;
import android.net.Uri;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Private bibliographic data only. No clinical database, network or persistent query history. */
final class EcoPrivateLibrary {
    private static final String ENTRY = "eco_biblioteca_android.sqlite";
    static final String SHA256 = "779c22f4c40af8b8dea49070830097e9536fb333078eb8bf2384eaceed7ae56c";
    static final long BYTES = 90914816L;
    static final int PAGES = 16365, SOURCES = 76;
    private static File file(Context c) { return new File(c.getNoBackupFilesDir(), ENTRY); }
    static boolean installed(Context c) { File f=file(c);return f.isFile()&&f.length()==BYTES; }
    private static SQLiteDatabase open(File f) {
        return SQLiteDatabase.openDatabase(f.getAbsolutePath(), null,
            SQLiteDatabase.OPEN_READONLY | SQLiteDatabase.NO_LOCALIZED_COLLATORS);
    }
    private static long count(SQLiteDatabase d,String table) {
        try(Cursor cur=d.rawQuery("SELECT count(*) FROM "+table,null)){if(!cur.moveToFirst())throw new IllegalStateException();return cur.getLong(0);}
    }
    static synchronized void install(Context c,Uri uri,BooleanSupplier active) throws Exception {
        File dest=file(c),tmp=File.createTempFile("eco-biblioteca-", ".tmp", c.getNoBackupFilesDir());
        try {
            MessageDigest sha=MessageDigest.getInstance("SHA-256");
            long n=0;
            try(InputStream in=c.getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException("Arquivo indisponível");
                try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(in));FileOutputStream out=new FileOutputStream(tmp)){
                    ZipEntry e=zip.getNextEntry();
                    if(e==null||e.isDirectory()||!ENTRY.equals(e.getName()))throw new IOException("Pacote bibliográfico incompatível");
                    byte[] b=new byte[65536];int r;
                    while((r=zip.read(b))!=-1){
                        if(!active.getAsBoolean())throw new IOException("Importação cancelada");
                        n+=r;if(n>BYTES)throw new IOException("Tamanho inválido");
                        out.write(b,0,r);sha.update(b,0,r);
                    }
                    zip.closeEntry();if(zip.getNextEntry()!=null)throw new IOException("Pacote contém entradas inesperadas");
                    out.getFD().sync();
                }
            }
            StringBuilder hex=new StringBuilder();
            for(byte b:sha.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
            if(n!=BYTES||!SHA256.equals(hex.toString()))throw new IOException("SHA-256 divergente; biblioteca anterior preservada");
            try(SQLiteDatabase db=open(tmp)){
                try(Cursor cur=db.rawQuery("PRAGMA quick_check",null)){
                    if(!cur.moveToFirst()||!"ok".equals(cur.getString(0))||cur.moveToNext())throw new IOException("Banco inválido");
                }
                if(db.getVersion()!=3||count(db,"fontes")!=SOURCES||count(db,"busca")!=PAGES)throw new IOException("Inventário inválido");
            }
            if(!active.getAsBoolean())throw new IOException("Importação cancelada");
            Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{if(tmp.exists())tmp.delete();}
    }
    static String fold(String s){
        return Normalizer.normalize(s.toLowerCase(Locale.ROOT),Normalizer.Form.NFD).replaceAll("\\p{M}+","").trim();
    }
    private static String quoted(String s){return "\""+s.replace("\"","\"\"")+"\"";}
    static String expression(SQLiteDatabase db,String query){
        String q=fold(query).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();
        if(q.isEmpty())return "";
        LinkedHashSet<String> terms=new LinkedHashSet<>();
        try(Cursor cur=db.rawQuery("SELECT conceito,variante FROM vocabulario_pt ORDER BY conceito,variante",null)){
            while(cur.moveToNext()){
                String key=fold(cur.getString(0));
                if((" "+q+" ").contains(" "+key+" "))terms.add(cur.getString(1));
            }
        }
        Set<String> stop=new HashSet<>(Arrays.asList("para","como","sobre","este","essa","isso","qual","quais","uma","das","dos","com","sem","por","que","the","and","with","meu","minha","mais","muito","quando","porque","tambem","estou","sinto","tenho","falar"));
        // Prefer the controlled multilingual concepts when recognized; generic words otherwise drown them out.
        if(terms.isEmpty())for(String token:q.split(" +"))if(token.length()>=4&&!stop.contains(token)&&terms.size()<24)terms.add(token);
        return String.join(" OR ",terms.stream().limit(24).map(EcoPrivateLibrary::quoted).collect(java.util.stream.Collectors.toList()));
    }
    static double score(byte[] bytes){
        ByteBuffer b=ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder());
        if(b.remaining()<8)return 0;
        int phrases=b.getInt(),cols=b.getInt();double sum=0;
        if(phrases<1||cols!=4||b.remaining()!=phrases*cols*12)return 0;
        for(int i=0;i<phrases;i++)for(int j=0;j<cols;j++){
            int local=b.getInt(),global=b.getInt(),docs=b.getInt();
            if(j==3&&local>0)sum+=Math.log1p(local)*Math.log1p((double)PAGES/Math.max(1,docs));
        }
        return sum;
    }
    // Restrict mixed journal pages to the actual article rather than attributing
    // the adjacent WHO editorial to the PDM authors.
    static int sourceStart(String file,int page,String text){
        if("Lingiardi_Psychodynamic_diagnostic_manual_2025.pdf".equals(file)&&page==1){
            int i=text.indexOf("The Psychodynamic Diagnostic Manual, 3rd edition");
            return i<0?text.length():i;
        }
        return 0;
    }
    static String contiguousExcerpt(String file,int page,String text,String offsets){
        if(text==null||offsets==null)return "";
        int lower=sourceStart(file,page,text);
        if(lower>=text.length())return "";
        byte[] bytes=text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        String[] parts=offsets.trim().split("\\s+");
        for(int i=0;i+3<parts.length;i+=4){
            try{
                int col=Integer.parseInt(parts[i]),pos=Integer.parseInt(parts[i+2]),len=Integer.parseInt(parts[i+3]);
                if(col!=3||pos<0||len<=0||pos>bytes.length-len)continue;
                if((bytes[pos]&0xC0)==0x80)continue;
                int hit=new String(bytes,0,pos,java.nio.charset.StandardCharsets.UTF_8).length();
                int endHit=new String(bytes,0,pos+len,java.nio.charset.StandardCharsets.UTF_8).length();
                if(hit<lower||endHit>text.length()||endHit-hit>700)continue;
                int start=Math.max(lower,hit-220),end=Math.min(text.length(),start+850);
                if(end<endHit){start=Math.max(lower,endHit-850);end=Math.min(text.length(),start+850);}
                if(start>lower&&Character.isLowSurrogate(text.charAt(start)))start++;
                if(end<text.length()&&Character.isLowSurrogate(text.charAt(end)))end--;
                // Trim at a whitespace boundary when available; do not remove matched text.
                if(start>lower)for(int j=start;j<Math.min(hit,start+45);j++)if(Character.isWhitespace(text.charAt(j))){start=j+1;break;}
                if(end<text.length())for(int j=end-1;j>=Math.max(endHit,end-45);j--)if(Character.isWhitespace(text.charAt(j))){end=j;break;}
                if(start<=hit&&end>=endHit)return text.substring(start,end).trim();
            }catch(NumberFormatException ignored){}
        }
        return "";
    }
    // A stored citation must still resolve to the same authenticated PDF and page.
    // FTS snippets can include ellipses; verify each retained literal fragment in order.
    static boolean citationMatches(String page,String snippet){
        if(page==null||snippet==null||snippet.trim().length()<30||snippet.length()>1200)return false;
        if(page.contains(snippet))return true;
        int at=0,chars=0;
        for(String part:snippet.split(" … ",-1)){
            if(part.isEmpty())continue;
            int found=page.indexOf(part,at);if(found<0)return false;
            chars+=part.trim().length();at=found+part.length();
        }
        return chars>=30;
    }
    static boolean verify(Context c,String ref,String title,String author,String quote)throws Exception{
        if(!installed(c))return false;
        try(SQLiteDatabase db=open(file(c))){return verifyDatabase(db,ref,title,author,quote);}
    }
    static boolean verifyDatabase(SQLiteDatabase db,String ref,String title,String author,String quote){
        if(ref==null||ref.length()>600||title==null||author==null)return false;
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("^(.+) · página PDF ([1-9][0-9]{0,5}) · SHA-256 ([a-f0-9]{64})$").matcher(ref);
        if(!m.matches())return false;
        EcoPrivateLibraryCatalog.Source meta=EcoPrivateLibraryCatalog.source(m.group(1));
        if(meta==null||!title.equals(meta.title)||!author.equals(meta.authors))return false;
        try(Cursor cur=db.rawQuery("SELECT texto FROM busca WHERE id=? AND arquivo=? AND CAST(pagina AS INTEGER)=CAST(? AS INTEGER)",new String[]{m.group(3),m.group(1),m.group(2)})){
            if(!cur.moveToFirst())return false;
            String full=cur.getString(0);int start=sourceStart(m.group(1),Integer.parseInt(m.group(2)),full);
            return citationMatches(full.substring(start),quote)&&!cur.moveToNext();
        }
    }
    static JSONArray search(Context c,String query)throws Exception{return search(c,query,"");}
    static JSONArray search(Context c,String query,String author)throws Exception{
        JSONArray out=new JSONArray();
        if(!installed(c)||query==null||query.length()>500||query.trim().isEmpty())return out;
        try(SQLiteDatabase db=open(file(c))){return searchDatabase(db,query,author);}
    }
    // Separate the DB query from filesystem access for regression tests with a synthetic corpus.
    static JSONArray searchDatabase(SQLiteDatabase db,String query)throws Exception{return searchDatabase(db,query,"");}
    static JSONArray searchDatabase(SQLiteDatabase db,String query,String author)throws Exception{
        JSONArray out=new JSONArray();
        if(query==null||query.length()>500||query.trim().isEmpty())return out;
            String expr=expression(db,query);if(expr.isEmpty())return out;
            Map<String,List<JSONObject>> perSource=new HashMap<>();
            Comparator<JSONObject> order=Comparator.<JSONObject>comparingDouble(x->x.optDouble("score")).reversed().thenComparing(x->x.optString("arquivo")).thenComparingInt(x->x.optInt("pagina_pdf"));
            List<String> args=new ArrayList<>();args.add(expr);
            String sql="SELECT b.arquivo,b.id,b.pagina,f.idioma,b.texto,matchinfo(busca,'pcx'),offsets(busca) FROM busca b JOIN fontes f ON b.id=f.id WHERE busca MATCH ?";
            if(author==null||author.length()>80)return out;
            if(!author.isEmpty()){
                List<String> files=EcoPrivateLibraryCatalog.filesFor(author);
                if(files.isEmpty())return out;
                sql+=" AND b.arquivo IN ("+String.join(",",Collections.nCopies(files.size(),"?"))+")";args.addAll(files);
            }
            try(Cursor cur=db.rawQuery(sql,args.toArray(new String[0]))){
                while(cur.moveToNext()){
                    String s=contiguousExcerpt(cur.getString(0),cur.getInt(2),cur.getString(4),cur.getString(6));if(s.trim().length()<30||s.length()>1200)continue;
                    JSONObject x=new JSONObject().put("arquivo",cur.getString(0)).put("sha256",cur.getString(1)).put("pagina_pdf",cur.getInt(2)).put("idioma",cur.getString(3)).put("trecho_original",s).put("score",score(cur.getBlob(5)));
                    EcoPrivateLibraryCatalog.Source meta=EcoPrivateLibraryCatalog.source(cur.getString(0));
                    if(meta!=null)x.put("titulo_pt",meta.title).put("autoria",meta.authors).put("autores_catalogo",meta.keys);
                    if(x.optDouble("score")<=0)continue;
                    List<JSONObject> best=perSource.computeIfAbsent(x.getString("sha256"),k->new ArrayList<>());
                    best.add(x);best.sort(order);if(best.size()>3)best.remove(best.size()-1);
                }
            }
            List<JSONObject> rows=new ArrayList<>();for(List<JSONObject> best:perSource.values())rows.addAll(best);
            rows.sort(order);
            for(JSONObject row:rows){out.put(row);if(out.length()>=24)break;}
        return out;
    }
}
