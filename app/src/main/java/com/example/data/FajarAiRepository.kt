package com.example.data

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "FajarAiRepo"
private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
private const val PRIMARY_MODEL = "gemini-2.5-flash"
private const val FALLBACK_MODEL = "gemini-2.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

private val TRANSIENT_HTTP_CODES = setOf(408, 429, 500, 502, 503, 504)

class FajarAiRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val fajarSystemInstruction =
        "Anda adalah ALARM-IN, asisten alarm pintar yang hangat, tenang, elegan, dan fasih berbahasa Indonesia. " +
            "Berikan respons yang alami, ringkas, menenangkan, dan relevan dengan konteks pengguna di Indonesia."

    private val musicSchema: JSONObject
        get() = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject().put(
                    "tracks",
                    JSONObject()
                        .put("type", "ARRAY")
                        .put("description", "Daftar 5 rekomendasi musik yang beragam")
                        .put(
                            "items",
                            JSONObject()
                                .put("type", "OBJECT")
                                .put(
                                    "properties",
                                    JSONObject()
                                        .put("title", JSONObject().put("type", "STRING").put("description", "Judul lagu asli yang relevan"))
                                        .put("artist", JSONObject().put("type", "STRING").put("description", "Nama penyanyi atau musisi"))
                                        .put("genre", JSONObject().put("type", "STRING").put("description", "Genre singkat"))
                                        .put("mood", JSONObject().put("type", "STRING").put("description", "Nuansa musik singkat"))
                                        .put("bpm", JSONObject().put("type", "INTEGER").put("description", "Perkiraan tempo BPM antara 45 dan 160"))
                                        .put("reason", JSONObject().put("type", "STRING").put("description", "Alasan singkat 1 kalimat dalam bahasa Indonesia"))
                                        .put("searchQuery", JSONObject().put("type", "STRING").put("description", "Kueri pencarian berisi judul dan artis"))
                                )
                        )
                )
            )

    private val briefingSchema: JSONObject
        get() = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("headline", JSONObject().put("type", "STRING").put("description", "Judul sapaan singkat 3-6 kata dalam bahasa Indonesia"))
                    .put("spokenScript", JSONObject().put("type", "STRING").put("description", "Naskah suara sapaan bangun tidur alami dalam bahasa Indonesia, 2-4 kalimat tanpa emoji atau markdown"))
                    .put("affirmation", JSONObject().put("type", "STRING").put("description", "Satu kalimat afirmasi positif singkat dalam bahasa Indonesia"))
            )

    private val sleepInsightSchema: JSONObject
        get() = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("summary", JSONObject().put("type", "STRING").put("description", "Ringkasan pola tidur pengguna dalam bahasa Indonesia, 1-2 kalimat"))
                    .put("recommendation", JSONObject().put("type", "STRING").put("description", "Saran praktis dan menenangkan untuk kualitas tidur, 2 kalimat"))
                    .put("optimalBedtime", JSONObject().put("type", "STRING").put("description", "Jam tidur ideal dalam format HH:mm"))
            )

    private class TransientAiException(message: String, cause: Throwable? = null) : IOException(message, cause)

    private fun requireApiKey(): String {
        val key = BuildConfig.GEMINI_API_KEY.trim()
        if (key.isEmpty()) {
            throw IllegalStateException(
                "GEMINI_API_KEY belum diatur. Isi API key di panel Secrets AI Studio atau GitHub Actions Secret, lalu build ulang APK."
            )
        }
        return key
    }

    private suspend fun callGeminiJson(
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
            .url("$GEMINI_BASE_URL/$modelName:generateContent")
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val apiMessage = runCatching {
                    JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                if (response.code in TRANSIENT_HTTP_CODES) {
                    throw TransientAiException("Layanan AI sedang sibuk (HTTP ${response.code}).")
                }
                val message = when (response.code) {
                    400 -> if (apiMessage.contains("API key", ignoreCase = true)) {
                        "GEMINI_API_KEY tidak valid. Periksa kembali nilai secret Anda."
                    } else {
                        "Permintaan AI ditolak (HTTP 400). ${apiMessage.ifBlank { "Coba ulangi lagi." }}"
                    }
                    401, 403 -> "Akses Gemini API ditolak (HTTP ${response.code}). Pastikan GEMINI_API_KEY valid dan aktif."
                    404 -> "Model AI '$modelName' tidak tersedia (HTTP 404)."
                    else -> "Gagal menghubungi Gemini API (HTTP ${response.code})."
                }
                throw IllegalStateException(message)
            }

            val text = JSONObject(rawBody)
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

            if (text.isBlank()) {
                throw IllegalStateException("Respons AI kosong. Silakan coba lagi.")
            }
            text
        }
    }

    private suspend fun requestJsonWithFallback(
        prompt: String,
        schema: JSONObject,
        maxTokens: Int = 4096
    ): String {
        val apiKey = requireApiKey()
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                callGeminiJson(PRIMARY_MODEL, apiKey, prompt, schema, maxTokens)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: TransientAiException) {
            Log.w(TAG, "Primary model transient error; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            callGeminiJson(FALLBACK_MODEL, apiKey, prompt, schema, maxTokens)
        }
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

        val jsonText = requestJsonWithFallback(prompt, musicSchema, maxTokens = 4096)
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
        persona: VoicePersona = VoicePersona.LEMBUT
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
        val prompt = """
            Buat sapaan suara alarm untuk pengguna bernama "$greetingName" pada pukul $currentTimeText.
            $styleInstruction
            Alarm berikutnya: ${nextAlarmText ?: "belum ada alarm aktif"}.
            Catatan tidur terakhir: ${lastSleepSummary ?: "belum tercatat"}.
            Tulis naskah `spokenScript` dalam bahasa Indonesia alami yang enak dibacakan oleh Text-to-Speech (2-3 kalimat, tanpa emoji, tanpa markdown, tanpa kata kasar).
        """.trimIndent()

        val jsonText = requestJsonWithFallback(prompt, briefingSchema, maxTokens = 2048)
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

        val jsonText = requestJsonWithFallback(prompt, briefingSchema, maxTokens = 1024)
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

        val jsonText = requestJsonWithFallback(prompt, sleepInsightSchema, maxTokens = 2048)
        val root = JSONObject(jsonText)
        return SleepInsight(
            summary = root.optString("summary").trim(),
            recommendation = root.optString("recommendation").trim(),
            optimalBedtime = root.optString("optimalBedtime", "22:30").trim()
        )
    }
}
