package com.example.alarm

import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.example.R

private const val TAG = "AlarmReceiver"

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        val alarmId = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_ID).orEmpty()
        val notificationId = AlarmConstants.notificationIdFor(alarmId)
        val notificationManager = context.getSystemService(NotificationManager::class.java)

        if (action == AlarmConstants.ACTION_DISMISS_ALARM) {
            notificationManager?.cancel(notificationId)
            Toast.makeText(context, "Alarm dimatikan.", Toast.LENGTH_SHORT).show()
            return
        }

        if (action == AlarmConstants.ACTION_SNOOZE_ALARM) {
            notificationManager?.cancel(notificationId)
            val usedCount = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_SNOOZE_USED, 0)
            val maxSnooze = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_MAX_SNOOZE, 3)
            if (usedCount < maxSnooze) {
                val minutes = AlarmConstants.snoozeMinutesForAttempt(usedCount)
                AlarmScheduler(context).scheduleSnooze(
                    alarmId = alarmId,
                    label = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_LABEL) ?: "ALARM-IN",
                    hour = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_HOUR, 6),
                    minute = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_MINUTE, 0),
                    speakGreeting = intent.getBooleanExtra(AlarmConstants.EXTRA_ALARM_SPEAK, true),
                    greetingText = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_GREETING).orEmpty(),
                    toneKey = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_TONE) ?: "fajar_lembut",
                    voiceStyle = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_VOICE_STYLE) ?: "lembut",
                    challengeType = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_CHALLENGE) ?: "none",
                    maxSnoozeCount = maxSnooze,
                    fadeInEnabled = intent.getBooleanExtra(AlarmConstants.EXTRA_ALARM_FADE_IN, true),
                    snoozeUsedCount = usedCount,
                    snoozeMinutes = minutes,
                    assistantVoice = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_ASSISTANT_VOICE).orEmpty()
                )
                Toast.makeText(context, "Alarm ditunda $minutes menit.", Toast.LENGTH_SHORT).show()
            }
            return
        }

        val label = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_LABEL) ?: "ALARM-IN"
        val hour = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_HOUR, 6)
        val minute = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_MINUTE, 0)
        val speakGreeting = intent.getBooleanExtra(AlarmConstants.EXTRA_ALARM_SPEAK, true)
        val greeting = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_GREETING)
            ?: "Selamat pagi, saatnya bangun dengan tenang."
        val maxSnoozeCount = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_MAX_SNOOZE, 3)
        val snoozeUsedCount = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_SNOOZE_USED, 0)

        // Hold a brief wake lock so the CPU finishes waking and launching the full-screen alarm UI.
        val powerManager = context.getSystemService(PowerManager::class.java)
        val wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "alarm_in:alarm_trigger_lock"
        )
        try {
            wakeLock?.acquire(10_000L)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to acquire wake lock", e)
        }

        AlarmScheduler(context).ensureNotificationChannel()

        val fullScreenIntent = AlarmRingingActivity.buildIntent(context, intent)
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, AlarmReceiver::class.java).apply {
            this.action = AlarmConstants.ACTION_DISMISS_ALARM
            putExtras(intent)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 200_000,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Directly pop the full-screen alarm screen over any open app when permitted
        // (Display over other apps granted, or device locked/screen off).
        val keyguardManager = context.getSystemService(KeyguardManager::class.java)
        val isScreenOff = powerManager?.isInteractive == false
        val isLocked = keyguardManager?.isKeyguardLocked == true
        val canOverlay = AlarmPermissionHelper.canDrawOverlays(context)
        val shouldLaunchDirectly = canOverlay || isScreenOff || isLocked

        val formattedTime = "%02d:%02d".format(hour, minute)
        val builder = NotificationCompat.Builder(context, AlarmConstants.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("$formattedTime · $label")
            .setContentText(if (speakGreeting) greeting else "Ketuk untuk mematikan atau menunda alarm.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(shouldLaunchDirectly)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .addAction(0, "Matikan", dismissPendingIntent)

        val remainingSnooze = (maxSnoozeCount - snoozeUsedCount).coerceAtLeast(0)
        if (remainingSnooze > 0) {
            val snoozeMinutes = AlarmConstants.snoozeMinutesForAttempt(snoozeUsedCount)
            val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
                this.action = AlarmConstants.ACTION_SNOOZE_ALARM
                putExtras(intent)
            }
            val snoozePendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId + 400_000,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Tunda ${snoozeMinutes}m", snoozePendingIntent)
        }

        notificationManager?.notify(notificationId, builder.build())

        if (shouldLaunchDirectly) {
            try {
                context.startActivity(fullScreenIntent)
            } catch (e: Exception) {
                Log.w(TAG, "Direct startActivity blocked; relying on fullScreenIntent notification", e)
            }
        }
    }
}
