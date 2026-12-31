package com.example.catatan.backup

import android.content.Context
import android.content.SharedPreferences
import com.example.BuildConfig

data class DriveWebhookConfig(
    val enabled: Boolean = true,
    val webhookUrl: String = "",
    val folderName: String = "CatatNotice_Laporan",
    val sendOnStatusChange: Boolean = true,
    val autoMarkDoneOnSend: Boolean = true,
) {
    val isReady: Boolean
        get() = enabled && isValidWebhookUrl(webhookUrl)

    companion object {
        fun isValidWebhookUrl(url: String): Boolean {
            val trimmed = url.trim()
            return trimmed.startsWith("https://") && trimmed.length > 16
        }
    }
}

object DriveWebhookPreferences {
    private const val PREFS_NAME = "catatnotice_drive_webhook"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_URL = "webhook_url"
    private const val KEY_FOLDER = "folder_name"
    private const val KEY_SEND_ON_STATUS = "send_on_status"
    private const val KEY_AUTO_MARK_DONE = "auto_mark_done"
    private const val KEY_AUTO_SAVED = "default_auto_saved"
    private const val PREFILLED_DEFAULT_URL =
        "https://script.google.com/macros/s/AKfycbyKpltAFMwYx4qE1oWKN1b3kFrFd9kjBPwCxBuQ_QX3a7gE-PXb3EAx2d-IlY59c_Oa0A/exec"

    const val APPS_SCRIPT_TEMPLATE = """function doPost(e) {
  try {
    var payload = JSON.parse(e.postData.contents);
    var folderName = payload.folderName || "CatatNotice_Laporan";
    var folders = DriveApp.getFoldersByName(folderName);
    var folder = folders.hasNext() ? folders.next() : DriveApp.createFolder(folderName);

    var bytes = Utilities.base64Decode(payload.pdfBase64);
    var blob = Utilities.newBlob(bytes, "application/pdf", payload.fileName);
    var file = folder.createFile(blob);

    return ContentService
      .createTextOutput(JSON.stringify({ ok: true, fileId: file.getId(), fileUrl: file.getUrl() }))
      .setMimeType(ContentService.MimeType.JSON);
  } catch (err) {
    return ContentService
      .createTextOutput(JSON.stringify({ ok: false, error: err.toString() }))
      .setMimeType(ContentService.MimeType.JSON);
  }
}"""

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun defaultWebhookUrl(): String =
        BuildConfig.DEFAULT_DRIVE_WEBHOOK_URL.trim()
            .takeIf { DriveWebhookConfig.isValidWebhookUrl(it) }
            ?: PREFILLED_DEFAULT_URL

    fun isLockedByDefault(): Boolean = false

    fun load(context: Context): DriveWebhookConfig {
        val sp = prefs(context)
        val hasAutoSaved = sp.getBoolean(KEY_AUTO_SAVED, false)
        val savedUrl = sp.getString(KEY_URL, null)
        val savedFolder = sp.getString(KEY_FOLDER, "CatatNotice_Laporan")
            ?.ifBlank { "CatatNotice_Laporan" } ?: "CatatNotice_Laporan"
        val savedSendOnStatus = sp.getBoolean(KEY_SEND_ON_STATUS, true)
        val savedAutoMarkDone = sp.getBoolean(KEY_AUTO_MARK_DONE, true)

        if (!hasAutoSaved && savedUrl.isNullOrBlank()) {
            val defaultConfig = DriveWebhookConfig(
                enabled = true,
                webhookUrl = defaultWebhookUrl(),
                folderName = savedFolder,
                sendOnStatusChange = savedSendOnStatus,
                autoMarkDoneOnSend = savedAutoMarkDone,
            )
            save(context, defaultConfig)
            return defaultConfig
        }

        return DriveWebhookConfig(
            enabled = sp.getBoolean(KEY_ENABLED, true),
            webhookUrl = savedUrl ?: "",
            folderName = savedFolder,
            sendOnStatusChange = savedSendOnStatus,
            autoMarkDoneOnSend = savedAutoMarkDone,
        )
    }

    fun save(context: Context, config: DriveWebhookConfig) {
        val cleanUrl = config.webhookUrl.trim()
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putString(KEY_URL, cleanUrl)
            .putString(
                KEY_FOLDER,
                config.folderName.trim().ifBlank { "CatatNotice_Laporan" },
            )
            .putBoolean(KEY_SEND_ON_STATUS, config.sendOnStatusChange)
            .putBoolean(KEY_AUTO_MARK_DONE, config.autoMarkDoneOnSend)
            .putBoolean(KEY_AUTO_SAVED, true)
            .apply()
    }
}
