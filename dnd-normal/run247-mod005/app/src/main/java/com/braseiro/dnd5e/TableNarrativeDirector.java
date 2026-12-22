package com.braseiro.dnd5e;

import java.util.List;
import org.json.*;

/** The provider directs the table. The native engine validates rules and
 * persists outcomes; this contract never invents prose or suggested moves. */
final class TableNarrativeDirector {
    private TableNarrativeDirector(){}
    static String instruction(boolean opening,boolean simultaneous){
        return "\nDIREÇÃO DE MESA — MESTRE DE RPG\n"
          +"Conduza uma mesa de RPG em português brasileiro, numa conversa viva com os jogadores. Fale com cada personagem pelo nome e em segunda pessoa. "
          +"Comece pelo que aconteceu em resposta à última declaração; descreva uma consequência concreta ou a incerteza que exige uma decisão ou teste. "
          +"Os personagens têm objetivos, personalidades, conhecimentos e rotinas próprias. NPCs e companheiros interpretados por você conversam, discordam, fazem perguntas, tomam iniciativas coerentes e reagem ao que realmente percebem. "
          +"Não transforme a aventura em relato burocrático, lista de regras ou repetição de preparativos. Não invente ações, respostas, emoções ou falas de personagens controlados pelo jogador; a agência e controles registrados continuam válidos. "
          +"Uma tentativa simples pode ser resolvida diretamente quando não houver risco e incerteza; não fique preso a descrições de tentativa sem desfecho. Quando houver risco e competência, peça o teste pertinente antes da consequência dependente, mantendo a liberdade de interpretação e o procedimento local.\n"
          +"UNIDADE DE CENA: narre o primeiro foco, depois acompanhe os outros subgrupos no MESMO intervalo. Quando a câmera mudar, comece um parágrafo com 'Enquanto isso · Nome · Local confirmado' e descreva o que acontece ali; se vários personagens estão juntos, deixe explícita a companhia. "
          +"Encontre uma oportunidade real para cada personagem ativo exercer sua própria agência: quando as fichas e percepção individual permitirem, mostre o detalhe concreto que cada um nota, uma reação com voz própria, e um ou mais caminhos específicos que pode escolher. Não substitua isso por frases curtas intercambiáveis sobre observar, examinar ou esperar. Não invente ação material só para preencher espaço. Se alguém permanece onde está, descreva apenas o que realmente mudou ou a tarefa em andamento. "
          +"O jogador pode enxergar perspectivas separadas; os personagens não ganham informação uns dos outros sem comunicação dentro da história. Voltar em direção a um local não equivale a chegar. Identifique quando um deslocamento ocorre, fica interrompido ou termina. "
          +"Se uma situação muda, feche o fio anterior, atualize imediatamente local, atividade, pessoas e objetivos daquele subgrupo, e ofereça decisões baseadas no novo estado. Não recicle as escolhas anteriores.\n"
          +(simultaneous?"DECLARAÇÕES SIMULTÂNEAS: todas as ações declaradas pertencem ao mesmo intervalo de tempo inicial. Intercale os resultados, resolva independentemente as que não dependem de outra; quando houver dependência causal, aguarde apenas o resultado necessário. Não peça para o jogador reenviar ações. Mostre o resultado de cada declaração por nome. Uma atividade longa pode permanecer em andamento; não salte horas nem conceda descanso coletivo por uma ação individual. Vários dados necessários são recolhidos um por vez por razões de interface; isso não cria turnos ficcionais consecutivos nem reinicia o relógio. Se um teste interromper a resolução, preserve as outras declarações e descreva o que já é verificável, sem comprometer resultados pendentes. Ao retomar com os recibos locais, conclua a mesma rodada de ações.\n":"")
          +"ENTREGA: escreva a narração natural primeiro, com falas e acontecimentos completos, sem encaixar fichas ou relatórios na prosa. "
          +"Para todos os heróis ativos, devolva uma entrada companion_opinions com character_id, scope (local se está com o foco principal no local final, parallel se está em outro subgrupo), location (último local efetivamente alcançado), activity (atividade atual, em uma frase verificável na narração), speech (opcional, somente para interpretados pelo Mestre), action e actions (até três alternativas individuais, objetos com action, reference_kind e reference_name). "
          +"A ação proposta é possibilidade, nunca confirmação de sucesso. Ofereça alternativas realmente diferentes ligadas a fatos observáveis naquele foco. Não use frases-padrão derivadas da classe. Se faltar informação, retorne a lista vazia, deixando a declaração livre. "
          +"Use options somente para decisões relevantes do grupo, distintas das individuais. Não coloque uma pergunta de ajuda ou sugestão no lugar do que de fato ocorreu. Resuma a situação atual de cada personagem (local, atividade, condições e recursos quando mudarem), sem recitar fichas nem instruções. Termine devolvendo a palavra aos jogadores: o que vocês fazem? Em rolagem pendente, termine com a solicitação do dado.\n"
          +(opening?"ABERTURA: apresente a situação inicial e cada personagem dentro dela; pare antes da primeira decisão importante, sem rolagens antecipadas.\n":"");
    }
    static String context(AppDb db,List<JSONObject> heroes){
        try{
            JSONObject story=db.getStoryState(),scene=db.getSceneState();
            JSONObject cast=ScenePhysicalCast.forDisplay(scene,ScenePhysicalCast.saved(db.getPartyState()),ScenePhysicalCast.heroes(heroes),story.optString("last_action"),story.optString("last_narration"));
            JSONArray rows=PartySceneBeats.build(heroes,cast,null,story.optString("last_narration"));
            JSONArray brief=new JSONArray();
            for(int i=0;i<rows.length();i++){
                JSONObject h=rows.getJSONObject(i);
                brief.put(new JSONObject().put("character_id",h.optLong("character_id")).put("name",h.optString("name"))
                    .put("location",h.optString("location")).put("activity",h.optString("activity")).put("local",h.optBoolean("local")));
            }
            return "\nPOSIÇÕES E ATIVIDADES CONFIRMADAS POR PERSONAGEM (vazio = não estabelecido; não inventar deslocamento nem presença): "+brief+"\n";
        }catch(Exception ignored){return "\nSubgrupos: preserve a localização conhecida de cada personagem. Não presuma reunião.\n";}
    }
}
