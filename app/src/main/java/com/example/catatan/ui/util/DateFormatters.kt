package com.example.catatan.ui.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val indoLocale = Locale.forLanguageTag("id-ID")

fun formatTimestampShort(millis: Long?): String {
    if (millis == null || millis <= 0L) return "Baru saja"
    val now = System.currentTimeMillis()
    val diffMs = (now - millis).coerceAtLeast(0L)
    val diffMin = diffMs / 60_000L
    val diffHours = diffMin / 60L
    val diffDays = diffHours / 24L

    return when {
        diffMin < 1L -> "Baru saja"
        diffMin < 60L -> "$diffMin mnt lalu"
        diffHours < 24L -> "$diffHours jam lalu"
        diffDays < 7L -> "$diffDays hr lalu"
        else -> SimpleDateFormat("dd MMM yyyy", indoLocale).format(Date(millis))
    }
}

fun formatTimestampFull(millis: Long?): String {
    if (millis == null || millis <= 0L) return "Baru saja"
    return SimpleDateFormat("dd MMM yyyy, HH:mm:ss", indoLocale).format(Date(millis))
}

fun formatEpochDate(millis: Long): String {
    return SimpleDateFormat("dd MMM yyyy", indoLocale).format(Date(millis))
}

fun formatFileTimestamp(millis: Long): String {
    return SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(millis))
}

fun isOverdue(dueDateMillis: Long?): Boolean {
    if (dueDateMillis == null || dueDateMillis <= 0L) return false
    val startOfToday = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    return dueDateMillis < startOfToday
}
