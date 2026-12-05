package com.auralys.player.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralys.player.audio.AudioTrack
import com.auralys.player.audio.MusicPlayerController
import com.auralys.player.ui.components.LensNavBar
import com.auralys.player.ui.theme.*

@Composable
fun HomeScreen(
    tracks: List<AudioTrack>,
    controller: MusicPlayerController,
    onOpenListenTogether: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var isLiquidGlass by remember { mutableStateOf(true) }
    var selectedMood by remember { mutableStateOf("Bersantai") }
    var searchQuery by remember { mutableStateOf("") }

    val moods = listOf("Bersantai", "Senang", "Pesta", "Perjalanan")
    val filteredTracks = remember(tracks, searchQuery) {
        if (searchQuery.isBlank()) tracks
        else tracks.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
            it.artist.contains(searchQuery, ignoreCase = true)
        }
    }

    // Latar belakang dengan pendar cahaya halus (Bistre + Garnet + Goldfinch) pada mode Liquid Glass
    val rootBackground = if (isLiquidGlass) {
        Brush.radialGradient(
            colors = listOf(
                GarnetDeep.copy(alpha = 0.45f),
                BistreBg
            ),
            radius = 900f
        )
    } else {
        Brush.verticalGradient(listOf(BistreBg, BistreBg))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(rootBackground)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            // Top Bar: Judul + Switch Editorial / Liquid Glass + Tombol Dengar Bersama
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 8.dp)
            ) {
                Text(
                    text = when (selectedTab) {
                        0 -> "Beranda"
                        1 -> "Cari"
                        else -> "Pustaka"
                    },
                    color = ButterText,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Pill Switcher Editorial / Liquid Glass
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isLiquidGlass) IndianRedMuted else BistreSurface)
                            .border(1.dp, GoldfinchAccent.copy(alpha = 0.5f), CircleShape)
                            .clickable { isLiquidGlass = !isLiquidGlass }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (isLiquidGlass) "LIQUID GLASS" else "EDITORIAL",
                            color = ButterText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }

                    // Tombol Dengar Bersama
                    IconButton(
                        onClick = onOpenListenTogether,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(GoldfinchAccent.copy(alpha = 0.2f))
                    ) {
                        Icon(Icons.Rounded.Group, contentDescription = "Dengar Bersama", tint = GoldfinchAccent, modifier = Modifier.size(20.dp))
                    }
                }
            }

            if (selectedTab == 1) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari lagu atau artis MP3...", color = ButterText.copy(alpha = 0.5f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = ButterText,
                        unfocusedTextColor = ButterText,
                        focusedBorderColor = GoldfinchAccent,
                        unfocusedBorderColor = IndianRedMuted
                    ),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                )
            }

            // Filter Suasana Hati (Mood Chips)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 6.dp)
            ) {
                moods.forEach { mood ->
                    val active = mood == selectedMood
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) GoldfinchAccent else BistreSurface)
                            .border(1.dp, if (active) GoldfinchAccent else IndianRedMuted.copy(alpha = 0.4f), CircleShape)
                            .clickable { selectedMood = mood }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = mood,
                            color = if (active) BistreBg else ButterText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            if (selectedTab == 0 && filteredTracks.isNotEmpty()) {
                Text("Panggilan cepat", color = ButterText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))

                // Grid Panggilan Cepat (3 Kolom seperti di video)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(210.dp)
                ) {
                    items(filteredTracks.take(6)) { track ->
                        QuickPickCard(track = track, isLiquidGlass = isLiquidGlass) {
                            controller.playTrack(track)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Dari perangkat lokal", color = ButterText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
            }

            // Daftar Lagu MP3
            if (filteredTracks.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Tidak ada file MP3 ditemukan.\nPastikan izin audio diberikan.",
                        color = ButterText.copy(alpha = 0.7f),
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 160.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredTracks) { track ->
                        TrackListRow(
                            track = track,
                            isCurrent = controller.currentTrack?.id == track.id,
                            isLiquidGlass = isLiquidGlass,
                            onClick = { controller.playTrack(track) }
                        )
                    }
                }
            }
        }

        // Mini-Player + Navbar Lensa Mengambang di Bagian Bawah
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            controller.currentTrack?.let { activeTrack ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isLiquidGlass) Color(0xCC2E0705) else BistreSurface)
                        .border(1.dp, GoldfinchAccent.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(GarnetDeep)
                    ) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = ButterText)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(activeTrack.title, color = ButterText, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(activeTrack.artist, color = GoldfinchAccent, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { controller.togglePlayPause() }) {
                        Icon(
                            imageVector = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = ButterText,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            LensNavBar(
                selectedIndex = selectedTab,
                isLiquidGlass = isLiquidGlass,
                onSelectTab = { selectedTab = it }
            )
        }
    }
}

@Composable
private fun QuickPickCard(track: AudioTrack, isLiquidGlass: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (isLiquidGlass) GlassFill else BistreSurface)
            .border(1.dp, if (isLiquidGlass) GlassBorder else IndianRedMuted.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.linearGradient(listOf(GarnetDeep, IndianRedMuted, GoldfinchAccent))
                )
        ) {
            Icon(Icons.Rounded.Album, contentDescription = null, tint = ButterText, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = track.title,
            color = ButterText,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TrackListRow(track: AudioTrack, isCurrent: Boolean, isLiquidGlass: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isCurrent) GarnetDeep.copy(alpha = 0.45f) else if (isLiquidGlass) GlassFill else BistreSurface)
            .border(1.dp, if (isCurrent) GoldfinchAccent else IndianRedMuted.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isCurrent) GoldfinchAccent else IndianRedMuted.copy(alpha = 0.35f))
        ) {
            Icon(
                Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = if (isCurrent) BistreBg else ButterText
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(track.title, color = ButterText, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = ButterText.copy(alpha = 0.65f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
