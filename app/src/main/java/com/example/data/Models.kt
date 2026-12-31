package com.example.data

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Success<out T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class AlarmTone(val key: String, val displayName: String, val subtitle: String) {
    FAJAR_LEMBUT("fajar_lembut", "Fajar Lembut", "Lonceng hangat bertahap"),
    EMBUN_PAGI("embun_pagi", "Embun Pagi", "Nada kristal menenangkan"),
    KICAU_ALAM("kicau_alam", "Kicau Alam", "Harmoni pagi bernuansa alam"),
    MELODI_SENJA("melodi_senja", "Melodi Senja", "Alunan piano perlahan"),
    NADA_KLASIK("nada_klasik", "Nada Klasik", "Alarm tegas namun halus"),
    SUARA_AI("suara_ai", "Suara AI (Ketik)", "Ketik teks, dibaca AI sebagai nada alarm");

    companion object {
        fun fromKey(key: String?): AlarmTone =
            entries.firstOrNull { it.key == key } ?: FAJAR_LEMBUT
    }
}

enum class AssistantVoice(
    val key: String,
    val displayName: String,
    val subtitle: String,
    val geminiVoiceName: String,
    val stylePrompt: String,
    val sampleText: String,
    val localRateFactor: Float,
    val localPitchFactor: Float
) {
    NARA(
        key = "nara",
        displayName = "Nara",
        subtitle = "Hangat & lembut",
        geminiVoiceName = "Aoede",
        stylePrompt = "Bacakan persis dengan suara wanita Indonesia yang sangat hangat, lembut, santai, alami seperti kakak atau sahabat yang perhatian, lengkap dengan jeda napas halus.",
        sampleText = "Halo, selamat pagi. Yuk bangun pelan-pelan ya, aku temani mulai harimu hari ini.",
        localRateFactor = 0.94f,
        localPitchFactor = 1.02f
    ),
    KIRANA(
        key = "kirana",
        displayName = "Kirana",
        subtitle = "Ceria & akrab",
        geminiVoiceName = "Leda",
        stylePrompt = "Bacakan persis dengan suara wanita muda Indonesia yang ceria, ramah, ekspresif, ringan, tidak kaku seperti sahabat dekat yang lagi menyapa sambil tersenyum.",
        sampleText = "Pagi! Ayo bangun dong, jangan kalah semangat sama matahari yang udah naik nih!",
        localRateFactor = 1.02f,
        localPitchFactor = 1.08f
    ),
    SINTA(
        key = "sinta",
        displayName = "Sinta",
        subtitle = "Jernih & tegas",
        geminiVoiceName = "Kore",
        stylePrompt = "Bacakan persis dengan suara wanita Indonesia yang jernih, tegas namun tetap ramah, mantap, artikulasi jelas seperti asisten pribadi yang profesional dan tidak terdengar seperti robot.",
        sampleText = "Selamat pagi. Waktunya bangun dan memulai aktivitas sekarang agar semua rencana berjalan tepat waktu.",
        localRateFactor = 1.0f,
        localPitchFactor = 0.97f
    ),
    TARI(
        key = "tari",
        displayName = "Tari",
        subtitle = "Santai & alami",
        geminiVoiceName = "Zephyr",
        stylePrompt = "Bacakan persis dengan suara wanita Indonesia yang santai, mengalir, modern seperti pembawa podcast favorit, nada bicara sangat luwes dan natural tanpa gaya membaca teks kaku.",
        sampleText = "Hai, udah waktunya bangun nih. Tarik napas dulu sebentar, minum air putih, baru lanjut gerak ya.",
        localRateFactor = 0.98f,
        localPitchFactor = 1.05f
    ),
    LARAS(
        key = "laras",
        displayName = "Laras",
        subtitle = "Anggun & halus",
        geminiVoiceName = "Despina",
        stylePrompt = "Bacakan persis dengan suara wanita Indonesia yang halus, anggun, jernih, tenang seperti penyiar radio pagi yang nyaman didengar dan penuh kehangatan manusia asli.",
        sampleText = "Selamat pagi, semoga istirahatmu semalam nyenyak. Saatnya melangkah ke hari baru dengan tenang.",
        localRateFactor = 0.92f,
        localPitchFactor = 1.0f
    ),
    NADIA(
        key = "nadia",
        displayName = "Nadia",
        subtitle = "Kalem & empatik",
        geminiVoiceName = "Callirrhoe",
        stylePrompt = "Bacakan persis dengan suara wanita Indonesia yang dewasa, kalem, penuh empati, lembut dan menenangkan tanpa intonasi datar.",
        sampleText = "Pelan-pelan saja ya bangunnya. Tidak perlu buru-buru, pastikan dirimu siap dan nyaman dulu.",
        localRateFactor = 0.90f,
        localPitchFactor = 0.95f
    );

    companion object {
        fun fromKey(key: String?): AssistantVoice =
            entries.firstOrNull { it.key == key } ?: NARA
    }
}

enum class SleepMood(val key: String, val displayName: String) {
    SEGAR("segar", "Segar"),
    TENANG("tenang", "Tenang"),
    BIASA("biasa", "Biasa"),
    LELAH("lelah", "Lelah");

    companion object {
        fun fromKey(key: String?): SleepMood =
            entries.firstOrNull { it.key == key } ?: TENANG
    }
}

enum class VoicePersona(
    val key: String,
    val displayName: String,
    val subtitle: String,
    val rateFactor: Float,
    val pitchFactor: Float,
    val presets: List<String>
) {
    LEMBUT(
        key = "lembut",
        displayName = "Lembut",
        subtitle = "Tenang & hangat",
        rateFactor = 0.92f,
        pitchFactor = 1.0f,
        presets = listOf(
            "Selamat pagi, saatnya bangun dengan tenang dan memulai hari penuh semangat.",
            "Fajar sudah tiba. Tarik napas dalam, renggangkan tubuh, dan sambut pagi ini dengan senyuman.",
            "Waktunya bangun perlahan. Semoga hari ini berjalan lancar dan penuh keberkahan."
        )
    ),
    TEGAS(
        key = "tegas",
        displayName = "Tegas",
        subtitle = "Disiplin & langsung",
        rateFactor = 1.12f,
        pitchFactor = 0.86f,
        presets = listOf(
            "Woi bangun woi, dah pagi ini! Jangan tunda lagi, langsung duduk dan mulai harimu sekarang!",
            "Alarm sudah bunyi! Tidak ada alasan tidur lima menit lagi. Bangkit, cuci muka, dan kejar targetmu!",
            "Perhatian! Waktu tidur sudah habis. Bangun sekarang juga sebelum semuanya terlambat!"
        )
    ),
    LUCU(
        key = "lucu",
        displayName = "Lucu",
        subtitle = "Ceria & receh",
        rateFactor = 1.06f,
        pitchFactor = 1.14f,
        presets = listOf(
            "Woi bangun woi, matahari sudah absen kerja nih, masa kamu masih rapat penting sama bantal?",
            "Selamat pagi wahai pahlawan kasur! Gulingmu sudah mengajukan surat pengunduran diri karena terlalu lama dipeluk.",
            "Bangun dong, mimpimu tidak dibayar lembur. Ayo bangun biar dompet nggak ikut tidur."
        )
    ),
    ABSURD(
        key = "absurd",
        displayName = "Absurd",
        subtitle = "Acak & bikin kaget",
        rateFactor = 1.15f,
        pitchFactor = 1.20f,
        presets = listOf(
            "Woi bangun woi dah pagi ini! Kucing tetangga sudah lulus jadi manajer, sandal jepitmu sudah berangkat duluan!",
            "Darurat pagi! Gravitasi kasur meningkat tiga ratus persen dan ikan lele sudah minum kopi. Ayo bangun!",
            "Pengumuman penting: awan di luar sedang rapat membahas kenapa kamu belum bangun juga. Cepat bangun woi!"
        )
    );

    companion object {
        fun fromKey(key: String?): VoicePersona =
            entries.firstOrNull { it.key == key } ?: LEMBUT
    }
}

enum class WakeChallenge(val key: String, val displayName: String, val subtitle: String) {
    NONE("none", "Langsung", "Langsung mati dengan 1 ketukan"),
    MATH("math", "Matematika", "Selesaikan 2 hitungan cepat"),
    SHAKE("shake", "Goyang HP", "Goyangkan perangkat 12 kali"),
    QUOTE("quote", "Ketik Kalimat", "Ketik kalimat afirmasi pagi");

    companion object {
        fun fromKey(key: String?): WakeChallenge =
            entries.firstOrNull { it.key == key } ?: NONE
    }
}

enum class AmbientSound(val key: String, val displayName: String, val subtitle: String) {
    RAIN("rain", "Hujan Lembut", "Rintik hujan malam yang menenangkan"),
    OCEAN("ocean", "Ombak Malam", "Deru ombak pantai perlahan"),
    BROWN_NOISE("brown_noise", "Brown Noise", "Derau rendah peredam bising");

    companion object {
        fun fromKey(key: String?): AmbientSound =
            entries.firstOrNull { it.key == key } ?: RAIN
    }
}

data class WeatherSummary(
    val city: String,
    val temperatureC: Int,
    val conditionText: String,
    val weatherCode: Int,
    val fetchedAtMillis: Long = System.currentTimeMillis()
) {
    fun shortLabel(): String = "$city · ${temperatureC}°C · $conditionText"
}

data class AlarmRecord(
    val id: String = "",
    val label: String = "Bangun Pagi",
    val hour: Int = 6,
    val minute: Int = 0,
    val enabled: Boolean = true,
    val repeatDays: List<Int> = emptyList(),
    val speakGreeting: Boolean = true,
    val greetingText: String = VoicePersona.LEMBUT.presets.first(),
    val toneKey: String = AlarmTone.FAJAR_LEMBUT.key,
    val voiceStyle: String = VoicePersona.LEMBUT.key,
    val challengeType: String = WakeChallenge.NONE.key,
    val maxSnoozeCount: Int = 3,
    val fadeInEnabled: Boolean = true,
    val assistantVoice: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun formattedTime(): String = "%02d:%02d".format(hour, minute)

    fun repeatSummary(): String {
        if (repeatDays.isEmpty()) return "Sekali berbunyi"
        val sorted = repeatDays.distinct().sorted()
        if (sorted == listOf(1, 2, 3, 4, 5, 6, 7)) return "Setiap hari"
        if (sorted == listOf(1, 2, 3, 4, 5)) return "Hari kerja"
        if (sorted == listOf(6, 7)) return "Akhir pekan"
        val dayLabels = mapOf(
            1 to "Sen",
            2 to "Sel",
            3 to "Rab",
            4 to "Kam",
            5 to "Jum",
            6 to "Sab",
            7 to "Min"
        )
        return sorted.mapNotNull { dayLabels[it] }.joinToString(", ")
    }
}

data class SleepSession(
    val id: String = "",
    val bedtimeMillis: Long = 0L,
    val wakeTimeMillis: Long = 0L,
    val durationMinutes: Int = 0,
    val quality: Int = 3,
    val mood: String = SleepMood.TENANG.key,
    val note: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    fun formattedDuration(): String {
        val hours = durationMinutes / 60
        val mins = durationMinutes % 60
        return if (mins == 0) "${hours}j" else "${hours}j ${mins}m"
    }
}

data class SavedMusicTrack(
    val id: String = "",
    val title: String = "",
    val artist: String = "",
    val genre: String = "",
    val mood: String = "",
    val bpm: Int = 80,
    val reason: String = "",
    val searchQuery: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class UserPreferences(
    val speechRate: Double = 0.95,
    val speechPitch: Double = 1.0,
    val targetSleepMinutes: Int = 480,
    val displayName: String = "",
    val activeSleepStartMillis: Long = 0L,
    val updateSource: String = "",
    val bedtimeReminderEnabled: Boolean = false,
    val weatherCity: String = "Jakarta",
    val morningRoutine: String = "",
    val backupWebhookUrl: String = "",
    val assistantVoice: String = AssistantVoice.NARA.key,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class BackupSnapshot(
    val schemaVersion: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val alarms: List<AlarmRecord>,
    val sleepSessions: List<SleepSession>,
    val savedMusic: List<SavedMusicTrack>,
    val preferences: UserPreferences
)

data class MusicRecommendation(
    val title: String,
    val artist: String,
    val genre: String,
    val mood: String,
    val bpm: Int,
    val reason: String,
    val searchQuery: String
)

data class MorningBriefing(
    val headline: String,
    val spokenScript: String,
    val affirmation: String
)

data class SleepInsight(
    val summary: String,
    val recommendation: String,
    val optimalBedtime: String
)

data class ActiveRingingAlarm(
    val alarmId: String,
    val label: String,
    val hour: Int,
    val minute: Int,
    val speakGreeting: Boolean,
    val greetingText: String,
    val toneKey: String,
    val voiceStyle: String = VoicePersona.LEMBUT.key,
    val challengeType: String = WakeChallenge.NONE.key,
    val maxSnoozeCount: Int = 3,
    val fadeInEnabled: Boolean = true,
    val snoozeUsedCount: Int = 0,
    val assistantVoice: String = AssistantVoice.NARA.key
)

enum class MusicMoodPreset(val label: String, val description: String) {
    BANGUN_PAGI("Bangun Pagi", "Lagu lembut untuk bangun lebih segar"),
    FOKUS_SANTAI("Fokus Santai", "Irama tenang untuk memulai aktivitas"),
    ENERGI_RINGAN("Energi Ringan", "Musik positif peningkat semangat"),
    RELAKSASI_MALAM("Relaksasi Malam", "Melodi pelan menjelang waktu istirahat"),
    TIDUR_NYENYAK("Tidur Nyenyak", "Instrumental ambient penenang pikiran")
}

enum class FajarTab {
    HOME,
    ALARM,
    SLEEP,
    MUSIC
}
