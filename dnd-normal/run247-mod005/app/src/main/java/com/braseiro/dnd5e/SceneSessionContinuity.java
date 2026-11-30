package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.regex.Pattern;

/** Scene-local identity and continuity; never changes the campaign database itself. */
final class SceneSessionContinuity {
    private SceneSessionContinuity(){}
    static String fold(String value){return ScenePresencePolicy.key(value);}
    static String identity(String value){
        String n=fold(value);
        return n.equals("willem")?"wilem":n;
    }
    static boolean mentions(String text,String name){
        String n=identity(name),t=fold(text).replaceAll("\\bwillem\\b","wilem");
        return !n.isEmpty()&&(" "+t+" ").contains(" "+n+" ");
    }
    static boolean containsName(JSONArray roster,String name){
        if(roster!=null)for(int i=0;i<roster.length();i++)
            if(identity(ScenePresencePolicy.name(roster.opt(i))).equals(identity(name)))return true;
        return false;
    }
    static String actor(String declaration,JSONArray heroes){
        if(declaration==null||heroes==null)return "";
        int colon=declaration.indexOf(':');
        if(colon<1||colon>80)return "";
        String candidate=declaration.substring(0,colon).trim();
        for(int i=0;i<heroes.length();i++){
            String name=ScenePresencePolicy.name(heroes.opt(i));
            if(!name.isEmpty()&&identity(name).equals(identity(candidate)))return name;
        }
        return "";
    }
    static boolean selfConversation(JSONObject option,String actor){
        if(option==null||identity(actor).isEmpty())return false;
        String t=fold(option.optString("label")+" "+option.optString("action")).replaceAll("\\bwillem\\b","wilem");
        String name=Pattern.quote(identity(actor));
        return Pattern.compile("\\b(?:conversar|converso|falar|falo|dialogar|dialogo|perguntar|pergunto|abordar|abordo|questionar|questiono|aproximo me|dirijo me|aproximar se|aproximar) (?:com |a |ao |de |do |para |o )?"+name+"\\b").matcher(t).find();
    }
    static JSONArray filterOptions(JSONArray options,String actor){
        JSONArray out=new JSONArray();
        if(options!=null)for(int i=0;i<options.length();i++){
            JSONObject o=options.optJSONObject(i);
            if(o!=null&&!selfConversation(o,actor))out.put(o);
        }
        return out;
    }
    static boolean continuedGathering(String location,String action){
        String where=fold(location),a=fold(action);
        if(!where.matches(".*\\b(?:bosque|floresta|mata)\\b.*"))return false;
        if(a.matches(".*\\b(?:volto|voltar|retorno|retornar|regresso|regressar|taverna|pousada|estalagem|aldeia|cidade|estrada|outro local|outra area|saio|sair)\\b.*"))return false;
        return a.matches(".*\\b(?:buscar|busco|procurar|procuro|coletar|coleto|recolher|recolho|colher|colho|coletando|buscando|procurando)\\b.*")
            &&a.matches(".*\\b(?:mais|continuo|continuar|continuamos|ingredientes|raizes|ervas|cogumelos|frutos)\\b.*");
    }
}
