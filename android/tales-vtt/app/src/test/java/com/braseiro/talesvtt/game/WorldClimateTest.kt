package com.braseiro.talesvtt.game
import org.junit.Assert.*
import org.junit.Test

class WorldClimateTest {
  @Test fun weatherIsStableAndPartitionIndependent() {
    val a=GameState(scene=SceneState(weather="Chuva forte",time="08:00"),weatherUntilMinute=180)
    assertEquals("Chuva forte",WorldClimate.at(a,179).weather)
    val mid=WorldClimate.at(a,240)
    val b=a.copy(scene=a.scene.copy(weather=mid.weather),worldElapsedMinutes=240,weatherUntilMinute=mid.until,weatherSequence=mid.sequence)
    assertEquals(WorldClimate.at(a,720),WorldClimate.at(b,720))
    assertEquals(mid,WorldClimate.at(a,240))
    assertTrue(WorldClimate.adverse(a.scene.weather))
  }
  @Test fun climateAndWorldPipelineRoundTrip() {
    val s=GameState(scene=SceneState(weather="Chuva forte",time="08:00"),weatherUntilMinute=180)
    val gm=GmPrivateState()
    val packet=MotorPacket(actions=listOf(MotorAction.Narration("O tempo passa.")))
    val projected=WorldRuntime.project(s,gm,s,gm,MotorIntent("inter_session","240 minutos"),packet,null,false)
    val p=projected.game
    assertEquals(240L,p.worldElapsedMinutes)
    assertEquals("12:00",p.scene.time)
    assertEquals(WorldClimate.at(s,240).weather,p.scene.weather)
    val restored=requireNotNull(GameSnapshotCodec.decode(GameSnapshotCodec.encode(p)))
    assertEquals(p.weatherUntilMinute,restored.weatherUntilMinute)
    assertEquals(p.weatherSequence,restored.weatherSequence)
    assertEquals(p.scene.weather,restored.scene.weather)
    assertEquals(s.kid,p.kid)
    assertTrue(p.worldNews.isEmpty())
  }
}
