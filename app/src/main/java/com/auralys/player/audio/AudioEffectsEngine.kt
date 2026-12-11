package com.auralys.player.audio

import android.media.audiofx.Equalizer
import android.media.audiofx.PresetReverb
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.exoplayer.ExoPlayer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class SoundStyle(
    val label: String,
    val speed: Float,
    val pitch: Float,
    val reverbPreset: Short,
    val is8D: Boolean = false,
    val isLofi: Boolean = false
) {
    NORMAL("Normal", 1.0f, 1.0f, PresetReverb.PRESET_NONE),
    SPED_UP("Sped up", 1.20f, 1.0f, PresetReverb.PRESET_NONE),
    SLOWED_REVERB("Slowed + reverb", 0.85f, 0.90f, PresetReverb.PRESET_LARGEHALL),
    NIGHTCORE("Nightcore", 1.25f, 1.22f, PresetReverb.PRESET_NONE),
    LO_FI("Lo-fi", 0.94f, 0.96f, PresetReverb.PRESET_SMALLROOM, isLofi = true),
    CONCERT("Concert", 1.0f, 1.0f, PresetReverb.PRESET_LARGEHALL),
    AUDIO_8D("8D", 1.0f, 1.0f, PresetReverb.PRESET_MEDIUMHALL, is8D = true)
}

enum class EqPreset(val label: String) {
    FLAT("Datar"),
    BASS_BOOST("Bass kuat"),
    TREBLE_BOOST("Treble kuat"),
    VOCAL("Vokal"),
    CUSTOM("Kustom")
}

class Spatial8DAudioProcessor : BaseAudioProcessor() {
    @Volatile
    var is8dEnabled: Boolean = false

    private var phase = 0.0
    private var sampleRateHz = 44100

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount != 2) {
            return AudioProcessor.AudioFormat.NOT_ENABLED
        }
        sampleRateHz = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        if (!is8dEnabled) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        out.order(ByteOrder.LITTLE_ENDIAN)

        val phaseStep = (2.0 * PI * 0.14) / sampleRateHz.toDouble()

        while (inputBuffer.remaining() >= 4) {
            val leftSample = inputBuffer.short.toFloat()
            val rightSample = inputBuffer.short.toFloat()

            val pan = (sin(phase) + 1.0) * 0.5
            val leftGain = (0.30 + 0.70 * cos(pan * PI * 0.5)).toFloat()
            val rightGain = (0.30 + 0.70 * sin(pan * PI * 0.5)).toFloat()

            val newLeft = (leftSample * leftGain).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            val newRight = (rightSample * rightGain).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()

            out.putShort(newLeft)
            out.putShort(newRight)

            phase += phaseStep
            if (phase >= 2.0 * PI) phase -= 2.0 * PI
        }

        while (inputBuffer.hasRemaining()) {
            out.put(inputBuffer.get())
        }
        out.flip()
    }

    override fun onReset() {
        phase = 0.0
    }
}

object AudioEffectsManager {
    val spatial8DProcessor = Spatial8DAudioProcessor()

    private var playerRef: ExoPlayer? = null
    private var equalizer: Equalizer? = null
    private var presetReverb: PresetReverb? = null
    private var currentSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    var currentSoundStyle by mutableStateOf(SoundStyle.NORMAL)
        private set
    var currentEqPreset by mutableStateOf(EqPreset.FLAT)
        private set
    var bandFreqsHz by mutableStateOf<List<Int>>(emptyList())
        private set
    var bandLevelsMb by mutableStateOf<List<Int>>(emptyList())
        private set
    var minLevelMb by mutableIntStateOf(-1500)
        private set
    var maxLevelMb by mutableIntStateOf(1500)
        private set

    fun attachPlayer(player: ExoPlayer) {
        playerRef = player
        val sessionId = player.audioSessionId
        if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId != 0) {
            bindAudioSession(sessionId)
        }
        applySoundStyle(currentSoundStyle)
    }

    fun onAudioSessionIdChanged(sessionId: Int) {
        if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId != 0) {
            bindAudioSession(sessionId)
        }
    }

    private fun bindAudioSession(sessionId: Int) {
        if (currentSessionId == sessionId && equalizer != null) return
        releaseEffects()
        currentSessionId = sessionId

        try {
            val eq = Equalizer(0, sessionId).apply { enabled = true }
            equalizer = eq

            val range = eq.bandLevelRange
            minLevelMb = range[0].toInt()
            maxLevelMb = range[1].toInt()

            val count = eq.numberOfBands.toInt()
            bandFreqsHz = (0 until count).map { band -> eq.getCenterFreq(band.toShort()) / 1000 }
            if (bandLevelsMb.size != count) {
                bandLevelsMb = List(count) { 0 }
            }
            applyEqLevelsToHardware(bandLevelsMb)
        } catch (_: Exception) {
            equalizer = null
        }

        try {
            presetReverb = PresetReverb(0, sessionId).apply {
                preset = currentSoundStyle.reverbPreset
                enabled = currentSoundStyle.reverbPreset != PresetReverb.PRESET_NONE
            }
        } catch (_: Exception) {
            presetReverb = null
        }
    }

    fun applySoundStyle(style: SoundStyle) {
        currentSoundStyle = style
        spatial8DProcessor.is8dEnabled = style.is8D

        playerRef?.playbackParameters = PlaybackParameters(style.speed, style.pitch)

        try {
            presetReverb?.apply {
                preset = style.reverbPreset
                enabled = style.reverbPreset != PresetReverb.PRESET_NONE
            }
        } catch (_: Exception) {
        }

        if (style.isLofi) {
            applyLofiCurve()
        } else if (currentEqPreset != EqPreset.CUSTOM) {
            applyEqPreset(currentEqPreset)
        }
    }

    fun applyEqPreset(preset: EqPreset) {
        currentEqPreset = preset
        val count = bandFreqsHz.size.coerceAtLeast(5)
        val levels = when (preset) {
            EqPreset.FLAT -> List(count) { 0 }
            EqPreset.BASS_BOOST -> List(count) { idx ->
                when (idx) {
                    0 -> (maxLevelMb * 0.75f).roundToInt()
                    1 -> (maxLevelMb * 0.45f).roundToInt()
                    else -> 0
                }
            }
            EqPreset.TREBLE_BOOST -> List(count) { idx ->
                if (idx >= count - 2) (maxLevelMb * 0.65f).roundToInt() else 0
            }
            EqPreset.VOCAL -> List(count) { idx ->
                when (idx) {
                    0 -> (minLevelMb * 0.25f).roundToInt()
                    count / 2 - 1, count / 2 -> (maxLevelMb * 0.55f).roundToInt()
                    else -> 0
                }
            }
            EqPreset.CUSTOM -> bandLevelsMb
        }
        bandLevelsMb = levels
        applyEqLevelsToHardware(levels)
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        if (bandIndex !in bandLevelsMb.indices) return
        currentEqPreset = EqPreset.CUSTOM
        val clamped = levelMb.coerceIn(minLevelMb, maxLevelMb)
        val updated = bandLevelsMb.toMutableList().apply { this[bandIndex] = clamped }
        bandLevelsMb = updated
        try {
            equalizer?.setBandLevel(bandIndex.toShort(), clamped.toShort())
        } catch (_: Exception) {
        }
    }

    private fun applyLofiCurve() {
        val count = bandFreqsHz.size.coerceAtLeast(5)
        val lofiLevels = List(count) { idx ->
            when {
                idx == 0 -> (minLevelMb * 0.30f).roundToInt()
                idx == count / 2 -> (maxLevelMb * 0.25f).roundToInt()
                idx >= count - 2 -> (minLevelMb * 0.65f).roundToInt()
                else -> 0
            }
        }
        bandLevelsMb = lofiLevels
        applyEqLevelsToHardware(lofiLevels)
    }

    private fun applyEqLevelsToHardware(levels: List<Int>) {
        val eq = equalizer ?: return
        try {
            val count = eq.numberOfBands.toInt()
            for (i in 0 until count) {
                val lvl = levels.getOrElse(i) { 0 }.coerceIn(minLevelMb, maxLevelMb)
                eq.setBandLevel(i.toShort(), lvl.toShort())
            }
        } catch (_: Exception) {
        }
    }

    fun release() {
        releaseEffects()
        playerRef = null
    }

    private fun releaseEffects() {
        try { equalizer?.release() } catch (_: Exception) {}
        try { presetReverb?.release() } catch (_: Exception) {}
        equalizer = null
        presetReverb = null
        currentSessionId = C.AUDIO_SESSION_ID_UNSET
    }
}
