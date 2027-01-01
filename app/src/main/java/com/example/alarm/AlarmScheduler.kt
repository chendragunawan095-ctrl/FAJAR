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
    private const val LEGACY_CHANNEL_ID = "fajar_alarm_channel"
    const val CHANNEL_ID = "fajar_alarm_channel_v2"
    const val BEDTIME_CHANNEL_ID = "alarm_in_bedtime_channel"
    const val BEDTIME_REQUEST_CODE = 8801
    const val BEDTIME_NOTIFICATION_ID = 8802
    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_ALARM_LABEL = "extra_alarm_label"
    const val EXTRA_ALARM_HOUR = "extra_alarm_hour"
    const val EXTRA_ALARM_MINUTE = "extra_alarm_minute"
    const val EXTRA_ALARM_SPEAK = "extra_alarm_speak"
    const val EXTRA_ALARM_GREETING = "extra_alarm_greeting"
    const val EXTRA_ALARM_TONE = "extra_alarm_tone"
    const val EXTRA_ALARM_VOICE_STYLE = "extra_alarm_voice_style"
    const val EXTRA_ALARM_CHALLENGE = "extra_alarm_challenge"
    const val EXTRA_ALARM_MAX_SNOOZE = "extra_alarm_max_snooze"
    const val EXTRA_ALARM_FADE_IN = "extra_alarm_fade_in"
    const val EXTRA_ALARM_SNOOZE_USED = "extra_alarm_snooze_used"
    const val EXTRA_ALARM_ASSISTANT_VOICE = "extra_alarm_assistant_voice"
    const val EXTRA_BEDTIME_ALARM_LABEL = "extra_bedtime_alarm_label"
    const val EXTRA_BEDTIME_ALARM_TIME = "extra_bedtime_alarm_time"
    const val EXTRA_BEDTIME_TARGET_HOURS = "extra_bedtime_target_hours"
    const val ACTION_ALARM_TRIGGER = "com.example.ACTION_FAJAR_ALARM_TRIGGER"
    const val ACTION_DISMISS_ALARM = "com.example.ACTION_ALARM_IN_DISMISS"
    const val ACTION_SNOOZE_ALARM = "com.example.ACTION_ALARM_IN_SNOOZE"
    const val ACTION_BEDTIME_REMINDER = "com.example.ACTION_ALARM_IN_BEDTIME_REMINDER"

    fun notificationIdFor(alarmId: String): Int {
        val positive = (alarmId.hashCode() and 0x7fffffff) % 100_000
        return positive + 1000
    }

    fun snoozeMinutesForAttempt(usedCount: Int): Int = when (usedCount.coerceAtLeast(0)) {
        0 -> 10
        1 -> 7
        2 -> 5
        else -> 3
    }

    internal const val OLD_CHANNEL_ID = LEGACY_CHANNEL_ID
}

class AlarmScheduler(private val context: Context) {

    private val alarmManager: AlarmManager? =
        context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    private var previewRingtone: Ringtone? = null
    private val ringPlayer = AlarmRingPlayer(context.applicationContext)

    fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(AlarmConstants.OLD_CHANNEL_ID) != null) {
                manager.deleteNotificationChannel(AlarmConstants.OLD_CHANNEL_ID)
            }
            if (manager.getNotificationChannel(AlarmConstants.CHANNEL_ID) == null) {
                val alarmAudio = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val channel = NotificationChannel(
                    AlarmConstants.CHANNEL_ID,
                    context.getString(R.string.notification_channel_alarm),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notification_channel_alarm_desc)
                    enableVibration(true)
                    setBypassDnd(true)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    setSound(null, alarmAudio)
                }
                manager.createNotificationChannel(channel)
            }
            if (manager.getNotificationChannel(AlarmConstants.BEDTIME_CHANNEL_ID) == null) {
                val bedtimeChannel = NotificationChannel(
                    AlarmConstants.BEDTIME_CHANNEL_ID,
                    context.getString(R.string.notification_channel_bedtime),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = context.getString(R.string.notification_channel_bedtime_desc)
                }
                manager.createNotificationChannel(bedtimeChannel)
            }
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
        challengeType: String = "none",
        maxSnoozeCount: Int = 3,
        fadeInEnabled: Boolean = true,
        snoozeUsedCount: Int = 0,
        snoozeMinutes: Int = AlarmConstants.snoozeMinutesForAttempt(snoozeUsedCount),
        assistantVoice: String = ""
    ) {
        val manager = alarmManager ?: return
        val triggerAt = System.currentTimeMillis() + snoozeMinutes * 60_000L
        val record = AlarmRecord(
            id = "${alarmId.removeSuffix("_snooze")}_snooze",
            label = if (label.endsWith("(Tunda)")) label else "$label (Tunda)",
            hour = hour,
            minute = minute,
            enabled = true,
            speakGreeting = speakGreeting,
            greetingText = greetingText,
            toneKey = toneKey,
            voiceStyle = voiceStyle,
            challengeType = challengeType,
            maxSnoozeCount = maxSnoozeCount,
            fadeInEnabled = fadeInEnabled,
            assistantVoice = assistantVoice
        )
        val pendingIntent = buildBroadcastPendingIntent(record, snoozeUsedCount + 1)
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
        AlarmWidgetProvider.refreshAll(context)
    }

    fun scheduleBedtimeReminder(
        alarms: List<AlarmRecord>,
        targetSleepMinutes: Int,
        enabled: Boolean
    ) {
        cancelBedtimeReminder()
        if (!enabled) return
        val manager = alarmManager ?: return
        val nextAlarm = alarms
            .filter { it.enabled }
            .minByOrNull { nextTriggerMillis(it.hour, it.minute, it.repeatDays) }
            ?: return

        val alarmTriggerAt = nextTriggerMillis(nextAlarm.hour, nextAlarm.minute, nextAlarm.repeatDays)
        val bedtimeMillis = alarmTriggerAt - targetSleepMinutes.coerceIn(240, 720) * 60_000L
        if (bedtimeMillis <= System.currentTimeMillis() + 60_000L) return

        val intent = Intent(context, BedtimeReminderReceiver::class.java).apply {
            action = AlarmConstants.ACTION_BEDTIME_REMINDER
            putExtra(AlarmConstants.EXTRA_BEDTIME_ALARM_LABEL, nextAlarm.label)
            putExtra(AlarmConstants.EXTRA_BEDTIME_ALARM_TIME, nextAlarm.formattedTime())
            putExtra(AlarmConstants.EXTRA_BEDTIME_TARGET_HOURS, (targetSleepMinutes / 60).coerceIn(4, 12))
        }
        val pi = PendingIntent.getBroadcast(
            context,
            AlarmConstants.BEDTIME_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, bedtimeMillis, pi)
            Log.d(TAG, "Scheduled bedtime reminder at $bedtimeMillis for ${nextAlarm.formattedTime()}")
        } catch (se: SecurityException) {
            Log.w(TAG, "Could not schedule bedtime reminder", se)
        }
    }

    fun cancelBedtimeReminder() {
        val manager = alarmManager ?: return
        val intent = Intent(context, BedtimeReminderReceiver::class.java).apply {
            action = AlarmConstants.ACTION_BEDTIME_REMINDER
        }
        val pi = PendingIntent.getBroadcast(
            context,
            AlarmConstants.BEDTIME_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            manager.cancel(pi)
            pi.cancel()
        }
    }

    private fun buildBroadcastPendingIntent(alarm: AlarmRecord, snoozeUsedCount: Int = 0): PendingIntent {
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
            putExtra(AlarmConstants.EXTRA_ALARM_CHALLENGE, alarm.challengeType)
            putExtra(AlarmConstants.EXTRA_ALARM_MAX_SNOOZE, alarm.maxSnoozeCount)
            putExtra(AlarmConstants.EXTRA_ALARM_FADE_IN, alarm.fadeInEnabled)
            putExtra(AlarmConstants.EXTRA_ALARM_SNOOZE_USED, snoozeUsedCount)
            putExtra(AlarmConstants.EXTRA_ALARM_ASSISTANT_VOICE, alarm.assistantVoice)
        }
        return PendingIntent.getBroadcast(
            context,
            alarm.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun startRingingTone(tone: AlarmTone, fadeInEnabled: Boolean) {
        stopTonePreview()
        ringPlayer.start(tone, fadeInEnabled)
    }

    fun stopRingingTone() {
        ringPlayer.stop()
        stopTonePreview()
    }

    fun playTonePreview(tone: AlarmTone) {
        stopTonePreview()
        if (tone == AlarmTone.SUARA_AI) return
        try {
            val type = when (tone) {
                AlarmTone.NADA_KLASIK -> RingtoneManager.TYPE_ALARM
                AlarmTone.FAJAR_LEMBUT, AlarmTone.MELODI_SENJA -> RingtoneManager.TYPE_NOTIFICATION
                AlarmTone.EMBUN_PAGI, AlarmTone.KICAU_ALAM -> RingtoneManager.TYPE_RINGTONE
                AlarmTone.SUARA_AI -> return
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
                AlarmTone.SUARA_AI -> return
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
