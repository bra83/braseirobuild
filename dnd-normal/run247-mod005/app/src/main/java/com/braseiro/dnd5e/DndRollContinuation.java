package com.braseiro.dnd5e;
import org.json.JSONObject;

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
        return a.optInt("dc",-1)==b.optInt("dc",-2);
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
            for(String f:BINDING)if(!stored.optString(f).equals(context.optString(f)))throw new IllegalStateException("Vínculo do dado inválido: "+f);
            if(!(total>=stored.optInt("dc")?"success":"failure").equals(context.optString("outcome")))throw new IllegalStateException("Resultado incompatível com a CD.");
            row[0]=db.getDiceHistoryById(db.addDiceHistoryBound(formula,detail,total,"Teste obrigatório",context));
            if(row[0].length()==0)throw new IllegalStateException("O dado não foi persistido.");
        });
        return row[0];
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
            +"; natural_roll="+row.optInt("natural_roll")+"; dc="+test.optInt("dc")+"; resultado="+row.optString("outcome")
            +". RESULTADO DE TESTE OBRIGATÓRIO: "+row.optString("actor_name")+" tentou: "+test.optString("action")
            +". Continue exatamente deste ponto. Em toda mechanical_basis.calculation copie exatamente todos os identificadores e valores acima; não peça o mesmo teste novamente.";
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
