package com.auralys.player

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import com.auralys.player.audio.AudioTrack
import com.auralys.player.audio.LocalAudioRepository
import com.auralys.player.audio.MusicPlayerController
import com.auralys.player.ui.screens.HomeScreen
import com.auralys.player.ui.screens.ListenTogetherScreen
import com.auralys.player.ui.screens.NowPlayingScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        val controller = MusicPlayerController(this)

        setContent {
            var tracks by remember { mutableStateOf<List<AudioTrack>>(emptyList()) }
            var showTogether by remember { mutableStateOf(false) }
            var showNowPlaying by remember { mutableStateOf(false) }

            val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }

            val launcher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { result ->
                if (result[audioPermission] == true) {
                    tracks = LocalAudioRepository.loadDeviceMp3(this)
                }
            }

            LaunchedEffect(Unit) {
                controller.pollProgress()
            }

            LaunchedEffect(Unit) {
                if (ContextCompat.checkSelfPermission(this@MainActivity, audioPermission) == PackageManager.PERMISSION_GRANTED) {
                    tracks = LocalAudioRepository.loadDeviceMp3(this@MainActivity)
                } else {
                    val perms = buildList {
                        add(audioPermission)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }.toTypedArray()
                    launcher.launch(perms)
                }
            }

            DisposableEffect(Unit) {
                onDispose { controller.release() }
            }

            BackHandler(enabled = showNowPlaying || showTogether) {
                when {
                    showNowPlaying -> showNowPlaying = false
                    showTogether -> showTogether = false
                }
            }

            when {
                showNowPlaying -> NowPlayingScreen(
                    controller = controller,
                    onCollapse = { showNowPlaying = false }
                )
                showTogether -> ListenTogetherScreen(
                    onBack = { showTogether = false }
                )
                else -> HomeScreen(
                    tracks = tracks,
                    controller = controller,
                    onRefreshLocalTracks = {
                        tracks = LocalAudioRepository.loadDeviceMp3(this@MainActivity)
                    },
                    onOpenListenTogether = { showTogether = true },
                    onOpenNowPlaying = { showNowPlaying = true }
                )
            }
        }
    }
}
