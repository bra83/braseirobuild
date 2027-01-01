package com.braseiro.dnd5e;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.widget.*;
import java.util.*;
import org.json.*;

final class CastVoiceMenu {
    static void mount(Activity a,LinearLayout box,AppDb db,SharedPreferences prefs){
        CheckBox multi=new CheckBox(a);
        multi.setTag(DialogueVoice.MULTI);multi.setText("Múltiplas vozes no Gemini");
        multi.setChecked(prefs.getBoolean(DialogueVoice.MULTI,true)&&prefs.getInt(GeminiTtsPerformance.PREF_CHARACTER_DIFFERENCE,50)>0);
        multi.setOnCheckedChangeListener((b,on)->{
            SharedPreferences.Editor edit=prefs.edit().putBoolean(DialogueVoice.MULTI,on);
            if(on&&prefs.getInt(GeminiTtsPerformance.PREF_CHARACTER_DIFFERENCE,50)==0){
                edit.putInt(GeminiTtsPerformance.PREF_CHARACTER_DIFFERENCE,50);
                for(int i=0;i<box.getChildCount();i++)if(box.getChildAt(i) instanceof SeekBar && box.getChildAt(i).getTag()==DialogueVoice.MULTI)
                    ((SeekBar)box.getChildAt(i)).setProgress(50);
            }
            edit.apply();
        });
        box.addView(multi);
        Button cast=new Button(a);
        cast.setText("Escolher vozes dos heróis e NPCs");
        cast.setOnClickListener(v->{
            cast.setEnabled(false);
            AppExecutors.io().execute(()->{
                try{
                    String world=db.getActiveMapProfile();
                    LinkedHashMap<String,JSONObject> people=new LinkedHashMap<>();
                    for(JSONObject p:db.listCharacters())people.put(DialogueVoice.key(world,p,true),p);
                    JSONArray scene=db.listSceneNpcs(5000);
                    for(int i=0;i<scene.length();i++){
                        JSONObject p=scene.optJSONObject(i);
                        if(p!=null)people.put(DialogueVoice.key(world,p,false),p);
                    }
                    for(JSONObject p:db.queryList("SELECT id,name,stable_id,visual_description,stats_json FROM npc_memory_profiles WHERE world_profile=? ORDER BY name COLLATE NOCASE",new String[]{world}))
                        people.put(DialogueVoice.key(world,p,false),p);
                    a.runOnUiThread(()->{
                        cast.setEnabled(true);
                        if(!a.isFinishing()&&!a.isDestroyed()&&world.equals(db.getActiveMapProfile()))list(a,people,prefs);
                    });
                }catch(Exception error){a.runOnUiThread(()->{cast.setEnabled(true);Toast.makeText(a,"Falha ao carregar as vozes.",Toast.LENGTH_SHORT).show();});}
            });
        });
        box.addView(cast);
    }
    static void list(Activity a,LinkedHashMap<String,JSONObject> people,SharedPreferences prefs){
        List<String> keys=new ArrayList<>(people.keySet());
        if(keys.isEmpty()){Toast.makeText(a,"Nenhum personagem cadastrado.",Toast.LENGTH_SHORT).show();return;}
        String[] labels=new String[keys.size()];
        for(int i=0;i<keys.size();i++){
            String k=keys.get(i);JSONObject p=people.get(k);
            String profile=DialogueVoice.resolve(p,prefs.getString(k+".gender",""),prefs.getString(k+".voice",""),"Automática");
            labels[i]=p.optString("name")+(k.contains(".hero.")?" · Herói":" · NPC")+" · "+profile.replace("F/","Feminina · ").replace("M/","Masculina · ").replace("U/","");
        }
        new AlertDialog.Builder(a).setTitle("Voz de cada personagem").setItems(labels,(d,i)->{
            String k=keys.get(i);
            LinearLayout fields=new LinearLayout(a);fields.setOrientation(LinearLayout.VERTICAL);
            String[] codes={"","F","M","U"};
            Spinner gender=spinner(a,fields,new String[]{"Usar a ficha","Feminina","Masculina","Sem indicação de gênero"},Arrays.asList(codes).indexOf(prefs.getString(k+".gender","")));
            List<String> options=new ArrayList<>();options.add("Voz automática");options.addAll(Arrays.asList(GeminiVoiceUi.STUDIO));
            Spinner voice=spinner(a,fields,options.toArray(new String[0]),options.indexOf(prefs.getString(k+".voice","")));
            new AlertDialog.Builder(a).setTitle(people.get(k).optString("name")).setView(fields)
                .setPositiveButton("Salvar",(dialog,index)->{
                    prefs.edit().putString(k+".gender",codes[gender.getSelectedItemPosition()])
                        .putString(k+".voice",voice.getSelectedItemPosition()==0?"":voice.getSelectedItem().toString()).apply();
                    list(a,people,prefs);
                }).setNegativeButton("Voltar",(dialog,index)->list(a,people,prefs)).show();
        }).setNegativeButton("Fechar",null).show();
    }
    static Spinner spinner(Activity a,LinearLayout fields,String[] values,int selected){
        Spinner s=new Spinner(a);ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(adapter);s.setSelection(Math.max(0,selected));fields.addView(s,-1,(int)(56*a.getResources().getDisplayMetrics().density));return s;
    }
}