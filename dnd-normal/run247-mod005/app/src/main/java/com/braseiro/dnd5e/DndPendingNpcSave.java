package com.braseiro.dnd5e;
import org.json.JSONArray;
import org.json.JSONObject;

/** The host binds NPC saves to a present, persistent identity and known stats. */
final class DndPendingNpcSave {
    static final String FIELD="_host_npc_save";
    private DndPendingNpcSave(){}
    static boolean isBound(JSONObject test){return test.optJSONObject(FIELD)!=null;}
    static JSONObject resolve(AppDb db,JSONObject test)throws Exception{
        if(!DndPendingRollRules.isSave(test))throw new IllegalArgumentException("A rolagem de NPC fora de combate deve ser uma salvaguarda.");
        String ability=DndPendingRollRules.abilityKey(test.optString("ability"));
        if(!ability.matches("str|dex|con|int|wis|cha"))throw new IllegalArgumentException("A salvaguarda precisa de um atributo válido.");
        JSONObject scene=db.getSceneState();
        String requested=SceneNpcRoleAliases.canonicalName(test.optString("character").trim(),scene);
        JSONArray present=ScenePresencePolicy.roster(scene);
        String name="";
        for(int i=0;i<present.length();i++){
            JSONObject entry=present.optJSONObject(i);
            if(entry!=null&&!entry.optBoolean("group")&&entry.optInt("count",1)==1
                    &&ScenePresencePolicy.key(requested).equals(ScenePresencePolicy.key(entry.optString("name")))){
                name=entry.optString("name");break;
            }
        }
        if(name.isEmpty())throw new IllegalArgumentException("O NPC "+requested+" não está individualmente presente na cena confirmada.");
        JSONObject npc=db.findNpcMemoryByName(name);
        if(npc.optLong("id",0)<=0||npc.optInt("active",0)!=1)
            throw new IllegalArgumentException("NPC sem identidade ativa e persistente: "+name+".");
        JSONObject stats=new JSONObject(npc.optString("stats_json","{}"));
        String status=ScenePresencePolicy.key(stats.optString("status"));
        if(stats.optBoolean("dead",false)||"dead".equals(status)||"morto".equals(status))
            throw new IllegalArgumentException("O NPC "+name+" está morto.");
        String stable=npc.optString("stable_id","");
        if(stable.isEmpty())stable=NpcIdentityNormalizer.stableId(db.getActiveMapProfile(),name);
        String ref=stats.optString("statblock_id","").trim();
        JSONObject sourceStats=stats;String source="npc_sheet";
        if(!ref.isEmpty()){
            JSONObject compiled=CompiledStatblockEngine.get(ref);
            if(compiled.length()>0){sourceStats=compiled;source="compiled:"+ref+":r"+compiled.optInt("revision",1);}
        }
        Integer bonus=modifierFromStats(sourceStats,ability);
        if(bonus==null)throw new IllegalArgumentException("A ficha persistente de "+name+" não contém a salvaguarda de "+test.optString("ability")+". Nenhum bônus foi inventado.");
        return new JSONObject().put("npc_memory_id",npc.optLong("id")).put("stable_id",stable)
            .put("name",npc.optString("name",name)).put("ability",ability).put("modifier",bonus)
            .put("source","npc_save:"+stable+":"+source+":"+ability);
    }
    /** An explicit saved bonus wins. An explicit save table, even empty,
     * supplies ordinary non-proficient saves from its published abilities. */
    static Integer modifierFromStats(JSONObject stats,String ability){
        if(stats==null)return null;
        boolean saveTableKnown=false;
        for(String field:new String[]{"saving_throw_bonuses","save_bonuses","saving_throws"}){
            JSONObject table=stats.optJSONObject(field);if(table==null)continue;
            saveTableKnown=true;java.util.Iterator<String> keys=table.keys();
            while(keys.hasNext()){String key=keys.next();if(ability.equals(DndPendingRollRules.abilityKey(key)))return integer(table.opt(key),-30,30);}
        }
        String flat="save_"+ability+"_bonus";
        if(stats.has(flat))return integer(stats.opt(flat),-30,30);
        if(!saveTableKnown)return null;
        JSONObject scores=stats.optJSONObject("abilities");
        if(scores==null)scores=stats.optJSONObject("ability_scores");
        if(scores==null)scores=stats;
        java.util.Iterator<String> keys=scores.keys();
        while(keys.hasNext()){
            String key=keys.next();
            if(ability.equals(DndPendingRollRules.abilityKey(key))){
                Integer score=integer(scores.opt(key),1,30);return score==null?null:new DndRulesEngine().modifier(score);
            }
        }
        return null;
    }
    private static Integer integer(Object value,int min,int max){
        if(value==null||value==JSONObject.NULL)return null;
        String s=String.valueOf(value).trim().replace('−','-');
        if(!s.matches("[+-]?[0-9]{1,2}"))return null;
        try{int n=Integer.parseInt(s);return n>=min&&n<=max?n:null;}catch(Exception invalid){return null;}
    }
    static void bind(AppDb db,JSONObject test)throws Exception{
        JSONObject proof=resolve(db,test);test.put("character",proof.getString("name")).put(FIELD,proof);
    }
    static boolean sameBinding(JSONObject a,JSONObject b){
        JSONObject left=a.optJSONObject(FIELD),right=b.optJSONObject(FIELD);
        if(left==null||right==null)return left==null&&right==null;
        return equalProof(left,right);
    }
    private static boolean equalProof(JSONObject a,JSONObject b){
        if(a.optLong("npc_memory_id",0)<=0||a.optLong("npc_memory_id",0)!=b.optLong("npc_memory_id",0)
                ||a.optInt("modifier",Integer.MIN_VALUE)!=b.optInt("modifier",Integer.MAX_VALUE))return false;
        for(String field:new String[]{"stable_id","name","ability","source"})
            if(a.optString(field).isEmpty()||!a.optString(field).equals(b.optString(field)))return false;
        return true;
    }
    static JSONObject requireCurrent(AppDb db,JSONObject test)throws Exception{
        JSONObject proof=test.optJSONObject(FIELD);
        if(proof==null||!equalProof(proof,resolve(db,test)))throw new IllegalStateException("A identidade ou ficha do NPC mudou antes da rolagem. O teste deve ser reavaliado.");
        return proof;
    }
    static void validateReceipt(AppDb db,JSONObject test,String formula,int total,JSONObject context)throws Exception{
        JSONObject proof=requireCurrent(db,test);
        int bonus=proof.getInt("modifier"),natural=context.optInt("natural_roll",0);
        DiceRollSpec spec=DiceRollSpec.parse(formula,context.optString("roll_mode"));
        if(context.optLong("actor_character_id",-1)!=0||!proof.getString("name").equalsIgnoreCase(context.optString("actor_name"))
                ||!proof.getString("source").equals(context.optString("modifier_source"))
                ||bonus!=context.optInt("modifier",Integer.MIN_VALUE)||spec.modifier!=bonus
                ||spec.count!=1||spec.sides!=20||spec.terms.get(0).sign!=1
                ||!DndPendingRollRules.mode(test).equals(spec.mode)||natural<1||natural>20||natural+bonus!=total)
            throw new IllegalStateException("O dado não corresponde à salvaguarda vinculada ao NPC.");
        if("manual_user".equals(context.optString("render_mode")))throw new IllegalStateException("A salvaguarda do NPC deve ser rolada pelo motor.");
        JSONArray faces=new JSONArray(context.optString("rolls_json","[]"));
        java.util.ArrayList<Integer> rolls=new java.util.ArrayList<>();
        for(int i=0;i<faces.length();i++)rolls.add(faces.getInt(i));
        DiceRollSpec.Result rebuilt=spec.resolve(rolls);
        if(rebuilt.natural!=natural||rebuilt.total!=total)throw new IllegalStateException("As faces do NPC divergem do resultado.");
    }
}
