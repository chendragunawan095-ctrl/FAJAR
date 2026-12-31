package com.example.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import java.security.MessageDigest
import com.example.BuildConfig
import com.example.R
import com.example.alarm.AlarmConstants
import com.example.alarm.VoiceEngineStatus
import com.example.catatan.CatatanNoticeActivity
import com.example.data.ActiveRingingAlarm
import com.example.data.AlarmBackupManager
import com.example.data.AlarmTone
import com.example.data.AssistantVoice
import com.example.data.UserPreferences
import com.example.data.VoicePersona
import com.example.data.WakeChallenge
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.example.update.AppUpdateInfo
import com.example.update.AppUpdateState
import com.example.update.FajarAppUpdater
import com.example.ui.components.DuskGlassCard
import com.example.ui.components.FajarAsyncArtwork
import com.example.ui.components.PillBadge
import com.example.ui.theme.AlertRose
import com.example.ui.theme.CalmSage
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.InkMidnight
import com.example.ui.theme.MidnightObsidian
import com.example.ui.theme.MistyLavender
import com.example.ui.theme.SerenityBlue
import com.example.ui.theme.WarmGold
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun AlarmRingingOverlay(
    alarm: ActiveRingingAlarm,
    isSpeaking: Boolean,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
    onReplayGreeting: () -> Unit
) {
    val challenge = remember(alarm.challengeType) { WakeChallenge.fromKey(alarm.challengeType) }
    val requiresChallenge = challenge != WakeChallenge.NONE
    val remainingSnooze = (alarm.maxSnoozeCount - alarm.snoozeUsedCount).coerceAtLeast(0)
    val nextSnoozeMinutes = AlarmConstants.snoozeMinutesForAttempt(alarm.snoozeUsedCount)
    val isVoiceOnlyRingtone = remember(alarm.toneKey) {
        AlarmTone.fromKey(alarm.toneKey) == AlarmTone.SUARA_AI
    }

    BackHandler(enabled = true) {
        if (!requiresChallenge) {
            onDismiss()
        }
    }

    val persona = remember(alarm.voiceStyle) { VoicePersona.fromKey(alarm.voiceStyle) }
    val assistant = remember(alarm.assistantVoice) { AssistantVoice.fromKey(alarm.assistantVoice) }
    val personaColor = when (persona) {
        VoicePersona.LEMBUT -> WarmGold
        VoicePersona.TEGAS -> AlertRose
        VoicePersona.LUCU -> CalmSage
        VoicePersona.ABSURD -> MistyLavender
    }

    // Wait until the current reading finishes before replaying so typed alarm text is never cut off.
    LaunchedEffect(alarm.alarmId, alarm.speakGreeting, isSpeaking, isVoiceOnlyRingtone) {
        if ((alarm.speakGreeting || isVoiceOnlyRingtone) && !isSpeaking) {
            delay(if (isVoiceOnlyRingtone) 2_200L else 5_500L)
            onReplayGreeting()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "voice_orb")
    val scale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(MidnightObsidian, MidnightObsidian.copy(alpha = 0.98f))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PillBadge(
                    label = "${alarm.label} · ${assistant.displayName} (${persona.displayName})",
                    icon = Icons.Outlined.GraphicEq,
                    tint = personaColor
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "%02d:%02d".format(alarm.hour, alarm.minute),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 62.sp,
                        lineHeight = 66.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (alarm.fadeInEnabled) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Volume bertahap aktif",
                        style = MaterialTheme.typography.labelSmall,
                        color = SerenityBlue
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(if (requiresChallenge) 132.dp else 200.dp)
                        .scale(scale)
                ) {
                    FajarAsyncArtwork(
                        resId = R.drawable.img_voice_assistant,
                        contentDescription = "Visual suara asisten ALARM-IN",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = alarm.greetingText.ifBlank {
                        "Selamat pagi, saatnya bangun dengan tenang."
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = WarmGold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onReplayGreeting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Putar Ulang Sapaan")
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
            ) {
                if (requiresChallenge) {
                    WakeChallengePanel(
                        challenge = challenge,
                        alarmId = alarm.alarmId,
                        onCompleted = onDismiss
                    )
                } else {
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DawnAmber,
                            contentColor = InkMidnight
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("dismiss_alarm_button")
                    ) {
                        Icon(Icons.Rounded.AlarmOff, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Bangun & Matikan",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                if (remainingSnooze > 0) {
                    OutlinedButton(
                        onClick = onSnooze,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("snooze_alarm_button")
                    ) {
                        Icon(Icons.Rounded.Snooze, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Tunda $nextSnoozeMinutes Menit (sisa ${remainingSnooze}×)")
                    }
                } else {
                    Text(
                        text = if (alarm.maxSnoozeCount == 0) {
                            "Snooze dinonaktifkan untuk alarm ini."
                        } else {
                            "Batas tunda (snooze) telah habis."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = AlertRose,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    preferences: UserPreferences,
    voiceStatus: VoiceEngineStatus,
    updateState: AppUpdateState,
    backupBusy: Boolean,
    backupStatusMessage: String?,
    onDismiss: () -> Unit,
    onSave: (Double, Double, Int, String, String, Boolean, String, String, String, String) -> Unit,
    onTestVoice: (String, Double, Double, AssistantVoice) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onCheckUpdate: (String) -> Unit,
    onDownloadUpdate: (AppUpdateInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onUploadBackupWebhook: (String) -> Unit,
    onDetectGpsWeather: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var displayName by remember(preferences) { mutableStateOf(preferences.displayName) }
    var speechRate by remember(preferences) { mutableDoubleStateOf(preferences.speechRate) }
    var speechPitch by remember(preferences) { mutableDoubleStateOf(preferences.speechPitch) }
    var assistantVoice by remember(preferences.assistantVoice) {
        mutableStateOf(AssistantVoice.fromKey(preferences.assistantVoice))
    }
    var targetHours by remember(preferences) { mutableIntStateOf((preferences.targetSleepMinutes / 60).coerceIn(4, 12)) }
    var updateSource by remember(preferences.updateSource) {
        mutableStateOf(FajarAppUpdater.effectiveUpdateSource(preferences.updateSource))
    }
    var bedtimeReminderEnabled by remember(preferences.bedtimeReminderEnabled) {
        mutableStateOf(preferences.bedtimeReminderEnabled)
    }
    var weatherCity by remember(preferences.weatherCity) {
        mutableStateOf(preferences.weatherCity.ifBlank { "Jakarta" })
    }
    var morningRoutine by remember(preferences.morningRoutine) {
        mutableStateOf(preferences.morningRoutine)
    }
    var backupWebhookUrl by remember(preferences.backupWebhookUrl) {
        mutableStateOf(preferences.backupWebhookUrl)
    }
    var showDeveloperLockDialog by remember { mutableStateOf(false) }

    val hasNotificationPermission = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = stringResource(R.string.settings_local_storage_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = displayName,
                onValueChange = { if (it.length <= 80) displayName = it },
                label = { Text("Nama Panggilan") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            DuskGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Mesin Suara Indonesia",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val (label, color) = when (voiceStatus) {
                        VoiceEngineStatus.READY_NEURAL_AND_LOCAL -> "Suara Natural AI + Lokal" to CalmSage
                        VoiceEngineStatus.READY_INDONESIAN -> "Siap (id-ID)" to CalmSage
                        VoiceEngineStatus.READY_FALLBACK -> "Default Perangkat" to WarmGold
                        VoiceEngineStatus.INITIALIZING -> "Menyiapkan..." to SerenityBlue
                        VoiceEngineStatus.UNAVAILABLE -> "Tidak Tersedia" to AlertRose
                    }
                    PillBadge(label = label, tint = color)
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Karakter Asisten AI Wanita",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistantVoice.entries.forEach { voice ->
                        val selected = voice == assistantVoice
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
                            color = if (selected) accent.copy(alpha = 0.22f) else MidnightObsidian.copy(alpha = 0.45f),
                            border = BorderStroke(
                                1.dp,
                                if (selected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .height(54.dp)
                                .clickable {
                                    assistantVoice = voice
                                    onTestVoice(voice.sampleText, speechRate, speechPitch, voice)
                                }
                                .testTag("settings_assistant_${voice.key}")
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

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Kecepatan Bicara: ${String.format(Locale.US, "%.2fx", speechRate)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = speechRate.toFloat(),
                    onValueChange = { speechRate = it.toDouble() },
                    valueRange = 0.6f..1.5f,
                    colors = SliderDefaults.colors(thumbColor = DawnAmber, activeTrackColor = DawnAmber)
                )

                Text(
                    text = "Nada Suara: ${String.format(Locale.US, "%.2fx", speechPitch)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = speechPitch.toFloat(),
                    onValueChange = { speechPitch = it.toDouble() },
                    valueRange = 0.7f..1.4f,
                    colors = SliderDefaults.colors(thumbColor = SerenityBlue, activeTrackColor = SerenityBlue)
                )

                OutlinedButton(
                    onClick = {
                        val name = displayName.ifBlank { "Sahabat" }
                        onTestVoice(
                            "Halo $name, aku ${assistantVoice.displayName}. ${assistantVoice.sampleText}",
                            speechRate,
                            speechPitch,
                            assistantVoice
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Uji Suara ${assistantVoice.displayName}")
                }
            }

            DuskGlassCard {
                Text(
                    text = "Target Tidur Harian: $targetHours jam",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Slider(
                    value = targetHours.toFloat(),
                    onValueChange = { targetHours = it.toInt() },
                    valueRange = 4f..12f,
                    steps = 7,
                    colors = SliderDefaults.colors(thumbColor = SerenityBlue, activeTrackColor = SerenityBlue)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pengingat Jam Tidur",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Notifikasi $targetHours jam sebelum alarm aktif berikutnya",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = bedtimeReminderEnabled,
                        onCheckedChange = { bedtimeReminderEnabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = InkMidnight,
                            checkedTrackColor = SerenityBlue
                        ),
                        modifier = Modifier.testTag("settings_bedtime_reminder_switch")
                    )
                }
            }

            DuskGlassCard {
                Text(
                    text = "Konteks Sapaan Pagi",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = weatherCity,
                    onValueChange = { if (it.length <= 60) weatherCity = it },
                    label = { Text("Kota Cuaca (otomatis via GPS / manual)") },
                    placeholder = { Text("Contoh: Bandung, Surabaya, Jakarta") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_weather_city_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onDetectGpsWeather,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_detect_gps_button")
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Deteksi Lokasi GPS Sekarang")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = morningRoutine,
                    onValueChange = { if (it.length <= 300) morningRoutine = it },
                    label = { Text("Rutinitas / Agenda Pagi (Opsional)") },
                    placeholder = { Text("Contoh: Minum air, olahraga 20 mnt, rapat jam 08:30") },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_morning_routine_input")
                )
            }

            SettingsBackupCard(
                webhookUrl = backupWebhookUrl,
                isBusy = backupBusy,
                statusMessage = backupStatusMessage,
                onWebhookUrlChange = { backupWebhookUrl = it },
                onExportToFileOrDrive = onExportBackup,
                onRestoreFromFileOrDrive = onRestoreBackup,
                onUploadManualWebhook = { onUploadBackupWebhook(backupWebhookUrl) }
            )

            DuskGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = DawnAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.update_section_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    PillBadge(label = "v${BuildConfig.VERSION_NAME}", tint = SerenityBlue)
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = updateSource,
                    onValueChange = { if (it.length <= 240) updateSource = it },
                    label = { Text("Sumber Pembaruan") },
                    placeholder = { Text("Masukkan URL HTTPS pembaruan") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("update_source_input")
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.update_auto_delete_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))

                when (updateState) {
                    is AppUpdateState.Idle -> {
                        OutlinedButton(
                            onClick = { onCheckUpdate(updateSource) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("check_update_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cek Pembaruan")
                        }
                    }

                    is AppUpdateState.Checking -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(
                                color = DawnAmber,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Memeriksa pembaruan...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    is AppUpdateState.UpToDate -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = CalmSage,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Sudah versi terbaru (v${updateState.currentVersion})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CalmSage
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onCheckUpdate(updateSource) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("check_update_again_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cek Ulang")
                        }
                    }

                    is AppUpdateState.UpdateAvailable -> {
                        Text(
                            text = "Versi baru tersedia: v${updateState.info.versionName}",
                            style = MaterialTheme.typography.titleSmall,
                            color = WarmGold
                        )
                        if (updateState.info.fileSizeBytes > 0L) {
                            Text(
                                text = "Ukuran APK: ${FajarAppUpdater.formatBytes(updateState.info.fileSizeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = updateState.info.releaseNotes.take(260),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { onDownloadUpdate(updateState.info) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DawnAmber,
                                contentColor = InkMidnight
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("download_update_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Unduh & Pasang")
                        }
                    }

                    is AppUpdateState.Downloading -> {
                        Text(
                            text = "Mengunduh v${updateState.info.versionName}...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = WarmGold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        if (updateState.progress >= 0f) {
                            LinearProgressIndicator(
                                progress = { updateState.progress },
                                color = DawnAmber,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${FajarAppUpdater.formatBytes(updateState.downloadedBytes)} / ${FajarAppUpdater.formatBytes(updateState.totalBytes)} (${(updateState.progress * 100).toInt()}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LinearProgressIndicator(
                                color = DawnAmber,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Terunduh: ${FajarAppUpdater.formatBytes(updateState.downloadedBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onCancelDownload,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("cancel_update_download_button")
                        ) {
                            Text("Batalkan Unduhan", color = AlertRose)
                        }
                    }

                    is AppUpdateState.ReadyToInstall -> {
                        Text(
                            text = if (updateState.needsPermission) {
                                "Unduhan selesai. Aktifkan izin instal aplikasi dari sumber ini di Pengaturan, lalu tekan tombol di bawah."
                            } else {
                                "APK v${updateState.info.versionName} siap dipasang. File akan terhapus otomatis setelah instalasi selesai."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = CalmSage
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onInstallUpdate,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DawnAmber,
                                contentColor = InkMidnight
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("install_update_button")
                        ) {
                            Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (updateState.needsPermission) "Izinkan & Pasang" else "Pasang Sekarang")
                        }
                    }

                    is AppUpdateState.Error -> {
                        Text(
                            text = updateState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = AlertRose
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onCheckUpdate(updateSource) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("retry_update_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Coba Cek Lagi")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    val openErrorText = stringResource(R.string.catatan_notice_open_error)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                showDeveloperLockDialog = true
                            }
                            .testTag("open_catatan_notice_button")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = SerenityBlue.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, SerenityBlue.copy(alpha = 0.35f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Code,
                                    contentDescription = null,
                                    tint = SerenityBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.catatan_notice_button_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SerenityBlue
                                )
                                Icon(
                                    imageVector = Icons.Rounded.OpenInNew,
                                    contentDescription = "Buka Pengaturan Developer",
                                    tint = SerenityBlue.copy(alpha = 0.85f),
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (!hasNotificationPermission) {
                OutlinedButton(
                    onClick = onRequestNotificationPermission,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Outlined.Notifications, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Izinkan Notifikasi Alarm")
                }
            }

            Button(
                onClick = {
                    onSave(
                        speechRate,
                        speechPitch,
                        targetHours * 60,
                        displayName,
                        updateSource,
                        bedtimeReminderEnabled,
                        weatherCity,
                        morningRoutine,
                        backupWebhookUrl,
                        assistantVoice.key
                    )
                    onDismiss()
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DawnAmber,
                    contentColor = InkMidnight
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_settings_button")
            ) {
                Text("Simpan Pengaturan")
            }
        }
    }

    if (showDeveloperLockDialog) {
        val openErrorText = stringResource(R.string.catatan_notice_open_error)
        DeveloperPasswordDialog(
            onDismiss = { showDeveloperLockDialog = false },
            onUnlocked = {
                showDeveloperLockDialog = false
                try {
                    context.startActivity(Intent(context, CatatanNoticeActivity::class.java))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, openErrorText, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

private const val DEVELOPER_PASSCODE_SHA256 =
    "4f52f9ac60f2b09b0876e8497c37cdc34ba6d402b48e6cfaf33af7a0fbeba08e"

private fun verifyDeveloperPassword(input: String): Boolean {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(input.toByteArray(Charsets.UTF_8))
    val expected = ByteArray(DEVELOPER_PASSCODE_SHA256.length / 2) { i ->
        DEVELOPER_PASSCODE_SHA256.substring(i * 2, i * 2 + 2).toInt(16).toByte()
    }
    return MessageDigest.isEqual(digest, expected)
}

@Composable
private fun DeveloperPasswordDialog(
    onDismiss: () -> Unit,
    onUnlocked: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (verifyDeveloperPassword(password)) {
            errorMessage = null
            onUnlocked()
        } else {
            errorMessage = "Kata sandi salah. Pastikan huruf besar sesuai."
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, SerenityBlue.copy(alpha = 0.3f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("developer_password_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = DawnAmber,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(R.string.catatan_notice_button_label),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Text(
                    text = "Masukkan kata sandi untuk membuka menu ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        if (errorMessage != null) errorMessage = null
                    },
                    label = { Text("Kata Sandi") },
                    singleLine = true,
                    isError = errorMessage != null,
                    supportingText = {
                        if (errorMessage != null) {
                            Text(errorMessage!!)
                        }
                    },
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            modifier = Modifier.testTag("toggle_developer_password_visibility")
                        ) {
                            Icon(
                                imageVector = if (passwordVisible) {
                                    Icons.Rounded.VisibilityOff
                                } else {
                                    Icons.Rounded.Visibility
                                },
                                contentDescription = if (passwordVisible) "Sembunyikan sandi" else "Lihat sandi"
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("developer_password_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cancel_developer_password_button")
                    ) {
                        Text("Batal", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = { submit() },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DawnAmber,
                            contentColor = InkMidnight
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("submit_developer_password_button")
                    ) {
                        Text("Buka", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

