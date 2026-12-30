package com.braseiro.dnd5e;

import java.util.*;
import org.json.*;

/** One interval, several independent checks. Only host-bound rolls count.
 * An unconfirmed draft is never evidence of an earlier outcome. */
final class PartyResolution {
    private PartyResolution(){}
    private static String fold(String text){return SceneSessionContinuity.fold(text==null?"":text);}
    static String requested(String action){
        String n=fold(action);
        if(n.matches(".*\\b(?:sem teste|sem rolar|nao quero rolar|nao vou usar)\\b.*"))return "";
        if(n.matches(".*\\b(?:usar|uso|testar|teste de|rolar|recorro a|utilizar|utilizo) (?:a |minha |a minha )?percepcao\\b.*")
                &&n.matches(".*\\b(?:escutar|ouvir|detectar|procurar|perceber|notar|vigiar|descobrir|verificar|investigar)\\b.*"))return "Percepção";
        if(n.matches(".*\\b(?:usar|uso|testar|teste de|rolar|recorro a|utilizar|utilizo) (?:a |minha |a minha )?natureza\\b.*")
                &&n.matches(".*\\b(?:identificar|reconhecer|descobrir|distinguir|determinar|procurar|verificar)\\b.*"))return "Natureza";
        if(n.matches(".*\\b(?:usar|uso|testar|teste de|rolar|recorro a|utilizar|utilizo) (?:a |minha |a minha )?sobrevivencia\\b.*")
                &&n.matches(".*\\b(?:estimar|prever|rastrear|procurar|determinar|descobrir|seguir rastros|orientar)\\b.*"))return "Sobrevivência";
        if(DndActionCheckPolicy.activePerceptionSearch(action))return "Percepção";
        return "";
    }
    static String singleSkill(String input){
        if(input==null||input.length()>600||input.trim().endsWith("?")||PartyTurnBatch.isBatch(input))return "";
        String n=fold(input);
        if(n.contains("mecanica local verificada")||n.contains("resultado de rolagem")||n.contains("rolagem registrada")
                ||n.contains("resultado de teste obrigatorio")||n.startsWith("consulta auxiliar"))return "";
        String action=input.substring(actor(input).isEmpty()?0:input.indexOf(':')+1).trim();
        if(!fold(action).matches("^(?:eu )?(?:vou|quero|posso usar|uso|tento|utilizo|recorro|pretendo|rolo|faco|realizo|solicito|peco)\\b.*"))return "";
        if(!fold(action).matches(".*\\b(?:natureza|sobrevivencia|percepcao)\\b.*"))return "";
        return requested(action);
    }
    static String actor(String input){
        int colon=input.indexOf(':');
        if(colon<1||colon>50)return "";
        String name=input.substring(0,colon).trim();
        return name.matches("[\\p{L}][\\p{L} '\\-]*")?name:"";
    }
    static String singleInstruction(String input){
        String skill=singleSkill(input);
        if(skill.isEmpty())return "";
        return "\nPeça o dado de "+(actor(input).isEmpty()?"quem declarou a ação":actor(input))+" — "+ability(skill)+" ("+skill+"). Em pending_test inclua required=true, type=ability, character, ability, skill, target, dc numérica e reason. Pare antes do resultado e de qualquer alteração.";
    }
    static boolean wrongSingle(String action,JSONObject test){
        String skill=singleSkill(action);
        if(skill.isEmpty())return false;
        String who=actor(action);
        return test==null||!test.optBoolean("required",true)||test.optInt("dc")<5||test.optInt("dc")>30
            ||!"ability".equals(DndPendingRollRules.kind(test))
            ||test.optString("character").trim().isEmpty()||(!who.isEmpty()&&!fold(who).equals(fold(test.optString("character"))))
            ||!fold(skill).equals(fold(test.optString("skill")))
            ||!DndPendingRollRules.abilityKey(ability(skill)).equals(DndPendingRollRules.abilityKey(test.optString("ability")));
    }
    static String ability(String skill){return "Natureza".equals(skill)?"Inteligência":"Sabedoria";}
    private static boolean done(JSONObject prior,String who,String skill){
        if(prior==null)return false;
        if(fold(who).equals(fold(prior.optString("character")))&&fold(skill).equals(fold(prior.optString("skill"))))return true;
        JSONArray history=prior.optJSONArray("resolved_checks");
        for(int i=0;history!=null&&i<history.length();i++){
            JSONObject h=history.optJSONObject(i);
            if(h!=null&&fold(who).equals(fold(h.optString("actor")))&&fold(skill).equals(fold(h.optString("skill"))))return true;
        }
        return false;
    }
    static Map<String,String> remaining(String action,JSONObject prior){
        Map<String,String> waiting=new LinkedHashMap<>();
        for(Map.Entry<String,String> e:PartyTurnBatch.parse(action).entrySet()){
            String skill=requested(e.getValue());
            if(!skill.isEmpty()&&!done(prior,e.getKey(),skill))waiting.put(e.getKey(),skill);
        }
        return waiting;
    }
    enum OutcomeStatus {
        SUCCESS, FAILURE, PARTIAL, BLOCKED, NO_EFFECT, PENDING_CHECK, PENDING_DECISION, UNKNOWN;
        static OutcomeStatus parse(String raw){
            String s=fold(raw).replace(' ','_');
            switch(s){
                case "success": case "sucesso": case "ok": return SUCCESS;
                case "failure": case "falha": case "fracasso": return FAILURE;
                case "partial": case "parcial": case "progresso_parcial": return PARTIAL;
                case "blocked": case "impedimento": case "impedido": return BLOCKED;
                case "no_effect": case "sem_efeito": case "ausencia_de_efeito": case "ausencia_de_efeito_justificada": return NO_EFFECT;
                case "pending_check": case "pending_test": case "teste_pendente": return PENDING_CHECK;
                case "pending_decision": case "decisao_pendente": return PENDING_DECISION;
                default: return UNKNOWN;
            }
        }
        boolean isResolved(){return this!=UNKNOWN&&this!=PENDING_CHECK&&this!=PENDING_DECISION;}
    }

    static final class ActorOutcome {
        final String character;
        final String action;
        final OutcomeStatus status;
        final String summary;
        final String evidence;
        final boolean structured;
        ActorOutcome(String character,String action,OutcomeStatus status,String summary,String evidence,boolean structured){
            this.character=character;this.action=action;this.status=status;
            this.summary=summary==null?"":summary.trim();
            this.evidence=evidence==null?"":evidence.trim();
            this.structured=structured;
        }
    }

    static Map<String,ActorOutcome> parseStructuredOutcomes(String batchAction,JSONObject env){
        Map<String,ActorOutcome> out=new LinkedHashMap<>();
        JSONArray proofs=env==null?null:env.optJSONArray("individual_results");
        if(proofs==null)return out;
        Map<String,String> declared=PartyTurnBatch.parse(batchAction);
        for(int i=0;i<proofs.length();i++){
            JSONObject item=proofs.optJSONObject(i);
            if(item==null)continue;
            String who=item.optString("character","").trim();
            if(who.isEmpty())continue;
            String matchedName=null;
            String matchedAction=item.optString("action","").trim();
            for(Map.Entry<String,String> d:declared.entrySet()){
                if(fold(d.getKey()).equals(fold(who))){
                    matchedName=d.getKey();
                    if(matchedAction.isEmpty())matchedAction=d.getValue();
                    break;
                }
            }
            if(matchedName==null)continue;
            OutcomeStatus status=OutcomeStatus.parse(item.optString("status",""));
            String summary=item.optString("summary",item.optString("outcome","")).trim();
            String evidence=item.optString("evidence","").trim();
            if(out.containsKey(fold(matchedName)))status=OutcomeStatus.UNKNOWN;
            out.put(fold(matchedName),new ActorOutcome(matchedName,matchedAction,status,summary,evidence,true));
        }
        return out;
    }

    static boolean isAttemptOnly(String text){
        String s=fold(text);
        if(s.isEmpty())return true;
        return s.matches(".*\\b(?:vou verificar|vou usar|posso usar|pretendo|vou tentar|tenta captar|tenta ouvir|tenta escutar|busca tracos|avalia a velocidade|para verificar|para identificar)\\b.*")
            &&!s.matches(".*\\b(?:mas|porem|contudo|descobre|conclui|identifica|reconhece|encontra|constata|percebe que|nao consegue|nao ha|impossivel|responde|recebe)\\b.*");
    }

    static String instruction(String action,JSONObject prior){
        Map<String,String> waiting=remaining(action,prior);
        String base="\nRESOLUÇÃO SIMULTÂNEA. Todas as declarações pertencem ao mesmo instante. Não repita a intenção em fala de companheiro. Não cobre novamente dados já verificados. ";
        if(!waiting.isEmpty()){
            Map.Entry<String,String> first=waiting.entrySet().iterator().next();
            return base+"Para esta resposta solicite somente o próximo dado de "+first.getKey()+" — "+ability(first.getValue())+" ("+first.getValue()+"). "
                +"Objetivo: "+PartyTurnBatch.declarationFor(action,first.getKey())+". Testes restantes: "+waiting+". "
                +"Em pending_test informe required=true, type=ability, character, ability, skill, target concreto, dc numérica justificada pela cena e reason. "
                +"Narre o obstáculo e peça a rolagem sem antecipar desfechos. Aguarde todos os dados para narrar os resultados juntos. Nenhuma alteração, opção ou gasto nesta pausa.";
        }
        return base+"Se ainda houver outro risco relevante solicite somente o teste devido com alvo. Caso contrário, conclua TODAS as declarações, inclusive as dos dados anteriores. "
            +"Um parágrafo por autor começando por Nome, você. Diga o que foi descoberto, o que mudou, uma falha concreta, impedimento ou progresso mensurável. "
            +"Para buscas indique o que encontrou ou o limite do que conseguiu verificar. Para previsões dê uma estimativa ou explique por que foi impossível. "
            +"Para perguntas inclua a resposta do interlocutor no mesmo parágrafo. Para tarefas comuns diga em que estado ficaram os objetos ou a situação. "
            +"Inclua obrigatoriamente no JSON o campo individual_results como lista com um objeto por personagem contendo: character (nome exato), action (resumo da ação), "
            +"status (success|failure|partial|blocked|no_effect|pending_check|pending_decision), summary (desfecho concreto) e evidence (trecho correspondente da prosa). Não escreva esses campos na prosa.";
    }
    static boolean concrete(String passage){
        for(String sentence:passage.split("[.!?;\\n]+")){
            String s=fold(sentence);
            if(s.matches(".*\\b(?:vou usar|posso usar|tenta captar|tenta ouvir|tenta escutar|busca tracos|avalia a velocidade|vou verificar|vou procurar|vou escutar|tento ouvir|tento escutar)\\b.*")&&!s.contains(" mas "))continue;
            if(s.isEmpty()||s.matches(".*\\b(?:vou verificar|vou usar|posso usar|pretendo|vou tentar|tento|busco|procuro|para ver se|tenta|busca|procura|observa|avalia|examina|concentra|verifica se|a procura de|tentando|avaliando|procurando)\\b.*")
                    &&!s.matches(".*\\b(?:mas|porem|contudo|descobre|conclui|identifica|reconhece|encontra|constata|percebe que)\\b.*"))continue;
            if(s.matches(".*\\b(?:identifica|reconhece|encontra|localiza|descobre|distingue|percebe|ouve|escuta|nota|confirma|constata|conclui|estima que|calcula que|preve que|nao consegue|nao ha|nenhum|nenhuma|impossivel|impede|encobre|abafa|oculta|durara|deve durar|vai durar|horas?|minutos?|ate o meio dia|ate o anoitecer|responde|aceita|recusa|revela|entrega|recebe|cede|falha|consegue|termina|completa|metade|restam|faltam|firma|acomoda|aquece|aquecer|acende|apaga|abre|fecha|prepara|serve|traz|pousa|apoia|explica|informa|avisa|indica|concorda|assente|acalma|silencia|organiza|arruma|ajusta|tranca|destranca|limpa|separa|recolhe|colhe|anota|registra)\\b.*"))return true;
        }
        return false;
    }
    static boolean spokenReply(String actor,String declaration,String passage,Set<String> heroes){
        if(!fold(declaration).matches(".*\\b(?:pergunto|perguntar|peco|pergunte|converso|falo|digo|questiono|indago|convido|proponho|sugiro|consulto|pergunta|quero saber)\\b.*"))return false;
        java.util.regex.Matcher replies=java.util.regex.Pattern.compile("(?m)^[ \\t—–*-]*([\\p{L}][\\p{L}' -]{0,48}):[ \\t*—–\"“-]*([^\\r\\n]+)").matcher(passage);
        while(replies.find()){
            String speaker=fold(replies.group(1)),answer=fold(replies.group(2));
            if(speaker.equals(fold(actor))||speaker.matches("narrador|mestre|teste|resultado|sistema")||answer.length()<5)continue;
            boolean otherHero=false;
            for(String name:heroes)if(fold(name).equals(speaker))otherHero=true;
            if(otherHero&&!fold(declaration).contains(speaker))continue;
            if(!answer.matches("^(?:vou tentar|vou verificar|tento|pretendo|deixe me ver)\\b.*"))return true;
        }
        return false;
    }
    private static boolean structuredOutcomeMatchesProse(ActorOutcome outcome,String name,String view,String fullStory){
        if(outcome==null||!outcome.status.isResolved())return false;
        String claim=!outcome.evidence.isEmpty()?outcome.evidence:outcome.summary;
        if(claim.length()<8||isAttemptOnly(claim))return false;
        return SceneSessionContinuity.mentions(fullStory,name)&&fold(view).contains(fold(claim));
    }
    static String problem(String action,JSONObject env,JSONObject prior){
        return assess(action,env,prior,null);
    }
    // A language heuristic can request review. It cannot veto ordinary play.
    // Missing actors and checks still need a complete response from the GM.
    static String blocker(String action,JSONObject env,JSONObject prior,List<String> review){
        Objects.requireNonNull(review).clear();
        return assess(action,env,prior,review);
    }
    private static String assess(String action,JSONObject env,JSONObject prior,List<String> review){
        if(!PartyTurnBatch.isBatch(action))return "";
        Map<String,String> waiting=remaining(action,prior);
        JSONObject check=env.optJSONObject("pending_test");
        boolean pending=DndRollContinuation.requiresCheck(check);
        String story=env.optString("narration","");
        Map<String,String> views=PartyTurnBatch.perspectives(action,story);
        if(!waiting.isEmpty()){
            Map.Entry<String,String> first=waiting.entrySet().iterator().next();
            String expected=first.getKey()+" — "+ability(first.getValue())+" ("+first.getValue()+")";
            if(!pending||!fold(first.getKey()).equals(fold(check.optString("character")))
                    ||!fold(first.getValue()).equals(fold(check.optString("skill")))
                    ||!DndPendingRollRules.abilityKey(ability(first.getValue())).equals(DndPendingRollRules.abilityKey(check.optString("ability")))
                    ||!"ability".equals(DndPendingRollRules.kind(check))||check.optInt("dc")<5||check.optInt("dc")>30
                    ||check.optString("target",check.optString("target_name","")).trim().isEmpty())
                return "Falta um teste válido com alvo e dificuldade para "+expected;
            for(String name:waiting.keySet()){
                String view=views.get(name);
                if(DndActionCheckPolicy.unresolvedOutcomeClaimed(view)||DndActionCheckPolicy.perceptionOutcomeClaimed(view))
                    return "Resultado antecipado para "+name;
            }
            return "";
        }
        if(pending){
            String who=check.optString("character"),skill=check.optString("skill");
            if(!skill.isEmpty()&&done(prior,who,skill)&&!requested(PartyTurnBatch.declarationFor(action,who)).isEmpty())
                return "Teste já registrado para "+who;
            return "";
        }
        List<String> missing=new ArrayList<>();
        Map<String,ActorOutcome> structured=parseStructuredOutcomes(action,env);
        for(Map.Entry<String,String> e:views.entrySet()){
            String view=e.getValue(),name=e.getKey();
            ActorOutcome outcome=structured.get(fold(name));
            if(outcome!=null){
                if(outcome.status==OutcomeStatus.PENDING_CHECK)
                    return "Falta o teste solicitado para "+name+". Informe pending_test com alvo e dificuldade.";
                if(outcome.status==OutcomeStatus.PENDING_DECISION){
                    if(view!=null&&view.contains("?")&&review!=null)review.add(name);
                    else missing.add(name);
                    continue;
                }
                if(structuredOutcomeMatchesProse(outcome,name,view,story))continue;
                // Support legacy quoted passages without fabricating an outcome status.
                if(outcome.status==OutcomeStatus.UNKNOWN&&outcome.evidence.length()>=12
                    &&fold(view).contains(fold(outcome.evidence))&&!isAttemptOnly(outcome.evidence)
                    &&!outcome.evidence.trim().endsWith("?"))continue;
            }
            if(concrete(view)||spokenReply(name,PartyTurnBatch.declarationFor(action,name),view,views.keySet()))continue;
            boolean named=SceneSessionContinuity.mentions(story,name);
            boolean checkBound=!requested(PartyTurnBatch.declarationFor(action,name)).isEmpty()
                || (prior!=null&&fold(name).equals(fold(prior.optString("character"))));
            if(review!=null&&named&&!checkBound)review.add(name);
            else missing.add(name);
        }
        return missing.isEmpty()?"":"A resposta omitiu um participante ou deixou o resultado de um teste sem confirmação. Confira "+String.join(", ",missing)+".";
    }
}
