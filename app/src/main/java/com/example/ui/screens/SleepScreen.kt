package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.alarm.AmbientSoundState
import com.example.data.AmbientSound
import com.example.data.SleepInsight
import com.example.data.SleepMood
import com.example.data.SleepSession
import com.example.data.UiState
import com.example.data.UserPreferences
import com.example.ui.components.DuskGlassCard
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FajarAsyncArtwork
import com.example.ui.components.PillBadge
import com.example.ui.components.SectionHeader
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
import java.util.Date
import java.util.Locale

@Composable
fun SleepScreen(
    sleepState: UiState<List<SleepSession>>,
    preferences: UserPreferences,
    insightState: UiState<SleepInsight>,
    ambientState: AmbientSoundState,
    onSelectAmbientSound: (AmbientSound) -> Unit,
    onSelectAmbientDuration: (Int) -> Unit,
    onSetAmbientVolume: (Float) -> Unit,
    onToggleAmbientPlayback: () -> Unit,
    onStartSleep: () -> Unit,
    onFinishSleep: (Int, SleepMood, String) -> Unit,
    onCancelSleep: () -> Unit,
    onAddManualSleep: (Long, Long, Int, SleepMood, String) -> Unit,
    onDeleteSleep: (SleepSession) -> Unit,
    onGenerateInsight: () -> Unit,
    onSpeakText: (String) -> Unit,
    contentPadding: PaddingValues
) {
    var showFinishDialog by remember { mutableStateOf(false) }
    var showManualSheet by remember { mutableStateOf(false) }

    val isTracking = preferences.activeSleepStartMillis > 0L
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isTracking) {
        if (isTracking) {
            while (true) {
                nowMillis = System.currentTimeMillis()
                delay(1_000L)
            }
        }
    }

    val sessions = (sleepState as? UiState.Success)?.data.orEmpty()
    val avgMinutes = remember(sessions) {
        if (sessions.isEmpty()) 0 else sessions.take(7).map { it.durationMinutes }.average().toInt()
    }
    val avgQuality = remember(sessions) {
        if (sessions.isEmpty()) 0.0 else sessions.take(7).map { it.quality }.average()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = contentPadding.calculateTopPadding() + 14.dp,
            bottom = contentPadding.calculateBottomPadding() + 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pelacakan Tidur",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Target harian ${preferences.targetSleepMinutes / 60} jam",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = { showManualSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_manual_sleep_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Catat")
                }
            }
        }

        // Sleep Hero / Live Tracker Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
            ) {
                FajarAsyncArtwork(
                    resId = R.drawable.img_sleep_night,
                    contentDescription = "Langit malam tenang untuk tidur",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(256.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(256.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    MidnightObsidian.copy(alpha = 0.28f),
                                    MidnightObsidian.copy(alpha = 0.78f),
                                    MidnightObsidian.copy(alpha = 0.94f)
                                )
                            )
                        )
                        .padding(22.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        PillBadge(
                            label = if (isTracking) "Sedang Melacak Tidur" else "Siap Beristirahat",
                            icon = if (isTracking) Icons.Rounded.Bedtime else Icons.Outlined.Bedtime,
                            tint = if (isTracking) CalmSage else SerenityBlue,
                            containerColor = MidnightObsidian.copy(alpha = 0.55f)
                        )

                        if (isTracking) {
                            val elapsedSec = ((nowMillis - preferences.activeSleepStartMillis) / 1000L).coerceAtLeast(0L)
                            val hh = elapsedSec / 3600
                            val mm = (elapsedSec % 3600) / 60
                            val ss = elapsedSec % 60
                            LiveSleepOrb(timeText = "%02d:%02d:%02d".format(hh, mm, ss))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = onCancelSleep,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text("Batalkan")
                                }
                                Button(
                                    onClick = { showFinishDialog = true },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = DawnAmber,
                                        contentColor = InkMidnight
                                    ),
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .height(48.dp)
                                        .testTag("finish_sleep_button")
                                ) {
                                    Icon(Icons.Rounded.WbSunny, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Bangun")
                                }
                            }
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Waktunya Istirahat",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Mulai sesi tidur untuk menghitung durasi dan kualitas bangun Anda secara akurat.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = onStartSleep,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SerenityBlue,
                                    contentColor = MidnightObsidian
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("start_sleep_button")
                            ) {
                                Icon(Icons.Rounded.Bedtime, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    "Mulai Tidur Sekarang",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Summary KPIs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DuskGlassCard(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Rata-rata 7 Hari",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (avgMinutes > 0) "${avgMinutes / 60}j ${avgMinutes % 60}m" else "--",
                        style = MaterialTheme.typography.headlineMedium,
                        color = SerenityBlue
                    )
                }
                DuskGlassCard(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Skor Kualitas",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (avgQuality > 0.0) String.format(Locale.US, "%.1f / 5", avgQuality) else "--",
                        style = MaterialTheme.typography.headlineMedium,
                        color = WarmGold
                    )
                }
            }
        }

        // Ambient Sleep Sounds & Timer Card
        item {
            AmbientSoundCard(
                state = ambientState,
                onSelectSound = onSelectAmbientSound,
                onSelectDuration = onSelectAmbientDuration,
                onVolumeChange = onSetAmbientVolume,
                onTogglePlay = onToggleAmbientPlayback
            )
        }

        // 7-Day Sleep Duration Chart
        if (sessions.isNotEmpty()) {
            item {
                DuskGlassCard {
                    SectionHeader(
                        title = "Grafik Durasi Tidur",
                        subtitle = "Garis putus-putus menandai target ${preferences.targetSleepMinutes / 60} jam"
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SleepBarChart(
                        sessions = sessions.take(7).reversed(),
                        targetMinutes = preferences.targetSleepMinutes
                    )
                }
            }
        }

        // AI Sleep Insight Card
        item {
            DuskGlassCard(borderColor = SerenityBlue.copy(alpha = 0.4f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = SerenityBlue)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Analisis Tidur AI",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    OutlinedButton(
                        onClick = onGenerateInsight,
                        enabled = insightState !is UiState.Loading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("generate_sleep_insight_button")
                    ) {
                        Text("Analisis")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                when (insightState) {
                    is UiState.Idle -> {
                        Text(
                            text = "Dapatkan saran jam tidur ideal dan evaluasi kualitas istirahat berdasarkan riwayat Anda.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    is UiState.Loading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                color = SerenityBlue,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Menganalisis pola tidur Anda...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    is UiState.Error -> {
                        Text(
                            text = insightState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AlertRose
                        )
                    }

                    is UiState.Success -> {
                        val ins = insightState.data
                        PillBadge(
                            label = "Jam tidur ideal · ${ins.optimalBedtime}",
                            tint = CalmSage
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = ins.summary,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = ins.recommendation,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onSpeakText("${ins.summary} ${ins.recommendation}") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Bacakan Saran")
                        }
                    }
                }
            }
        }

        // Sleep History List
        item {
            SectionHeader(title = "Riwayat Tidur")
        }

        when (sleepState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = SerenityBlue)
                    }
                }
            }

            is UiState.Error -> {
                item {
                    Text(sleepState.message, color = AlertRose, style = MaterialTheme.typography.bodyMedium)
                }
            }

            is UiState.Idle -> Unit

            is UiState.Success -> {
                if (sessions.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Bedtime,
                            title = "Belum Ada Catatan Tidur",
                            description = "Tekan \"Mulai Tidur Sekarang\" malam ini atau catat tidur secara manual untuk melihat grafik Anda."
                        )
                    }
                } else {
                    items(sessions, key = { it.id }) { session ->
                        SleepSessionCard(
                            session = session,
                            onDelete = { onDeleteSleep(session) }
                        )
                    }
                }
            }
        }
    }

    if (showFinishDialog) {
        SleepLogSheet(
            title = "Selesaikan Sesi Tidur",
            isManual = false,
            onDismiss = { showFinishDialog = false },
            onSave = { _, _, quality, mood, note ->
                onFinishSleep(quality, mood, note)
                showFinishDialog = false
            }
        )
    }

    if (showManualSheet) {
        SleepLogSheet(
            title = "Catat Tidur Manual",
            isManual = true,
            onDismiss = { showManualSheet = false },
            onSave = { bed, wake, quality, mood, note ->
                onAddManualSleep(bed, wake, quality, mood, note)
                showManualSheet = false
            }
        )
    }
}

@Composable
private fun LiveSleepOrb(timeText: String) {
    val infiniteTransition = rememberInfiniteTransition(label = "sleep_orb")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(118.dp)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = (size.minDimension / 2f) * pulse
            drawCircle(
                color = SerenityBlue.copy(alpha = 0.22f),
                radius = radius,
                style = Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                color = MistyLavender.copy(alpha = 0.14f),
                radius = radius * 0.8f
            )
        }
        Text(
            text = timeText,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
private fun SleepBarChart(
    sessions: List<SleepSession>,
    targetMinutes: Int
) {
    val dayFmt = remember { SimpleDateFormat("EEE", Locale.forLanguageTag("id-ID")) }
    val maxMinutes = maxOf(targetMinutes, sessions.maxOfOrNull { it.durationMinutes } ?: 480).coerceAtLeast(300)

    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            val barCount = sessions.size.coerceAtLeast(1)
            val gap = 12.dp.toPx()
            val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(16.dp.toPx())

            val targetY = size.height * (1f - (targetMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f))
            drawLine(
                color = DawnAmber.copy(alpha = 0.6f),
                start = Offset(0f, targetY),
                end = Offset(size.width, targetY),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
            )

            sessions.forEachIndexed { index, session ->
                val ratio = (session.durationMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0.08f, 1f)
                val barHeight = size.height * ratio
                val left = index * (barWidth + gap)
                val color = if (session.durationMinutes >= targetMinutes) DawnAmber else SerenityBlue
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            sessions.forEach { session ->
                val label = dayFmt.format(Date(session.wakeTimeMillis)).take(3)
                Text(
                    text = "$label · ${session.durationMinutes / 60}j",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SleepSessionCard(
    session: SleepSession,
    onDelete: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("EEE, d MMM", Locale.forLanguageTag("id-ID")) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID")) }
    val mood = SleepMood.fromKey(session.mood)

    DuskGlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session.formattedDuration(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${dateFmt.format(Date(session.wakeTimeMillis))} · ${timeFmt.format(Date(session.bedtimeMillis))} - ${timeFmt.format(Date(session.wakeTimeMillis))}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_sleep_${session.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Hapus catatan tidur",
                    tint = AlertRose.copy(alpha = 0.8f)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillBadge(label = "Mood: ${mood.displayName}", tint = SerenityBlue)
            PillBadge(label = "Kualitas ${session.quality}/5", icon = Icons.Rounded.Star, tint = WarmGold)
        }
        if (!session.note.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = session.note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SleepLogSheet(
    title: String,
    isManual: Boolean,
    onDismiss: () -> Unit,
    onSave: (Long, Long, Int, SleepMood, String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var durationHours by remember { mutableFloatStateOf(7.5f) }
    var quality by remember { mutableIntStateOf(4) }
    var selectedMood by remember { mutableStateOf(SleepMood.SEGAR) }
    var note by remember { mutableStateOf("") }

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
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (isManual) {
                val h = durationHours.toInt()
                val m = ((durationHours - h) * 60).toInt()
                Text(
                    text = "Durasi Tidur: ${h} jam ${m} menit",
                    style = MaterialTheme.typography.titleSmall,
                    color = WarmGold
                )
                Slider(
                    value = durationHours,
                    onValueChange = { durationHours = it },
                    valueRange = 2f..12f,
                    steps = 19,
                    colors = SliderDefaults.colors(thumbColor = DawnAmber, activeTrackColor = DawnAmber)
                )
            }

            Text(
                text = "Kualitas Tidur ($quality/5)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..5).forEach { star ->
                    IconButton(onClick = { quality = star }) {
                        Icon(
                            imageVector = if (star <= quality) Icons.Rounded.Star else Icons.Outlined.Star,
                            contentDescription = "Kualitas $star bintang",
                            tint = if (star <= quality) WarmGold else HairlineDusk
                        )
                    }
                }
            }

            Text(
                text = "Perasaan Saat Bangun",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SleepMood.entries.forEach { mood ->
                    val selected = mood == selectedMood
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) SerenityBlue else ElevatedDusk,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clickable { selectedMood = mood }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = mood.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MidnightObsidian else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 300) note = it },
                label = { Text("Catatan Singkat (Opsional)") },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val now = System.currentTimeMillis()
                    val bed = now - (durationHours * 60f * 60_000f).toLong()
                    onSave(bed, now, quality, selectedMood, note)
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DawnAmber,
                    contentColor = InkMidnight
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_sleep_session_button")
            ) {
                Text("Simpan Catatan Tidur")
            }
        }
    }
}

@Composable
private fun AmbientSoundCard(
    state: AmbientSoundState,
    onSelectSound: (AmbientSound) -> Unit,
    onSelectDuration: (Int) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onTogglePlay: () -> Unit
) {
    val timerPresets = listOf(15, 30, 45, 60)
    val minsLeft = state.remainingSeconds / 60
    val secsLeft = state.remainingSeconds % 60

    DuskGlassCard(
        borderColor = if (state.isPlaying) CalmSage.copy(alpha = 0.5f) else MistyLavender.copy(alpha = 0.35f)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Suara Pengantar Tidur",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = state.sound.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (state.isPlaying) {
                    PillBadge(
                        label = "%02d:%02d".format(minsLeft, secsLeft),
                        tint = CalmSage
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AmbientSound.entries.forEach { sound ->
                    val selected = sound == state.sound
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MistyLavender.copy(alpha = 0.24f) else ElevatedDusk,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MistyLavender else HairlineDusk.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .clickable { onSelectSound(sound) }
                            .testTag("ambient_sound_${sound.key}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        ) {
                            Text(
                                text = sound.displayName,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) MistyLavender else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                timerPresets.forEach { mins ->
                    val selected = mins == state.selectedMinutes
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) SerenityBlue else ElevatedDusk,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clickable { onSelectDuration(mins) }
                            .testTag("ambient_timer_$mins")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${mins}m",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) MidnightObsidian else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Column {
                Text(
                    text = "Volume Suara: ${(state.volume * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = state.volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0.05f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = MistyLavender,
                        activeTrackColor = MistyLavender
                    )
                )
            }

            Button(
                onClick = onTogglePlay,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.isPlaying) AlertRose else SerenityBlue,
                    contentColor = if (state.isPlaying) MaterialTheme.colorScheme.onError else MidnightObsidian
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("ambient_play_toggle_button")
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (state.isPlaying) "Hentikan Suara" else "Putar (${state.selectedMinutes} menit)",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

