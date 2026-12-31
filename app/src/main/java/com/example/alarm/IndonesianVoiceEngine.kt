package com.example.alarm

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "IndonesianVoiceEngine"

enum class VoiceEngineStatus {
    INITIALIZING,
    READY_INDONESIAN,
    READY_FALLBACK,
    UNAVAILABLE
}

class IndonesianVoiceEngine(context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var pendingSpeech: Triple<String, Float, Float>? = null

    private val _status = MutableStateFlow(VoiceEngineStatus.INITIALIZING)
    val status: StateFlow<VoiceEngineStatus> = _status.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    override fun onInit(initStatus: Int) {
        val engine = tts ?: return
        if (initStatus != TextToSpeech.SUCCESS) {
            Log.e(TAG, "TextToSpeech initialization failed with status=$initStatus")
            _status.value = VoiceEngineStatus.UNAVAILABLE
            return
        }

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
            }

            override fun onDone(utteranceId: String?) {
                _isSpeaking.value = false
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _isSpeaking.value = false
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                Log.w(TAG, "TTS utterance error code=$errorCode")
                _isSpeaking.value = false
            }
        })

        val indonesian = Locale.forLanguageTag("id-ID")
        val langResult = engine.setLanguage(indonesian)
        _status.value = when (langResult) {
            TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED -> {
                Log.w(TAG, "Indonesian TTS voice not installed; using device default locale")
                VoiceEngineStatus.READY_FALLBACK
            }
            else -> VoiceEngineStatus.READY_INDONESIAN
        }

        pendingSpeech?.let { (text, rate, pitch) ->
            pendingSpeech = null
            speak(text, rate, pitch)
        }
    }

    fun speak(text: String, rate: Float = 0.95f, pitch: Float = 1.0f) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val engine = tts
        if (engine == null || _status.value == VoiceEngineStatus.INITIALIZING) {
            pendingSpeech = Triple(clean, rate, pitch)
            return
        }
        if (_status.value == VoiceEngineStatus.UNAVAILABLE) {
            Log.w(TAG, "Cannot speak: TTS engine unavailable")
            return
        }
        engine.setSpeechRate(rate.coerceIn(0.5f, 1.8f))
        engine.setPitch(pitch.coerceIn(0.5f, 1.8f))
        val utteranceId = UUID.randomUUID().toString()
        engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stop() {
        tts?.stop()
        _isSpeaking.value = false
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "Error shutting down TTS", e)
        } finally {
            tts = null
            _isSpeaking.value = false
        }
    }
}
