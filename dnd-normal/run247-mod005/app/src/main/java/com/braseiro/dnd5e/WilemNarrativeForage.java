package com.braseiro.dnd5e;
import org.json.JSONArray;
import org.json.JSONObject;

/** Local ingress for the existing optional cookbook procedure. No provider grant. */
final class WilemNarrativeForage {
    private WilemNarrativeForage(){}
    static boolean isWilem(String actor){return "wilem".equals(SceneSessionContinuity.identity(actor));}
    static String explicitActor(String action,JSONArray party,String selected){
        String a=SceneSessionContinuity.fold(action);
        String named=SceneSessionContinuity.actor(action,party);
        if(!named.isEmpty())return named;
        for(int i=0;i<party.length();i++){
            String n=ScenePresencePolicy.name(party.opt(i)),k=SceneSessionContinuity.identity(n);
            if(!k.isEmpty()&&(" "+a.replaceAll("\\bwillem\\b","wilem")+" ").startsWith(" "+k+" "))return n;
        }
        return selected==null?"":selected;
    }
    static boolean request(String action,String actor){
        if(!isWilem(actor))return false;
        String a=SceneSessionContinuity.fold(action);
        if(a.matches(".*\\b(?:nao|se eu|e se|antes de|posso|consigo|pretendo|como|por que)\\b.*")||action.trim().endsWith("?"))return false;
        if(a.matches(".*\\b(?:compro|comprar|vendo|vender|cozinhar|cozinho|preparar receita)\\b.*"))return false;
        boolean verb=a.matches(".*\\b(?:colher|colho|colhe|colhendo|coletar|coleto|coleta|coletando|buscar|busco|busca|buscando|procurar|procuro|procura|procurando|recolher|recolho|recolhendo|forragear)\\b.*");
        boolean resource=a.matches(".*\\b(?:ervas?|plantas?|ingredientes?|raizes|raiz|cogumelos?|frutos?|folhas?|mais|batatas?|nabo|cenoura)\\b.*");
        return verb&&resource;
    }
    static boolean travelFirst(String action){
        String a=SceneSessionContinuity.fold(action);
        return a.matches(".*\\b(?:vou|vai|ir|sigo|caminho|saio|entro|retorno|volto|dirijo)\\b.*\\b(?:na|no|ao|a|para|ate|pela|pelo) (?:a |o )?(?:floresta|bosque|mata|horta|prado|arredores|estrada|trilha|campo|pousada|taverna)\\b.*");
    }
    static JSONArray candidates(JSONArray offers,String action){
        JSONArray out=new JSONArray();
        String a=SceneSessionContinuity.fold(action);
        boolean root=a.contains("raiz forte"),john=a.contains("erva de sao joao");
        for(int i=0;i<offers.length();i++){
            JSONObject o=offers.optJSONObject(i);if(o==null)continue;
            String id=o.optString("ingredient_id"),name=SceneSessionContinuity.fold(o.optString("name"));
            if(root||john){if(root&&"raiz_forte".equals(id)||john&&"erva_sao_joao".equals(id))out.put(o);continue;}
            if(a.matches(".*\\b(?:ervas?|plantas?|folhas?)\\b.*")&&!a.matches(".*\\b(?:ingredientes?|cogumelos?|frutos?)\\b.*")){
                if(id.equals("ervas")||id.equals("raiz_forte")||id.equals("erva_sao_joao"))out.put(o);
            }else if(a.matches(".*\\bcogumelos?\\b.*")&&!a.contains("ingrediente")){
                if(id.equals("cogumelo"))out.put(o);
            }else if(!name.isEmpty())out.put(o);
        }
        return out;
    }
    /** Only simple availability questions, not multi-action requests or rules questions. */
    static boolean availabilityQuestion(String raw,String actor){
        if(!isWilem(actor))return false;
        String q=SceneSessionContinuity.fold(raw).replaceFirst("^(?:wilem|willem) ","");
        return q.matches("^(?:(?:eu )?(?:posso|consigo|da para|poderia) (?:colher|coletar|recolher) (?:mais|outras?|outros?) (?:ervas?|plantas?|ingredientes?|folhas?|cogumelos?|raizes|raiz forte|erva de sao joao)?|(?:ainda )?(?:ha|tem|existem|existe|restam) mais (?:ervas?|plantas?|ingredientes?|folhas?|cogumelos?|raizes|raiz forte|erva de sao joao)?)(?: (?:aqui|neste local|nessa fonte|nesta fonte|no local))?$")
            ||q.matches("^(?:eu )?(?:posso|consigo|da para|poderia) (?:colher|coletar|recolher) mais$");
    }
    static String availabilityAnswer(JSONArray offers,String question){
        JSONArray matches=candidates(offers,question);
        if(matches.length()==0)return "Wilem, não há porção coletável confirmada para esse pedido no local atual. Você pode procurar outra fonte; não recolheu nada com esta consulta.";
        StringBuilder answer=new StringBuilder("Wilem, sim. Há recursos coletáveis confirmados: ");
        for(int i=0;i<matches.length();i++){
            JSONObject offer=matches.optJSONObject(i);if(offer==null)continue;
            if(i>0)answer.append("; ");
            answer.append(offer.optString("name")).append(" (até ").append(offer.optInt("quantity")).append(" un.)");
        }
        return answer.append(". Declare a coleta na história para resolver a nova tentativa. A consulta não consome recursos nem exige rolagem.").toString();
    }
    static String prose(JSONObject offer,JSONObject result){
        String name=offer.optString("name","ingrediente");
        int quantity=result.optInt("quantity",0);
        if(quantity>0)return "Wilem, você examina o recurso e consegue colher "+quantity+" unidade(s) de "+name+". Você guarda o que recolheu e registra a identificação e a quantidade no seu caderno de campo. "+(result.optBoolean("can_collect_more")?"Ainda há "+result.optInt("remaining")+" unidade(s) aproveitáveis nesta fonte, se quiser colher mais.":"Não há mais porções disponíveis desta fonte.")+" O que você faz agora?";
        return "Wilem, você examina o recurso de "+name+", mas não consegue colher uma porção aproveitável desta vez. Nenhum ingrediente foi recolhido. Hoje você precisa procurar outra fonte ou voltar em outro dia. O que você faz agora?";
    }
}
