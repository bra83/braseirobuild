package com.braseiro.dnd5e;

import java.util.*;
import java.util.regex.*;
import org.json.*;

/** An action belongs to a specific actor, not to the currently selected
 * avatar. A collective option is explicit. Legacy unowned options can only
 * be recovered where a uniquely established ongoing interaction identifies
 * the actor; otherwise they remain undispatched. */
final class PartyActionOwnership {
    static final int MAX_CHOICES=6;
    private static final Pattern CONTINUE=Pattern.compile("\\b(?:continu\\w*|prossegu\\w*|retom\\w*)\\s+(?:(?:a|o|minha|meu)\\s+)?(?:conversa(?:ndo|r)?|dialogo|dialogando|dialogar|falando|falar|fala)\\s+com\\s+(?:(?:a|o)\\s+)?([\\p{L}\\p{N}]+)\\b");
    private static final Pattern SPEAK=Pattern.compile("\\b(?:convers\\w*|dialog\\w*|fal\\w*|pergunt\\w*|respond\\w*)\\b");
    private PartyActionOwnership(){}
    static String stripOwnPrefix(String text,String owner){
        String out=text==null?"":text.trim();
        for(int i=0;i<4;i++){
            int colon=out.indexOf(':');
            if(colon<1||colon>80||!SceneSessionContinuity.identity(out.substring(0,colon)).equals(SceneSessionContinuity.identity(owner)))break;
            out=out.substring(colon+1).trim();
        }
        return out;
    }
    static String actorPrefix(String text,List<JSONObject> party){
        return SceneSessionContinuity.actor(text,ScenePhysicalCast.heroes(party));
    }
    static String actionFor(String text,String owner,List<JSONObject> party){
        String out=stripOwnPrefix(text,owner);
        return actorPrefix(out,party).isEmpty()?out:"";
    }
    static String continuationTarget(String text){
        Matcher m=CONTINUE.matcher(SceneSessionContinuity.fold(text));
        return m.find()?m.group(1):"";
    }
    static boolean engaging(String activity,String target){
        if(target.isEmpty())return false;
        String n=SceneSessionContinuity.fold(activity);
        if(!SceneSessionContinuity.mentions(n,target))return false;
        Matcher verb=SPEAK.matcher(n);
        while(verb.find()){
            String before=n.substring(0,verb.start());
            if(before.matches(".*\\b(?:ouvir|ouve|ouvo|escutar|escuta|escuto|observar|observa|observo|ve|ver|vigiar|vigia)\\b.*"))continue;
            String tail=n.substring(verb.end());
            if(tail.matches("^\\s+(?:(?:[\\p{L}]+)\\s+){0,4}(?:com|a|ao|para)\\s+(?:(?:a|o)\\s+)?"+Pattern.quote(target)+"\\b.*"))return true;
        }
        return false;
    }
    static boolean continuationAllowed(String action,String activity){
        String target=continuationTarget(action);
        return target.isEmpty()||engaging(activity,target);
    }
    static boolean group(JSONObject option,List<JSONObject> party){
        if(option==null||!"group".equals(option.optString("scope"))||option.optLong("character_id",0)>0)return false;
        String a=option.optString("action","");
        if(!actorPrefix(a,party).isEmpty()||!continuationTarget(a).isEmpty()||!continuationTarget(option.optString("label")).isEmpty())return false;
        // A group decision must actually be phrased as collective intent,
        // not an individual imperative mislabeled with scope=group.
        return collectiveText(a);
    }
    static boolean collectiveText(String a){
        return SceneSessionContinuity.fold(a).matches("^(?:o grupo|a companhia|todos|todas|nos|juntos|juntas|vamos|seguimos|decidimos|viajamos|retornamos|partimos|combinamos|aguardamos|esperamos|reunimos|exploramos|procuramos|nos reunimos|nos dirigimos|sa[ií]mos)\\b.*");
    }
    static JSONObject owner(JSONObject option,JSONArray rows,List<JSONObject> party){
        if(option==null||rows==null||group(option,party))return null;
        String action=option.optString("action",""),label=option.optString("label","");
        long stated=option.optLong("character_id",0);
        String prefix=actorPrefix(action,party);
        String labelPrefix=actorPrefix(label,party);
        if(!prefix.isEmpty()&&!labelPrefix.isEmpty()&&!SceneSessionContinuity.identity(prefix).equals(SceneSessionContinuity.identity(labelPrefix)))return null;
        if(prefix.isEmpty())prefix=labelPrefix;
        String target=continuationTarget(label);
        if(target.isEmpty())target=continuationTarget(action);
        JSONObject found=null;
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null)continue;
            String name=row.optString("name"),activity=row.optString("activity");
            if(stated>0&&row.optLong("character_id")!=stated)continue;
            if(!prefix.isEmpty()&&!SceneSessionContinuity.identity(prefix).equals(SceneSessionContinuity.identity(name)))continue;
            if(stated<=0&&prefix.isEmpty()&&target.isEmpty())continue;
            // Never attach an ambiguous foreground option to an absent hero.
            if(stated<=0&&prefix.isEmpty()&&!row.optBoolean("local",false))continue;
            if(!target.isEmpty()&&!engaging(activity,target))continue;
            if(found!=null)return null;
            found=row;
        }
        return found;
    }
}
