package com.auralys.player.audio

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay

class MusicPlayerController(private val context: Context) {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    var playlist by mutableStateOf<List<AudioTrack>>(emptyList())
        private set
    var currentTrack by mutableStateOf<AudioTrack?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var isShuffleEnabled by mutableStateOf(false)
        private set
    var currentPositionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var sleepTimerMinutes by mutableIntStateOf(0)
        private set

    init {
        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture?.addListener({
            val controller = controllerFuture?.get() ?: return@addListener
            mediaController = controller
            syncStateFromPlayer(controller)

            controller.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    syncStateFromPlayer(controller)
                }

                override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                    isShuffleEnabled = shuffleModeEnabled
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    durationMs = controller.duration.coerceAtLeast(0L)
                }
            })
        }, ContextCompat.getMainExecutor(context))
    }

    private fun syncStateFromPlayer(player: Player) {
        isPlaying = player.isPlaying
        isShuffleEnabled = player.shuffleModeEnabled
        durationMs = player.duration.coerceAtLeast(0L)
        val index = player.currentMediaItemIndex
        if (index in playlist.indices) {
            currentTrack = playlist[index]
        }
    }

    suspend fun pollProgress() {
        while (true) {
            mediaController?.let {
                currentPositionMs = it.currentPosition.coerceAtLeast(0L)
                if (it.duration > 0L) durationMs = it.duration
            }
            delay(500L)
        }
    }

    fun setQueueAndPlay(tracks: List<AudioTrack>, startTrack: AudioTrack) {
        playlist = tracks
        currentTrack = startTrack
        val controller = mediaController ?: return

        val mediaItems = tracks.map { track ->
            MediaItem.Builder()
                .setMediaId(track.id.toString())
                .setUri(track.uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .build()
                )
                .build()
        }

        val startIndex = tracks.indexOfFirst { it.id == startTrack.id }.coerceAtLeast(0)
        controller.setMediaItems(mediaItems, startIndex, 0L)
        controller.prepare()
        controller.play()
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) controller.pause() else controller.play()
    }

    fun skipNext() {
        mediaController?.seekToNextMediaItem()
    }

    fun skipPrevious() {
        mediaController?.seekToPreviousMediaItem()
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs)
        currentPositionMs = positionMs
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        controller.shuffleModeEnabled = !controller.shuffleModeEnabled
        isShuffleEnabled = controller.shuffleModeEnabled
    }

    fun cycleSleepTimer() {
        sleepTimerMinutes = when (sleepTimerMinutes) {
            0 -> 15
            15 -> 30
            30 -> 60
            else -> 0
        }
    }

    fun release() {
        // Hanya melepas koneksi UI ke Service; audio tetap menyala di latar belakang!
        controllerFuture?.let { MediaController.releaseFuture(it) }
    }
}
