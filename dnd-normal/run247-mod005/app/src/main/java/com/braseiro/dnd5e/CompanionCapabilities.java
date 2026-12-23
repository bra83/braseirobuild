package com.braseiro.dnd5e;

import java.util.*;
import org.json.*;

/** Read-only, per-character affordance context. Unlike the UI summary it keeps
 * powers, spell preparation and resource balances separately, never inventing
 * abilities from a class name or using a generic class action template. */
final class CompanionCapabilities {
    private CompanionCapabilities(){}
    static final String[] FEATURE_FIELDS={"features","class_features","subclass_features","species_features","feats","class_traits","traits","wild_shape_forms","wild_shape_known_forms","known_forms"};
    static final String[] SPELL_FIELDS={"spells","prepared_spells","always_prepared_spells","known_spells","cantrips","spellbook","spellcasting"};
    static final String[] RESOURCE_FIELDS={"class_resources","subclass_resources","species_resources","feat_resources","volo_feat_resources"};
    static final String[] SKILL_FIELDS={"skills","skills_display","proficiencies"};
    static JSONObject sheet(JSONObject hero){
        JSONObject s=hero.optJSONObject("sheet_json");
        if(s!=null)return s;
        try{return new JSONObject(hero.optString("sheet_json","{}"));}catch(Exception ignored){return new JSONObject();}
    }
    static String value(JSONObject data,String key){
        Object o=data.opt(key);
        return o==null||o==JSONObject.NULL?"":String.valueOf(o).trim();
    }
    static boolean contains(JSONObject hero,JSONObject sheet,String[] keys,String name){
        for(String key:keys)if(SceneSessionContinuity.mentions(value(hero,key),name)||SceneSessionContinuity.mentions(value(sheet,key),name))return true;
        return false;
    }
    private static String limited(String s,int max){return s.length()<=max?s:s.substring(0,max)+"…";}
    private static void addFields(JSONObject out,JSONObject hero,JSONObject sheet,String[] fields,int limit)throws Exception{
        for(String field:fields){
            String top=value(hero,field),nested=value(sheet,field);
            if(!top.isEmpty()&&!"[]".equals(top)&&!"{}".equals(top))out.put(field,limited(top,limit));
            if(!nested.isEmpty()&&!"[]".equals(nested)&&!"{}".equals(nested)&&!nested.equals(top))
                out.put(out.has(field)?"sheet_"+field:field,limited(nested,limit));
        }
    }
    static JSONObject project(JSONObject hero)throws Exception{
        JSONObject s=sheet(hero),out=new JSONObject();
        out.put("character_id",hero.optLong("id")).put("name",hero.optString("name"))
            .put("class_name",hero.optString("class_name")).put("level",hero.optInt("level"))
            .put("hp",hero.optInt("hp")).put("species",hero.optString("species"));
        addFields(out,hero,s,FEATURE_FIELDS,1400);
        addFields(out,hero,s,SPELL_FIELDS,2400);
        addFields(out,hero,s,SKILL_FIELDS,1000);
        addFields(out,hero,s,new String[]{"subclass","subclass_name","personality","notes","equipment","conditions"},1000);
        JSONObject resources=new JSONObject();
        for(String bucket:RESOURCE_FIELDS){
            JSONObject entries=s.optJSONObject(bucket);if(entries==null)entries=hero.optJSONObject(bucket);
            if(entries==null)continue;
            Iterator<String> keys=entries.keys();
            while(keys.hasNext()){
                String key=keys.next();JSONObject v=entries.optJSONObject(key);
                if(v==null||resources.length()>=36)continue;
                JSONObject item=new JSONObject().put("label",v.optString("label",key.replace('_',' ')));
                if(v.has("current"))item.put("current",v.optInt("current"));
                if(v.has("max"))item.put("max",v.optInt("max"));
                resources.put(key,item);
            }
        }
        out.put("resources",resources);
        for(String key:new String[]{"spell_slots_current","spell_slots_max","pact_magic"})if(s.has(key))out.put(key,s.opt(key));
        JSONArray inv=s.optJSONArray("inventory_ledger"),items=new JSONArray();
        if(inv!=null)for(int i=0;i<inv.length()&&items.length()<40;i++){
            JSONObject item=inv.optJSONObject(i);
            if(item!=null&&item.optInt("quantity")>0&&!item.optString("name").isEmpty())
                items.put(new JSONObject().put("name",item.optString("name")).put("quantity",item.optInt("quantity")));
        }
        if(inv!=null)out.put("available_inventory",items);
        return out;
    }
    static String prompt(List<JSONObject> heroes){
        JSONArray catalog=new JSONArray();
        if(heroes!=null)for(JSONObject h:heroes)try{
            if(h!=null&&h.optInt("active",1)==1&&h.optInt("hp",0)>0)catalog.put(project(h));
        }catch(Exception ignored){}
        return "\nCAPACIDADES REGISTRADAS POR PERSONAGEM — fonte para criar propostas, não autorização de uso. "
            +"Consulte as habilidades, magias, formas conhecidas, itens e recursos de CADA ficha abaixo antes de escolher uma oportunidade. "
            +"Escolha somente capacidades registradas e disponíveis; saldo ausente não comprova disponibilidade. Copie nas propostas o nome exato da magia, o nome da habilidade ou a chave do recurso. "
            +"Não confunda magia conhecida com preparada; o Bárbara confirma o procedimento e os custos ao executar. "
            +"Não recite o catálogo ao jogador.\n"+catalog+"\n";
    }
    private static String resourceIdentity(String raw){
        String s=SceneSessionContinuity.fold(raw==null?"":raw).replace('_',' ').trim();
        if(s.equals("wild shape")||s.equals("forma selvagem"))return "wild shape";
        if(s.equals("focus")||s.equals("focus points")||s.equals("foco")||s.equals("pontos de foco"))return "focus";
        if(s.equals("rage")||s.equals("furia"))return "rage";
        if(s.equals("stonecunning")||s.equals("stone cunning")||s.equals("conhecimento das pedras"))return "stone cunning";
        return s;
    }
    // null means no tracked balance. Matching an exhausted entry must never
    // fall through to a prose description of the same resource.
    static Boolean resourceBalance(JSONObject hero,JSONObject s,String name){
        String target=resourceIdentity(name);boolean found=false,available=true;
        for(String bucket:RESOURCE_FIELDS){
            JSONObject res=s.optJSONObject(bucket);if(res==null)res=hero.optJSONObject(bucket);
            if(res==null)continue;
            Iterator<String> keys=res.keys();
            while(keys.hasNext()){
                String key=keys.next();JSONObject entry=res.optJSONObject(key);if(entry==null)continue;
                if(!target.equals(resourceIdentity(key))&&!target.equals(resourceIdentity(entry.optString("label"))))continue;
                found=true;available &= entry.has("current")&&entry.optInt("current")>0;
            }
        }
        return found?Boolean.valueOf(available):null;
    }
    static boolean exhaustedResourceMentioned(JSONObject hero,String text){
        JSONObject s=sheet(hero);
        for(String bucket:RESOURCE_FIELDS){
            JSONObject entries=s.optJSONObject(bucket);if(entries==null)entries=hero.optJSONObject(bucket);
            if(entries==null)continue;
            Iterator<String> keys=entries.keys();
            while(keys.hasNext()){
                String key=keys.next();JSONObject e=entries.optJSONObject(key);
                if(e==null||!e.has("current")||e.optInt("current")>0)continue;
                String k=resourceIdentity(key),label=e.optString("label","");
                if(SceneSessionContinuity.mentions(text,key)||SceneSessionContinuity.mentions(text,label)
                    ||("wild shape".equals(k)&&SceneSessionContinuity.mentions(text,"Forma Selvagem"))
                    ||("focus".equals(k)&&SceneSessionContinuity.mentions(text,"Pontos de Foco"))
                    ||("rage".equals(k)&&SceneSessionContinuity.mentions(text,"Fúria")))return true;
            }
        }
        return false;
    }
    static boolean referenceAllowed(JSONObject hero,JSONObject proposal){
        if(hero==null||proposal==null)return false;
        String kind=SceneSessionContinuity.fold(proposal.optString("reference_kind","none"));
        String name=proposal.optString("reference_name","").trim();
        if(kind.matches("(?:none|nenhum|nenhuma|nao se aplica|n a|null)?")
                &&SceneSessionContinuity.fold(name).matches("(?:none|nenhum|nenhuma|nao se aplica|n a|null)?"))return true;
        if(name.isEmpty())return false;
        JSONObject s=sheet(hero);
        if("spell".equals(kind)||"magia".equals(kind)){
            return contains(hero,s,SPELL_FIELDS,name);
        }
        if("item".equals(kind)){
            JSONArray ledger=s.optJSONArray("inventory_ledger");
            if(ledger==null)return contains(hero,s,new String[]{"equipment","inventory"},name);
            for(int i=0;i<ledger.length();i++){
                JSONObject item=ledger.optJSONObject(i);
                if(item!=null&&item.optInt("quantity",0)>0&&SceneSessionContinuity.identity(name).equals(SceneSessionContinuity.identity(item.optString("name"))))return true;
            }
            return false;
        }
        if("skill".equals(kind)||"pericia".equals(kind))return contains(hero,s,SKILL_FIELDS,name);
        if("feature".equals(kind)||"resource".equals(kind)||"habilidade".equals(kind)){
            Boolean balance=resourceBalance(hero,s,name);
            if(balance!=null)return balance;
            boolean recorded=contains(hero,s,FEATURE_FIELDS,name)||contains(hero,s,new String[]{"notes"},name);
            // Shadow arts can spend a limited focus point without being an
            // ordinary prepared spell. Only use this rule when the actual
            // character sheet records the feature and a focus balance.
            if(recorded&&SceneSessionContinuity.fold(name).equals("escuridao")){
                Boolean focus=resourceBalance(hero,s,"focus");
                if(focus!=null)return focus;
            }
            return recorded;
        }
        return false;
    }
}
