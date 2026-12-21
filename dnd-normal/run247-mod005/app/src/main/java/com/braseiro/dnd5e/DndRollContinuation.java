package com.braseiro.dnd5e;
import org.json.JSONObject;
import org.json.JSONArray;

/** Persisted pending check and bound die are one resumable interruption.
 * Uses existing BACKUP21 storyState and diceHistory, no schema migration. */
final class DndRollContinuation {
    private DndRollContinuation(){}
    static JSONObject pending(AppDb db)throws Exception{
        String raw=db.getStoryState().optString("pending_test_json","");
        return raw.isEmpty()?new JSONObject():new JSONObject(raw);
    }
    static JSONObject receipt(AppDb db,JSONObject check){
        String key=check.optString("test_key",""),consequence=check.optString("consequence_key","");
        if(key.isEmpty()||consequence.isEmpty())return new JSONObject();
        return db.queryOne("SELECT * FROM dice_history WHERE world_profile=? AND test_key=? AND consequence_key=? AND cancelled_at=0 AND consumed_at=0 ORDER BY id LIMIT 1",
            new String[]{db.getActiveMapProfile(),key,consequence});
    }
    private static final String[] BINDING={"test_key","consequence_key","action_signature","scene_fingerprint","campaign_fingerprint","target_signature","source_rule_id","procedure_id"};
    static boolean sameCheck(JSONObject a,JSONObject b){
        if(a.optString("test_key","").isEmpty())return false;
        for(String f:BINDING)if(!a.optString(f).equals(b.optString(f)))return false;
        return a.optInt("dc",-1)==b.optInt("dc",-2)
            &&DndPendingRollRules.kind(a).equals(DndPendingRollRules.kind(b))
            &&DndPendingRollRules.abilityKey(a.optString("ability")).equals(DndPendingRollRules.abilityKey(b.optString("ability")))
            &&fold(DndPendingRollRules.skill(a)).equals(fold(DndPendingRollRules.skill(b)))
            &&fold(a.optString("character")).equals(fold(b.optString("character")))
            &&DndPendingRollRules.mode(a).equals(DndPendingRollRules.mode(b))
            &&DndPendingNpcSave.sameBinding(a,b);
    }
    static JSONObject record(AppDb db,JSONObject expected,String formula,String detail,int total,JSONObject context)throws Exception{
        final JSONObject[] row={null};
        db.runInTransactionChecked(()->{
            JSONObject stored=pending(db);
            if(!sameCheck(expected,stored))throw new IllegalStateException("Este teste não pertence mais à cena confirmada.");
            if(!DndPhysicalPosition.stillAtInterruption(stored,db.getSceneState()))throw new IllegalStateException("A posição confirmada diverge da origem deste teste.");
            JSONObject existing=receipt(db,stored);
            if(existing.length()>0){row[0]=existing;return;}
            String actor=stored.optString("character","");
            if(!actor.isEmpty()&&!actor.equalsIgnoreCase(context.optString("actor_name","")))
                throw new IllegalStateException("A rolagem pertence ao personagem que declarou a ação.");
            if(DndPendingNpcSave.isBound(stored))DndPendingNpcSave.validateReceipt(db,stored,formula,total,context);
            for(String f:BINDING)if(!stored.optString(f).equals(context.optString(f)))throw new IllegalStateException("Vínculo do dado inválido: "+f);
            if(!(total>=stored.optInt("dc")?"success":"failure").equals(context.optString("outcome")))throw new IllegalStateException("Resultado incompatível com a CD.");
            row[0]=db.getDiceHistoryById(db.addDiceHistoryBound(formula,detail,total,"Teste obrigatório",context));
            if(row[0].length()==0)throw new IllegalStateException("O dado não foi persistido.");
        });
        return row[0];
    }

    static boolean requiresCheck(JSONObject proposal){
        return proposal!=null&&proposal.length()>0&&proposal.optBoolean("required",true);
    }

    /** Build a new interruption from the verified prior receipt, not from the
     * provider's echo of the mechanical transcript. There is still only one
     * outstanding die; different checks in the same declaration run serially.
     */
    static JSONObject followingCheck(JSONObject proposal,JSONObject previous,JSONObject receipt)throws Exception{
        if(!requiresCheck(proposal)||previous==null||receipt==null||receipt.optLong("id",0)<=0
                ||previous.optString("test_key").isEmpty()
                ||!previous.optString("test_key").equals(receipt.optString("test_key")))
            throw new IllegalArgumentException("O teste seguinte não possui uma rolagem anterior vinculada.");
        JSONObject next=cleanProposal(proposal);
        next.remove("test_key");
        String actor=next.optString("character","").trim();
        if(actor.isEmpty())throw new IllegalArgumentException("O Mestre precisa identificar quem fará o próximo teste.");
        String target=target(next);
        if(target.isEmpty())throw new IllegalArgumentException("O Mestre precisa identificar o alvo ou objetivo do próximo teste.");
        JSONArray history=previous.optJSONArray("resolved_checks");
        history=history==null?new JSONArray():new JSONArray(history.toString());
        JSONObject finished=new JSONObject().put("actor",receipt.optString("actor_name",previous.optString("character")))
                .put("type",DndPendingRollRules.kind(previous)).put("ability",previous.optString("ability"))
                .put("skill",DndPendingRollRules.skill(previous)).put("target",target(previous))
                .put("total",receipt.optInt("total")).put("dc",previous.optInt("dc"))
                .put("outcome",receipt.optString("outcome"));
        history.put(finished);
        for(int i=0;i<history.length();i++){
            JSONObject former=history.optJSONObject(i);
            if(former==null)continue;
            if(sameIntent(former,next))
                throw new IllegalArgumentException("Este teste já foi resolvido nesta declaração. O Mestre deve interpretar a rolagem existente, não pedi-la de novo.");
        }
        if(previous.has("origin_master_turn_id"))next.put("origin_master_turn_id",previous.optString("origin_master_turn_id"));
        if(previous.has("origin_master_question"))next.put("origin_master_question",previous.optString("origin_master_question"));
        return next.put("action",previous.optString("action"))
                .put("resolved_checks",history).put("previous_roll_id",receipt.getLong("id"));
    }

    static JSONObject cleanProposal(JSONObject proposal)throws Exception{
        JSONObject copy=new JSONObject(proposal.toString());
        // Only the host can carry these receipts across interruptions.
        copy.remove("resolved_checks");copy.remove("previous_roll_id");copy.remove(DndPendingNpcSave.FIELD);
        return copy;
    }

    private static String target(JSONObject check){
        return check.optString("target",check.optString("target_name","")).trim();
    }
    private static String fold(String value){return FictionTurnIntent.fold(value);}
    private static boolean sameIntent(JSONObject prior,JSONObject next){
        if(!fold(prior.optString("actor")).equals(fold(next.optString("character"))))return false;
        if(!DndPendingRollRules.kind(prior).equals(DndPendingRollRules.kind(next)))return false;
        String priorSkill=fold(DndPendingRollRules.skill(prior)),nextSkill=fold(DndPendingRollRules.skill(next));
        if(!priorSkill.equals(nextSkill))return false;
        if(priorSkill.isEmpty()&&!DndPendingRollRules.abilityKey(prior.optString("ability")).equals(DndPendingRollRules.abilityKey(next.optString("ability"))))return false;
        String oldTarget=fold(prior.optString("target")),newTarget=fold(target(next));
        return oldTarget.isEmpty()||newTarget.isEmpty()||oldTarget.equals(newTarget);
    }

    private static String earlierOutcomes(JSONObject check){
        JSONArray history=check.optJSONArray("resolved_checks");
        if(history==null||history.length()==0)return "";
        StringBuilder b=new StringBuilder("\nTESTES ANTERIORES DA MESMA DECLARAÇÃO (já resolvidos; não refaça nem aplique novamente seus efeitos):");
        for(int i=0;i<history.length();i++){
            JSONObject h=history.optJSONObject(i);
            if(h!=null)b.append("\n- ").append(h.optString("actor")).append(": ")
                .append(h.optString("skill").isEmpty()?h.optString("ability"):h.optString("skill")).append(" — ").append(h.optString("target"))
                .append("; total ").append(h.optInt("total")).append(", CD ").append(h.optInt("dc"))
                .append("; ").append("success".equals(h.optString("outcome"))?"sucesso":"falha");
        }
        return b.toString();
    }

    static String resolution(JSONObject test,JSONObject row){
        if(row==null||row.length()==0||row.optLong("id",0)<=0||!test.optString("test_key").equals(row.optString("test_key")))throw new IllegalArgumentException("Rolagem sem vínculo.");
        return "MECANICA_LOCAL_VERIFICADA: actor="+row.optString("actor_name")+"; roll_id="+row.optLong("id")+"; master_turn_id="+test.optString("origin_master_turn_id")
            +"; test_key="+test.optString("test_key")+"; action_signature="+test.optString("action_signature")
            +"; scene_fingerprint="+test.optString("scene_fingerprint")+"; campaign_fingerprint="+test.optString("campaign_fingerprint")
            +"; target_signature="+test.optString("target_signature")+"; consequence_key="+test.optString("consequence_key")
            +"; source_rule_id="+test.optString("source_rule_id")+"; procedure_id="+test.optString("procedure_id")
            +"; formula="+row.optString("formula")+"; total="+row.optInt("total")+"; modifier="+row.optInt("modifier")
            +"; modifier_source="+row.optString("modifier_source")+"; roll_mode="+row.optString("roll_mode")
            +"; actor_character_id="+row.optLong("actor_character_id",0)+"; natural_roll="+row.optInt("natural_roll")+"; dc="+test.optInt("dc")+"; resultado="+row.optString("outcome")
            +". RESULTADO DE TESTE OBRIGATÓRIO: "+(DndPendingNpcSave.isBound(test)?"O NPC "+row.optString("actor_name")+" fez "+DndPendingRollRules.label(test)+" em resposta à declaração do jogador: ":row.optString("actor_name")+" tentou: ")+test.optString("action")
            +". Continue exatamente deste ponto. Em toda mechanical_basis.calculation copie exatamente todos os identificadores e valores acima; não peça o mesmo teste novamente."
            + earlierOutcomes(test);
    }

    /** Only the persisted host check and die can authorize continuation.
     * Never use model-reported roll identifiers to decide whether a completed
     * check is consumed, including a purely fictional outcome. */
    static boolean isBoundResolution(String action){
        return action!=null&&action.startsWith("MECANICA_LOCAL_VERIFICADA:")&&action.contains("roll_id=");
    }
    static JSONObject requireBoundReceipt(AppDb db,String action)throws Exception{
        if(!isBoundResolution(action))return new JSONObject();
        JSONObject check=pending(db);
        JSONObject row=receipt(db,check);
        if(row.length()==0||!DndPhysicalPosition.stillAtInterruption(check,db.getSceneState())
                ||!resolution(check,row).equals(action))
            throw new IllegalStateException("A resolução não corresponde à rolagem pendente confirmada.");
        return row;
    }
    static void consumeBoundReceipt(AppDb db,JSONObject row)throws Exception{
        if(row!=null&&row.optLong("id",0)>0)
            db.consumeDiceHistoryChecked(row.getLong("id"),row.getString("test_key"),row.getString("consequence_key"));
    }
}
