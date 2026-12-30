package com.braseiro.dnd5e;

import java.util.*;
import org.json.JSONObject;

/** Has no database, campaign state, real characters or conversation history. */
final class SceneProbe {
    private SceneProbe(){}
    static String batch(){
        Map<String,String> actions=new LinkedHashMap<>();
        actions.put("Lia","Pergunto ao padeiro quanto custa o pão.");
        actions.put("Ivo","Guardo meu mapa no bolso.");
        return PartyTurnBatch.build(actions);
    }
    static String system(String action,boolean preview){
        return "BRAS_SINGLE_CALL "+(preview?"BRAS_PROGRESSIVE_MASTER":"BRAS_DIRECT_TURN")+" BRAS_SCENE_PROSE\n"
            +"Você narra D&D em português. Simulação na padaria. O pão custa dois cobres. Lia e Ivo estão presentes. "
            +"Ações triviais, sem risco, compra ou gasto. Responda SOMENTE com um JSON válido, começando por narration. "
            +"Inclua protocol_version=1, pending_test=null, scene_state={}, combat com action none, "
            +"state_updates, npc_updates, options e companion_opinions como listas vazias. "
            +PartyResolution.instruction(action,null);
    }
    static String problem(String action,JSONObject data){
        if(DndRollContinuation.requiresCheck(data.optJSONObject("pending_test")))return "Teste desnecessário.";
        Map<String,PartyResolution.ActorOutcome> outcomes=PartyResolution.parseStructuredOutcomes(action,data);
        if(outcomes.size()!=2||data.optJSONArray("individual_results").length()!=2)return "Esperados dois resultados.";
        Map<String,String> views=PartyTurnBatch.perspectives(action,data.optString("narration"));
        for(PartyResolution.ActorOutcome o:outcomes.values()){
            String q=SceneSessionContinuity.fold(o.evidence);
            if(!o.status.isResolved()||q.length()<8||!SceneSessionContinuity.fold(views.get(o.character)).contains(q))
                return "Falta evidência na fala de "+o.character+".";
        }
        return PartyResolution.problem(action,data,null);
    }
}
