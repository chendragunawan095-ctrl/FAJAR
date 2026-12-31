package com.example.catatan.backup

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class WebhookUploadResult(
    val ok: Boolean,
    val fileUrl: String = "",
    val errorMessage: String = "",
)

object DriveWebhookUploader {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun uploadPdf(
        config: DriveWebhookConfig,
        fileName: String,
        pdfBytes: ByteArray,
        title: String,
        source: String,
        category: String,
        priority: String,
        status: String,
    ): WebhookUploadResult = withContext(Dispatchers.IO) {
        val url = config.webhookUrl.trim()
        if (!DriveWebhookConfig.isValidWebhookUrl(url)) {
            return@withContext WebhookUploadResult(
                ok = false,
                errorMessage = "URL Webhook harus diawali https://",
            )
        }

        val payloadJson = JSONObject().apply {
            put("fileName", fileName)
            put("mimeType", "application/pdf")
            put("folderName", config.folderName.trim().ifBlank { "CatatNotice_Laporan" })
            put("pdfBase64", Base64.encodeToString(pdfBytes, Base64.NO_WRAP))
            put("title", title)
            put("source", source)
            put("category", category)
            put("priority", priority)
            put("status", status)
            put("sizeBytes", pdfBytes.size)
            put("sentAtMillis", System.currentTimeMillis())
        }

        val request = Request.Builder()
            .url(url)
            .post(payloadJson.toString().toRequestBody(jsonMediaType))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val friendlyError = when (response.code) {
                        401, 403 -> "HTTP ${response.code}: Akses ditolak oleh Google Apps Script. Pastikan saat Deploy → Manage deployments, 'Who has access' diatur ke 'Anyone' (bukan 'Only myself' / 'Anyone with Google account'), lalu pilih Version: New version dan Deploy ulang."
                        404 -> "HTTP 404: URL /exec tidak ditemukan. Pastikan menyalin URL Web app terbaru yang berakhiran /exec."
                        else -> "HTTP ${response.code}: gagal menghubungi Drive Webhook"
                    }
                    return@withContext WebhookUploadResult(
                        ok = false,
                        errorMessage = friendlyError,
                    )
                }

                // Parse JSON response from Apps Script if present
                if (body.trimStart().startsWith("{")) {
                    val json = JSONObject(body)
                    val ok = json.optBoolean("ok", true)
                    if (!ok) {
                        return@withContext WebhookUploadResult(
                            ok = false,
                            errorMessage = json.optString("error", "Skrip mengembalikan error"),
                        )
                    }
                    return@withContext WebhookUploadResult(
                        ok = true,
                        fileUrl = json.optString("fileUrl", ""),
                    )
                }

                WebhookUploadResult(ok = true)
            }
        } catch (e: Exception) {
            WebhookUploadResult(
                ok = false,
                errorMessage = e.localizedMessage ?: "Gagal terhubung ke internet",
            )
        }
    }
}
