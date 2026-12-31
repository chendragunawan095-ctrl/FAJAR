package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AlarmRecord
import com.example.data.AssistantVoice
import com.example.data.FajarTab
import com.example.data.MorningBriefing
import com.example.data.SavedMusicTrack
import com.example.data.SleepSession
import com.example.data.UiState
import com.example.data.UserPreferences
import com.example.data.VoicePersona
import com.example.data.WeatherSummary
import com.example.ui.components.DuskGlassCard
import com.example.ui.components.FajarAsyncArtwork
import com.example.ui.components.PillBadge
import com.example.ui.theme.AlertRose
import com.example.ui.theme.CalmSage
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.ElevatedDusk
import com.example.ui.theme.HairlineDusk
import com.example.ui.theme.InkMidnight
import com.example.ui.theme.MidnightObsidian
import com.example.ui.theme.MistyLavender
import com.example.ui.theme.SerenityBlue
import com.example.ui.theme.WarmGold
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    alarmsState: UiState<List<AlarmRecord>>,
    sleepState: UiState<List<SleepSession>>,
    savedMusicState: UiState<List<SavedMusicTrack>>,
    preferences: UserPreferences,
    briefingState: UiState<MorningBriefing>,
    weatherState: UiState<WeatherSummary>,
    selectedPersona: VoicePersona,
    selectedAssistantVoice: AssistantVoice,
    isSpeaking: Boolean,
    postNotificationsGranted: Boolean,
    listenerAccessGranted: Boolean,
    findNextAlarm: (List<AlarmRecord>) -> AlarmRecord?,
    getCountdown: (AlarmRecord) -> String,
    onSelectPersona: (VoicePersona) -> Unit,
    onSelectAssistantVoice: (AssistantVoice) -> Unit,
    onGenerateBriefing: (Boolean) -> Unit,
    onRefreshWeather: () -> Unit,
    onSpeakText: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onNavigate: (FajarTab) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPermissions: () -> Unit,
    onTestAlarm: (AlarmRecord) -> Unit,
    contentPadding: PaddingValues
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    val indonesianLocale = remember { Locale.forLanguageTag("id-ID") }
    val timeText = remember(nowMillis) {
        SimpleDateFormat("HH:mm", indonesianLocale).format(Date(nowMillis))
    }
    val dateText = remember(nowMillis) {
        SimpleDateFormat("EEEE, d MMMM", indonesianLocale).format(Date(nowMillis))
    }
    val salutation = remember(nowMillis) {
        val hour = Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 4..10 -> "Selamat pagi"
            in 11..14 -> "Selamat siang"
            in 15..18 -> "Selamat sore"
            else -> "Selamat malam"
        }
    }

    val alarms = (alarmsState as? UiState.Success)?.data.orEmpty()
    val nextAlarm = remember(alarms) { findNextAlarm(alarms) }
    val latestSleep = (sleepState as? UiState.Success)?.data?.firstOrNull()
    val savedTracks = (savedMusicState as? UiState.Success)?.data.orEmpty()
    val greetingName = preferences.displayName.ifBlank { "Sahabat" }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "$salutation, $greetingName",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = dateText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("home_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Pengaturan dan suara",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        // Hero Clock & Dawn Sanctuary Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 216.dp)
                    .clip(RoundedCornerShape(28.dp))
            ) {
                FajarAsyncArtwork(
                    resId = R.drawable.img_dawn_hero,
                    contentDescription = "Latar fajar tenang",
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    MidnightObsidian.copy(alpha = 0.30f),
                                    MidnightObsidian.copy(alpha = 0.72f),
                                    MidnightObsidian.copy(alpha = 0.90f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(22.dp)
                ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PillBadge(
                                label = if (nextAlarm != null) {
                                    "Alarm · ${nextAlarm.formattedTime()}"
                                } else {
                                    "Belum ada alarm aktif"
                                },
                                icon = Icons.Outlined.Alarm,
                                tint = WarmGold,
                                containerColor = MidnightObsidian.copy(alpha = 0.55f)
                            )
                            val weatherLabel = when (weatherState) {
                                is UiState.Success -> weatherState.data.shortLabel()
                                is UiState.Loading -> "Memuat cuaca..."
                                is UiState.Error -> "${preferences.weatherCity.ifBlank { "Jakarta" }} · Muat ulang"
                                is UiState.Idle -> preferences.weatherCity.ifBlank { "Jakarta" }
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { onRefreshWeather() }
                                    .testTag("home_weather_chip")
                            ) {
                                PillBadge(
                                    label = weatherLabel,
                                    icon = Icons.Rounded.WbCloudy,
                                    tint = SerenityBlue,
                                    containerColor = MidnightObsidian.copy(alpha = 0.55f)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = 62.sp,
                                lineHeight = 66.sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (nextAlarm != null) {
                                "${nextAlarm.label} · ${getCountdown(nextAlarm)}"
                            } else {
                                "Ketuk tab Alarm untuk membuat jadwal bangun pertama"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                }
            }
        }

        // AI Indonesian Voice Briefing Card
        item {
            DuskGlassCard(
                borderColor = DawnAmber.copy(alpha = 0.38f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(DawnAmber.copy(alpha = 0.16f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = DawnAmber,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Sapaan Suara ALARM-IN",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Asisten ${selectedAssistantVoice.displayName} · Suara AI Natural",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = { onGenerateBriefing(false) },
                        enabled = briefingState !is UiState.Loading,
                        modifier = Modifier.testTag("refresh_briefing_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Buat sapaan suara baru",
                            tint = DawnAmber
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VoicePersona.entries.forEach { persona ->
                        val selected = persona == selectedPersona
                        val accent = when (persona) {
                            VoicePersona.LEMBUT -> WarmGold
                            VoicePersona.TEGAS -> AlertRose
                            VoicePersona.LUCU -> CalmSage
                            VoicePersona.ABSURD -> MistyLavender
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (selected) accent.copy(alpha = 0.22f) else ElevatedDusk,
                            border = BorderStroke(
                                1.dp,
                                if (selected) accent else HairlineDusk.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { onSelectPersona(persona) }
                                .testTag("home_persona_${persona.key}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Text(
                                    text = persona.displayName,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Karakter Asisten Wanita",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistantVoice.entries.forEach { voice ->
                        val selected = voice == selectedAssistantVoice
                        val accent = when (voice) {
                            AssistantVoice.NARA -> WarmGold
                            AssistantVoice.KIRANA -> CalmSage
                            AssistantVoice.SINTA -> SerenityBlue
                            AssistantVoice.TARI -> DawnAmber
                            AssistantVoice.LARAS -> MistyLavender
                            AssistantVoice.NADIA -> AlertRose
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) accent.copy(alpha = 0.22f) else ElevatedDusk,
                            border = BorderStroke(
                                1.dp,
                                if (selected) accent else HairlineDusk.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .height(50.dp)
                                .clickable { onSelectAssistantVoice(voice) }
                                .testTag("home_assistant_${voice.key}")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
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

                Spacer(modifier = Modifier.height(14.dp))

                when (briefingState) {
                    is UiState.Idle -> {
                        Text(
                            text = "Gaya ${selectedPersona.displayName}: \"${selectedPersona.presets.first()}\"",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (isSpeaking) onStopSpeaking() else onSpeakText(selectedPersona.presets.first())
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("preview_persona_button")
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isSpeaking) "Stop" else "Tes")
                            }
                            Button(
                                onClick = { onGenerateBriefing(true) },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = DawnAmber,
                                    contentColor = InkMidnight
                                ),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .height(48.dp)
                                    .testTag("generate_briefing_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Buat AI")
                            }
                        }
                    }

                    is UiState.Loading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 12.dp)
                        ) {
                            CircularProgressIndicator(
                                color = DawnAmber,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Menyusun sapaan suara bahasa Indonesia...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    is UiState.Error -> {
                        Text(
                            text = briefingState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AlertRose
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { onGenerateBriefing(false) },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Coba Lagi")
                        }
                    }

                    is UiState.Success -> {
                        val b = briefingState.data
                        Text(
                            text = b.headline,
                            style = MaterialTheme.typography.headlineMedium,
                            color = WarmGold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = b.spokenScript,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (b.affirmation.isNotBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                color = DawnAmber.copy(alpha = 0.10f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "\"${b.affirmation}\"",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = WarmGold,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    if (isSpeaking) onStopSpeaking() else onSpeakText(b.spokenScript)
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = DawnAmber,
                                    contentColor = InkMidnight
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("speak_briefing_button")
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isSpeaking) "Hentikan" else "Bacakan")
                            }
                            if (nextAlarm != null) {
                                OutlinedButton(
                                    onClick = { onTestAlarm(nextAlarm) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("home_test_alarm_button")
                                ) {
                                    Text("Uji Alarm")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Highlights Grid
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickStatusCard(
                    title = "Tidur Terakhir",
                    value = latestSleep?.formattedDuration() ?: "--",
                    subtitle = when {
                        preferences.activeSleepStartMillis > 0L -> "Sedang melacak..."
                        latestSleep != null -> "Kualitas ${latestSleep.quality}/5"
                        else -> "Mulai catat tidur"
                    },
                    icon = Icons.Outlined.Bedtime,
                    accent = SerenityBlue,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_sleep_card")
                        .clickable { onNavigate(FajarTab.SLEEP) }
                )
                QuickStatusCard(
                    title = "Musik Favorit",
                    value = "${savedTracks.size} lagu",
                    subtitle = "Kurasi AI personal",
                    icon = Icons.Outlined.MusicNote,
                    accent = MistyLavender,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_music_card")
                        .clickable { onNavigate(FajarTab.MUSIC) }
                )
            }
        }

        // Next alarm action tile
        item {
            DuskGlassCard(
                modifier = Modifier
                    .testTag("home_alarm_card")
                    .clickable { onNavigate(FajarTab.ALARM) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(DawnAmber.copy(alpha = 0.14f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Alarm,
                                contentDescription = null,
                                tint = DawnAmber,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Kelola Alarm Pintar",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (alarms.isEmpty()) {
                                    "Tambahkan alarm dengan suara Indonesia"
                                } else {
                                    "${alarms.count { it.enabled }} aktif dari ${alarms.size} alarm"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Buka Alarm",
                        tint = DawnAmber
                    )
                }
            }
        }

        // Manual notification permissions button
        item {
            val allGranted = postNotificationsGranted && listenerAccessGranted
            DuskGlassCard(
                borderColor = if (allGranted) CalmSage.copy(alpha = 0.45f) else SerenityBlue.copy(alpha = 0.35f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(
                                (if (allGranted) CalmSage else SerenityBlue).copy(alpha = 0.14f),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (allGranted) Icons.Rounded.CheckCircle else Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = if (allGranted) CalmSage else SerenityBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Izin Notifikasi",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (allGranted) {
                                "Semua izin sudah aktif"
                            } else {
                                "Atur izin alarm & Membaca Notice"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (allGranted) CalmSage else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenPermissions,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("home_open_permissions_button")
                    ) {
                        Text(if (allGranted) "Cek Izin" else "Buka Izin")
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickStatusCard(
    title: String,
    value: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(accent.copy(alpha = 0.15f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = accent
            )
        }
    }
}
