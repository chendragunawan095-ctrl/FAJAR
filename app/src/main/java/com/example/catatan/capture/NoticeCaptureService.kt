package com.example.catatan.capture

import android.app.Notification
import android.app.Person
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.catatan.data.NoticeCategory
import com.example.catatan.data.NoticeDraft
import com.example.catatan.data.NoticeLimits
import com.example.catatan.data.NoticePriority
import com.example.catatan.data.NoticeRepository
import com.example.catatan.data.NoticeStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class NoticeCaptureService : NotificationListenerService() {

    private data class PostedNoticeMeta(
        val noticeId: String?,
        val senderKey: String,
        val pkg: String,
        val postedAtMillis: Long,
        val isCall: Boolean,
    )

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recentFingerprints = ConcurrentHashMap<String, Long>()
    private val recentPostedByKey = ConcurrentHashMap<String, PostedNoticeMeta>()
    private var networkCallbackRegistered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            triggerAutoDrain("network_available")
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities,
        ) {
            if (networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                triggerAutoDrain("network_validated")
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        registerNetworkMonitor()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        registerNetworkMonitor()
        triggerAutoDrain("listener_connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        // Ask Android OS to keep the listener bound automatically
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                requestRebind(ComponentName(this, NoticeCaptureService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Gagal meminta rebind otomatis", e)
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val config = AutoCapturePreferences.load(applicationContext)
        if (!config.enabled) return

        val notification = sbn.notification ?: return
        val flags = notification.flags

        if (config.ignoreGroupSummary && (flags and Notification.FLAG_GROUP_SUMMARY) != 0) {
            return
        }

        val isCall = isCallNotification(notification)
        if ((flags and Notification.FLAG_ONGOING_EVENT) != 0 && !isCall) {
            return
        }
        if (isCall && !config.captureCalls) return

        // Capture calls from ANY app (Dialer, Truecaller, WA, Telegram, Zoom, Discord, etc.)
        // when captureCalls is enabled; non-call notifications follow selectedPackages.
        val isAllowedApp = if (isCall) {
            true
        } else {
            config.captureAllApps || pkg in config.selectedPackages
        }
        if (!isAllowedApp) return

        val extras = notification.extras ?: return
        val appLabel = resolveAppLabel(pkg)
        val notificationKey = sbn.key.orEmpty()
        val now = System.currentTimeMillis()
        cleanupOldTracking(now)

        val rawTitle: String
        val rawBody: String
        val threadName: String
        val callKindLabel: String?
        val draftTitle: String
        val draftDesc: String

        if (isCall) {
            val callInfo = extractCallDetails(extras, notification, appLabel)
            rawTitle = callInfo.callerDisplay
            rawBody = callInfo.detailBody
            threadName = callInfo.callerDisplay.ifBlank { appLabel }
            callKindLabel = callInfo.kindLabel
            if (rawTitle.isBlank() && rawBody.isBlank()) return
            draftTitle = "Panggilan ${callInfo.kindLabel} $appLabel: ${callInfo.callerDisplay.ifBlank { "Tidak dikenal" }}"
                .trim()
                .take(NoticeLimits.MAX_TITLE)
            draftDesc = callInfo.detailBody.take(NoticeLimits.MAX_DESCRIPTION)
        } else {
            val extracted = extractSenderAndBody(extras)
            rawTitle = extracted.displayTitle
            rawBody = extracted.body
            threadName = extracted.threadName
            callKindLabel = null
            if (rawTitle.isBlank() && rawBody.isBlank()) return
            if (isNoiseNotification(rawTitle, rawBody)) return
            draftTitle = buildTitle(appLabel, rawTitle, rawBody, isCall = false)
            draftDesc = buildDescription(rawTitle, rawBody, isCall = false)
        }

        val senderKey = buildSenderKey(appLabel, threadName, rawTitle)

        // Path A: Replacement text indicating a deleted/unsent message
        if (!isCall && isDeletedMessagePlaceholder(rawBody)) {
            val trackedMeta = notificationKey.takeIf(String::isNotBlank)?.let { recentPostedByKey[it] }
            val deleteReason = "Pesan diganti pemberitahuan penghapusan (\"${rawBody.take(60)}\")"
            serviceScope.launch {
                try {
                    val repo = NoticeRepository(applicationContext)
                    repo.markPossiblyDeletedByKeyOrSender(
                        notificationKey = notificationKey,
                        senderKey = senderKey,
                        reason = deleteReason,
                        maxAgeMillis = DELETE_DETECTION_WINDOW_MS,
                        fallbackNoticeId = trackedMeta?.noticeId,
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "Gagal menandai pesan terhapus (teks pengganti) dari $pkg", e)
                }
            }
            return
        }

        // Deduplicate repeated updates (longer 3-min window for calls so timer ticks 00:01 -> 00:02 don't spam)
        val fingerprint = if (isCall) {
            "CALL|$pkg|${rawTitle.lowercase()}|${callKindLabel.orEmpty()}"
        } else {
            "$pkg|$rawTitle|$rawBody"
        }
        val dedupWindow = if (isCall) CALL_DEDUP_WINDOW_MS else DEDUP_WINDOW_MS
        val lastSeen = recentFingerprints[fingerprint]
        if (lastSeen != null && (now - lastSeen) < dedupWindow) {
            return
        }
        recentFingerprints[fingerprint] = now

        val sourceLabel = if (isCall) {
            "Panggilan • $appLabel"
        } else {
            "$appLabel (Otomatis)"
        }.take(NoticeLimits.MAX_SOURCE)

        val priority = detectPriority(rawTitle, rawBody, isCall, notification)
        val category = detectCategory(rawTitle, rawBody, isCall, config.defaultCategory)

        val draft = NoticeDraft(
            title = draftTitle,
            description = draftDesc,
            category = category,
            priority = priority,
            status = NoticeStatus.BARU,
            source = sourceLabel,
            followUpNote = "",
            dueDateMillis = null,
        )

        if (notificationKey.isNotBlank() && !isCall) {
            recentPostedByKey[notificationKey] = PostedNoticeMeta(
                noticeId = null,
                senderKey = senderKey,
                pkg = pkg,
                postedAtMillis = now,
                isCall = isCall,
            )
        }

        // Full zero-touch pipeline: Tercatat -> Diproses Otomatis -> PDF -> Terkirim ke Drive
        serviceScope.launch {
            try {
                val repo = NoticeRepository(applicationContext)
                repo.processAndSendAutoNotice(
                    draft = draft,
                    appLabel = appLabel,
                    isCall = isCall,
                    notificationKey = notificationKey,
                    senderKey = senderKey,
                ).onSuccess { saved ->
                    if (notificationKey.isNotBlank() && !isCall) {
                        val existing = recentPostedByKey[notificationKey]
                        if (existing == null || existing.postedAtMillis == now) {
                            recentPostedByKey[notificationKey] = PostedNoticeMeta(
                                noticeId = saved.id,
                                senderKey = senderKey,
                                pkg = pkg,
                                postedAtMillis = now,
                                isCall = false,
                            )
                        }
                    }
                }.onFailure { error ->
                    Log.w(TAG, "Gagal memproses notice otomatis dari $pkg", error)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error tak terduga saat mencatat notice otomatis", e)
            }
        }
    }

    /**
     * Path B: Heuristic deleted-message detection when a tracked messaging app retracts its
     * own notification (REASON_APP_CANCEL / REASON_APP_CANCEL_ALL). User swipes (REASON_CANCEL)
     * and user taps (REASON_CLICK) are explicitly ignored.
     */
    override fun onNotificationRemoved(
        sbn: StatusBarNotification?,
        rankingMap: RankingMap?,
        reason: Int,
    ) {
        super.onNotificationRemoved(sbn, rankingMap, reason)
        if (sbn == null) return
        if (reason != REASON_APP_CANCEL && reason != REASON_APP_CANCEL_ALL) return

        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        if (pkg !in TrackedAppsCatalog.requestedAutoCheckPackages) return

        val config = AutoCapturePreferences.load(applicationContext)
        if (!config.enabled) return

        val notification = sbn.notification ?: return
        val flags = notification.flags
        if (config.ignoreGroupSummary && (flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if (isCallNotification(notification)) return

        val notificationKey = sbn.key.orEmpty()
        val trackedMeta = notificationKey.takeIf(String::isNotBlank)?.let {
            recentPostedByKey.remove(it)
        }
        val now = System.currentTimeMillis()
        if (trackedMeta != null && (trackedMeta.isCall || now - trackedMeta.postedAtMillis > DELETE_DETECTION_WINDOW_MS)) {
            return
        }

        val extras = notification.extras
        val extracted = extras?.let { extractSenderAndBody(it) }
        val appLabel = resolveAppLabel(pkg)
        val senderKey = trackedMeta?.senderKey?.takeIf(String::isNotBlank)
            ?: if (extracted != null && (extracted.displayTitle.isNotBlank() || extracted.threadName.isNotBlank())) {
                buildSenderKey(appLabel, extracted.threadName, extracted.displayTitle)
            } else {
                ""
            }
        if (notificationKey.isBlank() && senderKey.isBlank()) return

        serviceScope.launch {
            try {
                // Allow any in-flight insert from onNotificationPosted to settle first
                if (trackedMeta != null && trackedMeta.noticeId == null) {
                    delay(350L)
                }
                val repo = NoticeRepository(applicationContext)
                repo.markPossiblyDeletedByKeyOrSender(
                    notificationKey = notificationKey,
                    senderKey = senderKey,
                    reason = "Notifikasi ditarik oleh aplikasi pengirim (mungkin dihapus atau dibaca di perangkat lain)",
                    maxAgeMillis = DELETE_DETECTION_WINDOW_MS,
                    fallbackNoticeId = trackedMeta?.noticeId,
                )
            } catch (e: Exception) {
                Log.w(TAG, "Gagal menandai notifikasi ditarik dari $pkg", e)
            }
        }
    }

    override fun onDestroy() {
        unregisterNetworkMonitor()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun triggerAutoDrain(reason: String) {
        serviceScope.launch {
            try {
                val repo = NoticeRepository(applicationContext)
                val (sent, failed) = repo.uploadAllPending()
                if (sent > 0 || failed > 0) {
                    Log.d(TAG, "Auto-drain ($reason): terkirim=$sent, gagal=$failed")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Gagal menjalankan auto-drain ($reason)", e)
            }
        }
    }

    private fun registerNetworkMonitor() {
        if (networkCallbackRegistered) return
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, networkCallback)
            networkCallbackRegistered = true
        } catch (e: Exception) {
            Log.w(TAG, "Gagal mendaftarkan pemantau jaringan", e)
        }
    }

    private fun unregisterNetworkMonitor() {
        if (!networkCallbackRegistered) return
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {
        } finally {
            networkCallbackRegistered = false
        }
    }

    private data class ExtractedNotification(
        val displayTitle: String,
        val body: String,
        val threadName: String,
    )

    /**
     * Reads sender & body cleanly including WhatsApp MessagingStyle (EXTRA_MESSAGES)
     * and stacked lines (EXTRA_TEXT_LINES) so multi-message notifications aren't lost.
     */
    private fun extractSenderAndBody(extras: Bundle): ExtractedNotification {
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?.toString()?.trim().orEmpty()
        val extraTitle = extras.getCharSequence(Notification.EXTRA_TITLE)
            ?.toString()?.trim().orEmpty()

        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?.toString()?.trim().orEmpty()
        val extraText = extras.getCharSequence(Notification.EXTRA_TEXT)
            ?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)
            ?.toString()?.trim().orEmpty()

        val messagingPair = extractLatestMessagingStyle(extras)
        val linesText = extractTextLines(extras)

        val resolvedTitle = when {
            conversationTitle.isNotBlank() && messagingPair?.first?.isNotBlank() == true &&
                conversationTitle != messagingPair.first ->
                "$conversationTitle (${messagingPair.first})"
            conversationTitle.isNotBlank() -> conversationTitle
            extraTitle.isNotBlank() -> extraTitle
            messagingPair?.first?.isNotBlank() == true -> messagingPair.first
            else -> ""
        }

        val resolvedBody = when {
            messagingPair?.second?.isNotBlank() == true -> messagingPair.second
            bigText.isNotBlank() -> bigText
            linesText.isNotBlank() -> linesText
            extraText.isNotBlank() -> extraText
            subText.isNotBlank() -> subText
            else -> ""
        }

        val threadName = conversationTitle.ifBlank {
            extraTitle.ifBlank { messagingPair?.first.orEmpty() }
        }

        return ExtractedNotification(
            displayTitle = resolvedTitle,
            body = resolvedBody,
            threadName = threadName,
        )
    }

    private fun buildSenderKey(
        appLabel: String,
        threadName: String,
        rawTitle: String,
    ): String {
        val cleanApp = appLabel.trim().ifBlank { "Aplikasi" }
        val cleanSender = threadName.trim()
            .ifBlank { rawTitle.trim() }
            .ifBlank { "Umum" }
        return "$cleanApp|$cleanSender".take(160)
    }

    private fun isDeletedMessagePlaceholder(body: String): Boolean {
        val normalized = body.trim().lowercase()
        if (normalized.isEmpty()) return false
        return DELETED_MESSAGE_PHRASES.any { normalized.contains(it) }
    }

    @Suppress("DEPRECATION")
    private fun extractLatestMessagingStyle(extras: Bundle): Pair<String, String>? {
        return try {
            val rawMessages = extras.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return null
            if (rawMessages.isEmpty()) return null
            val lastBundle = rawMessages.lastOrNull() as? Bundle ?: return null
            val text = lastBundle.getCharSequence("text")?.toString()?.trim().orEmpty()
            val senderFromPerson = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                lastBundle.getParcelable<Person>("sender_person")?.name?.toString()?.trim().orEmpty()
            } else {
                ""
            }
            val sender = senderFromPerson.ifBlank {
                lastBundle.getCharSequence("sender")?.toString()?.trim().orEmpty()
            }
            if (text.isBlank() && sender.isBlank()) null else sender to text
        } catch (_: Exception) {
            null
        }
    }

    private fun extractTextLines(extras: Bundle): String {
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES) ?: return ""
        val clean = lines.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }
        if (clean.isEmpty()) return ""
        return clean.takeLast(3).joinToString(" • ")
    }

    private fun isNoiseNotification(title: String, body: String): Boolean {
        val combined = "$title $body".lowercase()
        if (NOISE_SUBSTRINGS.any { combined.contains(it) }) return true
        // Skip pure count summaries like "3 pesan baru" / "2 new messages"
        if (COUNT_ONLY_REGEX.matches(body.trim().lowercase())) return true
        return false
    }

    private data class CallDetails(
        val callerDisplay: String,
        val kindLabel: String,
        val detailBody: String,
    )

    @Suppress("DEPRECATION")
    private fun extractCallDetails(
        extras: Bundle,
        notification: Notification,
        appLabel: String,
    ): CallDetails {
        val extraTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val extraTitleBig = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()?.trim().orEmpty()
        val extraText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
        val messagingSender = extractLatestMessagingStyle(extras)?.first?.trim().orEmpty()

        // Extract Android 12+ CallStyle Person (name + optional tel: URI number)
        var personName = ""
        var personNumber = ""
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val callPerson = extras.getParcelable<Person>(Notification.EXTRA_CALL_PERSON)
            personName = callPerson?.name?.toString()?.trim().orEmpty()
            personNumber = extractTelNumber(callPerson?.uri)
        }
        if (personName.isBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val people = extras.getParcelableArrayList<Person>(Notification.EXTRA_PEOPLE_LIST)
            val firstPerson = people?.firstOrNull { !it.name.isNullOrBlank() }
            personName = firstPerson?.name?.toString()?.trim().orEmpty()
            if (personNumber.isBlank()) {
                personNumber = extractTelNumber(firstPerson?.uri)
            }
        }

        val combinedLower = "$extraTitle $extraText $bigText $subText".lowercase()
        val kindLabel = when {
            MISSED_CALL_KEYWORDS.any { combinedLower.contains(it) } -> "Tak Terjawab"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> when (extras.getInt(Notification.EXTRA_CALL_TYPE, -1)) {
                Notification.CallStyle.CALL_TYPE_INCOMING -> "Masuk"
                Notification.CallStyle.CALL_TYPE_ONGOING -> "Berlangsung"
                Notification.CallStyle.CALL_TYPE_SCREENING -> "Disaring"
                else -> if (VIDEO_CALL_KEYWORDS.any { combinedLower.contains(it) }) "Video" else "Masuk"
            }
            VIDEO_CALL_KEYWORDS.any { combinedLower.contains(it) } -> "Video"
            else -> "Masuk"
        }

        // Prefer non-generic caller name across all standard Android call fields
        val candidateName = listOf(
            personName,
            conversationTitle,
            extraTitleBig,
            extraTitle,
            messagingSender,
            stripMissedCallPrefix(extraText),
            stripMissedCallPrefix(bigText),
        ).firstOrNull { candidate ->
            candidate.isNotBlank() && !isGenericCallLabel(candidate, appLabel)
        }.orEmpty()

        val callerDisplay = when {
            candidateName.isNotBlank() && personNumber.isNotBlank() && !candidateName.contains(personNumber) ->
                "$candidateName ($personNumber)"
            candidateName.isNotBlank() -> candidateName
            personNumber.isNotBlank() -> personNumber
            extraTitle.isNotBlank() -> extraTitle
            else -> "Tidak dikenal"
        }

        val statusDetail = when {
            bigText.isNotBlank() && !DURATION_ONLY_REGEX.matches(bigText) -> bigText
            extraText.isNotBlank() && !DURATION_ONLY_REGEX.matches(extraText) -> extraText
            subText.isNotBlank() -> subText
            else -> "Panggilan $kindLabel dari $callerDisplay melalui $appLabel."
        }

        val detailBody = buildString {
            append("Pemanggil: ").append(callerDisplay)
            append("\nAplikasi: ").append(appLabel)
            append("\nStatus: Panggilan ").append(kindLabel)
            if (statusDetail.isNotBlank() && !statusDetail.equals(callerDisplay, ignoreCase = true)) {
                append("\nDetail: ").append(statusDetail)
            }
        }

        return CallDetails(
            callerDisplay = callerDisplay,
            kindLabel = kindLabel,
            detailBody = detailBody,
        )
    }

    private fun extractTelNumber(uri: String?): String {
        if (uri.isNullOrBlank()) return ""
        return if (uri.startsWith("tel:", ignoreCase = true)) {
            android.net.Uri.decode(uri.substringAfter(':')).trim()
        } else {
            ""
        }
    }

    private fun stripMissedCallPrefix(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase()
        val prefixes = listOf(
            "panggilan tak terjawab dari ",
            "panggilan suara tak terjawab dari ",
            "panggilan video tak terjawab dari ",
            "panggilan masuk dari ",
            "panggilan dari ",
            "missed call from ",
            "missed voice call from ",
            "missed video call from ",
            "incoming call from ",
            "call from ",
        )
        for (prefix in prefixes) {
            if (lower.startsWith(prefix)) {
                return trimmed.substring(prefix.length).trim()
            }
        }
        return if (DURATION_ONLY_REGEX.matches(trimmed)) "" else trimmed
    }

    private fun isGenericCallLabel(candidate: String, appLabel: String): Boolean {
        val lower = candidate.trim().lowercase()
        if (lower.isEmpty()) return true
        if (lower == appLabel.trim().lowercase()) return true
        if (DURATION_ONLY_REGEX.matches(lower)) return true
        return GENERIC_CALL_LABELS.any { lower == it || lower.startsWith("$it ") }
    }

    private fun isCallNotification(notification: Notification): Boolean {
        if (notification.category == Notification.CATEGORY_CALL) return true
        val extras = notification.extras ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (extras.containsKey(Notification.EXTRA_CALL_TYPE) ||
                extras.containsKey(Notification.EXTRA_CALL_PERSON)
            ) {
                return true
            }
        }
        val textBlob = buildString {
            append(extras.getCharSequence(Notification.EXTRA_TITLE) ?: "")
            append(' ')
            append(extras.getCharSequence(Notification.EXTRA_TEXT) ?: "")
            append(' ')
            append(extras.getCharSequence(Notification.EXTRA_SUB_TEXT) ?: "")
        }.lowercase()
        return CALL_PHRASES.any { textBlob.contains(it) }
    }

    private fun detectPriority(
        title: String,
        body: String,
        isCall: Boolean,
        notification: Notification,
    ): NoticePriority {
        if (isCall) return NoticePriority.TINGGI
        if (notification.category == Notification.CATEGORY_ALARM ||
            notification.category == Notification.CATEGORY_ERROR
        ) {
            return NoticePriority.TINGGI
        }
        val combined = "$title $body".lowercase()
        if (HIGH_PRIORITY_KEYWORDS.any { combined.contains(it) }) {
            return NoticePriority.TINGGI
        }
        return NoticePriority.SEDANG
    }

    private fun detectCategory(
        title: String,
        body: String,
        isCall: Boolean,
        fallback: NoticeCategory,
    ): NoticeCategory {
        if (isCall) return NoticeCategory.KOORDINASI
        val combined = "$title $body".lowercase()
        return when {
            SECURITY_KEYWORDS.any { combined.contains(it) } -> NoticeCategory.KEAMANAN
            OPS_KEYWORDS.any { combined.contains(it) } -> NoticeCategory.OPERASIONAL
            else -> fallback
        }
    }

    private fun buildTitle(
        appLabel: String,
        rawTitle: String,
        rawBody: String,
        isCall: Boolean,
    ): String {
        val core = when {
            isCall && rawTitle.isNotBlank() -> "Panggilan $appLabel: $rawTitle"
            rawTitle.isNotBlank() -> "$appLabel — $rawTitle"
            else -> "$appLabel: $rawBody"
        }
        return core.trim().take(NoticeLimits.MAX_TITLE)
    }

    private fun buildDescription(
        rawTitle: String,
        rawBody: String,
        isCall: Boolean,
    ): String {
        val text = when {
            rawBody.isNotBlank() -> rawBody
            isCall -> "Notifikasi panggilan terdeteksi dari ${rawTitle.ifBlank { "aplikasi" }}."
            else -> rawTitle
        }
        return text.trim().take(NoticeLimits.MAX_DESCRIPTION)
    }

    private fun resolveAppLabel(pkg: String): String {
        TrackedAppsCatalog.friendlyNameFor(pkg)?.let { return it }
        return try {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getApplicationInfo(pkg, 0)
            }
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            pkg.substringAfterLast('.').replaceFirstChar(Char::uppercase)
        }
    }

    private fun cleanupOldTracking(now: Long) {
        if (recentFingerprints.size >= 64) {
            val iterator = recentFingerprints.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (now - entry.value > DEDUP_WINDOW_MS) {
                    iterator.remove()
                }
            }
        }
        if (recentPostedByKey.size >= 120) {
            val iterator = recentPostedByKey.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (now - entry.value.postedAtMillis > DELETE_DETECTION_WINDOW_MS) {
                    iterator.remove()
                }
            }
        }
    }

    private companion object {
        const val TAG = "NoticeCaptureService"
        const val DEDUP_WINDOW_MS = 60_000L
        const val CALL_DEDUP_WINDOW_MS = 3L * 60_000L
        const val DELETE_DETECTION_WINDOW_MS = 6L * 60L * 60L * 1000L

        val COUNT_ONLY_REGEX = Regex("""^\d+\s+(pesan baru|new messages?|obrolan|chats?)(\s+dari\s+\d+\s+obrolan)?$""")
        val DURATION_ONLY_REGEX = Regex("""^\d{1,2}:\d{2}(:\d{2})?$""")

        val DELETED_MESSAGE_PHRASES = listOf(
            "pesan ini telah dihapus",
            "anda menghapus pesan ini",
            "pesan telah dihapus",
            "pesan dihapus",
            "this message was deleted",
            "you deleted this message",
            "message was deleted",
            "message deleted",
            "unsent a message",
            "batal mengirim pesan",
            "membatalkan pengiriman pesan",
            "menarik pesan",
            "recalled a message",
        )

        val NOISE_SUBSTRINGS = listOf(
            "memeriksa pesan baru",
            "checking for new messages",
            "cadangan sedang berlangsung",
            "backup in progress",
            "whatsapp web sedang aktif",
            "whatsapp web is currently active",
            "mengunduh media",
            "mengirim pesan",
        )

        val CALL_PHRASES = listOf(
            "panggilan masuk",
            "panggilan suara",
            "panggilan video",
            "panggilan tak terjawab",
            "panggilan berlangsung",
            "missed call",
            "incoming call",
            "voice call",
            "video call",
            "ongoing call",
            "incoming voice",
            "incoming video",
            "sedang menelepon",
        )

        val MISSED_CALL_KEYWORDS = listOf(
            "tak terjawab",
            "missed call",
            "tidak terjawab",
            "missed voice",
            "missed video",
        )

        val VIDEO_CALL_KEYWORDS = listOf(
            "video call",
            "panggilan video",
        )

        val GENERIC_CALL_LABELS = listOf(
            "panggilan masuk",
            "panggilan suara",
            "panggilan video",
            "panggilan suara masuk",
            "panggilan video masuk",
            "panggilan tak terjawab",
            "panggilan berlangsung",
            "panggilan",
            "incoming call",
            "incoming voice call",
            "incoming video call",
            "missed call",
            "ongoing call",
            "voice call",
            "video call",
            "calling",
            "dialing",
            "menelepon",
            "whatsapp",
            "telegram",
            "messenger",
            "signal",
            "imo",
            "telepon",
            "phone",
        )
        val HIGH_PRIORITY_KEYWORDS = listOf(
            "urgent",
            "darurat",
            "penting",
            "segera",
            "error",
            "gagal",
            "peringatan",
            "bahaya",
        )
        val SECURITY_KEYWORDS = listOf(
            "keamanan",
            "security",
            "otp",
            "login",
            "akses",
            "bahaya",
        )
        val OPS_KEYWORDS = listOf(
            "server",
            "listrik",
            "gudang",
            "mesin",
            "sistem",
            "jaringan",
            "maint",
        )
    }
}
