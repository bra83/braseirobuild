package com.braseiro.talesvtt.game
import java.text.Normalizer
import java.util.Locale

enum class CharacterControl(val label: String) {
  MANUAL("EU CONTROLO"), MASTER("MESTRE CONTROLA"), CURATED("MESTRE COM CURADORIA")
}
data class MasterChatEntry(val question: String, val answer: String)
data class CompanionProposal(val actor: String, val action: String)
data class SceneNpc(val id: String, val name: String)
data class NarrativeBeat(val actor: String, val action: String, val location: String, val prose: String)

object HumanMasterTurn {
  fun control(s: GameState) = s.group.members.firstOrNull { it.name.equals(s.kid.name,true) }?.control ?: CharacterControl.MANUAL
  fun fold(s: String) = Normalizer.normalize(s.lowercase(Locale.ROOT),Normalizer.Form.NFD).replace(Regex("\\p{M}+"),"").replace(Regex("[^a-z0-9]+")," ").trim()
  fun mentions(text: String, target: String): Boolean = fold(target).isNotBlank() && (" "+fold(text)+" ").contains(" "+fold(target)+" ")
  fun selfTalk(text: String, actor: String): Boolean = listOf(actor,actor.substringBefore(' ')).map(::fold).filter { it.isNotBlank() }.any {
    Regex("\\b(?:conversar|converso|falar|falo|perguntar|pergunto|questionar|questiono|abordar|dialogar|interrogar) (?:com |a |ao |para |o )?"+Regex.escape(it)+"\\b").containsMatchIn(fold(text))
  }
  fun readOnly(text: String): Boolean {
    val n=fold(text)
    if(Regex("^(?:eu )?(?:pergunto|falo|digo|converso|respondo|questiono) (?:ao|a|com|para) ").containsMatchIn(n)) return false
    return Regex("^(?:mestre |como funciona |qual e a regra |qual a regra |posso |poderia |consigo |quantos |quantas |o que vejo|o que consigo ver|onde estou|que horas|ha alguem|tem alguem|se )").containsMatchIn(n)
  }
  fun movement(intent: MotorIntent): Boolean = intent.type in setOf("travel_request","test_result","extended_test_result","master_turn") || (intent.type in setOf("free_action","curated_approved") && Regex("\\b(?:vou|ir|seguir|sigo|entro|entrar|saio|sair|volto|voltar|caminho|caminhar|atravesso|atravessar|subo|subir|desco|descer|pedalo|pedalar|cortar caminho|corto caminho|atalho|pego a trilha|pegar a trilha|deslocar|retorno|retornar|aproximo|aproximar|viajo|viajar|corro|correr)\\b").containsMatchIn(fold(intent.text.orEmpty())))
  fun choices(items: List<SceneChoice>, actor: String, absent: List<String> = emptyList()): List<SceneChoice> {
    val keys=mutableSetOf<String>()
    return items.filter { c ->
      val text=c.title+" "+c.description
      val n=fold(text)
      val category=listOf("convers","pergunt","fal","abord","investig","observ","examin","desloc","entr","sai","volt","explor","agir","tent","esper","ouv","procur","busc").firstOrNull { n.contains(it) }
      val absentTalk=category in listOf("convers","pergunt","fal","abord") && absent.any { mentions(text,it) }
      n.isNotBlank() && !selfTalk(text,actor) && !absentTalk && keys.add(category ?: fold(c.title))
    }.take(3)
  }
  fun prose(text: String, actor: String, opening: Boolean): String {
    val bad=listOf("a cena responde ao seu gesto","a narrativa avanca","o sistema determinou","a cena nao pede uma resposta","a historia se desenrola","os herois aguardam sua proxima decisao")
    require(text.isNotBlank() && bad.none { fold(text).contains(it) }) { "O Mestre respondeu de forma incompleta." }
    val name=actor.substringBefore(' ')
    if (!opening && fold(text).startsWith("voce ") && !mentions(text.substringBefore('\n').take(160),name)) return "$name, "+text.replaceFirstChar { it.lowercase() }
    return text
  }
  fun mandatoryTrouble(intent:MotorIntent):String? {
    if(intent.type !in setOf("free_action","curated_approved")) return null
    val text=fold(intent.text.orEmpty())
    val search=Regex("\\b(?:procuro|procurar|vasculho|vasculhar|investigo|investigar|tento ouvir|tento perceber|tento descobrir|examino|examinar)\\b").containsMatchIn(text)
    val hidden=Regex("\\b(?:escondid[oa]s?|ocult[oa]s?|vigiando|vigia|seguindo|espionando|presenca|pista secreta)\\b").containsMatchIn(text)
    if(search && hidden) return "Investigação"
    if(readOnly(intent.text.orEmpty())) return null
    // Require a local roll only for explicit high-confidence uncertain obstacles;
    // ordinary actions are not turned into tests by a verb alone.
    val risky=listOf(
      Triple("Furtividade","(?:passo|passar|entro|entrar|atravesso|atravessar|esgueiro|esgueirar|escondo|esconder)","(?:sem ser visto|sem ser notado|sem fazer barulho|sem que .* perceba|sem chamar a atencao|guardas|vigilancia)"),
      Triple("Força","(?:arrombo|arrombar|forco|forcar|empurro|empurrar|levanto|levantar)","(?:porta trancada|portao trancado|objeto pesado|pedra pesada|obstaculo pesado)"),
      Triple("Movimentação","(?:salto|saltar|pulo|pular|escalo|escalar|atravesso|atravessar|pedalo|pedalar|corro|correr)","(?:precipicio|abismo|telhado escorregadio|muro alto|ponte quebrada|fugir|perseguidor)"),
      Triple("Programação","(?:invado|invadir|hackeio|hackear|desbloqueio|desbloquear)","(?:computador|terminal|sistema|senha|rede protegida)"),
      Triple("Mecânica","(?:conserto|consertar|reparo|reparar|desmonto|desmontar)","(?:quebrado|quebrada|danificado|danificada|curto circuito|mecanismo emperrado)"),
      Triple("Charme","(?:convenco|convencer|persuado|persuadir|minto|mentir)","(?:desconfiado|desconfiada|contra a vontade|mentira|proibido|proibida)")
    )
    val candidates=risky.filter{(_,verb,obstacle)->Regex("\\b"+verb+"\\b").containsMatchIn(text) && Regex("\\b"+obstacle+"\\b").containsMatchIn(text)}
    return candidates.singleOrNull()?.first
  }
  fun consultation(s:GameState,kind:String,question:String,answer:String):GameState {
    require(answer.isNotBlank())
    return when(kind) {
      "curated_plan" -> {
        require(control(s)==CharacterControl.CURATED && !selfTalk(answer,s.kid.name))
        s.copy(companionProposals=s.companionProposals.filterNot { it.actor.equals(s.kid.name,true) }+CompanionProposal(s.kid.name,answer))
      }
      "observation" -> s.copy(scene=s.scene.copy(observation=answer),actionDraft="")
      "gm_question" -> s.copy(masterChat=(s.masterChat+MasterChatEntry(question,answer)).takeLast(80))
      else -> error("Canal não reconhecido.")
    }
  }
  fun prepare(s: GameState, gm: GmPrivateState, intent: MotorIntent, packet: MotorPacket): MotorPacket {
    val a=MotorTurnRecovery.normalizeLocations(s,gm,intent,packet).actions
    val opening=intent.type=="adventure_start"
    val tests=a.filterIsInstance<MotorAction.TestRequest>()
    if(intent.type in setOf("help_request","item_proposal")) {
      val allowed=a.all { it is MotorAction.Message || (intent.type=="help_request" && it is MotorAction.ApproveHelp) || (intent.type=="item_proposal" && (it is MotorAction.ApproveIconicItem || it is MotorAction.ApproveMysteryItem)) }
      MotorTurnRecovery.requireValid(allowed,"support_readonly_world","Ajuda e itens durante um teste só permitem a aprovação solicitada e mensagem; não altere a ficção nem recursos.")
      MotorTurnRecovery.requireValid(a.count{it !is MotorAction.Message}<=1,"support_count","Aprove no máximo uma ajuda ou um item.")
    }
    MotorTurnRecovery.requireValid(tests.size<=1 && (!opening || tests.isEmpty()),"test_count","Solicite no máximo um teste e nenhum antes da primeira ação.")
    val required=mandatoryTrouble(intent)
    if(required!=null) MotorTurnRecovery.requireValid(tests.singleOrNull()?.let { TalesSkillCatalog.canonicalSkill(it.skill)==required }==true,"required_test","Solicite Trouble de $required antes do resultado.")
    if(s.activeTest!=null && s.testResolution==null) MotorTurnRecovery.requireValid(a.none { it is MotorAction.TestClear || it is MotorAction.TestRequest },"pending_test","Não encerre um teste ainda não rolado.")
    if(a.any { it is MotorAction.Narration } && intent.type in setOf("free_action","curated_approved","adventure_start","travel_request","test_result","extended_test_result","master_turn","world_beat")) MotorTurnRecovery.requireValid(a.any { it is MotorAction.PresentNpcs },"missing_cast","Inclua @present_npcs com IDs de NPCs presentes, ou sem IDs se não houver nenhum.")
    val changed=a.filterIsInstance<MotorAction.WorldPatch>().any { it.location!=null && !it.location.equals(s.scene.location,true) }
    val resolving=intent.type in setOf("test_result","extended_test_result")
    val permittedMove=if(resolving) s.testResolution!=null && s.activeTest!=null && s.testResolution.successes>=s.activeTest.requiredSuccesses && movement(MotorIntent("free_action",s.lastPlayerAction.orEmpty()+" "+s.activeTest.reason)) else movement(intent)
    MotorTurnRecovery.requireValid(!changed || (permittedMove && tests.isEmpty() && !opening),"movement","Mantenha o local atual se não houve deslocamento autorizado ou se há teste antes da chegada.")
    require(a.none { it is MotorAction.ExtendedSceneResult }) { "O Mestre respondeu de forma incompleta." }
    if(opening || (tests.isNotEmpty() && intent.type !in setOf("test_result","extended_test_result"))) require(a.none { it is MotorAction.ApplyCondition || it is MotorAction.BreakKid || it is MotorAction.GiveItem || it is MotorAction.RemoveItem || it is MotorAction.ObjectiveComplete || it is MotorAction.RevealClue }) { "O Mestre respondeu de forma incompleta." }
    val updates=a.filterIsInstance<MotorAction.SecretNpcUpsert>()
    require(updates.all { u -> gm.npcs[u.npc.id]?.name?.let { it.equals(u.npc.name,true) }!=false }) { "O Mestre respondeu de forma incompleta." }
    val known=gm.npcs+updates.associate { it.npc.id to it.npc }
    val cast=a.filterIsInstance<MotorAction.PresentNpcs>()
    MotorTurnRecovery.requireValid(cast.size<=1,"cast_count","Envie uma única lista completa @present_npcs.")
    val ids=cast.firstOrNull()?.ids ?: if(changed) emptyList() else s.scene.presentNpcs.map { it.id }
    val loc=a.filterIsInstance<MotorAction.WorldPatch>().lastOrNull { it.location!=null }?.location ?: s.scene.location
    val locId=(gm.locations.values+a.filterIsInstance<MotorAction.SecretLocationAdd>().map { it.location }).firstOrNull { it.name.equals(loc,true) }?.id
    val present=ids.distinct().map { id ->
      val npc=known[id] ?: throw MotorTurnRejected("unknown_npc","Use IDs cadastrados de NPCs presentes, não nomes nem personagens jogadores.")
      MotorTurnRecovery.requireValid(npc.name.isNotBlank() && s.group.members.none { it.name.equals(npc.name,true) } && (npc.location.equals(loc,true) || npc.location==locId) && fold(npc.status) !in setOf("absent","departed","ausente","saiu","partiu"),"cast_location","Liste somente NPCs presentes no local final, com localização atualizada; nunca Kids/Teens.")
      npc.name
    }
    val absent=known.values.map { it.name }.filter { name -> present.none { it.equals(name,true) } } + s.group.members.filter { !PartyPosition.isPresent(s,it.name) }.map { it.name }
    for(n in a.filterIsInstance<MotorAction.Narration>()) {
      val speakers=n.text.lines().mapNotNull { Regex("^\\s*([^:]{1,100}):\\s*[—–-]").find(it)?.groupValues?.get(1)?.trim() }
      require(speakers.none { speaker -> absent.any { it.equals(speaker,true) } || s.group.members.any { (it.control!=CharacterControl.MASTER || !PartyPosition.isPresent(s,it.name)) && it.name.equals(speaker,true) } }) { "O Mestre respondeu de forma incompleta." }
    }
    val out=a.filterNot { it is MotorAction.PresentNpcs }.map { x ->
      if(x is MotorAction.Narration) x.copy(text=prose(x.text,s.kid.name,opening),choices=choices(x.choices,s.kid.name,absent)) else x
    }.toMutableList()
    if(cast.isNotEmpty() || changed) out.add(MotorAction.PresentNpcs(ids.distinct()))
    if(intent.type=="test_result" && s.testResolution!=null && tests.isEmpty() && out.none { it is MotorAction.TestClear }) out.add(MotorAction.TestClear)
    return packet.copy(actions=out)
  }
  const val PROFILE = """MESTRE HUMANO IMERSIVO TALES/FLOOD. Conduza uma mesa presencial. Fale COM o ator ativo pelo nome e você, ou vocês em ação coletiva. Português brasileiro natural. Ação, tentativa, impedimento ou consequência autorizada, reação e nova decisão. Não recomece a cena. Não invente fala, sentimento, pensamento, decisão, recurso ou ação de personagem MANUAL. MASTER pode agir e falar conforme ficha e presença; CURATED propõe via @companion_proposal e aguarda aprovação. Não confunda ator e interlocutor. NPCs presentes falam Nome: — Fala; em cenas sociais relevantes 2–5 falas curtas naturais, sem diálogo inventado em cena solitária. Preserve personalidade e conhecimento acessível. Macro/meso/micro só em aberturas, chegadas e mudanças reais; gesto simples ou diálogo pode ser breve. Preserve posição, clima, relógio, elenco e fatos confirmados; sem teletransporte. Abertura fiel à introdução e ao gancho enviados, sem teste inicial antes da primeira ação. Tales: infância anos 80; Flood: adolescência anos 90; não misture regras. Trouble relevante e incerto exige @test_request antes de narrar resultado; perícia canônica, 1–3 sucessos justificados, d6 do motor local. Após rolagem retome exatamente a interrupção. Ações triviais não exigem teste. Condicional desconhecida não executa. Até três escolhas distintas fundamentadas na cena, sem inventar alvos nem sugerir conversar consigo mesmo. Mundo vivo reage causalmente sem decidir pelo jogador. Em cada turno narrativo use @present_npcs com lista COMPLETA de IDs fisicamente presentes; sem IDs significa ninguém. Registre NPC novo perceptível via @secret_npc_upsert com identidade e localização física confirmadas. Menção ou lembrança não é presença; membros do grupo não são NPCs. Sem metalinguagem nem segredos na prosa."""
}
