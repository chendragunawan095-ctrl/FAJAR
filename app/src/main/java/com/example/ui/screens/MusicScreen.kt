package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MusicMoodPreset
import com.example.data.MusicRecommendation
import com.example.data.SavedMusicTrack
import com.example.data.UiState
import com.example.ui.components.DuskGlassCard
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FajarAsyncArtwork
import com.example.ui.components.PillBadge
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AlertRose
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.ElevatedDusk
import com.example.ui.theme.HairlineDusk
import com.example.ui.theme.InkMidnight
import com.example.ui.theme.MidnightObsidian
import com.example.ui.theme.MistyLavender
import com.example.ui.theme.WarmGold

@Composable
fun MusicScreen(
    selectedMood: MusicMoodPreset,
    musicRecState: UiState<List<MusicRecommendation>>,
    savedMusicState: UiState<List<SavedMusicTrack>>,
    onSelectMood: (MusicMoodPreset) -> Unit,
    onGenerateRecommendations: (String) -> Unit,
    onSaveFavorite: (MusicRecommendation) -> Unit,
    onDeleteFavorite: (SavedMusicTrack) -> Unit,
    onSpeakText: (String) -> Unit,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    var customNote by remember { mutableStateOf("") }
    val savedTracks = (savedMusicState as? UiState.Success)?.data.orEmpty()
    val savedTitles = remember(savedTracks) {
        savedTracks.map { "${it.title.lowercase()}|${it.artist.lowercase()}" }.toSet()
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
            Text(
                text = "Rekomendasi Musik",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Kurasi musik AI yang selaras dengan suasana hati dan waktu istirahat Anda.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Ambient Music Hero Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
                    .clip(RoundedCornerShape(26.dp))
            ) {
                FajarAsyncArtwork(
                    resId = R.drawable.img_music_ambient,
                    contentDescription = "Ilustrasi gelombang musik tenang",
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    MidnightObsidian.copy(alpha = 0.88f),
                                    MidnightObsidian.copy(alpha = 0.48f),
                                    MidnightObsidian.copy(alpha = 0.20f)
                                )
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column(modifier = Modifier.align(Alignment.BottomStart)) {
                        PillBadge(
                            label = "Kurasi AI · ${selectedMood.label}",
                            icon = Icons.Rounded.AutoAwesome,
                            tint = WarmGold,
                            containerColor = MidnightObsidian.copy(alpha = 0.6f)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = selectedMood.description,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
        }

        // Mood Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MusicMoodPreset.entries.forEach { preset ->
                    val selected = preset == selectedMood
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (selected) DawnAmber else ElevatedDusk,
                        border = BorderStroke(
                            1.dp,
                            if (selected) DawnAmber else HairlineDusk.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .clickable { onSelectMood(preset) }
                            .testTag("music_mood_${preset.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) InkMidnight else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Custom prompt & Generate button
        item {
            DuskGlassCard {
                OutlinedTextField(
                    value = customNote,
                    onValueChange = { if (it.length <= 140) customNote = it },
                    label = { Text("Nuansa tambahan (opsional)") },
                    placeholder = { Text("Mis. akustik santai untuk hujan pagi") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("music_prompt_input")
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { onGenerateRecommendations(customNote) },
                    enabled = musicRecState !is UiState.Loading,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DawnAmber,
                        contentColor = InkMidnight
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("generate_music_button")
                ) {
                    if (musicRecState is UiState.Loading) {
                        CircularProgressIndicator(
                            color = InkMidnight,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Meracik Rekomendasi...")
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Rekomendasikan Musik AI",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }

        // AI Results
        when (musicRecState) {
            is UiState.Error -> {
                item {
                    DuskGlassCard(borderColor = AlertRose.copy(alpha = 0.5f)) {
                        Text(
                            text = musicRecState.message,
                            color = AlertRose,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            is UiState.Success -> {
                item {
                    SectionHeader(
                        title = "Pilihan Untuk Anda",
                        subtitle = "${musicRecState.data.size} rekomendasi sesuai ${selectedMood.label}"
                    )
                }
                items(musicRecState.data, key = { "${it.title}|${it.artist}" }) { track ->
                    val isSaved = "${track.title.lowercase()}|${track.artist.lowercase()}" in savedTitles
                    MusicRecommendationCard(
                        track = track,
                        isSaved = isSaved,
                        onPlaySearch = { openMusicSearch(context, track.searchQuery) },
                        onSpeak = {
                            onSpeakText("Rekomendasi lagu ${track.title} dari ${track.artist}. ${track.reason}")
                        },
                        onSave = { if (!isSaved) onSaveFavorite(track) }
                    )
                }
            }

            is UiState.Idle, is UiState.Loading -> Unit
        }

        // Saved Favorites
        item {
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeader(
                title = "Favorit Tersimpan",
                subtitle = "Daftar putar pribadi Anda"
            )
        }

        when (savedMusicState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MistyLavender)
                    }
                }
            }

            is UiState.Error -> {
                item {
                    Text(savedMusicState.message, color = AlertRose, style = MaterialTheme.typography.bodyMedium)
                }
            }

            is UiState.Idle -> Unit

            is UiState.Success -> {
                if (savedTracks.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.MusicNote,
                            title = "Belum Ada Lagu Favorit",
                            description = "Simpan rekomendasi musik AI agar mudah ditemukan kembali saat bangun atau menjelang tidur."
                        )
                    }
                } else {
                    items(savedTracks, key = { it.id }) { fav ->
                        SavedMusicCard(
                            track = fav,
                            onPlaySearch = { openMusicSearch(context, fav.searchQuery) },
                            onDelete = { onDeleteFavorite(fav) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicRecommendationCard(
    track: MusicRecommendation,
    isSaved: Boolean,
    onPlaySearch: () -> Unit,
    onSpeak: () -> Unit,
    onSave: () -> Unit
) {
    DuskGlassCard(borderColor = WarmGold.copy(alpha = 0.28f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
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
                    Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = DawnAmber)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onSave) {
                Icon(
                    imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (isSaved) "Sudah tersimpan" else "Simpan lagu favorit",
                    tint = if (isSaved) DawnAmber else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillBadge(label = track.genre, tint = MistyLavender)
            PillBadge(label = "${track.bpm} BPM", tint = WarmGold)
        }

        if (track.reason.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = track.reason,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onPlaySearch,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DawnAmber,
                    contentColor = InkMidnight
                ),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Putar")
            }
            OutlinedButton(
                onClick = onSpeak,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Bacakan")
            }
        }
    }
}

@Composable
private fun SavedMusicCard(
    track: SavedMusicTrack,
    onPlaySearch: () -> Unit,
    onDelete: () -> Unit
) {
    DuskGlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${track.artist} · ${track.genre} · ${track.bpm} BPM",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row {
                IconButton(onClick = onPlaySearch) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Putar lagu",
                        tint = DawnAmber
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Hapus lagu favorit",
                        tint = AlertRose.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

private fun openMusicSearch(context: Context, query: String) {
    val encoded = Uri.encode(query.trim())
    val ytMusicUri = Uri.parse("https://music.youtube.com/search?q=$encoded")
    val intent = Intent(Intent.ACTION_VIEW, ytMusicUri)
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "Tidak dapat membuka pemutar musik untuk \"$query\".", Toast.LENGTH_SHORT).show()
    }
}
