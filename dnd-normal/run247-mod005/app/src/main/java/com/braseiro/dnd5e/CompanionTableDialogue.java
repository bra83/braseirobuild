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
            +"companion_opinions é o resumo estruturado que acompanha a ficção, com character_id, scope, location, activity, speech, action e actions. "
            +"Para manual, speech vazio e apenas alternativas editáveis. Para curadoria, iniciativa material nova aguarda aprovação em companion_proposals; autorização inequívoca do jogador é declaração executável conforme as regras. "
            +"Para um teste pendente, mantenha o pedido de dado por último, sem antecipar consequências dependentes; preserve todas as declarações ainda em resolução. "
            +"Não reproduza fala já incluída na narração nem compartilhe descobertas entre subgrupos separados. Use referências exatas das fichas para magias, itens e características. "
            +"Ações individuais devem nascer da situação atual, nunca de um modelo fixo de classe.";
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
            if(!advisoryOnly(speech)||!referenceAllowed(hero,proposal))continue;
            if(remote&&PartySceneBeats.mentionsOtherGroup(speech,present))continue;
            if(alreadySpoke(narration,name,speech)||(remote&&!PartySceneBeats.section(narration,name,false).isEmpty())){seen.add(id);continue;}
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
    static boolean referenceAllowed(JSONObject hero,JSONObject proposal){
        String kind=proposal.optString("reference_kind","none"),name=proposal.optString("reference_name","").trim();
        if(("none".equals(kind)||kind.isEmpty())&&name.isEmpty())return true;
        if(name.isEmpty())return false;
        JSONObject sheet=hero.optJSONObject("sheet_json");
        if(sheet==null)try{sheet=new JSONObject(hero.optString("sheet_json","{}"));}catch(Exception ignored){sheet=new JSONObject();}
        if("spell".equals(kind)){
            return SceneSessionContinuity.mentions(hero.optString("spells",""),name)
                ||SceneSessionContinuity.mentions(sheet.optString("spells",""),name)
                ||SceneSessionContinuity.mentions(sheet.optString("prepared_spells",""),name);
        }
        if("item".equals(kind)){
            JSONArray ledger=sheet.optJSONArray("inventory_ledger");
            if(ledger==null)return SceneSessionContinuity.mentions(hero.optString("equipment",""),name)
                ||SceneSessionContinuity.mentions(sheet.optString("equipment",""),name);
            for(int i=0;i<ledger.length();i++){
                JSONObject item=ledger.optJSONObject(i);
                if(item!=null&&item.optInt("quantity",0)>0&&SceneSessionContinuity.identity(name).equals(SceneSessionContinuity.identity(item.optString("name"))))return true;
            }
            return false;
        }
        if("feature".equals(kind)){
            for(String bucket:new String[]{"class_resources","subclass_resources","species_resources","feat_resources","volo_feat_resources"}){
                JSONObject res=sheet.optJSONObject(bucket);
                if(res==null)continue;
                java.util.Iterator<String> keys=res.keys();
                while(keys.hasNext()){
                    String key=keys.next();JSONObject entry=res.optJSONObject(key);
                    if(entry!=null&&(SceneSessionContinuity.identity(name).equals(SceneSessionContinuity.identity(key))
                        ||SceneSessionContinuity.identity(name).equals(SceneSessionContinuity.identity(entry.optString("label")))))
                        return entry.has("current")&&entry.optInt("current",0)>0;
                }
            }
            for(String field:new String[]{"features","class_features","subclass_features","species_features","feats"})
                if(SceneSessionContinuity.mentions(sheet.optString(field,""),name))return true;
        }
        return false;
    }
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
        String speaker=Pattern.quote(name);
        return Pattern.compile("(?im)^\\s*"+speaker+"\\s*:\\s*[-—–]").matcher(narration).find();
    }
}
