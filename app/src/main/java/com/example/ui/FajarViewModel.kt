package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.alarm.AlarmScheduler
import com.example.alarm.IndonesianVoiceEngine
import com.example.alarm.VoiceEngineStatus
import com.example.data.ActiveRingingAlarm
import com.example.data.AlarmRecord
import com.example.data.AlarmTone
import com.example.data.FajarAiRepository
import com.example.data.FajarRepository
import com.example.data.MorningBriefing
import com.example.data.MusicMoodPreset
import com.example.data.MusicRecommendation
import com.example.data.SavedMusicTrack
import com.example.data.SleepInsight
import com.example.data.SleepMood
import com.example.data.SleepSession
import com.example.data.UiState
import com.example.data.UserPreferences
import com.example.data.VoicePersona
import com.example.update.AppUpdateInfo
import com.example.update.AppUpdateState
import com.example.update.FajarAppUpdater
import android.content.Context
import android.net.Uri
import com.example.alarm.AlarmConstants
import com.example.alarm.AmbientSoundEngine
import com.example.alarm.AmbientSoundState
import com.example.data.AlarmBackupManager
import com.example.data.AmbientSound
import com.example.data.AssistantVoice
import com.example.data.WakeChallenge
import com.example.data.WeatherRepository
import com.example.data.WeatherSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "FajarViewModel"

class FajarViewModel(
    private val repository: FajarRepository,
    private val aiRepository: FajarAiRepository,
    private val alarmScheduler: AlarmScheduler,
    val voiceEngine: IndonesianVoiceEngine,
    private val weatherRepository: WeatherRepository = WeatherRepository(),
    val ambientSoundEngine: AmbientSoundEngine = AmbientSoundEngine()
) : ViewModel() {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val voiceStatus: StateFlow<VoiceEngineStatus> = voiceEngine.status
    val isSpeaking: StateFlow<Boolean> = voiceEngine.isSpeaking
    val isCachingVoice: StateFlow<Boolean> = voiceEngine.isCaching
    val ambientState: StateFlow<AmbientSoundState> = ambientSoundEngine.state

    val alarmsState: StateFlow<UiState<List<AlarmRecord>>> = repository.observeAlarms()
        .onEach { alarms ->
            alarmScheduler.syncAlarms(alarms)
            val prefs = preferencesState.value
            alarmScheduler.scheduleBedtimeReminder(
                alarms = alarms,
                targetSleepMinutes = prefs.targetSleepMinutes,
                enabled = prefs.bedtimeReminderEnabled
            )
        }
        .map<List<AlarmRecord>, UiState<List<AlarmRecord>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(UiState.Error(error.localizedMessage ?: "Gagal memuat daftar alarm."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val sleepSessionsState: StateFlow<UiState<List<SleepSession>>> = repository.observeSleepSessions()
        .map<List<SleepSession>, UiState<List<SleepSession>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(UiState.Error(error.localizedMessage ?: "Gagal memuat catatan tidur."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val savedMusicState: StateFlow<UiState<List<SavedMusicTrack>>> = repository.observeSavedMusic()
        .map<List<SavedMusicTrack>, UiState<List<SavedMusicTrack>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(UiState.Error(error.localizedMessage ?: "Gagal memuat lagu favorit."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val preferencesState: StateFlow<UserPreferences> = repository.observePreferences()
        .catch { error ->
            if (error is CancellationException) throw error
            Log.e(TAG, "Failed to observe preferences", error)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UserPreferences()
        )

    private val _briefingState = MutableStateFlow<UiState<MorningBriefing>>(UiState.Idle)
    val briefingState: StateFlow<UiState<MorningBriefing>> = _briefingState.asStateFlow()

    private val _musicRecState = MutableStateFlow<UiState<List<MusicRecommendation>>>(UiState.Idle)
    val musicRecState: StateFlow<UiState<List<MusicRecommendation>>> = _musicRecState.asStateFlow()

    private val _sleepInsightState = MutableStateFlow<UiState<SleepInsight>>(UiState.Idle)
    val sleepInsightState: StateFlow<UiState<SleepInsight>> = _sleepInsightState.asStateFlow()

    private val _selectedMood = MutableStateFlow(MusicMoodPreset.BANGUN_PAGI)
    val selectedMood: StateFlow<MusicMoodPreset> = _selectedMood.asStateFlow()

    private val _selectedPersona = MutableStateFlow(VoicePersona.LEMBUT)
    val selectedPersona: StateFlow<VoicePersona> = _selectedPersona.asStateFlow()

    private val _selectedAssistantVoice = MutableStateFlow(AssistantVoice.NARA)
    val selectedAssistantVoice: StateFlow<AssistantVoice> = _selectedAssistantVoice.asStateFlow()

    private val _activeRingingAlarm = MutableStateFlow<ActiveRingingAlarm?>(null)
    val activeRingingAlarm: StateFlow<ActiveRingingAlarm?> = _activeRingingAlarm.asStateFlow()

    private val _isGeneratingGreeting = MutableStateFlow(false)
    val isGeneratingGreeting: StateFlow<Boolean> = _isGeneratingGreeting.asStateFlow()

    private val _updateState = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val updateState: StateFlow<AppUpdateState> = _updateState.asStateFlow()

    private val _weatherState = MutableStateFlow<UiState<WeatherSummary>>(UiState.Idle)
    val weatherState: StateFlow<UiState<WeatherSummary>> = _weatherState.asStateFlow()

    private val _backupBusy = MutableStateFlow(false)
    val backupBusy: StateFlow<Boolean> = _backupBusy.asStateFlow()

    private val _backupStatusMessage = MutableStateFlow<String?>(null)
    val backupStatusMessage: StateFlow<String?> = _backupStatusMessage.asStateFlow()

    private var updateDownloadJob: Job? = null
    private var didAutoCheckUpdate = false
    private var lastFetchedWeatherCity: String? = null

    init {
        viewModelScope.launch {
            preferencesState.collect { prefs ->
                if (!didAutoCheckUpdate) {
                    val source = FajarAppUpdater.effectiveUpdateSource(prefs.updateSource)
                    if (source.isNotBlank()) {
                        didAutoCheckUpdate = true
                        checkForAppUpdateSilently(source)
                    }
                }
                val city = prefs.weatherCity.trim().ifEmpty { "Jakarta" }
                if (lastFetchedWeatherCity != city) {
                    lastFetchedWeatherCity = city
                    refreshWeather(city, silent = true)
                }
                val savedVoice = AssistantVoice.fromKey(prefs.assistantVoice)
                if (_selectedAssistantVoice.value != savedVoice) {
                    _selectedAssistantVoice.value = savedVoice
                }
            }
        }
    }

    private fun checkForAppUpdateSilently(rawSource: String) {
        viewModelScope.launch {
            val result = FajarAppUpdater.checkForUpdate(rawSource)
            result.onSuccess { info ->
                if (info != null && _updateState.value is AppUpdateState.Idle) {
                    _updateState.value = AppUpdateState.UpdateAvailable(info)
                    _events.tryEmit("Pembaruan v${info.versionName} tersedia! Buka Pengaturan untuk memasang.")
                }
            }
        }
    }

    fun selectMusicMood(mood: MusicMoodPreset) {
        _selectedMood.value = mood
    }

    fun selectVoicePersona(persona: VoicePersona) {
        _selectedPersona.value = persona
    }

    fun selectAssistantVoice(voice: AssistantVoice, previewSample: Boolean = false) {
        _selectedAssistantVoice.value = voice
        viewModelScope.launch {
            val current = preferencesState.value
            if (current.assistantVoice != voice.key) {
                repository.savePreferences(current.copy(assistantVoice = voice.key))
            }
        }
        if (previewSample) {
            speakWithPersona(voice.sampleText, _selectedPersona.value, voice)
        }
    }

    fun saveAlarm(alarm: AlarmRecord) {
        viewModelScope.launch {
            val effectiveVoice = alarm.assistantVoice.ifBlank { _selectedAssistantVoice.value.key }
            val prepared = alarm.copy(assistantVoice = effectiveVoice)
            val result = repository.saveAlarm(prepared)
            result.onSuccess { newId ->
                val saved = prepared.copy(id = newId)
                if (saved.speakGreeting && saved.greetingText.isNotBlank()) {
                    val persona = VoicePersona.fromKey(saved.voiceStyle)
                    val voice = AssistantVoice.fromKey(effectiveVoice)
                    voiceEngine.prefetch(saved.greetingText, persona, voice)
                }
                if (saved.enabled) {
                    alarmScheduler.schedule(saved)
                    val trigger = alarmScheduler.nextTriggerMillis(saved.hour, saved.minute, saved.repeatDays)
                    val note = if (AlarmTone.fromKey(saved.toneKey) == AlarmTone.SUARA_AI) {
                        " · Suara AI disimpan offline"
                    } else {
                        ""
                    }
                    _events.tryEmit("Alarm diatur · ${alarmScheduler.formatCountdown(trigger)}$note")
                } else {
                    alarmScheduler.cancel(newId)
                    _events.tryEmit("Alarm disimpan.")
                }
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Gagal menyimpan alarm.")
            }
        }
    }

    fun toggleAlarm(alarm: AlarmRecord, enabled: Boolean) {
        viewModelScope.launch {
            val result = repository.toggleAlarm(alarm.id, enabled)
            result.onSuccess {
                if (enabled) {
                    alarmScheduler.schedule(alarm.copy(enabled = true))
                    val trigger = alarmScheduler.nextTriggerMillis(alarm.hour, alarm.minute, alarm.repeatDays)
                    _events.tryEmit("Alarm aktif · ${alarmScheduler.formatCountdown(trigger)}")
                } else {
                    alarmScheduler.cancel(alarm.id)
                    _events.tryEmit("Alarm dinonaktifkan.")
                }
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Gagal mengubah status alarm.")
            }
        }
    }

    fun deleteAlarm(alarm: AlarmRecord) {
        viewModelScope.launch {
            alarmScheduler.cancel(alarm.id)
            repository.deleteAlarm(alarm.id)
                .onSuccess { _events.tryEmit("Alarm dihapus.") }
                .onFailure { err -> _events.tryEmit(err.localizedMessage ?: "Gagal menghapus alarm.") }
        }
    }

    fun triggerRingingAlarm(ringing: ActiveRingingAlarm) {
        _activeRingingAlarm.value = ringing
        ambientSoundEngine.stop()
        val tone = AlarmTone.fromKey(ringing.toneKey)
        val isVoiceOnlyTone = tone == AlarmTone.SUARA_AI
        if (!isVoiceOnlyTone) {
            alarmScheduler.startRingingTone(tone, ringing.fadeInEnabled)
        } else {
            alarmScheduler.stopRingingTone()
        }
        val shouldSpeak = isVoiceOnlyTone || ringing.speakGreeting
        if (shouldSpeak && ringing.greetingText.isNotBlank()) {
            val persona = VoicePersona.fromKey(ringing.voiceStyle)
            val voice = AssistantVoice.fromKey(
                ringing.assistantVoice.ifBlank { preferencesState.value.assistantVoice }
            )
            speakWithPersona(
                text = ringing.greetingText,
                persona = persona,
                assistantVoice = voice,
                fadeInEnabled = isVoiceOnlyTone && ringing.fadeInEnabled
            )
        }
    }

    fun testAlarm(alarm: AlarmRecord) {
        val persona = VoicePersona.fromKey(alarm.voiceStyle)
        val voice = AssistantVoice.fromKey(
            alarm.assistantVoice.ifBlank { preferencesState.value.assistantVoice }
        )
        val tone = AlarmTone.fromKey(alarm.toneKey)
        val text = alarm.greetingText.ifBlank { persona.presets.first() }
        triggerRingingAlarm(
            ActiveRingingAlarm(
                alarmId = alarm.id.ifBlank { "preview" },
                label = alarm.label,
                hour = alarm.hour,
                minute = alarm.minute,
                speakGreeting = alarm.speakGreeting || tone == AlarmTone.SUARA_AI,
                greetingText = text,
                toneKey = alarm.toneKey,
                voiceStyle = persona.key,
                challengeType = WakeChallenge.fromKey(alarm.challengeType).key,
                maxSnoozeCount = alarm.maxSnoozeCount.coerceIn(0, 5),
                fadeInEnabled = alarm.fadeInEnabled,
                snoozeUsedCount = 0,
                assistantVoice = voice.key
            )
        )
    }

    fun snoozeActiveAlarm() {
        val current = _activeRingingAlarm.value ?: return
        if (current.snoozeUsedCount >= current.maxSnoozeCount) {
            _events.tryEmit("Batas snooze sudah habis. Selesaikan misi untuk mematikan alarm.")
            return
        }
        val snoozeMinutes = AlarmConstants.snoozeMinutesForAttempt(current.snoozeUsedCount)
        alarmScheduler.stopRingingTone()
        voiceEngine.stop()
        alarmScheduler.scheduleSnooze(
            alarmId = current.alarmId,
            label = current.label,
            hour = current.hour,
            minute = current.minute,
            speakGreeting = current.speakGreeting,
            greetingText = current.greetingText,
            toneKey = current.toneKey,
            voiceStyle = current.voiceStyle,
            challengeType = current.challengeType,
            maxSnoozeCount = current.maxSnoozeCount,
            fadeInEnabled = current.fadeInEnabled,
            snoozeUsedCount = current.snoozeUsedCount,
            snoozeMinutes = snoozeMinutes,
            assistantVoice = current.assistantVoice
        )
        _activeRingingAlarm.value = null
        _events.tryEmit("Alarm ditunda $snoozeMinutes menit.")
    }

    fun dismissActiveAlarm() {
        alarmScheduler.stopRingingTone()
        voiceEngine.stop()
        _activeRingingAlarm.value = null
        _events.tryEmit("Selamat beraktivitas hari ini!")
    }

    fun replayActiveGreeting() {
        val current = _activeRingingAlarm.value ?: return
        val persona = VoicePersona.fromKey(current.voiceStyle)
        val voice = AssistantVoice.fromKey(
            current.assistantVoice.ifBlank { preferencesState.value.assistantVoice }
        )
        val text = current.greetingText.ifBlank { persona.presets.first() }
        speakWithPersona(text, persona, voice)
    }

    fun previewTone(tone: AlarmTone) {
        alarmScheduler.playTonePreview(tone)
    }

    fun stopTonePreview() {
        alarmScheduler.stopTonePreview()
    }

    fun speakText(text: String, assistantVoice: AssistantVoice = _selectedAssistantVoice.value) {
        val prefs = preferencesState.value
        voiceEngine.speak(
            text = text,
            rate = prefs.speechRate.toFloat(),
            pitch = prefs.speechPitch.toFloat(),
            persona = _selectedPersona.value,
            assistantVoice = assistantVoice
        )
    }

    fun speakWithPersona(
        text: String,
        persona: VoicePersona,
        assistantVoice: AssistantVoice = _selectedAssistantVoice.value,
        fadeInEnabled: Boolean = false
    ) {
        val prefs = preferencesState.value
        val rate = (prefs.speechRate.toFloat() * persona.rateFactor).coerceIn(0.6f, 1.55f)
        val pitch = (prefs.speechPitch.toFloat() * persona.pitchFactor).coerceIn(0.65f, 1.5f)
        voiceEngine.speak(
            text = text,
            rate = rate,
            pitch = pitch,
            persona = persona,
            assistantVoice = assistantVoice,
            fadeInEnabled = fadeInEnabled
        )
    }

    fun generateAlarmGreetingText(
        persona: VoicePersona,
        label: String,
        hour: Int,
        minute: Int,
        assistantVoice: AssistantVoice = _selectedAssistantVoice.value,
        onGenerated: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isGeneratingGreeting.value = true
            try {
                val text = aiRepository.generateAlarmGreeting(persona, label, hour, minute)
                if (text.isNotBlank()) {
                    onGenerated(text)
                    speakWithPersona(text, persona, assistantVoice)
                } else {
                    _events.tryEmit("AI mengembalikan kalimat kosong, coba lagi.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Alarm greeting AI timed out", e)
                _events.tryEmit("Waktu pembuatan naskah AI habis.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Alarm greeting AI failed", e)
                _events.tryEmit(e.localizedMessage ?: "Gagal membuat naskah alarm AI.")
            } finally {
                _isGeneratingGreeting.value = false
            }
        }
    }

    fun stopSpeaking() {
        voiceEngine.stop()
    }

    // --- Sleep Tracking ---

    fun startSleepTracking() {
        viewModelScope.launch {
            val current = preferencesState.value
            val now = System.currentTimeMillis()
            repository.savePreferences(current.copy(activeSleepStartMillis = now))
                .onSuccess {
                    _events.tryEmit("Pelacakan tidur dimulai. Selamat beristirahat.")
                    speakText("Selamat tidur. ALARM-IN akan menemani istirahat malam Anda.")
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Gagal memulai pelacakan tidur.")
                }
        }
    }

    fun finishSleepTracking(quality: Int, mood: SleepMood, note: String) {
        viewModelScope.launch {
            val current = preferencesState.value
            val start = current.activeSleepStartMillis
            if (start <= 0L) return@launch
            val end = System.currentTimeMillis().coerceAtLeast(start + 60_000L)
            repository.addSleepSession(start, end, quality, mood, note)
                .onSuccess {
                    repository.savePreferences(current.copy(activeSleepStartMillis = 0L))
                    _events.tryEmit("Sesi tidur berhasil disimpan.")
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Gagal menyimpan sesi tidur.")
                }
        }
    }

    fun cancelSleepTracking() {
        viewModelScope.launch {
            val current = preferencesState.value
            repository.savePreferences(current.copy(activeSleepStartMillis = 0L))
                .onSuccess { _events.tryEmit("Pelacakan tidur dibatalkan.") }
        }
    }

    fun addManualSleepSession(
        bedtimeMillis: Long,
        wakeTimeMillis: Long,
        quality: Int,
        mood: SleepMood,
        note: String
    ) {
        viewModelScope.launch {
            repository.addSleepSession(bedtimeMillis, wakeTimeMillis, quality, mood, note)
                .onSuccess { _events.tryEmit("Catatan tidur berhasil ditambahkan.") }
                .onFailure { err -> _events.tryEmit(err.localizedMessage ?: "Gagal menyimpan catatan tidur.") }
        }
    }

    fun deleteSleepSession(session: SleepSession) {
        viewModelScope.launch {
            repository.deleteSleepSession(session.id)
                .onSuccess { _events.tryEmit("Catatan tidur dihapus.") }
                .onFailure { err -> _events.tryEmit(err.localizedMessage ?: "Gagal menghapus catatan tidur.") }
        }
    }

    // --- Saved Music ---

    fun saveFavoriteTrack(track: MusicRecommendation) {
        viewModelScope.launch {
            repository.saveMusicTrack(track)
                .onSuccess { _events.tryEmit("\"${track.title}\" disimpan ke favorit.") }
                .onFailure { err -> _events.tryEmit(err.localizedMessage ?: "Gagal menyimpan lagu favorit.") }
        }
    }

    fun deleteFavoriteTrack(track: SavedMusicTrack) {
        viewModelScope.launch {
            repository.deleteSavedMusic(track.id)
                .onSuccess { _events.tryEmit("Lagu dihapus dari favorit.") }
                .onFailure { err -> _events.tryEmit(err.localizedMessage ?: "Gagal menghapus lagu favorit.") }
        }
    }

    // --- Ambient Sleep Sounds ---

    fun selectAmbientSound(sound: AmbientSound) = ambientSoundEngine.selectSound(sound)
    fun selectAmbientDuration(minutes: Int) = ambientSoundEngine.selectDurationMinutes(minutes)
    fun setAmbientVolume(volume: Float) = ambientSoundEngine.setVolume(volume)
    fun toggleAmbientPlayback() {
        val s = ambientSoundEngine.state.value
        if (s.isPlaying) {
            ambientSoundEngine.stop()
        } else {
            ambientSoundEngine.start(s.sound, s.selectedMinutes, s.volume)
        }
    }

    // --- Weather ---

    fun hasLocationPermission(context: Context): Boolean =
        weatherRepository.hasLocationPermission(context)

    fun refreshWeatherFromGps(context: Context, silent: Boolean = false) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            _weatherState.value = UiState.Loading
            val result = weatherRepository.fetchCurrentWeatherFromGps(appContext)
            result.onSuccess { summary ->
                _weatherState.value = UiState.Success(summary)
                val cleanCity = summary.city.trim().take(60)
                if (cleanCity.isNotEmpty() && cleanCity != preferencesState.value.weatherCity) {
                    lastFetchedWeatherCity = cleanCity
                    repository.savePreferences(preferencesState.value.copy(weatherCity = cleanCity))
                }
                if (!silent) {
                    _events.tryEmit("Cuaca GPS: ${summary.shortLabel()}")
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Gagal mendeteksi lokasi GPS."
                if (!silent) {
                    _events.tryEmit(msg)
                }
                // Fall back cleanly to saved city weather
                refreshWeather(preferencesState.value.weatherCity, silent = true)
            }
        }
    }

    fun refreshWeather(cityOverride: String? = null, silent: Boolean = false) {
        val city = (cityOverride ?: preferencesState.value.weatherCity).trim().ifEmpty { "Jakarta" }
        viewModelScope.launch {
            _weatherState.value = UiState.Loading
            val result = weatherRepository.fetchCurrentWeather(city)
            result.onSuccess { summary ->
                _weatherState.value = UiState.Success(summary)
                if (!silent) {
                    _events.tryEmit("Cuaca ${summary.shortLabel()}")
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Gagal memuat cuaca."
                _weatherState.value = UiState.Error(msg)
                if (!silent) _events.tryEmit(msg)
            }
        }
    }

    // --- Backup & Restore (Google Drive / File) ---

    fun exportBackupToUri(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            _backupBusy.value = true
            _backupStatusMessage.value = null
            try {
                val snapshot = repository.exportBackupSnapshot().getOrThrow()
                val json = AlarmBackupManager.encodeToJson(snapshot)
                AlarmBackupManager.writeToUri(appContext, uri, json).getOrThrow()
                val msg = "Backup tersimpan (${snapshot.alarms.size} alarm, ${snapshot.sleepSessions.size} sesi tidur, ${snapshot.savedMusic.size} lagu)."
                _backupStatusMessage.value = msg
                _events.tryEmit(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val err = e.localizedMessage ?: "Gagal menyimpan file backup."
                _backupStatusMessage.value = err
                _events.tryEmit(err)
            } finally {
                _backupBusy.value = false
            }
        }
    }

    fun restoreBackupFromUri(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            _backupBusy.value = true
            _backupStatusMessage.value = null
            try {
                val raw = AlarmBackupManager.readFromUri(appContext, uri).getOrThrow()
                val snapshot = AlarmBackupManager.decodeFromJson(raw).getOrThrow()
                repository.restoreBackupSnapshot(snapshot).getOrThrow()
                val msg = "Data dipulihkan (${snapshot.alarms.size} alarm, ${snapshot.sleepSessions.size} sesi tidur, ${snapshot.savedMusic.size} lagu)."
                _backupStatusMessage.value = msg
                _events.tryEmit(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val err = e.localizedMessage ?: "Gagal memulihkan file backup."
                _backupStatusMessage.value = err
                _events.tryEmit(err)
            } finally {
                _backupBusy.value = false
            }
        }
    }

    fun uploadBackupToWebhook(webhookUrl: String) {
        val cleanUrl = webhookUrl.trim()
        if (!cleanUrl.startsWith("https://")) {
            _events.tryEmit("URL webhook harus diawali https://")
            return
        }
        viewModelScope.launch {
            _backupBusy.value = true
            _backupStatusMessage.value = null
            try {
                repository.savePreferences(preferencesState.value.copy(backupWebhookUrl = cleanUrl.take(400)))
                val snapshot = repository.exportBackupSnapshot().getOrThrow()
                val json = AlarmBackupManager.encodeToJson(snapshot)
                val fileName = AlarmBackupManager.suggestedFileName()
                val resultMsg = AlarmBackupManager.uploadToWebhook(cleanUrl, fileName, json).getOrThrow()
                _backupStatusMessage.value = resultMsg
                _events.tryEmit(resultMsg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val err = e.localizedMessage ?: "Gagal mengirim backup ke webhook."
                _backupStatusMessage.value = err
                _events.tryEmit(err)
            } finally {
                _backupBusy.value = false
            }
        }
    }

    // --- Preferences ---

    fun updatePreferences(
        speechRate: Double,
        speechPitch: Double,
        targetSleepMinutes: Int,
        displayName: String,
        updateSource: String = preferencesState.value.updateSource,
        bedtimeReminderEnabled: Boolean = preferencesState.value.bedtimeReminderEnabled,
        weatherCity: String = preferencesState.value.weatherCity,
        morningRoutine: String = preferencesState.value.morningRoutine,
        backupWebhookUrl: String = preferencesState.value.backupWebhookUrl,
        assistantVoice: String = preferencesState.value.assistantVoice
    ) {
        viewModelScope.launch {
            val current = preferencesState.value
            val cleanCity = weatherCity.trim().ifEmpty { "Jakarta" }.take(60)
            val cleanVoice = AssistantVoice.fromKey(assistantVoice)
            val updated = current.copy(
                speechRate = speechRate.coerceIn(0.5, 1.8),
                speechPitch = speechPitch.coerceIn(0.5, 1.8),
                targetSleepMinutes = targetSleepMinutes.coerceIn(240, 720),
                displayName = displayName.trim().take(80),
                updateSource = updateSource.trim().take(240),
                bedtimeReminderEnabled = bedtimeReminderEnabled,
                weatherCity = cleanCity,
                morningRoutine = morningRoutine.trim().take(300),
                backupWebhookUrl = backupWebhookUrl.trim().take(400),
                assistantVoice = cleanVoice.key
            )
            _selectedAssistantVoice.value = cleanVoice
            repository.savePreferences(updated)
                .onSuccess {
                    val alarms = (alarmsState.value as? UiState.Success)?.data.orEmpty()
                    alarmScheduler.scheduleBedtimeReminder(
                        alarms = alarms,
                        targetSleepMinutes = updated.targetSleepMinutes,
                        enabled = updated.bedtimeReminderEnabled
                    )
                    if (cleanCity != lastFetchedWeatherCity) {
                        lastFetchedWeatherCity = cleanCity
                        refreshWeather(cleanCity, silent = true)
                    }
                    _events.tryEmit("Pengaturan disimpan.")
                }
                .onFailure { err -> _events.tryEmit(err.localizedMessage ?: "Gagal menyimpan pengaturan.") }
        }
    }

    // --- In-App Update ---

    fun checkForAppUpdate(sourceOverride: String? = null) {
        val rawSource = FajarAppUpdater.effectiveUpdateSource(sourceOverride ?: preferencesState.value.updateSource)
        if (rawSource.isEmpty()) {
            _updateState.value = AppUpdateState.Error(
                "Isi sumber atau URL HTTPS pembaruan terlebih dahulu."
            )
            return
        }
        viewModelScope.launch {
            if (rawSource != preferencesState.value.updateSource) {
                repository.savePreferences(preferencesState.value.copy(updateSource = rawSource.take(240)))
            }
            _updateState.value = AppUpdateState.Checking
            val result = FajarAppUpdater.checkForUpdate(rawSource)
            result.onSuccess { info ->
                _updateState.value = if (info == null) {
                    AppUpdateState.UpToDate(com.example.BuildConfig.VERSION_NAME)
                } else {
                    AppUpdateState.UpdateAvailable(info)
                }
            }.onFailure { err ->
                _updateState.value = AppUpdateState.Error(
                    err.localizedMessage ?: "Gagal memeriksa pembaruan."
                )
            }
        }
    }

    fun downloadAndInstallUpdate(context: Context, info: AppUpdateInfo) {
        val appContext = context.applicationContext
        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            _updateState.value = AppUpdateState.Downloading(info, 0L, info.fileSizeBytes)
            val result = FajarAppUpdater.downloadApk(appContext, info) { downloaded, total ->
                _updateState.value = AppUpdateState.Downloading(info, downloaded, total)
            }
            result.onSuccess { file ->
                val canInstall = FajarAppUpdater.canInstallPackages(appContext)
                _updateState.value = AppUpdateState.ReadyToInstall(
                    info = info,
                    apkPath = file.absolutePath,
                    needsPermission = !canInstall
                )
                if (canInstall) {
                    FajarAppUpdater.launchApkInstaller(appContext, file.absolutePath)
                        .onFailure { err ->
                            _updateState.value = AppUpdateState.Error(
                                err.localizedMessage ?: "Gagal membuka pemasang aplikasi."
                            )
                        }
                } else {
                    FajarAppUpdater.launchInstallUnknownAppsSettings(appContext)
                    _events.tryEmit("Izinkan pemasangan aplikasi dari sumber ini, lalu tekan Pasang Sekarang.")
                }
            }.onFailure { err ->
                _updateState.value = AppUpdateState.Error(
                    err.localizedMessage ?: "Gagal mengunduh pembaruan."
                )
            }
        }
    }

    fun cancelUpdateDownload(context: Context) {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        FajarAppUpdater.deleteAllUpdateFiles(context.applicationContext)
        _updateState.value = AppUpdateState.Idle
        _events.tryEmit("Unduhan pembaruan dibatalkan.")
    }

    fun installDownloadedUpdate(context: Context) {
        val ready = _updateState.value as? AppUpdateState.ReadyToInstall ?: return
        val appContext = context.applicationContext
        if (!FajarAppUpdater.canInstallPackages(appContext)) {
            FajarAppUpdater.launchInstallUnknownAppsSettings(appContext)
            _events.tryEmit("Aktifkan izin instal aplikasi dari ALARM-IN terlebih dahulu.")
            return
        }
        _updateState.value = ready.copy(needsPermission = false)
        FajarAppUpdater.launchApkInstaller(appContext, ready.apkPath)
            .onFailure { err ->
                _updateState.value = AppUpdateState.Error(
                    err.localizedMessage ?: "Gagal membuka pemasang aplikasi."
                )
            }
    }

    // --- AI Features ---

    fun generateMorningBriefing(autoSpeak: Boolean = false) {
        viewModelScope.launch {
            _briefingState.value = UiState.Loading
            try {
                val timeFmt = SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID"))
                val alarms = (alarmsState.value as? UiState.Success)?.data.orEmpty()
                val nextAlarm = alarms.filter { it.enabled }
                    .minByOrNull { alarmScheduler.nextTriggerMillis(it.hour, it.minute, it.repeatDays) }
                    ?.let { "${it.formattedTime()} (${it.label})" }
                val lastSleep = (sleepSessionsState.value as? UiState.Success)?.data?.firstOrNull()
                    ?.let { "durasi ${it.formattedDuration()}, kualitas ${it.quality}/5" }
                val userName = preferencesState.value.displayName

                val persona = _selectedPersona.value
                val weatherText = (_weatherState.value as? UiState.Success)?.data?.shortLabel()
                val routineText = preferencesState.value.morningRoutine.takeIf { it.isNotBlank() }
                val briefing = aiRepository.generateMorningBriefing(
                    userName = userName,
                    currentTimeText = timeFmt.format(Date()),
                    nextAlarmText = nextAlarm,
                    lastSleepSummary = lastSleep,
                    persona = persona,
                    weatherText = weatherText,
                    routineText = routineText
                )
                _briefingState.value = UiState.Success(briefing)
                if (autoSpeak && briefing.spokenScript.isNotBlank()) {
                    speakWithPersona(briefing.spokenScript, persona)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Briefing AI timed out", e)
                _briefingState.value = UiState.Error("Waktu permintaan sapaan AI habis. Silakan coba lagi.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Briefing AI failed", e)
                _briefingState.value = UiState.Error(e.localizedMessage ?: "Gagal membuat sapaan suara AI.")
            }
        }
    }

    fun generateMusicRecommendations(customNote: String = "") {
        viewModelScope.launch {
            _musicRecState.value = UiState.Loading
            try {
                val lastSleep = (sleepSessionsState.value as? UiState.Success)?.data?.firstOrNull()
                val recs = aiRepository.generateMusicRecommendations(
                    moodLabel = _selectedMood.value.label,
                    customNote = customNote,
                    recentSleepMinutes = lastSleep?.durationMinutes
                )
                if (recs.isEmpty()) {
                    _musicRecState.value = UiState.Error("AI tidak mengembalikan rekomendasi lagu. Coba ulangi.")
                } else {
                    _musicRecState.value = UiState.Success(recs)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Music AI timed out", e)
                _musicRecState.value = UiState.Error("Waktu permintaan rekomendasi musik habis. Silakan coba lagi.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Music AI failed", e)
                _musicRecState.value = UiState.Error(e.localizedMessage ?: "Gagal memuat rekomendasi musik AI.")
            }
        }
    }

    fun generateSleepInsight() {
        viewModelScope.launch {
            _sleepInsightState.value = UiState.Loading
            try {
                val sessions = (sleepSessionsState.value as? UiState.Success)?.data.orEmpty()
                val target = preferencesState.value.targetSleepMinutes
                val insight = aiRepository.generateSleepInsight(sessions, target)
                _sleepInsightState.value = UiState.Success(insight)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Sleep insight AI timed out", e)
                _sleepInsightState.value = UiState.Error("Waktu analisis tidur habis. Silakan coba lagi.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Sleep insight AI failed", e)
                _sleepInsightState.value = UiState.Error(e.localizedMessage ?: "Gagal menganalisis pola tidur.")
            }
        }
    }

    fun getNextAlarmCountdown(alarm: AlarmRecord): String {
        val trigger = alarmScheduler.nextTriggerMillis(alarm.hour, alarm.minute, alarm.repeatDays)
        return alarmScheduler.formatCountdown(trigger)
    }

    fun findNextEnabledAlarm(alarms: List<AlarmRecord>): AlarmRecord? =
        alarms.filter { it.enabled }
            .minByOrNull { alarmScheduler.nextTriggerMillis(it.hour, it.minute, it.repeatDays) }

    override fun onCleared() {
        alarmScheduler.stopRingingTone()
        ambientSoundEngine.stop()
        voiceEngine.stop()
        super.onCleared()
    }
}
