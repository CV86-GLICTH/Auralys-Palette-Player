package com.auralys.player.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralys.player.audio.EnhancedLrcParser
import com.auralys.player.audio.EnhancedLyricLine
import com.auralys.player.audio.MusicPlayerController
import com.auralys.player.audio.WordToken
import com.auralys.player.ui.components.ImportPlaylistDialog
import com.auralys.player.ui.theme.*
import java.util.Locale

@Composable
fun NowPlayingScreen(
    controller: MusicPlayerController,
    onCollapse: () -> Unit
) {
    val track = controller.currentTrack ?: return
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current

    val duration = controller.durationMs.coerceAtLeast(track.duration).coerceAtLeast(1L)
    val position = controller.currentPositionMs.coerceIn(0L, duration)
    var sliderPosition by remember { mutableFloatStateOf(position.toFloat()) }
    var isDraggingSlider by remember { mutableStateOf(false) }

    val enhancedLyrics = controller.enhancedLyrics.ifEmpty {
        remember(controller.syncedLyrics, duration) {
            EnhancedLrcParser.fromPlainLines(
                lines = controller.syncedLyrics.map { it.timeMs to it.text },
                totalDurationMs = duration
            )
        }
    }

    val activeLyricIndex = remember(enhancedLyrics, position) {
        enhancedLyrics.indexOfLast { it.timeMs <= position }
    }
    val lyricListState = rememberLazyListState()

    LaunchedEffect(activeLyricIndex, showLyricsSheet) {
        if (showLyricsSheet && activeLyricIndex >= 0) {
            lyricListState.animateScrollToItem((activeLyricIndex - 1).coerceAtLeast(0))
        }
    }

    LaunchedEffect(position, isDraggingSlider) {
        if (!isDraggingSlider) sliderPosition = position.toFloat()
    }

    if (showImportDialog) {
        ImportPlaylistDialog(
            onDismiss = { showImportDialog = false },
            onImportSuccess = { _, _ -> controller.refreshPlaylists() }
        )
    }

    if (showAddToPlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showAddToPlaylistDialog = false },
            containerColor = BistreSurface,
            title = { Text("Tambahkan ke Playlist", color = ButterText, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        placeholder = { Text("Buat playlist baru...", color = ButterText.copy(alpha = 0.5f)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = ButterText,
                            unfocusedTextColor = ButterText,
                            focusedBorderColor = GoldfinchAccent,
                            unfocusedBorderColor = IndianRedMuted
                        )
                    )
                    Button(
                        onClick = {
                            if (newPlaylistName.isNotBlank()) {
                                controller.createPlaylist(newPlaylistName)
                                controller.addTrackToPlaylist(newPlaylistName.trim(), track)
                                newPlaylistName = ""
                                showAddToPlaylistDialog = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldfinchAccent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("+ Buat & Simpan", color = BistreBg, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            showAddToPlaylistDialog = false
                            showImportDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Impor Spotify / CSV / M3U", color = GoldfinchAccent, fontWeight = FontWeight.Bold)
                    }

                    controller.userPlaylists.forEach { pl ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(GarnetDeep.copy(alpha = 0.4f))
                                .clickable {
                                    controller.addTrackToPlaylist(pl.name, track)
                                    showAddToPlaylistDialog = false
                                }
                                .padding(12.dp)
                        ) {
                            Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = GoldfinchAccent)
                            Spacer(Modifier.width(10.dp))
                            Text("${pl.name} (${pl.tracks.size} lagu)", color = ButterText)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddToPlaylistDialog = false }) {
                    Text("Tutup", color = GoldfinchAccent)
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(GarnetDeep, Color(0xFF4A0703), BistreBg)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 10.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header Atas
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onCollapse) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Tutup", tint = ButterText, modifier = Modifier.size(32.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (track.isOnline) "Memainkan dari YouTube Music" else "Memainkan dari Pustaka Lokal",
                        color = ButterText.copy(alpha = 0.75f),
                        fontSize = 11.sp
                    )
                    Text("Auralys Audio", color = ButterText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { showLyricsSheet = !showLyricsSheet }) {
                    Icon(Icons.Rounded.Lyrics, contentDescription = "Lirik", tint = if (enhancedLyrics.isNotEmpty()) GoldfinchAccent else ButterText)
                }
            }

            // Tengah: Beralih antara Artwork Besar atau Synced Lyrics Fullscreen (kata demi kata)
            if (showLyricsSheet) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0x66210100))
                        .border(1.dp, IndianRedMuted.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                        .padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                    ) {
                        Text(
                            text = if (controller.isLoadingLyrics) {
                                "Mencari lirik..."
                            } else if (controller.lyricsSource.isNotEmpty()) {
                                "Sumber: ${controller.lyricsSource}"
                            } else {
                                "Lirik"
                            },
                            color = GoldfinchAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("LRCLIB", "NetEase").forEach { src ->
                                val selected = controller.lyricsSource.startsWith(src, ignoreCase = true)
                                Text(
                                    text = src,
                                    color = if (selected) BistreBg else ButterText.copy(alpha = 0.8f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) GoldfinchAccent else GarnetDeep.copy(alpha = 0.6f))
                                        .clickable { controller.reloadLyrics(src) }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (enhancedLyrics.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                if (controller.isLoadingLyrics) {
                                    "Memuat lirik dari beberapa sumber..."
                                } else {
                                    "Synced lyrics tidak tersedia untuk lagu ini.\nCoba ganti sumber lirik di pojok kanan atas."
                                },
                                color = ButterText.copy(alpha = 0.7f),
                                fontSize = 14.sp
                            )
                        }
                    } else {
                        WordByWordLyricsList(
                            lines = enhancedLyrics,
                            activeIndex = activeLyricIndex,
                            positionMs = position,
                            listState = lyricListState,
                            onSeekTo = { controller.seekTo(it) }
                        )
                    }
                }
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .padding(vertical = 8.dp)
                        .shadow(24.dp, RoundedCornerShape(18.dp))
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(GoldfinchAccent, IndianRedMuted, GarnetDeep, BistreBg)))
                        .border(1.dp, ButterText.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.Album, contentDescription = null, tint = ButterText.copy(alpha = 0.9f), modifier = Modifier.size(110.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (controller.isLoadingStream) "MEMUAT STREAM..." else "AURALYS AUDIO",
                            color = ButterText.copy(alpha = 0.75f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
                        )
                    }
                }
            }

            // Kontrol Bawah
            Column(modifier = Modifier.fillMaxWidth()) {
                val currentLyricText = enhancedLyrics.getOrNull(activeLyricIndex)?.text ?: "♪ ${track.title}"
                Text(
                    text = currentLyricText,
                    color = GoldfinchAccent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(track.title, color = ButterText, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, color = ButterText.copy(alpha = 0.7f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    IconButton(
                        onClick = { showAddToPlaylistDialog = true },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .border(1.8.dp, ButterText, CircleShape)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Tambah ke Playlist", tint = ButterText, modifier = Modifier.size(20.dp))
                    }
                }

                Spacer(Modifier.height(8.dp))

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

                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(formatTime(sliderPosition.toLong()), color = ButterText.copy(alpha = 0.75f), fontSize = 11.sp)
                    Text(formatTime(duration), color = ButterText.copy(alpha = 0.75f), fontSize = 11.sp)
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(onClick = { controller.toggleShuffle() }) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "Acak", tint = if (controller.isShuffleEnabled) GoldfinchAccent else ButterText.copy(alpha = 0.7f))
                    }
                    IconButton(onClick = { controller.skipPrevious() }) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Sebelumnya", tint = ButterText, modifier = Modifier.size(36.dp))
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(ButterText)
                            .clickable { controller.togglePlayPause() }
                    ) {
                        Icon(
                            imageVector = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = BistreBg,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    IconButton(onClick = { controller.skipNext() }) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Berikutnya", tint = ButterText, modifier = Modifier.size(36.dp))
                    }
                    IconButton(onClick = { controller.cycleSleepTimer() }) {
                        Icon(Icons.Rounded.Timer, contentDescription = "Timer", tint = if (controller.sleepTimerMinutes > 0) GoldfinchAccent else ButterText.copy(alpha = 0.7f))
                    }
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SpeakerGroup, contentDescription = null, tint = GoldfinchAccent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (track.isOnline) "Online Stream (Tanpa Iklan)" else "Mode Offline Lokal",
                            color = GoldfinchAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Icon(
                            Icons.Rounded.Share,
                            contentDescription = "Bagikan",
                            tint = ButterText.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp).clickable {
                                clipboard.setText(AnnotatedString("${track.title} - ${track.artist}"))
                            }
                        )
                        Icon(
                            Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = "Antrean",
                            tint = ButterText.copy(alpha = 0.85f),
                            modifier = Modifier.size(22.dp).clickable { onCollapse() }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(GarnetDeep)
                        .border(1.dp, IndianRedMuted.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                        .clickable { showLyricsSheet = !showLyricsSheet }
                        .padding(horizontal = 16.dp, vertical = 13.dp)
                ) {
                    Text(
                        text = if (showLyricsSheet) "Tutup pratinjau lirik" else "Pratinjau lirik (${enhancedLyrics.size} baris)",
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
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordByWordLyricsList(
    lines: List<EnhancedLyricLine>,
    activeIndex: Int,
    positionMs: Long,
    listState: LazyListState,
    onSeekTo: (Long) -> Unit
) {
    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(lines) { idx, line ->
            val isActive = idx == activeIndex
            val isPassed = idx < activeIndex

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSeekTo(line.timeMs) }
                    .padding(vertical = 2.dp)
            ) {
                if (isActive && line.words.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        line.words.forEach { token ->
                            AnimatedWordText(
                                token = token,
                                positionMs = positionMs,
                                onClick = { onSeekTo(token.startTimeMs) }
                            )
                        }
                    }
                } else {
                    Text(
                        text = line.text,
                        color = when {
                            isActive -> GoldfinchAccent
                            isPassed -> ButterText.copy(alpha = 0.55f)
                            else -> ButterText.copy(alpha = 0.35f)
                        },
                        fontSize = if (isActive) 21.sp else 16.sp,
                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                        lineHeight = if (isActive) 28.sp else 22.sp
                    )
                }

                if (!line.translation.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = line.translation,
                        color = ButterText.copy(alpha = if (isActive) 0.8f else 0.45f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun AnimatedWordText(
    token: WordToken,
    positionMs: Long,
    onClick: () -> Unit
) {
    val rawProgress = ((positionMs - token.startTimeMs).toFloat() /
        (token.endTimeMs - token.startTimeMs).coerceAtLeast(1L)).coerceIn(0f, 1f)

    val progress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 80, easing = LinearEasing),
        label = "wordFill"
    )

    val textStyle = when {
        progress <= 0.01f -> TextStyle(
            color = ButterText.copy(alpha = 0.38f),
            fontSize = 21.sp,
            fontWeight = FontWeight.ExtraBold
        )
        progress >= 0.99f -> TextStyle(
            color = GoldfinchAccent,
            fontSize = 21.sp,
            fontWeight = FontWeight.ExtraBold
        )
        else -> TextStyle(
            brush = Brush.horizontalGradient(
                0.0f to GoldfinchAccent,
                progress to GoldfinchAccent,
                (progress + 0.02f).coerceAtMost(1.0f) to ButterText.copy(alpha = 0.38f),
                1.0f to ButterText.copy(alpha = 0.38f)
            ),
            fontSize = 21.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }

    Text(
        text = token.text,
        style = textStyle,
        modifier = Modifier.clickable { onClick() }
    )
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
