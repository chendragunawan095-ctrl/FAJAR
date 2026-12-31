package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FajarRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")

    private fun <T> Flow<T>.handleListenerErrors(
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val toLog = firestoreError ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(toLog, operationType, path)
        }
        throw error
    }

    // --- Alarms ---

    fun observeAlarms(): Flow<List<AlarmRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/alarms"
        emitAll(
            db.collection("users").document(uid).collection("alarms")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        parseAlarmDocument(doc)
                    }.sortedWith(compareBy({ it.hour }, { it.minute }, { it.label }))
                }
                .handleListenerErrors(uid, OperationType.LIST, path)
        )
    }

    private fun parseAlarmDocument(doc: DocumentSnapshot): AlarmRecord? {
        val data = doc.data ?: return null
        val repeatList = (data["repeatDays"] as? List<*>)
            ?.mapNotNull { (it as? Number)?.toInt() }
            ?.filter { it in 1..7 }
            ?.take(7)
            ?: emptyList()
        return AlarmRecord(
            id = doc.id,
            userId = data["userId"] as? String ?: "",
            label = data["label"] as? String ?: "Bangun Pagi",
            hour = ((data["hour"] as? Number)?.toInt() ?: 6).coerceIn(0, 23),
            minute = ((data["minute"] as? Number)?.toInt() ?: 0).coerceIn(0, 59),
            enabled = data["enabled"] as? Boolean ?: true,
            repeatDays = repeatList,
            speakGreeting = data["speakGreeting"] as? Boolean ?: true,
            greetingText = data["greetingText"] as? String ?: "",
            toneKey = AlarmTone.fromKey(data["toneKey"] as? String).key,
            voiceStyle = VoicePersona.fromKey(data["voiceStyle"] as? String).key,
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    suspend fun saveAlarm(alarm: AlarmRecord): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alarms"
        return try {
            val uid = requireUserId()
            val cleanLabel = alarm.label.trim().ifEmpty { "Bangun Pagi" }.take(60)
            val cleanGreeting = alarm.greetingText.trim().take(400)
            val cleanHour = alarm.hour.coerceIn(0, 23)
            val cleanMinute = alarm.minute.coerceIn(0, 59)
            val cleanDays = alarm.repeatDays.distinct().filter { it in 1..7 }.sorted().take(7)
            val cleanTone = AlarmTone.fromKey(alarm.toneKey).key
            val cleanVoiceStyle = VoicePersona.fromKey(alarm.voiceStyle).key

            val isNew = alarm.id.isBlank()
            val docRef = if (isNew) {
                db.collection("users").document(uid).collection("alarms").document()
            } else {
                db.collection("users").document(uid).collection("alarms").document(alarm.id)
            }
            docPath = docRef.path

            if (isNew) {
                val payload = mapOf(
                    "userId" to uid,
                    "label" to cleanLabel,
                    "hour" to cleanHour,
                    "minute" to cleanMinute,
                    "enabled" to alarm.enabled,
                    "repeatDays" to cleanDays,
                    "speakGreeting" to alarm.speakGreeting,
                    "greetingText" to cleanGreeting,
                    "toneKey" to cleanTone,
                    "voiceStyle" to cleanVoiceStyle,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "label" to cleanLabel,
                    "hour" to cleanHour,
                    "minute" to cleanMinute,
                    "enabled" to alarm.enabled,
                    "repeatDays" to cleanDays,
                    "speakGreeting" to alarm.speakGreeting,
                    "greetingText" to cleanGreeting,
                    "toneKey" to cleanTone,
                    "voiceStyle" to cleanVoiceStyle,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (alarm.id.isBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleAlarm(alarmId: String, enabled: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alarms/$alarmId"
        return try {
            val uid = requireUserId()
            require(alarmId.isNotBlank()) { "ID alarm tidak boleh kosong." }
            val docRef = db.collection("users").document(uid).collection("alarms").document(alarmId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAlarm(alarmId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alarms/$alarmId"
        return try {
            val uid = requireUserId()
            require(alarmId.isNotBlank()) { "ID alarm tidak boleh kosong." }
            val docRef = db.collection("users").document(uid).collection("alarms").document(alarmId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Sleep Sessions ---

    fun observeSleepSessions(): Flow<List<SleepSession>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/sleepSessions"
        emitAll(
            db.collection("users").document(uid).collection("sleepSessions")
                .orderBy("wakeTimeMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc -> parseSleepDocument(doc) }
                }
                .handleListenerErrors(uid, OperationType.LIST, path)
        )
    }

    private fun parseSleepDocument(doc: DocumentSnapshot): SleepSession? {
        val data = doc.data ?: return null
        return SleepSession(
            id = doc.id,
            userId = data["userId"] as? String ?: "",
            bedtimeMillis = (data["bedtimeMillis"] as? Number)?.toLong() ?: 0L,
            wakeTimeMillis = (data["wakeTimeMillis"] as? Number)?.toLong() ?: 0L,
            durationMinutes = ((data["durationMinutes"] as? Number)?.toInt() ?: 0).coerceIn(1, 1440),
            quality = ((data["quality"] as? Number)?.toInt() ?: 3).coerceIn(1, 5),
            mood = SleepMood.fromKey(data["mood"] as? String).key,
            note = data["note"] as? String,
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    suspend fun addSleepSession(
        bedtimeMillis: Long,
        wakeTimeMillis: Long,
        quality: Int,
        mood: SleepMood,
        note: String?
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sleepSessions"
        return try {
            val uid = requireUserId()
            val safeBed = bedtimeMillis.coerceAtLeast(1L)
            val safeWake = wakeTimeMillis.coerceAtLeast(safeBed + 60_000L)
            val durationMin = (((safeWake - safeBed) / 60_000L).toInt()).coerceIn(1, 1440)
            val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(300)

            val docRef = db.collection("users").document(uid).collection("sleepSessions").document()
            docPath = docRef.path

            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "bedtimeMillis" to safeBed,
                "wakeTimeMillis" to safeWake,
                "durationMinutes" to durationMin,
                "quality" to quality.coerceIn(1, 5),
                "mood" to mood.key,
                "note" to cleanNote,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSleepSession(sessionId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sleepSessions/$sessionId"
        return try {
            val uid = requireUserId()
            require(sessionId.isNotBlank()) { "ID sesi tidur tidak boleh kosong." }
            val docRef = db.collection("users").document(uid).collection("sleepSessions").document(sessionId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Saved Music Favorites ---

    fun observeSavedMusic(): Flow<List<SavedMusicTrack>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/savedMusic"
        emitAll(
            db.collection("users").document(uid).collection("savedMusic")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc -> parseMusicDocument(doc) }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleListenerErrors(uid, OperationType.LIST, path)
        )
    }

    private fun parseMusicDocument(doc: DocumentSnapshot): SavedMusicTrack? {
        val data = doc.data ?: return null
        return SavedMusicTrack(
            id = doc.id,
            userId = data["userId"] as? String ?: "",
            title = data["title"] as? String ?: "",
            artist = data["artist"] as? String ?: "",
            genre = data["genre"] as? String ?: "",
            mood = data["mood"] as? String ?: "",
            bpm = ((data["bpm"] as? Number)?.toInt() ?: 80).coerceIn(30, 220),
            reason = data["reason"] as? String ?: "",
            searchQuery = data["searchQuery"] as? String ?: "",
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    suspend fun saveMusicTrack(track: MusicRecommendation): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/savedMusic"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("savedMusic").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to track.title.trim().ifEmpty { "Tanpa Judul" }.take(120),
                "artist" to track.artist.trim().ifEmpty { "Artis Pilihan" }.take(120),
                "genre" to track.genre.trim().ifEmpty { "Akustik" }.take(60),
                "mood" to track.mood.trim().ifEmpty { "Bangun Pagi" }.take(60),
                "bpm" to track.bpm.coerceIn(30, 220),
                "reason" to track.reason.trim().take(350),
                "searchQuery" to track.searchQuery.trim().ifEmpty { "${track.title} ${track.artist}" }.take(160),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSavedMusic(trackId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/savedMusic/$trackId"
        return try {
            val uid = requireUserId()
            require(trackId.isNotBlank()) { "ID lagu tidak boleh kosong." }
            val docRef = db.collection("users").document(uid).collection("savedMusic").document(trackId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- User Preferences ---

    fun observePreferences(): Flow<UserPreferences> = flow {
        val uid = requireUserId()
        val path = "users/$uid/preferences/settings"
        emitAll(
            db.collection("users").document(uid).collection("preferences").document("settings")
                .snapshots()
                .map { doc ->
                    if (!doc.exists()) {
                        UserPreferences(
                            userId = uid,
                            displayName = auth.currentUser?.displayName.orEmpty().take(80)
                        )
                    } else {
                        val data = doc.data ?: emptyMap()
                        UserPreferences(
                            userId = uid,
                            speechRate = ((data["speechRate"] as? Number)?.toDouble() ?: 0.95).coerceIn(0.5, 1.8),
                            speechPitch = ((data["speechPitch"] as? Number)?.toDouble() ?: 1.0).coerceIn(0.5, 1.8),
                            targetSleepMinutes = ((data["targetSleepMinutes"] as? Number)?.toInt() ?: 480).coerceIn(240, 720),
                            displayName = (data["displayName"] as? String).orEmpty().take(80),
                            activeSleepStartMillis = ((data["activeSleepStartMillis"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L),
                            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        )
                    }
                }
                .handleListenerErrors(uid, OperationType.GET, path)
        )
    }

    suspend fun savePreferences(prefs: UserPreferences): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/preferences/settings"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("preferences").document("settings")
            docPath = docRef.path
            val snapshot = docRef.get().await()
            val cleanRate = prefs.speechRate.coerceIn(0.5, 1.8)
            val cleanPitch = prefs.speechPitch.coerceIn(0.5, 1.8)
            val cleanTarget = prefs.targetSleepMinutes.coerceIn(240, 720)
            val cleanName = prefs.displayName.trim().take(80)
            val cleanActive = prefs.activeSleepStartMillis.coerceAtLeast(0L)

            if (!snapshot.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "speechRate" to cleanRate,
                        "speechPitch" to cleanPitch,
                        "targetSleepMinutes" to cleanTarget,
                        "displayName" to cleanName,
                        "activeSleepStartMillis" to cleanActive,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "speechRate" to cleanRate,
                        "speechPitch" to cleanPitch,
                        "targetSleepMinutes" to cleanTarget,
                        "displayName" to cleanName,
                        "activeSleepStartMillis" to cleanActive,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
