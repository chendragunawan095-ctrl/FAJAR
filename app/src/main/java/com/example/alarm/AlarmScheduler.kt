package com.example.alarm

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.util.Log
import com.example.MainActivity
import com.example.R
import com.example.data.AlarmRecord
import com.example.data.AlarmTone
import java.util.Calendar

private const val TAG = "AlarmScheduler"

object AlarmConstants {
    const val CHANNEL_ID = "fajar_alarm_channel"
    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_ALARM_LABEL = "extra_alarm_label"
    const val EXTRA_ALARM_HOUR = "extra_alarm_hour"
    const val EXTRA_ALARM_MINUTE = "extra_alarm_minute"
    const val EXTRA_ALARM_SPEAK = "extra_alarm_speak"
    const val EXTRA_ALARM_GREETING = "extra_alarm_greeting"
    const val EXTRA_ALARM_TONE = "extra_alarm_tone"
    const val EXTRA_ALARM_VOICE_STYLE = "extra_alarm_voice_style"
    const val ACTION_ALARM_TRIGGER = "com.example.ACTION_FAJAR_ALARM_TRIGGER"
}

class AlarmScheduler(private val context: Context) {

    private val alarmManager: AlarmManager? =
        context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    private var previewRingtone: Ringtone? = null

    fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val existing = manager.getNotificationChannel(AlarmConstants.CHANNEL_ID)
            if (existing != null) return
            val channel = NotificationChannel(
                AlarmConstants.CHANNEL_ID,
                context.getString(R.string.notification_channel_alarm),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_alarm_desc)
                enableVibration(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun canScheduleExactAlarms(): Boolean {
        val manager = alarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun nextTriggerMillis(hour: Int, minute: Int, repeatDays: List<Int>): Long {
        val now = Calendar.getInstance()
        val candidate = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (repeatDays.isEmpty()) {
            if (candidate.timeInMillis <= now.timeInMillis) {
                candidate.add(Calendar.DAY_OF_YEAR, 1)
            }
            return candidate.timeInMillis
        }

        val normalizedDays = repeatDays.distinct().filter { it in 1..7 }.toSet()
        for (offset in 0..7) {
            val check = (candidate.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
            }
            val isoDay = calendarDayToIso(check.get(Calendar.DAY_OF_WEEK))
            if (isoDay in normalizedDays && check.timeInMillis > now.timeInMillis) {
                return check.timeInMillis
            }
        }
        candidate.add(Calendar.DAY_OF_YEAR, 1)
        return candidate.timeInMillis
    }

    private fun calendarDayToIso(calendarDay: Int): Int = when (calendarDay) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
    }

    fun schedule(alarm: AlarmRecord) {
        val manager = alarmManager ?: return
        if (!alarm.enabled) {
            cancel(alarm.id)
            return
        }
        val triggerAt = nextTriggerMillis(alarm.hour, alarm.minute, alarm.repeatDays)
        val pendingIntent = buildBroadcastPendingIntent(alarm)
        try {
            if (canScheduleExactAlarms()) {
                val showIntent = PendingIntent.getActivity(
                    context,
                    alarm.id.hashCode(),
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val info = AlarmManager.AlarmClockInfo(triggerAt, showIntent)
                manager.setAlarmClock(info, pendingIntent)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
            Log.d(TAG, "Scheduled alarm ${alarm.label} at $triggerAt")
        } catch (se: SecurityException) {
            Log.w(TAG, "Exact alarm permission missing; falling back to inexact alarm", se)
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    fun scheduleSnooze(
        alarmId: String,
        label: String,
        hour: Int,
        minute: Int,
        speakGreeting: Boolean,
        greetingText: String,
        toneKey: String,
        voiceStyle: String = "lembut",
        snoozeMinutes: Int = 5
    ) {
        val manager = alarmManager ?: return
        val triggerAt = System.currentTimeMillis() + snoozeMinutes * 60_000L
        val record = AlarmRecord(
            id = "${alarmId}_snooze",
            label = "$label (Tunda)",
            hour = hour,
            minute = minute,
            enabled = true,
            speakGreeting = speakGreeting,
            greetingText = greetingText,
            toneKey = toneKey,
            voiceStyle = voiceStyle
        )
        val pendingIntent = buildBroadcastPendingIntent(record)
        try {
            if (canScheduleExactAlarms()) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        } catch (se: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    fun cancel(alarmId: String) {
        if (alarmId.isBlank()) return
        val manager = alarmManager ?: return
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmConstants.ACTION_ALARM_TRIGGER
        }
        val pi = PendingIntent.getBroadcast(
            context,
            alarmId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            manager.cancel(pi)
            pi.cancel()
        }
    }

    fun syncAlarms(alarms: List<AlarmRecord>) {
        alarms.forEach { alarm ->
            if (alarm.enabled) schedule(alarm) else cancel(alarm.id)
        }
    }

    private fun buildBroadcastPendingIntent(alarm: AlarmRecord): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmConstants.ACTION_ALARM_TRIGGER
            putExtra(AlarmConstants.EXTRA_ALARM_ID, alarm.id)
            putExtra(AlarmConstants.EXTRA_ALARM_LABEL, alarm.label)
            putExtra(AlarmConstants.EXTRA_ALARM_HOUR, alarm.hour)
            putExtra(AlarmConstants.EXTRA_ALARM_MINUTE, alarm.minute)
            putExtra(AlarmConstants.EXTRA_ALARM_SPEAK, alarm.speakGreeting)
            putExtra(AlarmConstants.EXTRA_ALARM_GREETING, alarm.greetingText)
            putExtra(AlarmConstants.EXTRA_ALARM_TONE, alarm.toneKey)
            putExtra(AlarmConstants.EXTRA_ALARM_VOICE_STYLE, alarm.voiceStyle)
        }
        return PendingIntent.getBroadcast(
            context,
            alarm.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun playTonePreview(tone: AlarmTone) {
        stopTonePreview()
        try {
            val type = when (tone) {
                AlarmTone.NADA_KLASIK -> RingtoneManager.TYPE_ALARM
                AlarmTone.FAJAR_LEMBUT, AlarmTone.MELODI_SENJA -> RingtoneManager.TYPE_NOTIFICATION
                AlarmTone.EMBUN_PAGI, AlarmTone.KICAU_ALAM -> RingtoneManager.TYPE_RINGTONE
            }
            val uri = RingtoneManager.getDefaultUri(type)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (uri != null) {
                val ringtone = RingtoneManager.getRingtone(context, uri)
                if (ringtone != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        ringtone.isLooping = false
                    }
                    ringtone.audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                    ringtone.play()
                    previewRingtone = ringtone
                    return
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Ringtone preview failed, falling back to chime", e)
        }
        try {
            val toneType = when (tone) {
                AlarmTone.FAJAR_LEMBUT -> ToneGenerator.TONE_PROP_BEEP2
                AlarmTone.EMBUN_PAGI -> ToneGenerator.TONE_PROP_ACK
                AlarmTone.KICAU_ALAM -> ToneGenerator.TONE_SUP_CONFIRM
                AlarmTone.MELODI_SENJA -> ToneGenerator.TONE_PROP_NACK
                AlarmTone.NADA_KLASIK -> ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD
            }
            val tg = ToneGenerator(AudioManager.STREAM_ALARM, 75)
            tg.startTone(toneType, 450)
        } catch (e: Exception) {
            Log.w(TAG, "ToneGenerator fallback failed", e)
        }
    }

    fun stopTonePreview() {
        try {
            previewRingtone?.stop()
        } catch (_: Exception) {
        } finally {
            previewRingtone = null
        }
    }

    fun formatCountdown(targetMillis: Long): String {
        val diffMin = ((targetMillis - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
        val days = diffMin / (60 * 24)
        val hours = (diffMin % (60 * 24)) / 60
        val mins = diffMin % 60
        return when {
            days > 0 -> "${days}h ${hours}j lagi"
            hours > 0 -> "${hours} jam ${mins} menit lagi"
            else -> "$mins menit lagi"
        }
    }
}
