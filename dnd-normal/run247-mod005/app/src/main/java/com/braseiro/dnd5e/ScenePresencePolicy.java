package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.text.Normalizer;
import java.util.List;
import java.util.regex.Pattern;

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
    static boolean concealed(JSONObject n){
        return n.optBoolean("hidden",false)||!n.optBoolean("visible",true)||!n.optBoolean("revealed",true);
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
            if(absent(source)||concealed(source)){out.remove(k);return;}
            JSONObject o=new JSONObject().put("name",name);
            for(String field:new String[]{"token_uri","role","summary","visual_description","anonymous","transient","group","count","stable_id","present"})
                if(source.has(field)&&!source.isNull(field))o.put(field,source.get(field));
            JSONObject previous=out.get(k);
            if(previous!=null){java.util.Iterator<String> keys=o.keys();while(keys.hasNext()){String field=keys.next();if(!o.optString(field).isEmpty()||!previous.has(field))previous.put(field,o.get(field));}o=previous;}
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
    private static boolean confirmedSamePlace(JSONObject before,JSONObject after){
        if(before==null||after==null)return false;
        String a=key(before.optString("location")),b=key(after.optString("location",before.optString("location")));
        return !a.isEmpty()&&a.equals(b)&&!changedPosition(before,after);
    }
    /** A narrative omission is not an exit. Recognize only direct, foreground departure. */
    static boolean leaves(String narration,String name){
        String n=key(name);
        if(n.isEmpty())return false;
        String q=Pattern.quote(n);
        String raw=ScenePhysicalCast.foreground(narration);
        for(String sentence:raw.split("[.!?;\\n]+")){
            String t=key(sentence);
            if(t.matches(".*\\b(?:talvez|quando|pretende|pretendia|poderia|lembra|conta que|disse que|diz que)\\b.*"))continue;
            if(Pattern.compile("\\b"+q+" (?:entao |finalmente |agora )?(?:sai(?:u)? (?:do|da|de|pela|para|em direcao)|deix(?:a|ou) (?:o salao|a pousada|a taverna|o recinto|a cena|o local|o quarto|o grupo)|partiu|parte (?:para|em direcao)|se retira|retira se|foi embora|morreu|esta morto|esta morta|esta ausente|nao esta presente|saiu$|sai$)\\b").matcher(t).find())return true;
        }
        return false;
    }
    static boolean explicitlyEmpty(String narration){
        String s=key(ScenePhysicalCast.foreground(narration));
        return s.matches(".*\\b(?:todos os npcs deixam a cena|todos os npcs saem|nao ha mais ninguem alem de voces|apenas voces permanecem no salao|o salao fica vazio exceto por voces|o salao fica vazio a excecao de voces)\\b.*");
    }
    private static JSONArray confirmed(LinkedHashMap<String,JSONObject> rows){
        for(JSONObject n:rows.values())try{n.put("present",true);}catch(Exception ignored){}
        return new JSONArray(rows.values());
    }
    private static JSONArray reconcile(JSONObject current,JSONObject envelope,JSONObject acceptedPosition,JSONArray supplied){
        // In the same confirmed physical location, supplied is an update, not
        // replacement. A partial/empty list cannot silently erase a living cast.
        LinkedHashMap<String,JSONObject> result=new LinkedHashMap<>();
        boolean moved=changedPosition(current,acceptedPosition);
        JSONArray previous=roster(current);
        String narration=envelope==null?"":envelope.optString("narration","");
        JSONObject proposed=envelope==null?null:envelope.optJSONObject("scene_state");
        boolean rejectedPlace=changedPosition(acceptedPosition,proposed);
        boolean samePlace=confirmedSamePlace(current,acceptedPosition==null?current:acceptedPosition);
        boolean empty=explicitlyEmpty(narration);
        if(samePlace&&!empty)
            for(int i=0;i<previous.length();i++)put(result,previous.opt(i));
        JSONArray base=rejectedPlace?new JSONArray():(supplied!=null?supplied:(moved?new JSONArray():previous));
        for(int i=0;i<base.length();i++){
            Object entry=base.opt(i);
            // A copied roster from the origin is not independent evidence that
            // its members accompanied the actor into the destination.
            if(moved&&SceneSessionContinuity.containsName(previous,name(entry))
                &&!ScenePhysicalCast.onstage(ScenePhysicalCast.foreground(narration),name(entry))
                &&!(entry instanceof JSONObject&&confirmedSamePlace(acceptedPosition,(JSONObject)entry)
                        &&((JSONObject)entry).has("location")&&((JSONObject)entry).optBoolean("present",false)))continue;
            if(empty&&!ScenePhysicalCast.onstage(ScenePhysicalCast.foreground(narration),name(entry)))continue;
            put(result,entry);
        }
        JSONArray updates=envelope==null?null:envelope.optJSONArray("npc_updates");
        if(updates!=null)for(int i=0;i<updates.length();i++){
            JSONObject n=updates.optJSONObject(i);if(n==null)continue;
            String k=key(name(n));if(absent(n)||concealed(n)){result.remove(k);continue;}
            if((!rejectedPlace&&n.optBoolean("present",false)&&(!empty||ScenePhysicalCast.onstage(ScenePhysicalCast.foreground(narration),name(n))))||result.containsKey(k))put(result,n);
        }
        java.util.Iterator<JSONObject> it=result.values().iterator();
        while(it.hasNext())if(leaves(narration,name(it.next())))it.remove();
        return confirmed(result);
    }

    /** Repair legacy lost membership only from an active known NPC with a
     * matching last observed physical place and recent canonical onstage
     * evidence from the current uninterrupted journal location. Never use a
     * bare mention or a remembered world NPC as presence. */
    static JSONArray recoverLegacy(JSONObject scene,JSONArray candidates,List<JSONObject> journal,String latest,JSONArray heroes){
        LinkedHashMap<String,JSONObject> out=new LinkedHashMap<>();
        JSONArray original=roster(scene);
        for(int i=0;i<original.length();i++)put(out,original.opt(i));
        String place=key(scene.optString("location")),hex=key(scene.optString("hex_id"));
        if(place.isEmpty()||hex.isEmpty()||explicitlyEmpty(latest))return new JSONArray(out.values());
        for(int i=0;candidates!=null&&i<candidates.length();i++){
            JSONObject n=candidates.optJSONObject(i);if(n==null||absent(n))continue;
            String name=name(n),k=key(name);
            if(k.isEmpty()||out.containsKey(k)||SceneSessionContinuity.containsName(heroes,name)
                ||!place.equals(key(n.optString("last_seen")))||!hex.equals(key(n.optString("hex_id"))))continue;
            if(leaves(latest,name))continue;
            boolean seen=ScenePhysicalCast.onstage(ScenePhysicalCast.foreground(latest),name);
            if(!seen&&journal!=null)for(JSONObject row:journal){
                String title=row.optString("title");
                int split=title.lastIndexOf(" • ");
                if(split<0||!key(title.substring(split+3)).equals(place)||!title.startsWith("Dia "+Math.max(1,scene.optInt("day_number",1))+" • "))break;
                String body=row.optString("body");
                int at=body.indexOf("NARRAÇÃO DO MESTRE:");
                if(at<0)break;
                String prose=body.substring(at+"NARRAÇÃO DO MESTRE:".length());
                if(leaves(prose,name)||explicitlyEmpty(prose))break;
                if(ScenePhysicalCast.onstage(ScenePhysicalCast.foreground(prose),name)){seen=true;break;}
            }
            if(seen)put(out,n);
        }
        return confirmed(out);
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

    /** Use only the matching saved frame. Do not carry an old speaker across rooms or turns. */
    static JSONArray tokenRoster(JSONObject scene,JSONObject record,JSONArray heroes,String story,boolean reported)throws Exception{
        LinkedHashMap<String,JSONObject> entries=new LinkedHashMap<>();
        if(!explicitlyEmpty(story)){
            if(ScenePhysicalCast.sameLocation(record,scene)&&SceneActionEvidence.hash(story).equals(record.optString("story_hash"))){
                JSONArray previous=record.optJSONArray("npcs");
                if(previous!=null)for(int i=0;i<previous.length();i++)put(entries,previous.opt(i));
            }
            JSONArray current=roster(scene);
            for(int i=0;i<current.length();i++)put(entries,current.opt(i));
            String place=key(scene.optString("location")),hex=key(scene.optString("hex_id")).replace(" ","");
            if(reported&&entries.get("kote")==null&&(hex.equals("do40")||hex.equals("d040"))
                    &&place.matches("(?:(?:salao|salao principal|interior) (?:da |de )?)?(?:pousada )?(?:marco do percurso|waystone inn)(?: em newarre| newarre)?"))
                put(entries,new JSONObject().put("name","Kote").put("role","Estalajadeiro"));
        }
        // A cached portrait cannot overrule a newer explicit concealment or departure.
        for(String field:new String[]{"present_npcs","present_npcs_json"}){
            JSONArray raw=array(scene.opt(field));
            if(raw==null)continue;
            for(int i=0;i<raw.length();i++){
                JSONObject n=raw.optJSONObject(i);
                if(n!=null&&(absent(n)||concealed(n)))entries.remove(key(name(n)));
            }
            break;
        }
        return visible(entries,scene,heroes,story);
    }
    private static JSONArray visible(LinkedHashMap<String,JSONObject> entries,JSONObject scene,JSONArray heroes,String story)throws Exception{
        JSONArray normalized=SceneNpcRoleAliases.reconcileCast(confirmed(entries),scene);
        JSONArray result=new JSONArray();
        for(int i=0;i<normalized.length();i++){
            JSONObject n=normalized.optJSONObject(i);if(n==null)continue;
            String who=name(n);
            if(!SceneSessionContinuity.containsName(heroes,who)&&!leaves(story,who))result.put(n);
        }
        return result;
    }
    /** Only direct speech in the foreground can fill an omitted speaker.
     * Memory, reported speech, remote threads and mere references are not arrivals. */
    static JSONArray withSpeakers(JSONArray accepted,JSONObject scene,JSONObject envelope,JSONArray heroes)throws Exception{
        String story=envelope.optString("narration","");
        if(explicitlyEmpty(story)||changedPosition(scene,envelope.optJSONObject("scene_state")))return accepted;
        LinkedHashMap<String,JSONObject> entries=new LinkedHashMap<>();
        for(int i=0;i<accepted.length();i++)put(entries,accepted.opt(i));
        java.util.Set<String> removed=new java.util.HashSet<>();
        JSONObject state=envelope.optJSONObject("scene_state");
        for(JSONArray updates:new JSONArray[]{envelope.optJSONArray("npc_updates"),state==null?null:array(state.opt("present_npcs")),state==null?null:array(state.opt("present_npcs_json"))}){
            if(updates==null)continue;
            for(int i=0;i<updates.length();i++){
                JSONObject n=updates.optJSONObject(i);
                if(n!=null&&(absent(n)||concealed(n)))removed.add(key(SceneNpcRoleAliases.canonicalName(name(n),scene)));
            }
        }
        java.util.regex.Matcher speaker=Pattern.compile("(?m)^[ \\t]*(?:[—–-][ \\t]*)?(?:\\*\\*)?([\\p{Lu}][\\p{L}'’-]*(?:[ \\t]+(?:d[aeo] |dos |das )?[\\p{Lu}][\\p{L}'’-]*){0,3})(?:\\*\\*)?:[ \\t]*(?:\\*\\*)?[ \\t]*[—–“\"-]\\s*\\S").matcher(ScenePhysicalCast.foreground(story));
        while(speaker.find()){
            String who=SceneNpcRoleAliases.canonicalName(speaker.group(1),scene),k=key(who);
            if(k.matches("narracao|mestre|narrador|grupo|jogador|voce|voces|npc|companhia|sistema|teste|resultado|acao|enquanto isso")
                    ||NpcIdentityNormalizer.isReservedPlayerAlias(who)||removed.contains(k)||entries.containsKey(k)
                    ||SceneSessionContinuity.containsName(heroes,who)||leaves(story,who))continue;
            put(entries,who);
        }
        return visible(entries,scene,heroes,story);
    }
}
