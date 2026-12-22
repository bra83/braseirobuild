package com.braseiro.dnd5e;
import android.content.Context;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.SQLiteMode;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public class CampaignSnapshotStreamRobolectricTest {
    @Test public void digestMatchesTheExistingBackup21Algorithm()throws Exception{
        JSONObject nested=new JSONObject().put("a",9.0d).put("t",0.125d).put("x",true).put("y",JSONObject.NULL);
        JSONObject root=new JSONObject().put("ç","Pátio\n\"Luz\" / \\ \t \b \r \f \001 🐾")
            .put("a",new JSONArray().put(nested).put(99999999999L));
        String expected=CanonicalJson.sha256(new JSONObject(root.toString()));
        assertEquals(expected,CampaignSnapshotStream.digest(root,false));
        root.put(Backup21IntegrityEnvelope.KEY,expected);
        assertEquals(expected,CampaignSnapshotStream.digest(root,true));
    }
    @Test public void oldAndNewSnapshotsRestoreSameDataAndDamageIsRejected()throws Exception{
        Context ctx=RuntimeEnvironment.getApplication();
        String name="qa-snapshot-"+System.nanoTime()+".db";
        AppDb db=new AppDb(ctx,name);
        File old=File.createTempFile("legacy-",".json",ctx.getCacheDir());
        File fresh=File.createTempFile("stream-",".json",ctx.getCacheDir());
        try{
            db.setActiveMapProfile("dnd");
            db.addCharacter("Wilem","Anão","Bárbaro",3,32,32,13,17,13,14,8,13,10,true,"");
            CampaignSafetyManager manager=new CampaignSafetyManager(ctx,db);
            JSONObject backup=db.exportAll();
            String payload=backup.toString();
            JSONObject legacy=new JSONObject().put("format","braseiro-safe-snapshot").put("format_version",1)
                .put("payload_sha256",IntegrityHash.sha256(payload)).put("payload",payload).put("backup",backup);
            try(FileOutputStream out=new FileOutputStream(old)){out.write(legacy.toString().getBytes(StandardCharsets.UTF_8));}
            CampaignSnapshotStream.save(fresh,backup,"Teste");
            assertTrue(fresh.length()<old.length());
            Method check=CampaignSafetyManager.class.getDeclaredMethod("readAndValidate",File.class);
            check.setAccessible(true);
            for(File file:new File[]{old,fresh}){
                JSONObject read=(JSONObject)check.invoke(manager,file);
                assertEquals(backup.getString(Backup21IntegrityEnvelope.KEY),read.getJSONObject("backup").getString(Backup21IntegrityEnvelope.KEY));
                assertEquals("Wilem",read.getJSONObject("backup").getJSONArray("characters").getJSONObject(0).getString("name"));
            }
            try(RandomAccessFile file=new RandomAccessFile(fresh,"rw")){file.setLength(fresh.length()/2);}
            try{check.invoke(manager,fresh);fail("truncated snapshot accepted");}catch(InvocationTargetException expected){assertNotNull(expected.getCause());}
        }finally{fresh.delete();old.delete();db.close();ctx.deleteDatabase(name);}
    }
}
