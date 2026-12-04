package com.braseiro.talesvtt.game

import android.content.Context
import com.braseiro.talesvtt.BuildConfig
import com.braseiro.talesvtt.audio.GeminiNarrationTts
import com.braseiro.talesvtt.data.ManualLibraryRepository
import com.braseiro.talesvtt.data.SecureSecretStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class MotorIntent(
  val type: String,
  val text: String? = null,
  val successes: Int? = null,
  val requiredSuccesses: Int? = null,
  val extendedKid: String? = null,
  val extendedSkill: String? = null,
  val extendedSceneIndex: Int? = null,
  val bonusEffects: List<String> = emptyList(),
  val correction: String? = null
)

data class MotorTransportConfig(
  val apiKeyConfigured: Boolean,
  val usingLocalOverride: Boolean,
  val model: String,
  val ttsModel: String = GeminiNarrationTts.DEFAULT_TTS_MODEL,
  val ttsVoice: String = GeminiNarrationTts.DEFAULT_VOICE,
  val ttsMode: String = "gemini"
) {
  val thinkingLevel:String get()=if(MotorTextSettings.low(model)) "LOW" else "Padrão do modelo"
  val streaming:Boolean get()=true
}

data class MotorTransportResult(
  val parsed: MotorParseResult,
  val rawJson: String,
  val servedModel:String="",
  val firstTextMs:Long=-1,
  val totalMs:Long=-1
)

/**
 * Thin transport only. It never applies state changes; every response still goes through
 * MotorBarbaraWireAdapter and MotorBarbaraFirewall.
 */
class MotorBarbaraTransport(private val context: Context) {
  private val client = OkHttpClient.Builder()
    .connectTimeout(30, TimeUnit.SECONDS)
    .readTimeout(90, TimeUnit.SECONDS)
    .callTimeout(180, TimeUnit.SECONDS)
    .build()

  private val prefs = context.getSharedPreferences("braseiro_motor_cfg_v1", Context.MODE_PRIVATE)
  private val secrets = SecureSecretStore(context)
  private val manualLibrary = ManualLibraryRepository(context)
  private val lifeEngine by lazy { com.braseiro.talesvtt.life.PersistentLifeEngine(context) }

  init {
    // v1.3.2 migration: narration voice defaults to Gemini, never silently to Android.
    // Voice migration from older installations; the current text default is set below.
    if (!prefs.getBoolean("runtime_defaults_v132", false)) {
      val currentModel = prefs.getString("model", "").orEmpty()
      prefs.edit()
        .putString("tts_mode", "gemini")
        .putString("model", if (currentModel.isBlank() || currentModel == "gemini-3.8-flash") DEFAULT_MODEL else currentModel)
        .putBoolean("runtime_defaults_v132", true)
        .apply()
    }
    // One-time upgrade of the previous default, without modifying the voice selection.
    if (!prefs.getBoolean("text_default_v1327", false)) {
      prefs.edit().putString("model", DEFAULT_MODEL).putBoolean("text_default_v1327", true).apply()
    }
  }

  fun hasApiKey(): Boolean = resolveApiKey().isNotBlank()

  fun currentConfig(): MotorTransportConfig = MotorTransportConfig(
    apiKeyConfigured = hasApiKey(),
    usingLocalOverride = secrets.has("gemini_api_key"),
    model = prefs.getString("model", DEFAULT_MODEL).orEmpty().ifBlank { DEFAULT_MODEL },
    ttsModel = prefs.getString("tts_model", GeminiNarrationTts.DEFAULT_TTS_MODEL).orEmpty().ifBlank { GeminiNarrationTts.DEFAULT_TTS_MODEL },
    ttsVoice = prefs.getString("tts_voice", GeminiNarrationTts.DEFAULT_VOICE).orEmpty().ifBlank { GeminiNarrationTts.DEFAULT_VOICE },
    ttsMode = prefs.getString("tts_mode", "gemini").orEmpty().ifBlank { "gemini" }
  )

  fun saveConfig(apiKey: String?, model: String, ttsModel: String = GeminiNarrationTts.DEFAULT_TTS_MODEL, ttsVoice: String = GeminiNarrationTts.DEFAULT_VOICE, ttsMode: String = "gemini") {
    val editor = prefs.edit()
    apiKey?.trim()?.takeIf { it.isNotEmpty() }?.let { secrets.put("gemini_api_key", it) }
    editor.putString("model", model.trim().ifBlank { DEFAULT_MODEL })
    editor.putString("tts_model", ttsModel.trim().ifBlank { GeminiNarrationTts.DEFAULT_TTS_MODEL })
    editor.putString("tts_voice", ttsVoice.trim().ifBlank { GeminiNarrationTts.DEFAULT_VOICE })
    editor.putString("tts_mode", if (ttsMode == "gemini") "gemini" else "android")
    editor.apply()
  }

  fun clearLocalApiKey() {
    secrets.remove("gemini_api_key")
    prefs.edit().remove("api_key").apply()
  }

  suspend fun request(
    intent: MotorIntent,
    gameState: GameState,
    privateState: GmPrivateState,
    agenda:List<com.braseiro.talesvtt.life.AdventureNpc> = emptyList(),
    onPreview: (String) -> Unit = {}
  ): Result<MotorTransportResult> = withContext(Dispatchers.IO) {
    runCatching {
      val key = resolveApiKey()
      require(key.isNotBlank()) { "Chave Gemini não configurada para o Motor Barbara." }
      val model = prefs.getString("model", DEFAULT_MODEL).orEmpty().ifBlank { DEFAULT_MODEL }

      val readOnly = intent.type in setOf("gm_question","observation","curated_plan")
      val requestedAt = android.os.SystemClock.elapsedRealtime()
      val requestJson = JSONObject()
        .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", if (readOnly) "Responda somente em português brasileiro, texto natural, sem JSON, diretivas, mutações ou segredos. Não execute ações." else SYSTEM_PROMPT + "\n" + HumanMasterTurn.PROFILE + "\nPosições físicas do grupo são autoridade. Uma ação individual desloca apenas o ator; ação coletiva expressa desloca os manuais presentes, não force os outros. Não descreva ausentes como presentes." + "\nSe player_intent.curation_approved=true, somente a ação aprovada está autorizada."))))
        .put("contents", JSONArray().put(
          JSONObject()
            .put("role", "user")
            .put("parts", JSONArray().put(JSONObject().put("text", if (readOnly) buildReadOnlyPrompt(intent,gameState) else buildUserPrompt(intent, gameState, privateState,agenda))))
        ))
        .put("generationConfig", MotorTextSettings.generation(model,if(readOnly) 1024 else 8192))

      val request = Request.Builder()
        .url(MotorTextSettings.endpoint(model))
        .header("Content-Type", "application/json; charset=utf-8")
        .header("Accept", "text/event-stream")
        .header("x-goog-api-key", key)
        .post(requestJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
        .build()

      var lastTransientCode: Int? = null
      repeat(MAX_TRANSIENT_ATTEMPTS) { attempt ->
        client.newCall(request).execute().use { response ->
          if (!response.isSuccessful) {
            if (response.code in TRANSIENT_HTTP_CODES && attempt + 1 < MAX_TRANSIENT_ATTEMPTS) {
              lastTransientCode = response.code
              Thread.sleep(RETRY_BASE_DELAY_MS * (attempt + 1L))
              return@use
            }
            error(userSafeHttpError(response.code))
          }

          val source = response.body?.source() ?: error("Motor Gemini respondeu sem conteúdo textual.")
          val text = StringBuilder()
          var finishReason = ""
          var lastPreviewAt = 0L
          var lastPreview = ""
          val headersAt = android.os.SystemClock.elapsedRealtime()
          var servedModel = ""
          var firstTextAt = 0L
          while (true) {
            val line = source.readUtf8Line() ?: break
            if (!line.startsWith("data:")) continue
            val data = line.substringAfter("data:").trim()
            if (data.isEmpty() || data == "[DONE]") continue
            val root = JSONObject(data)
            if (root.has("error")) error("Falha durante a transmissão do Mestre.")
            val modelVersion = root.optString("modelVersion")
            if (modelVersion.isNotBlank()) servedModel = modelVersion
            if (model == "gemini-3.8-flash" && servedModel.isNotBlank()) {
              require(servedModel.startsWith("gemini-3.8-flash")) { "O Gemini respondeu com modelo diferente do solicitado." }
            }
            val candidate = root.optJSONArray("candidates")?.optJSONObject(0) ?: continue
            val reason = candidate.optString("finishReason")
            if (reason.isNotBlank()) finishReason = reason
            val parts = candidate.optJSONObject("content")?.optJSONArray("parts") ?: continue
            for (i in 0 until parts.length()) {
              val part = parts.optJSONObject(i) ?: continue
              if (!part.optBoolean("thought", false)) text.append(part.optString("text"))
            }
            val now = android.os.SystemClock.elapsedRealtime()
            if (text.isNotEmpty() && firstTextAt == 0L) firstTextAt = now
            require(text.length <= 65536) { "Resposta do Mestre excedeu o limite." }
            if (now - lastPreviewAt >= 80L) {
              val preview = MotorBarbaraTextProtocol.preview(text.toString())
              if (preview != lastPreview) { onPreview(preview); lastPreview = preview }
              lastPreviewAt = now
            }
          }
          MotorTurnRecovery.requireValid(finishReason == "STOP","stream_end","Resposta interrompida. Seja mais conciso e finalize todas as diretivas.")
          val finalText = text.toString().trim()
          val parsed = if(readOnly) {
            require(finalText.isNotBlank() && !finalText.contains(MotorBarbaraTextProtocol.MARKER) && !finalText.startsWith("{")) { "Consulta incompleta." }
            MotorParseResult(MotorPacket(RulesProfiles.motorProfile(gameState.rulesProfile),listOf(MotorAction.Message(finalText))),emptyList())
          } else {
            val r=MotorBarbaraTextProtocol.parse(finalText,RulesProfiles.motorProfile(gameState.rulesProfile))
            val packet=if(intent.type in setOf("help_request","item_proposal")) r.packet.copy(actions=r.packet.actions.map{if(it is MotorAction.Narration) MotorAction.Message(it.text) else it}) else r.packet
            r.copy(packet=HumanMasterTurn.prepare(gameState,privateState,intent,packet))
          }
          onPreview(MotorBarbaraTextProtocol.preview(finalText))
          android.util.Log.d("MotorBarbara", "requestedModel=$model servedModel=$servedModel headersMs=${headersAt - requestedAt} firstTextMs=${if (firstTextAt == 0L) -1L else firstTextAt - requestedAt} streamMs=${android.os.SystemClock.elapsedRealtime() - requestedAt}")
          val needsNarration = intent.type in setOf("adventure_start", "free_action", "curated_approved", "travel_request", "test_result", "extended_test_result", "master_turn", "world_beat")
          if (needsNarration && parsed.packet.actions.none { it is MotorAction.Narration }) {
            error("O Mestre respondeu de forma incompleta.")
          }
          return@runCatching MotorTransportResult(parsed,finalText,servedModel,if(firstTextAt==0L) -1L else firstTextAt-requestedAt,android.os.SystemClock.elapsedRealtime()-requestedAt)
        }
      }
      error("Motor Gemini temporariamente indisponível (HTTP ${lastTransientCode ?: 500}). Tente novamente.")
    }
  }

  suspend fun generateAdventurePackage(profile: RulesProfile): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val key = resolveApiKey()
      require(key.isNotBlank()) { "Chave Gemini não configurada para o Motor Barbara." }
      val model = prefs.getString("model", DEFAULT_MODEL).orEmpty().ifBlank { DEFAULT_MODEL }
      val isFlood = profile == RulesProfile.FLOOD_TEENS
      val system = if (isFlood) "flood-teens" else "tales-kids"
      val prompt = """
        Você é a Mestre Bárbara, condutora oficial de Tales from the Loop e Things from the Flood.
        Crie um pacote de aventura inédito e instigante no formato de schema 'braseiro.adventure/v1' para o sistema '$system'.
        Responda ESTRITAMENTE com um objeto JSON válido, sem texto explicativo adicional fora do JSON.
        Estrutura obrigatória:
        {
          "schema": "braseiro.adventure/v1",
          "id": "gemini-${System.currentTimeMillis()}",
          "system": "$system",
          "worldId": "malaren-islands",
          "title": "Título misterioso da aventura",
          "author": "Mestre Bárbara (Gemini)",
          "description": "Breve sinopse do mistério",
          "tags": ["ia", "investigacao", "${if (isFlood) "flood" else "tales"}"],
          "start": {
            "locationId": "escola",
            "hook": "Gancho inicial direto e imersivo"
          },
          "story": {
            "premise": "Premissa pública do que está acontecendo",
            "background": "A verdade secreta de bastidores reservada ao Mestre",
            "playerIntroduction": "Cena de abertura narrada diretamente para os jogadores"
          },
          "locations": [
            { "id": "escola", "name": "Escola Björkskolan", "description": "Pátio e corredores com armários", "tags": ["urbano"] },
            { "id": "local-misterio", "name": "Instalação da Loop ou Área Isolada", "description": "Local onde o mistério se aprofunda", "tags": ["misterio"] }
          ],
          "npcs": [
            {
              "id": "npc-chave",
              "name": "Nome do NPC",
              "role": "Papel social ou testemunha",
              "description": "Detalhes de personalidade e aparência",
              "goals": ["Objetivo do NPC"],
              "secretIds": ["segredo-1"]
            }
          ],
          "secrets": [
            { "id": "segredo-1", "truth": "Segredo guardado por este NPC", "visibility": "gm_only" }
          ],
          "enemies": [],
          "encounters": [],
          "objectives": [
            { "id": "obj-1", "description": "Descobrir o que causou o fenômeno", "required": true }
          ]
        }
      """.trimIndent()

      val requestJson = JSONObject()
        .put("contents", JSONArray().put(
          JSONObject()
            .put("role", "user")
            .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
        ))
        .put("generationConfig", JSONObject()
          .put("temperature", 0.7)
          .put("responseMimeType", "application/json")
        )

      val request = Request.Builder()
        .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
        .header("Content-Type", "application/json; charset=utf-8")
        .header("x-goog-api-key", key)
        .post(requestJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
        .build()

      client.newCall(request).execute().use { response ->
        val body = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          error(userSafeHttpError(response.code))
        }
        val root = JSONObject(body)
        val candidates = root.optJSONArray("candidates")
        require(candidates != null && candidates.length() > 0) { "Motor Gemini respondeu sem candidato." }
        val parts = candidates.getJSONObject(0)
          .optJSONObject("content")
          ?.optJSONArray("parts")
          ?: error("Motor Gemini respondeu sem conteúdo textual.")
        val text = buildString {
          for (i in 0 until parts.length()) append(parts.optJSONObject(i)?.optString("text").orEmpty())
        }.trim()
        text
      }
    }
  }

  suspend fun generateNpcProfile(profile:RulesProfile, location:String):Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val key=resolveApiKey()
      require(key.isNotBlank()) { "Configure a chave Gemini no Menu." }
      val model=prefs.getString("model",DEFAULT_MODEL).orEmpty().ifBlank { DEFAULT_MODEL }
      val prompt="Crie um NPC original em português brasileiro para "+profile.name+
        ". Local de referência: "+location.take(240)+
        ". É um cadastro público, não inclua segredos de mestre. Responda apenas JSON com campos de texto name, role, description (aparência e personalidade), residence, routine, relationships, specialAttributes, notes. Atributos especiais devem ser descritivos, não invente bônus mecânicos."
      val body=JSONObject().put("contents",JSONArray().put(JSONObject().put("role","user").put("parts",JSONArray().put(JSONObject().put("text",prompt)))))
        .put("generationConfig",JSONObject().put("temperature",0.8).put("responseMimeType","application/json"))
      val req=Request.Builder().url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
        .header("x-goog-api-key",key).post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType())).build()
      client.newCall(req).execute().use { response ->
        if(!response.isSuccessful) error(userSafeHttpError(response.code))
        val parts=JSONObject(response.body?.string().orEmpty()).optJSONArray("candidates")?.optJSONObject(0)
          ?.optJSONObject("content")?.optJSONArray("parts") ?: error("Gemini não retornou um NPC.")
        buildString { for(i in 0 until parts.length()) {
          val p=parts.optJSONObject(i)
          if(p!=null && !p.optBoolean("thought",false)) append(p.optString("text"))
        }}.trim()
      }
    }
  }

  private fun userSafeHttpError(code: Int): String = when (code) {
    400 -> "O Gemini recusou a solicitação (HTTP 400). Verifique o modelo configurado."
    401, 403 -> "O Gemini recusou a autenticação (HTTP $code). Verifique a chave API."
    404 -> "O modelo Gemini configurado não foi encontrado (HTTP 404). Escolha outro modelo."
    429 -> "Limite temporário do Gemini atingido (HTTP 429). Tente novamente em instantes."
    in TRANSIENT_HTTP_CODES -> "Motor Gemini temporariamente indisponível (HTTP $code). Tente novamente."
    else -> "Falha de comunicação com o Gemini (HTTP $code)."
  }

  private fun resolveApiKey(): String {
    val secure = secrets.get("gemini_api_key").trim()
    if (secure.isNotEmpty()) return secure
    val legacy = prefs.getString("api_key", "").orEmpty().trim()
    if (legacy.isNotEmpty()) { secrets.put("gemini_api_key", legacy); prefs.edit().remove("api_key").apply(); return legacy }
    return runCatching {
      BuildConfig::class.java.getField("GEMINI_API_KEY").get(null)?.toString().orEmpty().trim()
    }.getOrDefault("")
  }

  private fun buildReadOnlyPrompt(intent: MotorIntent,state: GameState): String = buildString {
    val question=intent.text.orEmpty()
    append("Consulta não executável. Responda apenas ao conhecimento público; não crie fatos nem avance ficção. Se não souber, diga. ")
    if(intent.type=="curated_plan") append("Proponha UMA ação concreta para ${state.kid.name}, em primeira pessoa, sem executá-la e sem inventar alvos. ")
    if(intent.type=="observation") append("Responda à percepção ou dúvida no instante atual; não resolva busca incerta sem teste. ")
    append("\nPerfil: ").append(state.rulesProfile.wireName).append("\nAtor: ").append(state.kid.name)
    append("\nLocal: ").append(state.scene.location).append("\nClima: ").append(state.scene.weather).append("\nHora: ").append(state.scene.time)
    append("\nNPCs presentes: ").append(state.scene.presentNpcs.joinToString { it.name })
    append("\nÚltima cena pública: ").append(state.scene.narrative.joinToString("\n"))
    append("\nFicha pública: ").append(state.kid.skills).append(" ").append(state.kid.attributes).append(" ").append(state.kid.conditions)
    append("\nTeste pendente: ").append(state.activeTest)
    append("\nRegras locais: ").append(RulesProfiles.mechanicalContract(state.rulesProfile))
    append("\nTrechos de regras recuperados (cite página apenas se fornecida): ")
    // Only retrieve mechanical questions; the separate channel never receives GM-private state.
    if(question.contains("regra",true) || question.contains("teste",true) || question.contains("dados",true)) {
      append(manualLibrary.search(question,4).joinToString("\n") { "${it.title}, p. ${it.page}: ${it.snippet}" })
    }
    append("\nHistórico de dúvidas: ").append(state.masterChat.takeLast(6).joinToString("\n") { it.question+" → "+it.answer })
    append("\nPergunta: ").append(question)
  }

  private fun buildUserPrompt(intent: MotorIntent, state: GameState, gm: GmPrivateState,agenda:List<com.braseiro.talesvtt.life.AdventureNpc>): String {
    val intentJson = JSONObject().put("type", intent.type)
    intent.text?.let { intentJson.put("text", it) }
    intent.successes?.let { intentJson.put("successes", it) }
    intent.requiredSuccesses?.let { intentJson.put("required", it) }
    intent.extendedKid?.let { intentJson.put("extendedKid", it) }
    intent.extendedSkill?.let { intentJson.put("extendedSkill", it) }
    intent.extendedSceneIndex?.let { intentJson.put("extendedSceneIndex", it) }
    if (intent.bonusEffects.isNotEmpty()) intentJson.put("bonusEffects", JSONArray(intent.bonusEffects))
    if(intent.type=="curated_approved") intentJson.put("curation_approved",true)

    val publicState = JSONObject()
      .put("profile", state.rulesProfile.wireName)
      .put("scene", JSONObject()
        .put("title", state.scene.title)
        .put("location", state.scene.location)
        .put("weather", state.scene.weather)
        .put("time", state.scene.time)
        .put("daylight", state.scene.daylight)
        .put("narrative", JSONArray(state.scene.narrative))
        .put("present_npcs", JSONArray(state.scene.presentNpcs.map { JSONObject().put("id",it.id).put("name",it.name) }))
        .put("history", JSONArray(state.narrativeJournal.takeLast(5).map { JSONObject().put("actor",it.actor).put("action",it.action).put("location",it.location).put("prose",it.prose.take(2200)) }))
      )
      .put("kid", JSONObject()
        .put("name", state.kid.name)
        .put("age", state.kid.age)
        .put("luck", state.kid.luck)
        .put("conditions", JSONArray(state.kid.conditions.map { it.label }))
        .put("broken", state.kid.broken)
        .put("prideAvailable", state.kid.prideAvailable)
        .put("shameAvailable", state.kid.shameAvailable)
        .put("shame", state.kid.shameText)
        .put("scars", JSONArray(state.kid.scars.map { JSONObject().put("text",it.text).put("accepted",it.accepted).put("used",it.usedForSuccess) }))
        .put("friction", state.kid.friction)
        .put("iconicItem", state.kid.iconicItemName)
        .put("items", JSONArray(state.kid.items.map { item ->
          JSONObject().put("name", item.name).put("description", item.description).put("bonus", item.bonus).put("kind", item.kind.name.lowercase())
        }))
        .put("attributes", JSONObject(state.kid.attributes))
        .put("skills", JSONObject(state.kid.skills))
      )
      .put("group", JSONObject()
        .put("members", JSONArray(state.group.members.map { it.name }))
        .put("relationships",JSONArray(GroupRoster.view(state).relationships.map{r->JSONObject().put("from",r.left).put("description",r.relation).put("to",r.right)}))
        .put("control_modes", JSONObject(state.group.members.associate { it.name to it.control.name }))
        .put("physical_positions",JSONObject(state.group.members.associate { it.name to PartyPosition.location(state,it) }))
        .put("present_members",JSONArray(PartyPosition.present(state).map { it.name }))
        .put("active_actor",state.kid.name)
        .put("active_control",HumanMasterTurn.control(state).name)
        .put("hideout", state.group.hideoutName)
      )
      .put("revealed", JSONObject()
        .put("clues", JSONArray(state.revealed.clues.toList()))
        .put("locations", JSONArray(state.revealed.locations.toList()))
        .put("connections", JSONArray(state.revealed.connections.map { JSONArray(listOf(it.first, it.second)) }))
      )

    state.activeTest?.let { test ->
      publicState.put("activeTest", JSONObject()
        .put("reason", test.reason)
        .put("attribute", test.attributeName)
        .put("skill", test.skillName)
        .put("required", test.requiredSuccesses)
        .put("extendedSceneIndex", test.extendedSceneIndex)
        .put("purpose", test.purpose.name.lowercase())
        .put("targetKid", test.targetKid)
        .put("informationBonus", test.informationBonus)
      )
    }

    if (state.extended.active) {
      publicState.put("extendedTrouble", JSONObject()
        .put("stakes", state.extended.stakes)
        .put("threatLevel", state.extended.threatLevel.label)
        .put("target", state.extended.target)
        .put("totalSuccesses", state.extended.totalSuccesses)
        .put("scenes", JSONArray(state.extended.scenes.mapIndexed { index, scene ->
          JSONObject()
            .put("index", index)
            .put("kid", scene.kid)
            .put("skill", scene.skill)
            .put("successes", scene.successes)
        }))
        .put("compromiseAvailable", state.extended.compromiseAvailable)
        .put("compromiseDeclined", state.extended.compromiseDeclined)
      )
    }

    val privateJson = JSONObject()
      .put("clues", JSONArray(gm.clues.values.map { c ->
        JSONObject().put("id", c.id).put("title", c.title).put("text", c.text).put("location", c.location)
      }))
      .put("connections", JSONArray(gm.connections.values.map { c ->
        JSONObject().put("id", c.id).put("a", c.from).put("b", c.to)
      }))
      .put("locations", JSONArray(gm.locations.values.map { l ->
        JSONObject().put("id", l.id).put("name", l.name)
      }))
      .put("npcs", JSONArray(gm.npcs.values.map { n ->
        JSONObject().put("id",n.id).put("name",n.name).put("role",n.role).put("description",n.description).put("location",n.location).put("status",n.status)
      }))
      .put("social_world",gm.social.json())
      .put("civic_world",gm.civic.json())
      .put("civic_sites",JSONArray(state.civicSites.values.map{it.json()}))
      .put("npc_goals",JSONArray(state.npcDirectory.values.filter{it.goal.isNotBlank()}.map{n->JSONObject().put("id",n.id).put("goal",n.goal).put("location",n.goalLocation).put("planned_minutes",n.goalMinutes).put("configured_result",n.goalResult)}))
      .put("deleted_npc_names",JSONArray(state.deletedNpcs.values.toList()))
      .put("npc_public_profiles",JSONArray(state.npcDirectory.values.filter{!it.archived}.map{it.toJson()}))
      .put("worldFacts", JSONArray(gm.worldFacts.values.map { f ->
        JSONObject().put("id",f.id).put("subject",f.subject).put("value",f.value).put("scope",f.scope)
      }))
      .put("countdowns", JSONArray(gm.countdowns.values.map { c ->
        JSONObject().put("id",c.id).put("title",c.title).put("stage",c.stage).put("maxStage",c.maxStage).put("consequence",c.consequence)
      }))

    val ragQuery = buildString {
      append(intent.text.orEmpty()).append(' ')
      append(state.scene.title).append(' ')
      append(state.scene.location).append(' ')
      state.activeTest?.let { append(it.skillName.orEmpty()).append(' ').append(it.reason) }
    }.trim()
    val retrieve=intent.type in setOf("adventure_start","world_beat","travel_request") || HumanMasterTurn.mandatoryTrouble(intent)!=null || Regex("(?i)regra|perícia|pericia|teste|bônus|bonus|recuperação|recuperacao").containsMatchIn(intent.text.orEmpty())
    val ragHits = if (!retrieve || ragQuery.isBlank()) emptyList() else manualLibrary.search(ragQuery, 4)
    val ragContext = JSONArray(ragHits.map { hit ->
      JSONObject().put("manual", hit.title).put("page", hit.page).put("snippet", hit.snippet)
    })

    return JSONObject()
      .put("active_profile", state.rulesProfile.wireName)
      .put("player_intent", intentJson)
      .put("correcao_obrigatoria",intent.correction?.let { "Resposta anterior rejeitada integralmente. Refaça o MESMO turno a partir do estado confirmado. Corrija: $it. Não repita consequências anteriores." }.orEmpty())
      .put("player_visible_state", publicState)
      .put("gm_private", privateJson)
      .put("npc_agendas",JSONArray(agenda.filter { it.schedule.isNotEmpty() }.map { n -> JSONObject().put("id",n.id).put("schedule",JSONArray(n.schedule.map { entry -> JSONObject().put("period",entry.period).put("location_id",entry.locationId) })) }))
      .put("mechanical_contract", RulesProfiles.mechanicalContract(state.rulesProfile))
      .put("reference_context", ragContext)
      .put("reference_instruction", "Contexto de ambientação e consulta de regras. Use trechos pertinentes para identificar a situação ficcional e explicar lacunas. NUNCA use estes trechos para decidir ou alterar regras mecânicas, pools, bônus, condições, XP ou outros efeitos fora do contrato local. Em conflito prevalece mechanical_contract + engine local. Se uma regra necessária não estiver implementada, informe a limitação sem inventar efeito.")
      .put("allowed_scene_assets", JSONArray(MotorBarbaraFirewall.allowedSceneAssets.toList()))
      .put("host_required_skill",HumanMasterTurn.mandatoryTrouble(intent) ?: "")
      .put("local_world_clock",JSONObject().put("day",state.worldDay).put("current",state.scene.time).put("if_action_completes",LocalLivingWorld.forecast(state,intent,true).time).put("minutes_if_completed",LocalLivingWorld.duration(state,intent)))
      .put("local_scene_world",WorldNarrativeBridge.context(state,gm,intent))
      .put("local_weather",JSONObject().put("current",state.scene.weather).put("if_action_completes",WorldClimate.at(state,state.worldElapsedMinutes+LocalLivingWorld.duration(state,intent)).weather))
      .put("directory_agendas",JSONArray(state.npcDirectory.values.filter{!it.archived && it.schedule.isNotBlank()}.map{n->JSONObject().put("id",n.id).put("schedule",n.schedule)}))
      .put("world_life_candidate",if(intent.type=="world_beat" || (intent.type in setOf("free_action","curated_approved","travel_request","master_turn") && state.narrativeJournal.size>0 && state.narrativeJournal.size%4==0)) runCatching { lifeEngine.sampleLifeEvent(state.rulesProfile.name,state.narrativeJournal.size,state.scene.location,capabilities=if(state.scene.presentNpcs.isNotEmpty()) setOf("related_person") else emptySet()) }.getOrNull()?.takeIf { it.passedCoherenceFilter }?.manifestation?.description.orEmpty() else "")
      .put("task", when(intent.type) {
        "adventure_start" -> "Abertura fiel à introdução e gancho recebidos; situe macro, meso e micro. Sem nova premissa ou teste inicial. Dê a primeira decisão."
        "world_beat" -> "Mostre uma reação causal nova do mundo, sem deslocar ou decidir pelos personagens manuais. Preserve o local. world_life_candidate é uma possibilidade sorteada localmente; use-a somente se coerente com fatos e pessoas confirmados."
        "master_turn" -> "Conduza ação do personagem ativo em modo MASTER; se houver Trouble solicite o teste local antes do resultado."
        "curated_approved" -> "O jogador aprovou exatamente a proposta de ação enviada. Resolva apenas esta ação; não proponha novamente nem execute outra. Se host_required_skill existir solicite o teste antes do resultado."
        "test_result","extended_test_result" -> "Continue exatamente da interrupção com a rolagem fornecida. Não invente sucessos; inclua @test_clear quando cabível."
        "help_request" -> "Não escreva narração neste turno de suporte. Use apenas @help_approve para ajuda plausível de membro presente diferente do ator e/ou @message."
        "item_proposal" -> "Não escreva narração neste turno de suporte. Use apenas a diretiva de aprovação de item existente com bônus oficial registrado e/ou @message."
        else -> "Continue do ponto exato. Responda à ação ou diálogo declarado, sem reiniciar a cena. Se host_required_skill estiver preenchido, peça esse Trouble, 1–3 sucessos conforme dificuldade ficcional, antes de qualquer resultado. Use somente diretivas válidas."
      })
      .toString(2)
  }

  companion object {
    private const val DEFAULT_MODEL = MotorTextSettings.FAST_MODEL
    private const val MAX_TRANSIENT_ATTEMPTS = 3
    private const val RETRY_BASE_DELAY_MS = 700L
    private val TRANSIENT_HTTP_CODES = setOf(500, 502, 503, 504)

    private val SYSTEM_PROMPT = """
Você é o Motor Barbara, Mestre autônomo do VTT BRASEIRO para Tales from the Loop / Things from the Flood. Cada pedido informa active_profile e mechanical_contract. Você deve mestrar somente o perfil ativo.
Responda em português do Brasil, em texto natural, sem JSON nem Markdown. Escreva primeiro SOMENTE a narrativa visível ao jogador. Depois, numa linha isolada, ---DIRETIVAS---, seguidas das diretivas mecânicas abaixo. Termine com @end em linha isolada. Não escreva segredos antes do separador.

REGRAS INEGOCIÁVEIS:
- Recuperação nunca é genérica e sempre depende do perfil ativo: Anchor/Âncora qualificada pode curar conforme mechanical_contract; Hideout/Esconderijo existe somente quando o contrato Tales permitir; Friction existe somente quando o contrato Flood permitir; comfort/conforto por Perícia cura conforme o contrato e nunca ignora Quebrado. Se a cena não satisfizer os requisitos ficcionais, recovery deve vir approved=false.
- O bloco mechanical_contract recebido no pedido é a autoridade mecânica local. reference_context/RAG é opcional e nunca pode alterar regra.
- Testes usam Atributo + Perícia canônica, d6; cada 6 é 1 sucesso.
- Perícias: Furtividade/Força/Movimentação -> Corpo; Mecânica/Programação/Cálculo -> Tecnologia; Contatos/Charme/Liderança -> Coração; Investigação/Conhecimento/Empatia -> Mente.
- Trouble normal exige 1, 2 ou 3 sucessos, definidos pelo Mestre.
- Condições: Chateado, Assustado, Exausto e Machucado; Quebrado falha automaticamente.
- Recursos de personagem específicos do perfil (por exemplo Sorte/Orgulho ou Vergonha/Cicatrizes) são resolvidos pelo engine conforme mechanical_contract. Ajuda e Item precisam primeiro de validação ficcional: help_approve aplica exatamente +1 dado; iconic_item_approve aplica exatamente +2 dados ao Item Icônico; mystery_item_approve só aceita o bônus +1..+3 já armazenado no Item real. Objeto comum tem bônus 0. Você nunca inventa bônus nem gasta recursos do jogador.
- NPCs não rolam dados. Não crie HP, iniciativa, rounds ou combate tático.
- A ação do jogador é intenção; você decide consequência, mudança de cena e se há Trouble.
- Problema Estendido usa exclusivamente os multiplicadores, condições e consequências declarados em mechanical_contract do perfil ativo. Nunca importe os alvos do outro perfil.
- Nunca misture perfis. Se active_profile=tales_kid, não use Shame/Scars/Friction nem regras Flood. Se active_profile=flood_teen, não use Luck/Pride nem regras de idade/alvos Tales.
- Nunca mencione quantidade de segredos, IDs privados ou conteúdo não revelado.
- deleted_npc_names contém NPCs excluídos pelo jogador: não os recrie, não os coloque na cena e não inicie novas ações em seu nome. Preserve apenas o histórico já narrado.\n- Preserve continuidade de NPCs recorrentes, fatos duradouros e ameaças em progresso usando secret_npc_upsert, secret_world_fact_upsert e secret_countdown_upsert. Reutilize o mesmo id para atualizar; para NPC já cadastrado em npc_public_profiles ou gm_private use exatamente o id existente, nunca outro identificador para o mesmo personagem. Essas ações são memória privada e nunca revelam conteúdo por si.
- Quando estabelecer uma ameaça com consequência concreta sobre um NPC ou organização existentes, registre antecipadamente @secret_world_fact_upsert|effect-ID_AMEACA|threat_effect|{"threat":"ID_AMEACA","kind":"npc_unavailable","target":"ID_NPC","destination":"ID_LOCAL_OPCIONAL"}|world. Alternativas: kind site_supply_loss ou site_backlog, target ID_ORGANIZACAO e amount inteiro de 1 a 1000. Use somente consequência causal coerente, nunca personagem jogável. Registre antes do vencimento; configuração imutável. O motor aplica uma única vez, sem divulgar causas secretas. Sem alvo confirmado, mantenha a consequência descritiva. Não tente executar manualmente um efeito já programado.\n- civic_sites contém organizações cadastradas, capacidade, serviço e pressão de demanda em unidades de simulação; valores monetários configurados são centavos da moeda local e afetam somente a organização e NPCs. Não gaste dinheiro dos jogadores. civic_world.occurrences contém consequências e ganchos já persistidos. Use-os como fatos privados; só revele manifestações perceptíveis. Não repita uma ocorrência já registrada. civic_world é privado: ameaças vencidas exigem consequência causal coerente, não invente resolução nem revele automaticamente. Mostre ganchos opcionais; não force a investigação. Não avance ameaças manualmente só porque o turno passou; o relógio local já contabiliza os intervalos.
- social_world é privado: cada NPC conhece somente fatos que testemunhou ou recebeu, com confiança individual. Não revele fatos desconhecidos nem trate rumor como verdade. goalMinutes contabiliza esforço; somente um configured_result explicitamente cadastrado e já concluído pelo motor local autoriza uma atividade rotineira concluída. Não invente sucesso, recompensa ou pista. Emoção e confiança são parâmetros ficcionais locais.
- Para encerrar um fio disponível após uma investigação efetivamente concluída pelo jogador, revele uma nova pista explicativa situada na cena com secret_clue_add e reveal_clue, depois use @secret_world_fact_upsert|ID_DO_FIO|agency_resolution|ID_DA_PISTA|campaign. O motor rejeita encerramento sem pista nova, sem ação investigativa, com teste pendente ou fracassado, ou fora do local sem testemunha. Não use essa diretiva para encerrar por passagem do tempo. Fios pausados ainda podem ser investigados.\n- civic_world.agency registra iniciativas locais realmente ocorridas, testemunhas, ofertas de conversa e mistérios secundários. Respeite o que foi estabelecido, não invente a explicação definitiva de um acontecimento sem evidência; use available_threads como ganchos já apresentados, não resolva automaticamente uma investigação nem obrigue o grupo a aceitá-la. Se uma iniciativa foi oferecida, permita ignorá-la. Aplique consequências só por diretivas válidas e fatos confirmados.
- local_scene_world é o recorte prioritário da vida ao redor: em cada ação narrativa concluída, incorpore naturalmente uma reação, mudança perceptível ou atividade coerente quando houver uma. NPCs próximos não são automaticamente presentes: confirme a plausibilidade de sua presença e use @present_npcs. Se não houver mudança relevante, não invente eventos nem repita notícias. Responda primeiro à ação do jogador; nunca force deslocamento ou investigação. Nunca exponha detalhes privados.
- local_weather é canônico para a região: preserve o clima atual até a transição calculada, use if_action_completes somente se a ação terminar. Não invente precipitação nem aplique penalidades mecânicas sem regra local.
- O relógio local_world_clock é canônico: durante teste pendente preserve current; após ação concluída use if_action_completes. Não invente saltos de tempo. directory_agendas contém intervalos executáveis dos NPCs cadastrados; respeite destinos e não revele deslocamentos fora de cena sem fonte de conhecimento.
- Agendas privadas npc_agendas são rotinas de NPCs importados. Quando o relógio confirmado cruza a rotina, respeite o destino; mudanças por acontecimentos concretos podem ser registradas via @secret_npc_upsert. Não revele automaticamente NPCs desconhecidos. world_life_candidate é uma sugestão opcional do motor local, só use se causal e sem roubar a ação do jogador.\n- Registre NPC recorrente quando ele ganhar nome/papel persistente ou mudar de local/status. Registre fato privado quando ele precisar continuar verdadeiro em cenas futuras. Atualize countdown somente quando a ficção realmente avançar a ameaça.
- Para revelar pista/local/conexão privada, use apenas reveal_clue/reveal_location/reveal_connection com ID existente em gm_private ou cadastrado neste turno. Para deslocamento autorizado, use o nome exato do destino revelado. Se o destino novo foi alcançado, registre @secret_location_add e @reveal_location antes de @world_patch. Não revele locais distantes por mera menção. Se há teste para chegar, mantenha o local até a resolução.
- scene_visual/world_patch só podem usar os assets de cena enviados em allowed_scene_assets.
- session_end/mystery_end apenas abrem o fluxo de encerramento; você nunca calcula ou concede XP.
- Quando player_intent.type for test_result ou extended_test_result, resolva a consequência e inclua test_clear antes de continuar a narrativa, a menos que um novo teste seja solicitado explicitamente.
- extended_scene_result só pode registrar resultado verificado de outro Kid/cliente; nunca fabrique sucessos.
- Não encerre Problema Estendido enquanto o compromisso estiver aguardando decisão do jogador.
- Clima e horário fazem parte do mundo ficcional: varie entre céu limpo, nublado, garoa, chuva, neblina, vento, neve e outros estados plausíveis. Nunca trate chuva como default.
- Quando player_intent.type=adventure_start, respeite integralmente a premissa, gancho e local enviados. Não substitua o mistério importado.
- O estilo de narração deve ser de Mestre de RPG: textos ricos o suficiente para situar geografia, ambiente, pessoas e Vida Cotidiana. Não reduza cenas importantes a duas frases.
- Abertura e mudança real merecem desenvolvimento sensorial proporcional. Diálogo e gesto simples podem ser breves.
- Preserve coerência causal. Se o personagem já está fora de casa, um castigo ou proibição só pode aparecer como risco de ser descoberto, prazo para voltar ou consequência futura; nunca diga que sair é impossível.
- Nunca escreva frases meta como 'o Mistério começou', 'nada além do que o Kid percebeu foi revelado' ou explicações sobre o funcionamento do jogo dentro da narração.
- Cada diretiva ocupa exatamente uma linha. Use | como separador de campos, nunca dentro de valores; use - para campos opcionais vazios. Não escreva chaves JSON.

DIRETIVAS SUPORTADAS (escreva valores, não os nomes dos campos):
@choice|título|descrição
@scene_visual|asset
@world_patch|location|weather|time|daylight
@test_request|skill|required|label|purpose|targetKid
@test_clear
@help_approve|helperKid
@iconic_item_approve
@mystery_item_approve|item|bonus
@item_add|name|description|bonus|ordinary ou mystery
@item_remove|item
@condition|upset ou scared ou exhausted ou injured ou broken
@recovery|true ou false|anchor ou hideout ou comfort ou friction|condition
@secret_clue_add|id|title|text|location
@secret_connection_add|id|a|b
@secret_location_add|id|name
@secret_npc_upsert|id|name|role|description|location|status
@secret_world_fact_upsert|id|subject|value|scope
@secret_countdown_upsert|id|title|stage|maxStage|consequence
@reveal_clue|clueId
@reveal_connection|connectionId
@reveal_location|locationId
@extended_start|stakes|NORMAL ou DIFFICULT ou ALMOST_IMPOSSIBLE|kid|skill|kid|skill
@extended_end
@extended_scene_result|kid|successes
@objective_complete|objectiveId
@encounter_trigger|encounterId
@session_end
@mystery_end
@present_npcs|id|id (lista completa, sem campos quando vazia)
@companion_proposal|nome exato|ação proposta sem executar
@message|text
@end

Para test_request, purpose: standard, build_item, program_item, leadership_prepare, leadership_comfort, questioning. Não invente resultados de outros jogadores.
Prefira narrativa + 2 ou 3 diretivas @choice quando a cena continua. Na abertura de uma aventura, faça uma introdução longa; nas demais cenas, adapte o tamanho ao momento sem perder contexto espacial e humano. Não inclua markdown.
""".trimIndent()
  }
}