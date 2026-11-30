package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.regex.Pattern;

/** Physical focus is independent of permanent party membership and NPC memory. */
final class ScenePhysicalCast {
    private ScenePhysicalCast(){}
    static final String KEY="physical_scene_cast_v1";
    static JSONObject saved(JSONObject party){
        try{return new JSONObject(party.optString("session_preferences_json","{}")).optJSONObject(KEY);}
        catch(Exception ignored){return null;}
    }
    static JSONArray heroes(java.util.List<JSONObject> roster){
        JSONArray names=new JSONArray();
        if(roster!=null)for(JSONObject h:roster)if(!h.optString("name","").isEmpty())names.put(h.optString("name"));
        return names;
    }
    static boolean sameLocation(JSONObject record,JSONObject scene){
        return record!=null&&scene!=null&&SceneSessionContinuity.fold(record.optString("location")).equals(SceneSessionContinuity.fold(scene.optString("location")))
            &&SceneSessionContinuity.fold(record.optString("hex_id")).equals(SceneSessionContinuity.fold(scene.optString("hex_id")));
    }
    static String actor(String action,String narration,JSONArray party){
        String actor=SceneSessionContinuity.actor(action,party);
        if(!actor.isEmpty())return actor;
        String lead=narration==null?"":narration.trim();
        int comma=lead.indexOf(',');
        if(comma>0&&comma<80&&SceneSessionContinuity.fold(lead.substring(comma+1)).startsWith("voce ")){
            String candidate=lead.substring(0,comma);
            for(int i=0;i<party.length();i++){String n=ScenePresencePolicy.name(party.opt(i));if(SceneSessionContinuity.identity(n).equals(SceneSessionContinuity.identity(candidate)))return n;}
        }
        return "";
    }
    static boolean onstage(String narration,String name){
        String n=SceneSessionContinuity.identity(name);
        if(n.isEmpty())return false;
        String raw=narration==null?"":narration;
        String t=SceneSessionContinuity.fold(raw).replaceAll("\\bwillem\\b","wilem");
        String q=Pattern.quote(n);
        // A name alone (e.g. herbs Auri usually uses) is not physical evidence.
        if(Pattern.compile("\\b"+q+"\\s+(?:esta (?:aqui|ao seu lado|com voce|perto de voce)|acompanha|acompanham|caminha|segue|aproxima se|chega|entra|surge|aparece|responde|pergunta|diz|fala|sussurra|acena|mostra|entrega|se aproxima|se junta|vem ao seu encontro)\\b").matcher(t).find())return true;
        if(Pattern.compile("\\b(?:ao lado de|junto de|acompanhado por|acompanhada por|na companhia de) "+q+"\\b").matcher(t).find())return true;
        for(String line:raw.split("\\r?\\n")){
            int colon=line.indexOf(':');
            if(colon>0&&SceneSessionContinuity.identity(line.substring(0,colon)).equals(n)&&line.substring(colon+1).trim().matches("^[—–-].*"))return true;
        }
        return false;
    }
    static boolean soloExcursion(String action,String narration,JSONObject scene,String actor){
        if(actor.isEmpty())return false;
        String a=SceneSessionContinuity.fold(action),t=SceneSessionContinuity.fold(narration);
        if(a.matches(".*\\b(?:vamos|nos vamos|seguimos|todos juntos|com todos|com o grupo|com os outros|com a companhia)\\b.*"))return false;
        if(a.matches(".*\\b(?:sozinho|sozinha|por conta propria|sem os outros|sem o grupo)\\b.*"))return true;
        String where=SceneSessionContinuity.fold(scene.optString("location"))+" "+t;
        boolean outdoors=where.matches(".*\\b(?:floresta|bosque|mata|arredores|taludes|trilha)\\b.*");
        boolean gathering=(a+" "+t).matches(".*\\b(?:ingredientes|ervas|raizes|cogumelos|coletar|coletando|colhendo|procurando|buscar)\\b.*");
        return outdoors&&gathering&&(a.matches(".*\\b(?:vou|busco|buscar|continuar|continuo|procurar|procuro|coletar|coleto|recolher|recolho|colher|colho|mais)\\b.*")||t.startsWith(SceneSessionContinuity.identity(actor)+" voce "));
    }
    static boolean reunion(String action){
        String a=SceneSessionContinuity.fold(action);
        return a.matches(".*\\b(?:reencontro|reunir|reuno|reencontrar|reunimos|juntar|junto)\\b.*\\b(?:todos|grupo|companhia|outros|companheiros)\\b.*");
    }
    static JSONObject resolve(JSONObject scene,JSONObject prior,JSONArray party,String action,String narration)throws Exception{
        String actor=actor(action,narration,party);
        boolean opening=LiveMasterAcceptance.isOpening(action);
        boolean solo=!opening&&!reunion(action)&&soloExcursion(action,narration,scene,actor);
        boolean focused=solo||(!opening&&!reunion(action)&&prior!=null&&prior.optBoolean("focused",false));
        JSONArray present=new JSONArray();
        if(!focused){for(int i=0;i<party.length();i++)present.put(party.opt(i));}
        else {
            JSONArray previous=prior==null?null:prior.optJSONArray("heroes");
            if(actor.isEmpty()&&prior!=null)actor=prior.optString("actor","");
            for(int i=0;i<party.length();i++){
                String n=ScenePresencePolicy.name(party.opt(i));
                if(SceneSessionContinuity.identity(n).equals(SceneSessionContinuity.identity(actor))
                    ||onstage(narration,n)||(!solo&&sameLocation(prior,scene)&&SceneSessionContinuity.containsName(previous,n)))present.put(n);
            }
            if(present.length()==0){focused=false;for(int i=0;i<party.length();i++)present.put(party.opt(i));}
        }
        JSONArray npcs=filterNpcs(ScenePresencePolicy.roster(scene),party,focused,narration,prior,scene);
        return new JSONObject().put("focused",focused).put("actor",actor)
            .put("location",scene.optString("location")).put("hex_id",scene.optString("hex_id"))
            .put("heroes",present).put("npcs",npcs).put("story_hash",SceneActionEvidence.hash(narration==null?"":narration));
    }
    static JSONArray filterNpcs(JSONArray source,JSONArray party,boolean focused,String narration,JSONObject prior,JSONObject scene){
        JSONArray result=new JSONArray();
        for(int i=0;i<source.length();i++){
            Object entry=source.opt(i);String name=ScenePresencePolicy.name(entry);
            if(SceneSessionContinuity.containsName(party,name))continue;
            if(!focused||onstage(narration,name)||(sameLocation(prior,scene)&&SceneSessionContinuity.containsName(prior.optJSONArray("npcs"),name)))result.put(entry);
        }
        return result;
    }
    static JSONObject forDisplay(JSONObject scene,JSONObject record,JSONArray party,String action,String narration)throws Exception{
        if(sameLocation(record,scene)&&record.optString("story_hash").equals(SceneActionEvidence.hash(narration==null?"":narration)))return record;
        return resolve(scene,null,party,action,narration);
    }
}
