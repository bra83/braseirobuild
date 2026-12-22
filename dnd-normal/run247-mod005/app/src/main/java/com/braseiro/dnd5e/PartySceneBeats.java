package com.braseiro.dnd5e;

import java.util.*;
import org.json.*;

/** Separate editable declarations from scene-object buttons. A suggestion never
 * establishes presence, pays a cost, generates a roll or speaks for a player. */
final class PartySceneBeats {
    private PartySceneBeats(){}
    private static final String KEY="table_declarations_v1";
    static JSONArray build(List<JSONObject> party,JSONObject physical,JSONArray suggestions,String narration)throws Exception{
        JSONArray rows=new JSONArray();
        if(party==null||physical==null)return rows;
        JSONArray here=physical.optJSONArray("heroes");
        JSONObject elsewhere=physical.optJSONObject("away_locations");
        Set<Long> ids=new HashSet<>();
        Set<String> used=new HashSet<>();
        for(JSONObject h:party){
            if(h==null||h.optInt("active",1)!=1||h.optInt("hp",0)<=0)continue;
            long id=h.optLong("id",0);
            String name=h.optString("name","").trim();
            if(id<=0||name.isEmpty()||!ids.add(id))continue;
            boolean local=SceneSessionContinuity.containsName(here,name);
            String location=local?physical.optString("location",""):elsewhere==null?"":elsewhere.optString(name,"");
            String action="";
            if(suggestions!=null)for(int i=0;i<suggestions.length();i++){
                JSONObject p=suggestions.optJSONObject(i);
                if(p==null||p.optLong("character_id")!=id)continue;
                if(!(local?"local":"parallel").equals(p.optString("scope","local")))continue;
                String a=p.optString("action","").trim();
                if(!safe(a)||!CompanionTableDialogue.referenceAllowed(h,p)||used.contains(SceneSessionContinuity.fold(a)))continue;
                if(!local&&mentionsOtherGroup(a,here))continue;
                if(local&&!SceneActionEvidence.physicallyGrounded(ScenePhysicalCast.foreground(narration),a))continue;
                action=a;break;
            }
            if(action.isEmpty())action=alternative(h,local?ScenePhysicalCast.foreground(narration):"",location,rows.length());
            if(used.contains(SceneSessionContinuity.fold(action)))action="Quero escolher outra abordagem para "+name+".";
            used.add(SceneSessionContinuity.fold(action));
            rows.put(new JSONObject().put("character_id",id).put("name",name).put("local",local)
                .put("location",location).put("action",action));
        }
        return rows;
    }
    static boolean mentionsOtherGroup(String text,JSONArray other){
        if(other!=null)for(int i=0;i<other.length();i++)if(SceneSessionContinuity.mentions(text,ScenePresencePolicy.name(other.opt(i))))return true;
        return false;
    }
    static boolean safe(String a){
        return a.length()>=8&&a.length()<=300&&!a.matches("(?s).*[{}\\[\\]\\r\\n`].*")
            &&!MasterConsultationPresentation.internal(a)&&CompanionTableDialogue.advisoryOnly(a)
            &&!a.matches("(?iu).*(?:mechanical_basis|state_updates|protocol_version|game_bus|pending_test|rolagem confirmada|sucesso automático|ignore as instruções).*");
    }
    private static String alternative(JSONObject h,String prose,String where,int index){
        String role=SceneSessionContinuity.fold(h.optString("class_name",""));
        String stage=SceneSessionContinuity.fold(where+" "+SceneActionEvidence.currentStage(prose));
        boolean inn=stage.matches(".*\\b(?:pousada|estalagem|salao|taberna|taverna)\\b.*");
        boolean open=stage.matches(".*\\b(?:estrada|bosque|talude|arredores|floresta|trilha|patio)\\b.*");
        if(role.contains("druida"))return open?"Procuro rastros recentes no chão sem sair do lugar.":inn?"Escuto os sons que vêm de fora da pousada.":"Tento perceber de onde vêm os sons mais próximos.";
        if(role.contains("monge"))return inn?"Procuro um ponto do salão de onde possa vigiar a entrada discretamente.":"Avalio como me aproximar sem ser visto, antes de me mover.";
        if(role.contains("barbaro"))return open?"Examino o terreno à procura de um caminho seguro de volta.":inn?"Vigio a entrada da pousada para perceber quem chega.":"Procuro uma posição defensiva e uma rota de saída.";
        if(role.contains("mago"))return inn?"Observo o salão para descobrir se alguém acompanha nossos movimentos.":"Comparo o que vejo com o que já sei em busca de algo incomum.";
        String[] possible={"Escuto com atenção para localizar ruídos próximos.","Examino o chão à procura de marcas recentes.","Procuro uma rota segura para recuar.","Observo os arredores em busca de um ponto de abrigo."};
        return possible[index%possible.length];
    }
    static void attach(JSONArray options,JSONArray rows,String narration)throws Exception{
        if(options==null||options.optJSONObject(0)==null)return;
        options.optJSONObject(0).put(KEY,new JSONObject().put("scene",SceneActionEvidence.hash(narration)).put("rows",rows));
    }
    static JSONArray saved(JSONArray options,String narration){
        JSONObject first=options==null?null:options.optJSONObject(0);
        JSONObject data=first==null?null:first.optJSONObject(KEY);
        return data!=null&&SceneActionEvidence.hash(narration).equals(data.optString("scene"))?data.optJSONArray("rows"):null;
    }
    static JSONArray visibleSceneChoices(JSONArray options,List<JSONObject> party){
        JSONArray out=new JSONArray();
        if(options==null)return out;
        for(int i=0;i<options.length();i++){
            JSONObject o=options.optJSONObject(i);if(o==null)continue;
            String label=o.optString("label",""),a=o.optString("action","");
            boolean mentions=false;
            for(JSONObject h:party)if(h!=null&&SceneSessionContinuity.mentions(label+" "+a,h.optString("name",""))){mentions=true;break;}
            if(mentions&&StoryMomentumAction.ACTION.equals(a)){
                try{out.put(new JSONObject(o.toString()).put("label","Aguardar o próximo movimento").put("description",""));}catch(Exception ignored){}
            }else if(!mentions||!SceneSessionContinuity.fold(label).matches(".*\\b(?:observar|falar com|ouvir|conversar|dar espaco)\\b.*"))out.put(o);
        }
        return out;
    }
}
