package com.braseiro.dnd5e;

import android.content.SharedPreferences;
import org.json.JSONObject;
import java.util.Locale;

final class DialogueVoice {
    static final String MULTI="gemini_multi_cast_v1";
    static String key(String world,JSONObject person,boolean hero){
        String id=hero?person.optString("id",""):person.optString("stable_id","").trim();
        if(id.isEmpty()||id.equals("0"))id="name-"+person.optString("name").trim().toLowerCase(Locale.ROOT);
        return MULTI+"."+world+(hero?".hero.":".npc.")+id;
    }
    static String profile(JSONObject person,String fallback){
        return resolve(person,"","",fallback);
    }
    static String read(SharedPreferences prefs,String world,JSONObject person,boolean hero,String fallback){
        String k=key(world,person,hero);
        return prefs==null?profile(person,fallback):resolve(person,prefs.getString(k+".gender",""),prefs.getString(k+".voice",""),fallback);
    }
    private static JSONObject details(JSONObject obj,String key){
        JSONObject value=obj.optJSONObject(key);
        if(value!=null)return value;
        try{return new JSONObject(obj.optString(key,"{}"));}catch(Exception ignored){return new JSONObject();}
    }
    private static String gender(JSONObject source){
        for(String key:new String[]{"gender","sex","genero","gênero","sexo","gender_identity","pronouns","pronomes"}){
            String v=SceneVisualPromptGuard.normalize(source.optString(key,""));
            if(v.matches("f|female|woman|feminina|feminino|mulher|ela|ela dela|she her"))return "F";
            if(v.matches("m|male|man|masculino|masculina|homem|ele|ele dele|he him"))return "M";
            if(v.matches("non binary|nao binari[ao]|neutro|they them"))return "U";
        }
        return "";
    }
    static String resolve(JSONObject person,String override,String chosen,String fallback){
        String name=person.optString("name").trim().toLowerCase(Locale.ROOT);
        String g=override;
        JSONObject sheet=details(person,"sheet_json"),stats=details(person,"stats_json");
        for(JSONObject source:new JSONObject[]{sheet,stats,person,details(sheet,"identity"),details(stats,"identity")}){
            if(!g.isEmpty())break;
            g=gender(source);
        }
        if(g.isEmpty()){
            String description=SceneVisualPromptGuard.normalize(person.optString("visual_description","")+" "+sheet.optString("appearance",""));
            boolean female=description.matches(".*\\b(mulher|elfa|humana|feminina|garota|woman|female)\\b.*");
            boolean male=description.matches(".*\\b(homem|elfo|humano|anao|masculino|garoto|man|male)\\b.*");
            if(female!=male)g=female?"F":"M";
        }
        if(g.isEmpty()){
            if(name.equals("auri"))g="F";
            if(name.matches("kvothe|simmon|wille?m|kote"))g="M";
        }
        if(!chosen.isEmpty())return (g.isEmpty()?"U":g)+"/"+chosen;
        if("F".equals(g))return "F/"+(name.equals("auri")?"Leda":new String[]{"Aoede","Kore","Zephyr","Despina","Laomedeia"}[Math.floorMod(name.hashCode(),5)]);
        if("M".equals(g))return "M/"+(name.equals("kvothe")?"Puck":name.equals("simmon")?"Fenrir":name.equals("kote")?"Iapetus":name.matches("wille?m")?"Orus":new String[]{"Puck","Fenrir","Orus","Iapetus","Algenib"}[Math.floorMod(name.hashCode(),5)]);
        return fallback;
    }
    static String voice(String narrator,String profile,String speaker,int difference){
        if(difference>0&&GeminiTtsPerformance.isCharacter(speaker)&&profile!=null&&profile.matches("[FMU]/[A-Za-z]+"))
            return profile.substring(2);
        return GeminiTtsPerformance.voice(narrator,profile,speaker,difference);
    }
    static String direction(String profile,String speaker,int difference){
        String style=GeminiTtsPerformance.direction(speaker,difference);
        if(style.isEmpty()||profile==null)return style;
        if(profile.startsWith("F/"))return "Natural female voice, clear and light, smooth without rasp. Brazilian Portuguese. "+style;
        if(profile.startsWith("M/"))return "Natural male voice, clear and relaxed. Brazilian Portuguese. "+style;
        return style;
    }
}