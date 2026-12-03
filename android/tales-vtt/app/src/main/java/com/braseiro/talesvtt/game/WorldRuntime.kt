package com.braseiro.talesvtt.game

import com.braseiro.talesvtt.life.AdventurePackage
import com.braseiro.talesvtt.life.NpcAgenda

/** One pure preview pipeline for narrative turns and explicit offline intervals. */
object WorldRuntime {
  data class Projection(val game:GameState,val gm:GmPrivateState,val invalidCast:Boolean)
  fun project(before:GameState,old:GmPrivateState,after:GameState,gm:GmPrivateState,
    intent:MotorIntent,packet:MotorPacket,pkg:AdventurePackage?=null,observable:Boolean=true):Projection {
    val local=LocalLivingWorld.project(before,old,after,gm,intent,packet)
    val agenda=NpcAgenda.project(before,old,local.game,local.gm,pkg)
    val social=SocialWorld.project(before,old,agenda.game,agenda.privateState,intent,packet)
    val civic=CivicWorld.project(before,old,social.game,social.gm)
    val events=WorldOccurrences.project(before,old,civic.game,civic.gm,observable &&
      packet.actions.any{it is MotorAction.Narration} && civic.game.activeTest==null &&
      civic.game.worldElapsedMinutes>before.worldElapsedMinutes)
    val agency=WorldAgency.project(before,old,events.game,events.gm,intent,observable && events.game.activeTest==null && packet.actions.any{it is MotorAction.Narration})
    return Projection(agency.game,agency.gm,local.invalidCast||agenda.invalidCast)
  }
}
