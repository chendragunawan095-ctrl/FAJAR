package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.alarm.VoiceEngineStatus
import com.example.data.ActiveRingingAlarm
import com.example.data.UserPreferences
import com.example.data.VoicePersona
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
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
    onReplayGreeting: () -> Unit
) {
    BackHandler { onDismiss() }

    val persona = remember(alarm.voiceStyle) { VoicePersona.fromKey(alarm.voiceStyle) }
    val personaColor = when (persona) {
        VoicePersona.LEMBUT -> WarmGold
        VoicePersona.TEGAS -> AlertRose
        VoicePersona.LUCU -> CalmSage
        VoicePersona.ABSURD -> MistyLavender
    }

    LaunchedEffect(alarm.alarmId, alarm.speakGreeting) {
        if (alarm.speakGreeting) {
            while (true) {
                delay(11_000L)
                onReplayGreeting()
            }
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
            .padding(horizontal = 24.dp, vertical = 28.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PillBadge(
                    label = "${alarm.label} · ${persona.displayName}",
                    icon = Icons.Outlined.GraphicEq,
                    tint = personaColor
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "%02d:%02d".format(alarm.hour, alarm.minute),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 68.sp,
                        lineHeight = 72.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(210.dp)
                        .scale(scale)
                ) {
                    FajarAsyncArtwork(
                        resId = R.drawable.img_voice_assistant,
                        contentDescription = "Visual suara asisten Fajar",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = alarm.greetingText.ifBlank {
                        "Selamat pagi, saatnya bangun dengan tenang."
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = WarmGold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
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
                modifier = Modifier.fillMaxWidth()
            ) {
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
                    Text("Tunda 5 Menit")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    userEmail: String?,
    preferences: UserPreferences,
    voiceStatus: VoiceEngineStatus,
    onDismiss: () -> Unit,
    onSave: (Double, Double, Int, String) -> Unit,
    onTestVoice: (String, Double, Double) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var displayName by remember(preferences) { mutableStateOf(preferences.displayName) }
    var speechRate by remember(preferences) { mutableDoubleStateOf(preferences.speechRate) }
    var speechPitch by remember(preferences) { mutableDoubleStateOf(preferences.speechPitch) }
    var targetHours by remember(preferences) { mutableIntStateOf((preferences.targetSleepMinutes / 60).coerceIn(4, 12)) }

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

            if (!userEmail.isNullOrBlank()) {
                Text(
                    text = userEmail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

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
                        VoiceEngineStatus.READY_INDONESIAN -> "Siap (id-ID)" to CalmSage
                        VoiceEngineStatus.READY_FALLBACK -> "Default Perangkat" to WarmGold
                        VoiceEngineStatus.INITIALIZING -> "Menyiapkan..." to SerenityBlue
                        VoiceEngineStatus.UNAVAILABLE -> "Tidak Tersedia" to AlertRose
                    }
                    PillBadge(label = label, tint = color)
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
                        onTestVoice("Halo $name, ini adalah contoh suara bahasa Indonesia dari aplikasi Fajar.", speechRate, speechPitch)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Uji Suara Sekarang")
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
                    onSave(speechRate, speechPitch, targetHours * 60, displayName)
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

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onSignOut()
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = null,
                    tint = AlertRose,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.sign_out), color = AlertRose)
            }
        }
    }
}
