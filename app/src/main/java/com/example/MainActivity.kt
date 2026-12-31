package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.alarm.AlarmConstants
import com.example.alarm.AlarmScheduler
import com.example.alarm.IndonesianVoiceEngine
import com.example.catatan.capture.AutoCapturePreferences
import com.example.data.ActiveRingingAlarm
import com.example.data.FajarAiRepository
import com.example.data.FajarRepository
import com.example.data.FajarTab
import com.example.ui.FajarViewModel
import com.example.ui.components.SanctuaryBackdrop
import com.example.ui.screens.AlarmRingingOverlay
import com.example.ui.screens.AlarmScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MusicScreen
import com.example.ui.screens.NotificationOnboardingPrefs
import com.example.ui.screens.NotificationSetupDialog
import com.example.ui.screens.SettingsSheet
import com.example.ui.screens.SleepScreen
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.DeepTwilight
import com.example.ui.theme.FajarTheme
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.SerenityBlue
import com.example.ui.theme.WarmGold
import com.example.update.FajarAppUpdater

class MainActivity : ComponentActivity() {

    private var pendingAlarmState = mutableStateOf<ActiveRingingAlarm?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        AlarmScheduler(this).ensureNotificationChannel()
        FajarAppUpdater.cleanupInstalledOrStaleApks(this)
        pendingAlarmState.value = extractRingingAlarm(intent)

        setContent {
            FajarTheme {
                FajarAppRoot(
                    pendingAlarm = pendingAlarmState.value,
                    onPendingAlarmConsumed = { pendingAlarmState.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractRingingAlarm(intent)?.let { pendingAlarmState.value = it }
    }

    private fun extractRingingAlarm(intent: Intent?): ActiveRingingAlarm? {
        if (intent == null || !intent.hasExtra(AlarmConstants.EXTRA_ALARM_HOUR)) return null
        return ActiveRingingAlarm(
            alarmId = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_ID).orEmpty(),
            label = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_LABEL) ?: "ALARM-IN",
            hour = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_HOUR, 6),
            minute = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_MINUTE, 0),
            speakGreeting = intent.getBooleanExtra(AlarmConstants.EXTRA_ALARM_SPEAK, true),
            greetingText = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_GREETING).orEmpty(),
            toneKey = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_TONE) ?: "fajar_lembut",
            voiceStyle = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_VOICE_STYLE) ?: "lembut",
            challengeType = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_CHALLENGE) ?: "none",
            maxSnoozeCount = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_MAX_SNOOZE, 3),
            fadeInEnabled = intent.getBooleanExtra(AlarmConstants.EXTRA_ALARM_FADE_IN, true),
            snoozeUsedCount = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_SNOOZE_USED, 0),
            assistantVoice = intent.getStringExtra(AlarmConstants.EXTRA_ALARM_ASSISTANT_VOICE).orEmpty()
        )
    }
}

@Composable
private fun FajarAppRoot(
    pendingAlarm: ActiveRingingAlarm?,
    onPendingAlarmConsumed: () -> Unit
) {
    FajarMainShell(
        pendingAlarm = pendingAlarm,
        onPendingAlarmConsumed = onPendingAlarmConsumed
    )
}

private data class NavItem(
    val tab: FajarTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val navItems = listOf(
    NavItem(FajarTab.HOME, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    NavItem(FajarTab.ALARM, R.string.nav_alarm, Icons.Rounded.Alarm, Icons.Outlined.Alarm, "nav_alarm"),
    NavItem(FajarTab.SLEEP, R.string.nav_sleep, Icons.Rounded.Bedtime, Icons.Outlined.Bedtime, "nav_sleep"),
    NavItem(FajarTab.MUSIC, R.string.nav_music, Icons.Rounded.MusicNote, Icons.Outlined.MusicNote, "nav_music")
)

@Composable
private fun FajarMainShell(
    pendingAlarm: ActiveRingingAlarm?,
    onPendingAlarmConsumed: () -> Unit
) {
    val context = LocalContext.current
    val voiceEngine = remember(context) { IndonesianVoiceEngine(context) }

    DisposableEffect(voiceEngine) {
        onDispose { voiceEngine.shutdown() }
    }

    val viewModel: FajarViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                FajarViewModel(
                    repository = FajarRepository(context.applicationContext),
                    aiRepository = FajarAiRepository(),
                    alarmScheduler = AlarmScheduler(context.applicationContext),
                    voiceEngine = voiceEngine
                )
            }
        }
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    var postNotificationsGranted by remember {
        mutableStateOf(NotificationOnboardingPrefs.hasPostNotificationPermission(context))
    }
    var listenerAccessGranted by remember {
        mutableStateOf(AutoCapturePreferences.isNotificationAccessGranted(context))
    }
    var showNotificationOnboarding by remember { mutableStateOf(false) }
    var continueToListenerAfterPost by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        postNotificationsGranted = granted || NotificationOnboardingPrefs.hasPostNotificationPermission(context)
        val shouldChain = continueToListenerAfterPost
        continueToListenerAfterPost = false
        if (shouldChain && !AutoCapturePreferences.isNotificationAccessGranted(context)) {
            NotificationOnboardingPrefs.openNotificationListenerSettings(context)
        } else if (postNotificationsGranted && AutoCapturePreferences.isNotificationAccessGranted(context)) {
            NotificationOnboardingPrefs.markPromptShown(context)
            showNotificationOnboarding = false
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val postOk = NotificationOnboardingPrefs.hasPostNotificationPermission(context)
                val listenerOk = AutoCapturePreferences.isNotificationAccessGranted(context)
                postNotificationsGranted = postOk
                listenerAccessGranted = listenerOk
                if (showNotificationOnboarding && postOk && listenerOk) {
                    NotificationOnboardingPrefs.markPromptShown(context)
                    showNotificationOnboarding = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(pendingAlarm) {
        if (pendingAlarm != null) {
            viewModel.triggerRingingAlarm(pendingAlarm)
            onPendingAlarmConsumed()
        }
    }

    val alarmsState by viewModel.alarmsState.collectAsStateWithLifecycle()
    val sleepState by viewModel.sleepSessionsState.collectAsStateWithLifecycle()
    val savedMusicState by viewModel.savedMusicState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferencesState.collectAsStateWithLifecycle()
    val briefingState by viewModel.briefingState.collectAsStateWithLifecycle()
    val musicRecState by viewModel.musicRecState.collectAsStateWithLifecycle()
    val sleepInsightState by viewModel.sleepInsightState.collectAsStateWithLifecycle()
    val selectedMood by viewModel.selectedMood.collectAsStateWithLifecycle()
    val selectedPersona by viewModel.selectedPersona.collectAsStateWithLifecycle()
    val selectedAssistantVoice by viewModel.selectedAssistantVoice.collectAsStateWithLifecycle()
    val isGeneratingGreeting by viewModel.isGeneratingGreeting.collectAsStateWithLifecycle()
    val activeRinging by viewModel.activeRingingAlarm.collectAsStateWithLifecycle()
    val voiceStatus by viewModel.voiceStatus.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val weatherState by viewModel.weatherState.collectAsStateWithLifecycle()
    val ambientState by viewModel.ambientState.collectAsStateWithLifecycle()
    val backupBusy by viewModel.backupBusy.collectAsStateWithLifecycle()
    val backupStatusMessage by viewModel.backupStatusMessage.collectAsStateWithLifecycle()

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackupToUri(context, uri)
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.restoreBackupFromUri(context, uri)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.refreshWeatherFromGps(context, silent = false)
        } else {
            viewModel.refreshWeather(silent = false)
        }
    }

    val triggerGpsWeather: () -> Unit = {
        if (viewModel.hasLocationPermission(context)) {
            viewModel.refreshWeatherFromGps(context, silent = false)
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(Unit) {
        if (viewModel.hasLocationPermission(context)) {
            viewModel.refreshWeatherFromGps(context, silent = true)
        }
    }

    var currentTab by remember { mutableStateOf(FajarTab.HOME) }
    var showSettings by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val accentGlow = when (currentTab) {
        FajarTab.SLEEP -> SerenityBlue
        else -> DawnAmber
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 840.dp
            SanctuaryBackdrop(accentGlow = accentGlow) {
                if (useRail) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        NavigationRail(
                            containerColor = DeepTwilight.copy(alpha = 0.96f),
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            navItems.forEach { item ->
                                val selected = currentTab == item.tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = item.tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = stringResource(item.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(item.labelRes)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = DawnAmber,
                                        selectedTextColor = WarmGold,
                                        indicatorColor = DawnAmber.copy(alpha = 0.16f),
                                        unselectedIconColor = MutedSlate,
                                        unselectedTextColor = MutedSlate
                                    ),
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                        Scaffold(
                            containerColor = Color.Transparent,
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            modifier = Modifier.statusBarsPadding()
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Box(modifier = Modifier.widthIn(max = 680.dp)) {
                                    FajarTabContent(
                                        currentTab = currentTab,
                                        viewModel = viewModel,
                                        alarmsState = alarmsState,
                                        sleepState = sleepState,
                                        savedMusicState = savedMusicState,
                                        preferences = preferences,
                                        briefingState = briefingState,
                                        weatherState = weatherState,
                                        ambientState = ambientState,
                                        musicRecState = musicRecState,
                                        sleepInsightState = sleepInsightState,
                                        selectedMood = selectedMood,
                                        selectedPersona = selectedPersona,
                                        selectedAssistantVoice = selectedAssistantVoice,
                                        isGeneratingGreeting = isGeneratingGreeting,
                                        isSpeaking = isSpeaking,
                                        onNavigate = { currentTab = it },
                                        onOpenSettings = { showSettings = true },
                                        onRefreshWeather = triggerGpsWeather,
                                        postNotificationsGranted = postNotificationsGranted,
                                        listenerAccessGranted = listenerAccessGranted,
                                        onOpenPermissions = { showNotificationOnboarding = true },
                                        contentPadding = innerPadding
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        modifier = Modifier.statusBarsPadding(),
                        bottomBar = {
                            NavigationBar(
                                containerColor = DeepTwilight,
                                tonalElevation = 0.dp
                            ) {
                                navItems.forEach { item ->
                                    val selected = currentTab == item.tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = item.tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = stringResource(item.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(item.labelRes)) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = DawnAmber,
                                            selectedTextColor = WarmGold,
                                            indicatorColor = DawnAmber.copy(alpha = 0.16f),
                                            unselectedIconColor = MutedSlate,
                                            unselectedTextColor = MutedSlate
                                        ),
                                        modifier = Modifier.testTag(item.testTag)
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        FajarTabContent(
                            currentTab = currentTab,
                            viewModel = viewModel,
                            alarmsState = alarmsState,
                            sleepState = sleepState,
                            savedMusicState = savedMusicState,
                            preferences = preferences,
                            briefingState = briefingState,
                            weatherState = weatherState,
                            ambientState = ambientState,
                            musicRecState = musicRecState,
                            sleepInsightState = sleepInsightState,
                            selectedMood = selectedMood,
                            selectedPersona = selectedPersona,
                            selectedAssistantVoice = selectedAssistantVoice,
                            isGeneratingGreeting = isGeneratingGreeting,
                            isSpeaking = isSpeaking,
                            onNavigate = { currentTab = it },
                            onOpenSettings = { showSettings = true },
                            onRefreshWeather = triggerGpsWeather,
                            postNotificationsGranted = postNotificationsGranted,
                            listenerAccessGranted = listenerAccessGranted,
                            onOpenPermissions = { showNotificationOnboarding = true },
                            contentPadding = innerPadding
                        )
                    }
                }
            }
        }

        activeRinging?.let { ringing ->
            AlarmRingingOverlay(
                alarm = ringing,
                isSpeaking = isSpeaking,
                onSnooze = { viewModel.snoozeActiveAlarm() },
                onDismiss = { viewModel.dismissActiveAlarm() },
                onReplayGreeting = { viewModel.replayActiveGreeting() }
            )
        }

        if (showNotificationOnboarding) {
            NotificationSetupDialog(
                postNotificationsGranted = postNotificationsGranted,
                notificationListenerGranted = listenerAccessGranted,
                onActivateAll = {
                    if (!postNotificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        continueToListenerAfterPost = !listenerAccessGranted
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else if (!listenerAccessGranted) {
                        NotificationOnboardingPrefs.openNotificationListenerSettings(context)
                    } else {
                        NotificationOnboardingPrefs.markPromptShown(context)
                        showNotificationOnboarding = false
                    }
                },
                onDismiss = {
                    NotificationOnboardingPrefs.markPromptShown(context)
                    showNotificationOnboarding = false
                }
            )
        }

        if (showSettings) {
            SettingsSheet(
                preferences = preferences,
                voiceStatus = voiceStatus,
                updateState = updateState,
                backupBusy = backupBusy,
                backupStatusMessage = backupStatusMessage,
                onDismiss = { showSettings = false },
                onSave = { rate, pitch, targetMin, name, updateSource, bedtimeReminder, weatherCity, morningRoutine, webhookUrl, assistantVoice ->
                    viewModel.updatePreferences(
                        speechRate = rate,
                        speechPitch = pitch,
                        targetSleepMinutes = targetMin,
                        displayName = name,
                        updateSource = updateSource,
                        bedtimeReminderEnabled = bedtimeReminder,
                        weatherCity = weatherCity,
                        morningRoutine = morningRoutine,
                        backupWebhookUrl = webhookUrl,
                        assistantVoice = assistantVoice
                    )
                },
                onTestVoice = { text, rate, pitch, voice ->
                    voiceEngine.speak(
                        text = text,
                        rate = rate.toFloat(),
                        pitch = pitch.toFloat(),
                        persona = selectedPersona,
                        assistantVoice = voice
                    )
                },
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onCheckUpdate = { source ->
                    viewModel.checkForAppUpdate(source)
                },
                onDownloadUpdate = { info ->
                    viewModel.downloadAndInstallUpdate(context, info)
                },
                onCancelDownload = {
                    viewModel.cancelUpdateDownload(context)
                },
                onInstallUpdate = {
                    viewModel.installDownloadedUpdate(context)
                },
                onExportBackup = {
                    exportBackupLauncher.launch(com.example.data.AlarmBackupManager.suggestedFileName())
                },
                onRestoreBackup = {
                    restoreBackupLauncher.launch(arrayOf("application/json", "*/*"))
                },
                onUploadBackupWebhook = { url ->
                    viewModel.uploadBackupToWebhook(url)
                },
                onDetectGpsWeather = triggerGpsWeather
            )
        }
    }
}

@Composable
private fun FajarTabContent(
    currentTab: FajarTab,
    viewModel: FajarViewModel,
    alarmsState: com.example.data.UiState<List<com.example.data.AlarmRecord>>,
    sleepState: com.example.data.UiState<List<com.example.data.SleepSession>>,
    savedMusicState: com.example.data.UiState<List<com.example.data.SavedMusicTrack>>,
    preferences: com.example.data.UserPreferences,
    briefingState: com.example.data.UiState<com.example.data.MorningBriefing>,
    weatherState: com.example.data.UiState<com.example.data.WeatherSummary>,
    ambientState: com.example.alarm.AmbientSoundState,
    musicRecState: com.example.data.UiState<List<com.example.data.MusicRecommendation>>,
    sleepInsightState: com.example.data.UiState<com.example.data.SleepInsight>,
    selectedMood: com.example.data.MusicMoodPreset,
    selectedPersona: com.example.data.VoicePersona,
    selectedAssistantVoice: com.example.data.AssistantVoice,
    isGeneratingGreeting: Boolean,
    isSpeaking: Boolean,
    onNavigate: (FajarTab) -> Unit,
    onOpenSettings: () -> Unit,
    onRefreshWeather: () -> Unit,
    postNotificationsGranted: Boolean,
    listenerAccessGranted: Boolean,
    onOpenPermissions: () -> Unit,
    contentPadding: androidx.compose.foundation.layout.PaddingValues
) {
    when (currentTab) {
        FajarTab.HOME -> HomeScreen(
            alarmsState = alarmsState,
            sleepState = sleepState,
            savedMusicState = savedMusicState,
            preferences = preferences,
            briefingState = briefingState,
            weatherState = weatherState,
            selectedPersona = selectedPersona,
            selectedAssistantVoice = selectedAssistantVoice,
            isSpeaking = isSpeaking,
            postNotificationsGranted = postNotificationsGranted,
            listenerAccessGranted = listenerAccessGranted,
            findNextAlarm = { viewModel.findNextEnabledAlarm(it) },
            getCountdown = { viewModel.getNextAlarmCountdown(it) },
            onSelectPersona = { viewModel.selectVoicePersona(it) },
            onSelectAssistantVoice = { viewModel.selectAssistantVoice(it, previewSample = true) },
            onGenerateBriefing = { viewModel.generateMorningBriefing(it) },
            onRefreshWeather = onRefreshWeather,
            onSpeakText = { viewModel.speakWithPersona(it, selectedPersona, selectedAssistantVoice) },
            onStopSpeaking = { viewModel.stopSpeaking() },
            onNavigate = onNavigate,
            onOpenSettings = onOpenSettings,
            onOpenPermissions = onOpenPermissions,
            onTestAlarm = { viewModel.testAlarm(it) },
            contentPadding = contentPadding
        )

        FajarTab.ALARM -> AlarmScreen(
            alarmsState = alarmsState,
            defaultAssistantVoice = selectedAssistantVoice,
            isGeneratingGreeting = isGeneratingGreeting,
            getCountdown = { viewModel.getNextAlarmCountdown(it) },
            onSaveAlarm = { viewModel.saveAlarm(it) },
            onToggleAlarm = { alarm, enabled -> viewModel.toggleAlarm(alarm, enabled) },
            onDeleteAlarm = { viewModel.deleteAlarm(it) },
            onTestAlarm = { viewModel.testAlarm(it) },
            onPreviewTone = { viewModel.previewTone(it) },
            onStopTonePreview = { viewModel.stopTonePreview() },
            onSpeakSample = { text, persona, voice -> viewModel.speakWithPersona(text, persona, voice) },
            onGenerateGreeting = { persona, voice, label, hour, minute, onDone ->
                viewModel.generateAlarmGreetingText(persona, label, hour, minute, voice, onDone)
            },
            contentPadding = contentPadding
        )

        FajarTab.SLEEP -> SleepScreen(
            sleepState = sleepState,
            preferences = preferences,
            insightState = sleepInsightState,
            ambientState = ambientState,
            onSelectAmbientSound = { viewModel.selectAmbientSound(it) },
            onSelectAmbientDuration = { viewModel.selectAmbientDuration(it) },
            onSetAmbientVolume = { viewModel.setAmbientVolume(it) },
            onToggleAmbientPlayback = { viewModel.toggleAmbientPlayback() },
            onStartSleep = { viewModel.startSleepTracking() },
            onFinishSleep = { q, m, n -> viewModel.finishSleepTracking(q, m, n) },
            onCancelSleep = { viewModel.cancelSleepTracking() },
            onAddManualSleep = { b, w, q, m, n -> viewModel.addManualSleepSession(b, w, q, m, n) },
            onDeleteSleep = { viewModel.deleteSleepSession(it) },
            onGenerateInsight = { viewModel.generateSleepInsight() },
            onSpeakText = { viewModel.speakText(it) },
            contentPadding = contentPadding
        )

        FajarTab.MUSIC -> MusicScreen(
            selectedMood = selectedMood,
            musicRecState = musicRecState,
            savedMusicState = savedMusicState,
            onSelectMood = { viewModel.selectMusicMood(it) },
            onGenerateRecommendations = { viewModel.generateMusicRecommendations(it) },
            onSaveFavorite = { viewModel.saveFavoriteTrack(it) },
            onDeleteFavorite = { viewModel.deleteFavoriteTrack(it) },
            onSpeakText = { viewModel.speakText(it) },
            contentPadding = contentPadding
        )
    }
}
