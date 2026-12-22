package com.braseiro.dnd5e;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** Optional, non-executing companion dialogue. The model cannot create a speaker,
 * change control mode or establish physical presence through this channel. */
final class CompanionTableDialogue {
    private CompanionTableDialogue(){}
    static final String REQUEST="O que os companheiros presentes sugerem fazer?";
    static boolean isRequest(String raw){
        String input=raw==null?"":raw.trim();
        int colon=input.indexOf(':');
        if(colon>0&&colon<60)input=input.substring(colon+1).trim();
        String q=SceneSessionContinuity.fold(input).trim();
        return q.matches("o que (?:os |meus )?companheiros(?: presentes)? (?:acham|sugerem(?: fazer)?)[?.]*");
    }
    static String instruction(){
        return "MESA VIVA: cada companheiro interpretado pelo Mestre tem voz e iniciativa própria, conforme seu modo de controle. "
            +"A narração contém a conversa e as perspectivas dos subgrupos; não espere um botão de consulta. "
            +"companion_opinions é o resumo estruturado que acompanha a ficção, com character_id, scope, location, activity, speech e actions (quatro a seis alternativas individuais viáveis; não preencher com redundâncias). Cada ação pertence exclusivamente ao character_id da entrada e não deve repetir o nome como prefixo. Só sugira continuar uma conversa ao herói que de fato a está mantendo. "
            +"Para manual, speech vazio, mas alternativas da própria ficha são exibidas como sugestões não canônicas de jogo. Para curadoria, a proposta falada e a escolha em companion_opinions.actions ficam na cena; só a seleção ou autorização inequívoca do jogador permite tentar. Não envie companion_proposals no fluxo normal de narração. "
            +"Para um teste pendente, mantenha o pedido de dado por último, sem antecipar consequências dependentes; preserve todas as declarações ainda em resolução. "
            +"Não reproduza fala já incluída na narração nem compartilhe descobertas entre subgrupos separados. Use referências exatas das fichas para magias, itens e características. "
            +"Ações individuais devem nascer da situação atual, nunca de um modelo fixo de classe. O companheiro não precisa esperar uma consulta: quando identifica uma possibilidade concreta, sugere espontaneamente como contribuir com os poderes, perícias e itens que tem de fato, explicando o objetivo e o custo ou risco. A fala é sugestão, não resultado.";
    }
    static String append(String narration,JSONArray proposals,List<JSONObject> heroes,JSONArray controls,JSONArray present){
        return append(narration,proposals,heroes,controls,present,false);
    }
    static String append(String narration,JSONArray proposals,List<JSONObject> heroes,JSONArray controls,JSONArray present,boolean awaitingRoll){
        return compose(narration,proposals,heroes,controls,present,awaitingRoll,null);
    }
    static String compose(String narration,JSONArray proposals,List<JSONObject> heroes,JSONArray controls,JSONArray present,boolean awaitingRoll,JSONObject away){
        if(narration==null) narration="";
        if(proposals==null||heroes==null||controls==null||present==null)return narration;
        StringBuilder lines=new StringBuilder(),parallel=new StringBuilder();
        Set<Long> seen=new HashSet<>();
        for(int i=0;i<proposals.length();i++){
            JSONObject proposal=proposals.optJSONObject(i);
            if(proposal==null)continue;
            long id=proposal.optLong("character_id",0);
            if(id<=0||seen.contains(id))continue;
            JSONObject hero=hero(heroes,id);
            if(hero==null||hero.optInt("active",1)!=1||hero.optInt("hp",0)<=0)continue;
            String name=hero.optString("name","").trim();
            boolean here=SceneSessionContinuity.containsName(present,name);
            boolean remote="parallel".equals(proposal.optString("scope","local"));
            if(name.isEmpty()||!nonManual(controls,id)||(!here&&(!remote||away==null))||(here&&remote))continue;
            String original=proposal.optString("speech","").trim();
            if(original.length()<12||original.length()>600||original.contains("{")||original.contains("}")||original.contains("```"))continue;
            String speech=GeneratedTextSanitizer.narrative(original).replaceAll("[\\r\\n]+"," ").trim();
            if(speech.length()<12||speech.length()>600||MasterConsultationPresentation.internal(speech)||speech.matches("(?i).*(mechanical_basis|pending_test|state_updates|game_bus|control_contract|protocol_version).*"))continue;
            if(!advisoryOnly(speech)||!referenceAllowed(hero,proposal)||CompanionCapabilities.exhaustedResourceMentioned(hero,speech))continue;
            if(remote&&PartySceneBeats.mentionsOtherGroup(speech,present))continue;
            if(alreadySpoke(narration,name,speech)){seen.add(id);continue;}
            if(remote){
                String location=away.optString(name,"").trim();
                if(location.length()>100||location.contains("\n")||MasterConsultationPresentation.internal(location))location="";
                parallel.append("\n\nEnquanto isso · ").append(name);
                if(!location.isEmpty())parallel.append(" · ").append(location);
                parallel.append("\n— ").append(speech);
            }else{
                if(lines.length()>0)lines.append("\n\n");
                lines.append(name).append(": — ").append(speech);
            }
            seen.add(id);
        }
        if(parallel.length()>0)lines.append(lines.length()==0?parallel.toString().trim():parallel.toString());
        if(lines.length()==0)return narration;
        // Keep the Master's decision question as the final utterance, not an
        // accidental action after the invitation. It may follow a paragraph.
        String text=narration.trim();int split=text.lastIndexOf('\n');
        String tail=split>=0?text.substring(split+1).trim():text;
        if(awaitingRoll){
            // Keep the existing physical roll request as the final paragraph.
            // No new generic decision prompt while a mechanical result is unresolved.
            String before=split>=0?text.substring(0,split).trim():"";
            return (before.isEmpty()?"":before+"\n\n")+lines+(tail.isEmpty()?"":"\n\n"+tail);
        }
        if(tail.length()<160&&tail.endsWith("?")&&SceneSessionContinuity.fold(tail).matches("^(?:o que|qual|quais|como|quem|voc[eê]s?|e agora).*")){
            String before=split>=0?text.substring(0,split).trim():"";
            return (before.isEmpty()?"":before+"\n\n")+lines+"\n\n"+tail;
        }
        return (text.isEmpty()?"":text+"\n\n")+lines+"\n\nO que vocês fazem?";
    }
    static boolean advisoryOnly(String text){
        String n=SceneSessionContinuity.fold(text);
        // Reject obvious completed-action/receipt claims in an advisory field.
        // This is defense in depth, not a natural-language mechanics engine.
        return !n.matches(".*\\b(?:conjurei|lancei|gastei|rolei|causei|me transformei|peguei|recolhi|atravessei|entrei|ataquei|matei|derrotei|curei|usei)\\b.*");
    }
    static boolean referenceAllowed(JSONObject hero,JSONObject proposal){return CompanionCapabilities.referenceAllowed(hero,proposal);}
    private static JSONObject hero(List<JSONObject> heroes,long id){
        for(JSONObject h:heroes)if(h!=null&&h.optLong("id",0)==id)return h;
        return null;
    }
    static boolean nonManual(JSONArray controls,long id){
        for(int i=0;i<controls.length();i++){
            JSONObject ctl=controls.optJSONObject(i);
            if(ctl!=null&&ctl.optLong("character_id",0)==id){
                String mode=ctl.optString("mode","");
                return "companion".equals(mode)||"curated".equals(mode);
            }
        }
        return false;
    }
    private static boolean alreadySpoke(String narration,String name,String speech){
        if(SceneSessionContinuity.fold(narration).contains(SceneSessionContinuity.fold(speech)))return true;
        // A character may have spoken already about a different subject.
        // Never suppress a newly suggested plan just because the name appeared.
        return false;
    }
}
