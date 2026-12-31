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
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class NoticeCaptureService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recentFingerprints = ConcurrentHashMap<String, Long>()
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

        val isAllowedApp = config.captureAllApps || pkg in config.selectedPackages
        if (!isAllowedApp) return

        val extras = notification.extras ?: return
        val extracted = extractSenderAndBody(extras)
        val rawTitle = extracted.first
        val rawBody = extracted.second

        if (rawTitle.isBlank() && rawBody.isBlank()) return
        if (isNoiseNotification(rawTitle, rawBody)) return

        // Deduplicate identical repeated notification updates within 60 seconds
        val now = System.currentTimeMillis()
        cleanupOldFingerprints(now)
        val fingerprint = "$pkg|$rawTitle|$rawBody"
        val lastSeen = recentFingerprints[fingerprint]
        if (lastSeen != null && (now - lastSeen) < DEDUP_WINDOW_MS) {
            return
        }
        recentFingerprints[fingerprint] = now

        val appLabel = resolveAppLabel(pkg)
        val draftTitle = buildTitle(appLabel, rawTitle, rawBody, isCall)
        val draftDesc = buildDescription(rawTitle, rawBody, isCall)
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

        // Full zero-touch pipeline: Tercatat -> Diproses Otomatis -> PDF -> Terkirim ke Drive
        serviceScope.launch {
            try {
                val repo = NoticeRepository(applicationContext)
                repo.processAndSendAutoNotice(
                    draft = draft,
                    appLabel = appLabel,
                    isCall = isCall,
                ).onFailure { error ->
                    Log.w(TAG, "Gagal memproses notice otomatis dari $pkg", error)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error tak terduga saat mencatat notice otomatis", e)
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

    /**
     * Reads sender & body cleanly including WhatsApp MessagingStyle (EXTRA_MESSAGES)
     * and stacked lines (EXTRA_TEXT_LINES) so multi-message notifications aren't lost.
     */
    private fun extractSenderAndBody(extras: Bundle): Pair<String, String> {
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

        return resolvedTitle to resolvedBody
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

    private fun isCallNotification(notification: Notification): Boolean {
        if (notification.category == Notification.CATEGORY_CALL) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val extras = notification.extras
            if (extras?.containsKey(Notification.EXTRA_CALL_TYPE) == true) return true
        }
        val textBlob = buildString {
            append(notification.extras?.getCharSequence(Notification.EXTRA_TITLE) ?: "")
            append(' ')
            append(notification.extras?.getCharSequence(Notification.EXTRA_TEXT) ?: "")
        }.lowercase()
        return CALL_KEYWORDS.any { textBlob.contains(it) }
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

    private fun cleanupOldFingerprints(now: Long) {
        if (recentFingerprints.size < 64) return
        val iterator = recentFingerprints.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (now - entry.value > DEDUP_WINDOW_MS) {
                iterator.remove()
            }
        }
    }

    private companion object {
        const val TAG = "NoticeCaptureService"
        const val DEDUP_WINDOW_MS = 60_000L

        val COUNT_ONLY_REGEX = Regex("""^\d+\s+(pesan baru|new messages?|obrolan|chats?)(\s+dari\s+\d+\s+obrolan)?$""")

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

        val CALL_KEYWORDS = listOf(
            "panggilan",
            "missed call",
            "incoming call",
            "voice call",
            "video call",
            "telepon",
            "calling",
            "tak terjawab",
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
