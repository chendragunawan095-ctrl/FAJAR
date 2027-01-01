package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.alarm.AlarmPermissionHelper
import com.example.data.AlarmRecord
import com.example.data.AlarmTone
import com.example.data.AssistantVoice
import com.example.data.UiState
import com.example.data.VoicePersona
import com.example.data.WakeChallenge
import com.example.ui.components.DuskGlassCard
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PillBadge
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AlertRose
import com.example.ui.theme.CalmSage
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.ElevatedDusk
import com.example.ui.theme.HairlineDusk
import com.example.ui.theme.InkMidnight
import com.example.ui.theme.MistyLavender
import com.example.ui.theme.NightIndigo
import com.example.ui.theme.SerenityBlue
import com.example.ui.theme.WarmGold
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.Color

@Composable
fun AlarmScreen(
    alarmsState: UiState<List<AlarmRecord>>,
    defaultAssistantVoice: AssistantVoice,
    isGeneratingGreeting: Boolean,
    getCountdown: (AlarmRecord) -> String,
    onSaveAlarm: (AlarmRecord) -> Unit,
    onToggleAlarm: (AlarmRecord, Boolean) -> Unit,
    onDeleteAlarm: (AlarmRecord) -> Unit,
    onTestAlarm: (AlarmRecord) -> Unit,
    onPreviewTone: (AlarmTone) -> Unit,
    onStopTonePreview: () -> Unit,
    onSpeakSample: (String, VoicePersona, AssistantVoice) -> Unit,
    onGenerateGreeting: (VoicePersona, AssistantVoice, String, Int, Int, (String) -> Unit) -> Unit,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var editingAlarm by remember { mutableStateOf<AlarmRecord?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var canOverlay by remember { mutableStateOf(AlarmPermissionHelper.canDrawOverlays(context)) }
    var canFullScreen by remember { mutableStateOf(AlarmPermissionHelper.canUseFullScreenIntent(context)) }
    var canExactAlarm by remember { mutableStateOf(AlarmPermissionHelper.canScheduleExactAlarms(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canOverlay = AlarmPermissionHelper.canDrawOverlays(context)
                canFullScreen = AlarmPermissionHelper.canUseFullScreenIntent(context)
                canExactAlarm = AlarmPermissionHelper.canScheduleExactAlarms(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = contentPadding.calculateTopPadding() + 14.dp,
                bottom = contentPadding.calculateBottomPadding() + 92.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "Alarm Pintar",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Bangun lembut dengan sapaan suara bahasa Indonesia & nada pilihan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!canOverlay || !canFullScreen || !canExactAlarm) {
                item {
                    AlarmPriorityPermissionCard(
                        canOverlay = canOverlay,
                        canFullScreen = canFullScreen,
                        canExactAlarm = canExactAlarm,
                        onOpenOverlay = { AlarmPermissionHelper.openOverlayPermissionSettings(context) },
                        onOpenFullScreen = { AlarmPermissionHelper.openFullScreenIntentSettings(context) },
                        onOpenExactAlarm = { AlarmPermissionHelper.openExactAlarmSettings(context) }
                    )
                }
            }

            when (alarmsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = DawnAmber)
                        }
                    }
                }

                is UiState.Error -> {
                    item {
                        DuskGlassCard(borderColor = AlertRose.copy(alpha = 0.5f)) {
                            Text(
                                text = alarmsState.message,
                                color = AlertRose,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                is UiState.Idle -> Unit

                is UiState.Success -> {
                    val alarms = alarmsState.data
                    if (alarms.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Alarm,
                                title = "Belum Ada Alarm",
                                description = "Buat alarm pertama Anda dengan sapaan suara bahasa Indonesia agar bangun lebih nyaman.",
                                action = {
                                    Button(
                                        onClick = {
                                            editingAlarm = null
                                            showEditor = true
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = DawnAmber,
                                            contentColor = InkMidnight
                                        ),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("empty_add_alarm_button")
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Tambah Alarm")
                                    }
                                }
                            )
                        }
                    } else {
                        items(alarms, key = { it.id }) { alarm ->
                            AlarmItemCard(
                                alarm = alarm,
                                defaultAssistantVoice = defaultAssistantVoice,
                                countdown = if (alarm.enabled) getCountdown(alarm) else "Nonaktif",
                                onToggle = { checked -> onToggleAlarm(alarm, checked) },
                                onEdit = {
                                    editingAlarm = alarm
                                    showEditor = true
                                },
                                onTest = { onTestAlarm(alarm) },
                                onDelete = { onDeleteAlarm(alarm) }
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingAlarm = null
                showEditor = true
            },
            containerColor = DawnAmber,
            contentColor = InkMidnight,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = 20.dp,
                    bottom = contentPadding.calculateBottomPadding() + 18.dp
                )
                .testTag("add_alarm_fab")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Tambah alarm baru"
            )
        }
    }

    if (showEditor) {
        AlarmEditorSheet(
            initial = editingAlarm,
            defaultAssistantVoice = defaultAssistantVoice,
            isGeneratingGreeting = isGeneratingGreeting,
            onDismiss = {
                onStopTonePreview()
                showEditor = false
            },
            onSave = { updated ->
                onStopTonePreview()
                onSaveAlarm(updated)
                showEditor = false
            },
            onPreviewTone = onPreviewTone,
            onSpeakSample = onSpeakSample,
            onGenerateGreeting = onGenerateGreeting
        )
    }
}

private fun personaAccent(persona: VoicePersona): Color = when (persona) {
    VoicePersona.LEMBUT -> WarmGold
    VoicePersona.TEGAS -> AlertRose
    VoicePersona.LUCU -> CalmSage
    VoicePersona.ABSURD -> MistyLavender
}

private fun assistantAccent(voice: AssistantVoice): Color = when (voice) {
    AssistantVoice.NARA -> WarmGold
    AssistantVoice.KIRANA -> CalmSage
    AssistantVoice.SINTA -> SerenityBlue
    AssistantVoice.TARI -> DawnAmber
    AssistantVoice.LARAS -> MistyLavender
    AssistantVoice.NADIA -> AlertRose
}

@Composable
private fun AlarmItemCard(
    alarm: AlarmRecord,
    defaultAssistantVoice: AssistantVoice,
    countdown: String,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit
) {
    val activeAlpha = if (alarm.enabled) 1f else 0.62f
    DuskGlassCard(
        borderColor = if (alarm.enabled) DawnAmber.copy(alpha = 0.4f) else HairlineDusk.copy(alpha = 0.5f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = alarm.formattedTime(),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = activeAlpha)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${alarm.label} · ${alarm.repeatSummary()}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = activeAlpha)
                )
            }
            Switch(
                checked = alarm.enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = InkMidnight,
                    checkedTrackColor = DawnAmber,
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    uncheckedTrackColor = NightIndigo
                ),
                modifier = Modifier.testTag("alarm_toggle_${alarm.id}")
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PillBadge(
                label = countdown,
                icon = Icons.Outlined.NotificationsActive,
                tint = if (alarm.enabled) WarmGold else MaterialTheme.colorScheme.onSurfaceVariant
            )
            val tone = AlarmTone.fromKey(alarm.toneKey)
            val voice = if (alarm.assistantVoice.isNotBlank()) {
                AssistantVoice.fromKey(alarm.assistantVoice)
            } else {
                defaultAssistantVoice
            }
            if (alarm.speakGreeting || tone == AlarmTone.SUARA_AI) {
                val persona = VoicePersona.fromKey(alarm.voiceStyle)
                PillBadge(
                    label = "${voice.displayName} · ${persona.displayName}",
                    icon = Icons.Outlined.GraphicEq,
                    tint = assistantAccent(voice)
                )
            }
            val challenge = WakeChallenge.fromKey(alarm.challengeType)
            if (challenge != WakeChallenge.NONE) {
                PillBadge(
                    label = "Misi: ${challenge.displayName}",
                    icon = Icons.Rounded.FitnessCenter,
                    tint = SerenityBlue
                )
            }
            PillBadge(
                label = tone.displayName,
                tint = if (tone == AlarmTone.SUARA_AI) DawnAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                containerColor = if (tone == AlarmTone.SUARA_AI) DawnAmber.copy(alpha = 0.16f) else ElevatedDusk
            )
        }

        if ((alarm.speakGreeting || AlarmTone.fromKey(alarm.toneKey) == AlarmTone.SUARA_AI) && alarm.greetingText.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "\"${alarm.greetingText}\"",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onTest,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("alarm_test_${alarm.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Uji")
            }
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("alarm_edit_${alarm.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "Ubah alarm",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("alarm_delete_${alarm.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Hapus alarm",
                    tint = AlertRose.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AlarmEditorSheet(
    initial: AlarmRecord?,
    defaultAssistantVoice: AssistantVoice,
    isGeneratingGreeting: Boolean,
    onDismiss: () -> Unit,
    onSave: (AlarmRecord) -> Unit,
    onPreviewTone: (AlarmTone) -> Unit,
    onSpeakSample: (String, VoicePersona, AssistantVoice) -> Unit,
    onGenerateGreeting: (VoicePersona, AssistantVoice, String, Int, Int, (String) -> Unit) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timePickerState = rememberTimePickerState(
        initialHour = initial?.hour ?: 6,
        initialMinute = initial?.minute ?: 0,
        is24Hour = true
    )

    var label by remember(initial) { mutableStateOf(initial?.label ?: "Bangun Pagi") }
    var repeatDays by remember(initial) { mutableStateOf(initial?.repeatDays?.toSet() ?: setOf(1, 2, 3, 4, 5)) }
    var speakGreeting by remember(initial) { mutableStateOf(initial?.speakGreeting ?: true) }
    var selectedPersona by remember(initial) {
        mutableStateOf(VoicePersona.fromKey(initial?.voiceStyle))
    }
    var selectedAssistant by remember(initial, defaultAssistantVoice) {
        val raw = initial?.assistantVoice.orEmpty()
        mutableStateOf(if (raw.isNotBlank()) AssistantVoice.fromKey(raw) else defaultAssistantVoice)
    }
    var presetIndex by remember(initial) { mutableStateOf(0) }
    var greetingText by remember(initial) {
        val persona = VoicePersona.fromKey(initial?.voiceStyle)
        mutableStateOf(
            initial?.greetingText?.ifBlank { persona.presets.first() } ?: persona.presets.first()
        )
    }
    var hasCustomText by remember(initial) {
        val rawText = initial?.greetingText?.trim().orEmpty()
        mutableStateOf(
            rawText.isNotEmpty() && VoicePersona.entries.none { p -> rawText in p.presets }
        )
    }
    var selectedTone by remember(initial) {
        mutableStateOf(AlarmTone.fromKey(initial?.toneKey))
    }
    var selectedChallenge by remember(initial) {
        mutableStateOf(WakeChallenge.fromKey(initial?.challengeType))
    }
    var maxSnoozeCount by remember(initial) {
        mutableIntStateOf((initial?.maxSnoozeCount ?: 3).coerceIn(0, 5))
    }
    var fadeInEnabled by remember(initial) {
        mutableStateOf(initial?.fadeInEnabled ?: true)
    }
    val isVoiceOnlyRingtone = selectedTone == AlarmTone.SUARA_AI

    val dayChoices = listOf(
        1 to "Sen",
        2 to "Sel",
        3 to "Rab",
        4 to "Kam",
        5 to "Jum",
        6 to "Sab",
        7 to "Min"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (initial == null) "Alarm Baru" else "Ubah Alarm",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(
                    state = timePickerState,
                    colors = TimePickerDefaults.colors(
                        selectorColor = DawnAmber,
                        timeSelectorSelectedContainerColor = DawnAmber.copy(alpha = 0.22f),
                        timeSelectorSelectedContentColor = WarmGold,
                        timeSelectorUnselectedContainerColor = ElevatedDusk,
                        clockDialColor = ElevatedDusk,
                        clockDialSelectedContentColor = InkMidnight
                    )
                )
            }

            OutlinedTextField(
                value = label,
                onValueChange = { if (it.length <= 60) label = it },
                label = { Text("Label Alarm") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("alarm_label_input")
            )

            SectionHeader(title = "Ulangi Hari")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                dayChoices.forEach { (dayNum, dayLabel) ->
                    val selected = dayNum in repeatDays
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (selected) DawnAmber else ElevatedDusk)
                            .clickable {
                                repeatDays = if (selected) repeatDays - dayNum else repeatDays + dayNum
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = dayLabel.take(2),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) InkMidnight else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            SectionHeader(title = "Nada Alarm")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AlarmTone.entries.forEach { tone ->
                    val selected = tone == selectedTone
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) DawnAmber.copy(alpha = 0.2f) else ElevatedDusk,
                        border = BorderStroke(
                            1.dp,
                            if (selected) DawnAmber else HairlineDusk.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .clickable {
                                selectedTone = tone
                                if (tone == AlarmTone.SUARA_AI) {
                                    speakGreeting = true
                                    onPreviewTone(tone)
                                    val preview = greetingText.ifBlank { selectedAssistant.sampleText }
                                    onSpeakSample(preview, selectedPersona, selectedAssistant)
                                } else {
                                    onPreviewTone(tone)
                                }
                            }
                            .testTag("alarm_tone_${tone.key}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (tone == AlarmTone.SUARA_AI) Icons.Outlined.GraphicEq else Icons.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = if (selected) WarmGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tone.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) WarmGold else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            DuskGlassCard(
                containerColor = ElevatedDusk.copy(alpha = 0.65f),
                borderColor = if (isVoiceOnlyRingtone) DawnAmber.copy(alpha = 0.55f) else HairlineDusk.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isVoiceOnlyRingtone) {
                                "Nada Dering Suara AI (Ketik Teks)"
                            } else {
                                "Sapaan Suara Indonesia"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isVoiceOnlyRingtone) WarmGold else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isVoiceOnlyRingtone) {
                                "Teks di bawah dibacakan AI tanpa nada bawaan & disimpan offline"
                            } else {
                                "Dibacakan otomatis saat alarm berbunyi"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = speakGreeting || isVoiceOnlyRingtone,
                        onCheckedChange = { checked ->
                            if (!isVoiceOnlyRingtone) speakGreeting = checked
                        },
                        enabled = !isVoiceOnlyRingtone,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = InkMidnight,
                            checkedTrackColor = DawnAmber
                        )
                    )
                }
                if (speakGreeting || isVoiceOnlyRingtone) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Karakter Asisten AI Wanita",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistantVoice.entries.forEach { voice ->
                            val selected = voice == selectedAssistant
                            val accent = assistantAccent(voice)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) accent.copy(alpha = 0.22f) else NightIndigo.copy(alpha = 0.7f),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) accent else HairlineDusk.copy(alpha = 0.55f)
                                ),
                                modifier = Modifier
                                    .height(54.dp)
                                    .clickable {
                                        selectedAssistant = voice
                                        val sample = greetingText.ifBlank { voice.sampleText }
                                        onSpeakSample(sample, selectedPersona, voice)
                                    }
                                    .testTag("alarm_assistant_${voice.key}")
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                ) {
                                    Text(
                                        text = voice.displayName,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (selected) accent else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = voice.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Gaya Bicara Alarm",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VoicePersona.entries.forEach { persona ->
                            val selected = persona == selectedPersona
                            val accent = personaAccent(persona)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) accent.copy(alpha = 0.22f) else NightIndigo.copy(alpha = 0.7f),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) accent else HairlineDusk.copy(alpha = 0.55f)
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable {
                                        selectedPersona = persona
                                        presetIndex = 0
                                        val isCurrentPreset = VoicePersona.entries.any { p ->
                                            greetingText.trim() in p.presets
                                        }
                                        val nextLine = if (!hasCustomText && (greetingText.isBlank() || isCurrentPreset)) {
                                            persona.presets.first().also { greetingText = it }
                                        } else {
                                            // Preserve whatever the user wrote; only apply the new speaking style!
                                            greetingText.trim().ifBlank { persona.presets.first() }
                                        }
                                        onSpeakSample(nextLine, persona, selectedAssistant)
                                    }
                                    .testTag("alarm_persona_${persona.key}")
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                ) {
                                    Text(
                                        text = persona.displayName,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (selected) accent else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = persona.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = greetingText,
                        onValueChange = {
                            if (it.length <= 500) {
                                greetingText = it
                                hasCustomText = it.isNotBlank()
                            }
                        },
                        label = {
                            Text(
                                if (isVoiceOnlyRingtone) {
                                    "Ketik Teks Nada Alarm (${selectedAssistant.displayName})"
                                } else {
                                    "Teks Yang Diucapkan (${selectedAssistant.displayName})"
                                }
                            )
                        },
                        placeholder = {
                            Text("Contoh: Bangun ya, jangan lupa minum air putih dan rapat jam delapan.")
                        },
                        supportingText = {
                            Text("${greetingText.length}/500 · Disimpan otomatis untuk diputar walau offline")
                        },
                        minLines = if (isVoiceOnlyRingtone) 3 else 2,
                        maxLines = 5,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("alarm_greeting_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSpeakSample(greetingText, selectedPersona, selectedAssistant) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("alarm_speak_sample_button")
                        ) {
                            Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Dengarkan")
                        }
                        OutlinedButton(
                            onClick = {
                                presetIndex = (presetIndex + 1) % selectedPersona.presets.size
                                val nextLine = selectedPersona.presets[presetIndex]
                                greetingText = nextLine
                                hasCustomText = false
                                onSpeakSample(nextLine, selectedPersona, selectedAssistant)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("alarm_shuffle_greeting_button")
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Acak")
                        }
                        Button(
                            onClick = {
                                onGenerateGreeting(
                                    selectedPersona,
                                    selectedAssistant,
                                    label.ifBlank { "Bangun Pagi" },
                                    timePickerState.hour,
                                    timePickerState.minute
                                ) { generated ->
                                    greetingText = generated
                                    hasCustomText = true
                                }
                            },
                            enabled = !isGeneratingGreeting,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = assistantAccent(selectedAssistant),
                                contentColor = InkMidnight
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("alarm_ai_greeting_button")
                        ) {
                            if (isGeneratingGreeting) {
                                CircularProgressIndicator(
                                    color = InkMidnight,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isGeneratingGreeting) "Membuat..." else "Buat AI")
                        }
                    }
                }
            }

            DuskGlassCard(containerColor = ElevatedDusk.copy(alpha = 0.65f)) {
                Text(
                    text = "Misi Anti-Tidur Lagi",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = selectedChallenge.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WakeChallenge.entries.forEach { challenge ->
                        val selected = challenge == selectedChallenge
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) SerenityBlue.copy(alpha = 0.24f) else NightIndigo.copy(alpha = 0.7f),
                            border = BorderStroke(
                                1.dp,
                                if (selected) SerenityBlue else HairlineDusk.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { selectedChallenge = challenge }
                                .testTag("alarm_challenge_${challenge.key}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Text(
                                    text = challenge.displayName,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) SerenityBlue else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Batas Tunda Pintar (Snooze)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (maxSnoozeCount == 0) {
                        "Snooze dimatikan — alarm harus langsung diselesaikan"
                    } else {
                        "Maksimal $maxSnoozeCount× (durasi mengecil: 10 → 7 → 5 → 3 mnt)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (0..5).forEach { count ->
                        val selected = count == maxSnoozeCount
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) DawnAmber else NightIndigo.copy(alpha = 0.7f),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable { maxSnoozeCount = count }
                                .testTag("alarm_snooze_limit_$count")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (count == 0) "Off" else "${count}×",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) InkMidnight else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Volume Bertahap (Fade-In)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Suara naik perlahan selama 15 detik",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = fadeInEnabled,
                        onCheckedChange = { fadeInEnabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = InkMidnight,
                            checkedTrackColor = DawnAmber
                        ),
                        modifier = Modifier.testTag("alarm_fade_in_switch")
                    )
                }
            }

            Button(
                onClick = {
                    val record = AlarmRecord(
                        id = initial?.id.orEmpty(),
                        label = label.trim().ifEmpty { "Bangun Pagi" },
                        hour = timePickerState.hour,
                        minute = timePickerState.minute,
                        enabled = initial?.enabled ?: true,
                        repeatDays = repeatDays.sorted(),
                        speakGreeting = speakGreeting || isVoiceOnlyRingtone,
                        greetingText = greetingText.trim(),
                        toneKey = selectedTone.key,
                        voiceStyle = selectedPersona.key,
                        challengeType = selectedChallenge.key,
                        maxSnoozeCount = maxSnoozeCount,
                        fadeInEnabled = fadeInEnabled,
                        assistantVoice = selectedAssistant.key
                    )
                    onSave(record)
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DawnAmber,
                    contentColor = InkMidnight
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_alarm_button")
            ) {
                Text(
                    text = if (initial == null) "Simpan Alarm" else "Perbarui Alarm",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun AlarmPriorityPermissionCard(
    canOverlay: Boolean,
    canFullScreen: Boolean,
    canExactAlarm: Boolean,
    onOpenOverlay: () -> Unit,
    onOpenFullScreen: () -> Unit,
    onOpenExactAlarm: () -> Unit
) {
    DuskGlassCard(
        borderColor = DawnAmber.copy(alpha = 0.45f),
        modifier = Modifier.testTag("alarm_priority_permission_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.NotificationsActive,
                    contentDescription = "Izin prioritas alarm layar penuh",
                    tint = DawnAmber,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Aktifkan Layar Penuh Alarm",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Agar alarm langsung tampil penuh di atas aplikasi apa pun dan layar kunci saat berbunyi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!canOverlay) {
                AlarmPermissionActionRow(
                    title = "Tampil di atas aplikasi lain",
                    subtitle = "Wajib agar layar alarm langsung muncul menutupi aplikasi yang sedang dibuka.",
                    buttonLabel = "Aktifkan",
                    testTag = "enable_overlay_permission_button",
                    onClick = onOpenOverlay
                )
            }

            if (!canFullScreen) {
                AlarmPermissionActionRow(
                    title = "Notifikasi layar penuh",
                    subtitle = "Agar layar alarm otomatis menyala saat HP terkunci atau layar mati.",
                    buttonLabel = "Aktifkan",
                    testTag = "enable_fullscreen_permission_button",
                    onClick = onOpenFullScreen
                )
            }

            if (!canExactAlarm) {
                AlarmPermissionActionRow(
                    title = "Alarm tepat waktu",
                    subtitle = "Agar alarm berbunyi tepat di menit yang sudah diatur.",
                    buttonLabel = "Aktifkan",
                    testTag = "enable_exact_alarm_permission_button",
                    onClick = onOpenExactAlarm
                )
            }
        }
    }
}

@Composable
private fun AlarmPermissionActionRow(
    title: String,
    subtitle: String,
    buttonLabel: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = NightIndigo.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, HairlineDusk),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onClick,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DawnAmber,
                    contentColor = InkMidnight
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag(testTag)
            ) {
                Text(
                    text = buttonLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

