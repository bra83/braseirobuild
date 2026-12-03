package com.braseiro.talesvtt.game

/** A local story seed establishes an observable fact and a limited investigation,
 * never a hidden culprit, player decision, supernatural explanation or awarded clue. */
data class AgencyStory(val kind:String,val fact:String,val invitation:String,val followup:String,val pause:String,
  val initialDelay:Int=60,val followupDelay:Int=120)
object AgencyStories {
  fun candidates(n:PrivateNpc,loc:String,s:GameState,gm:GmPrivateState):List<AgencyStory> {
    val site=s.civicSites.values.sortedBy{it.id}.firstOrNull{it.location.equals(loc,true)}
    val profile=s.npcDirectory[n.id]
    val list=mutableListOf<AgencyStory>()
    if(site!=null&&site.workload>=site.capacity)
      list+=AgencyStory("service_pressure","O atendimento em "+site.name+" está acumulando atrasos.",
        "O atendimento está atrasado. Se tiverem tempo, talvez possam descobrir por quê.",
        "decidiu conferir os horários e a demanda de "+site.name+".",
        "deixou a questão dos atrasos em aberto; ainda não identificou todas as causas.")
    if(site!=null&&site.reserve==0)
      list+=AgencyStory("shortage","Os recursos de atendimento de "+site.name+" acabaram.",
        "O material acabou. Gostaria de descobrir quando haverá reposição.",
        "tentou obter informações sobre uma reposição de material.",
        "ainda não recebeu confirmação de reposição.")
    if(site!=null&&site.weatherSensitive&&WorldClimate.adverse(s.scene.weather))
      list+=AgencyStory("weather_disruption","O mau tempo está dificultando as atividades de "+site.name+".",
        "Com esse tempo, as atividades ficaram difíceis. Vocês sabem como está a situação por perto?",
        "decidiu verificar as condições para retomar as atividades.",
        "deixou a retomada das atividades condicionada às condições do tempo.")
    if(profile!=null&&profile.goalResult.isNotBlank()&&gm.social.minds[n.id]?.completedGoal==SocialWorld.goalKey(profile)&&profile.goalLocation.equals(loc,true))
      list+=AgencyStory("completed_routine",n.name+" concluiu uma atividade rotineira em "+loc+".",
        "Terminei uma tarefa aqui. Se quiserem conversar, posso contar como foi.",
        "decidiu organizar as informações da atividade concluída.",
        "encerrou o acompanhamento da atividade por ora.")
    // Distinct mundane anomalies. These establish only the initial evidence.
    list+=AgencyStory("unsigned_notice","Um aviso sem assinatura foi encontrado em "+loc+". A origem ainda é desconhecida.",
      "Encontrei um aviso sem assinatura aqui. Não sei quem deixou. Se quiserem, podemos conversar sobre isso.",
      "decidiu procurar uma segunda informação sobre o aviso sem assinatura.",
      "encerrou a busca por ora, sem confirmar a origem do aviso.")
    list+=AgencyStory("unusual_sound","Um ruído intermitente foi ouvido em "+loc+". Ninguém confirmou a origem.",
      "Ouvi um ruído estranho por aqui. Não consegui localizar de onde vinha. Querem ouvir o que aconteceu?",
      "decidiu comparar os relatos de quem ouviu o ruído.",
      "ainda não identificou a origem do ruído.")
    list+=AgencyStory("misplaced_object","Um objeto sem identificação foi encontrado em "+loc+". Seu dono é desconhecido.",
      "Encontrei um objeto sem identificação. Não sei de quem é. Talvez alguém por aqui saiba.",
      "decidiu perguntar se alguém reconhecia o objeto encontrado.",
      "não confirmou quem era o dono do objeto.")
    if(site?.kind in setOf("Escola","Clube","Comércio","Serviço"))
      list+=AgencyStory("schedule_discrepancy","Dois avisos de horário incompatíveis foram encontrados em "+loc+".",
        "Há dois horários diferentes nos avisos. Ainda não sei qual está certo.",
        "decidiu conferir os horários com os responsáveis.",
        "ainda não confirmou qual aviso está correto.")
    if(site?.kind in setOf("Laboratório","Polícia"))
      list+=AgencyStory("unidentified_signal","Um sinal irregular foi percebido nas imediações de "+loc+". A origem não foi confirmada.",
        "Percebi um sinal irregular aqui perto. Não sei se tem relação com alguma atividade local.",
        "decidiu registrar quando o sinal foi percebido.",
        "não confirmou a origem do sinal.")
    return list
  }
  fun choose(n:PrivateNpc,loc:String,s:GameState,gm:GmPrivateState,leads:Collection<AgencyLead>):AgencyStory? {
    val candidates=candidates(n,loc,s,gm)
    val recent=leads.filter{it.location.equals(loc,true)&&s.worldElapsedMinutes-it.created<1440}
    // Prefer actual simulated pressures. Never repeat the same seed at the same
    // place in the same fictional day; the player may ignore all of them.
    val available=candidates.filter{c->recent.none{it.kind==c.kind}}
    val causal=available.firstOrNull{it.kind in setOf("service_pressure","shortage","weather_disruption","completed_routine")}
    return causal?:available.firstOrNull()
  }
}
