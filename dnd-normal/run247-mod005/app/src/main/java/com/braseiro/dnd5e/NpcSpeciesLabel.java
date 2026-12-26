package com.braseiro.dnd5e;

import org.json.JSONObject;
import java.util.Locale;

final class NpcSpeciesLabel {
    private NpcSpeciesLabel(){}
    static String resolve(String name,JSONObject scene,JSONObject cast,JSONObject memory){
        for(JSONObject record:new JSONObject[]{memory,cast}){
            if(record==null)continue;
            JSONObject stats=record.optJSONObject("stats_json");
            if(stats==null)try{stats=new JSONObject(record.optString("stats_json","{}"));}catch(Exception ignored){}
            for(JSONObject row:new JSONObject[]{stats,record,record.optJSONObject("stats")}){
                if(row==null)continue;
                for(String key:new String[]{"public_species","species","race","especie","raca"}){
                    String value=row.optString(key,"").trim();
                    if(value.isEmpty()||value.length()>26||value.matches("(?iu)npc|null|unknown|desconhecid[oa]|humanoide|humanoid"))continue;
                    if(!value.matches("[\\p{L} '-]+"))continue;
                    if("human".equalsIgnoreCase(value))return "HUMANO";
                    return GeneratedTextSanitizer.humanText(value).toUpperCase(new Locale("pt","BR"));
                }
            }
        }
        if(LiveMasterAcceptance.waystone(scene,"")&&"Kote".equalsIgnoreCase(SceneNpcRoleAliases.canonicalName(name,scene)))return "HUMANO";
        return "";
    }
}