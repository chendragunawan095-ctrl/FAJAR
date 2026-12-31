package com.example.data

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "FajarAiRepo"
private const val INTERACTIONS_URL = "https://generativelanguage.googleapis.com/v1beta/interactions"
private const val GENERATE_CONTENT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
private const val FAST_MODEL = "gemini-3.5-flash-lite"
private const val SECONDARY_MODEL = "gemini-4-hydrogen"
private const val FAST_TIMEOUT_MS = 10_000L
private const val FALLBACK_TIMEOUT_MS = 14_000L
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

private val RETRYABLE_HTTP_CODES = setOf(404, 408, 429, 500, 502, 503, 504)

class FajarAiRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(14, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private suspend fun executeCancellable(request: Request): Pair<Int, String> =
        suspendCancellableCoroutine { cont ->
            val call = client.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        val body = try {
                            res.body?.string().orEmpty()
                        } catch (e: IOException) {
                            if (cont.isActive) cont.resumeWithException(e)
                            return
                        }
                        if (cont.isActive) {
                            cont.resume(res.code to body)
                        }
                    }
                }
            })
        }

    private val fajarSystemInstruction =
        "Anda adalah ALARM-IN, asisten alarm pintar yang hangat, tenang, elegan, dan fasih berbahasa Indonesia. " +
            "Berikan respons yang alami, ringkas, menenangkan, dan relevan dengan konteks pengguna di Indonesia. " +
            "Selalu kembalikan JSON murni tanpa teks tambahan atau blok markdown."

    private val musicSchema: JSONObject
        get() = JSONObject()
            .put("type", "object")
            .put(
                "properties",
                JSONObject().put(
                    "tracks",
                    JSONObject()
                        .put("type", "array")
                        .put("description", "Daftar 5 rekomendasi musik yang beragam")
                        .put(
                            "items",
                            JSONObject()
                                .put("type", "object")
                                .put(
                                    "properties",
                                    JSONObject()
                                        .put("title", JSONObject().put("type", "string").put("description", "Judul lagu asli yang relevan"))
                                        .put("artist", JSONObject().put("type", "string").put("description", "Nama penyanyi atau musisi"))
                                        .put("genre", JSONObject().put("type", "string").put("description", "Genre singkat"))
                                        .put("mood", JSONObject().put("type", "string").put("description", "Nuansa musik singkat"))
                                        .put("bpm", JSONObject().put("type", "integer").put("description", "Perkiraan tempo BPM antara 45 dan 160"))
                                        .put("reason", JSONObject().put("type", "string").put("description", "Alasan singkat 1 kalimat dalam bahasa Indonesia"))
                                        .put("searchQuery", JSONObject().put("type", "string").put("description", "Kueri pencarian berisi judul dan artis"))
                                )
                        )
                )
            )
            .put("required", JSONArray().put("tracks"))

    private val briefingSchema: JSONObject
        get() = JSONObject()
            .put("type", "object")
            .put(
                "properties",
                JSONObject()
                    .put("headline", JSONObject().put("type", "string").put("description", "Judul sapaan singkat 3-6 kata dalam bahasa Indonesia"))
                    .put("spokenScript", JSONObject().put("type", "string").put("description", "Naskah suara sapaan bangun tidur alami dalam bahasa Indonesia, 2-4 kalimat tanpa emoji atau markdown"))
                    .put("affirmation", JSONObject().put("type", "string").put("description", "Satu kalimat afirmasi positif singkat dalam bahasa Indonesia"))
            )
            .put("required", JSONArray().put("headline").put("spokenScript").put("affirmation"))

    private val sleepInsightSchema: JSONObject
        get() = JSONObject()
            .put("type", "object")
            .put(
                "properties",
                JSONObject()
                    .put("summary", JSONObject().put("type", "string").put("description", "Ringkasan pola tidur pengguna dalam bahasa Indonesia, 1-2 kalimat"))
                    .put("recommendation", JSONObject().put("type", "string").put("description", "Saran praktis dan menenangkan untuk kualitas tidur, 2 kalimat"))
                    .put("optimalBedtime", JSONObject().put("type", "string").put("description", "Jam tidur ideal dalam format HH:mm"))
            )
            .put("required", JSONArray().put("summary").put("recommendation").put("optimalBedtime"))

    private class RetryableAiException(message: String, cause: Throwable? = null) : IOException(message, cause)

    private fun requireApiKey(): String {
        val key = BuildConfig.GEMINI_API_KEY.trim()
        if (key.isEmpty()) {
            throw IllegalStateException(
                "GEMINI_API_KEY belum diatur. Isi API key di panel Secrets AI Studio atau GitHub Actions Secret, lalu build ulang APK."
            )
        }
        return key
    }

    private fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start >= 0 && end > start) {
            return trimmed.substring(start, end + 1)
        }
        return trimmed
    }

    private fun extractTextFromContentArray(contentArray: JSONArray?): String {
        if (contentArray == null) return ""
        return buildString {
            for (j in 0 until contentArray.length()) {
                val part = contentArray.optJSONObject(j) ?: continue
                val partType = part.optString("type", "")
                if (partType.equals("thought", ignoreCase = true) || part.optBoolean("thought", false)) {
                    continue
                }
                val partText = part.optString("text", "")
                if (partText.isNotBlank()) append(partText)
            }
        }.trim()
    }

    private fun extractTextFromItemsArray(items: JSONArray?): String {
        if (items == null) return ""
        val preferred = StringBuilder()
        val fallback = StringBuilder()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val itemType = item.optString("type", "")
            if (itemType.equals("thought", ignoreCase = true) || item.optBoolean("thought", false)) {
                continue
            }
            val directText = item.optString("text", "")
            val contentText = extractTextFromContentArray(item.optJSONArray("content"))
            val chunk = if (contentText.isNotBlank()) contentText else directText
            if (chunk.isBlank()) continue
            if (itemType.equals("model_output", ignoreCase = true) ||
                itemType.equals("text", ignoreCase = true) ||
                itemType.equals("message", ignoreCase = true)
            ) {
                preferred.append(chunk)
            } else {
                fallback.append(chunk)
            }
        }
        return if (preferred.isNotBlank()) preferred.toString().trim() else fallback.toString().trim()
    }

    private fun extractInteractionsText(rawBody: String): String {
        val root = JSONObject(rawBody)

        // 1. SDK convenience field if present
        val direct = root.optString("output_text", "")
        if (direct.isNotBlank()) return direct.trim()

        // 2. Modern Interactions API response: steps[].content[].text
        val fromSteps = extractTextFromItemsArray(root.optJSONArray("steps"))
        if (fromSteps.isNotBlank()) return fromSteps

        // 3. Alternative Interactions API response: outputs[].content[].text or outputs[].text
        val fromOutputs = extractTextFromItemsArray(root.optJSONArray("outputs"))
        if (fromOutputs.isNotBlank()) return fromOutputs

        // 4. Single output object shape
        val singleOutput = root.optJSONObject("output")
        if (singleOutput != null) {
            val fromSingleContent = extractTextFromContentArray(singleOutput.optJSONArray("content"))
            if (fromSingleContent.isNotBlank()) return fromSingleContent
            val fromSingleText = singleOutput.optString("text", "")
            if (fromSingleText.isNotBlank()) return fromSingleText.trim()
        }

        // 5. Fallback if server returned candidates[] shape
        val fromCandidates = extractGenerateContentText(rawBody)
        if (fromCandidates.isNotBlank()) return fromCandidates

        // 6. Top-level text field fallback
        return root.optString("text", "").trim()
    }

    private fun extractGenerateContentText(rawBody: String): String {
        return JSONObject(rawBody)
            .optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.let { parts ->
                buildString {
                    for (i in 0 until parts.length()) {
                        val chunk = parts.optJSONObject(i)?.optString("text").orEmpty()
                        if (chunk.isNotEmpty()) append(chunk)
                    }
                }
            }
            .orEmpty()
            .trim()
    }

    private fun formatHttpError(code: Int, modelName: String, rawBody: String): String {
        val apiMessage = runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        return when (code) {
            400 -> if (apiMessage.contains("API key", ignoreCase = true)) {
                "GEMINI_API_KEY tidak valid. Periksa kembali nilai secret Anda."
            } else {
                "Permintaan AI ditolak (HTTP 400). ${apiMessage.ifBlank { "Coba ulangi lagi." }}"
            }
            401, 403 -> "Akses Gemini API ditolak (HTTP $code). Pastikan GEMINI_API_KEY valid dan aktif."
            404 -> "Model AI '$modelName' tidak tersedia (HTTP 404)."
            else -> "Gagal menghubungi Gemini API (HTTP $code). ${apiMessage.take(120)}"
        }
    }

    private suspend fun callInteractionsApi(
        modelName: String,
        apiKey: String,
        prompt: String,
        schema: JSONObject,
        includeSchema: Boolean
    ): String = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("model", modelName)
            .put("system_instruction", fajarSystemInstruction)
            .put("input", prompt)

        if (includeSchema) {
            payload.put(
                "response_format",
                JSONObject()
                    .put("type", "text")
                    .put("mime_type", "application/json")
                    .put("schema", schema)
            )
        }

        val request = Request.Builder()
            .url(INTERACTIONS_URL)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val (code, rawBody) = executeCancellable(request)
        if (code !in 200..299) {
            if (code == 400 && includeSchema && (
                    rawBody.contains("response_format", ignoreCase = true) ||
                        rawBody.contains("schema", ignoreCase = true)
                    )
            ) {
                throw RetryableAiException("response_format rejected, retry without schema")
            }
            if (code in RETRYABLE_HTTP_CODES) {
                throw RetryableAiException(formatHttpError(code, modelName, rawBody))
            }
            throw IllegalStateException(formatHttpError(code, modelName, rawBody))
        }

        val extracted = extractInteractionsText(rawBody)
        if (extracted.isBlank()) {
            val keys = runCatching {
                JSONObject(rawBody).keys().asSequence().joinToString(",")
            }.getOrDefault("unknown")
            Log.w(TAG, "Empty Interactions response from $modelName; keys=[$keys]")
            throw RetryableAiException("Respons AI kosong ($modelName). Silakan coba lagi.")
        }
        extractJsonObject(extracted)
    }

    private suspend fun callGenerateContentApi(
        modelName: String,
        apiKey: String,
        prompt: String,
        schema: JSONObject,
        maxTokens: Int
    ): String = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", fajarSystemInstruction))
                )
            )
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("responseSchema", schema)
                    .put("maxOutputTokens", maxTokens)
            )

        val request = Request.Builder()
            .url("$GENERATE_CONTENT_BASE_URL/$modelName:generateContent")
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val (code, rawBody) = executeCancellable(request)
        if (code !in 200..299) {
            if (code in RETRYABLE_HTTP_CODES) {
                throw RetryableAiException(formatHttpError(code, modelName, rawBody))
            }
            throw IllegalStateException(formatHttpError(code, modelName, rawBody))
        }

        val text = extractJsonObject(extractGenerateContentText(rawBody))
        if (text.isBlank()) {
            throw RetryableAiException("Respons AI kosong ($modelName). Silakan coba lagi.")
        }
        text
    }

    private suspend fun requestJsonWithFallback(
        prompt: String,
        schema: JSONObject,
        maxTokens: Int = 1024
    ): String {
        val apiKey = requireApiKey()
        val jsonPrompt = "$prompt\n\nKembalikan hanya satu objek JSON valid sesuai struktur: $schema"
        val attempts: List<Triple<String, Long, suspend () -> String>> = listOf(
            Triple("interactions:$FAST_MODEL", FAST_TIMEOUT_MS) {
                callInteractionsApi(FAST_MODEL, apiKey, prompt, schema, includeSchema = true)
            },
            Triple("generateContent:$FAST_MODEL", FAST_TIMEOUT_MS) {
                callGenerateContentApi(FAST_MODEL, apiKey, prompt, schema, maxTokens)
            },
            Triple("interactions-plain:$FAST_MODEL", FAST_TIMEOUT_MS) {
                callInteractionsApi(FAST_MODEL, apiKey, jsonPrompt, schema, includeSchema = false)
            },
            Triple("interactions:$SECONDARY_MODEL", FALLBACK_TIMEOUT_MS) {
                callInteractionsApi(SECONDARY_MODEL, apiKey, prompt, schema, includeSchema = true)
            }
        )

        var lastError: Exception? = null
        for ((label, timeoutMs, call) in attempts) {
            try {
                return withTimeout(timeoutMs) { call() }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "$label timed out after ${timeoutMs}ms", e)
                lastError = e
            } catch (e: CancellationException) {
                throw e
            } catch (e: RetryableAiException) {
                Log.w(TAG, "$label failed (retryable): ${e.message}")
                lastError = e
            } catch (e: IOException) {
                Log.w(TAG, "$label network error: ${e.message}")
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Gagal menghubungi layanan AI.")
    }

    suspend fun generateMusicRecommendations(
        moodLabel: String,
        customNote: String,
        recentSleepMinutes: Int?
    ): List<MusicRecommendation> {
        val sleepContext = recentSleepMinutes?.let {
            val h = it / 60
            val m = it % 60
            "Durasi tidur terakhir pengguna sekitar $h jam $m menit."
        } ?: "Belum ada catatan durasi tidur terbaru."

        val extra = if (customNote.isNotBlank()) "Permintaan tambahan pengguna: $customNote." else ""
        val prompt = """
            Rekomendasikan 5 lagu nyata untuk suasana "$moodLabel".
            $sleepContext
            $extra
            Sertakan perpaduan musisi Indonesia yang populer/indie dan musisi internasional yang cocok.
            Pastikan field bpm berada di antara 45 hingga 160 dan alasan ditulis dalam bahasa Indonesia yang elegan dan ringkas.
        """.trimIndent()

        val jsonText = requestJsonWithFallback(prompt, musicSchema, maxTokens = 1536)
        val root = JSONObject(jsonText)
        val array = root.getJSONArray("tracks")
        return (0 until array.length()).mapNotNull { idx ->
            val item = array.optJSONObject(idx) ?: return@mapNotNull null
            val title = item.optString("title").trim()
            val artist = item.optString("artist").trim()
            if (title.isEmpty() || artist.isEmpty()) return@mapNotNull null
            MusicRecommendation(
                title = title,
                artist = artist,
                genre = item.optString("genre", "Akustik").trim().ifEmpty { "Akustik" },
                mood = item.optString("mood", moodLabel).trim().ifEmpty { moodLabel },
                bpm = item.optInt("bpm", 82).coerceIn(30, 220),
                reason = item.optString("reason").trim(),
                searchQuery = item.optString("searchQuery", "$title $artist").trim()
                    .ifEmpty { "$title $artist" }
            )
        }
    }

    suspend fun generateMorningBriefing(
        userName: String,
        currentTimeText: String,
        nextAlarmText: String?,
        lastSleepSummary: String?,
        persona: VoicePersona = VoicePersona.LEMBUT,
        weatherText: String? = null,
        routineText: String? = null
    ): MorningBriefing {
        val greetingName = userName.trim().ifEmpty { "Sahabat" }
        val styleInstruction = when (persona) {
            VoicePersona.LEMBUT ->
                "Gaya suara: LEMBUT, hangat, menenangkan, penuh perhatian."
            VoicePersona.TEGAS ->
                "Gaya suara: TEGAS, disiplin, langsung membangunkan seperti pelatih atau teman akrab (boleh pakai gaya 'woi bangun woi, udah pagi ini' yang tegas tapi tetap ramah tanpa kata kasar)."
            VoicePersona.LUCU ->
                "Gaya suara: LUCU, ceria, penuh candaan receh ala Indonesia yang bikin senyum saat baru bangun tidur."
            VoicePersona.ABSURD ->
                "Gaya suara: ABSURD, acak, kocak, tidak terduga ala humor internet Indonesia (misal analogi kucing, sendal, gravitasi kasur, atau rapat awan) agar langsung bikin kaget sekaligus tertawa."
        }
        val weatherLine = if (!weatherText.isNullOrBlank()) "Cuaca saat ini: $weatherText." else ""
        val routineLine = if (!routineText.isNullOrBlank()) "Agenda/rutinitas pagi pengguna: $routineText." else ""
        val prompt = """
            Buat sapaan suara alarm untuk pengguna bernama "$greetingName" pada pukul $currentTimeText.
            $styleInstruction
            Alarm berikutnya: ${nextAlarmText ?: "belum ada alarm aktif"}.
            Catatan tidur terakhir: ${lastSleepSummary ?: "belum tercatat"}.
            $weatherLine
            $routineLine
            Tulis naskah `spokenScript` dalam bahasa Indonesia alami yang enak dibacakan oleh Text-to-Speech (2-3 kalimat, tanpa emoji, tanpa markdown, tanpa kata kasar).
        """.trimIndent()

        val jsonText = requestJsonWithFallback(prompt, briefingSchema, maxTokens = 512)
        val root = JSONObject(jsonText)
        return MorningBriefing(
            headline = root.optString("headline", "Waktunya Bangun!").trim(),
            spokenScript = root.optString("spokenScript").trim(),
            affirmation = root.optString("affirmation").trim()
        )
    }

    suspend fun generateAlarmGreeting(
        persona: VoicePersona,
        label: String,
        hour: Int,
        minute: Int
    ): String {
        val styleInstruction = when (persona) {
            VoicePersona.LEMBUT -> "Lembut, tenang, hangat, sopan."
            VoicePersona.TEGAS -> "Tegas, semangat, to the point, membangunkan dengan gaya akrab seperti 'woi bangun woi dah pagi ini!' tanpa kata kasar."
            VoicePersona.LUCU -> "Lucu, receh, kocak, menyindir kasur/bantal dengan hangat."
            VoicePersona.ABSURD -> "Super absurd, random, kocak tak terduga ala humor Indonesia yang bikin langsung melek dan ketawa."
        }
        val prompt = """
            Buat 1 kalimat atau 2 kalimat pendek naskah alarm suara bahasa Indonesia untuk jam %02d:%02d dengan label "$label".
            Gaya bicara: $styleInstruction
            Isi `spokenScript` tanpa emoji, tanpa tanda bintang/markdown, maksimal 220 karakter agar pas dibacakan alarm suara.
        """.format(hour, minute).trimIndent()

        val jsonText = requestJsonWithFallback(prompt, briefingSchema, maxTokens = 256)
        return JSONObject(jsonText).optString("spokenScript").trim().take(400)
    }

    suspend fun generateSleepInsight(
        sessions: List<SleepSession>,
        targetSleepMinutes: Int
    ): SleepInsight {
        val targetHours = targetSleepMinutes / 60
        val sessionText = if (sessions.isEmpty()) {
            "Pengguna belum memiliki riwayat tidur tercatat. Berikan saran awal yang hangat untuk mulai membangun rutinitas tidur teratur."
        } else {
            sessions.take(7).joinToString("\n") { s ->
                "- Durasi ${s.durationMinutes} menit, kualitas ${s.quality}/5, mood bangun: ${s.mood}"
            }
        }
        val prompt = """
            Analisis pola tidur pengguna dengan target harian $targetHours jam ($targetSleepMinutes menit).
            Riwayat tidur terbaru:
            $sessionText
            Berikan ringkasan yang empatik, 1 saran praktis dalam bahasa Indonesia, dan saran jam tidur optimal (format HH:mm).
        """.trimIndent()

        val jsonText = requestJsonWithFallback(prompt, sleepInsightSchema, maxTokens = 512)
        val root = JSONObject(jsonText)
        return SleepInsight(
            summary = root.optString("summary").trim(),
            recommendation = root.optString("recommendation").trim(),
            optimalBedtime = root.optString("optimalBedtime", "22:30").trim()
        )
    }
}
