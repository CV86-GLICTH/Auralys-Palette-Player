package com.auralys.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralys.player.audio.MusicPlayerController
import com.auralys.player.ui.theme.*
import java.util.Locale

@Composable
fun NowPlayingScreen(
    controller: MusicPlayerController,
    onCollapse: () -> Unit
) {
    val track = controller.currentTrack ?: return
    var isLiked by remember(track.id) { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    val duration = controller.durationMs.coerceAtLeast(track.duration).coerceAtLeast(1L)
    val position = controller.currentPositionMs.coerceIn(0L, duration)
    var sliderPosition by remember { mutableFloatStateOf(position.toFloat()) }
    var isDraggingSlider by remember { mutableStateOf(false) }

    LaunchedEffect(position, isDraggingSlider) {
        if (!isDraggingSlider) {
            sliderPosition = position.toFloat()
        }
    }

    // Latar belakang gradien hangat ala Spotify (Garnet -> Bistre)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        GarnetDeep,
                        Color(0xFF4A0703),
                        BistreBg
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 10.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Header Atas: Tombol Turun + Info Sumber Playlist + Menu Titik Tiga
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onCollapse) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Tutup",
                        tint = ButterText,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Memainkan dari Pustaka Lokal",
                        color = ButterText.copy(alpha = 0.75f),
                        fontSize = 11.sp
                    )
                    Text(
                        text = "Auralys — Koleksi MP3",
                        color = ButterText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(onClick = { showLyricsSheet = !showLyricsSheet }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Opsi",
                        tint = ButterText
                    )
                }
            }

            // 2. Artwork Besar di Tengah (Gaya Kartu Album Spotify)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .padding(vertical = 8.dp)
                    .shadow(24.dp, RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                GoldfinchAccent,
                                IndianRedMuted,
                                GarnetDeep,
                                BistreBg
                            )
                        )
                    )
                    .border(1.dp, ButterText.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Album,
                        contentDescription = null,
                        tint = ButterText.copy(alpha = 0.9f),
                        modifier = Modifier.size(110.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "AURALYS AUDIO",
                        color = ButterText.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                }
            }

            // 3. Baris Sorotan Lirik + Judul Lagu + Artis + Tombol Tambah (+)
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "♪ ${track.title}",
                    color = ButterText.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(10.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = track.title,
                            color = ButterText,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track.artist,
                            color = ButterText.copy(alpha = 0.7f),
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = { isLiked = !isLiked },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .border(
                                width = 1.8.dp,
                                color = if (isLiked) GoldfinchAccent else ButterText,
                                shape = CircleShape
                            )
                            .background(if (isLiked) GoldfinchAccent else Color.Transparent)
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Check else Icons.Rounded.Add,
                            contentDescription = "Favorit",
                            tint = if (isLiked) BistreBg else ButterText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // 4. Seekbar Durasi Interaktif + Waktu (0:03 — 3:54)
                Slider(
                    value = sliderPosition,
                    onValueChange = {
                        isDraggingSlider = true
                        sliderPosition = it
                    },
                    onValueChangeFinished = {
                        controller.seekTo(sliderPosition.toLong())
                        isDraggingSlider = false
                    },
                    valueRange = 0f..duration.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = ButterText,
                        activeTrackColor = ButterText,
                        inactiveTrackColor = ButterText.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.fillMaxWidth().height(24.dp)
                )

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = formatTime(sliderPosition.toLong()),
                        color = ButterText.copy(alpha = 0.75f),
                        fontSize = 11.sp
                    )
                    Text(
                        text = formatTime(duration),
                        color = ButterText.copy(alpha = 0.75f),
                        fontSize = 11.sp
                    )
                }

                Spacer(Modifier.height(8.dp))

                // 5. Tombol Kontrol Utama: Shuffle, Prev, Play/Pause Bulat Besar, Next, Sleep Timer
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(onClick = { controller.toggleShuffle() }) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Acak",
                            tint = if (controller.isShuffleEnabled) GoldfinchAccent else ButterText.copy(alpha = 0.7f),
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    IconButton(onClick = { controller.skipPrevious() }) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Sebelumnya",
                            tint = ButterText,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    // Tombol Play / Pause Bulat Besar
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .background(ButterText)
                            .clickable { controller.togglePlayPause() }
                    ) {
                        Icon(
                            imageVector = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = BistreBg,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    IconButton(onClick = { controller.skipNext() }) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Berikutnya",
                            tint = ButterText,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    IconButton(onClick = { controller.cycleSleepTimer() }) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = "Timer Tidur",
                                tint = if (controller.sleepTimerMinutes > 0) GoldfinchAccent else ButterText.copy(alpha = 0.7f),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // 6. Baris Ikon Bawah (Perangkat, Share, Antrean)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.SpeakerGroup,
                            contentDescription = "Perangkat",
                            tint = GoldfinchAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (controller.sleepTimerMinutes > 0) "Timer ${controller.sleepTimerMinutes}m" else "Perangkat Ini",
                            color = GoldfinchAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Bagikan",
                            tint = ButterText.copy(alpha = 0.85f),
                            modifier = Modifier
                                .size(20.dp)
                                .clickable {
                                    clipboard.setText(AnnotatedString("${track.title} - ${track.artist}"))
                                }
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = "Antrean",
                            tint = ButterText.copy(alpha = 0.85f),
                            modifier = Modifier
                                .size(22.dp)
                                .clickable { onCollapse() }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // 7. Kartu "Pratinjau lirik" di Bawah (Seperti Spotify)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(GarnetDeep)
                        .border(1.dp, IndianRedMuted.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                        .clickable { showLyricsSheet = !showLyricsSheet }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Pratinjau lirik",
                            color = ButterText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = if (showLyricsSheet) Icons.Rounded.ExpandMore else Icons.Rounded.OpenInFull,
                            contentDescription = null,
                            tint = ButterText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (showLyricsSheet) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Memutar file audio lokal:\n${track.title}\nArtis: ${track.artist}\n\n(Audio tetap berjalan di atas aplikasi lain saat layar dikunci atau berpindah aplikasi)",
                            color = ButterText.copy(alpha = 0.9f),
                            fontSize = 13.sp,
                            lineHeight = 20.sp
                        )
                    }
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
