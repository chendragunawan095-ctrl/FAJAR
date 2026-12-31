package com.example.alarm

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.data.AmbientSound
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

data class AmbientSoundState(
    val isPlaying: Boolean = false,
    val sound: AmbientSound = AmbientSound.RAIN,
    val selectedMinutes: Int = 30,
    val remainingSeconds: Int = 0,
    val volume: Float = 0.65f
)

class AmbientSoundEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val isRunning = AtomicBoolean(false)
    @Volatile private var currentVolume = 0.65f
    @Volatile private var fadeGain = 1.0f

    private var audioJob: Job? = null
    private var timerJob: Job? = null

    private val _state = MutableStateFlow(AmbientSoundState())
    val state: StateFlow<AmbientSoundState> = _state.asStateFlow()

    fun selectSound(sound: AmbientSound) {
        val current = _state.value
        _state.value = current.copy(sound = sound)
        if (current.isPlaying) {
            start(sound, current.selectedMinutes, current.volume)
        }
    }

    fun selectDurationMinutes(minutes: Int) {
        val safe = minutes.coerceIn(5, 180)
        val current = _state.value
        _state.value = current.copy(
            selectedMinutes = safe,
            remainingSeconds = if (current.isPlaying) safe * 60 else current.remainingSeconds
        )
    }

    fun setVolume(volume: Float) {
        val safe = volume.coerceIn(0.05f, 1.0f)
        currentVolume = safe
        _state.value = _state.value.copy(volume = safe)
    }

    fun start(
        sound: AmbientSound = _state.value.sound,
        durationMinutes: Int = _state.value.selectedMinutes,
        volume: Float = _state.value.volume
    ) {
        stop()
        val safeMinutes = durationMinutes.coerceIn(5, 180)
        val safeVol = volume.coerceIn(0.05f, 1.0f)
        currentVolume = safeVol
        fadeGain = 1.0f
        isRunning.set(true)

        _state.value = AmbientSoundState(
            isPlaying = true,
            sound = sound,
            selectedMinutes = safeMinutes,
            remainingSeconds = safeMinutes * 60,
            volume = safeVol
        )

        audioJob = scope.launch {
            streamSynthesizedAudio(sound)
        }

        timerJob = scope.launch {
            var remaining = safeMinutes * 60
            while (remaining > 0 && isRunning.get()) {
                delay(1_000L)
                remaining -= 1
                fadeGain = if (remaining <= 5) {
                    (remaining / 5f).coerceIn(0.0f, 1.0f)
                } else {
                    1.0f
                }
                _state.value = _state.value.copy(remainingSeconds = remaining)
            }
            if (isRunning.get()) {
                stop()
            }
        }
    }

    fun stop() {
        isRunning.set(false)
        timerJob?.cancel()
        timerJob = null
        audioJob?.cancel()
        audioJob = null
        fadeGain = 1.0f
        _state.value = _state.value.copy(isPlaying = false, remainingSeconds = 0)
    }

    private fun streamSynthesizedAudio(sound: AmbientSound) {
        val sampleRate = 22050
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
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
        }.getOrNull() ?: return

        val chunk = ShortArray(1024)
        var brown = 0.0
        var lp1 = 0.0
        var lp2 = 0.0
        var sampleIndex = 0L

        try {
            track.play()
            while (isRunning.get()) {
                val gain = (currentVolume * fadeGain).coerceIn(0f, 1f)
                for (i in chunk.indices) {
                    val white = Random.nextDouble(-1.0, 1.0)
                    val sample = when (sound) {
                        AmbientSound.BROWN_NOISE -> {
                            brown = (brown + 0.025 * white) / 1.025
                            brown * 2.8
                        }

                        AmbientSound.RAIN -> {
                            lp1 = lp1 * 0.78 + white * 0.22
                            val softDrop = if (Random.nextInt(420) == 0) white * 0.65 else 0.0
                            (lp1 * 0.95 + softDrop) * 1.15
                        }

                        AmbientSound.OCEAN -> {
                            lp1 = lp1 * 0.92 + white * 0.08
                            lp2 = lp2 * 0.97 + lp1 * 0.03
                            val t = sampleIndex.toDouble() / sampleRate.toDouble()
                            val wave = 0.35 + 0.65 * ((sin(2.0 * PI * 0.11 * t) + 1.0) * 0.5)
                            lp2 * 2.9 * wave + lp1 * 0.28 * wave
                        }
                    }
                    sampleIndex += 1
                    val clamped = (sample * gain).coerceIn(-0.98, 0.98)
                    chunk[i] = (clamped * Short.MAX_VALUE).toInt().toShort()
                }
                track.write(chunk, 0, chunk.size)
            }
        } catch (_: Exception) {
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }
}
