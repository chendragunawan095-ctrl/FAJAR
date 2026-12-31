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
            .orEmpty()

    fun isLockedByDefault(): Boolean = defaultWebhookUrl().isNotBlank()

    fun load(context: Context): DriveWebhookConfig {
        val bakedDefault = defaultWebhookUrl()
        if (bakedDefault.isNotBlank()) {
            return DriveWebhookConfig(
                enabled = true,
                webhookUrl = bakedDefault,
                folderName = "CatatNotice_Laporan",
                sendOnStatusChange = true,
                autoMarkDoneOnSend = true,
            )
        }
        val sp = prefs(context)
        return DriveWebhookConfig(
            enabled = sp.getBoolean(KEY_ENABLED, true),
            webhookUrl = sp.getString(KEY_URL, "") ?: "",
            folderName = sp.getString(KEY_FOLDER, "CatatNotice_Laporan")
                ?.ifBlank { "CatatNotice_Laporan" } ?: "CatatNotice_Laporan",
            sendOnStatusChange = sp.getBoolean(KEY_SEND_ON_STATUS, true),
            autoMarkDoneOnSend = sp.getBoolean(KEY_AUTO_MARK_DONE, true),
        )
    }

    fun save(context: Context, config: DriveWebhookConfig) {
        if (isLockedByDefault()) return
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
            .apply()
    }
}
