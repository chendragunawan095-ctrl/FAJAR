package com.example.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.data.VoicePersona
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "IndonesianVoiceEngine"
private const val GEMINI_TTS_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

enum class VoiceEngineStatus {
    INITIALIZING,
    READY_NEURAL_AND_LOCAL,
    READY_INDONESIAN,
    READY_FALLBACK,
    UNAVAILABLE
}

class IndonesianVoiceEngine(context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var pendingSpeech: Triple<String, Float, Float>? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(6, TimeUnit.SECONDS)
        .build()

    private val neuralPlaying = AtomicBoolean(false)
    private var neuralJob: Job? = null
    @Volatile private var activeAudioTrack: AudioTrack? = null

    private val _status = MutableStateFlow(VoiceEngineStatus.INITIALIZING)
    val status: StateFlow<VoiceEngineStatus> = _status.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val hasApiKey: Boolean
        get() = BuildConfig.GEMINI_API_KEY.trim().isNotEmpty()

    override fun onInit(initStatus: Int) {
        val engine = tts ?: return
        if (initStatus != TextToSpeech.SUCCESS) {
            Log.e(TAG, "TextToSpeech initialization failed with status=$initStatus")
            _status.value = if (hasApiKey) VoiceEngineStatus.READY_NEURAL_AND_LOCAL else VoiceEngineStatus.UNAVAILABLE
            return
        }

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
            }

            override fun onDone(utteranceId: String?) {
                if (!neuralPlaying.get()) _isSpeaking.value = false
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (!neuralPlaying.get()) _isSpeaking.value = false
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                Log.w(TAG, "TTS utterance error code=$errorCode")
                if (!neuralPlaying.get()) _isSpeaking.value = false
            }
        })

        val indonesian = Locale.forLanguageTag("id-ID")
        val langResult = engine.setLanguage(indonesian)
        val bestFemaleVoice = selectBestIndonesianFemaleVoice(engine)
        if (bestFemaleVoice != null) {
            runCatching { engine.voice = bestFemaleVoice }
            Log.d(TAG, "Selected Indonesian voice: ${bestFemaleVoice.name} (quality=${bestFemaleVoice.quality})")
        }

        _status.value = when {
            hasApiKey -> VoiceEngineStatus.READY_NEURAL_AND_LOCAL
            langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED -> {
                Log.w(TAG, "Indonesian TTS voice not installed; using device default locale")
                VoiceEngineStatus.READY_FALLBACK
            }
            else -> VoiceEngineStatus.READY_INDONESIAN
        }

        pendingSpeech?.let { (text, rate, pitch) ->
            pendingSpeech = null
            speakWithLocalTts(text, rate, pitch)
        }
    }

    private fun selectBestIndonesianFemaleVoice(engine: TextToSpeech): Voice? {
        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
        val idVoices = voices.filter { v ->
            val lang = v.locale?.language?.lowercase(Locale.ROOT).orEmpty()
            lang == "id" || lang == "in"
        }
        if (idVoices.isEmpty()) return null
        return idVoices.maxByOrNull { v ->
            val name = v.name.lowercase(Locale.ROOT)
            val femaleHint = if (
                name.contains("female") ||
                name.contains("idd") ||
                name.contains("id-id-x-idc") ||
                name.contains("id-id-x-ide") ||
                name.contains("id-id-x-dfz") ||
                name.contains("wavenet-a") ||
                name.contains("wavenet-d") ||
                name.contains("neural2-a") ||
                name.contains("gadis")
            ) 500 else 0
            val neuralHint = if (name.contains("neural") || name.contains("wavenet") || name.contains("network")) 200 else 0
            v.quality + femaleHint + neuralHint
        }
    }

    /**
     * Speaks with natural human-like neural female voice via Gemini TTS when API key is configured
     * and device is online, automatically falling back to the best local Indonesian female TTS voice.
     */
    fun speak(
        text: String,
        rate: Float = 0.95f,
        pitch: Float = 1.0f,
        persona: VoicePersona = VoicePersona.LEMBUT
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        stop()

        val apiKey = BuildConfig.GEMINI_API_KEY.trim()
        if (apiKey.isEmpty()) {
            speakWithLocalTts(clean, rate, pitch)
            return
        }

        val voiceName = when (persona) {
            VoicePersona.LEMBUT -> "Aoede" // Warm, soft, natural female voice
            VoicePersona.TEGAS -> "Kore"   // Clear, firm, composed female voice
            VoicePersona.LUCU -> "Leda"    // Bright, cheerful, lively female voice
            VoicePersona.ABSURD -> "Leda"
        }
        val styleCue = when (persona) {
            VoicePersona.LEMBUT -> "Ucapkan seperti wanita Indonesia asli yang hangat, lembut, tenang, dengan jeda napas alami dan bukan suara robot:"
            VoicePersona.TEGAS -> "Ucapkan seperti wanita Indonesia asli yang tegas, akrab, jelas, bersemangat membangunkan, dengan intonasi manusia nyata:"
            VoicePersona.LUCU -> "Ucapkan seperti wanita Indonesia asli yang ceria, santai, hangat, agak jahil dan terdengar natural seperti teman dekat:"
            VoicePersona.ABSURD -> "Ucapkan seperti wanita Indonesia asli yang ekspresif, spontan, kocak dan sangat natural seperti sedang bercanda:"
        }

        neuralPlaying.set(true)
        _isSpeaking.value = true
        neuralJob = scope.launch {
            val pcmResult = requestNeuralPcmAudio(
                apiKey = apiKey,
                voiceName = voiceName,
                prompt = "$styleCue\n\"$clean\""
            )
            if (!neuralPlaying.get()) return@launch
            if (pcmResult != null && pcmResult.first.isNotEmpty()) {
                playPcmAudio(pcmResult.first, pcmResult.second)
            } else {
                neuralPlaying.set(false)
                speakWithLocalTts(clean, rate, pitch)
            }
        }
    }

    private fun requestNeuralPcmAudio(
        apiKey: String,
        voiceName: String,
        prompt: String
    ): Pair<ByteArray, Int>? {
        val models = listOf("gemini-2.5-flash-preview-tts")
        for (model in models) {
            try {
                val payload = JSONObject()
                    .put(
                        "contents",
                        JSONArray().put(
                            JSONObject()
                                .put("role", "user")
                                .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                        )
                    )
                    .put(
                        "generationConfig",
                        JSONObject()
                            .put("responseModalities", JSONArray().put("AUDIO"))
                            .put(
                                "speechConfig",
                                JSONObject().put(
                                    "voiceConfig",
                                    JSONObject().put(
                                        "prebuiltVoiceConfig",
                                        JSONObject().put("voiceName", voiceName)
                                    )
                                )
                            )
                    )

                val request = Request.Builder()
                    .url("$GEMINI_TTS_BASE_URL/$model:generateContent")
                    .addHeader("x-goog-api-key", apiKey)
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        Log.w(TAG, "Neural TTS $model failed HTTP ${response.code}")
                        return@use
                    }
                    val body = response.body?.string().orEmpty()
                    val parts = JSONObject(body)
                        .optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?: return@use

                    for (i in 0 until parts.length()) {
                        val inlineData = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                        val b64 = inlineData.optString("data", "")
                        if (b64.isBlank()) continue
                        val mime = inlineData.optString("mimeType", "audio/L16;rate=24000")
                        val sampleRate = Regex("rate=(\\d+)").find(mime)
                            ?.groupValues?.getOrNull(1)?.toIntOrNull()
                            ?: 24000
                        val bytes = Base64.decode(b64, Base64.DEFAULT)
                        if (bytes.isNotEmpty()) {
                            return bytes to sampleRate
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Neural TTS $model error", e)
            }
        }
        return null
    }

    private fun playPcmAudio(pcmBytes: ByteArray, sampleRate: Int) {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: run {
            neuralPlaying.set(false)
            _isSpeaking.value = false
            return
        }

        activeAudioTrack = track
        try {
            track.play()
            var offset = 0
            val chunkSize = 4096
            while (offset < pcmBytes.size && neuralPlaying.get()) {
                val len = minOf(chunkSize, pcmBytes.size - offset)
                track.write(pcmBytes, offset, len)
                offset += len
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error playing neural audio", e)
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
            if (activeAudioTrack === track) activeAudioTrack = null
            neuralPlaying.set(false)
            _isSpeaking.value = false
        }
    }

    private fun speakWithLocalTts(clean: String, rate: Float, pitch: Float) {
        val engine = tts
        if (engine == null || _status.value == VoiceEngineStatus.INITIALIZING) {
            pendingSpeech = Triple(clean, rate, pitch)
            return
        }
        if (_status.value == VoiceEngineStatus.UNAVAILABLE) {
            Log.w(TAG, "Cannot speak: TTS engine unavailable")
            _isSpeaking.value = false
            return
        }
        engine.setSpeechRate(rate.coerceIn(0.5f, 1.8f))
        engine.setPitch(pitch.coerceIn(0.5f, 1.8f))
        val utteranceId = UUID.randomUUID().toString()
        engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stop() {
        neuralPlaying.set(false)
        neuralJob?.cancel()
        neuralJob = null
        activeAudioTrack?.let { track ->
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.stop() }
        }
        tts?.stop()
        _isSpeaking.value = false
    }

    fun shutdown() {
        stop()
        try {
            tts?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "Error shutting down TTS", e)
        } finally {
            tts = null
            _isSpeaking.value = false
        }
    }
}
