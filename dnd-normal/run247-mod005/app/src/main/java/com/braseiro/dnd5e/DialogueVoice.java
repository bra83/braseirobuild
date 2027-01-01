package com.braseiro.dnd5e;

import org.json.JSONObject;
import java.util.Locale;

final class DialogueVoice {
    static String profile(JSONObject person,String fallback){
        JSONObject sheet=person.optJSONObject("sheet_json");
        if(sheet==null)try{sheet=new JSONObject(person.optString("sheet_json","{}"));}catch(Exception ignored){sheet=new JSONObject();}
        String name=person.optString("name").trim().toLowerCase(Locale.ROOT);
        String gender="";
        for(JSONObject source:new JSONObject[]{sheet,person}){
            for(String key:new String[]{"gender","sex","genero","gênero","sexo"}){
                gender=SceneVisualPromptGuard.normalize(source.optString(key,""));
                if(!gender.isEmpty())break;
            }
            if(!gender.isEmpty())break;
        }
        if(gender.isEmpty()){
            if(name.equals("auri"))gender="f";
            if(name.matches("kvothe|simmon|wille?m|kote"))gender="m";
        }
        if(gender.matches("f|female|woman|feminina|feminino|mulher"))return "F/"+(name.equals("auri")?"Leda":"Aoede");
        if(gender.matches("m|male|man|masculino|masculina|homem"))return "M/"+(name.equals("kvothe")?"Puck":name.equals("simmon")?"Fenrir":name.equals("kote")?"Charon":"Orus");
        return fallback;
    }
    static String voice(String narrator,String profile,String speaker,int difference){
        if(difference>0&&GeminiTtsPerformance.isCharacter(speaker)&&profile!=null&&profile.matches("[FM]/[A-Za-z]+"))
            return profile.substring(2);
        return GeminiTtsPerformance.voice(narrator,profile,speaker,difference);
    }
    static String direction(String profile,String speaker,int difference){
        String style=GeminiTtsPerformance.direction(speaker,difference);
        if(style.isEmpty()||profile==null)return style;
        if(profile.startsWith("F/"))return style+" Natural female voice, clear and light, smooth and unstrained, without rasp or a heavy low register.";
        if(profile.startsWith("M/"))return style+" Natural male voice, clear and relaxed.";
        return style;
    }
}