package com.auralys.player.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.auralys.player.MainActivity
import com.auralys.player.audio.PlaybackService
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class DynamicIslandService : Service() {

    private lateinit var windowManager: WindowManager
    private var overlayView: ComposeView? = null
    private lateinit var layoutParams: WindowManager.LayoutParams
    private val lifecycleOwner = OverlayLifecycleOwner()

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var pollJob: Job? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    private var uiState by mutableStateOf(DynamicIslandUiState())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        lifecycleOwner.onCreate()
        lifecycleOwner.onStart()
        lifecycleOwner.onResume()

        setupOverlayWindow()
        connectToPlaybackService()
    }

    private fun startForegroundNotification() {
        val channelId = "auralys_dynamic_island"
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Auralys Dynamic Island",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }

        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Auralys Dynamic Island Aktif")
            .setContentText("Ketuk untuk membuka pemutar musik")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun setupOverlayWindow() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = 44
        }

        overlayView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)

            setContent {
                val preset by DynamicIslandBus.presetFlow.collectAsState()
                DynamicIslandOverlayUI(
                    state = uiState.copy(preset = preset),
                    onTogglePlayPause = {
                        val c = mediaController ?: return@DynamicIslandOverlayUI
                        if (c.isPlaying) c.pause() else c.play()
                    },
                    onSkipNext = { mediaController?.seekToNextMediaItem() },
                    onSkipPrevious = { mediaController?.seekToPreviousMediaItem() },
                    onOpenApp = {
                        val intent = Intent(this@DynamicIslandService, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        startActivity(intent)
                    },
                    onCyclePreset = {
                        val all = IslandPreset.entries
                        val nextIdx = (all.indexOf(preset) + 1) % all.size
                        DynamicIslandBus.presetFlow.value = all[nextIdx]
                    },
                    onDrag = { dx, dy ->
                        val params = this@DynamicIslandService.layoutParams
                        params.x += dx.roundToInt()
                        params.y = (params.y + dy.roundToInt()).coerceAtLeast(0)
                        overlayView?.let { windowManager.updateViewLayout(it, params) }
                    },
                    onCloseOverlay = { stopSelf() }
                )
            }
        }

        windowManager.addView(overlayView, layoutParams)
    }

    private fun connectToPlaybackService() {
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync()
        controllerFuture?.addListener({
            val controller = controllerFuture?.get() ?: return@addListener
            mediaController = controller
            syncMetadata(controller)

            controller.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    uiState = uiState.copy(isPlaying = isPlaying)
                }

                override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                    syncMetadata(controller)
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    syncMetadata(controller)
                }
            })

            startProgressPolling()
        }, ContextCompat.getMainExecutor(this))
    }

    private fun syncMetadata(controller: MediaController) {
        val meta = controller.mediaMetadata
        uiState = uiState.copy(
            title = meta.title?.toString()?.takeIf { it.isNotBlank() } ?: "Auralys Audio",
            artist = meta.artist?.toString()?.takeIf { it.isNotBlank() } ?: "Memutar musik",
            isPlaying = controller.isPlaying,
            durationMs = controller.duration.coerceAtLeast(1L)
        )
    }

    private fun startProgressPolling() {
        pollJob?.cancel()
        pollJob = serviceScope.launch {
            while (true) {
                val controller = mediaController
                if (controller != null) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.coerceAtLeast(1L)
                    val lyrics = DynamicIslandBus.lyricsFlow.value
                    val activeLine = lyrics.lastOrNull { it.timeMs <= pos }?.text.orEmpty()

                    uiState = uiState.copy(
                        positionMs = pos,
                        durationMs = dur,
                        isPlaying = controller.isPlaying,
                        activeLyric = activeLine
                    )
                }
                delay(200L)
            }
        }
    }

    override fun onDestroy() {
        pollJob?.cancel()
        serviceScope.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        overlayView?.let {
            runCatching { windowManager.removeView(it) }
        }
        overlayView = null
        lifecycleOwner.onDestroy()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 4202
    }
}

private class OverlayLifecycleOwner :
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    fun onCreate() {
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    fun onStart() = lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
    fun onResume() = lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

    fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }
}

object DynamicIslandHelper {
    fun hasOverlayPermission(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun openOverlayPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun start(context: Context) {
        if (!hasOverlayPermission(context)) {
            openOverlayPermissionSettings(context)
            return
        }
        val intent = Intent(context, DynamicIslandService::class.java)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        context.stopService(Intent(context, DynamicIslandService::class.java))
    }
}
