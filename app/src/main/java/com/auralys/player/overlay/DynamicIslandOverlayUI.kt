package com.auralys.player.overlay

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralys.player.audio.EnhancedLyricLine
import kotlinx.coroutines.flow.MutableStateFlow

enum class IslandPreset(
    val label: String,
    val bgTop: Color,
    val bgBottom: Color,
    val accent: Color,
    val textColor: Color
) {
    OBSIDIAN("Hitam Klasik", Color(0xFF0E0E10), Color(0xFF1A1A1E), Color(0xFFE5B84B), Color(0xFFFDF7EC)),
    GARNET("Auralys Garnet", Color(0xFF420604), Color(0xFF210100), Color(0xFFE5B84B), Color(0xFFFDF7EC)),
    MIDNIGHT("Malam Biru", Color(0xFF0B132B), Color(0xFF1C2541), Color(0xFF5BC0BE), Color(0xFFF0F7F4)),
    AURORA("Aurora Ungu", Color(0xFF1D1135), Color(0xFF311847), Color(0xFFC77DFF), Color(0xFFF8EDEB)),
    FOREST("Hutan Gelap", Color(0xFF0D2818), Color(0xFF04471C), Color(0xFF6EEB83), Color(0xFFEDF6F9)),
    GLASS("Kaca Terang", Color(0xE6FFFFFF), Color(0xCCF3F0EA), Color(0xFF9E2A2B), Color(0xFF1F130E))
}

data class DynamicIslandUiState(
    val title: String = "Auralys Audio",
    val artist: String = "Siap memutar",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 1L,
    val activeLyric: String = "",
    val preset: IslandPreset = IslandPreset.OBSIDIAN,
    val scaleFactor: Float = 1f
)

object DynamicIslandBus {
    val lyricsFlow = MutableStateFlow<List<EnhancedLyricLine>>(emptyList())
    val presetFlow = MutableStateFlow(IslandPreset.OBSIDIAN)
}

@Composable
fun DynamicIslandOverlayUI(
    state: DynamicIslandUiState,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onOpenApp: () -> Unit,
    onCyclePreset: () -> Unit,
    onDrag: (dx: Float, dy: Float) -> Unit,
    onCloseOverlay: () -> Unit
) {
    var isExpanded by remember { mutableStateOf(false) }
    val preset = state.preset
    val progress = (state.positionMs.toFloat() / state.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .wrapContentSize()
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
            .clip(RoundedCornerShape(if (isExpanded) 26.dp else 50.dp))
            .background(Brush.verticalGradient(listOf(preset.bgTop, preset.bgBottom)))
            .border(
                width = 1.dp,
                color = preset.accent.copy(alpha = 0.45f),
                shape = RoundedCornerShape(if (isExpanded) 26.dp else 50.dp)
            )
            .clickable { isExpanded = !isExpanded }
            .animateContentSize(animationSpec = tween(220))
    ) {
        AnimatedContent(targetState = isExpanded, label = "islandMode") { expanded ->
            if (!expanded) {
                // MODE PULAU KECIL (PILL)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .widthIn(min = 190.dp, max = 270.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(preset.accent.copy(alpha = 0.2f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = preset.accent,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    val pillText = state.activeLyric.ifBlank { state.title }
                    Text(
                        text = pillText,
                        color = preset.textColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    MiniEqualizerBars(isPlaying = state.isPlaying, color = preset.accent)
                }
            } else {
                // MODE KARTU TERBUKA (EXPANDED)
                Column(
                    modifier = Modifier
                        .width(310.dp)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(preset.accent.copy(alpha = 0.22f))
                                .clickable { onOpenApp() }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Album,
                                contentDescription = "Buka Aplikasi",
                                tint = preset.accent,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onOpenApp() }
                        ) {
                            Text(
                                text = state.title,
                                color = preset.textColor,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = state.artist,
                                color = preset.textColor.copy(alpha = 0.7f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(onClick = onCyclePreset, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = "Ganti Warna",
                                tint = preset.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(onClick = onCloseOverlay, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Tutup Pulau",
                                tint = preset.textColor.copy(alpha = 0.7f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Lirik berjalan di dalam pulau
                    if (state.activeLyric.isNotBlank()) {
                        Text(
                            text = state.activeLyric,
                            color = preset.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Progres lagu
                    LinearProgressIndicator(
                        progress = { progress },
                        color = preset.accent,
                        trackColor = preset.textColor.copy(alpha = 0.2f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape)
                    )

                    // Kontrol pemutaran
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(onClick = onSkipPrevious) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "Sebelumnya",
                                tint = preset.textColor,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(preset.accent)
                                .clickable { onTogglePlayPause() }
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = preset.bgTop,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        IconButton(onClick = onSkipNext) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Berikutnya",
                                tint = preset.textColor,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniEqualizerBars(isPlaying: Boolean, color: Color) {
    val transition = rememberInfiniteTransition(label = "eq")
    val bar1 by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "b1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse),
        label = "b2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse),
        label = "b3"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.height(14.dp)
    ) {
        listOf(bar1, bar2, bar3).forEach { level ->
            val fraction = if (isPlaying) level else 0.3f
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight(fraction)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}
```
