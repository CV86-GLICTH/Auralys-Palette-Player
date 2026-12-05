package com.auralys.player

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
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

            val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }

            val launcher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    tracks = LocalAudioRepository.loadDeviceMp3(this)
                }
            }

            LaunchedEffect(Unit) {
                if (ContextCompat.checkSelfPermission(this@MainActivity, permission) == PackageManager.PERMISSION_GRANTED) {
                    tracks = LocalAudioRepository.loadDeviceMp3(this@MainActivity)
                } else {
                    launcher.launch(permission)
                }
            }

            DisposableEffect(Unit) {
                onDispose { controller.release() }
            }

            if (showTogether) {
                ListenTogetherScreen(onBack = { showTogether = false })
            } else {
                HomeScreen(
                    tracks = tracks,
                    controller = controller,
                    onOpenListenTogether = { showTogether = true }
                )
            }
        }
    }
}
