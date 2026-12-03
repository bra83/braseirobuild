package br.com.tutorclinico;

import static org.junit.Assert.*;
import android.database.sqlite.SQLiteDatabase;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.util.HashMap;
import java.util.Map;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class EcoPrivateLibraryTest {
    @Test public void knownConceptUsesTranslationsNotGenericWords() {
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            db.execSQL("CREATE TABLE vocabulario_pt(conceito TEXT,variante TEXT)");
            db.execSQL("INSERT INTO vocabulario_pt VALUES ('mecanismos de defesa','defense mechanisms')");
            assertEquals("\"defense mechanisms\"",EcoPrivateLibrary.expression(db,"Como analisar os mecanismos de defesa na vida cotidiana?"));
            assertEquals("",EcoPrivateLibrary.expression(db,"como que"));
            assertEquals("\"palavra\"",EcoPrivateLibrary.expression(db,"palavra"));
        }
    }
    @Test public void authorCatalogNeverConfusesResearchAboutAuthorWithAuthorship() {
        assertEquals(16,EcoPrivateLibraryCatalog.filesFor("Freud").size());
        assertEquals(1,EcoPrivateLibraryCatalog.filesFor("Anna Freud").size());
        assertFalse(EcoPrivateLibraryCatalog.filesFor("Winnicott").contains("Xie_Yan_Peng_2023_Winnicott.pdf"));
        assertTrue(EcoPrivateLibraryCatalog.filesFor("Bateman").contains("Fonagy_MBT chapter for Kaplan and Sadock complete 071015.pdf"));
        assertTrue(EcoPrivateLibraryCatalog.filesFor("Kohut").isEmpty());
        assertTrue(EcoPrivateLibraryCatalog.filesFor("Mitchell").isEmpty());
        assertTrue(EcoPrivateLibraryCatalog.filesFor("Kernberg").isEmpty());
    }
    @Test public void authorFilterPrecedesRanking() throws Exception {
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            db.execSQL("CREATE TABLE fontes(id TEXT PRIMARY KEY,arquivo TEXT,paginas INTEGER,idioma TEXT)");
            db.execSQL("CREATE TABLE vocabulario_pt(conceito TEXT,variante TEXT)");
            db.execSQL("INSERT INTO vocabulario_pt VALUES ('transferência','transference')");
            db.execSQL("CREATE VIRTUAL TABLE busca USING fts4(id,pagina,arquivo,texto,notindexed=id,notindexed=pagina,notindexed=arquivo,tokenize=unicode61)");
            String[] files={"Klein_Origins_Transference.pdf","Winnicott-1953-Objetos-transicionais.pdf"};
            for(int i=0;i<files.length;i++){
                db.execSQL("INSERT INTO fontes VALUES (?,?,?,?)",new Object[]{"f"+i,files[i],1,"eng"});
                db.execSQL("INSERT INTO busca VALUES (?,?,?,?)",new Object[]{"f"+i,1,files[i],"A synthetic example of transference and the relationship."});
            }
            JSONArray hits=EcoPrivateLibrary.searchDatabase(db,"transferência","Klein");
            assertEquals(1,hits.length());
            assertEquals(files[0],hits.getJSONObject(0).getString("arquivo"));
            assertEquals("Melanie Klein",hits.getJSONObject(0).getString("autoria"));
            assertEquals(0,EcoPrivateLibrary.searchDatabase(db,"transferência","Kohut").length());
        }
    }
    @Test public void prolificSourceDoesNotEvictOtherSources() throws Exception {
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            db.execSQL("CREATE TABLE fontes(id TEXT PRIMARY KEY,arquivo TEXT,paginas INTEGER,idioma TEXT)");
            db.execSQL("CREATE TABLE vocabulario_pt(conceito TEXT,variante TEXT)");
            db.execSQL("INSERT INTO vocabulario_pt VALUES ('mentalização','mentalization')");
            db.execSQL("CREATE VIRTUAL TABLE busca USING fts4(id,pagina,arquivo,texto,notindexed=id,notindexed=pagina,notindexed=arquivo,tokenize=unicode61)");
            for(int i=0;i<9;i++){
                String key="fonte-"+i, name=key+".pdf";
                int pages=i==0?170:4;
                db.execSQL("INSERT INTO fontes VALUES (?,?,?,?)",new Object[]{key,name,pages,"eng"});
                for(int page=1;page<=pages;page++){
                    String body=i==0?"mentalization mentalization mentalization mentalization mentalization. A synthetic example of a text about reflection.":"A synthetic example of mentalization in human relationships and reflection.";
                    db.execSQL("INSERT INTO busca VALUES (?,?,?,?)",new Object[]{key,page,name,body});
                }
            }
            JSONArray hits=EcoPrivateLibrary.searchDatabase(db,"mentalização");
            assertEquals(24,hits.length());
            Map<String,Integer> counts=new HashMap<>();
            for(int i=0;i<hits.length();i++){
                JSONObject hit=hits.getJSONObject(i);String key=hit.getString("sha256");
                counts.put(key,counts.getOrDefault(key,0)+1);
                assertTrue(hit.getDouble("score")>0);
                assertTrue(hit.getInt("pagina_pdf")>0);
            }
            assertTrue(counts.size()>=8);
            for(int n:counts.values())assertTrue(n<=3);
        }
    }
}
