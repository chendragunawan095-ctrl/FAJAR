package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "FajarAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class FajarAiRepository {

    private val fajarSystemInstruction = content {
        text(
            "Anda adalah Fajar, asisten alarm pintar yang hangat, tenang, elegan, dan fasih berbahasa Indonesia. " +
                "Berikan respons yang alami, ringkas, menenangkan, dan relevan dengan konteks pengguna di Indonesia."
        )
    }

    private val musicSchema = Schema.obj(
        properties = mapOf(
            "tracks" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Judul lagu asli yang relevan"),
                        "artist" to Schema.string(description = "Nama penyanyi atau musisi"),
                        "genre" to Schema.string(description = "Genre singkat dalam bahasa Indonesia atau istilah umum"),
                        "mood" to Schema.string(description = "Nuansa musik singkat"),
                        "bpm" to Schema.integer(description = "Perkiraan tempo BPM antara 45 dan 160"),
                        "reason" to Schema.string(description = "Alasan singkat 1 kalimat dalam bahasa Indonesia mengapa lagu ini cocok"),
                        "searchQuery" to Schema.string(description = "Kueri pencarian singkat berisi judul dan artis")
                    )
                ),
                description = "Daftar 5 rekomendasi musik yang beragam (gabungan musisi Indonesia dan internasional yang benar-benar ada)"
            )
        )
    )

    private val briefingSchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(description = "Judul sapaan singkat 3-6 kata dalam bahasa Indonesia"),
            "spokenScript" to Schema.string(description = "Naskah suara sapaan bangun tidur yang hangat dan alami dalam bahasa Indonesia, 2-4 kalimat tanpa emoji atau simbol markdown"),
            "affirmation" to Schema.string(description = "Satu kalimat afirmasi positif singkat dalam bahasa Indonesia")
        )
    )

    private val sleepInsightSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Ringkasan pola tidur pengguna dalam bahasa Indonesia, 1-2 kalimat"),
            "recommendation" to Schema.string(description = "Saran praktis dan menenangkan untuk meningkatkan kualitas tidur, 2 kalimat"),
            "optimalBedtime" to Schema.string(description = "Jam tidur ideal dalam format HH:mm")
        )
    )

    private fun jsonConfig(schema: Schema, level: ThinkingLevel, maxTokens: Int = 4096) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = maxTokens
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryMusicModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = jsonConfig(musicSchema, ThinkingLevel.LOW, maxTokens = 8192),
            systemInstruction = fajarSystemInstruction
        )
    }

    private val fallbackMusicModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = jsonConfig(musicSchema, ThinkingLevel.MINIMAL, maxTokens = 8192),
            systemInstruction = fajarSystemInstruction
        )
    }

    private val primaryBriefingModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = jsonConfig(briefingSchema, ThinkingLevel.LOW, maxTokens = 4096),
            systemInstruction = fajarSystemInstruction
        )
    }

    private val fallbackBriefingModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = jsonConfig(briefingSchema, ThinkingLevel.MINIMAL, maxTokens = 4096),
            systemInstruction = fajarSystemInstruction
        )
    }

    private val primarySleepModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = jsonConfig(sleepInsightSchema, ThinkingLevel.LOW, maxTokens = 4096),
            systemInstruction = fajarSystemInstruction
        )
    }

    private val fallbackSleepModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = jsonConfig(sleepInsightSchema, ThinkingLevel.MINIMAL, maxTokens = 4096),
            systemInstruction = fajarSystemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun streamJson(model: GenerativeModel, prompt: String): String {
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        return buffer.toString()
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

        val jsonText = runWithFallback(primaryMusicModel, fallbackMusicModel) { model ->
            streamJson(model, prompt)
        }
        if (jsonText.isBlank()) throw IllegalStateException("Respons rekomendasi musik kosong.")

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

        val jsonText = runWithFallback(primaryBriefingModel, fallbackBriefingModel) { model ->
            streamJson(model, prompt)
        }
        if (jsonText.isBlank()) throw IllegalStateException("Respons sapaan pagi kosong.")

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

        val jsonText = runWithFallback(primaryBriefingModel, fallbackBriefingModel) { model ->
            streamJson(model, prompt)
        }
        if (jsonText.isBlank()) throw IllegalStateException("Respons naskah alarm kosong.")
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

        val jsonText = runWithFallback(primarySleepModel, fallbackSleepModel) { model ->
            streamJson(model, prompt)
        }
        if (jsonText.isBlank()) throw IllegalStateException("Respons analisis tidur kosong.")

        val root = JSONObject(jsonText)
        return SleepInsight(
            summary = root.optString("summary").trim(),
            recommendation = root.optString("recommendation").trim(),
            optimalBedtime = root.optString("optimalBedtime", "22:30").trim()
        )
    }
}
