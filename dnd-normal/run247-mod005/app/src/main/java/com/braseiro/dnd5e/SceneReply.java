package com.braseiro.dnd5e;

import org.json.*;
import java.io.IOException;

/** A draft has no effects. Only the complete pair enters existing D&D adjudication. */
final class SceneReply {
    static final String END="<<<BRASEIRO_METADADOS>>>";
    private SceneReply(){}
    static String contract(String old){
        String s=old.replace("Responda SOMENTE com um JSON válido, começando por narration.","Siga o formato de transporte ao final.")
            .replace("Responda com um único objeto compacto.","Mantenha os metadados compactos.");
        int sample=s.indexOf("JSON: {\"narration\":\"prosa PT-BR concluída\"");
        int stop=s.indexOf("Nunca escreva Markdown ou texto depois do JSON.",Math.max(0,sample));
        if(sample>=0&&stop>sample)s=s.substring(0,sample)+s.substring(stop);
        return s+"\nFORMATO FINAL OBRIGATÓRIO, substitui o formato JSON único. Escreva primeiro a narração completa em prosa livre PT-BR com diálogos, sem título ou Markdown. Depois, em linha separada, escreva exatamente "+END+
            "\nEm seguida um único objeto JSON sem narration. Campos obrigatórios: protocol_version=1, pending_test (objeto ou null), scene_state (apenas mudanças, {} se nenhuma), state_updates, npc_updates, companion_opinions e options (listas, [] se vazias), combat (objeto com action, use none sem combate). Inclua individual_results quando solicitado. Inclua quando pertinentes visual_prompt, audio_plan, narrative_state, sources, rules_verified, npc_cognition_updates, knowledge_updates, quest_updates, faction_updates, guild_updates, clock_updates, world_events, event_resolutions, pending_resolutions, map_updates, tactical_updates e journal_updates. Preserve todas as provas mecânicas exigidas. Revise a coerência antes de concluir. Não repita a cena nos metadados.";
    }
    static String preview(String raw){
        if(raw==null)return "";
        String s=raw.trim();
        if(s.startsWith("{")||s.startsWith("[")||s.startsWith("\u0060"))return "";
        int cut=s.indexOf(END);
        if(cut>=0)return s.substring(0,cut).trim();
        int partial=trailingMarkerPrefixStart(s);
        return partial<0?s:s.substring(0,partial).trim();
    }
    /** Only strip a trailing incomplete prefix of END (e.g. "<<<BRAS"), never an angle bracket inside normal prose. */
    private static int trailingMarkerPrefixStart(String s){
        int maxLen=Math.min(s.length(),END.length()-1);
        for(int len=maxLen;len>=1;len--){
            if(s.regionMatches(s.length()-len,END,0,len))return s.length()-len;
        }
        return -1;
    }
    static String extractProseBeforeCutoff(String raw){
        return preview(raw);
    }
    private static String stripCodeFence(String tail){
        String t=tail==null?"":tail.trim();
        if(t.startsWith("```")){
            int nl=t.indexOf('\n');
            int end=t.lastIndexOf("```");
            if(nl>=0&&end>nl)return t.substring(nl+1,end).trim();
        }
        return t;
    }
    static String complete(String raw)throws Exception{
        if(raw==null)throw new IOException("Resposta vazia.");
        int cut=raw.indexOf(END);
        if(cut<=0||cut!=raw.lastIndexOf(END))throw new IOException("Faltam os dados finais da cena.");
        String story=raw.substring(0,cut).trim(),tail=stripCodeFence(raw.substring(cut+END.length()));
        if(story.isEmpty()||story.length()>16000||!preview(story).equals(story)||tail.length()>64000)
            throw new IOException("Texto da cena inválido.");
        JSONTokener tokens=new JSONTokener(tail);
        Object parsed=tokens.nextValue();
        if(!(parsed instanceof JSONObject)||tokens.nextClean()!=0)throw new IOException("Dados finais incompletos.");
        JSONObject m=(JSONObject)parsed;
        if(m.has("narration")||m.optInt("protocol_version")!=1||!m.has("pending_test")
                ||(!m.isNull("pending_test")&&m.optJSONObject("pending_test")==null)
                ||m.optJSONObject("scene_state")==null||m.optJSONObject("combat")==null
                ||m.optJSONObject("combat").optString("action").trim().isEmpty())
            throw new IOException("Dados obrigatórios da cena ausentes.");
        for(String key:new String[]{"state_updates","npc_updates","companion_opinions","options"})
            if(m.optJSONArray(key)==null)throw new IOException("Dados da cena incompletos: "+key);
        return m.put("narration",story).toString();
    }
}