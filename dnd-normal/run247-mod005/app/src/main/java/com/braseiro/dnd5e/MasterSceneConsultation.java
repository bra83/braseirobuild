package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Read-only GM_HELP answers from the committed scene. Never creates NPCs. */
final class MasterSceneConsultation {
    private MasterSceneConsultation(){}
    private static final Pattern COUNT=Pattern.compile("\\bquant[oa]s?\\s+(pessoas?|npcs?|individuos?|personagens?|clientes?|ocupantes?)\\b");
    static boolean isCountQuestion(String raw){
        return COUNT.matcher(FictionTurnIntent.fold(raw)).find();
    }
    static boolean asksWhoElse(String raw){
        String q=FictionTurnIntent.fold(raw).replaceAll("[?.!]+$","").trim();
        return q.matches("(?:mestre )?(?:quem mais (?:esta|tem|ha|se encontra|esta presente|eu vejo|vemos)|quem (?:esta|se encontra|esta presente) (?:aqui )?alem de nos|(?:tem|ha) mais alguem)(?: aqui)?(?: (?:no|na|neste|nesta) (?:salao|taverna|pousada|taberna|sala|estalagem|local|cena|recinto))?(?: alem de nos)?(?: agora)?");
    }
    static String answerRoster(JSONObject scene,JSONArray visible)throws Exception{
        if(visible==null)return answerOtherPeopleCount(scene);
        if(visible.length()==0)return "Vocês não veem mais ninguém aqui.";
        JSONObject view=new JSONObject(scene.toString()).put("present_npcs",visible).put("present_npcs_json",visible.toString());
        return answerOtherPeopleCount(view);
    }
    static boolean isOtherPeopleCount(String raw){
        String q=FictionTurnIntent.fold(raw);
        return isCountQuestion(raw) && q.matches(".*\\b(alem de nos|alem dos (?:[0-9]+ |quatro )?(?:herois|aventureiros|personagens)|fora (?:nos|os herois|do grupo)|sem contar (?:nos|os herois|o grupo)).*")
            && !q.matches(".*\\b(antes|ontem|amanha|depois|poderiam|podem|chegaram|chegarao|saem|e quem|e onde|e por que|e como)\\b.*")
            && (raw==null||raw.chars().filter(c->c=='?').count()<=1);
    }
    private static JSONArray array(JSONObject scene){
        if(scene==null)return null;
        JSONArray a=scene.optJSONArray("present_npcs");
        if(a!=null&&a.length()>0)return a;
        a=scene.optJSONArray("present_npcs_json");
        if(a!=null)return a;
        try{return new JSONArray(scene.optString("present_npcs_json",""));}catch(Exception ignored){return null;}
    }
    private static String name(Object raw,JSONObject scene){
        JSONObject n=raw instanceof JSONObject?(JSONObject)raw:null;
        String name=n==null?(raw instanceof String?(String)raw:""):n.optString("name",n.optString("label",""));
        name=name.trim();
        String role=n==null?"":FictionTurnIntent.fold(n.optString("role",""));
        if(LiveMasterAcceptance.waystone(scene,"") && (FictionTurnIntent.fold(name).equals("barl")
                || ((!role.contains("assistente")) && role.matches(".*\\b(estalajadeiro|dono da pousada|proprietario da pousada)\\b.*"))))
            return "Kote";
        return SceneNpcRoleAliases.canonicalName(name,scene);
    }
    private static final class Cast {
        final Map<String,String> names=new LinkedHashMap<>();
        final Map<String,Integer> counts=new LinkedHashMap<>();
        boolean incomplete;
    }
    private static Cast read(JSONObject scene){
        Cast out=new Cast();
        JSONArray a=array(scene);
        if(a==null||a.length()==0){out.incomplete=true;return out;}
        for(int i=0;i<a.length();i++){
            Object raw=a.opt(i);
            JSONObject n=raw instanceof JSONObject?(JSONObject)raw:null;
            if(n!=null && (!n.optBoolean("present",true)||n.optBoolean("left_scene")||n.optBoolean("departed")||n.optInt("active",1)==0))continue;
            // Do not enumerate entries explicitly marked hidden from the party.
            if(n!=null && (n.optBoolean("hidden")||!n.optBoolean("visible",true)||!n.optBoolean("revealed",true)))continue;
            String name=name(raw,scene);
            if(name.isEmpty()){out.incomplete=true;continue;}
            boolean group=n!=null&&n.optBoolean("group");
            int count=n==null?1:n.optInt("count",group?0:1);
            if(count<1){out.incomplete=true;continue;}
            String key=FictionTurnIntent.fold(name);
            out.names.put(key,name);
            Integer old=out.counts.get(key);
            out.counts.put(key,old==null?count:Math.max(count,old));
        }
        return out;
    }
    static String answerOtherPeopleCount(JSONObject scene){
        Cast cast=read(scene);
        long count=0;StringBuilder names=new StringBuilder();
        for(Map.Entry<String,Integer> e:cast.counts.entrySet()){
            count+=e.getValue();if(names.length()>0)names.append("; ");
            names.append(cast.names.get(e.getKey()));
            if(e.getValue()>1)names.append(" (").append(e.getValue()).append(")");
        }
        if(cast.incomplete)return count==0?"O elenco confirmado não permite determinar quantas outras pessoas vocês veem nesta cena.":"Vocês veem pelo menos "+count+": "+names+". O elenco não permite confirmar o total.";
        if(count==0)return "Vocês não veem outras pessoas registradas nesta cena.";
        return "Além de vocês, "+(count==1?"há 1 pessoa visível":"há "+count+" pessoas visíveis")+": "+names+".";
    }
    static String visibleInstruction(JSONObject scene){
        Cast cast=read(scene);
        StringBuilder b=new StringBuilder("ELENCO VISÍVEL CONFIRMADO DA CENA (somente leitura; não acrescente pessoas nem mude nomes): ");
        for(Map.Entry<String,Integer> e:cast.counts.entrySet())b.append(cast.names.get(e.getKey())).append(" (").append(e.getValue()).append("); ");
        if(cast.incomplete)b.append("Registro incompleto; não invente o total.");
        return b.toString();
    }
    static String guardAnswer(String answer,JSONObject scene){
        if(answer==null)return "";
        if(LiveMasterAcceptance.waystone(scene,"")&&Pattern.compile("(?iu)\\bBarl\\b").matcher(answer).find())
            return "A resposta gerada contradiz a identidade canônica do estalajadeiro da Pousada Marco do Percurso (Kote). Não posso confirmar os demais detalhes dessa resposta a partir da cena.";
        return answer;
    }
}
