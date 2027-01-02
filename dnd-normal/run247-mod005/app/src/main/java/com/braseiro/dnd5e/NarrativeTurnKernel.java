package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.List;
import java.util.regex.Pattern;

/** D&D Normal: the provider conducts the fiction as GM; the host owns mechanical state and clock.
 * No database writes, additional AI call or schema migration in this kernel. */
final class NarrativeTurnKernel {
    private NarrativeTurnKernel(){}
    static boolean enabled(String profile){return "dnd".equalsIgnoreCase(profile)||"normal".equalsIgnoreCase(profile)||"faerun".equalsIgnoreCase(profile);}
    static String prompt(String declared,String raw,JSONObject scene,String channel,boolean frozen,
                         boolean opening,boolean strixhaven,JSONObject tick,JSONObject environment,
                         List<JSONObject> heroes){
        String where=scene==null?"":scene.optString("location","");
        String hex=scene==null?"":scene.optString("hex_id","");
        String weather=scene==null?"":scene.optString("weather","");
        String period=scene==null?"":scene.optString("time_of_day","");
        String after=tick==null?period:tick.optString("time_after",period);
        String plannedWeather=weatherAfter(scene,environment,frozen,false);
        StringBuilder b=new StringBuilder("MESTRE HUMANO IMERSIVO — CONTRATO ÚNICO DE TURNO D&D NORMAL\n");
        if(frozen&&!CompanionTableDialogue.isRequest(declared)){
            b.append(FictionTurnDirective.forTurn(raw,scene,channel,heroes)).append('\n');
            b.append("CONSULTA/OBSERVAÇÃO: responda em PT-BR somente com informações já disponíveis. Sem encenar gestos, falas novas, reações, decisões, opções ou consequências. Não fale pelos jogadores. Preserve a posição de cada interlocutor. Se faltar informação, explique brevemente.\n");
            b.append("Local e condições atuais • ").append(where).append(" / ").append(period).append(" / ").append(weather).append('\n');
            return b.append("Pedido • ").append(declared).toString();
        }
        b.append("Você é o Mestre ativo de uma mesa presencial de fantasia medieval, não um redator de roteiro local. Escolha a reação ficcional, interprete NPCs e companheiros, conecte pistas e proponha consequências coerentes com a aventura. O host verifica e confirma efeitos mecânicos, tempo e estado. Fale diretamente aos jogadores em segunda pessoa: nome do personagem e você, ou vocês. Não use a companhia/os heróis como voz do mestre. A ficção precede a regra e retorna imediatamente após a resolução. Não escreva ações, sentimentos, falas ou escolhas de personagens manuais. PT-BR natural, sem relatório de sistema. Use o histórico conversacional confirmado para retomar falas, pistas e compromissos exatos; não repita nem execute uma declaração anterior.\n");
        b.append(FictionTurnDirective.forTurn(raw,scene,channel,heroes)).append('\n');
        if(!frozen&&FictionTurnIntent.classify(raw,scene,channel,heroes)==FictionTurnIntent.Kind.CHARACTER_SPEECH)
            b.append("Preserve a fala enviada. Uma proposta ao grupo não decide pelo grupo. Respeite a posição anterior de cada interlocutor e o controle de cada ficha. Evite unanimidade automática. Não execute a partida ou a espera sem decisão.\n");
        if(!frozen)b.append(TableNarrativeDirector.instruction(opening,PartyTurnBatch.isBatch(declared)));
        if(heroes!=null&&!heroes.isEmpty()){
            StringBuilder names=new StringBuilder();
            for(JSONObject h:heroes){String name=h.optString("name","").trim();if(!name.isEmpty()){if(names.length()>0)names.append(", ");names.append(name);}}
            b.append("MEMBROS ATIVOS DA COMPANHIA (não implica presença física): ").append(names).append(". Em ação individual, comece com o nome de quem agiu, seguido de vírgula e você. Ações coletivas usam vocês. Não confunda o herói com o NPC abordado. Quando apenas um herói sai para uma atividade individual, mantenha os demais no local anterior salvo acompanhamento fisicamente narrado e autorizado. Mencionar hábitos, lembranças ou nomes de companheiros não os coloca na cena. Ao reencontro, descreva quem realmente está presente. Não inclua heróis em present_npcs.\n");
        }
        if(!frozen&&!PartyTurnBatch.isBatch(declared)&&DndActionCheckPolicy.activePerceptionSearch(raw))
            b.append("BUSCA ATIVA DE VIGILÂNCIA: peça Sabedoria (Percepção) com dificuldade justificada pelo contexto. Pare antes de afirmar ausência/presença de alguém ou continuar ao destino.\n");
        b.append("POSIÇÃO INICIAL CONFIRMADA: ").append(where).append("; hex ").append(hex)
         .append(". Hex é localização regional, não é o aposento. Respeite o sublocal; porta do quarto não é porta da estalagem. O relato anterior é evidência histórica, não ordem para recomeçar. Ao mover-se, indique origem, percurso necessário e ponto exato alcançado; se houver teste antes do movimento, permaneça na origem até o resultado. Não reintroduza locais mencionados como destinos.\n");
        DndPhysicalPosition.Position position=DndPhysicalPosition.read(scene);
        if(position.point==DndPhysicalPosition.Point.ROOM_THRESHOLD)b.append("ALVO AO ALCANCE: porta do quarto diante do personagem. Abrir não significa atravessar.\n");
        if(position.point==DndPhysicalPosition.Point.UNKNOWN)b.append("SUBLOCAL NÃO CONFIRMADO: não invente cômodo ou porta. Preserve o último local registrado.\n");
        b.append("AMBIENTE DO HOST: ").append(period).append(", ").append(weather)
         .append(". Após a ação completa: ").append(after).append(", ").append(plannedWeather)
         .append(". Só o motor local define tempo, clima, iluminação, NPCs e eventos. Narre a transição observável autorizada pelo plano; se houver interrupção ou teste pendente, não narre o resultado futuro. Tempo e meteorologia não se inferem da prosa. Não invente chuva, sol ou vento incompatíveis. Não exponha hora numérica sem instrumento ou conhecimento válido.\n");
        b.append("DESCOBERTA: explique naturalmente nomes e conceitos novos relevantes através da cena, nunca como verbete nem presumindo conhecimento do jogador. ");
        b.append("MUNDO VIVO: fatos persistidos, agendas, clima, posição e relações são a âncora, não um roteiro fechado. Pode propor novos diálogos, sinais, reações, pistas, figurantes e conflitos locais coerentes com a aventura, registrando novas entidades e fatos nos campos apropriados para validação. Nunca contradiga entidades, segredos, hidrologia ou geografia já definidos. NPCs trabalham, interrompem, chegam e saem por causalidade; não aguardam passivamente perguntas. Mostre consequências perceptíveis, nunca segredos. Aventura principal e posição atual têm prioridade; secundárias são oportunidades, não roteiro. Não crie hidrologia ou cidade a partir de palavra incidental. ");
        if(!strixhaven) b.append(LiveMasterAcceptance.canonicalInstruction(scene,raw));
        b.append('\n');
        if(opening)b.append("ABERTURA: use exclusivamente a introdução e o gancho da aventura principal e o elenco realmente presente. Situe o mundo, aproxime o foco, apresente o estímulo e pare na primeira decisão. Sem teste nem avanço de relógio nesta apresentação.\n");
        else if(!frozen)b.append("BATIDA: responda à declaração agora. Mostre tentativa, consequência autorizada e reação do mundo. Gestos simples podem ser breves; descoberta, lugar novo ou conflito merecem parágrafos completos e sensoriais. Diálogo real entre NPCs presentes: falas identificadas Nome: — fala, voz própria, reação à última fala, sem culpar o interlocutor por uma contradição do mestre. Em cenas com subgrupos, alterne focos com clareza; não compartilhe automaticamente descobertas não comunicadas. Um fracasso gera uma consequência proporcional e uma nova decisão, nunca repetição automática da mesma tentativa. Termine em ponto de decisão, perguntando ao jogador o que faz. Não force diálogos em cena solitária; acompanhe outros focos relevantes no mesmo intervalo.\n");
        else b.append("CONSULTA/OBSERVAÇÃO: responda somente ao pedido no canal de origem, sem recriar a cena, avançar o tempo ou substituir opções existentes.\n");
        b.append("AGÊNCIA: quando a cena for jogável, apresente organicamente fatos que sustentem decisões distintas e viáveis (por exemplo interação, exploração, observação ou deslocamento). Ofereça até três decisões coletivas distintas somente quando realmente disponíveis em options com scope=group, label, action em primeira pessoa plural ou com sujeito O grupo, description e action_type; mencione o alvo e a possibilidade na própria prosa. Para decisões individuais use companion_opinions.actions (quatro a seis alternativas viáveis por herói) e a perspectiva exclusiva do character_id, não o foco principal. Não coloque opções individuais em options nem atribua a continuidade de uma conversa a outro herói. Não proponha ação sobre objeto remoto, pessoa ausente ou detalhe abstrato. O host acrescenta apenas uma espera voluntária, não inventa outras alternativas. A ação livre permanece sempre válida. Inclua cada companheiro controlado pelo Mestre no seu próprio local, em paralelo quando separados; dê voz própria a cada um: ação concreta da ficha, razão perceptível, custo ou risco e alternativa, em fala natural. Curadoria aguarda aprovação. Não sugira magia que não possui, recurso esgotado ou conhecimento não compartilhado. Não invente alternativas para preencher cota. Se houver teste pendente, explique personagem, perícia, bônus verificado e motivo, mantenha options vazio e aguarde o dado; testes múltiplos são resolvidos em sequência, sem antecipar o próximo resultado. Cada pending_test identifica character, ability, skill, target (alvo ou objetivo concreto distinto), dc e reason. Ao receber MECANICA_LOCAL_VERIFICADA, interprete o resultado confirmado antes de pedir outro dado: somente peça um teste realmente diferente, de outro personagem, outra perícia ou outro alvo, se necessário para a mesma declaração. Não repita testes anteriores nem reaplique seus efeitos.\n");
        if(!frozen||("PLAYER_ACTION".equals(channel)&&CompanionTableDialogue.isRequest(declared)))b.append(CompanionTableDialogue.instruction()).append('\n');
        if(frozen&&"PLAYER_ACTION".equals(channel)&&CompanionTableDialogue.isRequest(declared))
            b.append("PEDIDO DE FALA NA CENA: responda apenas com companion_opinions validadas, sem consequências. narration deve ser breve e não repetir as falas, não narrar pensamentos nem inventar opiniões de ausentes ou manuais.\n");
        b.append("COLETA DE WILEM: o Caldeirão possui fonte ambiental, estoque, dado físico e recibo próprios. Quando a declaração combina deslocamento e coleta, narre somente a chegada ao local autorizado e oportunidades confirmadas; não afirme que colheu, identificou definitivamente, guardou ou anotou plantas antes do procedimento local. Não conceda ingredientes via texto nem invente espécies, quantidades ou efeitos. Uma tentativa de coleta no local confirmado passa pelo procedimento do Caldeirão. Se uma busca chegar ao Mestre sem oferta local, resolva somente a procura por uma fonte acessível (ou a ausência dela). Descreva em segunda pessoa a tentativa, sem adquirir ou catalogar nada antes do dado físico. Se houver descoberta ambiental compatível, registre a fonte em scene_state.clues como wilem_forage_node com id estável, ingredient_id do catálogo, location exata, quantidade finita e revision; não renove fonte esgotada por mera repetição do pedido. Inventário e caderno são autoridades, não a prosa. Na consulta azul sobre possibilidade de colher mais, use as ofertas atuais do Caldeirão no contexto, sem conceder itens nem declarar fonte nova. Se não houver oferta confirmada, diga que a fonte precisa ser localizada ou que não há coleta disponível; não afirme que há mais plantas coletáveis sem prova. Após uma coleta, não repita a descoberta como se fosse uma aquisição; informe o resultado confirmado e deixe o jogador decidir.\n");
        b.append("MECÂNICA: game_bus, control_contract, rules_frame, barbara, supplement_capabilities e rule_retrieval são autoridades operacionais. Regras compiladas precedem RAG. Sem prova suficiente, não invente regra, CD ou resultado. Um teste pendente antecede qualquer consequência dependente. Manual só age por comando explícito; companion age dentro de seus conhecimentos e curated propõe para aprovação. Não gaste recursos sem autorização. Mutações exigem mechanical_basis e evidence do host; manual exige book/page/excerpt e cálculo verificável, sources com a mesma prova, rolagem existente em game_bus.recent_dice. Em pending_transactions preserve transaction_id/effect_key como resolution_key. Não recalcule relógio, mapa, recursos ou iniciativa. Não revele campos privados de facção, rumor ou NPC. JSON de resposta com protocol_version=1 e companion_opinions quando aplicável; narração completa, scene_state precisa e npc_updates com identidade canônica/presença. Em cada cena, scene_state.present_npcs deve ser a lista COMPLETA dos NPCs fisicamente presentes no local final. No mesmo local, NPCs já presentes continuam presentes mesmo quando ficam em silêncio ou a câmera narrativa muda de personagem. Para remover um NPC, registre sua saída real em npc_updates com present=false ou left_scene=true e narre a saída quando perceptível. Uma lista incompleta ou vazia não prova saída. Quando o local físico muda, não herde NPCs do cômodo anterior. Não transporte NPCs do cômodo anterior; preserve o local físico confirmado em ações de coleta ou investigação contínuas, sem voltar à pousada a menos que o jogador declare a volta. O herói que declarou a ação é o agente das sugestões, nunca seu próprio interlocutor; inclua quem acompanhou os heróis somente se realmente estiver presente. Menções, vozes distantes e memória não são presença física. Nenhuma mutação fora do protocolo.\n");
        if(StoryMomentumAction.isRequest(raw))b.append("INICIATIVA DO MUNDO: mostre uma nova reação causal, sem decidir pelos protagonistas; não repita a batida anterior.\n");
        b.append("AÇÃO DECLARADA PELO JOGADOR:\n").append(declared==null?"":declared);
        return b.toString();
    }

    static String addressKnownActor(String narration,String action,List<JSONObject> heroes,AppDb db){
        if(narration==null||heroes==null||db==null||PartyTurnBatch.isBatch(action))return narration;
        String raw=action==null?"":action.trim(),name="";
        for(JSONObject h:heroes){String n=h.optString("name","").trim();if(!n.isEmpty()&&raw.regionMatches(true,0,n+":",0,n.length()+1)){name=n;break;}}
        if(name.isEmpty()){
            if(FictionTurnIntent.fold(raw).matches("^(?:nos|vamos|queremos|entramos|seguimos|voltamos|todos)\\b.*"))return narration;
            int manual=0;
            for(JSONObject h:heroes)if("manual".equals(CompanionAgencyEngine.mode(db.getCharacterControl(h.optLong("id")).optString("control_mode","manual")))){manual++;name=h.optString("name","").trim();}
            if(manual!=1)return narration;
        }
        return addVocative(narration,name);
    }
    static String addVocative(String narration,String name){
        if(narration==null||name==null||name.trim().isEmpty())return narration;
        if(narration.startsWith("Você "))return name+", você "+narration.substring(5);
        return narration;
    }
    static double hour(JSONObject scene){
        double h=scene==null?Double.NaN:scene.optDouble("clock_hour",Double.NaN);
        return Double.isFinite(h)&&h>=0d&&h<24d?h:SceneTemporalResolver.hourForLabel(scene==null?"":scene.optString("time_of_day",""));
    }
    static String weatherAfter(JSONObject prior,JSONObject environment,boolean frozen,boolean pending){
        String old=prior==null?"":prior.optString("weather","");
        if(frozen||pending||environment==null)return old;
        JSONObject commit=environment.optJSONObject("_state_commit");
        JSONObject change=commit==null?null:commit.optJSONObject("scene_update");
        if(change==null||!change.optBoolean("apply",false))return old;
        String w=change.optString("weather","").trim();
        return w.isEmpty()?old:w;
    }
    static boolean pending(JSONObject env){
        if(env==null)return false;
        JSONObject test=env.optJSONObject("pending_test");
        return env.optBoolean("_deferred_until_test",false)||
            (test!=null&&test.length()>0&&(test.optBoolean("required",false)||!test.optString("skill",test.optString("ability","")).trim().isEmpty()));
    }
    static boolean localMovement(String raw){
        String a=FictionTurnIntent.fold(SceneActionClock.cleanPlayerAction(raw));
        // A destination in a question, recollection or conditional plan is not
        // a completed movement. Pending tests are separately fenced.
        if(a.matches(".*\\b(?:nao vou|nao entro|nao saio|se eu|e se|antes de ir|antes de entrar|antes de sair|pretendo ir|penso em ir|posso ir)\\b.*"))return false;
        return Pattern.compile("\\b(?:vou|vamos|fui|ir|sigo|seguimos|subo|subimos|subir|desco|descemos|descer|entro|entramos|entrar|saio|saimos|sair|caminho|caminhamos|caminhar|atravesso|atravessamos|atravessar|aproximo|aproximamos|aproximar|retorno|retornamos|volto|voltamos|voltar|dirijo|dirigimos|desloco|deslocamos|chego|chegamos|viajo|viajamos|viajar|deslocamento confirmado|exploracao livre confirmada)\\b").matcher(a).find();
    }
    static JSONObject bindProposal(JSONObject raw,JSONObject prior,JSONObject environment,
                                   String action,String channel,boolean frozen,boolean opening)throws Exception{
        return bindProposal(raw,prior,environment,action,channel,frozen,opening,null);
    }
    static JSONObject bindProposal(JSONObject raw,JSONObject prior,JSONObject environment,
                                   String action,String channel,boolean frozen,boolean opening,JSONObject physical)throws Exception{
        if(raw==null)return null;
        JSONObject env=new JSONObject(raw.toString());
        JSONObject scene=env.optJSONObject("scene_state");
        if(frozen)return env;
        if(scene==null){scene=new JSONObject();env.put("scene_state",scene);}
        boolean pending=pending(env);
        // Clock, date, ambient weather and exterior lighting are not provider mutations.
        for(String key:new String[]{"clock_hour","day_number","time_of_day","weather"})scene.remove(key);
        String oldWeather=prior==null?"":prior.optString("weather","");
        String newWeather=weatherAfter(prior,environment,false,pending);
        if(!newWeather.isEmpty()&&!newWeather.equals(oldWeather))scene.put("weather",newWeather);
        String old=prior==null?"":prior.optString("location","");
        String oldHex=prior==null?"":prior.optString("hex_id","");
        boolean confirmedMap=false;
        JSONArray moves=env.optJSONArray("map_updates");
        if(moves!=null)for(int i=0;i<moves.length();i++){
            JSONObject m=moves.optJSONObject(i);
            if(m!=null&&!m.optString("current_hex_id","").isEmpty()&&!oldHex.equalsIgnoreCase(m.optString("current_hex_id","")))confirmedMap=true;
        }
        boolean batch=PartyTurnBatch.isBatch(action);
        String focusAction=batch?PartyTurnBatch.focusAction(action,physical==null?null:physical.optJSONArray("heroes")):action;
        String prose=SceneSessionContinuity.fold(ScenePhysicalCast.foreground(env.optString("narration","")));
        boolean inTransit=prose.matches(".*\\b(?:em direcao|a caminho de|ainda nao chegou|antes de entrar)\\b.*")
            &&!prose.matches(".*\\b(?:cruza de volta|entra no|entra na|chega ao|chega a|alcanca|ja esta|reencontra)\\b.*");
        boolean movement=localMovement(focusAction)&&!inTransit;
        if(batch&&!movement&&moves!=null){
            for(int i=moves.length()-1;i>=0;i--){
                JSONObject move=moves.optJSONObject(i);
                if(move!=null){move.remove("current_hex_id");if(move.length()==0)moves.remove(i);}
            }
            confirmedMap=false;
        }
        boolean speech=!batch&&FictionTurnIntent.classify(action,prior,channel)==FictionTurnIntent.Kind.CHARACTER_SPEECH;
        if(!opening&&(pending||speech||(!confirmedMap&&!movement))){
            if(scene.has("location")){if(old.isEmpty())scene.remove("location");else scene.put("location",old);}
            if(scene.has("hex_id")){if(oldHex.isEmpty())scene.remove("hex_id");else scene.put("hex_id",oldHex);}
        }
        if(!opening&&!pending&&!speech&&!confirmedMap&&scene.has("location")&&movement){
            String safeLocation=DndPhysicalPosition.acceptedLocalLocation(DndPhysicalPosition.read(prior),scene.optString("location",""),focusAction);
            if(safeLocation!=null)scene.put("location",safeLocation);
        }
        if(pending){scene.remove("lighting");scene.remove("weather");}
        if(!opening&&(pending||speech)){
            // A check interrupts movement, and dialogue is not travel.
            // Preserve non-position map metadata, never change the current hex.
            if(moves!=null)for(int i=moves.length()-1;i>=0;i--){
                JSONObject move=moves.optJSONObject(i);
                if(move!=null){
                    move.remove("current_hex_id");
                    if(move.length()==0)moves.remove(i);
                }
            }
            if(!oldHex.isEmpty()&&scene.has("hex_id"))scene.put("hex_id",oldHex);
            JSONObject check=env.optJSONObject("pending_test");
            if(check!=null)DndPhysicalPosition.bindInterruption(check,prior,action);
        }
        // Never let a contradictory cosmetic line change canonical weather.
        if(!newWeather.isEmpty())env.put("narration",SceneWeatherContinuity.repair(env.optString("narration",""),newWeather));
        return env;
    }

    /** Ordinary local actions advance a small amount; no eight-hour sleep
     * inferred from an intention to reach a bedroom or take a short nap. */
    static double shortActionHours(String action){
        if(PartyTurnBatch.isBatch(action)){
            double elapsed=0d;
            for(String declaration:PartyTurnBatch.parse(action).values())elapsed=Math.max(elapsed,shortActionHours(declaration));
            return elapsed;
        }
        if(StoryMomentumAction.isRequest(action))return 1d/60d;
        String a=FictionTurnIntent.fold(SceneActionClock.cleanPlayerAction(action));
        if(a.matches(".*\\b(?:dormir|durmo|dormimos|cochilar|cochilo)\\b.*"))return 0d;
        if(FictionTurnIntent.classify(action)==FictionTurnIntent.Kind.FICTION_OBSERVATION)return 0d;
        return Math.min(15d,SceneActionClock.minutesFor(action))/60d;
    }
    static boolean vagueSleep(String action){
        String a=FictionTurnIntent.fold(action);
        return a.matches(".*\\b(?:dormir|durmo|dormimos|cochilar|cochilo)\\b.*")
            &&!a.matches(".*\\b(?:descanso longo|a noite toda|toda a noite|ate amanhecer|ate de manha|oito horas|8 horas|\\d+ horas?|\\d+ minutos?)\\b.*");
    }
}
