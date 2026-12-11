package com.auralys.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralys.player.audio.EqPreset
import com.auralys.player.audio.MusicPlayerController
import com.auralys.player.audio.SoundStyle
import com.auralys.player.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioEffectsSheet(
    controller: MusicPlayerController,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = BistreSurface,
        contentColor = ButterText
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "Gaya Suara",
                color = ButterText,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SoundStyle.entries) { style ->
                    val selected = controller.currentSoundStyle == style
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) GoldfinchAccent else GarnetDeep.copy(alpha = 0.6f))
                            .border(
                                1.dp,
                                if (selected) GoldfinchAccent else IndianRedMuted.copy(alpha = 0.5f),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { controller.selectSoundStyle(style) }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = style.label,
                            color = if (selected) BistreBg else ButterText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            HorizontalDivider(color = IndianRedMuted.copy(alpha = 0.35f))

            Text(
                text = "Ekualiser",
                color = ButterText,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EqPreset.entries.filter { it != EqPreset.CUSTOM }) { preset ->
                    val selected = controller.currentEqPreset == preset
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) GoldfinchAccent else GarnetDeep.copy(alpha = 0.5f))
                            .clickable { controller.selectEqPreset(preset) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = preset.label,
                            color = if (selected) BistreBg else ButterText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (controller.eqBandFreqsHz.isEmpty()) {
                Text(
                    text = "Putar lagu terlebih dahulu untuk mengaktifkan slider frekuensi perangkat.",
                    color = ButterText.copy(alpha = 0.65f),
                    fontSize = 12.sp
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    controller.eqBandFreqsHz.forEachIndexed { index, freqHz ->
                        val levelMb = controller.eqBandLevelsMb.getOrElse(index) { 0 }
                        val freqLabel = if (freqHz >= 1000) "${freqHz / 1000} kHz" else "$freqHz Hz"
                        val dbLabel = "${levelMb / 100} dB"

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = freqLabel,
                                color = ButterText.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                modifier = Modifier.width(56.dp)
                            )
                            Slider(
                                value = levelMb.toFloat(),
                                onValueChange = { controller.setEqBandLevel(index, it.toInt()) },
                                valueRange = controller.eqMinLevelMb.toFloat()..controller.eqMaxLevelMb.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = GoldfinchAccent,
                                    activeTrackColor = GoldfinchAccent,
                                    inactiveTrackColor = ButterText.copy(alpha = 0.2f)
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = dbLabel,
                                color = GoldfinchAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(46.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
