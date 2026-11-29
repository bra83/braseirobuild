package com.braseiro.dnd5e;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Novelty is a preference; current visible opportunities must remain selectable.
 * No filler, no tests, no new entities. The momentum CTA is owned elsewhere. */
final class SceneChoiceRecovery {
    private SceneChoiceRecovery(){}
    static void fill(JSONArray out,List<JSONObject> ordered,JSONArray history,String narration,String declared,JSONObject scene){
        if(out.length()>=3)return;
        List<JSONObject> candidates=new ArrayList<>(ordered);
        // A roster alone never establishes presence. Require a named actor
        // explicitly performing an onstage action or speaking in this beat.
        JSONArray party=scene==null?null:scene.optJSONArray("_option_party_roster");
        if(party!=null)for(int i=0;i<party.length();i++){
            JSONObject hero=party.optJSONObject(i);if(hero==null)continue;
            String name=hero.optString("name","").trim();
            if(name.length()<2||!name.matches("[\\p{L}][\\p{L} '\\-]{1,60}"))continue;
            String n=SceneActionEvidence.normalize(name);
            String stage=SceneActionEvidence.normalize(narration);
            if(!Pattern.compile("\\b"+Pattern.quote(n)+"\\s+(?:ergue|desvia|encolhe|ajeita|ajusta|observa|olha|fala|diz|pergunta|responde|segura|senta|puxa|sorri|franze|caminha|permanece)\\b").matcher(stage).find())continue;
            // Do not turn reported offstage actions into physical opportunities.
            if(stage.matches(".*\\b(?:relata|conta|lembra|menciona|disse) que "+Pattern.quote(n)+"\\b.*"))continue;
            // A reference in an explicit report/absence is never sufficient.
            if(stage.matches(".*\\b(?:sem|longe de|ausente|nao vejo|nao esta) "+Pattern.quote(n)+"\\b.*"))continue;
            try{
                candidates.add(new JSONObject().put("action_type","CONVERSAR").put("type","CONVERSAR")
                    .put("label","CONVERSAR • OUVIR "+name.toUpperCase(java.util.Locale.ROOT))
                    .put("action","Pergunto a "+name+" o que acha de nossos próximos passos.")
                    .put("_visible_dialogue_target",name)
                    .put("description","Ouvir a opinião do companheiro presente, sem determinar sua resposta."));
            }catch(Exception ignored){}
        }
        // First pass: unused decisions, even if the category is already used.
        // Second pass: prior offered (not executed) opportunities that still
        // pass the complete current-beat safety checks.
        for(int pass=0;pass<2&&out.length()<3;pass++)for(JSONObject c:candidates){
            if(out.length()>=3)break;
            String a=c.optString("action","");
            if(a.isEmpty()||StoryMomentumAction.isRequest(a)||!SceneActionEvidence.valid(c,narration)
                ||!SceneOptionDiversifier.isRelevantToCurrentBeat(a,narration)
                ||!SceneOptionDiversifier.isGroundedInScene(a,narration,new JSONObject())
                ||!SceneActionRelevance.diverse(c,out,scene,narration)
                ||sameDecision(c,declared,scene))continue;
            boolean duplicate=false;
            for(int i=0;i<out.length();i++)if(sameDecision(c,out.optJSONObject(i).optString("action",""),scene)){duplicate=true;break;}
            if(duplicate)continue;
            boolean recent=false;
            if(history!=null)for(int i=Math.max(0,history.length()-18);i<history.length();i++)if(sameDecision(c,history.optString(i,""),scene)){recent=true;break;}
            if(recent&&pass==0)continue;
            JSONObject bound=SceneActionEvidence.bind(c,narration);
            if(bound.length()>0){bound.remove("_visible_dialogue_target");out.put(bound);}
        }
    }
    private static boolean sameDecision(JSONObject candidate,String other,JSONObject scene){
        String target=candidate.optString("_visible_dialogue_target","");
        if(!target.isEmpty()&&scene!=null&&"talk".equals(SceneActionEvidence.family(other))){
            JSONArray roster=scene.optJSONArray("_option_party_roster");
            if(roster!=null)for(int i=0;i<roster.length();i++){
                JSONObject person=roster.optJSONObject(i);
                if(person==null)continue;
                String name=person.optString("name","");
                if(!name.isEmpty()&&!SceneActionEvidence.normalize(name).equals(SceneActionEvidence.normalize(target))
                        &&SceneActionEvidence.has(other,name)&&!SceneActionEvidence.has(other,target))return false;
            }
        }
        return SceneActionEvidence.sameDecision(candidate.optString("action",""),other);
    }
}
