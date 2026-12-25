package com.braseiro.dnd5e;
import org.json.*;
import java.util.*;

final class SceneReview {
    private static final String[][] fields={{"location","Local"},{"hex_id","Mapa"},{"weather","Clima"},{"day_number","Dia"},{"time_of_day","Período"},{"clock_hour","Hora"},{"lighting","Iluminação"},{"scene_title","Cena"},{"summary","Resumo"}};
    static String display(JSONObject scene,String key){
        if("clock_hour".equals(key)&&!Double.isNaN(scene.optDouble(key,Double.NaN))){
            int m=(int)Math.round(scene.optDouble(key)*60);
            return String.format(Locale.ROOT,"%02d:%02d",m/60,m%60);
        }
        String v=scene.optString(key,"").trim();
        if(v.isEmpty())return "sem registro";
        return v.length()>180?v.substring(0,177)+"…":v;
    }
    static Set<String> names(JSONObject scene){
        Set<String> out=new LinkedHashSet<>();
        JSONArray a=ScenePresencePolicy.roster(scene);
        for(int i=0;i<a.length();i++)out.add(ScenePresencePolicy.name(a.opt(i)));
        return out;
    }
    static String describe(JSONObject before,JSONObject next){
        if(next==null||next.length()==0)return "";
        List<String> lines=new ArrayList<>();
        for(String[] field:fields){
            String k=field[0];
            if(!next.has(k)||next.isNull(k))continue;
            String old=display(before,k),now=display(next,k);
            if(!old.equals(now))lines.add(field[1]+" • "+old+" → "+now);
        }
        if(next.has("present_npcs")||next.has("present_npcs_json")){
            Set<String> people=names(next),old=names(before);
            if(!people.equals(old))lines.add("NPCs visíveis • "+(old.isEmpty()?"nenhum":String.join(", ",old))+" → "+(people.isEmpty()?"nenhum":String.join(", ",people)));
        }
        for(String[] pair:new String[][]{{"clues","Pistas"},{"threats","Ameaças"},{"pending_consequences","Pendências"}}){
            String k=pair[0];
            JSONArray a=ScenePresencePolicy.array(before.opt(k)),b=ScenePresencePolicy.array(next.opt(k));
            if(a==null)a=ScenePresencePolicy.array(before.opt(k+"_json"));
            if(b==null)b=ScenePresencePolicy.array(next.opt(k+"_json"));
            if(b==null||b.toString().equals(a==null?"[]":a.toString()))continue;
            lines.add(pair[1]+" • "+(a==null?0:a.length())+" → "+b.length()+" (lista atualizada)");
        }
        if(lines.isEmpty())return "Salvar a narração e atualizar o registro desta cena. Nenhuma mudança visível de local, clima, horário ou participantes foi identificada.";
        return String.join("\n",lines);
    }
    private SceneReview(){}
}