package com.example.alarm

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.FajarDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AlarmWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                updateWidgets(appContext, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        fun refreshAll(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, AlarmWidgetProvider::class.java))
            if (ids.isEmpty()) return
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                updateWidgets(appContext, manager, ids)
            }
        }

        private suspend fun updateWidgets(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val scheduler = AlarmScheduler(context)
            val alarms = runCatching {
                FajarDatabase.getInstance(context).alarmDao().getAllAlarms()
            }.getOrDefault(emptyList())

            val nextEntity = alarms
                .filter { it.enabled }
                .minByOrNull { entity ->
                    val days = entity.repeatDaysCsv
                        .split(",")
                        .mapNotNull { it.trim().toIntOrNull() }
                        .filter { it in 1..7 }
                    scheduler.nextTriggerMillis(entity.hour, entity.minute, days)
                }

            val timeText = nextEntity?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "--:--"
            val subtitleText = if (nextEntity != null) {
                val days = nextEntity.repeatDaysCsv
                    .split(",")
                    .mapNotNull { it.trim().toIntOrNull() }
                    .filter { it in 1..7 }
                val trigger = scheduler.nextTriggerMillis(nextEntity.hour, nextEntity.minute, days)
                "${nextEntity.label} · ${scheduler.formatCountdown(trigger)}"
            } else {
                "Ketuk untuk atur alarm"
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                7701,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_alarm_in).apply {
                    setTextViewText(R.id.widget_alarm_time, timeText)
                    setTextViewText(R.id.widget_alarm_subtitle, subtitleText)
                    setOnClickPendingIntent(R.id.widget_root, pendingIntent)
                }
                manager.updateAppWidget(widgetId, views)
            }
        }
    }
}
