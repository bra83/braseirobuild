package com.braseiro.talesvtt.game

import com.braseiro.talesvtt.life.AdventurePackage
import com.braseiro.talesvtt.life.NpcAgenda

/** One pure preview pipeline for narrative turns and explicit offline intervals. */
object WorldRuntime {
  data class Projection(val game:GameState,val gm:GmPrivateState,val invalidCast:Boolean,val errors:List<String> = emptyList())
  fun project(before:GameState,old:GmPrivateState,after:GameState,gm:GmPrivateState,
    intent:MotorIntent,packet:MotorPacket,pkg:AdventurePackage?=null,observable:Boolean=true):Projection {
    val local=LocalLivingWorld.project(before,old,after,gm,intent,packet)
    val agenda=NpcAgenda.project(before,old,local.game,local.gm,pkg)
    val social=SocialWorld.project(before,old,agenda.game,agenda.privateState,intent,packet)
    val civic=CivicWorld.project(before,old,social.game,social.gm)
    val consequences=ThreatConsequences.project(before,old,civic.game,civic.gm,packet)
    if(consequences.errors.isNotEmpty())return Projection(before,old,false,consequences.errors)
    val events=WorldOccurrences.project(before,old,consequences.game,consequences.gm,observable &&
      packet.actions.any{it is MotorAction.Narration} && civic.game.activeTest==null &&
      civic.game.worldElapsedMinutes>before.worldElapsedMinutes)
    val resolution=AgencyResolution.project(before,old,events.game,events.gm,intent,packet)
    if(resolution.errors.isNotEmpty())return Projection(before,old,false,resolution.errors)
    val agency=WorldAgency.project(before,old,resolution.game,resolution.gm,intent,observable && resolution.game.activeTest==null && packet.actions.any{it is MotorAction.Narration})
    return Projection(agency.game,agency.gm,local.invalidCast||agenda.invalidCast)
  }
}
