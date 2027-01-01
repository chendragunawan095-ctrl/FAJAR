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
import com.example.data.AssistantVoice
import com.example.data.VoicePersona
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

private const val TAG = "IndonesianVoiceEngine"
private const val GEMINI_TTS_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
private const val MAX_CACHED_CLIPS = 30
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

enum class VoiceEngineStatus {
    INITIALIZING,
    READY_NEURAL_AND_LOCAL,
    READY_INDONESIAN,
    READY_FALLBACK,
    UNAVAILABLE
}

class IndonesianVoiceEngine(context: Context) : TextToSpeech.OnInitListener {

    private val appContext: Context = context.applicationContext
    private val cacheDir: File = File(appContext.filesDir, "voice_cache").apply { mkdirs() }

    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    private var pendingSpeech: Triple<String, Float, Float>? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(6, TimeUnit.SECONDS)
        .build()

    private val neuralPlaying = AtomicBoolean(false)
    private var neuralJob: Job? = null
    private var prefetchJob: Job? = null
    @Volatile private var activeAudioTrack: AudioTrack? = null

    private val _status = MutableStateFlow(VoiceEngineStatus.INITIALIZING)
    val status: StateFlow<VoiceEngineStatus> = _status.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isCaching = MutableStateFlow(false)
    val isCaching: StateFlow<Boolean> = _isCaching.asStateFlow()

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

    private fun buildCacheFile(text: String, persona: VoicePersona, assistantVoice: AssistantVoice): File {
        val rawKey = "${assistantVoice.geminiVoiceName}|${assistantVoice.key}|${persona.key}|${text.trim()}"
        val digest = MessageDigest.getInstance("SHA-256").digest(rawKey.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(24)
        return File(cacheDir, "v2_$hex.pcm")
    }

    private fun readCachedPcm(file: File): Pair<ByteArray, Int>? {
        return try {
            if (!file.exists() || file.length() <= 8L) return null
            val all = file.readBytes()
            val sampleRate = ByteBuffer.wrap(all, 0, 4).int
            if (sampleRate !in 8000..48000) return null
            val pcm = all.copyOfRange(4, all.size)
            file.setLastModified(System.currentTimeMillis())
            pcm to sampleRate
        } catch (e: Exception) {
            Log.w(TAG, "Failed reading cached voice clip", e)
            null
        }
    }

    private fun writeCachedPcm(file: File, pcmBytes: ByteArray, sampleRate: Int) {
        try {
            val out = ByteArrayOutputStream(pcmBytes.size + 4)
            out.write(ByteBuffer.allocate(4).putInt(sampleRate).array())
            out.write(pcmBytes)
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeBytes(out.toByteArray())
            tmp.renameTo(file)
            pruneCacheIfNeeded()
        } catch (e: Exception) {
            Log.w(TAG, "Failed writing cached voice clip", e)
        }
    }

    private fun pruneCacheIfNeeded() {
        val files = cacheDir.listFiles { f -> f.isFile && f.name.endsWith(".pcm") } ?: return
        if (files.size <= MAX_CACHED_CLIPS) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_CACHED_CLIPS)
            .forEach { runCatching { it.delete() } }
    }

    private fun buildSpeechPrompt(text: String, persona: VoicePersona, assistantVoice: AssistantVoice): String {
        val moodNuance = when (persona) {
            VoicePersona.LEMBUT -> "Gentle, warm, calm tone."
            VoicePersona.TEGAS -> "Energetic, clear, firm wake-up tone."
            VoicePersona.LUCU -> "Cheerful, warm, lightly playful tone."
            VoicePersona.ABSURD -> "Expressive, lively, dramatic tone."
        }
        return buildString {
            append("[Audio Profile]\n")
            append(assistantVoice.stylePrompt).append('\n')
            append("Mood: ").append(moodNuance).append("\n\n")
            append("[Director's Notes]\n")
            append("Read ONLY the exact Indonesian text inside [Transcript] word for word, verbatim.\n")
            append("Do NOT add, remove, translate, summarize, paraphrase, or improvise any words.\n")
            append("Do NOT speak any instructions, labels, or introductory/closing remarks.\n\n")
            append("[Transcript]\n")
            append(text.trim())
        }
    }

    fun isClipCached(text: String, persona: VoicePersona, assistantVoice: AssistantVoice): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val file = buildCacheFile(clean, persona, assistantVoice)
        return file.exists() && file.length() > 8L
    }

    /**
     * Pre-generates and stores the natural female AI voice clip on disk so custom typed alarm
     * ringtones play immediately when the alarm rings, even without internet access.
     */
    fun prefetch(
        text: String,
        persona: VoicePersona = VoicePersona.LEMBUT,
        assistantVoice: AssistantVoice = AssistantVoice.NARA,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) {
            onComplete?.invoke(false)
            return
        }
        val apiKey = BuildConfig.GEMINI_API_KEY.trim()
        if (apiKey.isEmpty()) {
            onComplete?.invoke(false)
            return
        }
        val cacheFile = buildCacheFile(clean, persona, assistantVoice)
        if (cacheFile.exists() && cacheFile.length() > 8L) {
            onComplete?.invoke(true)
            return
        }

        prefetchJob?.cancel()
        _isCaching.value = true
        prefetchJob = scope.launch {
            var success = false
            try {
                val prompt = buildSpeechPrompt(clean, persona, assistantVoice)
                val result = requestNeuralPcmAudio(apiKey, assistantVoice.geminiVoiceName, prompt)
                if (result != null && result.first.isNotEmpty()) {
                    writeCachedPcm(cacheFile, result.first, result.second)
                    success = true
                }
            } catch (_: CancellationException) {
                return@launch
            } catch (e: Exception) {
                Log.w(TAG, "Prefetch neural voice failed", e)
            } finally {
                _isCaching.value = false
                onComplete?.invoke(success)
            }
        }
    }

    /**
     * Speaks with natural human-like neural female voice via Gemini TTS when API key is configured
     * and device is online (playing instantly from disk cache when available), automatically falling
     * back to the best local Indonesian female TTS voice.
     */
    fun speak(
        text: String,
        rate: Float = 0.95f,
        pitch: Float = 1.0f,
        persona: VoicePersona = VoicePersona.LEMBUT,
        assistantVoice: AssistantVoice = AssistantVoice.NARA,
        fadeInEnabled: Boolean = false
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        stop()

        val localRate = (rate * assistantVoice.localRateFactor).coerceIn(0.6f, 1.55f)
        val localPitch = (pitch * assistantVoice.localPitchFactor).coerceIn(0.7f, 1.45f)

        val cacheFile = buildCacheFile(clean, persona, assistantVoice)
        val cached = readCachedPcm(cacheFile)
        if (cached != null) {
            neuralPlaying.set(true)
            _isSpeaking.value = true
            neuralJob = scope.launch {
                playPcmAudio(cached.first, cached.second, fadeInEnabled)
            }
            return
        }

        val apiKey = BuildConfig.GEMINI_API_KEY.trim()
        if (apiKey.isEmpty()) {
            speakWithLocalTts(clean, localRate, localPitch)
            return
        }

        val prompt = buildSpeechPrompt(clean, persona, assistantVoice)
        neuralPlaying.set(true)
        _isSpeaking.value = true
        neuralJob = scope.launch {
            val pcmResult = requestNeuralPcmAudio(
                apiKey = apiKey,
                voiceName = assistantVoice.geminiVoiceName,
                prompt = prompt
            )
            if (!neuralPlaying.get()) return@launch
            if (pcmResult != null && pcmResult.first.isNotEmpty()) {
                writeCachedPcm(cacheFile, pcmResult.first, pcmResult.second)
                playPcmAudio(pcmResult.first, pcmResult.second, fadeInEnabled)
            } else {
                neuralPlaying.set(false)
                speakWithLocalTts(clean, localRate, localPitch)
            }
        }
    }

    private suspend fun requestNeuralPcmAudio(
        apiKey: String,
        voiceName: String,
        prompt: String
    ): Pair<ByteArray, Int>? {
        val model = "gemini-2.5-flash-preview-tts"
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

        val body = executeCancellableString(request) ?: return null
        return try {
            val parts = JSONObject(body)
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: return null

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
            null
        } catch (e: Exception) {
            Log.w(TAG, "Failed parsing neural TTS response", e)
            null
        }
    }

    private suspend fun executeCancellableString(request: Request): String? =
        suspendCancellableCoroutine { cont ->
            val call = httpClient.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    Log.w(TAG, "Neural TTS network error: ${e.message}")
                    if (cont.isActive) cont.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (!res.isSuccessful) {
                            Log.w(TAG, "Neural TTS failed HTTP ${res.code}")
                            if (cont.isActive) cont.resume(null)
                            return
                        }
                        val text = try {
                            res.body?.string()
                        } catch (e: IOException) {
                            Log.w(TAG, "Neural TTS body read error: ${e.message}")
                            null
                        }
                        if (cont.isActive) cont.resume(text)
                    }
                }
            })
        }

    private fun playPcmAudio(pcmBytes: ByteArray, sampleRate: Int, fadeInEnabled: Boolean) {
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
            if (fadeInEnabled) {
                runCatching { track.setVolume(0.35f) }
            }
            track.play()
            var offset = 0
            val chunkSize = 4096
            val rampBytes = (sampleRate * 2 * 3).coerceAtMost(pcmBytes.size).coerceAtLeast(1)
            while (offset < pcmBytes.size && neuralPlaying.get()) {
                if (fadeInEnabled && offset < rampBytes) {
                    val vol = (0.35f + 0.65f * offset / rampBytes).coerceIn(0.35f, 1.0f)
                    runCatching { track.setVolume(vol) }
                }
                val len = minOf(chunkSize, pcmBytes.size - offset)
                track.write(pcmBytes, offset, len)
                offset += len
            }
            if (fadeInEnabled) {
                runCatching { track.setVolume(1.0f) }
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
        prefetchJob?.cancel()
        prefetchJob = null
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
