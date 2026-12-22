package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Locale;

/** Only player-visible consultation text; legacy technical requests remain in the audit store. */
final class MasterConsultationPresentation {
    private MasterConsultationPresentation(){}
    static boolean internal(String raw){
        if(raw==null)return false;
        String text=raw.toLowerCase(Locale.ROOT);
        return text.contains("run189 — companheiros com agência")
            ||text.contains("elenco controlável e fatos percebidos")
            ||text.contains("presença física no início da batida")
            ||text.contains("consulte somente personagens presentes e suas informações reveladas.")
            ||text.contains("não narre nem escolha fala intencional ou ação por personagem eu controlo")
            ||text.contains("companion_proposals:[{character_id")
            ||text.contains("companion_opinions:[{character_id")
            ||text.contains("pergunta do jogador:")&&text.contains("consulta auxiliar fora da ficção");
    }
    static String publicAnswer(String raw){
        String text=raw==null?"":raw.trim();
        return internal(text)?"Resposta indisponível para leitura. Faça a consulta novamente.":text;
    }
    static JSONArray visibleHistory(JSONArray history){
        JSONArray out=new JSONArray();
        if(history==null)return out;
        for(int i=0;i<history.length();i++){
            JSONObject turn=history.optJSONObject(i);
            if(turn==null||internal(turn.optString("question","")))continue;
            try{
                JSONObject copy=new JSONObject(turn.toString());
                copy.put("answer",publicAnswer(copy.optString("answer","")));
                out.put(copy);
            }catch(Exception ignored){}
        }
        return out;
    }
}
