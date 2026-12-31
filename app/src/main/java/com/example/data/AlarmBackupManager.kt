package com.example.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object AlarmBackupManager {

    private const val BACKUP_APP_ID = "ALARM-IN"
    private const val CURRENT_SCHEMA = 1
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    fun suggestedFileName(): String {
        val date = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "alarm-in-backup-$date.json"
    }

    fun encodeToJson(snapshot: BackupSnapshot): String {
        val alarmsArr = JSONArray()
        snapshot.alarms.forEach { a ->
            val daysArr = JSONArray()
            a.repeatDays.forEach { daysArr.put(it) }
            alarmsArr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("label", a.label)
                    .put("hour", a.hour)
                    .put("minute", a.minute)
                    .put("enabled", a.enabled)
                    .put("repeatDays", daysArr)
                    .put("speakGreeting", a.speakGreeting)
                    .put("greetingText", a.greetingText)
                    .put("toneKey", a.toneKey)
                    .put("voiceStyle", a.voiceStyle)
                    .put("challengeType", a.challengeType)
                    .put("maxSnoozeCount", a.maxSnoozeCount)
                    .put("fadeInEnabled", a.fadeInEnabled)
                    .put("assistantVoice", a.assistantVoice)
                    .put("createdAtMillis", a.createdAtMillis)
                    .put("updatedAtMillis", a.updatedAtMillis)
            )
        }

        val sleepArr = JSONArray()
        snapshot.sleepSessions.forEach { s ->
            sleepArr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("bedtimeMillis", s.bedtimeMillis)
                    .put("wakeTimeMillis", s.wakeTimeMillis)
                    .put("durationMinutes", s.durationMinutes)
                    .put("quality", s.quality)
                    .put("mood", s.mood)
                    .put("note", s.note ?: JSONObject.NULL)
                    .put("createdAtMillis", s.createdAtMillis)
            )
        }

        val musicArr = JSONArray()
        snapshot.savedMusic.forEach { m ->
            musicArr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("title", m.title)
                    .put("artist", m.artist)
                    .put("genre", m.genre)
                    .put("mood", m.mood)
                    .put("bpm", m.bpm)
                    .put("reason", m.reason)
                    .put("searchQuery", m.searchQuery)
                    .put("createdAtMillis", m.createdAtMillis)
            )
        }

        val p = snapshot.preferences
        val prefsObj = JSONObject()
            .put("speechRate", p.speechRate)
            .put("speechPitch", p.speechPitch)
            .put("targetSleepMinutes", p.targetSleepMinutes)
            .put("displayName", p.displayName)
            .put("updateSource", p.updateSource)
            .put("bedtimeReminderEnabled", p.bedtimeReminderEnabled)
            .put("weatherCity", p.weatherCity)
            .put("morningRoutine", p.morningRoutine)
            .put("backupWebhookUrl", p.backupWebhookUrl)
            .put("assistantVoice", p.assistantVoice)

        return JSONObject()
            .put("app", BACKUP_APP_ID)
            .put("schemaVersion", CURRENT_SCHEMA)
            .put("exportedAtMillis", snapshot.exportedAtMillis)
            .put("alarms", alarmsArr)
            .put("sleepSessions", sleepArr)
            .put("savedMusic", musicArr)
            .put("preferences", prefsObj)
            .toString(2)
    }

    fun decodeFromJson(rawJson: String): Result<BackupSnapshot> {
        return try {
            val root = JSONObject(rawJson)
            val appTag = root.optString("app")
            if (appTag.isNotEmpty() && appTag != BACKUP_APP_ID) {
                return Result.failure(IllegalArgumentException("File backup bukan berasal dari ALARM-IN."))
            }

            val alarmsArr = root.optJSONArray("alarms") ?: JSONArray()
            val alarms = (0 until alarmsArr.length()).mapNotNull { idx ->
                val o = alarmsArr.optJSONObject(idx) ?: return@mapNotNull null
                val daysArr = o.optJSONArray("repeatDays") ?: JSONArray()
                val days = (0 until daysArr.length()).mapNotNull { d ->
                    daysArr.optInt(d, -1).takeIf { it in 1..7 }
                }
                AlarmRecord(
                    id = o.optString("id"),
                    label = o.optString("label", "Bangun Pagi"),
                    hour = o.optInt("hour", 6),
                    minute = o.optInt("minute", 0),
                    enabled = o.optBoolean("enabled", true),
                    repeatDays = days,
                    speakGreeting = o.optBoolean("speakGreeting", true),
                    greetingText = o.optString("greetingText"),
                    toneKey = o.optString("toneKey", AlarmTone.FAJAR_LEMBUT.key),
                    voiceStyle = o.optString("voiceStyle", VoicePersona.LEMBUT.key),
                    challengeType = o.optString("challengeType", WakeChallenge.NONE.key),
                    maxSnoozeCount = o.optInt("maxSnoozeCount", 3),
                    fadeInEnabled = o.optBoolean("fadeInEnabled", true),
                    assistantVoice = o.optString("assistantVoice", ""),
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                    updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
                )
            }

            val sleepArr = root.optJSONArray("sleepSessions") ?: JSONArray()
            val sleep = (0 until sleepArr.length()).mapNotNull { idx ->
                val o = sleepArr.optJSONObject(idx) ?: return@mapNotNull null
                SleepSession(
                    id = o.optString("id"),
                    bedtimeMillis = o.optLong("bedtimeMillis", 0L),
                    wakeTimeMillis = o.optLong("wakeTimeMillis", 0L),
                    durationMinutes = o.optInt("durationMinutes", 60),
                    quality = o.optInt("quality", 3),
                    mood = o.optString("mood", SleepMood.TENANG.key),
                    note = if (o.isNull("note")) null else o.optString("note").takeIf { it.isNotBlank() },
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
                )
            }

            val musicArr = root.optJSONArray("savedMusic") ?: JSONArray()
            val music = (0 until musicArr.length()).mapNotNull { idx ->
                val o = musicArr.optJSONObject(idx) ?: return@mapNotNull null
                SavedMusicTrack(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    artist = o.optString("artist"),
                    genre = o.optString("genre", "Akustik"),
                    mood = o.optString("mood", "Bangun Pagi"),
                    bpm = o.optInt("bpm", 80),
                    reason = o.optString("reason"),
                    searchQuery = o.optString("searchQuery"),
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
                )
            }

            val pObj = root.optJSONObject("preferences") ?: JSONObject()
            val prefs = UserPreferences(
                speechRate = pObj.optDouble("speechRate", 0.95),
                speechPitch = pObj.optDouble("speechPitch", 1.0),
                targetSleepMinutes = pObj.optInt("targetSleepMinutes", 480),
                displayName = pObj.optString("displayName"),
                activeSleepStartMillis = 0L,
                updateSource = pObj.optString("updateSource"),
                bedtimeReminderEnabled = pObj.optBoolean("bedtimeReminderEnabled", false),
                weatherCity = pObj.optString("weatherCity", "Jakarta").ifBlank { "Jakarta" },
                morningRoutine = pObj.optString("morningRoutine"),
                backupWebhookUrl = pObj.optString("backupWebhookUrl"),
                assistantVoice = pObj.optString("assistantVoice", AssistantVoice.NARA.key)
            )

            Result.success(
                BackupSnapshot(
                    schemaVersion = root.optInt("schemaVersion", CURRENT_SCHEMA),
                    exportedAtMillis = root.optLong("exportedAtMillis", System.currentTimeMillis()),
                    alarms = alarms,
                    sleepSessions = sleep,
                    savedMusic = music,
                    preferences = prefs
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Format file backup tidak valid: ${e.localizedMessage ?: "JSON rusak"}"))
        }
    }

    suspend fun writeToUri(context: Context, uri: Uri, jsonText: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val stream = context.contentResolver.openOutputStream(uri, "wt")
                ?: return@withContext Result.failure(IllegalStateException("Tidak dapat membuka file tujuan backup."))
            stream.use { it.write(jsonText.toByteArray(Charsets.UTF_8)) }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun readFromUri(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Tidak dapat membaca file backup."))
            val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (text.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("File backup kosong."))
            }
            Result.success(text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadToWebhook(webhookUrl: String, fileName: String, jsonText: String): Result<String> =
        withContext(Dispatchers.IO) {
            val url = webhookUrl.trim()
            if (!url.startsWith("https://")) {
                return@withContext Result.failure(
                    IllegalArgumentException("URL webhook harus diawali https://")
                )
            }
            try {
                val payload = JSONObject()
                    .put("app", BACKUP_APP_ID)
                    .put("fileName", fileName)
                    .put("mimeType", "application/json")
                    .put("folderName", "ALARM-IN Backup")
                    .put("content", jsonText)

                val request = Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("Upload backup gagal (HTTP ${response.code}).")
                        )
                    }
                    Result.success("Backup berhasil dikirim ($fileName).")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(IllegalStateException(e.localizedMessage ?: "Gagal menghubungi URL webhook backup."))
            }
        }
}
