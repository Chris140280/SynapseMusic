package dev.chf.synapsemusic

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import dev.chf.synapsemusic.model.AudioRoute
import dev.chf.synapsemusic.model.AudioRouteType
import dev.chf.synapsemusic.model.Track
import dev.chf.synapsemusic.network.LocalMusicTransferServer
import dev.chf.synapsemusic.network.ServerState
import dev.chf.synapsemusic.player.AudioOutputManager
import dev.chf.synapsemusic.player.PlaybackService
import dev.chf.synapsemusic.ui.screens.HomeScreen
import dev.chf.synapsemusic.ui.screens.SettingsViewModel
import dev.chf.synapsemusic.ui.theme.SynapseMusicTheme
import dev.chf.synapsemusic.ui.widget.SynapseWidgetProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var controllerFuture: ListenableFuture<MediaController>
    private var mediaController: MediaController? = null

    private lateinit var audioOutputManager: AudioOutputManager
    private lateinit var transferServer: LocalMusicTransferServer

    private val settingsViewModel: SettingsViewModel by viewModels()

    private val tracks = MutableStateFlow<List<Track>>(emptyList())
    private val currentTrack = MutableStateFlow<Track?>(null)
    private val isPlaying = MutableStateFlow(false)
    private val currentPositionMs = MutableStateFlow(0L)
    private val durationMs = MutableStateFlow(0L)
    private val currentRoute = MutableStateFlow(
        AudioRoute(AudioRouteType.SPEAKER, "Smartphone Lautsprecher", false)
    )
    private val serverState = MutableStateFlow<ServerState>(ServerState.Stopped)

    private var progressUpdateJob: Job? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val audioGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions[Manifest.permission.READ_MEDIA_AUDIO] == true
        } else {
            permissions[Manifest.permission.READ_EXTERNAL_STORAGE] == true
        }
        if (audioGranted) {
            refreshLibrary()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        audioOutputManager = AudioOutputManager(this)
        transferServer = LocalMusicTransferServer(this) {
            refreshLibrary()
        }

        lifecycleScope.launch {
            audioOutputManager.currentRoute.collect {
                currentRoute.value = it
            }
        }

        lifecycleScope.launch {
            transferServer.serverState.collect {
                serverState.value = it
            }
        }

        val app = application as SynapseApp
        lifecycleScope.launch {
            app.repository.allTracks.collect { trackList ->
                tracks.value = trackList
            }
        }

        checkAndRequestPermissions()
        initializeMediaController()

        setContent {
            SynapseMusicTheme(darkTheme = true) {
                HomeScreen(
                    tracks = tracks.collectAsState().value,
                    scanState = app.repository.scanState.collectAsState().value,
                    currentTrack = currentTrack.collectAsState().value,
                    isPlaying = isPlaying.collectAsState().value,
                    currentPositionMs = currentPositionMs.collectAsState().value,
                    durationMs = durationMs.collectAsState().value,
                    currentRoute = currentRoute.collectAsState().value,
                    serverState = serverState.collectAsState().value,
                    selectedFolders = app.repository.selectedFolders.collectAsState().value,
                    isFilterByFolderEnabled = app.repository.isFilterByFolderEnabled.collectAsState().value,
                    equalizerEnabled = settingsViewModel.isEqualizerEnabled.collectAsState().value,
                    equalizerBands = settingsViewModel.bandLevels.collectAsState().value,
                    equalizerLabels = settingsViewModel.bandLabels.collectAsState().value,
                    equalizerPresets = settingsViewModel.presets,
                    selectedPresetIndex = settingsViewModel.selectedPreset.collectAsState().value,
                    onTrackClick = { track, queue -> playTrack(track, queue) },
                    onPlayPauseClick = { togglePlayPause() },
                    onNextClick = { mediaController?.seekToNext() },
                    onPrevClick = { mediaController?.seekToPrevious() },
                    onSeek = { pos -> mediaController?.seekTo(pos) },
                    onRefreshLibrary = { checkAndRequestPermissions() },
                    onToggleServer = { toggleTransferServer() },
                    onAddFolderUri = { uri ->
                        lifecycleScope.launch {
                            app.repository.addFolderUri(uri)
                        }
                    },
                    onRemoveFolder = { folder ->
                        lifecycleScope.launch {
                            app.repository.removeFolder(folder)
                        }
                    },
                    onToggleFolderFilter = { enabled ->
                        lifecycleScope.launch {
                            app.repository.setFilterByFolderEnabled(enabled)
                        }
                    },
                    onEqualizerToggle = { enabled ->
                        settingsViewModel.setEqualizerEnabled(enabled) {
                            setEqualizerEnabledOnService(it)
                        }
                    },
                    onEqualizerBandChange = { bandIndex, gainDb ->
                        settingsViewModel.setBandLevel(bandIndex, gainDb) { b, g ->
                            setEqualizerBandOnService(b, g)
                        }
                    },
                    onEqualizerPresetSelect = { presetIndex ->
                        settingsViewModel.setPreset(presetIndex) {
                            setEqualizerPresetOnService(it)
                        }
                    },
                    onEqualizerReset = {
                        settingsViewModel.resetBands {
                            resetEqualizerOnService()
                        }
                    }
                )
            }
        }
    }

    private fun initializeMediaController() {
        val sessionToken = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, sessionToken).buildAsync()
        controllerFuture.addListener({
            mediaController = controllerFuture.get()
            setupPlayerListener()
        }, MoreExecutors.directExecutor())
    }

    private fun setupPlayerListener() {
        mediaController?.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying.value = playing
                if (playing) startProgressTracker() else stopProgressTracker()
                updateWidgetState()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val mediaId = mediaItem?.mediaId?.toLongOrNull()
                currentTrack.value = tracks.value.firstOrNull { it.id == mediaId }
                durationMs.value = mediaController?.duration?.coerceAtLeast(0L) ?: 0L
                updateWidgetState()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                durationMs.value = mediaController?.duration?.coerceAtLeast(0L) ?: 0L
            }
        })
    }

    private fun setEqualizerEnabledOnService(enabled: Boolean) {
        val controller = mediaController ?: return
        val args = Bundle().apply { putBoolean("enabled", enabled) }
        controller.sendCustomCommand(
            SessionCommand(PlaybackService.COMMAND_SET_EQ_ENABLED, Bundle.EMPTY),
            args
        )
    }

    private fun setEqualizerBandOnService(bandIndex: Int, gainDb: Float) {
        val controller = mediaController ?: return
        val args = Bundle().apply {
            putInt("band", bandIndex)
            putFloat("level", gainDb)
        }
        controller.sendCustomCommand(
            SessionCommand(PlaybackService.COMMAND_SET_EQ_BAND, Bundle.EMPTY),
            args
        )
    }

    private fun setEqualizerPresetOnService(presetIndex: Int) {
        val controller = mediaController ?: return
        val args = Bundle().apply { putInt("preset", presetIndex) }
        controller.sendCustomCommand(
            SessionCommand(PlaybackService.COMMAND_SET_EQ_PRESET, Bundle.EMPTY),
            args
        )
    }

    private fun resetEqualizerOnService() {
        val controller = mediaController ?: return
        controller.sendCustomCommand(
            SessionCommand(PlaybackService.COMMAND_RESET_EQ, Bundle.EMPTY),
            Bundle.EMPTY
        )
    }

    private fun playTrack(track: Track, customQueue: List<Track>? = null) {
        val controller = mediaController ?: return
        val currentList = customQueue ?: tracks.value
        val startIndex = currentList.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

        val mediaItems = currentList.map { t ->
            MediaItem.Builder()
                .setMediaId(t.id.toString())
                .setUri(t.contentUri)
                .setMediaMetadata(
                    androidx.media3.common.MediaMetadata.Builder()
                        .setTitle(t.title)
                        .setArtist(t.artist)
                        .setAlbumTitle(t.album)
                        .setArtworkUri(t.albumArtUri)
                        .build()
                )
                .build()
        }

        controller.setMediaItems(mediaItems, startIndex, 0L)
        controller.prepare()
        controller.play()
        currentTrack.value = track
    }

    private fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            controller.play()
        }
    }

    private fun updateWidgetState() {
        val track = currentTrack.value
        if (track != null) {
            SynapseWidgetProvider.notifyStateChanged(
                context = this,
                title = track.title,
                artist = track.artist,
                isPlaying = isPlaying.value,
                isHiRes = track.quality.tier.name.startsWith("HI_RES"),
                artUriString = track.albumArtUri?.toString()
            )
        }
    }

    private fun startProgressTracker() {
        progressUpdateJob?.cancel()
        progressUpdateJob = lifecycleScope.launch {
            while (isActive) {
                mediaController?.let {
                    currentPositionMs.value = it.currentPosition
                }
                delay(500)
            }
        }
    }

    private fun stopProgressTracker() {
        progressUpdateJob?.cancel()
        progressUpdateJob = null
    }

    private fun toggleTransferServer() {
        if (serverState.value is ServerState.Running) {
            transferServer.stop()
        } else {
            transferServer.start()
        }
    }

    private fun refreshLibrary() {
        lifecycleScope.launch {
            (application as SynapseApp).repository.refreshLibrary()
        }
    }

    private fun checkAndRequestPermissions() {
        val permissionsToRequest = mutableListOf<String>()

        val audioPermissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO)
                != PackageManager.PERMISSION_GRANTED
            ) {
                permissionsToRequest.add(Manifest.permission.READ_MEDIA_AUDIO)
                false
            } else true
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED
            ) {
                permissionsToRequest.add(Manifest.permission.READ_EXTERNAL_STORAGE)
                false
            } else true
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED
            ) {
                permissionsToRequest.add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }

        if (permissionsToRequest.isNotEmpty()) {
            permissionLauncher.launch(permissionsToRequest.toTypedArray())
        }

        if (audioPermissionGranted) {
            refreshLibrary()
        }
    }

    override fun onDestroy() {
        MediaController.releaseFuture(controllerFuture)
        audioOutputManager.stopListening()
        transferServer.stop()
        super.onDestroy()
    }
}
