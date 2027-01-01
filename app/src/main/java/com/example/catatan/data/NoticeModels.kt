package com.example.catatan.data

import androidx.annotation.StringRes
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.R

enum class NoticeCategory(@StringRes val labelRes: Int, val labelId: String) {
    OPERASIONAL(R.string.cat_operasional, "Operasional"),
    KEAMANAN(R.string.cat_keamanan, "Keamanan"),
    KUALITAS(R.string.cat_kualitas, "Kualitas"),
    KOORDINASI(R.string.cat_koordinasi, "Koordinasi"),
    UMUM(R.string.cat_umum, "Umum");

    companion object {
        fun fromRaw(raw: String?): NoticeCategory =
            entries.firstOrNull { it.name == raw } ?: UMUM
    }
}

enum class NoticePriority(@StringRes val labelRes: Int, val labelId: String, val sortRank: Int) {
    TINGGI(R.string.prio_tinggi, "Tinggi", 0),
    SEDANG(R.string.prio_sedang, "Sedang", 1),
    RENDAH(R.string.prio_rendah, "Rendah", 2);

    companion object {
        fun fromRaw(raw: String?): NoticePriority =
            entries.firstOrNull { it.name == raw } ?: SEDANG
    }
}

enum class NoticeStatus(@StringRes val labelRes: Int, val labelId: String) {
    BARU(R.string.status_baru, "Baru"),
    DIPROSES(R.string.status_diproses, "Diproses"),
    SELESAI(R.string.status_selesai, "Selesai");

    companion object {
        fun fromRaw(raw: String?): NoticeStatus =
            entries.firstOrNull { it.name == raw } ?: BARU
    }
}

enum class NoticeActivityAction(val labelId: String) {
    DIBUAT("Dibuat"),
    STATUS_DIUBAH("Status Diubah"),
    CATATAN("Catatan"),
    DIPERBARUI("Diperbarui"),
    TERKIRIM("Terkirim ke Drive"),
    DIHAPUS_TERDETEKSI("Mungkin Dihapus");

    companion object {
        fun fromRaw(raw: String?): NoticeActivityAction =
            entries.firstOrNull { it.name == raw } ?: DIPERBARUI
    }
}

enum class NoticeSyncStatus(val labelId: String) {
    LOCAL("Lokal"),
    PENDING("Mengirim…"),
    SENT("Terkirim"),
    FAILED("Gagal Kirim");

    companion object {
        fun fromRaw(raw: String?): NoticeSyncStatus =
            entries.firstOrNull { it.name == raw } ?: LOCAL
    }
}

@Entity(tableName = "notices")
data class NoticeItem(
    @PrimaryKey val id: String,
    val title: String,
    val description: String = "",
    val category: String = NoticeCategory.UMUM.name,
    val priority: String = NoticePriority.SEDANG.name,
    val status: String = NoticeStatus.BARU.name,
    val source: String = "",
    val followUpNote: String = "",
    val dueDateMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val syncStatus: String = NoticeSyncStatus.LOCAL.name,
    val syncError: String = "",
    val lastSyncedAtMillis: Long? = null,
    val remoteFileUrl: String = "",
    val notificationKey: String = "",
    val senderKey: String = "",
    val possiblyDeleted: Boolean = false,
    val deletedDetectedAtMillis: Long = 0L,
    val deletedReason: String = "",
    val originalDescription: String = "",
) {
    val categoryEnum: NoticeCategory get() = NoticeCategory.fromRaw(category)
    val priorityEnum: NoticePriority get() = NoticePriority.fromRaw(priority)
    val statusEnum: NoticeStatus get() = NoticeStatus.fromRaw(status)
    val syncStatusEnum: NoticeSyncStatus get() = NoticeSyncStatus.fromRaw(syncStatus)
}

@Entity(
    tableName = "notice_activities",
    foreignKeys = [
        ForeignKey(
            entity = NoticeItem::class,
            parentColumns = ["id"],
            childColumns = ["noticeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("noticeId")],
)
data class NoticeActivityLog(
    @PrimaryKey val id: String,
    val noticeId: String,
    val action: String = NoticeActivityAction.DIBUAT.name,
    val summary: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
) {
    val actionEnum: NoticeActivityAction get() = NoticeActivityAction.fromRaw(action)
}

data class NoticeDraft(
    val title: String,
    val description: String,
    val category: NoticeCategory,
    val priority: NoticePriority,
    val status: NoticeStatus,
    val source: String,
    val followUpNote: String,
    val dueDateMillis: Long?,
)

object NoticeLimits {
    const val MAX_TITLE = 120
    const val MAX_DESCRIPTION = 1000
    const val MAX_SOURCE = 100
    const val MAX_FOLLOW_UP = 500
    const val MAX_ACTIVITY_SUMMARY = 300
}
