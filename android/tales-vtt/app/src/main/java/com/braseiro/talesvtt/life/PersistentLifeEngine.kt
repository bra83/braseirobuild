package com.braseiro.talesvtt.life

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import kotlin.random.Random

data class MatrixManifestation(
  val id: String,
  val index: Int,
  val theme: String,
  val title: String,
  val description: String,
  val domain: String,
  val responseType: String,
  val targetProfile: String
)

data class MatrixOutcome(
  val causeRoll: Int,
  val domainRoll: Int,
  val manifestation: MatrixManifestation,
  val timingDays: Int,
  val responseHint: String,
  val passedCoherenceFilter: Boolean,
  val coherenceReason: String
)

class PersistentLifeEngine(
  private val context: Context,
  private val seed: Long = 19860925L
) {
  private val rng = Random(seed)
  private val cachedTalesManifestations = mutableListOf<LifeManifestationVariant>()
  private val cachedFloodManifestations = mutableListOf<LifeManifestationVariant>()
  private var loaded = false

  @Synchronized
  fun loadMatricesIfNeeded() {
    if (loaded) return
    val root = "braseiro_life_v2/data/matrices/"
    val am = context.assets
    val catalog = JSONObject(am.open(root + "catalog.json").bufferedReader().use { it.readText() })
    val packs = catalog.getJSONArray("packs")
    fun readProfile(packId: String, profile: String): List<LifeManifestationVariant> {
      val descriptor = (0 until packs.length()).map { packs.getJSONObject(it) }.single { it.getString("id") == packId }
      val bytes = am.open(root + "packs/" + packId + ".json").use { it.readBytes() }
      val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
      require(hash == descriptor.getString("bundleSha256")) { "Hash inválido: $packId" }
      val bundle = JSONObject(bytes.toString(Charsets.UTF_8))
      require(bundle.getJSONObject("pack").getString("id") == packId)
      val entries = bundle.getJSONArray("entries")
      val tables = bundle.getJSONObject("tables")
      for (axis in listOf("cause", "domain", "manifestation", "timing", "response")) require(tables.getJSONArray(axis).length() == 500)
      require(entries.length() == 100)
      val manifestations = (0 until entries.length()).map { index ->
        val entry = entries.getJSONObject(index)
        require(entry.getString("targetProfile") == profile)
        val row = tables.getJSONArray("manifestation").getJSONObject(index * 5)
        require(row.getString("text").startsWith(entry.getString("description")))
        parseManifestation(entry, profile)
      }
      require(manifestations.map { it.id }.distinct().size == 100)
      require(manifestations.map { it.description }.distinct().size == 100)
      return LifeManifestationVariants.decode(manifestations,tables.getJSONArray("manifestation"))
    }
    // Do not mutate either cache until both complete packages have been validated.
    val tales = readProfile("tales-kids", "TALES_KIDS")
    val flood = readProfile("flood-teens", "FLOOD_TEENS")
    cachedTalesManifestations.addAll(tales)
    cachedFloodManifestations.addAll(flood)
    loaded = true
  }

  private fun parseManifestation(obj: JSONObject, defaultProfile: String): MatrixManifestation {
    return MatrixManifestation(
      id = obj.optString("id", "matrix-item"),
      index = obj.optInt("index", 1),
      theme = obj.optString("theme", "geral"),
      title = obj.optString("title", "Acontecimento"),
      description = obj.optString("description", "Acontecimento cotidiano"),
      domain = obj.optString("domain", "social"),
      responseType = obj.optString("responseType", "neutro"),
      targetProfile = obj.optString("targetProfile", defaultProfile)
    )
  }

  /**
   * Evaluates a causal candidate manifestation using separate independent d100 rolls
   * and runs the Coherence Filter to protect player agency and thematic plausibility.
   */
  fun sampleLifeEvent(
    profile: String,
    turnCount: Int,
    currentLocation: String,
    isOffScene: Boolean = false,
    capabilities:Set<String> = emptySet()
  ): MatrixOutcome {
    require(profile == "TALES_KIDS" || profile == "FLOOD_TEENS") { "Perfil de vida inválido." }
    loadMatricesIfNeeded()

    // Independent d100 rolls
    val turnSeed = seed xor (turnCount.toLong() * 31337L) xor currentLocation.hashCode().toLong()
    val turnRng = Random(turnSeed)

    val causeRoll = turnRng.nextInt(1, 101)
    val domainRoll = turnRng.nextInt(1, 101)
    val manifestationRoll = turnRng.nextInt(1, 101)
    val timingRoll = turnRng.nextInt(1, 15) // 1 to 14 fictional days delay

    val list = if (profile == "FLOOD_TEENS") cachedFloodManifestations else cachedTalesManifestations
    val candidate=LifeManifestationVariants.select(list,turnRng,capabilities)

    // Coherence Filter predicates
    var passed = true
    var reason = "Coerente com o perfil e ambientação atual."

    if (candidate.targetProfile != profile) {
      passed = false
      reason = "Violação de Firewall: candidato ${candidate.targetProfile} não pertence ao perfil ativo $profile."
    }

    // Protect player agency: no forced conscious player decisions
    if (candidate.description.contains("o jogador decide", ignoreCase = true) ||
        candidate.description.contains("o personagem confessou", ignoreCase = true)
    ) {
      passed = false
      reason = "Violação de Agência: eventos da matriz não podem impor decisões conscientes ao personagem."
    }

    val responseHint = when {
      candidate.domain == "ambiente" -> "Refletir sensorialmente no clima e detalhes visuais da cena."
      candidate.domain == "social" -> "NPCs locais demonstram pequenas reações ou boatos espontâneos."
      candidate.domain == "tecnologia" -> "Aparelhos e máquinas ao redor apresentam falhas sutis ou anomalias."
      else -> "Introduzir como detalhe incidental que enriquece a cena sem forçar combate."
    }

    return MatrixOutcome(
      causeRoll = causeRoll,
      domainRoll = domainRoll,
      manifestation = candidate,
      timingDays = timingRoll,
      responseHint = responseHint,
      passedCoherenceFilter = passed,
      coherenceReason = reason
    )
  }
}
