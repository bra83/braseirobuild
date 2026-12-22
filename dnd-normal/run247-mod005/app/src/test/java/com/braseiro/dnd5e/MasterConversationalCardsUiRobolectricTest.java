package com.braseiro.dnd5e;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.SQLiteMode;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;

/** Exercises the actual Android card that caused the A57 screenshots. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public final class MasterConversationalCardsUiRobolectricTest {
    private static void set(MainActivity a,String field,Object value)throws Exception{
        Field f=MainActivity.class.getDeclaredField(field);f.setAccessible(true);f.set(a,value);
    }
    private static Method method(String name,Class<?>...args)throws Exception{
        Method m=MainActivity.class.getDeclaredMethod(name,args);m.setAccessible(true);return m;
    }
    private static String texts(View v){
        StringBuilder all=new StringBuilder();
        if(v instanceof TextView)all.append(((TextView)v).getText()).append('\n');
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)all.append(texts(((ViewGroup)v).getChildAt(i)));
        return all.toString();
    }
    private static Button find(View v,String label){
        if(v instanceof Button&&((Button)v).getText().toString().equals(label))return (Button)v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
            Button found=find(((ViewGroup)v).getChildAt(i),label);if(found!=null)return found;
        }
        return null;
    }
    @Test public void actualRosterStartsWithNamesAndMenuPersistsWithoutChangingSheets()throws Exception{
        MainActivity a=Robolectric.buildActivity(MainActivity.class).get();
        String filename="qa-mesa-"+System.nanoTime()+".db";AppDb db=new AppDb(a,filename);
        SharedPreferences prefs=a.getSharedPreferences(filename,0);
        try{
            db.setActiveMapProfile("dnd");set(a,"db",db);set(a,"partyDirector",new PartyDirector(db));set(a,"prefs",prefs);
            long id=db.addCharacter("Auri","Elfa","Druida",3,24,24,15,8,14,14,10,17,12,true,"");
            db.addCharacter("Wilem","Anão","Bárbaro",3,32,32,13,17,13,14,8,13,10,true,"");
            LinearLayout root=new LinearLayout(a);root.setOrientation(LinearLayout.VERTICAL);a.setContentView(root);
            Method render=method("addMasterTableOverview",LinearLayout.class);
            render.invoke(a,root);
            String compact=texts(root);assertTrue(compact,compact.contains("Auri")&&compact.contains("Wilem"));
            assertFalse(compact,compact.toLowerCase(java.util.Locale.ROOT).contains("o que os companheiros acham"));
            assertFalse(compact,compact.contains("PV 24/24"));assertFalse(compact,compact.contains("SAB 17"));
            Button selector=find(root,"Só nomes ▾");assertNotNull(selector);
            String sheet=db.getCharacter(id).toString();
            assertTrue(selector.performClick());AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(dialog);assertTrue(dialog.isShowing());ListView list=dialog.getListView();assertNotNull(list);
            list.performItemClick(list.getChildAt(1),1,list.getAdapter().getItemId(1));
            assertEquals(1,prefs.getInt("master_party_display_dnd",-1));assertTrue(texts(root).contains("PV 24/24"));
            assertFalse(texts(root).contains("SAB 17"));
            root.removeAllViews();render.invoke(a,root);assertNotNull(find(root,"Resumo ▾"));
            prefs.edit().putInt("master_party_display_dnd",2).commit();root.removeAllViews();render.invoke(a,root);
            assertTrue(texts(root).contains("SAB 17"));assertEquals(sheet,db.getCharacter(id).toString());
        }finally{db.close();a.deleteDatabase(filename);a.finish();}
    }
    @Test public void actualBlueHistoryNeverRendersOldPromptAndShowsLatestRealAnswer()throws Exception{
        MainActivity a=Robolectric.buildActivity(MainActivity.class).get();
        String filename="qa-blue-"+System.nanoTime()+".db";AppDb db=new AppDb(a,filename);
        try{
            db.setActiveMapProfile("dnd");set(a,"db",db);set(a,"prefs",a.getSharedPreferences(filename,0));
            set(a,"lastMasterSupport",new JSONObject().put("conversation_history",new JSONArray()
                .put(new JSONObject().put("question","Qual perícia se aplica?").put("answer","Considere Percepção.").put("actionable",false))
                .put(new JSONObject().put("question","O QUE OS COMPANHEIROS ACHAM? Consulte somente personagens presentes e suas informações reveladas. RUN189 — COMPANHEIROS COM AGÊNCIA").put("answer","Hipóteses de ausentes."))
                .put(new JSONObject().put("question","Que horas são?").put("answer","É manhã.").put("actionable",false))));
            LinearLayout root=new LinearLayout(a);
            Method render=method("addMasterConversationHistory",LinearLayout.class,int.class,boolean.class);
            render.invoke(a,root,0xff60c8e6,true);
            String latest=texts(root);assertTrue(latest,latest.contains("É manhã."));assertFalse(latest,latest.contains("RUN189"));
            assertFalse(latest,latest.contains("Considere Percepção."));
            root.removeAllViews();render.invoke(a,root,0xff60c8e6,false);
            String full=texts(root);assertTrue(full,full.contains("Considere Percepção.")&&full.contains("É manhã."));
            assertFalse(full,full.contains("RUN189"));assertFalse(full,full.contains("Hipóteses de ausentes."));
        }finally{db.close();a.deleteDatabase(filename);a.finish();}
    }
}
