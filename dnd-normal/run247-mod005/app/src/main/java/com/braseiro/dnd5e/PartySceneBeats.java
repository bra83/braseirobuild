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
    /** The host's confirmed location takes precedence over a model's scope label. */
    static boolean matchesPlace(JSONObject proposal,boolean local,String location){
        if(proposal==null)return false;
        String proposed=proposal.optString("location","").trim();
        if(!proposed.isEmpty())return !location.isEmpty()&&same(location,proposed);
        return (local?"local":"parallel").equals(proposal.optString("scope","local"));
    }
    static JSONArray scopedOpinions(JSONArray proposals,List<JSONObject> heroes,JSONObject physical)throws Exception{
        if(proposals==null)return null;
        JSONArray out=new JSONArray();
        for(JSONObject hero:heroes){
            JSONObject p=opinion(proposals,hero.optLong("id"));
            String name=hero.optString("name"),location=where(physical,name);
            boolean local=SceneSessionContinuity.containsName(physical.optJSONArray("heroes"),name);
            if(matchesPlace(p,local,location))
                out.put(new JSONObject(p.toString()).put("scope",local?"local":"parallel"));
        }
        return out;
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
        prior=ScenePhysicalCast.reconcileSharedLocation(prior,names);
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
            boolean local=!proposed.isEmpty()?same(proposed,focus):p!=null&&"local".equals(p.optString("scope","local"));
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
            if(!same(old,next)||!own.isEmpty())activity="";
            if(p!=null){
                String proposedActivity=p.optString("activity","").trim();
                // It is a player-visible recap, never a mechanical assertion.
                if(clean(proposedActivity,240)&&!view.isEmpty()&&matchesPlace(p,present,next))activity=proposedActivity;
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
            JSONArray actions=new JSONArray(),details=new JSONArray();
            JSONObject p=opinion(suggestions,id);
            String view=section(narration,name,local);
            boolean matching=matchesPlace(p,local,location);
            if(matching){
                JSONArray candidates=p.optJSONArray("actions");
                if(candidates==null||candidates.length()==0)candidates=new JSONArray().put(p);
                Set<String> used=new HashSet<>();
                for(int j=0;j<candidates.length()&&actions.length()<PartyActionOwnership.MAX_CHOICES;j++){
                    JSONObject entry=candidates.optJSONObject(j);
                    if(entry==null&&candidates.opt(j) instanceof String)
                        entry=new JSONObject().put("action",candidates.optString(j));
                    if(entry==null)continue;
                    String a=PartyActionOwnership.actionFor(entry.optString("action",""),name,party);
                    String activity=activities==null?"":activities.optString(name,"");
                    if(!PartyActionOwnership.continuationAllowed(a,activity)||SceneSessionContinuity.selfConversation(new JSONObject().put("action",a),name))continue;
                    if(!safe(a)||!CompanionTableDialogue.referenceAllowed(h,entry)||CompanionCapabilities.exhaustedResourceMentioned(h,a)||!used.add(SceneSessionContinuity.fold(a)))continue;
                    if(!local&&mentionsOtherGroup(a,here))continue;
                    if(!view.isEmpty()&&!SceneActionEvidence.physicallyGrounded(view,a))continue;
                    if(!local&&view.isEmpty()&&location.isEmpty())continue;
                    actions.put(a);
                    JSONObject detail=new JSONObject().put("action",a);
                    for(String field:new String[]{"reference_kind","reference_name","reason","cost_risk"}){
                        String v=entry.optString(field,"").trim();
                        if(v.isEmpty()&&"reason".equals(field))v=entry.optString("reason_observed","").trim();
                        if(clean(v,240)&&(!(!local&&mentionsOtherGroup(v,here))))detail.put(field,v);
                    }
                    details.put(detail);
                }
            }
            // Compatibility with a Gemini response where the companion
            // actually spoke a proposal but omitted its structured action.
            // This is verbatim provider content, not a native invented idea.
            if(actions.length()==0&&(p==null||matching)&&(!local?(!view.isEmpty()&&!location.isEmpty()):true)){
                String speech=matching?p.optString("speech","").trim():"";
                if(!isSuggestion(speech))speech=spokenSuggestion(view,name);
                if(isSuggestion(speech)&&safe(speech)&&!CompanionCapabilities.exhaustedResourceMentioned(h,speech)&&(!(!local&&mentionsOtherGroup(speech,here)))
                        &&(p==null||CompanionTableDialogue.referenceAllowed(h,p))){
                    String declaration="Tento executar a proposta: "+speech.replace('?','.');
                    if(safe(declaration)&&SceneActionEvidence.physicallyGrounded(view,declaration)){
                        JSONObject detail=new JSONObject().put("action",declaration).put("label",speech);
                        if(p!=null)for(String key:new String[]{"reference_kind","reference_name"}){
                            String v=p.optString(key,"");if(clean(v,140))detail.put(key,v);
                        }
                        actions.put(declaration);details.put(detail);
                    }
                }
            }
            rows.put(new JSONObject().put("character_id",id).put("name",name).put("local",local)
                .put("location",location).put("activity",activities==null?"":activities.optString(name,""))
                .put("actions",actions).put("suggestions",details).put("action",actions.optString(0,"")));
        }
        return rows;
    }
    /** Rebuild the visible per-hero list from the exact scene ticket. This
     * also repairs v6.7.13 rows without rewriting the campaign or assigning
     * an unowned foreground suggestion to the selected portrait. */
    static JSONArray displayRows(List<JSONObject> party,JSONObject physical,JSONArray options,String narration)throws Exception{
        JSONArray rows=build(party,physical,null,narration),stored=saved(options,narration);
        JSONArray here=physical.optJSONArray("heroes");
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i),old=opinion(stored,row.optLong("character_id"));
            if(old==null||!same(row.optString("name"),old.optString("name"))||!same(row.optString("location"),old.optString("location"))
                    ||(row.optString("location").isEmpty()&&row.optBoolean("local")!=old.optBoolean("local")))continue;
            JSONArray actions=old.optJSONArray("actions"),details=old.optJSONArray("suggestions");
            if(row.optString("activity").isEmpty())row.put("activity",old.optString("activity"));
            if(actions==null||actions.length()==0)continue;
            JSONArray spokenActions=row.getJSONArray("actions"),spokenDetails=row.getJSONArray("suggestions");
            row.put("actions",new JSONArray()).put("suggestions",new JSONArray()).put("action","");
            for(int j=0;j<actions.length();j++){
                JSONObject detail=details==null?null:details.optJSONObject(j);
                String raw=actions.optString(j,"");
                if(detail==null||!raw.equals(detail.optString("action")))detail=new JSONObject().put("action",raw);
                addDisplayed(row,detail,party,here,narration);
            }
            if(row.getJSONArray("actions").length()==0)for(int j=0;j<spokenActions.length();j++){
                JSONObject detail=spokenDetails.optJSONObject(j);
                if(detail!=null)addDisplayed(row,detail,party,here,narration);
            }
        }
        if(options!=null)for(int i=0;i<options.length();i++){
            JSONObject option=options.optJSONObject(i);
            if(option==null||!option.optBoolean(PROVIDER,false)||!SceneActionEvidence.ticketMatches(option,narration)
                    ||StoryMomentumAction.isRequest(option.optString("action")))continue;
            JSONObject target=PartyActionOwnership.owner(option,rows,party);
            if(target==null)continue; // No guessing based on the selected avatar.
            JSONObject detail=new JSONObject().put("action",option.optString("action"))
                .put("label",option.optString("label")).put("reason",option.optString("description"));
            addDisplayed(target,detail,party,here,narration);
        }
        filterLocal(rows,physical);
        return rows;
    }

    static final String PRESENCE_RULE="Nas opções use apenas interlocutores presentes em present_npcs e heróis locais. Um atendente não implica clientes. Sem outros ocupantes, não proponha avaliar reações de terceiros. Vigiar possíveis chegadas é diferente de presumir uma plateia.\n";

    static boolean grounded(JSONObject detail,JSONArray npcs){
        if(npcs==null||detail==null)return true;
        String roster="";
        int outsiders=0;
        for(int i=0;i<npcs.length();i++){
            Object v=npcs.opt(i);
            String name=SceneSessionContinuity.fold(ScenePresencePolicy.name(v));
            String role=v instanceof JSONObject?SceneSessionContinuity.fold(((JSONObject)v).optString("role")):"";
            String entry=name+" "+role;
            roster+=" "+entry;
            if(!entry.matches(".*\\b(?:kote|estalajadeiro|taverneiro|atendente|balconista)\\b.*"))outsiders++;
        }
        for(String key:new String[]{"action","label","reason","description","cost_risk"}){
            String s=SceneSessionContinuity.fold(detail.optString(key,""));
            if(s.matches(".*\\b(?:se alguem chegar|caso alguem entre|possiveis chegadas|quem entrar|se ha alguem se aproximando)\\b.*"))continue;
            if(s.matches(".*\\b(?:clientes?|hospedes?|fregueses|frequentadores|clientela|demais viajantes)\\b.*")
                    &&!roster.matches(".*\\b(?:clientes?|hospedes?|fregueses|frequentadores|clientela|viajantes?)\\b.*"))return false;
            if(outsiders==0&&s.matches(".*\\b(?:outras pessoas|demais presentes|outros ocupantes|demais ocupantes|pessoas presentes|outros presentes|multidao|alguem mais (?:demonstrou|mostrou|reagiu|observa|presta|esta))\\b.*"))return false;
            if(s.matches(".*\\b(?:com|ao|a|de|do|para|chamar|observar|interrogar|perguntar a|ouvir) (?:o )?(?:kote|estalajadeiro)\\b.*")
                    &&!roster.matches(".*\\b(?:kote|estalajadeiro)\\b.*"))return false;
        }
        return true;
    }

    static void filterLocal(JSONArray rows,JSONObject physical)throws Exception{
        JSONArray npcs=physical.optJSONArray("npcs");
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            if(!row.optBoolean("local"))continue;
            JSONArray actions=row.getJSONArray("actions"),details=row.getJSONArray("suggestions");
            for(int j=actions.length()-1;j>=0;j--){
                if(!grounded(details.optJSONObject(j),npcs)){actions.remove(j);details.remove(j);}
            }
            row.put("action",actions.optString(0,""));
        }
    }
    static void filterGroup(JSONArray choices,JSONObject physical){
        for(int i=choices.length()-1;i>=0;i--)
            if(!grounded(choices.optJSONObject(i),physical.optJSONArray("npcs")))choices.remove(i);
    }
    /** Merge only genuine, independently validated choices from a read-only provider reply. */
    static JSONArray mergeRefresh(List<JSONObject> party,JSONObject physical,JSONArray current,JSONArray opinions,String narration)throws Exception{
        JSONArray rows=displayRows(party,physical,current,narration);
        JSONArray fresh=build(party,physical,opinions,narration);
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i),source=opinion(fresh,row.optLong("character_id"));
            if(source==null||row.optString("location").isEmpty())continue;
            JSONArray details=source.optJSONArray("suggestions");
            if(details!=null)for(int j=0;j<details.length();j++){
                JSONObject detail=details.optJSONObject(j);
                if(detail!=null)addDisplayed(row,detail,party,physical.optJSONArray("heroes"),narration);
            }
        }
        JSONArray out=providerChoices(current,narration,false);
        filterLocal(rows,physical);
        attach(out,rows,narration);
        return out;
    }
    private static void addDisplayed(JSONObject row,JSONObject detail,List<JSONObject> party,JSONArray here,String narration)throws Exception{
        JSONArray actions=row.getJSONArray("actions"),details=row.getJSONArray("suggestions");
        if(actions.length()>=PartyActionOwnership.MAX_CHOICES)return;
        String name=row.optString("name"),activity=row.optString("activity");
        String a=PartyActionOwnership.actionFor(detail.optString("action"),name,party);
        String label=PartyActionOwnership.actionFor(detail.optString("label",a),name,party);
        if(!safe(a)||label.isEmpty()||!PartyActionOwnership.continuationAllowed(a,activity)
                ||!PartyActionOwnership.continuationAllowed(label,activity)
                ||SceneSessionContinuity.selfConversation(new JSONObject().put("action",a),name))return;
        JSONObject hero=null;
        for(JSONObject h:party)if(h!=null&&h.optLong("id")==row.optLong("character_id")){hero=h;break;}
        if(hero==null||!CompanionTableDialogue.referenceAllowed(hero,detail)||CompanionCapabilities.exhaustedResourceMentioned(hero,a))return;
        boolean local=row.optBoolean("local");
        String view=section(narration,name,local);
        if(!local&&(mentionsOtherGroup(a,here)||mentionsOtherGroup(label,here)))return;
        if(!view.isEmpty()&&!SceneActionEvidence.physicallyGrounded(view,a))return;
        for(int i=0;i<actions.length();i++)if(same(actions.optString(i),a))return;
        JSONObject normalized=new JSONObject(detail.toString()).put("action",a);
        if(detail.has("label"))normalized.put("label",label);
        actions.put(a);details.put(normalized);
        row.put("action",actions.optString(0,""));
    }
    static boolean isSuggestion(String speech){
        if(speech==null||speech.length()>250)return false;
        String s=SceneSessionContinuity.fold(speech);
        return s.matches(".*\\b(?:posso|poderia|sugiro|proponho|que tal|se quiserem posso|tenho uma ideia)\\b.*")
            &&CompanionTableDialogue.advisoryOnly(speech);
    }
    static String spokenSuggestion(String view,String name){
        if(view==null||name==null||name.isEmpty())return "";
        Pattern quote=Pattern.compile("(?im)^\\s*"+Pattern.quote(name)+"\\s*:\\s*[—–-]\\s*([^\\r\\n]{8,250})\\s*$");
        Matcher m=quote.matcher(view);
        while(m.find())if(isSuggestion(m.group(1)))return m.group(1).trim();
        return "";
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
    /** Presentation-only cleanup may change a hash, but cannot silently erase
     * the previously verified selection. Never revive an unrelated scene. */
    static JSONArray restoreChoices(JSONArray source,String original,String display,boolean safe){
        if(!safe)return providerChoices(new JSONArray(),display,false);
        JSONArray valid=new JSONArray();
        if(source!=null)for(int i=0;i<source.length();i++){
            JSONObject o=source.optJSONObject(i);
            if(o!=null&&o.optBoolean(PROVIDER,false)&&SceneActionEvidence.ticketMatches(o,original)
                    &&SceneActionEvidence.valid(o,display))valid.put(SceneActionEvidence.bind(o,display));
        }
        JSONArray restored=providerChoices(valid,display,false);
        JSONArray rows=saved(source,original);
        if(rows!=null)try{attach(restored,rows,display);}catch(Exception ignored){}
        return restored;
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
            }else if(o.optBoolean(PROVIDER,false)&&PartyActionOwnership.group(o,party))out.put(o);
        }
        return out;
    }
}
