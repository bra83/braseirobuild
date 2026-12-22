package com.braseiro.dnd5e;

import org.json.JSONObject;
import org.json.JSONArray;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * New Normal D&D turn boundary. No provider owns the adjudication of a
 * mandatory sensory check. Existing engines are adapters, not sources of
 * identity. Stage 1: ingress, rules routing and interrupt-before-result.
 */
final class DndTurnEngine {
    enum Route { OPENING, ACTION, DIALOGUE, OBSERVATION, GM_HELP, ROLL, SEARCH }
    enum TurnLifecycle {
        RECEIVED,
        CONTEXT_READY,
        RULES_PENDING,
        RULES_RESOLVED,
        ADJUDICATED,
        AWAITING_ROLL,
        ROLL_RECORDED,
        NARRATION_PENDING,
        VALIDATED,
        AWAITING_CONFIRMATION,
        COMMITTED,
        RECOVERABLE_FAILURE,
        CANCELLED
    }
    static final String PERCEPTION_RULE="local-engine:dnd5e:ability";
    static final String PERCEPTION_PROCEDURE=PERCEPTION_RULE+":procedure:local";
    private DndTurnEngine(){}

    static final class Request {
        final String action,channel;
        final Route route;
        final boolean frozen;
        Request(String a,String c,Route r,boolean f){action=a;channel=c;route=r;frozen=f;}
    }
    static Request route(String raw,String channel,JSONObject scene,List<JSONObject> heroes){
        String a=raw==null?"":raw.trim(),c=channel==null?"":channel;
        if("GM_HELP".equals(c))return new Request(a,c,Route.GM_HELP,true);
        if(RuleRetrievalEngine.isNarrativeOpeningRequest(a))return new Request(a,c,Route.OPENING,false);
        // Only the host produces a bound roll continuation. Existing roll
        // verifier remains authoritative for its IDs and recorded die.
        if(a.startsWith("MECANICA_LOCAL_VERIFICADA:")&&a.contains("roll_id="))
            return new Request(a,c,Route.ROLL,false);
        if(PartyTurnBatch.isBatch(a))return new Request(a,c,Route.ACTION,false);
        FictionTurnIntent.Kind kind=FictionTurnIntent.classify(a,scene,c,heroes);
        if(kind==FictionTurnIntent.Kind.CHARACTER_SPEECH)return new Request(a,c,Route.DIALOGUE,false);
        if(DndActionCheckPolicy.activePerceptionSearch(a))
            return new Request(a,c,Route.SEARCH,false);
        boolean freeze=FictionTurnIntent.freezesWorld(kind,a,scene);
        return new Request(a,c,freeze?Route.OBSERVATION:Route.ACTION,freeze);
    }
    static RuleRetrievalPolicy.Decision rules(Request req,String mode,String policyText,boolean combat){
        if(req.route==Route.SEARCH||PartyTurnBatch.includesPerception(policyText))
            return new RuleRetrievalPolicy.Decision(true,true,RuleRetrievalPolicy.CACHE_SCENE,
                "skill:perception:host_search","Busca ativa: consultar procedimento de Sabedoria (Percepção) antes da adjudicação local.");
        return RuleRetrievalPolicy.decide(mode,req.channel,policyText,req.route==Route.OPENING,combat);
    }
    static String searchText(Request req,String policyText){
        return (req.route==Route.SEARCH||PartyTurnBatch.includesPerception(policyText))?
            "Teste de Sabedoria (Percepção); ação Procurar (Search); Wisdom Perception ability check; dificuldade CD; ouvir ou notar presença oculta. "+policyText:policyText;
    }
    static String turnId(String priorId,boolean retrySame){
        return retrySame&&priorId!=null&&!priorId.trim().isEmpty()?priorId:UUID.randomUUID().toString();
    }

    /** A check is an interruption, not a discovery or a movement. DC is
     * a table ruling based on uncertain detection, not a fabricated citation.
     * The core D&D d20 calculation is already implemented by DndRulesEngine.
     * Explicit scene difficulty overrides only when numeric and valid. */
    static JSONObject planCheck(Request request,JSONObject scene,String actor)throws Exception{
        if(request.route!=Route.SEARCH)return new JSONObject();
        int dc=15;
        String reason="Busca deliberada de uma presença possivelmente oculta; dificuldade moderada, pois não há detecção automática confirmada.";
        JSONObject difficulty=scene==null?null:scene.optJSONObject("perception_challenge");
        if(difficulty!=null&&difficulty.optInt("dc",0)>=5&&difficulty.optInt("dc",0)<=30){
            dc=difficulty.optInt("dc");reason=difficulty.optString("reason",reason);
        }
        JSONObject check=new JSONObject().put("required",true).put("type","ability")
                .put("ability","Sabedoria").put("skill","Percepção").put("dc",dc)
                .put("mode","Normal").put("reason",reason).put("action",request.action)
                .put("source_rule_id",PERCEPTION_RULE).put("procedure_id",PERCEPTION_PROCEDURE)
                .put("target","presença possivelmente oculta");
        if(actor!=null&&!actor.trim().isEmpty())check.put("character",actor);
        DndPhysicalPosition.bindInterruption(check,scene,request.action);
        return check;
    }
    static String actor(String action,List<JSONObject> heroes,AppDb db){
        if(heroes==null)return "";
        String a=action==null?"":action.trim(),name="";int manual=0;
        for(JSONObject h:heroes){String n=h.optString("name","").trim();
            if(!n.isEmpty()&&a.regionMatches(true,0,n+":",0,n.length()+1))return n;
            if(db!=null&&"manual".equals(CompanionAgencyEngine.mode(db.getCharacterControl(h.optLong("id")).optString("control_mode","manual")))){manual++;name=n;}
        }
        return manual==1?name:"";
    }
    static JSONObject pendingEnvelope(JSONObject check)throws Exception{
        String actor=check.optString("character","");
        String prose=(actor.isEmpty()?"Você":actor+", você")+" interrompe o que estava fazendo e presta atenção ao que acontece ao redor. Antes de prosseguir, faça um teste de Sabedoria (Percepção).";
        return new JSONObject().put("protocol_version",1).put("narration",prose)
            .put("visual_prompt","").put("pending_test",new JSONObject(check.toString()))
            .put("options",new JSONArray()).put("scene_state",new JSONObject())
            .put("state_updates",new JSONArray()).put("npc_updates",new JSONArray())
            .put("combat",new JSONObject().put("action","none")).put("sources",new JSONArray())
            .put("rules_verified",false);
    }
    /** Host-produced receipt is compared with the actual check; no LLM flag
     * can grant local authority. Manual matching, when available, still runs. */
    static boolean matchesCompiledCheck(JSONObject expected,JSONObject actual){
        if(expected==null||expected.length()==0||actual==null)return false;
        return actual.optBoolean("required",false)&&"ability".equals(actual.optString("type"))
            &&"sabedoria".equals(FictionTurnIntent.fold(actual.optString("ability")))
            &&"percepcao".equals(FictionTurnIntent.fold(actual.optString("skill")))
            &&expected.optInt("dc")==actual.optInt("dc",-1)
            &&expected.optString("character","").equals(actual.optString("character",""))
            &&expected.optString("action","").equals(actual.optString("action",""))
            &&PERCEPTION_PROCEDURE.equals(actual.optString("procedure_id",""));
    }

    /** Same durable journal used by confirmed structured scenes, for prose-only
     * story state, choice history and synchronous host effects. */
    static String directCommitId(String turnId){
        if(turnId==null||turnId.trim().isEmpty())return "";
        return "direct-"+IntegrityHash.sha256(turnId);
    }
    static boolean commitDirectStory(AppDb db,String id,String action,String narration,
            String visual,String options,String pending,String history)throws Exception{
        return commitDirectStory(db,id,action,narration,visual,options,pending,history,null);
    }
    static boolean commitDirectStory(AppDb db,String id,String action,String narration,
            String visual,String options,String pending,String history,AppDb.CheckedTransaction effects)throws Exception{
        if(id==null||id.isEmpty())throw new IllegalArgumentException("Turno sem identidade persistida.");
        final boolean[] written={false};
        db.runInTransactionChecked(()->{
            if(db.isSceneCommitCommitted(id))return;
            db.prepareSceneCommit(id,0,IntegrityHash.sha256(new JSONArray()
                .put(visual).put(options).put(pending).put(history).toString()),
                IntegrityHash.sha256(action==null?"":action),IntegrityHash.sha256(narration));
            db.markSceneCommitCommittingChecked(id);
            db.saveStoryState(!narration.isEmpty(),narration,visual,options,pending,action);
            if(history!=null)db.saveSceneOptionHistory(history);
            if(effects!=null)effects.run();
            JSONObject summary=new JSONObject()
                .put("direct_story",true)
                .put("action",action==null?"":action)
                .put("narration_len",narration==null?0:narration.length());
            db.appendDomainEventChecked(id+":9999:SCENE_COMMITTED",id,"SCENE_COMMITTED","scene_commit",id,summary,"dnd_turn_engine");
            db.markSceneCommitCommittedChecked(id);
            written[0]=true;
        });
        return written[0];
    }
    static boolean freezesResponse(boolean hostFrozen,boolean proposedFrozen){
        return hostFrozen||proposedFrozen;
    }
}
