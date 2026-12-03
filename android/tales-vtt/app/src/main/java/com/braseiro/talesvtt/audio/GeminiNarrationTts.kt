package com.braseiro.talesvtt.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import android.util.Base64
import com.braseiro.talesvtt.BuildConfig
import com.braseiro.talesvtt.data.SecureSecretStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

class GeminiNarrationTts(private val context: Context) {
  private val client = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .callTimeout(30, TimeUnit.SECONDS)
    .build()
  private val prefs = context.getSharedPreferences("braseiro_motor_cfg_v1", Context.MODE_PRIVATE)
  private val secrets = SecureSecretStore(context)
  private var player: MediaPlayer? = null
  private var playbackCompletion: CancellableContinuation<Unit>? = null
  private val mainHandler = Handler(Looper.getMainLooper())

  fun enabled(): Boolean = prefs.getString("tts_mode", "gemini") == "gemini"

  suspend fun speak(text: String,voiceOverride:String?=null): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val apiKey = resolveApiKey()
      require(apiKey.isNotBlank()) { "Chave Gemini não configurada para voz." }
      val configured = prefs.getString("tts_model", DEFAULT_TTS_MODEL).orEmpty().trim()
      val voice = sanitizeVoice(voiceOverride ?: prefs.getString("tts_voice", DEFAULT_VOICE).orEmpty())
      require(configured.contains("tts", ignoreCase = true)) { "Escolha um modelo Gemini TTS na configuração de voz." }
      val models = listOf(configured) // do not silently spend quota on a different model

      var lastFailure: Throwable? = null
      for (model in models) {
        try {
          val profile = prefs.getString("voice_profile", "").orEmpty()
          val style = prefs.getString("voice_style", "").orEmpty()
          val generated = if (model.startsWith("gemini-3.8-")) {
            generateInteractionsAudio(apiKey, model, voice, text, profile, style)
          } else {
            generateAudio(apiKey, model, voice, text)
          }
          playGenerated(generated)
          return@runCatching Unit
        } catch (t: Throwable) {
          lastFailure = t
        }
      }
      throw IllegalStateException(lastFailure?.message ?: "Gemini TTS indisponível.")
    }
  }

  /** Gemini 3.8 TTS uses Interactions: verbatim transcript + structured speech_metadata.style. */
  private fun generateInteractionsAudio(
    apiKey: String, model: String, voice: String, text: String, profile: String, style: String
  ): GeneratedAudio {
    val body = GeminiSpeechProtocol.request(model, voice, text, profile, style)
    val req = Request.Builder()
      .url("https://generativelanguage.googleapis.com/v1beta/interactions")
      .header("Content-Type", "application/json; charset=utf-8")
      .header("x-goog-api-key", apiKey)
      .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
      .build()
    client.newCall(req).execute().use { response ->
      val raw = response.body?.string().orEmpty()
      if (!response.isSuccessful) error(userSafeHttpError(response.code))
      val root = JSONObject(raw)
      val (encoded, mime) = GeminiSpeechProtocol.response(root)
      return GeneratedAudio(Base64.decode(encoded, Base64.DEFAULT), mime)
    }
  }

  private fun generateAudio(apiKey: String, model: String, voice: String, text: String): GeneratedAudio {
    val body = JSONObject()
      .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put(
        "text",
        "Narre em português do Brasil, com voz natural de Mestre de RPG, sem adicionar nenhuma palavra ao texto:\n$text"
      )))))
      .put("generationConfig", JSONObject()
        .put("responseModalities", JSONArray().put("AUDIO"))
        .put("speechConfig", JSONObject()
          .put("languageCode", "pt-BR")
          .put("voiceConfig", JSONObject()
            .put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice))))
      )
    val request = Request.Builder()
      .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
      .header("Content-Type", "application/json; charset=utf-8")
      .header("x-goog-api-key", apiKey)
      .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
      .build()

    client.newCall(request).execute().use { response ->
      val raw = response.body?.string().orEmpty()
      if (!response.isSuccessful) error(userSafeHttpError(response.code))
      val root = JSONObject(raw)
      val candidates = root.optJSONArray("candidates")
      require(candidates != null && candidates.length() > 0) { "Gemini TTS respondeu sem áudio." }
      val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts")
        ?: error("Gemini TTS respondeu sem áudio.")
      for (i in 0 until parts.length()) {
        val inline = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
        val data = inline.optString("data")
        if (data.isBlank()) continue
        return GeneratedAudio(Base64.decode(data, Base64.DEFAULT), inline.optString("mimeType"))
      }
      error("Gemini TTS não retornou áudio utilizável.")
    }
  }

  /** Completes only when MediaPlayer has finished the whole chunk (not on start). */
  private suspend fun playGenerated(generated: GeneratedAudio) {
    val mime = generated.mimeType.lowercase()
    val isPcm = mime.contains("l16") || mime.contains("pcm") || mime.isBlank()
    val extension = when {
      isPcm || mime.contains("wav") -> ".wav"
      mime.contains("mpeg") || mime.contains("mp3") -> ".mp3"
      mime.contains("aac") -> ".aac"
      mime.contains("ogg") -> ".ogg"
      else -> ".audio"
    }
    val bytes = if (isPcm) pcmToWav(generated.bytes, rateFromMime(mime), 1, 16) else generated.bytes
    val file = File.createTempFile("tales_tts_", extension, context.cacheDir)
    try {
      file.writeBytes(bytes)
      withContext(Dispatchers.Main) {
        suspendCancellableCoroutine<Unit> { continuation ->
          val next = MediaPlayer()
          try {
            player?.release()
            player = next
            playbackCompletion = continuation
            next.setAudioAttributes(AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            next.setDataSource(file.absolutePath)
            next.setOnCompletionListener { mp ->
              if (player === mp) { player = null; playbackCompletion = null }
              runCatching { mp.release() }
              if (continuation.isActive) continuation.resume(Unit)
            }
            next.setOnErrorListener { mp, _, _ ->
              if (player === mp) { player = null; playbackCompletion = null }
              runCatching { mp.release() }
              if (continuation.isActive) continuation.resumeWithException(
                IllegalStateException("Erro ao reproduzir áudio Gemini."))
              true
            }
            continuation.invokeOnCancellation {
              mainHandler.post {
                if (player === next) { player = null; playbackCompletion = null }
                runCatching { next.release() }
              }
            }
            next.prepare()
            next.start()
          } catch (e: Exception) {
            if (player === next) { player = null; playbackCompletion = null }
            runCatching { next.release() }
            if (continuation.isActive) continuation.resumeWithException(e)
          }
        }
      }
    } finally {
      file.delete()
    }
  }

  fun stop() {
    val action = {
      playbackCompletion?.cancel()
      playbackCompletion = null
      player?.let { runCatching { it.release() } }
      player = null
    }
    if (Looper.myLooper() == Looper.getMainLooper()) action() else mainHandler.post(action)
  }

  private fun resolveApiKey(): String {
    val local = secrets.get("gemini_api_key").trim()
    if (local.isNotEmpty()) return local
    return runCatching { BuildConfig::class.java.getField("GEMINI_API_KEY").get(null)?.toString().orEmpty().trim() }.getOrDefault("")
  }

  private fun sanitizeVoice(raw: String): String {
    val candidate = raw.trim()
    return if (candidate in SUPPORTED_VOICES) candidate else DEFAULT_VOICE
  }

  private fun userSafeHttpError(code: Int): String = when (code) {
    400 -> "Configuração de voz recusada pelo Gemini (HTTP 400)."
    401, 403 -> "A chave Gemini não autorizou a geração de voz (HTTP $code)."
    404 -> "Modelo de voz Gemini indisponível (HTTP 404)."
    429 -> "Limite temporário da voz Gemini atingido (HTTP 429)."
    500, 502, 503, 504 -> "Serviço de voz Gemini temporariamente indisponível (HTTP $code)."
    else -> "Falha na voz Gemini (HTTP $code)."
  }

  private fun rateFromMime(mime: String): Int = Regex("rate=(\\d+)", RegexOption.IGNORE_CASE)
    .find(mime)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24000

  private fun pcmToWav(pcm: ByteArray, rate: Int, channels: Int, bits: Int): ByteArray {
    val out = ByteBuffer.allocate(44 + pcm.size).order(ByteOrder.LITTLE_ENDIAN)
    out.put("RIFF".toByteArray(Charsets.US_ASCII)); out.putInt(36 + pcm.size); out.put("WAVE".toByteArray(Charsets.US_ASCII))
    out.put("fmt ".toByteArray(Charsets.US_ASCII)); out.putInt(16); out.putShort(1.toShort()); out.putShort(channels.toShort()); out.putInt(rate)
    out.putInt(rate * channels * bits / 8); out.putShort((channels * bits / 8).toShort()); out.putShort(bits.toShort())
    out.put("data".toByteArray(Charsets.US_ASCII)); out.putInt(pcm.size); out.put(pcm)
    return out.array()
  }

  private data class GeneratedAudio(val bytes: ByteArray, val mimeType: String)

  companion object {
    const val DEFAULT_TTS_MODEL = "gemini-3.8-flash-lite-tts"
    const val DEFAULT_VOICE = "Kore"
    private const val LEGACY_TTS_MODEL = "gemini-2.5-flash-preview-tts"
    val SUPPORTED_VOICES = listOf(
      "Zephyr", "Puck", "Charon", "Kore", "Fenrir", "Leda", "Orus", "Aoede", "Callirrhoe", "Autonoe",
      "Enceladus", "Iapetus", "Umbriel", "Algieba", "Despina", "Erinome", "Algenib", "Rasalgethi",
      "Laomedeia", "Achernar", "Alnilam", "Schedar", "Gacrux", "Pulcherrima", "Achird", "Zubenelgenubi",
      "Vindemiatrix", "Sadachbia", "Sadaltager", "Sulafat"
    )
  }
}