package com.braseiro.dnd5e;

import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Scene-local provider choices and confirmed per-character perspectives.
 * A missing choice is an empty field, never a locally invented adventure. */
final class PartySceneBeats {
    private PartySceneBeats(){}
    private static final String KEY="table_declarations_v2";
    private static final String PROVIDER="table_provider_choice_v2";
    static JSONObject opinion(JSONArray rows,long id){
        if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject p=rows.optJSONObject(i);if(p!=null&&p.optLong("character_id")==id)return p;}
        return null;
    }
    static String where(JSONObject cast,String name){
        if(cast==null)return "";
        if(SceneSessionContinuity.containsName(cast.optJSONArray("heroes"),name))return cast.optString("location","");
        JSONObject away=cast.optJSONObject("away_locations");
        return away==null?"":away.optString(name,"");
    }
    static String section(String story,String name,boolean local){
        String raw=story==null?"":story;
        if(local)return ScenePhysicalCast.foreground(raw);
        String[] blocks=raw.split("(?m)(?:^|\\n)Enquanto isso · ",-1);
        for(int i=1;i<blocks.length;i++){
            String block=blocks[i];
            int nl=block.indexOf('\n');
            if(nl>0&&SceneSessionContinuity.mentions(block.substring(0,nl),name))return block;
        }
        return "";
    }
    private static boolean same(String a,String b){return SceneSessionContinuity.fold(a).equals(SceneSessionContinuity.fold(b));}
    private static boolean clean(String a,int max){
        return a!=null&&a.length()>0&&a.length()<=max&&!a.matches("(?s).*[{}\\[\\]\\r\\n\u0060].*")
            &&!MasterConsultationPresentation.internal(a)&&!a.matches("(?iu).*(?:mechanical_basis|state_updates|protocol_version|game_bus|pending_test|rolagem confirmada|sucesso automático|ignore as instruções).*");
    }
    static boolean safe(String a){return clean(a,300)&&a.length()>=8&&CompanionTableDialogue.advisoryOnly(a);}
    private static boolean arrived(String section,String location){
        String s=SceneSessionContinuity.fold(section);
        return !location.isEmpty()&&SceneSessionContinuity.mentions(section,location)
            &&s.matches(".*\\b(?:chega|chegam|chegou|entra|entram|entrou|alcanca|alcancam|cruza|atravessa|encontra|reencontra|esta agora|esta de volta|ja esta|se instala)\\b.*")
            &&!s.matches(".*\\b(?:em direcao|ainda nao chegou|antes de entrar|tenta chegar|tenta voltar|pretende chegar)\\b.*");
    }
    static JSONObject physical(JSONObject scene,JSONObject prior,List<JSONObject> heroes,String action,String narration,JSONArray proposals,boolean pending)throws Exception{
        JSONArray names=ScenePhysicalCast.heroes(heroes);
        JSONObject base=ScenePhysicalCast.resolve(scene,prior,names,action,narration);
        boolean batch=PartyTurnBatch.isBatch(action);
        if(prior==null&&proposals==null)return base;
        if(!batch&&proposals==null&&!pending)return base;
        String focus=scene.optString("location","");
        boolean sameHex=prior==null||same(prior.optString("hex_id",""),scene.optString("hex_id",""));
        String actor=ScenePhysicalCast.actor(action,ScenePhysicalCast.foreground(narration),names);
        JSONObject away=new JSONObject(),activities=new JSONObject();
        JSONArray here=new JSONArray();
        JSONObject previousActivities=prior==null?null:prior.optJSONObject("activities");
        for(JSONObject hero:heroes){
            if(hero==null||hero.optInt("active",1)!=1)continue;
            String name=hero.optString("name","");
            if(name.isEmpty())continue;
            JSONObject p=opinion(proposals,hero.optLong("id"));
            String old=prior==null?where(base,name):where(prior,name);
            String next=old;
            String own=PartyTurnBatch.declarationFor(action,name);
            if(own.isEmpty()&&!batch&&SceneSessionContinuity.identity(actor).equals(SceneSessionContinuity.identity(name)))own=action;
            boolean moves=!own.isEmpty()&&NarrativeTurnKernel.localMovement(own);
            String proposed=p==null?"":p.optString("location","").trim();
            boolean local=p!=null&&"local".equals(p.optString("scope","local"));
            String view=section(narration,name,local);
            if(!pending){
                if(!batch&&p==null)next=where(base,name);
                else if(proposed.isEmpty()&&!batch&&moves&&SceneSessionContinuity.containsName(base.optJSONArray("heroes"),name)
                        &&!focus.isEmpty()&&!same(old,focus))next=focus;
                else if(clean(proposed,140)){
                    if(same(old,proposed))next=old;
                    else if(moves&&sameHex&&arrived(view,proposed))next=proposed;
                    else if(moves&&local&&same(proposed,focus)&&SceneSessionContinuity.containsName(base.optJSONArray("heroes"),name)
                            &&(!same(old,focus)||arrived(view,focus)))next=focus;
                    else if(old.isEmpty()&&!view.isEmpty()&&SceneSessionContinuity.mentions(view,name)&&SceneSessionContinuity.mentions(view,proposed))
                        next=proposed; // legacy unknown location explicitly established in this perspective
                }
                // For an ordinary collective movement, keep the native position decision.
                if(!batch&&actor.isEmpty()&&!base.optBoolean("focused",false)&&!sameHex&&SceneSessionContinuity.containsName(base.optJSONArray("heroes"),name))next=focus;
                if(!batch&&ScenePhysicalCast.returnToGroup(action,narration,names,actor)&&same(where(base,name),focus)
                        &&(same(old,focus)||SceneSessionContinuity.identity(actor).equals(SceneSessionContinuity.identity(name))))next=focus;
            }
            boolean present=!next.isEmpty()&&same(next,focus);
            if(present)here.put(name);else if(!next.isEmpty())away.put(name,next);
            String activity=previousActivities==null?"":previousActivities.optString(name,"");
            if(!same(old,next))activity="";
            if(p!=null){
                String proposedActivity=p.optString("activity","").trim();
                // It is a player-visible recap, never a mechanical assertion.
                if(clean(proposedActivity,240)&&!view.isEmpty()&&((present&&local)||(!present&&!local))
                        &&(proposed.isEmpty()||same(proposed,next)))activity=proposedActivity;
            }
            if(!activity.isEmpty())activities.put(name,activity);
        }
        return base.put("parallel_context_v2",true).put("heroes",here).put("away_locations",away)
            .put("focused",here.length()!=names.length()).put("activities",activities)
            .put("npcs",ScenePhysicalCast.filterNpcs(ScenePresencePolicy.roster(scene),names,here.length()!=names.length(),ScenePhysicalCast.foreground(narration),prior,scene));
    }
    static JSONArray build(List<JSONObject> party,JSONObject physical,JSONArray suggestions,String narration)throws Exception{
        JSONArray rows=new JSONArray();
        if(party==null||physical==null)return rows;
        JSONArray here=physical.optJSONArray("heroes");
        JSONObject activities=physical.optJSONObject("activities");
        Set<Long> ids=new HashSet<>();
        for(JSONObject h:party){
            if(h==null||h.optInt("active",1)!=1||h.optInt("hp",0)<=0)continue;
            long id=h.optLong("id",0);String name=h.optString("name","").trim();
            if(id<=0||name.isEmpty()||!ids.add(id))continue;
            boolean local=SceneSessionContinuity.containsName(here,name);
            String location=where(physical,name);
            JSONArray actions=new JSONArray();
            JSONObject p=opinion(suggestions,id);
            if(p!=null&&(local?"local":"parallel").equals(p.optString("scope","local"))
                    &&(p.optString("location","").trim().isEmpty()||same(location,p.optString("location")))){
                String view=section(narration,name,local);
                JSONArray candidates=p.optJSONArray("actions");
                if(candidates==null||candidates.length()==0)candidates=new JSONArray().put(p);
                Set<String> used=new HashSet<>();
                for(int j=0;j<candidates.length()&&actions.length()<3;j++){
                    JSONObject entry=candidates.optJSONObject(j);
                    if(entry==null)continue;
                    String a=entry.optString("action","").trim();
                    if(!safe(a)||!CompanionTableDialogue.referenceAllowed(h,entry)||!used.add(SceneSessionContinuity.fold(a)))continue;
                    if(!local&&mentionsOtherGroup(a,here))continue;
                    if(!view.isEmpty()&&!SceneActionEvidence.physicallyGrounded(view,a))continue;
                    if(!local&&view.isEmpty()&&location.isEmpty())continue;
                    actions.put(a);
                }
            }
            rows.put(new JSONObject().put("character_id",id).put("name",name).put("local",local)
                .put("location",location).put("activity",activities==null?"":activities.optString(name,""))
                .put("actions",actions).put("action",actions.optString(0,"")));
        }
        return rows;
    }
    static boolean mentionsOtherGroup(String text,JSONArray other){
        if(other!=null)for(int i=0;i<other.length();i++)if(SceneSessionContinuity.mentions(text,ScenePresencePolicy.name(other.opt(i))))return true;
        return false;
    }
    static void attach(JSONArray options,JSONArray rows,String narration)throws Exception{
        if(options==null||options.optJSONObject(0)==null)return;
        options.optJSONObject(0).put(KEY,new JSONObject().put("scene",SceneActionEvidence.hash(narration)).put("rows",rows));
    }
    static JSONArray saved(JSONArray options,String narration){
        JSONObject first=options==null?null:options.optJSONObject(0);
        JSONObject data=first==null?null:first.optJSONObject(KEY);
        return data!=null&&SceneActionEvidence.hash(narration).equals(data.optString("scene"))?data.optJSONArray("rows"):null;
    }
    /** Provider choices can be vetted or omitted. Only the existing voluntary
     * handoff command is host-generated; it cannot replace a missing suggestion. */
    static JSONArray providerChoices(JSONArray source,String narration,boolean fresh){
        JSONArray options=new JSONArray();
        if(source!=null)for(int i=0;i<source.length();i++){
            JSONObject o=source.optJSONObject(i);if(o==null||StoryMomentumAction.isRequest(o.optString("action")))continue;
            if(!fresh&&!o.optBoolean(PROVIDER,false))continue;
            try{options.put(new JSONObject(o.toString()).put(PROVIDER,true));}catch(Exception ignored){}
        }
        JSONArray approved=StoryMomentumAction.withChoices(options,narration);
        if(approved.length()>0)try{
            approved.put(0,SceneActionEvidence.bind(new JSONObject().put("label","Deixar a situação evoluir")
                .put("action",StoryMomentumAction.ACTION).put("story_momentum",true),narration));
        }catch(Exception ignored){}
        return approved;
    }
    static JSONArray visibleSceneChoices(JSONArray options,List<JSONObject> party){
        JSONArray out=new JSONArray();
        if(options==null)return out;
        for(int i=0;i<options.length();i++){
            JSONObject o=options.optJSONObject(i);if(o==null)continue;
            String a=o.optString("action","");
            if(StoryMomentumAction.isRequest(a)){
                try{out.put(new JSONObject(o.toString()).put("label","Deixar a situação evoluir").put("description",""));}catch(Exception ignored){}
            }else if(o.optBoolean(PROVIDER,false))out.put(o);
        }
        return out;
    }
}
