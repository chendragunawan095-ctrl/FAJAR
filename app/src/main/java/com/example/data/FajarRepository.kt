package com.example.data

import android.content.Context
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
                greetingText = alarm.greetingText.trim().take(400),
                toneKey = AlarmTone.fromKey(alarm.toneKey).key,
                voiceStyle = VoicePersona.fromKey(alarm.voiceStyle).key,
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
    updatedAtMillis = updatedAtMillis
)
