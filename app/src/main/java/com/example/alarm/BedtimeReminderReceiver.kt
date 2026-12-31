package com.example.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

class BedtimeReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val alarmLabel = intent?.getStringExtra(AlarmConstants.EXTRA_BEDTIME_ALARM_LABEL)
            .orEmpty()
            .ifBlank { "Alarm Pagi" }
        val alarmTime = intent?.getStringExtra(AlarmConstants.EXTRA_BEDTIME_ALARM_TIME)
            .orEmpty()
            .ifBlank { "06:00" }
        val targetHours = intent?.getIntExtra(AlarmConstants.EXTRA_BEDTIME_TARGET_HOURS, 8) ?: 8

        AlarmScheduler(context).ensureNotificationChannel()

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            AlarmConstants.BEDTIME_REQUEST_CODE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, AlarmConstants.BEDTIME_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Waktunya Bersiap Tidur")
            .setContentText("Tidur sekarang agar cukup $targetHours jam sebelum $alarmLabel ($alarmTime).")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Redupkan layar dan mulai istirahat sekarang agar Anda mendapat sekitar $targetHours jam tidur sebelum alarm $alarmLabel pukul $alarmTime."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        context.getSystemService(NotificationManager::class.java)
            ?.notify(AlarmConstants.BEDTIME_NOTIFICATION_ID, notification)
    }
}
