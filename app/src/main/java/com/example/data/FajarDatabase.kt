package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey val id: String,
    val label: String,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean,
    val repeatDaysCsv: String,
    val speakGreeting: Boolean,
    val greetingText: String,
    val toneKey: String,
    val voiceStyle: String,
    val challengeType: String = "none",
    val maxSnoozeCount: Int = 3,
    val fadeInEnabled: Boolean = true,
    val assistantVoice: String = "",
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "sleep_sessions")
data class SleepSessionEntity(
    @PrimaryKey val id: String,
    val bedtimeMillis: Long,
    val wakeTimeMillis: Long,
    val durationMinutes: Int,
    val quality: Int,
    val mood: String,
    val note: String?,
    val createdAtMillis: Long
)

@Entity(tableName = "saved_music")
data class SavedMusicEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val genre: String,
    val mood: String,
    val bpm: Int,
    val reason: String,
    val searchQuery: String,
    val createdAtMillis: Long
)

@Entity(tableName = "user_preferences")
data class UserPreferencesEntity(
    @PrimaryKey val id: Int = 1,
    val speechRate: Double,
    val speechPitch: Double,
    val targetSleepMinutes: Int,
    val displayName: String,
    val activeSleepStartMillis: Long,
    val updateSource: String = "",
    val bedtimeReminderEnabled: Boolean = false,
    val weatherCity: String = "Jakarta",
    val morningRoutine: String = "",
    val backupWebhookUrl: String = "",
    val assistantVoice: String = "nara",
    val updatedAtMillis: Long
)

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY hour ASC, minute ASC, label ASC")
    fun observeAlarms(): Flow<List<AlarmEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlarm(alarm: AlarmEntity)

    @Query("UPDATE alarms SET enabled = :enabled, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun setAlarmEnabled(id: String, enabled: Boolean, updatedAtMillis: Long)

    @Query("SELECT createdAtMillis FROM alarms WHERE id = :id LIMIT 1")
    suspend fun getCreatedAt(id: String): Long?

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun deleteAlarmById(id: String)

    @Query("SELECT * FROM alarms ORDER BY hour ASC, minute ASC, label ASC")
    suspend fun getAllAlarms(): List<AlarmEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlarms(alarms: List<AlarmEntity>)

    @Query("DELETE FROM alarms")
    suspend fun deleteAllAlarms()
}

@Dao
interface SleepSessionDao {
    @Query("SELECT * FROM sleep_sessions ORDER BY wakeTimeMillis DESC")
    fun observeSleepSessions(): Flow<List<SleepSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSleepSession(session: SleepSessionEntity)

    @Query("DELETE FROM sleep_sessions WHERE id = :id")
    suspend fun deleteSleepSessionById(id: String)

    @Query("SELECT * FROM sleep_sessions ORDER BY wakeTimeMillis DESC")
    suspend fun getAllSleepSessions(): List<SleepSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSleepSessions(sessions: List<SleepSessionEntity>)

    @Query("DELETE FROM sleep_sessions")
    suspend fun deleteAllSleepSessions()
}

@Dao
interface SavedMusicDao {
    @Query("SELECT * FROM saved_music ORDER BY createdAtMillis DESC")
    fun observeSavedMusic(): Flow<List<SavedMusicEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedMusic(track: SavedMusicEntity)

    @Query("DELETE FROM saved_music WHERE id = :id")
    suspend fun deleteSavedMusicById(id: String)

    @Query("SELECT * FROM saved_music ORDER BY createdAtMillis DESC")
    suspend fun getAllSavedMusic(): List<SavedMusicEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedMusicList(tracks: List<SavedMusicEntity>)

    @Query("DELETE FROM saved_music")
    suspend fun deleteAllSavedMusic()
}

@Dao
interface UserPreferencesDao {
    @Query("SELECT * FROM user_preferences WHERE id = 1 LIMIT 1")
    fun observePreferences(): Flow<UserPreferencesEntity?>

    @Query("SELECT * FROM user_preferences WHERE id = 1 LIMIT 1")
    suspend fun getPreferencesOnce(): UserPreferencesEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreferences(preferences: UserPreferencesEntity)
}

@Database(
    entities = [
        AlarmEntity::class,
        SleepSessionEntity::class,
        SavedMusicEntity::class,
        UserPreferencesEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class FajarDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun sleepSessionDao(): SleepSessionDao
    abstract fun savedMusicDao(): SavedMusicDao
    abstract fun userPreferencesDao(): UserPreferencesDao

    companion object {
        @Volatile
        private var INSTANCE: FajarDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE user_preferences ADD COLUMN updateSource TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN challengeType TEXT NOT NULL DEFAULT 'none'")
                db.execSQL("ALTER TABLE alarms ADD COLUMN maxSnoozeCount INTEGER NOT NULL DEFAULT 3")
                db.execSQL("ALTER TABLE alarms ADD COLUMN fadeInEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE user_preferences ADD COLUMN bedtimeReminderEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE user_preferences ADD COLUMN weatherCity TEXT NOT NULL DEFAULT 'Jakarta'")
                db.execSQL("ALTER TABLE user_preferences ADD COLUMN morningRoutine TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE user_preferences ADD COLUMN backupWebhookUrl TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN assistantVoice TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE user_preferences ADD COLUMN assistantVoice TEXT NOT NULL DEFAULT 'nara'")
            }
        }

        fun getInstance(context: Context): FajarDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FajarDatabase::class.java,
                    "fajar_local.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
