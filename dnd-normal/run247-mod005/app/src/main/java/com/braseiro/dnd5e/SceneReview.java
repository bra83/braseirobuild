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
    static boolean hasVisibleChanges(JSONObject before,JSONObject next){
        return !visibleChangeLines(before,next).isEmpty();
    }
    private static List<String> visibleChangeLines(JSONObject before,JSONObject next){
        List<String> lines=new ArrayList<>();
        if(next==null||next.length()==0)return lines;
        JSONObject safeBefore=before==null?new JSONObject():before;
        for(String[] field:fields){
            String k=field[0];
            if(!next.has(k)||next.isNull(k))continue;
            String old=display(safeBefore,k),now=display(next,k);
            if(!old.equals(now))lines.add(field[1]+" • "+old+" → "+now);
        }
        if(next.has("present_npcs")||next.has("present_npcs_json")){
            Set<String> people=names(next),old=names(safeBefore);
            if(!people.equals(old))lines.add("NPCs visíveis • "+(old.isEmpty()?"nenhum":String.join(", ",old))+" → "+(people.isEmpty()?"nenhum":String.join(", ",people)));
        }
        for(String[] pair:new String[][]{{"clues","Pistas"},{"threats","Ameaças"},{"pending_consequences","Pendências"}}){
            String k=pair[0];
            JSONArray a=ScenePresencePolicy.array(safeBefore.opt(k)),b=ScenePresencePolicy.array(next.opt(k));
            if(a==null)a=ScenePresencePolicy.array(safeBefore.opt(k+"_json"));
            if(b==null)b=ScenePresencePolicy.array(next.opt(k+"_json"));
            if(b==null||b.toString().equals(a==null?"[]":a.toString()))continue;
            lines.add(pair[1]+" • "+(a==null?0:a.length())+" → "+b.length()+" (lista atualizada)");
        }
        return lines;
    }
    static String describe(JSONObject before,JSONObject next){
        if(next==null||next.length()==0)return "";
        List<String> lines=visibleChangeLines(before,next);
        if(lines.isEmpty())return "Salvar a narração e atualizar o registro desta cena. Nenhuma mudança visível de local, clima, horário ou participantes foi identificada.";
        return String.join("\n",lines);
    }
    static String describeEnvelope(JSONObject beforeScene,JSONObject envelope){
        if(envelope==null)return "";
        List<String> lines=new ArrayList<>();
        lines.addAll(visibleChangeLines(beforeScene,envelope.optJSONObject("scene_state")));
        JSONArray updates=envelope.optJSONArray("state_updates");
        if(updates!=null){
            for(int i=0;i<updates.length();i++){
                JSONObject u=updates.optJSONObject(i);
                if(u==null)continue;
                String who=u.optString("character",u.optString("name","Herói")).trim();
                List<String> parts=new ArrayList<>();
                if(u.has("hp_delta")&&u.optInt("hp_delta",0)!=0){
                    int d=u.optInt("hp_delta");
                    parts.add("PV "+(d>0?"+":"")+d);
                }
                String resName=u.optString("resource_name",u.optString("resource","")).trim();
                if(!resName.isEmpty()){
                    int rd=u.optInt("resource_delta",u.optInt("delta",0));
                    parts.add(resName+(rd!=0?(": "+(rd>0?"+":"")+rd):" atualizado"));
                }
                String addItem=u.optString("add_item",u.optString("item_gained","")).trim();
                if(!addItem.isEmpty())parts.add("item recebido: "+addItem);
                String removeItem=u.optString("remove_item",u.optString("item_lost","")).trim();
                if(!removeItem.isEmpty())parts.add("item removido: "+removeItem);
                String condition=u.optString("add_condition",u.optString("condition","")).trim();
                if(!condition.isEmpty())parts.add("condição: "+condition);
                if(u.has("spell_slot_level")&&u.optInt("spell_slot_level",0)>0){
                    parts.add("espaço de magia nível "+u.optInt("spell_slot_level"));
                }
                if(u.has("gold_delta")&&u.optInt("gold_delta",0)!=0){
                    int gd=u.optInt("gold_delta");
                    parts.add("moedas "+(gd>0?"+":"")+gd);
                }
                if(!parts.isEmpty())lines.add(who+" • "+String.join(", ",parts));
                else lines.add(who+" • ficha atualizada");
            }
        }
        JSONObject combat=envelope.optJSONObject("combat");
        if(combat!=null&&!"none".equalsIgnoreCase(combat.optString("action","none"))){
            lines.add("Combate • "+combat.optString("action"));
        }
        JSONObject tick=envelope.optJSONObject("_local_tick");
        if(tick!=null&&tick.optInt("hours_advanced",0)>0){
            lines.add("Tempo • avanço de "+tick.optInt("hours_advanced")+" hora(s)");
        }
        for(String[] meta:new String[][]{{"npc_updates","NPC(s)"},{"knowledge_updates","Fato(s)"},{"quest_updates","Missão(ões)"},{"clock_updates","Relógio(s)"},{"journal_updates","Diário"},{"map_updates","Mapa"}}){
            JSONArray arr=envelope.optJSONArray(meta[0]);
            if(arr!=null&&arr.length()>0)lines.add(meta[1]+" • "+arr.length()+" atualização(ões)");
        }
        return String.join("\n",lines);
    }
    private SceneReview(){}
}