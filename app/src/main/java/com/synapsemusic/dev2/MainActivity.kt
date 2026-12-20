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
import androidx.core.net.toUri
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
import android.net.Uri
import com.synapsemusic.dev2.model.AudioQuality
import com.synapsemusic.dev2.model.AudioRoute
import com.synapsemusic.dev2.model.AudioRouteType
import com.synapsemusic.dev2.model.Audiobook
import com.synapsemusic.dev2.model.AudiobookChapter
import com.synapsemusic.dev2.model.ChapterSortOrder
import com.synapsemusic.dev2.model.ParametricEqConfig
import com.synapsemusic.dev2.model.RadioStation
import com.synapsemusic.dev2.model.ToneEqConfig
import com.synapsemusic.dev2.model.Track
import com.synapsemusic.dev2.network.LocalMusicTransferServer
import com.synapsemusic.dev2.network.ServerState
import com.synapsemusic.dev2.player.AndroidAutoMediaHelper
import com.synapsemusic.dev2.player.AudioOutputManager
import com.synapsemusic.dev2.player.PlaybackLogic
import com.synapsemusic.dev2.player.PlaybackService
import com.synapsemusic.dev2.player.SynapseArtworkProvider
import com.synapsemusic.dev2.ui.screens.HomeScreen
import com.synapsemusic.dev2.ui.screens.SettingsViewModel
import com.synapsemusic.dev2.ui.theme.SynapseMusicTheme
import com.synapsemusic.dev2.ui.widget.SynapseWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var controllerFuture: ListenableFuture<MediaController>
    private var mediaController: MediaController? = null

    private lateinit var audioOutputManager: AudioOutputManager
    private lateinit var transferServer: LocalMusicTransferServer

    private val settingsViewModel: SettingsViewModel by viewModels()
    private val updateViewModel: com.synapsemusic.dev2.update.UpdateViewModel by viewModels()

    private val tracks = MutableStateFlow<List<Track>>(emptyList())
    private val favoriteRadioStations = MutableStateFlow<List<RadioStation>>(emptyList())
    private val audiobooks = MutableStateFlow<List<Audiobook>>(emptyList())
    private val selectedAudiobook = MutableStateFlow<Audiobook?>(null)
    private val selectedAudiobookChapters = MutableStateFlow<List<AudiobookChapter>>(emptyList())
    private val activeAudiobook = MutableStateFlow<Audiobook?>(null)
    private val activeAudiobookChapter = MutableStateFlow<AudiobookChapter?>(null)
    private val activeAudiobookChapters = MutableStateFlow<List<AudiobookChapter>>(emptyList())
    private val isAudiobookImporting = MutableStateFlow(false)
    private val audiobookImportStatusMessage = MutableStateFlow<String?>(null)

    private val sleepTimerRemainingMs = MutableStateFlow<Long?>(null)
    private val sleepAtEndOfChapter = MutableStateFlow(false)

    private val currentTrack = MutableStateFlow<Track?>(null)
    private val currentRadioStation = MutableStateFlow<RadioStation?>(null)
    private val isPlaying = MutableStateFlow(false)
    private val isBuffering = MutableStateFlow(false)
    private val liveStreamTitle = MutableStateFlow<String?>(null)
    private val playbackError = MutableStateFlow<String?>(null)
    private val currentPositionMs = MutableStateFlow(0L)
    private val durationMs = MutableStateFlow(0L)
    private val shuffleEnabled = MutableStateFlow(false)
    private val repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)
    private val queueTracks = MutableStateFlow<List<Track>>(emptyList())
    private val currentQueueIndex = MutableStateFlow(0)
    private val currentRoute = MutableStateFlow(
        AudioRoute(AudioRouteType.SPEAKER, "Smartphone Lautsprecher", isHiResCapable = false)
    )
    private val serverState = MutableStateFlow<ServerState>(ServerState.Stopped)

    private var activeQueue: List<Track> = emptyList()
    private var activeRadioStations: Map<Long, RadioStation> = emptyMap()

    private var progressUpdateJob: Job? = null
    private var selectedBookJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var periodicSaveJob: Job? = null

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

        audioOutputManager = (application as SynapseApp).audioOutputManager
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

        lifecycleScope.launch {
            app.audiobookRepository.allAudiobooks.collect { list ->
                audiobooks.value = list
                activeAudiobook.value?.let { active ->
                    audiobooks.value.firstOrNull { it.id == active.id }?.let { updated ->
                        activeAudiobook.value = updated
                    }
                }
            }
        }

        checkAndRequestPermissions()
        initializeMediaController()
        updateViewModel.checkForUpdate()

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
                    shuffleEnabled = shuffleEnabled.collectAsState().value,
                    repeatMode = repeatMode.collectAsState().value,
                    queueTracks = queueTracks.collectAsState().value,
                    currentQueueIndex = currentQueueIndex.collectAsState().value,
                    onShuffleToggle = { toggleShuffle() },
                    onRepeatCycle = { cycleRepeatMode() },
                    onQueueItemClick = { index -> playQueueItem(index) },
                    onQueueItemRemove = { index -> removeQueueItem(index) },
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
                    audiobooks = audiobooks.collectAsState().value,
                    selectedAudiobook = selectedAudiobook.collectAsState().value,
                    selectedAudiobookChapters = selectedAudiobookChapters.collectAsState().value,
                    activeAudiobook = activeAudiobook.collectAsState().value,
                    activeAudiobookChapter = activeAudiobookChapter.collectAsState().value,
                    activeAudiobookChapters = activeAudiobookChapters.collectAsState().value,
                    isAudiobookImporting = isAudiobookImporting.collectAsState().value,
                    audiobookImportStatusMessage = audiobookImportStatusMessage.collectAsState().value,
                    sleepTimerRemainingMs = sleepTimerRemainingMs.collectAsState().value,
                    sleepAtEndOfChapter = sleepAtEndOfChapter.collectAsState().value,
                    onClearAudiobookImportStatus = { audiobookImportStatusMessage.value = null },
                    onSelectAudiobook = { book -> selectAudiobook(book) },
                    onImportAudiobookFolder = { treeUri -> importAudiobookFolder(treeUri) },
                    onImportAudiobookFiles = { uris, title, author -> importAudiobookFiles(uris, title, author) },
                    onAddChaptersToAudiobook = { bookId, uris -> addChaptersToAudiobook(bookId, uris) },
                    onPlayAudiobook = { book -> playAudiobook(book) },
                    onPlayAudiobookChapter = { book, chapters, index -> playAudiobookChapter(book, chapters, index) },
                    onChangeChapterSortOrder = { bookId, order -> changeChapterSortOrder(bookId, order) },
                    onToggleChapterCompleted = { chapterId, completed -> toggleChapterCompleted(chapterId, completed) },
                    onUpdateAudiobookMetadata = { bookId, title, author -> updateAudiobookMetadata(bookId, title, author) },
                    onDeleteAudiobook = { bookId -> deleteAudiobook(bookId) },
                    onNextAudiobookChapter = { mediaController?.seekToNextMediaItem() },
                    onPrevAudiobookChapter = { mediaController?.seekToPreviousMediaItem() },
                    onSkipAudiobookForward30 = { skipAudiobookForward30() },
                    onSkipAudiobookReplay30 = { skipAudiobookReplay30() },
                    onSeekAudiobookChapter = { pos -> seekAudiobookChapter(pos) },
                    onPlaybackSpeedChange = { speed -> changeAudiobookPlaybackSpeed(speed) },
                    onSetSleepTimerMinutes = { mins -> setSleepTimerMinutes(mins) },
                    onSetSleepAtEndOfChapter = { setSleepAtEndOfChapter() },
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
                    },
                    toneEqConfig = settingsViewModel.toneEqConfig.collectAsState().value,
                    onToneToggle = { enabled ->
                        settingsViewModel.setToneEnabled(enabled) { config ->
                            applyToneEqOnService(config)
                        }
                    },
                    onVolumeChange = { volumeDb ->
                        settingsViewModel.setVolumeDb(volumeDb) { config ->
                            applyToneEqOnService(config)
                        }
                    },
                    onBassChange = { bassDb ->
                        settingsViewModel.setBassDb(bassDb) { config ->
                            applyToneEqOnService(config)
                        }
                    },
                    onTrebleChange = { trebleDb ->
                        settingsViewModel.setTrebleDb(trebleDb) { config ->
                            applyToneEqOnService(config)
                        }
                    },
                    onGraphicBandChange = { index, gain ->
                        settingsViewModel.setGraphicBandGain(index, gain) { config ->
                            applyToneEqOnService(config)
                        }
                    },
                    onGraphicPresetSelect = { presetIndex ->
                        settingsViewModel.setGraphicPreset(presetIndex) { config ->
                            applyToneEqOnService(config)
                        }
                    },
                    onToneReset = {
                        settingsViewModel.resetToneEq { config ->
                            applyToneEqOnService(config)
                        }
                    },
                    bitPerfectEnabled = settingsViewModel.bitPerfectEnabled.collectAsState().value,
                    pauseOnUnplug = settingsViewModel.pauseOnUnplug.collectAsState().value,
                    highResOffload = settingsViewModel.highResOffload.collectAsState().value,
                    onBitPerfectToggle = { enabled ->
                        settingsViewModel.setBitPerfectEnabled(enabled)
                    },
                    onPauseOnUnplugToggle = { enabled ->
                        settingsViewModel.setPauseOnUnplug(enabled)
                    },
                    onHighResOffloadToggle = { enabled ->
                        settingsViewModel.setHighResOffload(enabled)
                        applyAudioOffloadOnService(enabled)
                    },
                    updateState = updateViewModel.state.collectAsState().value,
                    onUpdateDownload = { release -> updateViewModel.downloadUpdate(release) },
                    onUpdateDismiss = { updateViewModel.dismiss() },
                    onUpdateOpenPermissionSettings = { updateViewModel.openInstallPermissionSettings() },
                    onUpdateOpenInBrowser = { updateViewModel.openReleaseInBrowser() },
                    onUpdateRetryInstall = { updateViewModel.retryInstall() },
                    onUpdateCancelDownload = { updateViewModel.cancelDownload() },
                    onUpdateConfirmMeteredDownload = { updateViewModel.confirmMeteredDownload() },
                    onCheckForUpdate = { updateViewModel.checkForUpdate(force = true) },
                    widgetBackground = settingsViewModel.widgetBackground.collectAsState().value,
                    widgetTextStyle = settingsViewModel.widgetTextStyle.collectAsState().value,
                    onWidgetBackgroundSelect = { bg -> settingsViewModel.setWidgetBackground(bg) },
                    onWidgetTextStyleSelect = { ts -> settingsViewModel.setWidgetTextStyle(ts) }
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
            applyToneEqOnService(settingsViewModel.toneEqConfig.value)
            applyAudioOffloadOnService(settingsViewModel.highResOffload.value)
            syncInitialPlayerState()
            setupPlayerListener()
        }, MoreExecutors.directExecutor())
    }

    private fun syncInitialPlayerState() {
        val controller = mediaController ?: return
        isPlaying.value = controller.isPlaying
        isBuffering.value = controller.playbackState == Player.STATE_BUFFERING
        durationMs.value = controller.duration.coerceAtLeast(0L)
        shuffleEnabled.value = controller.shuffleModeEnabled
        repeatMode.value = controller.repeatMode
        syncQueueState()
        if (controller.isPlaying) {
            startProgressTracker()
        }
        resolveTrackFromMediaItem(controller.currentMediaItem)?.let { resolved ->
            currentTrack.value = resolved
            currentRadioStation.value = if (resolved.isRadio) findRadioStationForTrack(resolved) else null
        }
    }

    private fun syncQueueState() {
        val controller = mediaController ?: return
        val count = controller.mediaItemCount
        if (count <= 0) {
            queueTracks.value = emptyList()
            currentQueueIndex.value = 0
            return
        }
        queueTracks.value = (0 until count).mapNotNull { idx ->
            resolveTrackFromMediaItem(controller.getMediaItemAt(idx))
        }
        currentQueueIndex.value = controller.currentMediaItemIndex.coerceIn(0, count - 1)
    }

    private fun toggleShuffle() {
        val controller = mediaController ?: return
        controller.shuffleModeEnabled = !controller.shuffleModeEnabled
    }

    private fun cycleRepeatMode() {
        val controller = mediaController ?: return
        controller.repeatMode = PlaybackLogic.nextRepeatMode(controller.repeatMode)
    }

    private fun playQueueItem(index: Int) {
        val controller = mediaController ?: return
        if (index in 0 until controller.mediaItemCount) {
            controller.seekToDefaultPosition(index)
        }
    }

    private fun removeQueueItem(index: Int) {
        val controller = mediaController ?: return
        if (index in 0 until controller.mediaItemCount) {
            controller.removeMediaItem(index)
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
                val book = activeAudiobook.value
                val chapters = activeAudiobookChapters.value

                if (book != null && chapters.isNotEmpty()) {
                    val index = (mediaController?.currentMediaItemIndex ?: 0).coerceIn(0, chapters.lastIndex)
                    val chapter = chapters[index]
                    activeAudiobookChapter.value = chapter
                    updateSyntheticAudiobookTrack(book, chapter, index)

                    if (sleepAtEndOfChapter.value && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                        mediaController?.pause()
                        sleepAtEndOfChapter.value = false
                    }

                    lifecycleScope.launch {
                        val app = application as SynapseApp
                        app.audiobookRepository.saveProgress(
                            bookId = book.id,
                            chapterId = chapter.id,
                            chapterIndex = index,
                            positionMs = 0L,
                            markPreviousCompleted = true
                        )
                    }
                } else {
                    val resolved = resolveTrackFromMediaItem(mediaItem)
                    currentTrack.value = resolved
                    currentRadioStation.value = if (resolved?.isRadio == true) findRadioStationForTrack(resolved) else null
                }
                durationMs.value = mediaController?.duration?.coerceAtLeast(0L) ?: 0L
                syncQueueState()
                updateWidgetState()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering.value = playbackState == Player.STATE_BUFFERING
                durationMs.value = mediaController?.duration?.coerceAtLeast(0L) ?: 0L
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                shuffleEnabled.value = shuffleModeEnabled
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                this@MainActivity.repeatMode.value = repeatMode
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                syncQueueState()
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

    private fun selectAudiobook(book: Audiobook?) {
        selectedAudiobook.value = book
        selectedBookJob?.cancel()
        if (book != null) {
            selectedBookJob = lifecycleScope.launch {
                (application as SynapseApp).audiobookRepository.chaptersForBook(book.id).collect { chapters ->
                    selectedAudiobookChapters.value = chapters
                }
            }
        } else {
            selectedAudiobookChapters.value = emptyList()
        }
    }

    private fun importAudiobookFolder(treeUri: Uri) {
        lifecycleScope.launch {
            isAudiobookImporting.value = true
            val result = (application as SynapseApp).audiobookRepository.importFromFolderUri(treeUri)
            isAudiobookImporting.value = false
            result.onSuccess { books ->
                audiobookImportStatusMessage.value = "${books.size} ${if (books.size == 1) "Hörbuch" else "Hörbücher"} erfolgreich importiert."
            }.onFailure { err ->
                audiobookImportStatusMessage.value = "Import-Fehler: ${err.localizedMessage ?: "Unbekannter Fehler"}"
            }
        }
    }

    private fun importAudiobookFiles(uris: List<Uri>, title: String?, author: String?) {
        lifecycleScope.launch {
            isAudiobookImporting.value = true
            val result = (application as SynapseApp).audiobookRepository.importFromFileUris(uris, title, author)
            isAudiobookImporting.value = false
            result.onSuccess { book ->
                audiobookImportStatusMessage.value = "\"${book.title}\" importiert (${book.chapterCount} Kapitel)."
            }.onFailure { err ->
                audiobookImportStatusMessage.value = "Import-Fehler: ${err.localizedMessage ?: "Unbekannter Fehler"}"
            }
        }
    }

    private fun addChaptersToAudiobook(bookId: Long, uris: List<Uri>) {
        lifecycleScope.launch {
            isAudiobookImporting.value = true
            val result = (application as SynapseApp).audiobookRepository.addChaptersToBook(bookId, uris)
            isAudiobookImporting.value = false
            result.onSuccess { count ->
                audiobookImportStatusMessage.value = "$count ${if (count == 1) "neues Kapitel" else "neue Kapitel"} hinzugefügt."
            }.onFailure { err ->
                audiobookImportStatusMessage.value = "Fehler: ${err.localizedMessage}"
            }
        }
    }

    private fun playAudiobook(book: Audiobook) {
        lifecycleScope.launch {
            val chapters = (application as SynapseApp).audiobookRepository.getChaptersForBookSync(book.id)
            if (chapters.isNotEmpty()) {
                playAudiobookChapter(book, chapters, book.currentChapterIndex.coerceIn(0, chapters.lastIndex))
            }
        }
    }

    private fun playAudiobookChapter(book: Audiobook, chapters: List<AudiobookChapter>, chapterIndex: Int) {
        val controller = mediaController ?: return
        activeAudiobook.value = book
        activeAudiobookChapters.value = chapters

        val safeIndex = chapterIndex.coerceIn(0, chapters.lastIndex)
        val targetChapter = chapters[safeIndex]
        activeAudiobookChapter.value = targetChapter

        val mediaItems = chapters.mapIndexed { idx, ch ->
            val builder = MediaItem.Builder()
                .setMediaId("audiobook_${book.id}_ch_${ch.id}")
                .setUri(ch.contentUriString)

            if (ch.isSingleFileSlice) {
                val clip = MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(ch.startTimeMs)
                    .setEndPositionMs(ch.endTimeMs)
                    .build()
                builder.setClippingConfiguration(clip)
            }

            val artUri = book.coverUriString?.let { it.toUri() }
            val carArtUri = artUri?.let { SynapseArtworkProvider.toCarArtworkUri(this@MainActivity, it) } ?: artUri
            builder.setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(ch.title)
                    .setArtist(book.author)
                    .setAlbumTitle(book.title)
                    .setArtworkUri(carArtUri)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK_CHAPTER)
                    .build()
            )
            .build()
        }

        val startPos = if (safeIndex == book.currentChapterIndex) book.currentPositionMs else 0L

        controller.setMediaItems(mediaItems, safeIndex, startPos)
        controller.setPlaybackSpeed(book.playbackSpeed)
        controller.prepare()
        controller.play()

        updateSyntheticAudiobookTrack(book, targetChapter, safeIndex)
        startPeriodicAudiobookSaveJob(book.id)
    }

    private fun updateSyntheticAudiobookTrack(book: Audiobook, chapter: AudiobookChapter, chapterIndex: Int) {
        currentTrack.value = Track(
            id = -10000L - chapter.id,
            title = chapter.title,
            artist = book.author,
            album = book.title,
            albumId = -100L - book.id,
            durationMs = chapter.effectiveDurationMs,
            contentUri = chapter.contentUriString.toUri(),
            albumArtUri = book.coverUriString?.let { it.toUri() },
            path = chapter.contentUriString,
            sizeBytes = 0L,
            mimeType = "audio/*",
            quality = AudioQuality("AUDIOBOOK", 44100, 16, 128, false),
            genre = "Hörbuch",
            trackNumber = chapterIndex + 1
        )
    }

    private fun changeChapterSortOrder(bookId: Long, sortOrder: ChapterSortOrder) {
        lifecycleScope.launch {
            val app = application as SynapseApp
            app.audiobookRepository.updateSortOrder(bookId, sortOrder)
            if (selectedAudiobook.value?.id == bookId) {
                app.audiobookRepository.getBookByIdSync(bookId)?.let { updated ->
                    selectedAudiobook.value = updated
                }
            }
            if (activeAudiobook.value?.id == bookId) {
                val updatedChapters = app.audiobookRepository.getChaptersForBookSync(bookId)
                activeAudiobookChapters.value = updatedChapters
            }
        }
    }

    private fun toggleChapterCompleted(chapterId: Long, completed: Boolean) {
        lifecycleScope.launch {
            (application as SynapseApp).audiobookRepository.toggleChapterCompleted(chapterId, completed)
        }
    }

    private fun updateAudiobookMetadata(bookId: Long, title: String, author: String) {
        lifecycleScope.launch {
            (application as SynapseApp).audiobookRepository.updateBookMetadata(bookId, title, author)
        }
    }

    private fun deleteAudiobook(bookId: Long) {
        lifecycleScope.launch {
            if (activeAudiobook.value?.id == bookId) {
                mediaController?.stop()
                activeAudiobook.value = null
                activeAudiobookChapter.value = null
                activeAudiobookChapters.value = emptyList()
            }
            (application as SynapseApp).audiobookRepository.deleteAudiobook(bookId)
            if (selectedAudiobook.value?.id == bookId) {
                selectedAudiobook.value = null
            }
        }
    }

    private fun skipAudiobookForward30() {
        val controller = mediaController ?: return
        controller.seekTo(controller.currentPosition + 30_000L)
    }

    private fun skipAudiobookReplay30() {
        val controller = mediaController ?: return
        controller.seekTo((controller.currentPosition - 30_000L).coerceAtLeast(0L))
    }

    private fun seekAudiobookChapter(posMs: Long) {
        val controller = mediaController ?: return
        controller.seekTo(posMs.coerceAtLeast(0L))
    }

    private fun changeAudiobookPlaybackSpeed(speed: Float) {
        val controller = mediaController ?: return
        val book = activeAudiobook.value ?: return
        controller.setPlaybackSpeed(speed)
        lifecycleScope.launch {
            (application as SynapseApp).audiobookRepository.setPlaybackSpeed(book.id, speed)
        }
    }

    private fun setSleepTimerMinutes(minutes: Int?) {
        sleepTimerJob?.cancel()
        sleepAtEndOfChapter.value = false
        if (minutes == null || minutes <= 0) {
            sleepTimerRemainingMs.value = null
            return
        }
        val totalMs = minutes * 60_000L
        sleepTimerRemainingMs.value = totalMs

        sleepTimerJob = lifecycleScope.launch {
            var remaining = totalMs
            while (remaining > 0L && isActive) {
                delay(1000L)
                remaining -= 1000L
                sleepTimerRemainingMs.value = remaining
            }
            if (remaining <= 0L) {
                mediaController?.pause()
                sleepTimerRemainingMs.value = null
            }
        }
    }

    private fun setSleepAtEndOfChapter() {
        sleepTimerJob?.cancel()
        sleepTimerRemainingMs.value = null
        sleepAtEndOfChapter.value = true
    }

    private fun startPeriodicAudiobookSaveJob(bookId: Long) {
        periodicSaveJob?.cancel()
        periodicSaveJob = lifecycleScope.launch {
            while (isActive) {
                delay(5000L)
                val controller = mediaController ?: continue
                val book = activeAudiobook.value ?: continue
                val chapters = activeAudiobookChapters.value
                if (book.id == bookId && controller.isPlaying && chapters.isNotEmpty()) {
                    val index = controller.currentMediaItemIndex.coerceIn(0, chapters.lastIndex)
                    val chapter = chapters[index]
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    (application as SynapseApp).audiobookRepository.saveProgress(
                        bookId = book.id,
                        chapterId = chapter.id,
                        chapterIndex = index,
                        positionMs = pos
                    )
                }
            }
        }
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

    private fun applyToneEqOnService(config: ToneEqConfig) {
        val controller = mediaController ?: return
        controller.sendCustomCommand(
            SessionCommand(PlaybackService.COMMAND_APPLY_TONE_EQ, Bundle.EMPTY),
            config.toBundle()
        )
    }

    private fun applyAudioOffloadOnService(enabled: Boolean) {
        val controller = mediaController ?: return
        val args = Bundle().apply { putBoolean("enabled", enabled) }
        controller.sendCustomCommand(
            SessionCommand(PlaybackService.COMMAND_SET_AUDIO_OFFLOAD, Bundle.EMPTY),
            args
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
        activeAudiobook.value = null
        activeAudiobookChapter.value = null
        activeAudiobookChapters.value = emptyList()
        periodicSaveJob?.cancel()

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

    private fun updateWidgetState(includeArt: Boolean = true) {
        val track = currentTrack.value ?: return
        val controller = mediaController
        lifecycleScope.launch {
            val isLiked = withContext(Dispatchers.IO) {
                runCatching {
                    SynapseApp.instance.database.trackDao().getTrackByIdSync(track.id)?.isFavorite == true
                }.getOrDefault(false)
            }
            SynapseWidgetProvider.notifyStateChanged(
                context = this@MainActivity,
                title = track.title,
                artist = track.artist,
                isPlaying = isPlaying.value,
                isHiRes = track.quality.tier.name.startsWith("HI_RES"),
                artUriString = if (includeArt) track.albumArtUri?.toString() else null,
                positionMs = controller?.currentPosition?.coerceAtLeast(0L) ?: currentPositionMs.value,
                durationMs = controller?.duration?.coerceAtLeast(0L) ?: durationMs.value,
                shuffleEnabled = controller?.shuffleModeEnabled ?: shuffleEnabled.value,
                repeatMode = controller?.repeatMode ?: repeatMode.value,
                isLiked = isLiked,
                includeArt = includeArt
            )
        }
    }

    private fun startProgressTracker() {
        progressUpdateJob?.cancel()
        progressUpdateJob = lifecycleScope.launch {
            var tick = 0
            while (isActive) {
                mediaController?.let {
                    currentPositionMs.value = it.currentPosition
                    // Alle 5 s Widget-Fortschritt aktualisieren (ohne Cover neu zu laden)
                    if (it.isPlaying && tick % 10 == 0) {
                        updateWidgetState(includeArt = false)
                    }
                }
                tick++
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
        transferServer.stop()
        super.onDestroy()
    }
}
