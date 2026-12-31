package com.example.data

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class FajarRepository(private val database: FajarDatabase) {

    constructor(context: Context) : this(FajarDatabase.getInstance(context))

    private val alarmDao = database.alarmDao()
    private val sleepSessionDao = database.sleepSessionDao()
    private val savedMusicDao = database.savedMusicDao()
    private val userPreferencesDao = database.userPreferencesDao()

    // --- Alarms ---

    fun observeAlarms(): Flow<List<AlarmRecord>> =
        alarmDao.observeAlarms().map { entities ->
            entities.map { entity -> entity.toDomain() }
        }

    suspend fun saveAlarm(alarm: AlarmRecord): Result<String> {
        return try {
            val now = System.currentTimeMillis()
            val isNew = alarm.id.isBlank()
            val id = if (isNew) UUID.randomUUID().toString() else alarm.id
            val createdAt = if (isNew) now else (alarmDao.getCreatedAt(id) ?: alarm.createdAtMillis)
            val cleanDays = alarm.repeatDays.distinct().filter { it in 1..7 }.sorted().take(7)

            val entity = AlarmEntity(
                id = id,
                label = alarm.label.trim().ifEmpty { "Bangun Pagi" }.take(60),
                hour = alarm.hour.coerceIn(0, 23),
                minute = alarm.minute.coerceIn(0, 59),
                enabled = alarm.enabled,
                repeatDaysCsv = cleanDays.joinToString(","),
                speakGreeting = alarm.speakGreeting,
                greetingText = alarm.greetingText.trim().take(500),
                toneKey = AlarmTone.fromKey(alarm.toneKey).key,
                voiceStyle = VoicePersona.fromKey(alarm.voiceStyle).key,
                challengeType = WakeChallenge.fromKey(alarm.challengeType).key,
                maxSnoozeCount = alarm.maxSnoozeCount.coerceIn(0, 5),
                fadeInEnabled = alarm.fadeInEnabled,
                assistantVoice = alarm.assistantVoice.trim().takeIf { it.isNotEmpty() }?.let { AssistantVoice.fromKey(it).key } ?: "",
                createdAtMillis = createdAt,
                updatedAtMillis = now
            )
            alarmDao.upsertAlarm(entity)
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleAlarm(alarmId: String, enabled: Boolean): Result<Unit> {
        return try {
            require(alarmId.isNotBlank()) { "ID alarm tidak boleh kosong." }
            alarmDao.setAlarmEnabled(alarmId, enabled, System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteAlarm(alarmId: String): Result<Unit> {
        return try {
            require(alarmId.isNotBlank()) { "ID alarm tidak boleh kosong." }
            alarmDao.deleteAlarmById(alarmId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Sleep Sessions ---

    fun observeSleepSessions(): Flow<List<SleepSession>> =
        sleepSessionDao.observeSleepSessions().map { entities ->
            entities.map { entity -> entity.toDomain() }
        }

    suspend fun addSleepSession(
        bedtimeMillis: Long,
        wakeTimeMillis: Long,
        quality: Int,
        mood: SleepMood,
        note: String?
    ): Result<Unit> {
        return try {
            val safeBed = bedtimeMillis.coerceAtLeast(1L)
            val safeWake = wakeTimeMillis.coerceAtLeast(safeBed + 60_000L)
            val durationMin = (((safeWake - safeBed) / 60_000L).toInt()).coerceIn(1, 1440)
            val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(300)

            val entity = SleepSessionEntity(
                id = UUID.randomUUID().toString(),
                bedtimeMillis = safeBed,
                wakeTimeMillis = safeWake,
                durationMinutes = durationMin,
                quality = quality.coerceIn(1, 5),
                mood = mood.key,
                note = cleanNote,
                createdAtMillis = System.currentTimeMillis()
            )
            sleepSessionDao.insertSleepSession(entity)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteSleepSession(sessionId: String): Result<Unit> {
        return try {
            require(sessionId.isNotBlank()) { "ID sesi tidur tidak boleh kosong." }
            sleepSessionDao.deleteSleepSessionById(sessionId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Saved Music Favorites ---

    fun observeSavedMusic(): Flow<List<SavedMusicTrack>> =
        savedMusicDao.observeSavedMusic().map { entities ->
            entities.map { entity -> entity.toDomain() }
        }

    suspend fun saveMusicTrack(track: MusicRecommendation): Result<Unit> {
        return try {
            val entity = SavedMusicEntity(
                id = UUID.randomUUID().toString(),
                title = track.title.trim().ifEmpty { "Tanpa Judul" }.take(120),
                artist = track.artist.trim().ifEmpty { "Artis Pilihan" }.take(120),
                genre = track.genre.trim().ifEmpty { "Akustik" }.take(60),
                mood = track.mood.trim().ifEmpty { "Bangun Pagi" }.take(60),
                bpm = track.bpm.coerceIn(30, 220),
                reason = track.reason.trim().take(350),
                searchQuery = track.searchQuery.trim().ifEmpty { "${track.title} ${track.artist}" }.take(160),
                createdAtMillis = System.currentTimeMillis()
            )
            savedMusicDao.insertSavedMusic(entity)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteSavedMusic(trackId: String): Result<Unit> {
        return try {
            require(trackId.isNotBlank()) { "ID lagu tidak boleh kosong." }
            savedMusicDao.deleteSavedMusicById(trackId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- User Preferences ---

    fun observePreferences(): Flow<UserPreferences> =
        userPreferencesDao.observePreferences().map { entity ->
            entity?.toDomain() ?: UserPreferences()
        }

    suspend fun savePreferences(prefs: UserPreferences): Result<Unit> {
        return try {
            val entity = UserPreferencesEntity(
                id = 1,
                speechRate = prefs.speechRate.coerceIn(0.5, 1.8),
                speechPitch = prefs.speechPitch.coerceIn(0.5, 1.8),
                targetSleepMinutes = prefs.targetSleepMinutes.coerceIn(240, 720),
                displayName = prefs.displayName.trim().take(80),
                activeSleepStartMillis = prefs.activeSleepStartMillis.coerceAtLeast(0L),
                updateSource = prefs.updateSource.trim().take(240),
                bedtimeReminderEnabled = prefs.bedtimeReminderEnabled,
                weatherCity = prefs.weatherCity.trim().ifEmpty { "Jakarta" }.take(60),
                morningRoutine = prefs.morningRoutine.trim().take(300),
                backupWebhookUrl = prefs.backupWebhookUrl.trim().take(400),
                assistantVoice = AssistantVoice.fromKey(prefs.assistantVoice).key,
                updatedAtMillis = System.currentTimeMillis()
            )
            userPreferencesDao.upsertPreferences(entity)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Backup & Restore ---

    suspend fun exportBackupSnapshot(): Result<BackupSnapshot> {
        return try {
            val alarms = alarmDao.getAllAlarms().map { it.toDomain() }
            val sleep = sleepSessionDao.getAllSleepSessions().map { it.toDomain() }
            val music = savedMusicDao.getAllSavedMusic().map { it.toDomain() }
            val prefs = userPreferencesDao.getPreferencesOnce()?.toDomain() ?: UserPreferences()
            Result.success(
                BackupSnapshot(
                    schemaVersion = 1,
                    exportedAtMillis = System.currentTimeMillis(),
                    alarms = alarms,
                    sleepSessions = sleep,
                    savedMusic = music,
                    preferences = prefs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun restoreBackupSnapshot(snapshot: BackupSnapshot): Result<Unit> {
        return try {
            val now = System.currentTimeMillis()
            val alarmEntities = snapshot.alarms.map { alarm ->
                val cleanDays = alarm.repeatDays.distinct().filter { it in 1..7 }.sorted().take(7)
                AlarmEntity(
                    id = alarm.id.ifBlank { UUID.randomUUID().toString() },
                    label = alarm.label.trim().ifEmpty { "Bangun Pagi" }.take(60),
                    hour = alarm.hour.coerceIn(0, 23),
                    minute = alarm.minute.coerceIn(0, 59),
                    enabled = alarm.enabled,
                    repeatDaysCsv = cleanDays.joinToString(","),
                    speakGreeting = alarm.speakGreeting,
                    greetingText = alarm.greetingText.trim().take(500),
                    toneKey = AlarmTone.fromKey(alarm.toneKey).key,
                    voiceStyle = VoicePersona.fromKey(alarm.voiceStyle).key,
                    challengeType = WakeChallenge.fromKey(alarm.challengeType).key,
                    maxSnoozeCount = alarm.maxSnoozeCount.coerceIn(0, 5),
                    fadeInEnabled = alarm.fadeInEnabled,
                    assistantVoice = alarm.assistantVoice.trim().takeIf { it.isNotEmpty() }?.let { AssistantVoice.fromKey(it).key } ?: "",
                    createdAtMillis = alarm.createdAtMillis.takeIf { it > 0L } ?: now,
                    updatedAtMillis = alarm.updatedAtMillis.takeIf { it > 0L } ?: now
                )
            }
            val sleepEntities = snapshot.sleepSessions.map { s ->
                SleepSessionEntity(
                    id = s.id.ifBlank { UUID.randomUUID().toString() },
                    bedtimeMillis = s.bedtimeMillis.coerceAtLeast(1L),
                    wakeTimeMillis = s.wakeTimeMillis.coerceAtLeast(s.bedtimeMillis + 60_000L),
                    durationMinutes = s.durationMinutes.coerceIn(1, 1440),
                    quality = s.quality.coerceIn(1, 5),
                    mood = SleepMood.fromKey(s.mood).key,
                    note = s.note?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                    createdAtMillis = s.createdAtMillis.takeIf { it > 0L } ?: now
                )
            }
            val musicEntities = snapshot.savedMusic.map { m ->
                SavedMusicEntity(
                    id = m.id.ifBlank { UUID.randomUUID().toString() },
                    title = m.title.trim().ifEmpty { "Tanpa Judul" }.take(120),
                    artist = m.artist.trim().ifEmpty { "Artis Pilihan" }.take(120),
                    genre = m.genre.trim().ifEmpty { "Akustik" }.take(60),
                    mood = m.mood.trim().ifEmpty { "Bangun Pagi" }.take(60),
                    bpm = m.bpm.coerceIn(30, 220),
                    reason = m.reason.trim().take(350),
                    searchQuery = m.searchQuery.trim().ifEmpty { "${m.title} ${m.artist}" }.take(160),
                    createdAtMillis = m.createdAtMillis.takeIf { it > 0L } ?: now
                )
            }
            val p = snapshot.preferences
            val prefsEntity = UserPreferencesEntity(
                id = 1,
                speechRate = p.speechRate.coerceIn(0.5, 1.8),
                speechPitch = p.speechPitch.coerceIn(0.5, 1.8),
                targetSleepMinutes = p.targetSleepMinutes.coerceIn(240, 720),
                displayName = p.displayName.trim().take(80),
                activeSleepStartMillis = 0L,
                updateSource = p.updateSource.trim().take(240),
                bedtimeReminderEnabled = p.bedtimeReminderEnabled,
                weatherCity = p.weatherCity.trim().ifEmpty { "Jakarta" }.take(60),
                morningRoutine = p.morningRoutine.trim().take(300),
                backupWebhookUrl = p.backupWebhookUrl.trim().take(400),
                assistantVoice = AssistantVoice.fromKey(p.assistantVoice).key,
                updatedAtMillis = now
            )

            database.withTransaction {
                alarmDao.deleteAllAlarms()
                alarmDao.upsertAlarms(alarmEntities)
                sleepSessionDao.deleteAllSleepSessions()
                sleepSessionDao.insertSleepSessions(sleepEntities)
                savedMusicDao.deleteAllSavedMusic()
                savedMusicDao.insertSavedMusicList(musicEntities)
                userPreferencesDao.upsertPreferences(prefsEntity)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

private fun AlarmEntity.toDomain(): AlarmRecord = AlarmRecord(
    id = id,
    label = label,
    hour = hour.coerceIn(0, 23),
    minute = minute.coerceIn(0, 59),
    enabled = enabled,
    repeatDays = repeatDaysCsv
        .split(",")
        .mapNotNull { it.trim().toIntOrNull() }
        .filter { it in 1..7 }
        .distinct()
        .sorted()
        .take(7),
    speakGreeting = speakGreeting,
    greetingText = greetingText,
    toneKey = AlarmTone.fromKey(toneKey).key,
    voiceStyle = VoicePersona.fromKey(voiceStyle).key,
    challengeType = WakeChallenge.fromKey(challengeType).key,
    maxSnoozeCount = maxSnoozeCount.coerceIn(0, 5),
    fadeInEnabled = fadeInEnabled,
    assistantVoice = assistantVoice.trim().takeIf { it.isNotEmpty() }?.let { AssistantVoice.fromKey(it).key } ?: "",
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

private fun SleepSessionEntity.toDomain(): SleepSession = SleepSession(
    id = id,
    bedtimeMillis = bedtimeMillis,
    wakeTimeMillis = wakeTimeMillis,
    durationMinutes = durationMinutes.coerceIn(1, 1440),
    quality = quality.coerceIn(1, 5),
    mood = SleepMood.fromKey(mood).key,
    note = note,
    createdAtMillis = createdAtMillis
)

private fun SavedMusicEntity.toDomain(): SavedMusicTrack = SavedMusicTrack(
    id = id,
    title = title,
    artist = artist,
    genre = genre,
    mood = mood,
    bpm = bpm.coerceIn(30, 220),
    reason = reason,
    searchQuery = searchQuery,
    createdAtMillis = createdAtMillis
)

private fun UserPreferencesEntity.toDomain(): UserPreferences = UserPreferences(
    speechRate = speechRate.coerceIn(0.5, 1.8),
    speechPitch = speechPitch.coerceIn(0.5, 1.8),
    targetSleepMinutes = targetSleepMinutes.coerceIn(240, 720),
    displayName = displayName.take(80),
    activeSleepStartMillis = activeSleepStartMillis.coerceAtLeast(0L),
    updateSource = updateSource.take(240),
    bedtimeReminderEnabled = bedtimeReminderEnabled,
    weatherCity = weatherCity.ifBlank { "Jakarta" }.take(60),
    morningRoutine = morningRoutine.take(300),
    backupWebhookUrl = backupWebhookUrl.take(400),
    assistantVoice = AssistantVoice.fromKey(assistantVoice).key,
    updatedAtMillis = updatedAtMillis
)
