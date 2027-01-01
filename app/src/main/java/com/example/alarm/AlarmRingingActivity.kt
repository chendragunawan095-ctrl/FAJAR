package com.example.alarm

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.data.ActiveRingingAlarm
import com.example.data.AlarmTone
import com.example.data.AssistantVoice
import com.example.data.FajarRepository
import com.example.data.VoicePersona
import com.example.ui.screens.AlarmRingingOverlay
import com.example.ui.theme.FajarTheme
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/**
 * Full-screen alarm activity that wakes the screen and displays over the lock screen
 * or on top of other running apps using the same visual overlay shown in ALARM-IN.
 */
class AlarmRingingActivity : ComponentActivity() {

    private lateinit var alarmScheduler: AlarmScheduler
    private lateinit var voiceEngine: IndonesianVoiceEngine
    private lateinit var repository: FajarRepository

    private var activeAlarmState = mutableStateOf<ActiveRingingAlarm?>(null)
    private var speechRate: Float = 1.0f
    private var speechPitch: Float = 1.0f
    private var defaultAssistantVoice: String = AssistantVoice.NARA.key

    override fun onCreate(savedInstanceState: Bundle?) {
        configureLockScreenAndWake()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        alarmScheduler = AlarmScheduler(applicationContext)
        voiceEngine = IndonesianVoiceEngine(applicationContext)
        repository = FajarRepository(applicationContext)

        val alarm = extractAlarm(intent)
        if (alarm == null) {
            finish()
            return
        }

        lifecycleScope.launch {
            repository.observePreferences().firstOrNull()?.let { prefs ->
                speechRate = prefs.speechRate.toFloat()
                speechPitch = prefs.speechPitch.toFloat()
                defaultAssistantVoice = prefs.assistantVoice
            }
            activeAlarmState.value = alarm
            startAlarmPlayback(alarm)
        }

        setContent {
            FajarTheme {
                val ringing by activeAlarmState
                val isSpeaking by voiceEngine.isSpeaking.collectAsStateWithLifecycle()
                ringing?.let { current ->
                    AlarmRingingOverlay(
                        alarm = current,
                        isSpeaking = isSpeaking,
                        onSnooze = { snoozeAlarm(current) },
                        onDismiss = { dismissAlarm(current) },
                        onReplayGreeting = { replayGreeting(current) }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureLockScreenAndWake()
        val alarm = extractAlarm(intent) ?: return
        activeAlarmState.value = alarm
        startAlarmPlayback(alarm)
    }

    private fun configureLockScreenAndWake() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(KeyguardManager::class.java)
            keyguardManager?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
    }

    private fun startAlarmPlayback(alarm: ActiveRingingAlarm) {
        val tone = AlarmTone.fromKey(alarm.toneKey)
        val isVoiceOnlyTone = tone == AlarmTone.SUARA_AI
        if (!isVoiceOnlyTone) {
            alarmScheduler.startRingingTone(tone, alarm.fadeInEnabled)
        } else {
            alarmScheduler.stopRingingTone()
        }
        val shouldSpeak = isVoiceOnlyTone || alarm.speakGreeting
        if (shouldSpeak && alarm.greetingText.isNotBlank()) {
            speakForAlarm(alarm, fadeIn = isVoiceOnlyTone && alarm.fadeInEnabled)
        }
    }

    private fun replayGreeting(alarm: ActiveRingingAlarm) {
        speakForAlarm(alarm, fadeIn = false)
    }

    private fun speakForAlarm(alarm: ActiveRingingAlarm, fadeIn: Boolean) {
        val persona = VoicePersona.fromKey(alarm.voiceStyle)
        val voice = AssistantVoice.fromKey(
            alarm.assistantVoice.ifBlank { defaultAssistantVoice }
        )
        val text = alarm.greetingText.ifBlank { persona.presets.first() }
        val rate = (speechRate * persona.rateFactor).coerceIn(0.6f, 1.55f)
        val pitch = (speechPitch * persona.pitchFactor).coerceIn(0.65f, 1.5f)
        voiceEngine.speak(
            text = text,
            rate = rate,
            pitch = pitch,
            persona = persona,
            assistantVoice = voice,
            fadeInEnabled = fadeIn
        )
    }

    private fun snoozeAlarm(alarm: ActiveRingingAlarm) {
        if (alarm.snoozeUsedCount >= alarm.maxSnoozeCount) {
            Toast.makeText(
                this,
                "Batas snooze sudah habis. Selesaikan misi untuk mematikan alarm.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        val snoozeMinutes = AlarmConstants.snoozeMinutesForAttempt(alarm.snoozeUsedCount)
        stopAudioAndCancelNotification(alarm.alarmId)
        alarmScheduler.scheduleSnooze(
            alarmId = alarm.alarmId,
            label = alarm.label,
            hour = alarm.hour,
            minute = alarm.minute,
            speakGreeting = alarm.speakGreeting,
            greetingText = alarm.greetingText,
            toneKey = alarm.toneKey,
            voiceStyle = alarm.voiceStyle,
            challengeType = alarm.challengeType,
            maxSnoozeCount = alarm.maxSnoozeCount,
            fadeInEnabled = alarm.fadeInEnabled,
            snoozeUsedCount = alarm.snoozeUsedCount,
            snoozeMinutes = snoozeMinutes,
            assistantVoice = alarm.assistantVoice
        )
        Toast.makeText(this, "Alarm ditunda $snoozeMinutes menit.", Toast.LENGTH_SHORT).show()
        finishAndRemoveTaskSafely()
    }

    private fun dismissAlarm(alarm: ActiveRingingAlarm) {
        stopAudioAndCancelNotification(alarm.alarmId)
        Toast.makeText(this, "Selamat beraktivitas hari ini!", Toast.LENGTH_SHORT).show()
        finishAndRemoveTaskSafely()
    }

    private fun stopAudioAndCancelNotification(alarmId: String) {
        alarmScheduler.stopRingingTone()
        voiceEngine.stop()
        val nm = getSystemService(NotificationManager::class.java)
        nm?.cancel(AlarmConstants.notificationIdFor(alarmId))
    }

    private fun finishAndRemoveTaskSafely() {
        finishAndRemoveTask()
    }

    override fun onDestroy() {
        if (::alarmScheduler.isInitialized) {
            alarmScheduler.stopRingingTone()
        }
        if (::voiceEngine.isInitialized) {
            voiceEngine.shutdown()
        }
        super.onDestroy()
    }

    companion object {
        fun buildIntent(context: Context, intent: Intent): Intent {
            return Intent(context, AlarmRingingActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
                putExtra(AlarmConstants.EXTRA_ALARM_ID, intent.getStringExtra(AlarmConstants.EXTRA_ALARM_ID).orEmpty())
                putExtra(AlarmConstants.EXTRA_ALARM_LABEL, intent.getStringExtra(AlarmConstants.EXTRA_ALARM_LABEL) ?: "ALARM-IN")
                putExtra(AlarmConstants.EXTRA_ALARM_HOUR, intent.getIntExtra(AlarmConstants.EXTRA_ALARM_HOUR, 6))
                putExtra(AlarmConstants.EXTRA_ALARM_MINUTE, intent.getIntExtra(AlarmConstants.EXTRA_ALARM_MINUTE, 0))
                putExtra(AlarmConstants.EXTRA_ALARM_SPEAK, intent.getBooleanExtra(AlarmConstants.EXTRA_ALARM_SPEAK, true))
                putExtra(AlarmConstants.EXTRA_ALARM_GREETING, intent.getStringExtra(AlarmConstants.EXTRA_ALARM_GREETING).orEmpty())
                putExtra(AlarmConstants.EXTRA_ALARM_TONE, intent.getStringExtra(AlarmConstants.EXTRA_ALARM_TONE) ?: "fajar_lembut")
                putExtra(AlarmConstants.EXTRA_ALARM_VOICE_STYLE, intent.getStringExtra(AlarmConstants.EXTRA_ALARM_VOICE_STYLE) ?: "lembut")
                putExtra(AlarmConstants.EXTRA_ALARM_CHALLENGE, intent.getStringExtra(AlarmConstants.EXTRA_ALARM_CHALLENGE) ?: "none")
                putExtra(AlarmConstants.EXTRA_ALARM_MAX_SNOOZE, intent.getIntExtra(AlarmConstants.EXTRA_ALARM_MAX_SNOOZE, 3))
                putExtra(AlarmConstants.EXTRA_ALARM_FADE_IN, intent.getBooleanExtra(AlarmConstants.EXTRA_ALARM_FADE_IN, true))
                putExtra(AlarmConstants.EXTRA_ALARM_SNOOZE_USED, intent.getIntExtra(AlarmConstants.EXTRA_ALARM_SNOOZE_USED, 0))
                putExtra(AlarmConstants.EXTRA_ALARM_ASSISTANT_VOICE, intent.getStringExtra(AlarmConstants.EXTRA_ALARM_ASSISTANT_VOICE).orEmpty())
            }
        }

        private fun extractAlarm(intent: Intent?): ActiveRingingAlarm? {
            if (intent == null || !intent.hasExtra(AlarmConstants.EXTRA_ALARM_HOUR)) return null
            return ActiveRingingAlarm(
                alarmId = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_ID).orEmpty(),
                label = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_LABEL) ?: "ALARM-IN",
                hour = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_HOUR, 6),
                minute = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_MINUTE, 0),
                speakGreeting = intent.getBooleanExtra(AlarmConstants.EXTRA_ALARM_SPEAK, true),
                greetingText = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_GREETING).orEmpty(),
                toneKey = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_TONE) ?: "fajar_lembut",
                voiceStyle = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_VOICE_STYLE) ?: "lembut",
                challengeType = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_CHALLENGE) ?: "none",
                maxSnoozeCount = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_MAX_SNOOZE, 3),
                fadeInEnabled = intent.getBooleanExtra(AlarmConstants.EXTRA_ALARM_FADE_IN, true),
                snoozeUsedCount = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_SNOOZE_USED, 0),
                assistantVoice = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_ASSISTANT_VOICE).orEmpty()
            )
        }
    }
}
