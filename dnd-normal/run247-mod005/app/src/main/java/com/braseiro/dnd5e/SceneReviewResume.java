package com.braseiro.dnd5e;

import android.database.Cursor;
import org.json.JSONArray;
import org.json.JSONObject;

/** Only restore proposals bound to the same profile, story and scene. */
final class SceneReviewResume {
    private static final String KEY="_host_saved_review_v1";
    static String revision(AppDb db) throws Exception {
        return CanonicalJson.sha256(new JSONObject().put("profile",db.getActiveMapProfile())
            .put("scene",db.getSceneState()).put("story",db.getStoryState()));
    }
    static long stage(AppDb db,StateTransactionManager manager,JSONObject env,String narration,String action,
                      JSONArray options,JSONArray cast,String visual,JSONObject audio,JSONObject test,MasterOrchestrator.Plan plan) throws Exception {
        env.remove(KEY);
        JSONObject copy=new JSONObject(env.toString());
        JSONObject ui=new JSONObject().put("revision",revision(db)).put("options",options)
            .put("cast",cast).put("visual",visual).put("audio",audio).put("test",test);
        // Retain the host decisions needed for commit, never the full prompt or chat.
        if(plan!=null)ui.put("plan",new JSONObject()
            .put("tick",plan.localTick).put("cognition",plan.cognitivePlan).put("environment",plan.environmentalPlan)
            .put("npc",plan.npcTick).put("rules",plan.ruleRetrieval).put("queue",plan.usedPartyQueue)
            .put("ids",plan.queuedActionIds).put("economy",plan.economy).put("narrative",plan.narrative)
            .put("intent",plan.narrativeIntent).put("actionHash",plan.actionHash).put("stateHash",plan.stateHash)
            .put("key",plan.cacheKey).put("occasion",plan.barbaraStoryOccasion).put("location",plan.barbaraLocation)
            .put("imprint",plan.barbaraImprint).put("channel",plan.inputChannel).put("discovery",plan.discoveryDecision)
            .put("declared",plan.declaredAction).put("host",plan.hostCheck));
        copy.put(KEY,ui).put("action",action==null?"":action).put("narration",narration==null?"":narration);
        long id=manager.stage(copy,narration,action);
        if(id>0)env.put("_scene_commit_id",copy.getString("_scene_commit_id"));
        return id;
    }
    static long latest(AppDb db){
        try(Cursor c=db.getReadableDatabase().rawQuery(
            "SELECT j.transaction_id FROM scene_commit_journal j JOIN pending_transactions p ON p.id=j.transaction_id AND p.world_profile=j.world_profile WHERE j.world_profile=? AND j.status='PREPARED' AND p.status IN ('pending','failed') AND instr(p.payload_json,'_host_saved_review_v1')>0 ORDER BY j.prepared_at DESC,j.transaction_id DESC LIMIT 1",
            new String[]{db.getActiveMapProfile()})){
            return c.moveToFirst()?c.getLong(0):-1;
        }
    }
    MasterOrchestrator.Plan plan(){
        JSONObject p=ui.optJSONObject("plan");
        if(p==null)return null;
        MasterOrchestrator.Plan restored=new MasterOrchestrator.Plan(p.optString("declared",action),"",
            p.optJSONObject("tick"),p.optJSONObject("cognition"),p.optJSONObject("npc"),p.optJSONObject("environment"),
            p.optJSONObject("rules"),new JSONObject(),p.optBoolean("queue"),p.optBoolean("economy"),
            p.optBoolean("narrative"),false,p.optString("intent"),p.optString("actionHash"),p.optString("stateHash"),
            p.optString("key"),true,"",p.optString("occasion"),p.optString("location"),p.optString("imprint"),
            p.optString("channel"),p.optJSONObject("discovery"),p.optJSONArray("ids"));
        if(p.has("host"))restored.hostCheck=p.optJSONObject("host");
        return restored;
    }
    final JSONObject envelope,ui;
    final String narration,action;
    SceneReviewResume(AppDb db,long id) throws Exception {
        JSONObject row=db.getPendingTransaction(id);
        if(!row.optString("status").matches("pending|failed"))throw new IllegalStateException("Proposta encerrada.");
        envelope=new JSONObject(row.getString("payload_json"));
        envelope.remove("_rollback_snapshot");
        narration=envelope.getString("narration");
        action=envelope.getString("action");
        ui=envelope.getJSONObject(KEY);
        JSONObject binding=db.validateSceneCommitBindingChecked(envelope.getString("_scene_commit_id"),id,
            CanonicalJson.sha256(envelope),IntegrityHash.sha256(action),IntegrityHash.sha256(narration),true);
        if(!"PREPARED".equals(binding.optString("status"))||!revision(db).equals(ui.getString("revision"))
            ||!envelope.getJSONObject("_master_validation").optBoolean("valid"))
            throw new IllegalStateException("Proposta incompatível com a cena atual.");
        envelope.remove(KEY);
        envelope.remove("action");
        envelope.put("_accepted_player_action",action);
    }
}