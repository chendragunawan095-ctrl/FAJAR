package com.example.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.util.Log
import com.example.data.AlarmTone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TAG = "AlarmRingPlayer"

class AlarmRingPlayer(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var fadeJob: Job? = null

    fun start(tone: AlarmTone, fadeInEnabled: Boolean) {
        stop()
        if (tone == AlarmTone.SUARA_AI) {
            return
        }
        val type = when (tone) {
            AlarmTone.NADA_KLASIK -> RingtoneManager.TYPE_ALARM
            AlarmTone.FAJAR_LEMBUT, AlarmTone.MELODI_SENJA -> RingtoneManager.TYPE_NOTIFICATION
            AlarmTone.EMBUN_PAGI, AlarmTone.KICAU_ALAM -> RingtoneManager.TYPE_RINGTONE
            AlarmTone.SUARA_AI -> return
        }
        val uri = RingtoneManager.getDefaultUri(type)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return

        try {
            val initialVolume = if (fadeInEnabled) 0.15f else 1.0f
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(context, uri)
                isLooping = true
                setVolume(initialVolume, initialVolume)
                prepare()
                start()
            }
            mediaPlayer = player

            if (fadeInEnabled) {
                fadeJob = scope.launch {
                    val steps = 30
                    val stepDelayMs = 500L // 15 seconds total ramp
                    for (step in 1..steps) {
                        delay(stepDelayMs)
                        val targetVol = (0.15f + (0.85f * step / steps)).coerceIn(0.15f, 1.0f)
                        try {
                            mediaPlayer?.setVolume(targetVol, targetVol)
                        } catch (_: IllegalStateException) {
                            break
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to start looping MediaPlayer for alarm", e)
            stop()
        }
    }

    fun stop() {
        fadeJob?.cancel()
        fadeJob = null
        val player = mediaPlayer
        mediaPlayer = null
        if (player != null) {
            try {
                if (player.isPlaying) player.stop()
            } catch (_: Exception) {
            }
            try {
                player.reset()
                player.release()
            } catch (_: Exception) {
            }
        }
    }
}
