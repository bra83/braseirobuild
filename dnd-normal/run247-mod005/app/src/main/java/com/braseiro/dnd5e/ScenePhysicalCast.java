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
    /** A different conversational thread is not a different physical place.
     * Normalize legacy records without mutating the saved party or moving anyone. */
    static JSONObject reconcileSharedLocation(JSONObject record,JSONArray party)throws Exception{
        if(record==null||party==null)return record;
        String focus=SceneSessionContinuity.fold(record.optString("location",""));
        JSONObject away=record.optJSONObject("away_locations");
        if(focus.isEmpty()||away==null)return record;
        JSONArray present=record.optJSONArray("heroes");
        JSONArray ordered=new JSONArray();
        JSONObject remaining=new JSONObject(away.toString());
        boolean changed=false;
        for(int i=0;i<party.length();i++){
            String name=ScenePresencePolicy.name(party.opt(i));
            if(name.isEmpty())continue;
            boolean shared=focus.equals(SceneSessionContinuity.fold(away.optString(name,"")));
            boolean here=SceneSessionContinuity.containsName(present,name);
            if(shared||here)ordered.put(name);
            if(shared){remaining.remove(name);changed=true;}
        }
        if(!changed)return record;
        return new JSONObject(record.toString()).put("heroes",ordered)
            .put("away_locations",remaining).put("focused",ordered.length()!=party.length());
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
            if(colon>0&&SceneSessionContinuity.identity(line.substring(0,colon).replaceFirst("^\\s*[—–-]\\s*","")).equals(n)&&line.substring(colon+1).trim().matches("^[—–-].*"))return true;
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
    static String foreground(String narration){
        String raw=narration==null?"":narration;
        int cut=raw.indexOf("\nEnquanto isso · ");
        return cut<0?raw:raw.substring(0,cut).trim();
    }
    static boolean returnToGroup(String action,String narration,JSONArray party,String actor){
        if(reunion(action))return true;
        String t=SceneSessionContinuity.fold(foreground(narration));
        String a=SceneSessionContinuity.fold(action);
        if(!a.matches(".*\\b(?:volto|voltar|retorno|retornar|regresso|regressar|entro|entrar|reencontro|reunir)\\b.*")
            &&!t.matches(".*\\b(?:cruza de volta|volta a|retorna a|reencontra|se reune)\\b.*"))return false;
        if(t.matches(".*\\b(?:ainda nao chegou|em direcao|a caminho de|antes de entrar|tenta voltar|longe da pousada|ausente|nao esta|nao estao|lembra de)\\b.*"))return false;
        if(!t.matches(".*\\b(?:cruza|entra|retorna|chega|encontra|reencontra|ve|reune|esta de volta)\\b.*"))return false;
        if(t.matches(".*\\b(?:reencontra|encontra|se reune com) (?:os |seus |a |o )?(?:companheiros|grupo|demais|outros|companhia)\\b.*"))return true;
        int others=0;
        for(int i=0;i<party.length();i++){
            String name=ScenePresencePolicy.name(party.opt(i));
            if(SceneSessionContinuity.identity(name).equals(SceneSessionContinuity.identity(actor)))continue;
            if(!SceneSessionContinuity.mentions(t,name))return false;
            others++;
        }
        return others>0&&t.matches(".*\\b(?:erguem|ergue|ajusta|sentados|olham|acena|recebem|aguardam|conversavam|cumprimentam)\\b.*");
    }
    static JSONObject resolve(JSONObject scene,JSONObject prior,JSONArray party,String action,String narration)throws Exception{
        prior=reconcileSharedLocation(prior,party);
        String full=narration;
        narration=foreground(narration);
        String actor=actor(action,narration,party);
        boolean reunited=returnToGroup(action,narration,party,actor);
        boolean opening=LiveMasterAcceptance.isOpening(action);
        boolean solo=!opening&&!reunited&&(soloExcursion(action,narration,scene,actor)
            ||(prior!=null&&!actor.isEmpty()&&!PartyTurnBatch.isBatch(action)&&!sameLocation(prior,scene)
                &&NarrativeTurnKernel.localMovement(action)
                &&!SceneSessionContinuity.fold(action).matches(".*\\b(?:vamos|seguimos|todos juntos|com todos|com o grupo|com os outros|com a companhia)\\b.*")));
        // Switch perspective without moving an offstage hero into the previous party.
        JSONArray priorMembers=prior==null?null:prior.optJSONArray("heroes");
        JSONObject places=prior==null?null:prior.optJSONObject("away_locations");
        boolean switched=!opening&&!reunited&&prior!=null&&prior.optBoolean("focused",false)
            &&!actor.isEmpty()&&priorMembers!=null&&!SceneSessionContinuity.containsName(priorMembers,actor);
        String switchPlace=switched&&places!=null?places.optString(actor,""):"";
        boolean focused=solo||(!opening&&!reunited&&prior!=null&&prior.optBoolean("focused",false));
        JSONArray present=new JSONArray();
        if(!focused){for(int i=0;i<party.length();i++)present.put(party.opt(i));}
        else {
            JSONArray previous=prior==null?null:prior.optJSONArray("heroes");
            if(actor.isEmpty()&&prior!=null)actor=prior.optString("actor","");
            for(int i=0;i<party.length();i++){
                String n=ScenePresencePolicy.name(party.opt(i));
                if(SceneSessionContinuity.identity(n).equals(SceneSessionContinuity.identity(actor))
                    ||onstage(narration,n)||(!solo&&!switched&&sameLocation(prior,scene)&&SceneSessionContinuity.containsName(previous,n))
                    ||(switched&&!solo&&!switchPlace.isEmpty()&&switchPlace.equals(places.optString(n,""))))present.put(n);
            }
            if(present.length()==0){focused=false;for(int i=0;i<party.length();i++)present.put(party.opt(i));}
        }
        JSONArray npcs=filterNpcs(ScenePresencePolicy.roster(scene),party,focused,narration,prior,scene);
        JSONObject away=new JSONObject();
        JSONObject known=prior==null?null:prior.optJSONObject("away_locations");
        for(int i=0;i<party.length();i++){
            String name=ScenePresencePolicy.name(party.opt(i));
            if(SceneSessionContinuity.containsName(present,name))continue;
            String at=known==null?"":known.optString(name,"");
            if(prior!=null&&SceneSessionContinuity.containsName(prior.optJSONArray("heroes"),name))
                at=prior.optString("location","");
            if(!at.isEmpty())away.put(name,at);
        }
        JSONObject result=reconcileSharedLocation(new JSONObject().put("focused",focused).put("actor",actor).put("away_locations",away)
            .put("location",scene.optString("location")).put("hex_id",scene.optString("hex_id"))
            .put("heroes",present).put("npcs",npcs).put("npc_presence_revision",2).put("story_hash",SceneActionEvidence.hash(full==null?"":full)),party);
        // Retain the confirmed activity of an uninvolved hero in the same place.
        JSONObject previousActivities=prior==null?null:prior.optJSONObject("activities");
        if(previousActivities!=null){
            JSONObject activities=new JSONObject();
            for(int i=0;i<party.length();i++){
                String name=ScenePresencePolicy.name(party.opt(i));
                String old=PartySceneBeats.where(prior,name),next=PartySceneBeats.where(result,name);
                boolean acted=SceneSessionContinuity.identity(name).equals(SceneSessionContinuity.identity(actor))
                    ||!PartyTurnBatch.declarationFor(action,name).isEmpty();
                if(!acted&&!old.isEmpty()&&SceneSessionContinuity.fold(old).equals(SceneSessionContinuity.fold(next))
                        &&previousActivities.has(name))activities.put(name,previousActivities.optString(name));
            }
            result.put("activities",activities);
        }
        return result;
    }
    static JSONArray filterNpcs(JSONArray source,JSONArray party,boolean focused,String narration,JSONObject prior,JSONObject scene){
        JSONArray result=new JSONArray();
        for(int i=0;i<source.length();i++){
            Object entry=source.opt(i);String name=ScenePresencePolicy.name(entry);
            if(SceneSessionContinuity.containsName(party,name))continue;
            if(!focused||(entry instanceof JSONObject&&((JSONObject)entry).optBoolean("present",false))||onstage(narration,name)||(sameLocation(prior,scene)&&SceneSessionContinuity.containsName(prior.optJSONArray("npcs"),name)))result.put(entry);
        }
        return result;
    }
    static JSONObject forDisplay(JSONObject scene,JSONObject record,JSONArray party,String action,String narration)throws Exception{
        record=reconcileSharedLocation(record,party);
        if(sameLocation(record,scene)&&record.optString("story_hash").equals(SceneActionEvidence.hash(narration==null?"":narration))){
            if(!record.optBoolean("parallel_context_v2",false)&&record.optBoolean("focused",false)&&returnToGroup(action,narration,party,record.optString("actor","")))
                return resolve(scene,record,party,action,narration);
            return record;
        }
        return resolve(scene,sameLocation(record,scene)?record:null,party,action,narration);
    }
}
