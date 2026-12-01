package com.braseiro.dnd5e;

import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import static org.junit.Assert.*;

/** The actual collapsed-session controls must expose every state that prevents play. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
public final class MasterPendingVisibilityRobolectricTest {
    private static void set(MainActivity a,String name,Object value)throws Exception{
        Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);f.set(a,value);
    }
    private static Method method(String name,Class<?>...args)throws Exception{
        Method m=MainActivity.class.getDeclaredMethod(name,args);m.setAccessible(true);return m;
    }
    private static Button find(View view,String text){
        if(view instanceof Button&&((Button)view).getText().toString().contains(text))return (Button)view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
            Button b=find(((ViewGroup)view).getChildAt(i),text);if(b!=null)return b;
        }
        return null;
    }
    @Test public void collapsedDrawerShowsMandatoryAndFailedActionControls()throws Exception{
        MainActivity a=Robolectric.buildActivity(MainActivity.class).get();
        SharedPreferences prefs=a.getSharedPreferences("qa-pending-controls-"+System.nanoTime(),0);
        set(a,"prefs",prefs);set(a,"aiBusy",false);set(a,"strixhavenDrawerExpanded",false);
        set(a,"lastNarration","Wilem, você observa as ervas na clareira.");
        Method build=method("buildStrixhavenNarrationDrawer",StrixhavenAdventureProfile.class);
        Method required=method("hasBlockingMasterTest");
        try{
            set(a,"pendingTest",new JSONObject().put("required",false));
            assertFalse((Boolean)required.invoke(a));
            LinearLayout optional=(LinearLayout)build.invoke(a,new Object[]{null});
            assertNull(find(optional,"RESOLVER TESTE PENDENTE"));
            set(a,"pendingTest",new JSONObject().put("required",true).put("ability","Sabedoria").put("dc",12));
            prefs.edit().putBoolean("run188_gemini_failed_pending",true).commit();
            assertTrue((Boolean)required.invoke(a));
            LinearLayout blocked=(LinearLayout)build.invoke(a,new Object[]{null});
            Button roll=find(blocked,"RESOLVER TESTE PENDENTE");
            Button recover=find(blocked,"AÇÃO PENDENTE");
            assertNotNull(roll);assertTrue(roll.isEnabled());
            assertNotNull(recover);assertTrue(recover.isEnabled());
            set(a,"pendingTest",new JSONObject());
            prefs.edit().remove("run188_gemini_failed_pending").commit();
            LinearLayout ready=(LinearLayout)build.invoke(a,new Object[]{null});
            assertNull(find(ready,"RESOLVER TESTE PENDENTE"));assertNull(find(ready,"AÇÃO PENDENTE"));
        }finally{a.finish();}
    }
    @Test public void consultativeRetryRestoresTheOriginalNarrativeContext()throws Exception{
        MainActivity a=Robolectric.buildActivity(MainActivity.class).get();
        set(a,"prefs",a.getSharedPreferences("qa-blue-retry-"+System.nanoTime(),0));
        set(a,"lastPrompt","Wilem: Colho ervas.");set(a,"lastAiMode","Narrador");
        try{
            method("beginMasterSideQuery",String.class).invoke(a,"Posso colher mais?");
            set(a,"lastPrompt","consulta temporária");
            method("restoreAfterMasterSideQuery").invoke(a);
            Field field=MainActivity.class.getDeclaredField("lastPrompt");field.setAccessible(true);
            assertEquals("Wilem: Colho ervas.",field.get(a));
            Field active=MainActivity.class.getDeclaredField("masterSideQueryActive");active.setAccessible(true);
            assertFalse((Boolean)active.get(a));
        }finally{a.finish();}
    }
}
