package com.braseiro.dnd5e;
import org.json.JSONArray;
import org.json.JSONObject;

/** Materialize an already presented field discovery as finite local stock.
 * No inventory grant, no dice fabrication, no reset of consumed stock. */
final class WilemFieldDiscovery {
    private WilemFieldDiscovery(){}
    static JSONObject repair(JSONObject scene,JSONObject story)throws Exception{
        JSONObject out=new JSONObject(scene.toString());
        String action=story.optString("last_action"),prose=story.optString("last_narration");
        String a=SceneSessionContinuity.fold(action),n=SceneSessionContinuity.fold(prose);
        if(!n.matches("^wilem voce .*")&&!n.matches("^willem voce .*"))return out;
        if(!WilemNarrativeForage.request(action,"Wilem"))return out;
        // A location or plant mentioned in a memory, plan or dialogue is not a discovery.
        boolean outdoor=n.matches(".*\\b(?:taludes|arredores|bosque|floresta|mata|trilha|prado|margens umidas)\\b.*");
        boolean seen=n.matches(".*\\b(?:identifica|encontra|avista|observa|distingue|nota|percebe|reconhece)\\b.*");
        if(!outdoor||!seen||n.matches(".*\\b(?:nao encontra|nao identifica|nao avista|nao ha|nenhum exemplar)\\b.*"))return out;
        JSONArray plants=new JSONArray();
        if(n.contains("raiz forte"))plants.put("raiz_forte");
        if(n.contains("erva de sao joao"))plants.put("erva_sao_joao");
        if(n.matches(".*\\b(?:ervas culinarias|ervas silvestres)\\b.*"))plants.put("ervas");
        if(n.matches(".*\\bcogumelos comestiveis\\b.*"))plants.put("cogumelo");
        if(plants.length()==0)return out;
        String location=out.optString("location","").trim(),loc=SceneSessionContinuity.fold(location);
        if(location.isEmpty()||out.optString("hex_id","").isEmpty())return out;
        if(loc.matches("^(?:pousada|estalagem|taverna)\\b.*")&&!loc.matches(".*\\b(?:salao|quarto|corredor|interior)\\b.*")){
            location="Arredores de "+location;
            out.put("location",location);
        }else if(!loc.matches(".*\\b(?:taludes|arredores|bosque|floresta|mata|trilha|prado|campo|horta|margem|margens|estrada)\\b.*"))return out;
        JSONArray clues;
        try{clues=new JSONArray(out.optString("clues_json","[]"));}catch(Exception e){return new JSONObject(scene.toString());}
        for(int i=0;i<plants.length();i++){
            String id=plants.optString(i),key="field-"+IntegrityHash.sha256(out.optString("hex_id")+"|"+SceneSessionContinuity.fold(location)+"|"+id).substring(0,24);
            boolean exists=false;
            for(int j=0;j<clues.length();j++){
                JSONObject c=clues.optJSONObject(j);
                if(c!=null&&"wilem_forage_node".equals(c.optString("type"))&&id.equals(c.optString("ingredient_id"))
                    &&SceneSessionContinuity.fold(location).equals(SceneSessionContinuity.fold(c.optString("location")))){exists=true;break;}
            }
            if(!exists)clues.put(new JSONObject().put("type","wilem_forage_node").put("id",key)
                .put("ingredient_id",id).put("location",location).put("quantity",3).put("dc",12)
                .put("revision","presented-field-v1").put("origin","accepted_scene_discovery"));
        }
        out.put("clues",clues).put("clues_json",clues.toString());
        return out;
    }
}
