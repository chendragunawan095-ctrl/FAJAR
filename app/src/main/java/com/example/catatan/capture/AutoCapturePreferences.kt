package com.example.catatan.capture

import android.content.Context
import android.content.SharedPreferences
import androidx.core.app.NotificationManagerCompat
import com.example.catatan.data.NoticeCategory

data class TrackedAppOption(
    val packageName: String,
    val displayName: String,
    val categoryHint: NoticeCategory = NoticeCategory.KOORDINASI,
)

object TrackedAppsCatalog {
    val defaultApps: List<TrackedAppOption> = listOf(
        TrackedAppOption("com.whatsapp", "WhatsApp", NoticeCategory.KOORDINASI),
        TrackedAppOption("com.whatsapp.w4b", "WhatsApp Business", NoticeCategory.KOORDINASI),
        TrackedAppOption("org.telegram.messenger", "Telegram", NoticeCategory.KOORDINASI),
        TrackedAppOption("com.facebook.orca", "Messenger FB", NoticeCategory.KOORDINASI),
        TrackedAppOption("com.facebook.mlite", "Messenger Lite", NoticeCategory.KOORDINASI),
        TrackedAppOption("com.michatapp.im", "MiChat", NoticeCategory.KOORDINASI),
        TrackedAppOption("com.michatapp.im.lite", "MiChat Lite", NoticeCategory.KOORDINASI),
        TrackedAppOption("org.thoughtcrime.securesms", "Signal - Apl perpesanan privat", NoticeCategory.KOORDINASI),
        TrackedAppOption("com.imo.android.imoimhd", "imo HD", NoticeCategory.KOORDINASI),
        TrackedAppOption("com.imo.android.imoim", "imo", NoticeCategory.KOORDINASI),
        TrackedAppOption("com.google.android.gm", "Gmail", NoticeCategory.UMUM),
        TrackedAppOption("com.google.android.apps.messaging", "Google Messages (SMS)", NoticeCategory.UMUM),
        TrackedAppOption("com.google.android.dialer", "Telepon", NoticeCategory.KOORDINASI),
        TrackedAppOption("com.instagram.android", "Instagram", NoticeCategory.UMUM),
        TrackedAppOption("jp.naver.line.android", "LINE", NoticeCategory.KOORDINASI),
    )

    val requestedAutoCheckPackages: Set<String> = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "com.facebook.orca",
        "com.facebook.mlite",
        "com.michatapp.im",
        "com.michatapp.im.lite",
        "org.thoughtcrime.securesms",
        "com.imo.android.imoimhd",
        "com.imo.android.imoim",
    )

    val defaultPackageSet: Set<String> = requestedAutoCheckPackages + setOf(
        "com.google.android.gm",
    )

    fun friendlyNameFor(packageName: String): String? =
        defaultApps.firstOrNull { it.packageName == packageName }?.displayName
}

data class AutoCaptureConfig(
    val enabled: Boolean = true,
    val captureCalls: Boolean = true,
    val captureAllApps: Boolean = false,
    val ignoreGroupSummary: Boolean = true,
    val selectedPackages: Set<String> = TrackedAppsCatalog.defaultPackageSet,
    val defaultCategory: NoticeCategory = NoticeCategory.KOORDINASI,
)

object AutoCapturePreferences {
    private const val PREFS_NAME = "catatnotice_auto_capture"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_CAPTURE_CALLS = "capture_calls"
    private const val KEY_CAPTURE_ALL = "capture_all_apps"
    private const val KEY_IGNORE_SUMMARY = "ignore_group_summary"
    private const val KEY_SELECTED_PACKAGES = "selected_packages"
    private const val KEY_DEFAULT_CATEGORY = "default_category"
    private const val KEY_CATALOG_VERSION = "catalog_migration_version"
    private const val CURRENT_CATALOG_VERSION = 2

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): AutoCaptureConfig {
        val sp = prefs(context)
        val savedVersion = sp.getInt(KEY_CATALOG_VERSION, 1)
        val storedPackages = sp.getStringSet(KEY_SELECTED_PACKAGES, null)?.toSet()
        val rawPackages = when {
            storedPackages == null -> TrackedAppsCatalog.defaultPackageSet
            savedVersion < CURRENT_CATALOG_VERSION -> storedPackages + TrackedAppsCatalog.requestedAutoCheckPackages
            else -> storedPackages
        }
        val category = NoticeCategory.fromRaw(
            sp.getString(KEY_DEFAULT_CATEGORY, NoticeCategory.KOORDINASI.name),
        )
        val config = AutoCaptureConfig(
            enabled = sp.getBoolean(KEY_ENABLED, true),
            captureCalls = sp.getBoolean(KEY_CAPTURE_CALLS, true),
            captureAllApps = sp.getBoolean(KEY_CAPTURE_ALL, false),
            ignoreGroupSummary = sp.getBoolean(KEY_IGNORE_SUMMARY, true),
            selectedPackages = rawPackages,
            defaultCategory = category,
        )
        if (storedPackages == null || savedVersion < CURRENT_CATALOG_VERSION) {
            save(context, config)
        }
        return config
    }

    fun save(context: Context, config: AutoCaptureConfig) {
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putBoolean(KEY_CAPTURE_CALLS, config.captureCalls)
            .putBoolean(KEY_CAPTURE_ALL, config.captureAllApps)
            .putBoolean(KEY_IGNORE_SUMMARY, config.ignoreGroupSummary)
            .putStringSet(KEY_SELECTED_PACKAGES, HashSet(config.selectedPackages))
            .putString(KEY_DEFAULT_CATEGORY, config.defaultCategory.name)
            .putInt(KEY_CATALOG_VERSION, CURRENT_CATALOG_VERSION)
            .apply()
    }

    fun isNotificationAccessGranted(context: Context): Boolean {
        return try {
            NotificationManagerCompat.getEnabledListenerPackages(context.applicationContext)
                .contains(context.packageName)
        } catch (_: Exception) {
            false
        }
    }
}
