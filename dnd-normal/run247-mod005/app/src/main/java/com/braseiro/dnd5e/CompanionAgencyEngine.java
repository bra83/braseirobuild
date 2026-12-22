package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import java.security.MessageDigest;
import java.util.List;
import java.util.Locale;

/** RUN189: character-scoped agency. No direct world, combat, inventory or rule mutations. */
public final class CompanionAgencyEngine {
    private CompanionAgencyEngine() {}
    public static String mode(String stored) {
        if ("companion".equals(stored) || "autonomous".equals(stored)) return "companion";
        // Legacy automated and assisted modes cannot silently gain new powers.
        if ("curated".equals(stored) || "assisted".equals(stored) || "combat_auto".equals(stored) || "system".equals(stored)) return "curated";
        return "manual";
    }
    public static String sceneFingerprint(AppDb db, JSONObject hero) {
        JSONObject scene=db.getSceneState(), map=db.getMapState(), combat=db.getCombatState();
        JSONObject control=db.getCharacterControl(hero.optLong("id",0));
        String value=db.getActiveMapProfile()+"|"+scene.optString("location","")+"|"+scene.optString("hex_id", "")+"|"+
          scene.optString("map_package_id", "")+"|"+scene.optInt("day_number",0)+"|"+scene.optDouble("clock_hour",0)+"|"+
          scene.optString("time_of_day", "")+"|"+scene.optString("weather", "")+"|"+scene.optString("lighting", "")+"|"+
          scene.optString("danger", "")+"|"+scene.optString("objective", "")+"|"+
          map.optString("current_hex_id","")+"|"+combat.optInt("running",0)+"|"+combat.optInt("round_no",0)+"|"+
          combat.optInt("turn_index",0)+"|"+hero.optLong("id",0)+"|"+hero.optInt("hp",0)+"|"+
          hero.optString("sheet_json", "")+"|"+hero.optString("spells", "")+"|"+hero.optString("equipment", "")+"|"+
          mode(control.optString("control_mode","manual"))+"|"+control.optString("tactics_json","{}");
        return digest(value);
    }
    public static String digest(String input){
        try{MessageDigest md=MessageDigest.getInstance("SHA-256");byte[] b=md.digest(input.getBytes("UTF-8"));StringBuilder out=new StringBuilder();for(int i=0;i<16;i++)out.append(String.format(Locale.US,"%02x", b[i]&255));return out.toString();}
        catch(Exception e){throw new IllegalStateException("SHA-256 unavailable",e);}
    }
    public static boolean characterCanPropose(AppDb db, JSONObject hero) {
        if(hero==null||hero.optLong("id",0)<=0||hero.optInt("active",1)!=1||hero.optInt("hp",1)<=0)return false;
        if(db.getCombatState().optInt("running",0)!=1)return true;
        for(JSONObject c:db.listCombatants()){
            if(c.optInt("active_turn",0)==1 && c.optString("name","").equalsIgnoreCase(hero.optString("name",""))) {
                String conditions=c.optString("conditions","").toLowerCase(Locale.ROOT);
                return c.optInt("hp",0)>0 && !conditions.contains("incapacitado") && !conditions.contains("inconsciente") && !conditions.contains("paralisado") && !conditions.contains("atordoado");
            }
        }
        return false;
    }
    public static String instruction(AppDb db, List<JSONObject> heroes, boolean adviceOnly){
        boolean normal="dnd".equalsIgnoreCase(db.getActiveMapProfile());
        StringBuilder b=new StringBuilder("\nRUN189 — COMPANHEIROS COM AGÊNCIA, sem override das regras compiladas.\n");
        b.append("Não narre nem escolha fala intencional ou ação por personagem EU CONTROLO. Silêncio não é autorização.\n");
        b.append("Companheiro autônomo só age por percepção acessível, interpretação falível, motivo individual e oportunidade ficcional. Não invente percepções sensoriais, magias, recursos ou segredos. Não force ação a cada batida; preserve o protagonismo do jogador.\n");
        b.append("COMPANHEIRO COM CURADORIA: iniciativa material NÃO autorizada jamais é ação concluída, gasto, movimento ou efeito. Uma proposta é intenção, não fato. Ordem explícita do jogador referente à proposta inequívoca é a autorização daquela ação, não autorização ampla; aplique somente pela validação mecânica normal e dado exigido.\n");
        if(normal)b.append("MESA D&D: uma ideia do personagem NÃO é uma mutação. Use companion_opinions.speech para a sugestão falada e companion_opinions.actions para as propostas selecionáveis, inclusive uso proposto de poderes e recursos limitados. Não envie companion_proposals neste fluxo de narração: as escolhas aguardam clique ou ordem do jogador na própria cena.\n");
        else b.append("Sugestão verbal é companion_opinions; iniciativa material nova que pede autorização é companion_proposals.\n");
        b.append("Em combate somente o combatente do turno pode iniciar ação. Sem rolagem automática quando a mesa exige rolagem manual.\n");
        if(adviceOnly)b.append("CONSULTA NÃO AVANÇANTE: apenas opiniões e hipóteses sem alterar tempo, mundo ou recursos; não execute nenhuma proposta nem cause eventos novos.\n");
        b.append("ELENCO CONTROLÁVEL E FATOS PERCEBIDOS (não inclui segredos do Mestre):\n");
        JSONArray present=new JSONArray();
        if(normal)try{
            JSONObject story=db.getStoryState();
            JSONObject physical=ScenePhysicalCast.forDisplay(db.getSceneState(),ScenePhysicalCast.saved(db.getPartyState()),
                ScenePhysicalCast.heroes(heroes),story.optString("last_action"),story.optString("last_narration"));
            present=physical.optJSONArray("heroes");
            if(!adviceOnly)b.append("Última posição confirmada dos subgrupos fora do foco (não é presença local): ").append(physical.optString("away_locations","{}")).append("\n");
            if(present==null)present=new JSONArray();
        }catch(Exception ignored){}
        if(normal){
            b.append("PRESENÇA FÍSICA NO INÍCIO DA BATIDA (não confundir com elenco ativo): ").append(present).append("\n");
            JSONArray eligible=new JSONArray();
            for(JSONObject hero:heroes)if(hero!=null&&hero.optInt("hp",0)>0&&hero.optInt("active",1)==1
                &&(!adviceOnly||SceneSessionContinuity.containsName(present,hero.optString("name","")))
                &&!"manual".equals(mode(db.getCharacterControl(hero.optLong("id",0)).optString("control_mode","manual"))))
                eligible.put(hero.optLong("id",0));
            b.append("PERSONAGENS INTERPRETADOS PELO MESTRE (IDs; fora do foco, use somente cena paralela): ").append(eligible).append("\n");
        }
        JSONArray known=new JSONArray();
        List<JSONObject> facts=db.listKnowledgeFacts(60);
        for(JSONObject hero:heroes){
            long id=hero.optLong("id",0);if(id<=0)continue;
            JSONObject ctl=db.getCharacterControl(id);String normalized=mode(ctl.optString("control_mode","manual"));
            b.append(" - [").append(id).append("] ").append(hero.optString("name", "Herói"))
              .append(" | modo=").append(normalized).append(" | classe=").append(hero.optString("class_name", ""))
              .append(" | objetivo=").append(shorten(ctl.optString("personal_goal",""),180))
              .append(" | tendências=").append(shorten(ctl.optString("arc_notes",""),200))
              .append(" | limites=").append(shorten(ctl.optString("tactics_json","{}"),220)).append("\n");
            if(normal)
                b.append("   Ficha registrada: ").append(shorten(MasterTableSummary.line(hero,normalized),1000)).append("\n");
            if("manual".equals(normalized))continue;
            for(JSONObject fact:facts){
                String visibility=fact.optString("visibility", "").toLowerCase(Locale.ROOT);
                boolean access="grupo".equals(visibility)||"party".equals(visibility);
                if("individual".equals(visibility)){
                    JSONArray receivers=new JSONArray();try{receivers=new JSONArray(fact.optString("known_by_json","[]"));}catch(Exception ignored){}
                    for(int i=0;i<receivers.length();i++)if(hero.optString("name", "").equalsIgnoreCase(receivers.optString(i)))access=true;
                }
                if(!access)continue;
                if(known.length()<30)known.put("["+hero.optString("name", "")+"] Relato conhecido: "+shorten(fact.optString("content",""),190));
            }
        }
        b.append("Relatos conhecidos (podem ser falsos; não validar ocultamente): ").append(known.toString()).append("\n");
        if(normal)b.append("Para cada herói ativo, considere o catálogo de capacidades e a oportunidade da própria cena. Gere propostas em companion_opinions.actions, com action, reason, cost_risk, reference_kind e reference_name; companheiros interpretados pelo Mestre verbalizam a melhor proposta em speech. Não inclua proposta não autorizada em state_updates, combat.updates, deslocamentos ou eventos.\n");
        else b.append("Se houver iniciativa material NOVA e ainda NÃO autorizada de personagem curated, inclua campo adicional JSON: companion_proposals:[{character_id:ID,action:'',reason_observed:'',cost_risk:''}]. Não inclua essas ações em state_updates, combat.updates, deslocamentos ou eventos como efeitos já ocorridos. Para diálogo/observação gratuita sem custos, pode narrar com discrição.\n");
        return b.toString();
    }
    private static String shorten(String s,int size){String t=(s==null?"":s).replaceAll("[\\r\\n]+"," ").trim();return t.length()>size?t.substring(0,size):t;}
    /** Persist validated curated *intentions* only; no mechanical effects are committed. */
    public static int stageCurated(AppDb db, JSONObject rawEnvelope, List<JSONObject> heroes){
        JSONArray proposals=rawEnvelope==null?null:rawEnvelope.optJSONArray("companion_proposals");if(proposals==null)return 0;
        int n=0;
        for(int i=0;i<Math.min(6,proposals.length());i++){
            JSONObject p=proposals.optJSONObject(i);if(p==null)continue;
            long heroId=p.optLong("character_id",0);JSONObject hero=null;
            for(JSONObject h:heroes){if(h.optLong("id",0)==heroId){hero=h;break;}}
            if(hero==null||!"curated".equals(mode(db.getCharacterControl(heroId).optString("control_mode"))))continue;
            if(!characterCanPropose(db,hero))continue;
            String action=shorten(p.optString("action",""),400),reason=shorten(p.optString("reason_observed",""),400),risk=shorten(p.optString("cost_risk",""),240);
            if(action.length()<6||reason.length()<8||risk.length()<3)continue;
            String fp=sceneFingerprint(db,hero);
            String proposalId=digest(db.getActiveMapProfile()+"|"+heroId+"|"+fp+"|"+action+"|"+reason);
            // A repeated AI answer is not a NEW proposal. Counting an ignored
            // insert as staged used to intercept narration forever on replay,
            // even after the player had already reviewed this intention.
            if(db.stageCompanionProposal(proposalId,heroId,hero.optString("name"),fp,action,reason,risk))n++;
        }
        return n;
    }
}
