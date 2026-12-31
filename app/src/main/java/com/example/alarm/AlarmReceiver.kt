package com.example.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val alarmId = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_ID).orEmpty()
        val label = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_LABEL) ?: "ALARM-IN"
        val hour = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_HOUR, 6)
        val minute = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_MINUTE, 0)
        val speakGreeting = intent.getBooleanExtra(AlarmConstants.EXTRA_ALARM_SPEAK, true)
        val greeting = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_GREETING)
            ?: "Selamat pagi, saatnya bangun dengan tenang."
        val toneKey = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_TONE) ?: "fajar_lembut"
        val voiceStyle = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_VOICE_STYLE) ?: "lembut"
        val challengeType = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_CHALLENGE) ?: "none"
        val maxSnoozeCount = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_MAX_SNOOZE, 3)
        val fadeInEnabled = intent.getBooleanExtra(AlarmConstants.EXTRA_ALARM_FADE_IN, true)
        val snoozeUsedCount = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_SNOOZE_USED, 0)
        val assistantVoice = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_ASSISTANT_VOICE).orEmpty()

        AlarmScheduler(context).ensureNotificationChannel()

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlarmConstants.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmConstants.EXTRA_ALARM_LABEL, label)
            putExtra(AlarmConstants.EXTRA_ALARM_HOUR, hour)
            putExtra(AlarmConstants.EXTRA_ALARM_MINUTE, minute)
            putExtra(AlarmConstants.EXTRA_ALARM_SPEAK, speakGreeting)
            putExtra(AlarmConstants.EXTRA_ALARM_GREETING, greeting)
            putExtra(AlarmConstants.EXTRA_ALARM_TONE, toneKey)
            putExtra(AlarmConstants.EXTRA_ALARM_VOICE_STYLE, voiceStyle)
            putExtra(AlarmConstants.EXTRA_ALARM_CHALLENGE, challengeType)
            putExtra(AlarmConstants.EXTRA_ALARM_MAX_SNOOZE, maxSnoozeCount)
            putExtra(AlarmConstants.EXTRA_ALARM_FADE_IN, fadeInEnabled)
            putExtra(AlarmConstants.EXTRA_ALARM_SNOOZE_USED, snoozeUsedCount)
            putExtra(AlarmConstants.EXTRA_ALARM_ASSISTANT_VOICE, assistantVoice)
        }

        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            alarmId.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val formattedTime = "%02d:%02d".format(hour, minute)
        val notification = NotificationCompat.Builder(context, AlarmConstants.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("$formattedTime · $label")
            .setContentText(if (speakGreeting) greeting else "Ketuk untuk mematikan atau menunda alarm.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .build()

        val notificationManager = context.getSystemService(NotificationManager::class.java)
        notificationManager?.notify(alarmId.hashCode().coerceAtLeast(1001), notification)
    }
}
