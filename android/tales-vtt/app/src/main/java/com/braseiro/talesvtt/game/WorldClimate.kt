package com.braseiro.talesvtt.game

/** Regional fiction model; deterministic across retries, saves and subdivisions of a turn. */
object WorldClimate {
  data class Snapshot(val weather:String,val until:Long,val sequence:Int)
  fun adverse(weather:String):Boolean {
    val f=HumanMasterTurn.fold(weather)
    return listOf("chuva forte","tempestade","nevasca","neblina densa","vento forte").any{it in f}
  }
  private fun hash(seed:String):Int=(seed.hashCode().toLong() and 0x7fffffffL).toInt()
  private fun next(previous:String,season:String,seq:Int):Pair<String,Int> {
    val h=hash(season+"|"+seq+"|"+previous)
    val cold=HumanMasterTurn.fold(season).contains("inverno")
    val hot=HumanMasterTurn.fold(season).contains("verao")
    val f=HumanMasterTurn.fold(previous)
    val options=when{
      adverse(previous)->listOf("Chuva leve","Nublado","Nublado com vento frio","Neblina")
      "chuva" in f ->listOf("Nublado","Chuva leve","Chuva forte","Nublado")
      "neblina" in f ->listOf("Nublado","Céu limpo","Chuva leve")
      cold->listOf("Nublado com vento frio","Céu limpo e frio","Neve leve","Neblina densa","Nublado")
      hot->listOf("Céu limpo","Parcialmente nublado","Nublado","Chuva leve","Tempestade")
      else->listOf("Céu limpo","Parcialmente nublado","Nublado","Chuva leve","Neblina","Chuva forte")
    }
    val w=options[h%options.size]
    val length=if(adverse(w))60+(h/17%4)*30 else 120+(h/17%7)*30
    return w to length
  }
  fun at(before:GameState,target:Long):Snapshot {
    var weather=before.scene.weather
    var until=before.weatherUntilMinute.takeIf{it>before.worldElapsedMinutes}?: (before.worldElapsedMinutes+180L)
    var seq=before.weatherSequence.coerceAtLeast(0)
    val end=target.coerceIn(before.worldElapsedMinutes,before.worldElapsedMinutes+1440)
    while(end>=until){
      val (w,d)=next(weather,before.scene.seasonYear,++seq)
      weather=w;until+=d
    }
    return Snapshot(weather,until,seq)
  }
  fun daylight(time:String):String? = LocalLivingWorld.minute(time)?.let{when(it){
    in 360..479->"Amanhecer";in 480..1079->"Dia";in 1080..1199->"Crepúsculo";else->"Noite"
  }}
}
