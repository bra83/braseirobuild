package com.braseiro.dnd5e;

import org.json.JSONObject;
import java.util.regex.Pattern;

/** Weather observations read the host state; cosmetic corrections never advance time. */
final class SceneWeatherContinuity {
    private SceneWeatherContinuity(){}
    static boolean isWeatherQuestion(String raw){
        String q=FictionTurnIntent.fold(raw).replaceAll("\\?+$","").trim();
        return q.matches("(?:mestre )?(?:como (?:esta|está) (?:o clima|o tempo|o ceu)(?: agora| la fora| aqui)?|qual (?:e )?o clima(?: atual| agora| aqui)?|esta chovendo(?: agora| la fora| aqui)?|esta fazendo sol(?: agora| la fora| aqui)?|como esta o clima la fora|como esta o tempo la fora)");
    }
    private static String weather(JSONObject scene){return scene==null?"":scene.optString("weather","").trim();}
    static String answer(JSONObject scene){
        String w=weather(scene);
        if(w.isEmpty())return "O clima atual ainda não foi registrado.";
        return "Neste momento, o clima registrado é: "+w+".";
    }
    static String instruction(JSONObject scene){
        String w=weather(scene);
        return "\nCONTINUIDADE DO AMBIENTE: clima atual confirmado pelo host: "+(w.isEmpty()?"não registrado":w)
            +". Horário: "+(scene==null?"":scene.optString("time_of_day",""))+". Não invente chuva, rajadas intensas, trovões ou outras condições incompatíveis, inclusive em falas e detalhes decorativos. "
            +"Uma observação não muda o clima nem o relógio. Se houver transição climática numa ação com passagem de tempo ou deslocamento confirmado, descreva a transição e mantenha scene_state.weather e a prosa coerentes; não invente previsões.\n";
    }
    private static boolean clear(String w){
        String n=FictionTurnIntent.fold(w);
        return n.matches(".*\\b(ceu limpo|ensolarad[oa]|sol|tempo seco|frio seco)\\b.*")
            && !n.matches(".*\\b(garoa|chuva|chovendo|tempestade|vento forte|ventania|rajadas)\\b.*");
    }
    private static boolean strongWind(String w){
        return FictionTurnIntent.fold(w).matches(".*\\b(vento forte|ventania|rajadas fortes|tempestade|vendaval)\\b.*");
    }
    // Narrow substitutions preserve actions and dialogue. They are not a semantic
    // weather classifier; hypothetical rain and remembered weather are not removed.
    static String repair(String text,String w){
        if(text==null||text.isEmpty()||w==null||w.isEmpty())return text;
        String out=text;
        if(clear(w)){
            out=out.replaceAll("(?iu)antes que a chuva mude o humor da estrada","antes de voltarem à estrada");
            out=out.replaceAll("(?iu)\\b(?:a chuva cai|chove forte|a chuva bate no telhado|a chuva tamborila no telhado)\\b","o céu permanece limpo");
        }
        if(!strongWind(w)){
            out=out.replaceAll("(?iu)enquanto o vento continuar arrastando telhas","por enquanto");
            out=out.replaceAll("(?iu)\\bo vento (?:forte )?(?:arrasta|arrancava|arranca) (?:as )?telhas\\b","o tempo permanece como está");
        }
        return out;
    }
    static void reconcile(JSONObject env,JSONObject prior,String action,boolean observation)throws Exception{
        if(env==null)return;
        String old=weather(prior);
        JSONObject proposed=env.optJSONObject("scene_state");
        String next=weather(proposed);
        String priorHex=prior==null?"":prior.optString("hex_id","");
        String nextHex=proposed==null?"":proposed.optString("hex_id","");
        boolean moving=!priorHex.isEmpty()&&!nextHex.isEmpty()&&!priorHex.equals(nextHex)&&env.optJSONArray("map_updates")!=null&&env.optJSONArray("map_updates").length()>0;
        boolean elapsed=SceneActionClock.minutesFor(action)>=60;
        String narration=env.optString("narration","");
        boolean transition=Pattern.compile("(?iu)\\b(?:começa a chover|começou a chover|a chuva começa|a chuva cessa|a chuva para|o céu se fecha|o céu se abre|o vento aumenta|o vento diminui|o tempo muda|o tempo mudou|as nuvens se dissipam|a garoa começa)\\b").matcher(narration).find();
        boolean allow=!observation&&(moving||elapsed||transition);
        if(proposed!=null&&!old.isEmpty()&&!allow&&!next.isEmpty()&&!FictionTurnIntent.fold(old).equals(FictionTurnIntent.fold(next))){
            proposed.put("weather",old);
            next=old;
        }
        String effective=observation||next.isEmpty()?old:next;
        if(observation&&isWeatherQuestion(action))narration=answer(prior);
        else narration=repair(narration,effective);
        if(!narration.isEmpty())env.put("narration",narration);
    }
}
