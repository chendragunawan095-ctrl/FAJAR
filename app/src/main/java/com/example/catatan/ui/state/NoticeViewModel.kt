package com.example.catatan.ui.state

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.catatan.backup.DriveWebhookConfig
import com.example.catatan.backup.PdfReportGenerator
import com.example.catatan.data.NoticeActivityLog
import com.example.catatan.data.NoticeCategory
import com.example.catatan.data.NoticeDraft
import com.example.catatan.data.NoticeItem
import com.example.catatan.data.NoticePriority
import com.example.catatan.data.NoticeRepository
import com.example.catatan.data.NoticeStatus
import com.example.catatan.data.NoticeSyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class NoticeViewMode {
    TIMELINE,
    THREAD,
}

data class NoticeFilterState(
    val query: String = "",
    val status: NoticeStatus? = null,
    val priority: NoticePriority? = null,
    val category: NoticeCategory? = null,
    val onlyDeleted: Boolean = false,
)

data class NoticeThread(
    val threadKey: String,
    val appLabel: String,
    val senderName: String,
    val messages: List<NoticeItem>,
    val latestNotice: NoticeItem,
    val deletedCount: Int,
    val activeCount: Int,
    val isCallThread: Boolean,
)

data class NoticeSummary(
    val total: Int = 0,
    val newCount: Int = 0,
    val inProgressCount: Int = 0,
    val doneCount: Int = 0,
    val sentCount: Int = 0,
    val pendingOrFailedCount: Int = 0,
    val highPriorityActiveCount: Int = 0,
    val deletedCount: Int = 0,
    val categoryCounts: Map<NoticeCategory, Int> = emptyMap(),
    val priorityCounts: Map<NoticePriority, Int> = emptyMap(),
) {
    val activeCount: Int get() = newCount + inProgressCount
    val completionRatio: Float get() = if (total == 0) 0f else doneCount.toFloat() / total.toFloat()
}

sealed interface NoticeEvent {
    data class ShowMessage(val message: String, val isError: Boolean = false) : NoticeEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class NoticeViewModel(
    private val repository: NoticeRepository,
) : ViewModel() {

    private val _filters = MutableStateFlow(NoticeFilterState())
    val filters: StateFlow<NoticeFilterState> = _filters.asStateFlow()

    private val _viewMode = MutableStateFlow(NoticeViewMode.TIMELINE)
    val viewMode: StateFlow<NoticeViewMode> = _viewMode.asStateFlow()

    private val _selectedThreadKey = MutableStateFlow<String?>(null)
    val selectedThreadKey: StateFlow<String?> = _selectedThreadKey.asStateFlow()

    private val _selectedNoticeId = MutableStateFlow<String?>(null)
    val selectedNoticeId: StateFlow<String?> = _selectedNoticeId.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _isTestingWebhook = MutableStateFlow(false)
    val isTestingWebhook: StateFlow<Boolean> = _isTestingWebhook.asStateFlow()

    private val _events = MutableSharedFlow<NoticeEvent>(extraBufferCapacity = 6)
    val events: SharedFlow<NoticeEvent> = _events.asSharedFlow()

    val noticesState: StateFlow<UiState<List<NoticeItem>>> = repository.observeNotices()
        .map<List<NoticeItem>, UiState<List<NoticeItem>>> { UiState.Success(it) }
        .catch { error ->
            emit(UiState.Error(error.localizedMessage ?: "Gagal memuat data lokal."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    val selectedNoticeActivities: StateFlow<UiState<List<NoticeActivityLog>>> = _selectedNoticeId
        .flatMapLatest { noticeId ->
            if (noticeId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeActivities(noticeId)
                    .map<List<NoticeActivityLog>, UiState<List<NoticeActivityLog>>> {
                        UiState.Success(it)
                    }
                    .catch { error ->
                        emit(UiState.Error(error.localizedMessage ?: "Gagal memuat riwayat."))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    fun updateSearchQuery(query: String) {
        _filters.value = _filters.value.copy(query = query)
    }

    fun toggleStatusFilter(status: NoticeStatus?) {
        val current = _filters.value.status
        _filters.value = _filters.value.copy(status = if (current == status) null else status)
    }

    fun togglePriorityFilter(priority: NoticePriority?) {
        val current = _filters.value.priority
        _filters.value = _filters.value.copy(
            priority = if (current == priority) null else priority,
        )
    }

    fun toggleDeletedFilter() {
        _filters.value = _filters.value.copy(onlyDeleted = !_filters.value.onlyDeleted)
    }

    fun setViewMode(mode: NoticeViewMode) {
        _viewMode.value = mode
    }

    fun selectThread(threadKey: String?) {
        _selectedThreadKey.value = threadKey
    }

    fun resetFilters() {
        _filters.value = NoticeFilterState()
    }

    fun selectNotice(noticeId: String?) {
        _selectedNoticeId.value = noticeId
    }

    fun saveNotice(
        editingId: String?,
        draft: NoticeDraft,
        onSuccess: () -> Unit,
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = if (editingId.isNullOrBlank()) {
                repository.createNotice(draft, uploadImmediately = true)
            } else {
                repository.updateNotice(editingId, draft)
            }
            _isSubmitting.value = false
            result.fold(
                onSuccess = { saved ->
                    val msg = when {
                        editingId.isNullOrBlank() && saved.syncStatusEnum == NoticeSyncStatus.SENT ->
                            "Notice disimpan & PDF langsung terkirim ke Drive"
                        editingId.isNullOrBlank() && saved.syncStatusEnum == NoticeSyncStatus.FAILED ->
                            "Notice disimpan lokal (gagal kirim ke Drive)"
                        editingId.isNullOrBlank() -> "Notice berhasil disimpan"
                        saved.syncStatusEnum == NoticeSyncStatus.SENT ->
                            "Notice diperbarui & PDF terkirim ke Drive"
                        else -> "Notice berhasil diperbarui"
                    }
                    _events.tryEmit(NoticeEvent.ShowMessage(msg))
                    onSuccess()
                },
                onFailure = { error ->
                    _events.tryEmit(
                        NoticeEvent.ShowMessage(
                            "Gagal menyimpan: ${error.localizedMessage ?: "Terjadi kesalahan"}",
                            isError = true,
                        ),
                    )
                },
            )
        }
    }

    fun changeStatus(noticeId: String, newStatus: NoticeStatus) {
        viewModelScope.launch {
            repository.updateNoticeStatus(noticeId, newStatus).fold(
                onSuccess = {
                    _events.tryEmit(
                        NoticeEvent.ShowMessage("Status diubah menjadi ${newStatus.labelId}"),
                    )
                },
                onFailure = { error ->
                    _events.tryEmit(
                        NoticeEvent.ShowMessage(
                            "Gagal mengubah status: ${error.localizedMessage ?: "Coba lagi"}",
                            isError = true,
                        ),
                    )
                },
            )
        }
    }

    fun submitFollowUpNote(
        noticeId: String,
        note: String,
        onSuccess: () -> Unit,
    ) {
        if (note.isBlank() || _isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.addFollowUpNote(noticeId, note)
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    _events.tryEmit(NoticeEvent.ShowMessage("Catatan aktivitas ditambahkan"))
                    onSuccess()
                },
                onFailure = { error ->
                    _events.tryEmit(
                        NoticeEvent.ShowMessage(
                            "Gagal menambah catatan: ${error.localizedMessage ?: "Coba lagi"}",
                            isError = true,
                        ),
                    )
                },
            )
        }
    }

    fun deleteNotice(noticeId: String, onSuccess: () -> Unit) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.deleteNotice(noticeId)
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    if (_selectedNoticeId.value == noticeId) {
                        _selectedNoticeId.value = null
                    }
                    _events.tryEmit(NoticeEvent.ShowMessage("Notice dihapus"))
                    onSuccess()
                },
                onFailure = { error ->
                    _events.tryEmit(
                        NoticeEvent.ShowMessage(
                            "Gagal menghapus: ${error.localizedMessage ?: "Coba lagi"}",
                            isError = true,
                        ),
                    )
                },
            )
        }
    }

    fun drainPendingUploadsSilently() {
        viewModelScope.launch {
            repository.uploadAllPending()
        }
    }

    fun testWebhookConnection(
        config: DriveWebhookConfig,
        onResult: (ok: Boolean, message: String) -> Unit,
    ) {
        if (_isTestingWebhook.value) return
        viewModelScope.launch {
            _isTestingWebhook.value = true
            val result = repository.sendTestWebhook(config)
            _isTestingWebhook.value = false
            if (result.ok) {
                onResult(true, "Tes berhasil! File PDF contoh sudah masuk ke folder Drive Anda.")
            } else {
                onResult(false, result.errorMessage.ifBlank { "Gagal menghubungi webhook." })
            }
        }
    }

    fun shareSingleNoticePdf(context: Context, notice: NoticeItem) {
        viewModelScope.launch {
            try {
                val (fileName, bytes) = withContext(Dispatchers.IO) {
                    val logs = repository.getActivitiesOnce(notice.id)
                    PdfReportGenerator.buildSingleNoticeFileName(notice) to
                        PdfReportGenerator.generateSingleNoticePdf(notice, logs)
                }
                PdfReportGenerator.sharePdf(context, fileName, bytes)
            } catch (e: Exception) {
                _events.tryEmit(
                    NoticeEvent.ShowMessage(
                        "Gagal membuat PDF: ${e.localizedMessage ?: "Coba lagi"}",
                        isError = true,
                    ),
                )
            }
        }
    }

    fun shareSummaryPdf(context: Context) {
        viewModelScope.launch {
            try {
                val (fileName, bytes) = withContext(Dispatchers.IO) {
                    val all = repository.getAllNoticesOnce()
                    PdfReportGenerator.buildSummaryFileName() to
                        PdfReportGenerator.generateSummaryReportPdf("Laporan CatatNotice", all)
                }
                PdfReportGenerator.sharePdf(context, fileName, bytes)
            } catch (e: Exception) {
                _events.tryEmit(
                    NoticeEvent.ShowMessage(
                        "Gagal membuat laporan PDF: ${e.localizedMessage ?: "Coba lagi"}",
                        isError = true,
                    ),
                )
            }
        }
    }

    suspend fun buildSummaryPdfBytes(): ByteArray = withContext(Dispatchers.IO) {
        val all = repository.getAllNoticesOnce()
        PdfReportGenerator.generateSummaryReportPdf("Laporan CatatNotice", all)
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5000L

        fun computeSummary(notices: List<NoticeItem>): NoticeSummary {
            val categoryCounts = NoticeCategory.entries.associateWith { cat ->
                notices.count { it.categoryEnum == cat }
            }
            val priorityCounts = NoticePriority.entries.associateWith { prio ->
                notices.count { it.priorityEnum == prio }
            }
            return NoticeSummary(
                total = notices.size,
                newCount = notices.count { it.statusEnum == NoticeStatus.BARU },
                inProgressCount = notices.count { it.statusEnum == NoticeStatus.DIPROSES },
                doneCount = notices.count { it.statusEnum == NoticeStatus.SELESAI },
                sentCount = notices.count { it.syncStatusEnum == NoticeSyncStatus.SENT },
                pendingOrFailedCount = notices.count {
                    it.syncStatusEnum == NoticeSyncStatus.PENDING ||
                        it.syncStatusEnum == NoticeSyncStatus.FAILED
                },
                highPriorityActiveCount = notices.count {
                    it.priorityEnum == NoticePriority.TINGGI && it.statusEnum != NoticeStatus.SELESAI
                },
                deletedCount = notices.count { it.possiblyDeleted },
                categoryCounts = categoryCounts,
                priorityCounts = priorityCounts,
            )
        }

        fun filterNotices(
            notices: List<NoticeItem>,
            filters: NoticeFilterState,
        ): List<NoticeItem> {
            val q = filters.query.trim().lowercase()
            return notices.filter { item ->
                val matchesStatus = filters.status == null || item.statusEnum == filters.status
                val matchesPriority =
                    filters.priority == null || item.priorityEnum == filters.priority
                val matchesCategory =
                    filters.category == null || item.categoryEnum == filters.category
                val matchesDeleted = !filters.onlyDeleted || item.possiblyDeleted
                val matchesQuery = q.isEmpty() ||
                    item.title.lowercase().contains(q) ||
                    item.description.lowercase().contains(q) ||
                    item.originalDescription.lowercase().contains(q) ||
                    item.deletedReason.lowercase().contains(q) ||
                    item.source.lowercase().contains(q) ||
                    item.followUpNote.lowercase().contains(q)
                matchesStatus && matchesPriority && matchesCategory && matchesDeleted && matchesQuery
            }
        }

        fun parseThreadMeta(notice: NoticeItem): Pair<String, String> {
            if (notice.senderKey.contains('|')) {
                val app = notice.senderKey.substringBefore('|').trim().ifBlank { "Catatan" }
                val sender = notice.senderKey.substringAfter('|').trim().ifBlank { "Umum" }
                return app to sender
            }
            val title = notice.title.trim()
            val source = notice.source.trim()
            return when {
                title.startsWith("Panggilan ") && title.contains(':') -> {
                    val app = title.removePrefix("Panggilan ").substringBefore(':').trim()
                    val sender = title.substringAfter(':').trim().ifBlank { "Panggilan" }
                    app to sender
                }
                title.contains(" — ") -> {
                    val app = title.substringBefore(" — ").trim()
                    val rawSender = title.substringAfter(" — ").trim()
                    // Collapse group message "Group (Member)" -> "Group" for cohesive threads
                    val normalizedSender = if (rawSender.endsWith(")") && rawSender.contains(" (")) {
                        rawSender.substringBeforeLast(" (").trim().ifBlank { rawSender }
                    } else {
                        rawSender.ifBlank { "Umum" }
                    }
                    app to normalizedSender
                }
                source.isNotBlank() -> {
                    val cleanApp = source
                        .removePrefix("Panggilan • ")
                        .removeSuffix(" (Otomatis)")
                        .trim()
                        .ifBlank { "Catatan" }
                    val cleanSender = title.substringBefore(':').trim().ifBlank { cleanApp }
                    cleanApp to cleanSender
                }
                else -> "Catatan Manual" to title.ifBlank { "Umum" }
            }
        }

        fun threadKeyFor(notice: NoticeItem): String {
            val (app, sender) = parseThreadMeta(notice)
            return "$app|$sender"
        }

        fun groupIntoThreads(notices: List<NoticeItem>): List<NoticeThread> {
            if (notices.isEmpty()) return emptyList()
            return notices
                .groupBy { threadKeyFor(it) }
                .map { (key, items) ->
                    val chronological = items.sortedBy { it.createdAtMillis }
                    val latest = items.maxBy { maxOf(it.updatedAtMillis, it.createdAtMillis) }
                    val (app, sender) = parseThreadMeta(latest)
                    NoticeThread(
                        threadKey = key,
                        appLabel = app,
                        senderName = sender,
                        messages = chronological,
                        latestNotice = latest,
                        deletedCount = items.count { it.possiblyDeleted },
                        activeCount = items.count { it.statusEnum != NoticeStatus.SELESAI },
                        isCallThread = items.all {
                            it.source.startsWith("Panggilan •") || it.title.startsWith("Panggilan ")
                        },
                    )
                }
                .sortedByDescending { maxOf(it.latestNotice.updatedAtMillis, it.latestNotice.createdAtMillis) }
        }
    }
}
