package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private const val TAG = "FajarAppUpdater"
private const val UPDATES_DIR_NAME = "updates"
private const val APK_FILE_NAME = "alarm-in-update.apk"
private const val PART_FILE_NAME = "alarm-in-update.apk.part"
private const val MAX_APK_SIZE_BYTES = 200L * 1024L * 1024L
private const val MAX_JSON_SIZE_BYTES = 1024 * 1024
private const val MAX_REDIRECTS = 5
private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 30_000

data class AppUpdateInfo(
    val versionName: String,
    val versionCode: Long?,
    val releaseNotes: String,
    val apkUrl: String,
    val fileSizeBytes: Long
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data class UpToDate(val currentVersion: String) : AppUpdateState
    data class UpdateAvailable(val info: AppUpdateInfo) : AppUpdateState
    data class Downloading(
        val info: AppUpdateInfo,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateState {
        val progress: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else -1f
    }

    data class ReadyToInstall(
        val info: AppUpdateInfo,
        val apkPath: String,
        val needsPermission: Boolean = false
    ) : AppUpdateState

    data class Error(val message: String) : AppUpdateState
}

object FajarAppUpdater {

    private fun updatesDir(context: Context): File =
        File(context.applicationContext.cacheDir, UPDATES_DIR_NAME)

    private fun apkFile(context: Context): File =
        File(updatesDir(context), APK_FILE_NAME)

    private fun partFile(context: Context): File =
        File(updatesDir(context), PART_FILE_NAME)

    fun effectiveUpdateSource(savedSource: String): String =
        savedSource.trim().ifBlank { BuildConfig.DEFAULT_UPDATE_SOURCE.trim() }

    fun normalizeUpdateEndpoint(rawInput: String): String {
        val trimmed = rawInput.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""

        if (trimmed.startsWith("https://github.com/", ignoreCase = true)) {
            val parts = trimmed
                .removePrefix("https://github.com/")
                .removePrefix("HTTPS://GITHUB.COM/")
                .split("/")
                .filter { it.isNotBlank() }
            if (parts.size >= 2) {
                val owner = parts[0]
                val repo = parts[1].removeSuffix(".git")
                return "https://api.github.com/repos/$owner/$repo/releases/latest"
            }
        }

        if (trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }

        val repoPattern = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")
        if (repoPattern.matches(trimmed)) {
            return "https://api.github.com/repos/$trimmed/releases/latest"
        }

        return ""
    }

    fun deleteAllUpdateFiles(context: Context): Int {
        var deleted = 0
        val dir = updatesDir(context)
        if (!dir.exists()) return 0
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.delete()) {
                deleted++
            }
        }
        return deleted
    }

    fun cleanupInstalledOrStaleApks(context: Context) {
        val dir = updatesDir(context)
        if (!dir.exists()) return

        dir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            if (file.name.endsWith(".part")) {
                file.delete()
                return@forEach
            }
            if (file.name.endsWith(".apk")) {
                val installedCode = BuildConfig.VERSION_CODE.toLong()
                val archiveCode = readArchiveVersionCode(context, file)
                val isStale = archiveCode == null || archiveCode <= installedCode
                if (isStale) {
                    val removed = file.delete()
                    Log.i(TAG, "Cleaned up update APK (${file.name}), archiveCode=$archiveCode, installedCode=$installedCode, removed=$removed")
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun readArchiveVersionCode(context: Context, apk: File): Long? {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.PackageInfoFlags.of(0))
            } else {
                pm.getPackageArchiveInfo(apk.absolutePath, 0)
            } ?: return null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                info.versionCode.toLong()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to inspect archive APK version", e)
            null
        }
    }

    suspend fun checkForUpdate(rawSource: String): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        try {
            val endpoint = normalizeUpdateEndpoint(rawSource)
            if (endpoint.isEmpty()) {
                return@withContext Result.failure(
                    IllegalArgumentException("Isi sumber pembaruan dengan URL HTTPS yang valid.")
                )
            }

            val jsonBody = fetchHttpsText(endpoint)
            val json = JSONObject(jsonBody)

            val info = if (json.has("tag_name") && json.has("assets")) {
                parseGitHubRelease(json)
            } else {
                parseDirectManifest(json)
            }

            if (info == null) {
                return@withContext Result.failure(
                    IllegalStateException("Rilis ditemukan, tetapi tidak ada file APK yang valid.")
                )
            }

            val hasUpdate = isNewerVersion(
                remoteVersionName = info.versionName,
                remoteVersionCode = info.versionCode,
                localVersionName = BuildConfig.VERSION_NAME,
                localVersionCode = BuildConfig.VERSION_CODE.toLong()
            )
            Result.success(if (hasUpdate) info else null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Update check failed", e)
            Result.failure(e)
        }
    }

    private fun parseGitHubRelease(json: JSONObject): AppUpdateInfo? {
        val rawTag = json.optString("tag_name", "").trim()
        val versionName = rawTag.removePrefix("v").removePrefix("V").ifBlank { return null }
        val notes = json.optString("body", "").trim().ifBlank { "Pembaruan terbaru untuk aplikasi ALARM-IN." }
        val assets = json.optJSONArray("assets") ?: return null

        var bestUrl = ""
        var bestSize = 0L
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "")
            val url = asset.optString("browser_download_url", "")
            if (name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://", ignoreCase = true)) {
                bestUrl = url
                bestSize = asset.optLong("size", 0L).coerceAtLeast(0L)
                if (name.contains("release", ignoreCase = true)) {
                    break
                }
            }
        }
        if (bestUrl.isEmpty()) return null
        return AppUpdateInfo(
            versionName = versionName,
            versionCode = null,
            releaseNotes = notes,
            apkUrl = bestUrl,
            fileSizeBytes = bestSize
        )
    }

    private fun parseDirectManifest(json: JSONObject): AppUpdateInfo? {
        val versionName = json.optString("versionName", "")
            .trim()
            .removePrefix("v")
            .removePrefix("V")
            .ifBlank { return null }
        val apkUrl = json.optString("apkUrl", "").trim()
        if (!apkUrl.startsWith("https://", ignoreCase = true)) return null
        val versionCode = if (json.has("versionCode") && !json.isNull("versionCode")) {
            json.optLong("versionCode", -1L).takeIf { it > 0L }
        } else {
            null
        }
        val notes = json.optString("releaseNotes", "").trim()
            .ifBlank { "Pembaruan terbaru untuk aplikasi ALARM-IN." }
        val size = json.optLong("fileSizeBytes", 0L).coerceAtLeast(0L)
        return AppUpdateInfo(
            versionName = versionName,
            versionCode = versionCode,
            releaseNotes = notes,
            apkUrl = apkUrl,
            fileSizeBytes = size
        )
    }

    fun isNewerVersion(
        remoteVersionName: String,
        remoteVersionCode: Long?,
        localVersionName: String,
        localVersionCode: Long
    ): Boolean {
        if (remoteVersionCode != null && remoteVersionCode > 0L) {
            return remoteVersionCode > localVersionCode
        }
        return compareSemVer(remoteVersionName, localVersionName) > 0
    }

    private fun compareSemVer(a: String, b: String): Int {
        val pa = a.removePrefix("v").removePrefix("V").split(".", "-", "+")
            .mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
        val pb = b.removePrefix("v").removePrefix("V").split(".", "-", "+")
            .mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
        val maxLen = maxOf(pa.size, pb.size)
        for (i in 0 until maxLen) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    suspend fun downloadApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val dir = updatesDir(context)
        val part = partFile(context)
        val target = apkFile(context)

        try {
            if (!info.apkUrl.startsWith("https://", ignoreCase = true)) {
                return@withContext Result.failure(IllegalArgumentException("URL pembaruan harus menggunakan HTTPS."))
            }

            if (!dir.exists()) {
                dir.mkdirs()
            }
            deleteAllUpdateFiles(context)

            val connection = openHttpsWithRedirects(info.apkUrl, acceptHeader = "application/vnd.android.package-archive,*/*")
            try {
                val responseCode = connection.responseCode
                if (responseCode !in 200..299) {
                    return@withContext Result.failure(
                        IllegalStateException("Gagal mengunduh APK (HTTP $responseCode).")
                    )
                }

                val reportedTotal = connection.contentLengthLong.takeIf { it > 0L } ?: info.fileSizeBytes
                if (reportedTotal > MAX_APK_SIZE_BYTES) {
                    return@withContext Result.failure(
                        IllegalStateException("Ukuran file APK melebihi batas aman 200 MB.")
                    )
                }

                var downloaded = 0L
                var lastCallbackAt = 0L
                BufferedInputStream(connection.inputStream).use { input ->
                    FileOutputStream(part).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            downloaded += read
                            if (downloaded > MAX_APK_SIZE_BYTES) {
                                throw IllegalStateException("Ukuran unduhan APK melebihi batas aman 200 MB.")
                            }
                            output.write(buffer, 0, read)

                            val now = System.currentTimeMillis()
                            if (now - lastCallbackAt >= 120L || (reportedTotal > 0L && downloaded >= reportedTotal)) {
                                lastCallbackAt = now
                                onProgress(downloaded, reportedTotal)
                            }
                        }
                        output.flush()
                    }
                }

                if (!isValidApkZipHeader(part)) {
                    part.delete()
                    return@withContext Result.failure(
                        IllegalStateException("File yang diunduh bukan APK yang valid.")
                    )
                }

                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                onProgress(downloaded, reportedTotal.coerceAtLeast(downloaded))
                Result.success(target)
            } finally {
                connection.disconnect()
            }
        } catch (e: CancellationException) {
            part.delete()
            throw e
        } catch (e: Exception) {
            part.delete()
            Log.e(TAG, "APK download failed", e)
            Result.failure(e)
        }
    }

    private fun isValidApkZipHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        return try {
            FileInputStream(file).use { input ->
                val header = ByteArray(4)
                input.read(header) == 4 &&
                    header[0] == 0x50.toByte() && // 'P'
                    header[1] == 0x4B.toByte() && // 'K'
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun fetchHttpsText(urlString: String): String {
        val connection = openHttpsWithRedirects(
            urlString = urlString,
            acceptHeader = "application/vnd.github+json, application/json"
        )
        return try {
            val code = connection.responseCode
            if (code == 404) {
                throw IllegalStateException("Pembaruan belum tersedia pada sumber ini.")
            }
            if (code !in 200..299) {
                throw IllegalStateException("Gagal memeriksa pembaruan (HTTP $code).")
            }
            val bytes = connection.inputStream.use { stream ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = stream.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > MAX_JSON_SIZE_BYTES) {
                        throw IllegalStateException("Respons server pembaruan terlalu besar.")
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
            bytes.toString(Charsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }

    private fun openHttpsWithRedirects(urlString: String, acceptHeader: String): HttpsURLConnection {
        var currentUrl = urlString
        repeat(MAX_REDIRECTS) {
            val parsed = URL(currentUrl)
            if (!parsed.protocol.equals("https", ignoreCase = true)) {
                throw IllegalArgumentException("Koneksi pembaruan harus menggunakan HTTPS.")
            }
            val conn = (parsed.openConnection() as? HttpsURLConnection)
                ?: throw IllegalStateException("Gagal membuka koneksi HTTPS.")
            conn.instanceFollowRedirects = false
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.requestMethod = "GET"
            conn.setRequestProperty("Accept", acceptHeader)
            conn.setRequestProperty("User-Agent", "ALARM-IN-Android/${BuildConfig.VERSION_NAME}")
            conn.connect()

            val code = conn.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = conn.getHeaderField("Location").orEmpty()
                conn.disconnect()
                if (location.isBlank()) {
                    throw IllegalStateException("Redirect pembaruan tidak valid.")
                }
                currentUrl = URL(parsed, location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Terlalu banyak pengalihan URL saat memeriksa pembaruan.")
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun launchInstallUnknownAppsSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun launchApkInstaller(context: Context, apkPath: String): Result<Unit> {
        return try {
            val file = File(apkPath)
            if (!file.exists() || !isValidApkZipHeader(file)) {
                return Result.failure(IllegalStateException("File APK pembaruan tidak ditemukan atau rusak."))
            }
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch APK installer", e)
            Result.failure(e)
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.1f MB", mb)
    }
}
