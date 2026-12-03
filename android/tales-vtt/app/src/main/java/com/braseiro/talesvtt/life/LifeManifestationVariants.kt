package com.braseiro.talesvtt.life

import org.json.JSONObject
import org.json.JSONArray
import kotlin.random.Random

data class LifeManifestationVariant(val manifestation:MatrixManifestation,val capabilities:Set<String>,val requiresFacts:Boolean)
object LifeManifestationVariants {
  fun decode(entries:List<MatrixManifestation>,rows:JSONArray):List<LifeManifestationVariant> {
    require(entries.size==100 && rows.length()==500)
    val list=(0 until rows.length()).map { i ->
      val row=rows.getJSONObject(i)
      val base=entries[i/5]
      val id=row.getString("id"); val text=row.getString("text")
      require(text.startsWith(base.description) && row.getString("domain")==base.domain)
      val needed=row.optJSONArray("requiredCapabilities")?:JSONArray()
      LifeManifestationVariant(base.copy(id=id,description=text),
        (0 until needed.length()).map { needed.getString(it) }.toSet(),
        (row.optJSONObject("requiresFacts")?.length()?:0)>0 || (row.optJSONObject("forbidsFacts")?.length()?:0)>0)
    }
    require(list.map { it.manifestation.id }.distinct().size==500)
    return list
  }
  fun select(rows:List<LifeManifestationVariant>,random:Random,capabilities:Set<String>):MatrixManifestation {
    val valid=rows.filter { !it.requiresFacts && capabilities.containsAll(it.capabilities) }
    require(valid.isNotEmpty())
    return valid[random.nextInt(valid.size)].manifestation
  }
}
