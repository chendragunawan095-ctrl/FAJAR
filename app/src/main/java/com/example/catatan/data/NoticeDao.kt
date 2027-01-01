package com.example.catatan.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NoticeDao {
    @Query("SELECT * FROM notices ORDER BY updatedAtMillis DESC")
    fun observeNotices(): Flow<List<NoticeItem>>

    @Query("SELECT * FROM notices ORDER BY updatedAtMillis DESC")
    suspend fun getAllNoticesOnce(): List<NoticeItem>

    @Query("SELECT * FROM notices WHERE id = :id LIMIT 1")
    suspend fun getNoticeById(id: String): NoticeItem?

    @Query("SELECT * FROM notices WHERE syncStatus IN ('PENDING', 'FAILED') ORDER BY updatedAtMillis ASC")
    suspend fun getPendingSyncNotices(): List<NoticeItem>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotice(notice: NoticeItem)

    @Update
    suspend fun updateNotice(notice: NoticeItem)

    @Query("DELETE FROM notices WHERE id = :id")
    suspend fun deleteNoticeById(id: String)

    @Query(
        "UPDATE notices SET syncStatus = :syncStatus, syncError = :syncError, " +
            "lastSyncedAtMillis = :syncedAtMillis, remoteFileUrl = :remoteFileUrl WHERE id = :id",
    )
    suspend fun updateSyncState(
        id: String,
        syncStatus: String,
        syncError: String,
        syncedAtMillis: Long?,
        remoteFileUrl: String,
    )

    @Query(
        "SELECT * FROM notices WHERE notificationKey = :notificationKey " +
            "AND createdAtMillis >= :sinceMillis ORDER BY createdAtMillis DESC LIMIT 1",
    )
    suspend fun getLatestByNotificationKey(
        notificationKey: String,
        sinceMillis: Long,
    ): NoticeItem?

    @Query(
        "SELECT * FROM notices WHERE senderKey = :senderKey " +
            "AND createdAtMillis >= :sinceMillis ORDER BY createdAtMillis DESC LIMIT 1",
    )
    suspend fun getLatestBySenderSince(
        senderKey: String,
        sinceMillis: Long,
    ): NoticeItem?

    @Query(
        "UPDATE notices SET possiblyDeleted = 1, " +
            "deletedDetectedAtMillis = :detectedAtMillis, " +
            "deletedReason = :reason, " +
            "originalDescription = :originalDescription, " +
            "updatedAtMillis = :updatedAtMillis " +
            "WHERE id = :id",
    )
    suspend fun markPossiblyDeleted(
        id: String,
        detectedAtMillis: Long,
        reason: String,
        originalDescription: String,
        updatedAtMillis: Long,
    )

    @Query("SELECT * FROM notice_activities WHERE noticeId = :noticeId ORDER BY createdAtMillis DESC")
    fun observeActivities(noticeId: String): Flow<List<NoticeActivityLog>>

    @Query("SELECT * FROM notice_activities WHERE noticeId = :noticeId ORDER BY createdAtMillis DESC")
    suspend fun getActivitiesOnce(noticeId: String): List<NoticeActivityLog>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivity(activity: NoticeActivityLog)
}
