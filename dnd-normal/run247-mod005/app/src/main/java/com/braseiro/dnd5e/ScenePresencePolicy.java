package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.text.Normalizer;

/** Structured scene membership is distinct from narrative references and world memory. */
final class ScenePresencePolicy {
    private ScenePresencePolicy(){}
    static String key(String name){return Normalizer.normalize(name==null?"":name,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+"," ").trim();}
    static boolean placeLabel(String name){
        String n=key(name);
        return n.matches("(?:o |a |os |as )?(?:corredor|corredores|salao|sala|quarto|escada|escadas|porta|portas|janela|janelas|cozinha|taverna|estalagem|pousada|entrada|saida|patio|rua|caminho|estrada|balcao|mesa|parede|teto|chao)");
    }
    static String name(Object value){
        if(value instanceof JSONObject){JSONObject o=(JSONObject)value;return o.optString("name",o.optString("label","")).trim();}
        return value instanceof String?((String)value).trim():"";
    }
    static boolean absent(JSONObject n){
        String status=key(n.optString("status",""));
        return n.optInt("active",1)==0||n.optBoolean("left_scene",false)||n.optBoolean("departed",false)
            ||(n.has("present")&&!n.optBoolean("present",false))
            ||status.matches(".*(?:ausente|saiu|partiu|deixou a cena|departed|left scene).*");
    }
    static JSONArray array(Object raw){
        if(raw instanceof JSONArray)return (JSONArray)raw;
        if(raw instanceof String)try{return new JSONArray((String)raw);}catch(Exception ignored){}
        return null;
    }
    static JSONArray roster(JSONObject scene){
        if(scene==null)return new JSONArray();
        JSONArray a=array(scene.opt("present_npcs"));if(a==null)a=array(scene.opt("present_npcs_json"));
        return clean(a);
    }
    static JSONArray clean(JSONArray a){
        LinkedHashMap<String,JSONObject> out=new LinkedHashMap<>();
        if(a!=null)for(int i=0;i<a.length();i++)put(out,a.opt(i));
        return new JSONArray(out.values());
    }
    private static void put(LinkedHashMap<String,JSONObject> out,Object value){
        String name=name(value),k=key(name);
        if(k.isEmpty()||placeLabel(name))return;
        try{
            JSONObject source=value instanceof JSONObject?(JSONObject)value:new JSONObject().put("name",name);
            if(absent(source)){out.remove(k);return;}
            JSONObject o=new JSONObject().put("name",name);
            for(String field:new String[]{"token_uri","role","summary","visual_description","anonymous","transient","group","count","stable_id","present"})
                if(source.has(field)&&!source.isNull(field))o.put(field,source.get(field));
            JSONObject previous=out.get(k);
            if(previous!=null){java.util.Iterator<String> keys=o.keys();while(keys.hasNext()){String field=keys.next();previous.put(field,o.get(field));}o=previous;}
            o.put("name",name);out.put(k,o);
        }catch(Exception ignored){}
    }
    static JSONArray reconcile(JSONObject current,JSONObject envelope){
        JSONObject proposed=envelope==null?null:envelope.optJSONObject("scene_state");
        JSONArray supplied=proposed==null?null:array(proposed.opt("present_npcs"));
        if(supplied==null&&proposed!=null)supplied=array(proposed.opt("present_npcs_json"));
        return reconcile(current,envelope,proposed,supplied);
    }
    /** The committed position, not a rejected movement proposal, controls carry-over. */
    static JSONArray reconcile(JSONObject current,JSONObject envelope,JSONObject acceptedPosition){
        JSONObject proposed=envelope==null?null:envelope.optJSONObject("scene_state");
        JSONArray supplied=proposed==null?null:array(proposed.opt("present_npcs"));
        if(supplied==null&&proposed!=null)supplied=array(proposed.opt("present_npcs_json"));
        return reconcile(current,envelope,acceptedPosition,supplied);
    }
    private static boolean changedPosition(JSONObject before,JSONObject after){
        if(before==null||after==null)return false;
        for(String field:new String[]{"hex_id","location"}){
            String old=key(before.optString(field,"")),next=key(after.optString(field,""));
            if(!old.isEmpty()&&!next.isEmpty()&&!old.equals(next))return true;
        }
        return false;
    }
    private static JSONArray reconcile(JSONObject current,JSONObject envelope,JSONObject acceptedPosition,JSONArray supplied){
        // A new physical location must never inherit the previous room's cast.
        // Only an explicit roster or an explicit present=true update can introduce an NPC there.
        JSONArray base=supplied!=null?supplied:(changedPosition(current,acceptedPosition)?new JSONArray():roster(current));
        LinkedHashMap<String,JSONObject> result=new LinkedHashMap<>();
        boolean moved=changedPosition(current,acceptedPosition);
        JSONArray previous=roster(current);
        String narration=envelope==null?"":envelope.optString("narration","");
        for(int i=0;i<base.length();i++){
            Object entry=base.opt(i);
            // A copied roster from the origin is not independent evidence that
            // its members accompanied the actor into the destination.
            if(moved&&SceneSessionContinuity.containsName(previous,name(entry))
                &&!SceneSessionContinuity.mentions(narration,name(entry))
                &&!(entry instanceof JSONObject&&((JSONObject)entry).optBoolean("present",false)))continue;
            put(result,entry);
        }
        JSONArray updates=envelope==null?null:envelope.optJSONArray("npc_updates");
        if(updates!=null)for(int i=0;i<updates.length();i++){
            JSONObject n=updates.optJSONObject(i);if(n==null)continue;
            String k=key(name(n));if(absent(n)){result.remove(k);continue;}
            if(n.optBoolean("present",false)||result.containsKey(k))put(result,n);
        }
        return new JSONArray(result.values());
    }
    /** One-time repair of the reported saved scene, not a global ban on Abenthy. */
    static JSONArray repairReportedWaystoneCast(JSONObject scene,String latest){
        JSONArray source=roster(scene),out=new JSONArray();
        String hex=key(scene.optString("hex_id","")).replace(" ","");
        boolean waystone=hex.equals("do40")||hex.equals("d040");
        boolean acting=false;
        if(waystone){
            JSONArray actors=NarratedNpcExtractor.extract(latest,24);
            for(int i=0;i<actors.length();i++)if(key(name(actors.opt(i))).equals("abenthy"))acting=true;
        }
        for(int i=0;i<source.length();i++){
            Object n=source.opt(i);
            if(waystone&&!acting&&key(name(n)).equals("abenthy"))continue;
            out.put(n);
        }
        return out;
    }
}
