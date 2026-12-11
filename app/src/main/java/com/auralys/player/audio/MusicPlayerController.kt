package com.auralys.player.audio

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.widget.Toast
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
import com.auralys.player.overlay.DynamicIslandBus
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MusicPlayerController(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var lyricsJob: Job? = null

    var playlist by mutableStateOf<List<AudioTrack>>(emptyList())
        private set
    var currentTrack by mutableStateOf<AudioTrack?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var isLoadingStream by mutableStateOf(false)
        private set
    var isShuffleEnabled by mutableStateOf(false)
        private set
    var currentPositionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var sleepTimerMinutes by mutableIntStateOf(0)
        private set

    var syncedLyrics by mutableStateOf<List<LyricLine>>(emptyList())
        private set
    var enhancedLyrics by mutableStateOf<List<EnhancedLyricLine>>(emptyList())
        private set
    var lyricsSource by mutableStateOf("")
        private set
    var isLoadingLyrics by mutableStateOf(false)
        private set

    var userPlaylists by mutableStateOf<List<UserPlaylist>>(PlaylistStorage.loadPlaylists(context))
        private set
    var recentPlayed by mutableStateOf<List<AudioTrack>>(emptyList())
        private set

    val currentSoundStyle: SoundStyle get() = AudioEffectsManager.currentSoundStyle
    val currentEqPreset: EqPreset get() = AudioEffectsManager.currentEqPreset
    val eqBandFreqsHz: List<Int> get() = AudioEffectsManager.bandFreqsHz
    val eqBandLevelsMb: List<Int> get() = AudioEffectsManager.bandLevelsMb
    val eqMinLevelMb: Int get() = AudioEffectsManager.minLevelMb
    val eqMaxLevelMb: Int get() = AudioEffectsManager.maxLevelMb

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
                    currentTrack?.let { loadLyricsFor(it) }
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

    private fun loadLyricsFor(track: AudioTrack, preferredSource: String? = null) {
        lyricsJob?.cancel()
        syncedLyrics = emptyList()
        enhancedLyrics = emptyList()
        DynamicIslandBus.lyricsFlow.value = emptyList()
        lyricsSource = ""
        isLoadingLyrics = true

        lyricsJob = scope.launch {
            val targetDuration = durationMs.coerceAtLeast(track.duration).coerceAtLeast(180_000L)
            val result = OnlineMusicService.fetchEnhancedLyrics(
                title = track.title,
                artist = track.artist,
                durationMs = targetDuration,
                preferredSource = preferredSource
            )
            enhancedLyrics = result.lines
            syncedLyrics = result.lines.map { LyricLine(it.timeMs, it.text) }
            DynamicIslandBus.lyricsFlow.value = result.lines
            lyricsSource = result.sourceName
            isLoadingLyrics = false
        }
    }

    fun reloadLyrics(preferredSource: String? = null) {
        currentTrack?.let { loadLyricsFor(it, preferredSource) }
    }

    fun selectSoundStyle(style: SoundStyle) {
        AudioEffectsManager.applySoundStyle(style)
    }

    fun selectEqPreset(preset: EqPreset) {
        AudioEffectsManager.applyEqPreset(preset)
    }

    fun setEqBandLevel(bandIndex: Int, levelMb: Int) {
        AudioEffectsManager.setBandLevel(bandIndex, levelMb)
    }

    suspend fun pollProgress() {
        while (true) {
            mediaController?.let {
                currentPositionMs = it.currentPosition.coerceAtLeast(0L)
                if (it.duration > 0L) durationMs = it.duration
            }
            delay(if (isPlaying) 80L else 250L)
        }
    }

    fun setQueueAndPlay(tracks: List<AudioTrack>, startTrack: AudioTrack) {
        currentTrack = startTrack
        recentPlayed = (listOf(startTrack) + recentPlayed.filterNot { it.id == startTrack.id }).take(10)
        loadLyricsFor(startTrack)

        if (startTrack.isOnline && startTrack.streamId != null) {
            playlist = listOf(startTrack)
            isLoadingStream = true
            scope.launch {
                val streamUrl = OnlineMusicService.resolveAudioStreamUrl(startTrack.streamId)
                isLoadingStream = false
                if (streamUrl != null) {
                    val item = MediaItem.Builder()
                        .setMediaId(startTrack.id.toString())
                        .setUri(Uri.parse(streamUrl))
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(startTrack.title)
                                .setArtist(startTrack.artist)
                                .build()
                        )
                        .build()
                    mediaController?.setMediaItem(item)
                    mediaController?.prepare()
                    mediaController?.play()
                } else {
                    Toast.makeText(context, "Gagal memuat stream audio online", Toast.LENGTH_SHORT).show()
                }
            }
            return
        }

        val localOnly = tracks.filter { !it.isOnline }
        playlist = localOnly
        val controller = mediaController ?: return

        val mediaItems = localOnly.map { track ->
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

        val startIndex = localOnly.indexOfFirst { it.id == startTrack.id }.coerceAtLeast(0)
        controller.setMediaItems(mediaItems, startIndex, 0L)
        controller.prepare()
        controller.play()
    }

    fun saveTrackOffline(track: AudioTrack, onComplete: () -> Unit) {
        Toast.makeText(context, "Mengunduh ${track.title} untuk mode offline...", Toast.LENGTH_SHORT).show()
        scope.launch {
            val file = OnlineMusicService.downloadForOffline(context, track)
            if (file != null) {
                Toast.makeText(context, "Tersimpan offline: ${track.title}", Toast.LENGTH_SHORT).show()
                onComplete()
            } else {
                Toast.makeText(context, "Gagal mengunduh lagu", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        val updated = userPlaylists + UserPlaylist(name.trim(), emptyList())
        userPlaylists = updated
        PlaylistStorage.savePlaylists(context, updated)
    }

    fun refreshPlaylists() {
        userPlaylists = PlaylistStorage.loadPlaylists(context)
    }

    fun addTrackToPlaylist(playlistName: String, track: AudioTrack) {
        val updated = userPlaylists.map { pl ->
            if (pl.name == playlistName && pl.tracks.none { it.id == track.id }) {
                pl.copy(tracks = pl.tracks + track)
            } else pl
        }
        userPlaylists = updated
        PlaylistStorage.savePlaylists(context, updated)
        Toast.makeText(context, "Ditambahkan ke $playlistName", Toast.LENGTH_SHORT).show()
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) controller.pause() else controller.play()
    }

    fun skipNext() = mediaController?.seekToNextMediaItem()
    fun skipPrevious() = mediaController?.seekToPreviousMediaItem()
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
        lyricsJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
    }
}
