package com.example.catatan.data

import android.content.Context
import android.util.Log
import com.example.catatan.backup.DriveWebhookConfig
import com.example.catatan.backup.DriveWebhookPreferences
import com.example.catatan.backup.DriveWebhookUploader
import com.example.catatan.backup.PdfReportGenerator
import com.example.catatan.backup.WebhookUploadResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class NoticeRepository(
    private val context: Context,
    private val dao: NoticeDao = AppDatabase.getInstance(context).noticeDao(),
) {
    private val appContext: Context = context.applicationContext

    fun observeNotices(): Flow<List<NoticeItem>> = dao.observeNotices()

    fun observeActivities(noticeId: String): Flow<List<NoticeActivityLog>> =
        dao.observeActivities(noticeId)

    suspend fun getAllNoticesOnce(): List<NoticeItem> = dao.getAllNoticesOnce()

    suspend fun getActivitiesOnce(noticeId: String): List<NoticeActivityLog> =
        dao.getActivitiesOnce(noticeId)

    /**
     * Full zero-touch pipeline for automatically captured notifications (e.g. WhatsApp):
     * 1. Tercatat (BARU) -> saved locally to Room immediately.
     * 2. Diproses otomatis (DIPROSES) -> summary note, category, and priority attached.
     * 3. Terkirim otomatis (SELESAI + TERKIRIM) -> vector PDF generated & uploaded to
     *    Google Drive Webhook with automatic retry backoff. If offline, stays queued and
     *    auto-drains silently once connectivity returns.
     */
    suspend fun processAndSendAutoNotice(
        draft: NoticeDraft,
        appLabel: String,
        isCall: Boolean,
        notificationKey: String = "",
        senderKey: String = "",
    ): Result<NoticeItem> = withContext(Dispatchers.IO) {
        try {
            val cleanTitle = draft.title.trim().take(NoticeLimits.MAX_TITLE)
            require(cleanTitle.isNotEmpty()) { "Judul notice wajib diisi." }
            val cleanDesc = draft.description.trim().take(NoticeLimits.MAX_DESCRIPTION)

            val now = System.currentTimeMillis()
            val processTime = now + 1L
            val noticeId = UUID.randomUUID().toString()
            val webhookConfig = DriveWebhookPreferences.load(appContext)
            val willUpload = webhookConfig.isReady

            val kindLabel = if (isCall) "panggilan" else "pesan/notifikasi"
            val autoSummaryNote = buildString {
                append("Diproses otomatis dari $kindLabel $appLabel ")
                append("(kategori: ${draft.category.labelId}, prioritas: ${draft.priority.labelId}). ")
                if (willUpload) {
                    append("PDF ringan sedang dikirim otomatis ke Google Drive.")
                } else {
                    append("Siap dikirim otomatis begitu URL Drive Webhook aktif.")
                }
            }.take(NoticeLimits.MAX_FOLLOW_UP)

            // Step 1: Tercatat (BARU)
            val createdEntity = NoticeItem(
                id = noticeId,
                title = cleanTitle,
                description = cleanDesc,
                category = draft.category.name,
                priority = draft.priority.name,
                status = NoticeStatus.BARU.name,
                source = draft.source.trim().take(NoticeLimits.MAX_SOURCE),
                followUpNote = autoSummaryNote,
                dueDateMillis = draft.dueDateMillis?.takeIf { it > 0L },
                createdAtMillis = now,
                updatedAtMillis = now,
                syncStatus = if (willUpload) NoticeSyncStatus.PENDING.name else NoticeSyncStatus.LOCAL.name,
                notificationKey = notificationKey.take(240),
                senderKey = senderKey.take(160),
                originalDescription = cleanDesc,
            )

            val createdLog = NoticeActivityLog(
                id = UUID.randomUUID().toString(),
                noticeId = noticeId,
                action = NoticeActivityAction.DIBUAT.name,
                summary = "Notice otomatis ditangkap dari $appLabel (${draft.priority.labelId}).",
                createdAtMillis = now,
            )

            dao.insertNotice(createdEntity)
            dao.insertActivity(createdLog)

            // Step 2: Diproses otomatis (DIPROSES)
            val processedEntity = createdEntity.copy(
                status = NoticeStatus.DIPROSES.name,
                updatedAtMillis = processTime,
            )
            val processedLog = NoticeActivityLog(
                id = UUID.randomUUID().toString(),
                noticeId = noticeId,
                action = NoticeActivityAction.STATUS_DIUBAH.name,
                summary = "Diproses otomatis: klasifikasi ${draft.category.labelId} • prioritas ${draft.priority.labelId}.",
                createdAtMillis = processTime,
            )
            dao.updateNotice(processedEntity)
            dao.insertActivity(processedLog)

            // Step 3: Langsung buat PDF & kirim otomatis ke Google Drive Webhook
            if (willUpload) {
                uploadWithAutoRetry(
                    noticeId = noticeId,
                    config = webhookConfig,
                    markDoneOnSuccess = webhookConfig.autoMarkDoneOnSend,
                    maxAttempts = AUTO_RETRY_ATTEMPTS,
                )
            }

            Result.success(dao.getNoticeById(noticeId) ?: processedEntity)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gagal memproses notice otomatis", e)
            Result.failure(e)
        }
    }

    /**
     * Flags the most recent matching captured notice as possibly deleted while preserving
     * its original captured message text. Records an activity entry only once per notice.
     */
    suspend fun markPossiblyDeletedByKeyOrSender(
        notificationKey: String,
        senderKey: String,
        reason: String,
        maxAgeMillis: Long = DEFAULT_DELETE_WINDOW_MS,
        fallbackNoticeId: String? = null,
    ): Result<NoticeItem?> = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            val sinceMillis = (now - maxAgeMillis).coerceAtLeast(0L)
            val candidate = when {
                !fallbackNoticeId.isNullOrBlank() -> dao.getNoticeById(fallbackNoticeId)
                notificationKey.isNotBlank() -> dao.getLatestByNotificationKey(
                    notificationKey = notificationKey.take(240),
                    sinceMillis = sinceMillis,
                )
                else -> null
            } ?: if (senderKey.isNotBlank()) {
                dao.getLatestBySenderSince(
                    senderKey = senderKey.take(160),
                    sinceMillis = sinceMillis,
                )
            } else {
                null
            }

            if (candidate == null) {
                return@withContext Result.success(null)
            }
            if (candidate.createdAtMillis < sinceMillis) {
                return@withContext Result.success(null)
            }
            if (candidate.possiblyDeleted) {
                return@withContext Result.success(candidate)
            }

            val cleanReason = reason.trim().take(200)
            val preservedOriginal = candidate.originalDescription.ifBlank { candidate.description }
                .take(NoticeLimits.MAX_DESCRIPTION)
            val updatedAt = maxOf(candidate.updatedAtMillis, now)

            dao.markPossiblyDeleted(
                id = candidate.id,
                detectedAtMillis = now,
                reason = cleanReason,
                originalDescription = preservedOriginal,
                updatedAtMillis = updatedAt,
            )
            dao.insertActivity(
                NoticeActivityLog(
                    id = UUID.randomUUID().toString(),
                    noticeId = candidate.id,
                    action = NoticeActivityAction.DIHAPUS_TERDETEKSI.name,
                    summary = "Kemungkinan pesan dihapus: $cleanReason"
                        .take(NoticeLimits.MAX_ACTIVITY_SUMMARY),
                    createdAtMillis = now,
                ),
            )
            Result.success(dao.getNoticeById(candidate.id))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Gagal menandai notice sebagai mungkin dihapus", e)
            Result.failure(e)
        }
    }

    /**
     * Records a notice locally in Room, then immediately generates a lightweight PDF
     * and uploads it to the configured Google Drive Webhook (if enabled).
     */
    suspend fun createNotice(
        draft: NoticeDraft,
        uploadImmediately: Boolean = true,
    ): Result<NoticeItem> = withContext(Dispatchers.IO) {
        try {
            val cleanTitle = draft.title.trim().take(NoticeLimits.MAX_TITLE)
            require(cleanTitle.isNotEmpty()) { "Judul notice wajib diisi." }

            val now = System.currentTimeMillis()
            val noticeId = UUID.randomUUID().toString()
            val webhookConfig = DriveWebhookPreferences.load(appContext)
            val willUpload = uploadImmediately && webhookConfig.isReady

            val entity = NoticeItem(
                id = noticeId,
                title = cleanTitle,
                description = draft.description.trim().take(NoticeLimits.MAX_DESCRIPTION),
                category = draft.category.name,
                priority = draft.priority.name,
                status = draft.status.name,
                source = draft.source.trim().take(NoticeLimits.MAX_SOURCE),
                followUpNote = draft.followUpNote.trim().take(NoticeLimits.MAX_FOLLOW_UP),
                dueDateMillis = draft.dueDateMillis?.takeIf { it > 0L },
                createdAtMillis = now,
                updatedAtMillis = now,
                syncStatus = if (willUpload) NoticeSyncStatus.PENDING.name else NoticeSyncStatus.LOCAL.name,
            )

            val activity = NoticeActivityLog(
                id = UUID.randomUUID().toString(),
                noticeId = noticeId,
                action = NoticeActivityAction.DIBUAT.name,
                summary = "Notice dicatat dengan prioritas ${draft.priority.labelId}.",
                createdAtMillis = now,
            )

            dao.insertNotice(entity)
            dao.insertActivity(activity)

            if (willUpload) {
                uploadWithAutoRetry(
                    noticeId = noticeId,
                    config = webhookConfig,
                    markDoneOnSuccess = webhookConfig.autoMarkDoneOnSend,
                    maxAttempts = 2,
                )
            }

            Result.success(dao.getNoticeById(noticeId) ?: entity)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menyimpan notice baru", e)
            Result.failure(e)
        }
    }

    suspend fun updateNotice(
        noticeId: String,
        draft: NoticeDraft,
    ): Result<NoticeItem> = withContext(Dispatchers.IO) {
        try {
            val existing = dao.getNoticeById(noticeId)
                ?: return@withContext Result.failure(IllegalStateException("Notice tidak ditemukan."))
            val cleanTitle = draft.title.trim().take(NoticeLimits.MAX_TITLE)
            require(cleanTitle.isNotEmpty()) { "Judul notice wajib diisi." }

            val now = System.currentTimeMillis()
            val webhookConfig = DriveWebhookPreferences.load(appContext)
            val willUpload = webhookConfig.isReady && webhookConfig.sendOnStatusChange

            val updated = existing.copy(
                title = cleanTitle,
                description = draft.description.trim().take(NoticeLimits.MAX_DESCRIPTION),
                category = draft.category.name,
                priority = draft.priority.name,
                status = draft.status.name,
                source = draft.source.trim().take(NoticeLimits.MAX_SOURCE),
                followUpNote = draft.followUpNote.trim().take(NoticeLimits.MAX_FOLLOW_UP),
                dueDateMillis = draft.dueDateMillis?.takeIf { it > 0L },
                updatedAtMillis = now,
                syncStatus = if (willUpload) NoticeSyncStatus.PENDING.name else existing.syncStatus,
            )

            val activity = NoticeActivityLog(
                id = UUID.randomUUID().toString(),
                noticeId = noticeId,
                action = NoticeActivityAction.DIPERBARUI.name,
                summary = "Detail notice diperbarui (status: ${draft.status.labelId}).",
                createdAtMillis = now,
            )

            dao.updateNotice(updated)
            dao.insertActivity(activity)

            if (willUpload) {
                uploadWithAutoRetry(
                    noticeId = noticeId,
                    config = webhookConfig,
                    markDoneOnSuccess = false,
                    maxAttempts = 2,
                )
            }

            Result.success(dao.getNoticeById(noticeId) ?: updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gagal memperbarui notice", e)
            Result.failure(e)
        }
    }

    suspend fun updateNoticeStatus(
        noticeId: String,
        newStatus: NoticeStatus,
        note: String? = null,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val existing = dao.getNoticeById(noticeId)
                ?: return@withContext Result.failure(IllegalStateException("Notice tidak ditemukan."))

            val now = System.currentTimeMillis()
            val trimmedNote = note?.trim()?.take(NoticeLimits.MAX_FOLLOW_UP)
            val webhookConfig = DriveWebhookPreferences.load(appContext)
            val willUpload = webhookConfig.isReady && webhookConfig.sendOnStatusChange

            val updated = existing.copy(
                status = newStatus.name,
                followUpNote = if (!trimmedNote.isNullOrEmpty()) trimmedNote else existing.followUpNote,
                updatedAtMillis = now,
                syncStatus = if (willUpload) NoticeSyncStatus.PENDING.name else existing.syncStatus,
            )

            val summary = if (!trimmedNote.isNullOrEmpty()) {
                "Status diubah ke ${newStatus.labelId}: $trimmedNote"
            } else {
                "Status diubah ke ${newStatus.labelId}."
            }.take(NoticeLimits.MAX_ACTIVITY_SUMMARY)

            val activity = NoticeActivityLog(
                id = UUID.randomUUID().toString(),
                noticeId = noticeId,
                action = NoticeActivityAction.STATUS_DIUBAH.name,
                summary = summary,
                createdAtMillis = now,
            )

            dao.updateNotice(updated)
            dao.insertActivity(activity)

            if (willUpload) {
                uploadWithAutoRetry(
                    noticeId = noticeId,
                    config = webhookConfig,
                    markDoneOnSuccess = false,
                    maxAttempts = 2,
                )
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gagal mengubah status notice", e)
            Result.failure(e)
        }
    }

    suspend fun addFollowUpNote(
        noticeId: String,
        note: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val existing = dao.getNoticeById(noticeId)
                ?: return@withContext Result.failure(IllegalStateException("Notice tidak ditemukan."))
            val cleanNote = note.trim().take(NoticeLimits.MAX_FOLLOW_UP)
            require(cleanNote.isNotEmpty()) { "Catatan tidak boleh kosong." }

            val now = System.currentTimeMillis()
            val webhookConfig = DriveWebhookPreferences.load(appContext)
            val willUpload = webhookConfig.isReady && webhookConfig.sendOnStatusChange

            val updated = existing.copy(
                followUpNote = cleanNote,
                updatedAtMillis = now,
                syncStatus = if (willUpload) NoticeSyncStatus.PENDING.name else existing.syncStatus,
            )

            val activity = NoticeActivityLog(
                id = UUID.randomUUID().toString(),
                noticeId = noticeId,
                action = NoticeActivityAction.CATATAN.name,
                summary = cleanNote.take(NoticeLimits.MAX_ACTIVITY_SUMMARY),
                createdAtMillis = now,
            )

            dao.updateNotice(updated)
            dao.insertActivity(activity)

            if (willUpload) {
                uploadWithAutoRetry(
                    noticeId = noticeId,
                    config = webhookConfig,
                    markDoneOnSuccess = false,
                    maxAttempts = 2,
                )
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menambah catatan tindak lanjut", e)
            Result.failure(e)
        }
    }

    suspend fun deleteNotice(noticeId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            dao.deleteNoticeById(noticeId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menghapus notice", e)
            Result.failure(e)
        }
    }

    /**
     * Automatically drains all PENDING or FAILED notices in FIFO order using a single-flight
     * mutex so concurrent network callbacks / resume events never duplicate uploads.
     */
    suspend fun uploadAllPending(): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val config = DriveWebhookPreferences.load(appContext)
        if (!config.isReady) {
            return@withContext 0 to 0
        }
        drainMutex.withLock {
            val pending = dao.getPendingSyncNotices()
            var sent = 0
            var failed = 0
            for (item in pending) {
                val result = uploadWithAutoRetry(
                    noticeId = item.id,
                    config = config,
                    markDoneOnSuccess = config.autoMarkDoneOnSend,
                    maxAttempts = 1,
                )
                if (result.ok) sent += 1 else failed += 1
            }
            sent to failed
        }
    }

    suspend fun sendTestWebhook(config: DriveWebhookConfig): WebhookUploadResult =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val sampleNotice = NoticeItem(
                id = "test_connection",
                title = "Tes Koneksi Google Drive Webhook",
                description = "File PDF vektor super ringan ini dikirim otomatis untuk memastikan URL Google Apps Script aktif dan dapat menyimpan file ke folder Drive Anda.",
                category = NoticeCategory.UMUM.name,
                priority = NoticePriority.RENDAH.name,
                status = NoticeStatus.SELESAI.name,
                source = "CatatNotice (Tes Otomatis)",
                followUpNote = "Koneksi berhasil! Setiap notifikasi baru akan langsung dicatat, diproses, dan dikirim otomatis sebagai PDF ringan.",
                createdAtMillis = now,
                updatedAtMillis = now,
            )
            val sampleLog = NoticeActivityLog(
                id = "test_log",
                noticeId = sampleNotice.id,
                action = NoticeActivityAction.DIBUAT.name,
                summary = "Pengujian kirim PDF instan ke Google Drive.",
                createdAtMillis = now,
            )
            val bytes = PdfReportGenerator.generateSingleNoticePdf(sampleNotice, listOf(sampleLog))
            val fileName = "Tes_CatatNotice_${com.example.catatan.ui.util.formatFileTimestamp(now)}.pdf"
            DriveWebhookUploader.uploadPdf(
                config = config,
                fileName = fileName,
                pdfBytes = bytes,
                title = sampleNotice.title,
                source = sampleNotice.source,
                category = sampleNotice.categoryEnum.labelId,
                priority = sampleNotice.priorityEnum.labelId,
                status = sampleNotice.statusEnum.labelId,
            )
        }

    private suspend fun uploadWithAutoRetry(
        noticeId: String,
        config: DriveWebhookConfig,
        markDoneOnSuccess: Boolean,
        maxAttempts: Int,
    ): WebhookUploadResult {
        if (!activeUploadIds.add(noticeId)) {
            return WebhookUploadResult(ok = false, errorMessage = "Sedang dikirim otomatis…")
        }
        try {
            var lastResult = WebhookUploadResult(ok = false, errorMessage = "Gagal mengirim PDF.")
            val attempts = maxAttempts.coerceAtLeast(1)
            for (attempt in 1..attempts) {
                val notice = dao.getNoticeById(noticeId)
                    ?: return WebhookUploadResult(ok = false, errorMessage = "Notice tidak ditemukan.")
                val logs = dao.getActivitiesOnce(noticeId)
                lastResult = uploadNoticePdfInternal(
                    notice = notice,
                    logs = logs,
                    config = config,
                    markDoneOnSuccess = markDoneOnSuccess,
                )
                if (lastResult.ok) return lastResult
                if (attempt < attempts) {
                    val backoffMs = RETRY_DELAYS_MS.getOrElse(attempt - 1) { 10_000L }
                    delay(backoffMs)
                }
            }
            return lastResult
        } finally {
            activeUploadIds.remove(noticeId)
        }
    }

    private suspend fun uploadNoticePdfInternal(
        notice: NoticeItem,
        logs: List<NoticeActivityLog>,
        config: DriveWebhookConfig,
        markDoneOnSuccess: Boolean,
    ): WebhookUploadResult {
        val targetStatus = if (markDoneOnSuccess) NoticeStatus.SELESAI else notice.statusEnum
        val pdfCandidate = if (markDoneOnSuccess && notice.statusEnum != NoticeStatus.SELESAI) {
            notice.copy(status = NoticeStatus.SELESAI.name)
        } else {
            notice
        }

        val pdfBytes = PdfReportGenerator.generateSingleNoticePdf(pdfCandidate, logs)
        val fileName = PdfReportGenerator.buildSingleNoticeFileName(pdfCandidate)
        val result = DriveWebhookUploader.uploadPdf(
            config = config,
            fileName = fileName,
            pdfBytes = pdfBytes,
            title = pdfCandidate.title,
            source = pdfCandidate.source,
            category = pdfCandidate.categoryEnum.labelId,
            priority = pdfCandidate.priorityEnum.labelId,
            status = targetStatus.labelId,
        )

        val now = System.currentTimeMillis()
        if (result.ok) {
            val kb = String.format(Locale.US, "%.1f", pdfBytes.size / 1024.0)
            val refreshed = dao.getNoticeById(notice.id) ?: notice
            val finalFollowUp = if (markDoneOnSuccess &&
                refreshed.followUpNote.contains("sedang dikirim otomatis", ignoreCase = true)
            ) {
                refreshed.followUpNote.replace(
                    "PDF ringan sedang dikirim otomatis ke Google Drive.",
                    "Selesai otomatis — PDF ($kb KB) terkirim ke Google Drive.",
                )
            } else {
                refreshed.followUpNote
            }

            dao.updateNotice(
                refreshed.copy(
                    status = if (markDoneOnSuccess) NoticeStatus.SELESAI.name else refreshed.status,
                    followUpNote = finalFollowUp.take(NoticeLimits.MAX_FOLLOW_UP),
                    updatedAtMillis = now,
                    syncStatus = NoticeSyncStatus.SENT.name,
                    syncError = "",
                    lastSyncedAtMillis = now,
                    remoteFileUrl = result.fileUrl.ifBlank { refreshed.remoteFileUrl },
                ),
            )
            dao.insertActivity(
                NoticeActivityLog(
                    id = UUID.randomUUID().toString(),
                    noticeId = notice.id,
                    action = NoticeActivityAction.TERKIRIM.name,
                    summary = "PDF otomatis terkirim ke Drive ($fileName, $kb KB).",
                    createdAtMillis = now,
                ),
            )
        } else {
            dao.updateSyncState(
                id = notice.id,
                syncStatus = NoticeSyncStatus.FAILED.name,
                syncError = result.errorMessage.take(200),
                syncedAtMillis = notice.lastSyncedAtMillis,
                remoteFileUrl = notice.remoteFileUrl,
            )
        }
        return result
    }

    private companion object {
        const val TAG = "NoticeRepository"
        const val AUTO_RETRY_ATTEMPTS = 3
        const val DEFAULT_DELETE_WINDOW_MS = 6L * 60L * 60L * 1000L
        val RETRY_DELAYS_MS = longArrayOf(2_000L, 6_000L)

        // Shared across Service + ViewModel instances in the same process
        val drainMutex = Mutex()
        val activeUploadIds: MutableSet<String> = ConcurrentHashMap.newKeySet()
    }
}
