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
        return "Em cada ponto de decisão relevante, faça a mesa conversar espontaneamente antes da pergunta final: "
            +"um ou mais companheiros NÃO manuais fisicamente presentes oferecem uma contribuição concreta quando tiverem algo relevante. Não espere o jogador pedir opiniões. Não obrigue todos a falar ou repetir sugestões. Use companion_opinions:[{character_id:ID,speech:'fala em primeira pessoa, o que percebeu, proposta concreta e risco',reference_kind:'none|spell|item|feature',reference_name:'nome registrado, se houver'}]. "
            +"São opiniões, NÃO ações realizadas: nenhuma rolagem, magia, deslocamento, recurso gasto ou novo fato oculto. "
            +"Use só a ficha, recursos disponíveis e conhecimento acessível a esse personagem. Se sugerir magia, item ou característica específica, declare reference_kind e reference_name; não diga que a ação já foi realizada. Não repita na narration a fala enviada neste campo. "
            +"Cada fala tem voz pessoal, refere-se a um detalhe observável da cena e oferece uma alternativa realizável em primeira pessoa. Evite relatório de ficha, probabilidades genéricas ou discurso sobre o motor. "
            +"Não use companion_proposals para mera sugestão verbal; esse campo é somente para uma iniciativa material que exige autorização agora. Se o jogador ordenar expressamente a ação que acabou de ouvir, trate a ordem inequívoca como declaração do jogador e arbitre pelas regras, sem pedir a mesma decisão de novo. "
            +"Se não houver interlocutor elegível ou houver teste pendente, companion_opinions=[].";
    }
    static String append(String narration,JSONArray proposals,List<JSONObject> heroes,JSONArray controls,JSONArray present){
        if(narration==null) narration="";
        if(proposals==null||heroes==null||controls==null||present==null)return narration;
        StringBuilder lines=new StringBuilder();
        Set<Long> seen=new HashSet<>();
        for(int i=0;i<proposals.length();i++){
            JSONObject proposal=proposals.optJSONObject(i);
            if(proposal==null)continue;
            long id=proposal.optLong("character_id",0);
            if(id<=0||seen.contains(id))continue;
            JSONObject hero=hero(heroes,id);
            if(hero==null||hero.optInt("active",1)!=1||hero.optInt("hp",0)<=0)continue;
            String name=hero.optString("name","").trim();
            if(name.isEmpty()||!SceneSessionContinuity.containsName(present,name)||!nonManual(controls,id))continue;
            String original=proposal.optString("speech","").trim();
            if(original.length()<12||original.length()>600||original.contains("{")||original.contains("}")||original.contains("```"))continue;
            String speech=GeneratedTextSanitizer.narrative(original).replaceAll("[\\r\\n]+"," ").trim();
            if(speech.length()<12||speech.length()>600||MasterConsultationPresentation.internal(speech)||speech.matches("(?i).*(mechanical_basis|pending_test|state_updates|game_bus|control_contract|protocol_version).*"))continue;
            if(!advisoryOnly(speech)||!referenceAllowed(hero,proposal))continue;
            if(alreadySpoke(narration,name,speech)){seen.add(id);continue;}
            if(lines.length()>0)lines.append("\n\n");
            lines.append(name).append(": — ").append(speech);
            seen.add(id);
        }
        if(lines.length()==0)return narration;
        // Keep the Master's decision question as the final utterance, not an
        // accidental action after the invitation. It may follow a paragraph.
        String text=narration.trim();int split=text.lastIndexOf('\n');
        String tail=split>=0?text.substring(split+1).trim():text;
        if(tail.length()<160&&tail.endsWith("?")&&SceneSessionContinuity.fold(tail).matches("^(?:o que|qual|quais|como|quem|voc[eê]s?|e agora).*")){
            String before=split>=0?text.substring(0,split).trim():"";
            return (before.isEmpty()?"":before+"\n\n")+lines+"\n\n"+tail;
        }
        return (text.isEmpty()?"":text+"\n\n")+lines+"\n\nO que vocês fazem?";
    }
    private static boolean advisoryOnly(String text){
        String n=SceneSessionContinuity.fold(text);
        // Reject obvious completed-action/receipt claims in an advisory field.
        // This is defense in depth, not a natural-language mechanics engine.
        return !n.matches(".*\\b(?:conjurei|lancei|gastei|rolei|causei|me transformei|peguei|recolhi|atravessei|entrei|ataquei|matei|derrotei|curei|usei)\\b.*");
    }
    private static boolean referenceAllowed(JSONObject hero,JSONObject proposal){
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
