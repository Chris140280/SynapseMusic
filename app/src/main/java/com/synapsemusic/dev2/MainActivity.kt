package com.synapsemusic.dev2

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
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.synapsemusic.dev2.model.AudioQuality
import com.synapsemusic.dev2.model.AudioRoute
import com.synapsemusic.dev2.model.AudioRouteType
import com.synapsemusic.dev2.model.ParametricEqConfig
import com.synapsemusic.dev2.model.RadioStation
import com.synapsemusic.dev2.model.Track
import com.synapsemusic.dev2.network.LocalMusicTransferServer
import com.synapsemusic.dev2.network.ServerState
import com.synapsemusic.dev2.player.AndroidAutoMediaHelper
import com.synapsemusic.dev2.player.AudioOutputManager
import com.synapsemusic.dev2.player.PlaybackService
import com.synapsemusic.dev2.player.SynapseArtworkProvider
import com.synapsemusic.dev2.ui.screens.HomeScreen
import com.synapsemusic.dev2.ui.screens.SettingsViewModel
import com.synapsemusic.dev2.ui.theme.SynapseMusicTheme
import com.synapsemusic.dev2.ui.widget.SynapseWidgetProvider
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
    private val favoriteRadioStations = MutableStateFlow<List<RadioStation>>(emptyList())
    private val currentTrack = MutableStateFlow<Track?>(null)
    private val currentRadioStation = MutableStateFlow<RadioStation?>(null)
    private val isPlaying = MutableStateFlow(false)
    private val isBuffering = MutableStateFlow(false)
    private val liveStreamTitle = MutableStateFlow<String?>(null)
    private val playbackError = MutableStateFlow<String?>(null)
    private val currentPositionMs = MutableStateFlow(0L)
    private val durationMs = MutableStateFlow(0L)
    private val currentRoute = MutableStateFlow(
        AudioRoute(AudioRouteType.SPEAKER, "Smartphone Lautsprecher", isHiResCapable = false)
    )
    private val serverState = MutableStateFlow<ServerState>(ServerState.Stopped)

    private var activeQueue: List<Track> = emptyList()
    private var activeRadioStations: Map<Long, RadioStation> = emptyMap()

    private var progressUpdateJob: Job? = null

    private var pendingRefreshAfterPermission = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val audioGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions[Manifest.permission.READ_MEDIA_AUDIO] == true
        } else {
            permissions[Manifest.permission.READ_EXTERNAL_STORAGE] == true
        }
        if (audioGranted && pendingRefreshAfterPermission) {
            pendingRefreshAfterPermission = false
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
        val networkImportManager = com.synapsemusic.dev2.network.NetworkImportManager(this, app.repository)

        lifecycleScope.launch {
            app.repository.allTracks.collect { trackList ->
                tracks.value = trackList
            }
        }

        lifecycleScope.launch {
            app.radioRepository.favoriteStations.collect { favorites ->
                favoriteRadioStations.value = favorites
            }
        }

        checkAndRequestPermissions()
        initializeMediaController()

        setContent {
            val colorTheme = app.repository.colorTheme.collectAsState().value
            val themeMode = app.repository.themeMode.collectAsState().value

            SynapseMusicTheme(
                colorTheme = colorTheme,
                themeMode = themeMode
            ) {
                HomeScreen(
                    tracks = tracks.collectAsState().value,
                    scanState = app.repository.scanState.collectAsState().value,
                    networkImportState = networkImportManager.importState.collectAsState().value,
                    onStartNetworkImport = { config ->
                        lifecycleScope.launch {
                            networkImportManager.startImport(config)
                        }
                    },
                    onResetNetworkImportState = {
                        networkImportManager.resetState()
                    },
                    currentTrack = currentTrack.collectAsState().value,
                    isPlaying = isPlaying.collectAsState().value,
                    isBuffering = isBuffering.collectAsState().value,
                    liveStreamTitle = liveStreamTitle.collectAsState().value,
                    playbackError = playbackError.collectAsState().value,
                    onClearPlaybackError = { playbackError.value = null },
                    currentPositionMs = currentPositionMs.collectAsState().value,
                    durationMs = durationMs.collectAsState().value,
                    currentRoute = currentRoute.collectAsState().value,
                    serverState = serverState.collectAsState().value,
                    favoriteRadioStations = favoriteRadioStations.collectAsState().value,
                    currentRadioStation = currentRadioStation.collectAsState().value,
                    onRadioStationClick = { station, queue ->
                        playRadioStation(station, queue)
                    },
                    onToggleRadioFavorite = { station ->
                        lifecycleScope.launch {
                            app.radioRepository.toggleFavorite(station)
                        }
                    },
                    onAddCustomRadioStation = { name, url, genre ->
                        lifecycleScope.launch {
                            app.radioRepository.addCustomFavorite(name, url, genre)
                        }
                    },
                    onSearchRadioApi = { query, tag ->
                        app.radioRepository.searchStations(query, tag)
                    },
                    selectedFolders = app.repository.selectedFolders.collectAsState().value,
                    isFilterByFolderEnabled = app.repository.isFilterByFolderEnabled.collectAsState().value,
                    isAutoFetchMetadataEnabled = settingsViewModel.isAutoFetchMetadataEnabled.collectAsState().value,
                    autoFetchProgress = settingsViewModel.autoFetchProgress.collectAsState().value,
                    colorTheme = colorTheme,
                    themeMode = themeMode,
                    onColorThemeSelect = { theme ->
                        lifecycleScope.launch {
                            app.repository.setColorTheme(theme)
                        }
                    },
                    onThemeModeSelect = { mode ->
                        lifecycleScope.launch {
                            app.repository.setThemeMode(mode)
                        }
                    },
                    parametricEqConfig = settingsViewModel.parametricEqConfig.collectAsState().value,
                    onTrackClick = { track, queue -> playTrack(track, queue) },
                    onPlayPauseClick = { togglePlayPause() },
                    onNextClick = { mediaController?.seekToNext() },
                    onPrevClick = { mediaController?.seekToPrevious() },
                    onSeek = { pos -> mediaController?.seekTo(pos) },
                    onRefreshLibrary = {
                        checkAndRequestPermissions {
                            refreshLibrary()
                        }
                    },
                    onToggleServer = { toggleTransferServer() },
                    onUpdateTrackTags = { trackId, albumId, title, artist, album, genre, trackNumber, coverUri ->
                        lifecycleScope.launch {
                            app.repository.updateTrackTagsWithCover(trackId, albumId, title, artist, album, genre, trackNumber, coverUri)
                        }
                    },
                    onSetCustomAlbumCover = { albumId, uri ->
                        lifecycleScope.launch {
                            app.repository.setCustomAlbumCover(albumId, uri)
                        }
                    },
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
                    onToggleAutoFetchMetadata = { enabled ->
                        settingsViewModel.setAutoFetchMetadataEnabled(enabled)
                    },
                    onFetchAllMetadata = {
                        settingsViewModel.fetchAllMissingMetadata()
                    },
                    onSearchAlbumMetadata = { album ->
                        app.repository.searchAndApplyAlbumMetadata(album.title, album.artist, album.id)
                    },
                    onEqualizerToggle = { enabled ->
                        settingsViewModel.setEqualizerEnabled(enabled) { config ->
                            applyParametricEqOnService(config)
                        }
                    },
                    onEqualizerPreAmpChange = { preAmpDb ->
                        settingsViewModel.setPreAmpDb(preAmpDb) { config ->
                            applyParametricEqOnService(config)
                        }
                    },
                    onEqualizerAutoPreAmp = {
                        settingsViewModel.autoAdjustPreAmp { config ->
                            applyParametricEqOnService(config)
                        }
                    },
                    onEqualizerBandUpdate = { band ->
                        settingsViewModel.updateBand(band) { config ->
                            applyParametricEqOnService(config)
                        }
                    },
                    onEqualizerPresetSelect = { presetIndex ->
                        settingsViewModel.setPreset(presetIndex) { config ->
                            applyParametricEqOnService(config)
                        }
                    },
                    onEqualizerReset = {
                        settingsViewModel.resetBands { config ->
                            applyParametricEqOnService(config)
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
            applyParametricEqOnService(settingsViewModel.parametricEqConfig.value)
            syncInitialPlayerState()
            setupPlayerListener()
        }, MoreExecutors.directExecutor())
    }

    private fun syncInitialPlayerState() {
        val controller = mediaController ?: return
        isPlaying.value = controller.isPlaying
        isBuffering.value = controller.playbackState == Player.STATE_BUFFERING
        durationMs.value = controller.duration.coerceAtLeast(0L)
        if (controller.isPlaying) {
            startProgressTracker()
        }
        resolveTrackFromMediaItem(controller.currentMediaItem)?.let { resolved ->
            currentTrack.value = resolved
            currentRadioStation.value = if (resolved.isRadio) findRadioStationForTrack(resolved) else null
        }
    }

    private fun setupPlayerListener() {
        mediaController?.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying.value = playing
                if (playing) {
                    isBuffering.value = false
                    startProgressTracker()
                } else {
                    stopProgressTracker()
                }
                updateWidgetState()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                liveStreamTitle.value = null
                val resolved = resolveTrackFromMediaItem(mediaItem)
                currentTrack.value = resolved
                currentRadioStation.value = if (resolved?.isRadio == true) findRadioStationForTrack(resolved) else null
                durationMs.value = mediaController?.duration?.coerceAtLeast(0L) ?: 0L
                updateWidgetState()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering.value = playbackState == Player.STATE_BUFFERING
                durationMs.value = mediaController?.duration?.coerceAtLeast(0L) ?: 0L
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                val track = currentTrack.value ?: return
                if (track.isRadio) {
                    val icysong = mediaMetadata.title?.toString()?.trim()
                    if ((!icysong.isNullOrBlank() && icysong != track.title)) {
                        liveStreamTitle.value = icysong
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering.value = false
                isPlaying.value = false
                val msg = if (currentTrack.value?.isRadio == true) {
                    "Radiostream konnte nicht geladen werden (${error.errorCodeName})"
                } else {
                    "Wiedergabefehler: ${error.localizedMessage ?: error.errorCodeName}"
                }
                playbackError.value = msg
            }
        })
    }

    private fun resolveTrackFromMediaItem(mediaItem: MediaItem?): Track? {
        if (mediaItem == null) return null
        if (mediaItem.mediaId.startsWith(PlaybackService.BROWSE_RADIO_PREFIX)) {
            val uuid = mediaItem.mediaId.removePrefix(PlaybackService.BROWSE_RADIO_PREFIX)
            favoriteRadioStations.value.firstOrNull { it.stationuuid == uuid }?.let { return it.toTrack() }
            activeRadioStations.values.firstOrNull { it.stationuuid == uuid }?.let { return it.toTrack() }
        }
        val mediaId = AndroidAutoMediaHelper.extractTrackId(mediaItem.mediaId)
        if (mediaId != null) {
            activeQueue.firstOrNull { it.id == mediaId }?.let { return it }
            tracks.value.firstOrNull { it.id == mediaId }?.let { return it }
            favoriteRadioStations.value.firstOrNull { it.toTrackId() == mediaId }?.let { return it.toTrack() }
        }
        val uriString = mediaItem.localConfiguration?.uri?.toString()
        if (!uriString.isNullOrBlank()) {
            activeQueue.firstOrNull { it.contentUri.toString() == uriString }?.let { return it }
            favoriteRadioStations.value.firstOrNull { it.url == uriString }?.let { return it.toTrack() }
        }
        val metadata = mediaItem.mediaMetadata
        val title = metadata.title?.toString() ?: return null
        val uri = mediaItem.localConfiguration?.uri ?: return null
        val isRadio = metadata.mediaType == MediaMetadata.MEDIA_TYPE_RADIO_STATION ||
            mediaItem.mediaId.startsWith(PlaybackService.BROWSE_RADIO_PREFIX) ||
            uriString?.startsWith("http") == true
        if (!isRadio) return null
        return Track(
            id = mediaId ?: (-(mediaItem.mediaId.hashCode().toLong() and 0x7FFFFFFFL) - 1000L),
            title = title,
            artist = metadata.artist?.toString() ?: "Web Radio",
            album = metadata.albumTitle?.toString() ?: "Live Stream",
            albumId = Track.RADIO_ALBUM_ID,
            durationMs = 0L,
            contentUri = uri,
            albumArtUri = metadata.artworkUri,
            path = uri.toString(),
            sizeBytes = 0L,
            mimeType = "audio/mpeg",
            quality = AudioQuality("STREAM", 44100, 16, 128, false),
            genre = metadata.genre?.toString() ?: "Web Radio",
            trackNumber = 0
        )
    }

    private fun findRadioStationForTrack(track: Track): RadioStation? {
        return favoriteRadioStations.value.firstOrNull {
            it.toTrackId() == track.id || it.url == track.path
        } ?: activeRadioStations[track.id]
    }

    private fun applyParametricEqOnService(config: ParametricEqConfig) {
        val controller = mediaController ?: return
        controller.sendCustomCommand(
            SessionCommand(PlaybackService.COMMAND_APPLY_PARAMETRIC_EQ, Bundle.EMPTY),
            config.toBundle()
        )
    }

    private fun playRadioStation(station: RadioStation, queue: List<RadioStation>) {
        if (mediaController == null) return
        val current = currentTrack.value
        if (current?.isRadio == true && (current.id == station.toTrackId() || current.path == station.url)) {
            togglePlayPause()
            return
        }

        val app = application as SynapseApp
        lifecycleScope.launch {
            isBuffering.value = true
            liveStreamTitle.value = null
            val resolvedStation = app.radioRepository.resolveStationForPlayback(station)
            val resolvedQueue = queue.map {
                if (it.stationuuid == station.stationuuid) resolvedStation else it
            }
            activeRadioStations = resolvedQueue.associateBy { it.toTrackId() }
            val trackQueue = resolvedQueue.map { it.toTrack() }
            val targetTrack = resolvedStation.toTrack()
            currentRadioStation.value = resolvedStation
            playTrack(targetTrack, trackQueue)
        }
    }

    private fun playTrack(track: Track, customQueue: List<Track>? = null) {
        val controller = mediaController ?: return
        val currentList = customQueue ?: tracks.value
        activeQueue = currentList
        if (!track.isRadio) {
            currentRadioStation.value = null
            liveStreamTitle.value = null
        }
        val startIndex = currentList.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

        val mediaItems = currentList.map { t ->
            val resolvedMediaId = if (t.isRadio) {
                findRadioStationForTrack(t)?.let { "${PlaybackService.BROWSE_RADIO_PREFIX}${it.stationuuid}" }
                    ?: t.id.toString()
            } else {
                t.id.toString()
            }
            val carArtUri = SynapseArtworkProvider.toCarArtworkUri(this, t.albumArtUri) ?: t.albumArtUri
            MediaItem.Builder()
                .setMediaId(resolvedMediaId)
                .setUri(t.contentUri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(t.title)
                        .setArtist(t.artist)
                        .setAlbumTitle(t.album)
                        .setArtworkUri(carArtUri)
                        .setMediaType(if (t.isRadio) MediaMetadata.MEDIA_TYPE_RADIO_STATION else MediaMetadata.MEDIA_TYPE_MUSIC)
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
            if (controller.playbackState == Player.STATE_IDLE) {
                controller.prepare()
            }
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
                delay(500L)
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

    private fun checkAndRequestPermissions(onGranted: (() -> Unit)? = null) {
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
            if (!audioPermissionGranted || permissionsToRequest.any { it == Manifest.permission.READ_MEDIA_AUDIO || it == Manifest.permission.READ_EXTERNAL_STORAGE }) {
                pendingRefreshAfterPermission = true
            }
            permissionLauncher.launch(permissionsToRequest.toTypedArray())
        } else {
            onGranted?.invoke()
        }
    }

    override fun onDestroy() {
        MediaController.releaseFuture(controllerFuture)
        audioOutputManager.stopListening()
        transferServer.stop()
        super.onDestroy()
    }
}
