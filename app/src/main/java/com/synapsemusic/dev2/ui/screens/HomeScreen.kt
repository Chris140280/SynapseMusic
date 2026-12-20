package com.synapsemusic.dev2.ui.screens

import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.synapsemusic.dev2.data.network.OnlineAlbumMetadata
import com.synapsemusic.dev2.data.preferences.WidgetBackground
import com.synapsemusic.dev2.data.preferences.WidgetTextStyle
import com.synapsemusic.dev2.data.repository.LibraryScanState
import com.synapsemusic.dev2.model.Album
import com.synapsemusic.dev2.model.AudioRoute
import com.synapsemusic.dev2.model.Audiobook
import com.synapsemusic.dev2.model.AudiobookChapter
import com.synapsemusic.dev2.model.ChapterSortOrder
import com.synapsemusic.dev2.model.MusicFolder
import com.synapsemusic.dev2.model.ParametricEqBand
import com.synapsemusic.dev2.model.ParametricEqConfig
import com.synapsemusic.dev2.model.RadioStation
import com.synapsemusic.dev2.model.ToneEqConfig
import androidx.media3.common.Player
import com.synapsemusic.dev2.model.Track
import com.synapsemusic.dev2.network.ServerState
import com.synapsemusic.dev2.ui.components.MiniPlayer
import com.synapsemusic.dev2.ui.theme.AppColorTheme
import com.synapsemusic.dev2.ui.theme.AppThemeMode
import com.synapsemusic.dev2.ui.theme.LocalSynapseThemeStyle
import com.synapsemusic.dev2.ui.theme.SynapseAmbientBackground
import com.synapsemusic.dev2.ui.theme.SynapseBackground
import com.synapsemusic.dev2.ui.theme.SynapsePrimary
import com.synapsemusic.dev2.ui.theme.SynapseSurface
import com.synapsemusic.dev2.ui.theme.synapseGlassDividerColor

enum class ScreenTab {
    LIBRARY,
    AUDIOBOOKS,
    RADIO,
    TRANSFER,
    SETTINGS
}

@Composable
fun HomeScreen(
    tracks: List<Track>,
    scanState: LibraryScanState,
    currentTrack: Track?,
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    liveStreamTitle: String? = null,
    playbackError: String? = null,
    onClearPlaybackError: () -> Unit = {},
    currentPositionMs: Long,
    durationMs: Long,
    currentRoute: AudioRoute,
    serverState: ServerState,
    favoriteRadioStations: List<RadioStation> = emptyList(),
    currentRadioStation: RadioStation? = null,
    onRadioStationClick: (RadioStation, List<RadioStation>) -> Unit = { _, _ -> },
    onToggleRadioFavorite: (RadioStation) -> Unit = {},
    onAddCustomRadioStation: (String, String, String) -> Unit = { _, _, _ -> },
    onSearchRadioApi: suspend (String, String) -> Result<List<RadioStation>> = { _, _ -> Result.success(emptyList()) },
    audiobooks: List<Audiobook> = emptyList(),
    selectedAudiobook: Audiobook? = null,
    selectedAudiobookChapters: List<AudiobookChapter> = emptyList(),
    activeAudiobook: Audiobook? = null,
    activeAudiobookChapter: AudiobookChapter? = null,
    activeAudiobookChapters: List<AudiobookChapter> = emptyList(),
    isAudiobookImporting: Boolean = false,
    audiobookImportStatusMessage: String? = null,
    sleepTimerRemainingMs: Long? = null,
    sleepAtEndOfChapter: Boolean = false,
    shuffleEnabled: Boolean = false,
    repeatMode: Int = Player.REPEAT_MODE_OFF,
    queueTracks: List<Track> = emptyList(),
    currentQueueIndex: Int = 0,
    onShuffleToggle: () -> Unit = {},
    onRepeatCycle: () -> Unit = {},
    onQueueItemClick: (Int) -> Unit = {},
    onQueueItemRemove: (Int) -> Unit = {},
    onClearAudiobookImportStatus: () -> Unit = {},
    onSelectAudiobook: (Audiobook?) -> Unit = {},
    onImportAudiobookFolder: (Uri) -> Unit = {},
    onImportAudiobookFiles: (List<Uri>, String?, String?) -> Unit = { _, _, _ -> },
    onAddChaptersToAudiobook: (Long, List<Uri>) -> Unit = { _, _ -> },
    onPlayAudiobook: (Audiobook) -> Unit = {},
    onPlayAudiobookChapter: (Audiobook, List<AudiobookChapter>, Int) -> Unit = { _, _, _ -> },
    onChangeChapterSortOrder: (Long, ChapterSortOrder) -> Unit = { _, _ -> },
    onToggleChapterCompleted: (Long, Boolean) -> Unit = { _, _ -> },
    onUpdateAudiobookMetadata: (Long, String, String) -> Unit = { _, _, _ -> },
    onDeleteAudiobook: (Long) -> Unit = {},
    onNextAudiobookChapter: () -> Unit = {},
    onPrevAudiobookChapter: () -> Unit = {},
    onSkipAudiobookForward30: () -> Unit = {},
    onSkipAudiobookReplay30: () -> Unit = {},
    onSeekAudiobookChapter: (Long) -> Unit = {},
    onPlaybackSpeedChange: (Float) -> Unit = {},
    onSetSleepTimerMinutes: (Int?) -> Unit = {},
    onSetSleepAtEndOfChapter: () -> Unit = {},
    selectedFolders: List<MusicFolder> = emptyList(),
    isFilterByFolderEnabled: Boolean = false,
    isAutoFetchMetadataEnabled: Boolean = true,
    autoFetchProgress: String? = null,
    colorTheme: AppColorTheme = AppColorTheme.PURPLE,
    themeMode: AppThemeMode = AppThemeMode.DARK,
    onColorThemeSelect: (AppColorTheme) -> Unit = {},
    onThemeModeSelect: (AppThemeMode) -> Unit = {},
    parametricEqConfig: ParametricEqConfig = ParametricEqConfig(),
    onTrackClick: (Track, List<Track>?) -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPrevClick: () -> Unit,
    onSeek: (Long) -> Unit,
    onRefreshLibrary: () -> Unit,
    onToggleServer: () -> Unit,
    networkImportState: com.synapsemusic.dev2.network.NetworkImportState = com.synapsemusic.dev2.network.NetworkImportState.Idle,
    onStartNetworkImport: (com.synapsemusic.dev2.network.NetworkShareConfig) -> Unit = {},
    onResetNetworkImportState: () -> Unit = {},
    onAddFolderUri: (Uri) -> Unit = {},
    onRemoveFolder: (MusicFolder) -> Unit = {},
    onToggleFolderFilter: (Boolean) -> Unit = {},
    onToggleAutoFetchMetadata: (Boolean) -> Unit = {},
    onFetchAllMetadata: () -> Unit = {},
    onUpdateTrackTags: (Long, Long, String, String, String, String, Int, Uri?) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onSearchAlbumMetadata: suspend (Album) -> Result<OnlineAlbumMetadata> = { Result.failure(Exception()) },
    onSetCustomAlbumCover: (Long, Uri) -> Unit = { _, _ -> },
    onEqualizerToggle: (Boolean) -> Unit = {},
    onEqualizerPreAmpChange: (Float) -> Unit = {},
    onEqualizerAutoPreAmp: () -> Unit = {},
    onEqualizerBandUpdate: (ParametricEqBand) -> Unit = {},
    onEqualizerPresetSelect: (Int) -> Unit = {},
    onEqualizerReset: () -> Unit = {},
    toneEqConfig: ToneEqConfig = ToneEqConfig(),
    onToneToggle: (Boolean) -> Unit = {},
    onVolumeChange: (Float) -> Unit = {},
    onBassChange: (Float) -> Unit = {},
    onTrebleChange: (Float) -> Unit = {},
    onGraphicBandChange: (Int, Float) -> Unit = { _, _ -> },
    onGraphicPresetSelect: (Int) -> Unit = {},
    onToneReset: () -> Unit = {},
    bitPerfectEnabled: Boolean = true,
    pauseOnUnplug: Boolean = true,
    highResOffload: Boolean = false,
    onBitPerfectToggle: (Boolean) -> Unit = {},
    onPauseOnUnplugToggle: (Boolean) -> Unit = {},
    onHighResOffloadToggle: (Boolean) -> Unit = {},
    updateState: com.synapsemusic.dev2.update.UpdateViewModel.State = com.synapsemusic.dev2.update.UpdateViewModel.State.Idle,
    onUpdateDownload: (com.synapsemusic.dev2.update.GitHubRelease) -> Unit = {},
    onUpdateDismiss: () -> Unit = {},
    onUpdateOpenPermissionSettings: () -> Unit = {},
    onUpdateOpenInBrowser: () -> Unit = {},
    onUpdateRetryInstall: () -> Unit = {},
    onUpdateCancelDownload: () -> Unit = {},
    onUpdateConfirmMeteredDownload: () -> Unit = {},
    onCheckForUpdate: () -> Unit = {},
    widgetBackground: WidgetBackground = WidgetBackground.OPAQUE,
    widgetTextStyle: WidgetTextStyle = WidgetTextStyle.LIGHT_TEXT,
    onWidgetBackgroundSelect: (WidgetBackground) -> Unit = {},
    onWidgetTextStyleSelect: (WidgetTextStyle) -> Unit = {},
) {
    var selectedTab by remember { mutableStateOf(ScreenTab.LIBRARY) }
    var isNowPlayingExpanded by remember { mutableStateOf(false) }
    var isAudiobookPlayerExpanded by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(playbackError) {
        if (!playbackError.isNullOrBlank()) {
            snackbarHostState.showSnackbar(playbackError)
            onClearPlaybackError()
        }
    }

    com.synapsemusic.dev2.update.UpdateDialog(
        state = updateState,
        onDownload = onUpdateDownload,
        onDismiss = onUpdateDismiss,
        onOpenPermissionSettings = onUpdateOpenPermissionSettings,
        onOpenInBrowser = onUpdateOpenInBrowser,
        onRetryInstall = onUpdateRetryInstall,
        onCancelDownload = onUpdateCancelDownload,
        onConfirmMeteredDownload = onUpdateConfirmMeteredDownload
    )

    val matchingFavoriteStation = remember(currentTrack, favoriteRadioStations) {
        if (currentTrack?.isRadio == true) {
            favoriteRadioStations.firstOrNull {
                it.toTrackId() == currentTrack.id || it.url == currentTrack.path
            }
        } else {
            null
        }
    }

    val themeStyle = LocalSynapseThemeStyle.current
    val isGlass = themeStyle.isGlass

    SynapseAmbientBackground {
        Scaffold(
            containerColor = if (isGlass) Color.Transparent else SynapseBackground,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                Column {
                    // MiniPlayer pinned directly above the bottom bar
                    if (currentTrack != null && !isNowPlayingExpanded && !isAudiobookPlayerExpanded) {
                        MiniPlayer(
                            track = currentTrack,
                            isPlaying = isPlaying,
                            isBuffering = isBuffering,
                            liveStreamTitle = liveStreamTitle,
                            onPlayPauseClick = onPlayPauseClick,
                            onNextClick = if (activeAudiobook != null) onNextAudiobookChapter else onNextClick,
                            onClick = {
                                if (activeAudiobook != null) {
                                    isAudiobookPlayerExpanded = true
                                } else {
                                    isNowPlayingExpanded = true
                                }
                            }
                        )
                    }

                    val unselectedNavColor = MaterialTheme.colorScheme.onSurfaceVariant
                    Column(
                        modifier = if (isGlass) {
                            Modifier.background(SynapseSurface)
                        } else {
                            Modifier
                        }
                    ) {
                        if (isGlass) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = synapseGlassDividerColor()
                            )
                        }
                        NavigationBar(
                            containerColor = if (isGlass) Color.Transparent else SynapseSurface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            tonalElevation = if (isGlass) 0.dp else 8.dp
                        ) {
                            NavigationBarItem(
                                selected = selectedTab == ScreenTab.LIBRARY,
                                onClick = { selectedTab = ScreenTab.LIBRARY },
                                icon = { Icon(Icons.Default.LibraryMusic, contentDescription = "Bibliothek", modifier = Modifier.size(24.dp)) },
                                label = {
                                    Text(
                                        text = "Bibliothek",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        softWrap = false,
                                        textAlign = TextAlign.Center
                                    )
                                },
                                alwaysShowLabel = true,
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SynapsePrimary,
                                    selectedTextColor = SynapsePrimary,
                                    unselectedIconColor = unselectedNavColor,
                                    unselectedTextColor = unselectedNavColor,
                                    indicatorColor = SynapsePrimary.copy(alpha = 0.2f)
                                )
                            )
                            NavigationBarItem(
                                selected = selectedTab == ScreenTab.AUDIOBOOKS,
                                onClick = { selectedTab = ScreenTab.AUDIOBOOKS },
                                icon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = "Hörbücher", modifier = Modifier.size(24.dp)) },
                                label = {
                                    Text(
                                        text = "Hörbücher",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        softWrap = false,
                                        textAlign = TextAlign.Center
                                    )
                                },
                                alwaysShowLabel = true,
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SynapsePrimary,
                                    selectedTextColor = SynapsePrimary,
                                    unselectedIconColor = unselectedNavColor,
                                    unselectedTextColor = unselectedNavColor,
                                    indicatorColor = SynapsePrimary.copy(alpha = 0.2f)
                                )
                            )
                            NavigationBarItem(
                                selected = selectedTab == ScreenTab.RADIO,
                                onClick = { selectedTab = ScreenTab.RADIO },
                                icon = { Icon(Icons.Default.Radio, contentDescription = "Radio", modifier = Modifier.size(24.dp)) },
                                label = {
                                    Text(
                                        text = "Radio",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        softWrap = false,
                                        textAlign = TextAlign.Center
                                    )
                                },
                                alwaysShowLabel = true,
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SynapsePrimary,
                                    selectedTextColor = SynapsePrimary,
                                    unselectedIconColor = unselectedNavColor,
                                    unselectedTextColor = unselectedNavColor,
                                    indicatorColor = SynapsePrimary.copy(alpha = 0.2f)
                                )
                            )
                            NavigationBarItem(
                                selected = selectedTab == ScreenTab.TRANSFER,
                                onClick = { selectedTab = ScreenTab.TRANSFER },
                                icon = { Icon(Icons.Default.Wifi, contentDescription = "Wi-Fi Import", modifier = Modifier.size(24.dp)) },
                                label = {
                                    Text(
                                        text = "Wi-Fi Import",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        softWrap = false,
                                        textAlign = TextAlign.Center
                                    )
                                },
                                alwaysShowLabel = true,
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SynapsePrimary,
                                    selectedTextColor = SynapsePrimary,
                                    unselectedIconColor = unselectedNavColor,
                                    unselectedTextColor = unselectedNavColor,
                                    indicatorColor = SynapsePrimary.copy(alpha = 0.2f)
                                )
                            )
                            NavigationBarItem(
                                selected = selectedTab == ScreenTab.SETTINGS,
                                onClick = { selectedTab = ScreenTab.SETTINGS },
                                icon = { Icon(Icons.Default.Settings, contentDescription = "Einstellungen", modifier = Modifier.size(24.dp)) },
                                label = {
                                    Text(
                                        text = "Einstellungen",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        softWrap = false,
                                        textAlign = TextAlign.Center
                                    )
                                },
                                alwaysShowLabel = true,
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SynapsePrimary,
                                    selectedTextColor = SynapsePrimary,
                                    unselectedIconColor = unselectedNavColor,
                                    unselectedTextColor = unselectedNavColor,
                                    indicatorColor = SynapsePrimary.copy(alpha = 0.2f)
                                )
                            )
                        }
                    }
                }
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                when (selectedTab) {
                    ScreenTab.LIBRARY -> LibraryScreen(
                        tracks = tracks,
                        scanState = scanState,
                        currentTrack = currentTrack,
                        selectedFolders = selectedFolders,
                        isFilterByFolderEnabled = isFilterByFolderEnabled,
                        onTrackClick = onTrackClick,
                        onRefresh = onRefreshLibrary,
                        onAddFolderUri = onAddFolderUri,
                        onRemoveFolder = onRemoveFolder,
                        onToggleFilterEnabled = onToggleFolderFilter,
                        onSearchAlbumMetadata = onSearchAlbumMetadata,
                        onUpdateTrackTags = onUpdateTrackTags,
                        onSetCustomAlbumCover = onSetCustomAlbumCover
                    )
                    ScreenTab.AUDIOBOOKS -> AudiobookScreen(
                        audiobooks = audiobooks,
                        selectedBook = selectedAudiobook,
                        selectedBookChapters = selectedAudiobookChapters,
                        activeAudiobook = activeAudiobook,
                        activeChapter = activeAudiobookChapter,
                        isPlaying = isPlaying,
                        isImporting = isAudiobookImporting,
                        importStatusMessage = audiobookImportStatusMessage,
                        onClearImportStatus = onClearAudiobookImportStatus,
                        onSelectBook = onSelectAudiobook,
                        onImportFolder = onImportAudiobookFolder,
                        onImportFiles = onImportAudiobookFiles,
                        onAddChaptersToBook = onAddChaptersToAudiobook,
                        onPlayBook = onPlayAudiobook,
                        onPlayChapter = onPlayAudiobookChapter,
                        onChangeChapterSortOrder = onChangeChapterSortOrder,
                        onToggleChapterCompleted = onToggleChapterCompleted,
                        onUpdateBookMetadata = onUpdateAudiobookMetadata,
                        onDeleteBook = onDeleteAudiobook,
                        onOpenPlayer = { isAudiobookPlayerExpanded = true }
                    )
                    ScreenTab.RADIO -> RadioScreen(
                        currentTrack = currentTrack,
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        liveStreamTitle = liveStreamTitle,
                        favoriteStations = favoriteRadioStations,
                        onStationClick = onRadioStationClick,
                        onToggleFavorite = onToggleRadioFavorite,
                        onAddCustomStation = onAddCustomRadioStation,
                        onSearchApi = onSearchRadioApi
                    )
                    ScreenTab.TRANSFER -> TransferScreen(
                        serverState = serverState,
                        onToggleServer = onToggleServer,
                        networkImportState = networkImportState,
                        onStartNetworkImport = onStartNetworkImport,
                        onResetNetworkImportState = onResetNetworkImportState
                    )
                    ScreenTab.SETTINGS -> SettingsScreen(
                        selectedFolders = selectedFolders,
                        isFilterByFolderEnabled = isFilterByFolderEnabled,
                        onAddFolderUri = onAddFolderUri,
                        onRemoveFolder = onRemoveFolder,
                        onToggleFilterByFolder = onToggleFolderFilter,
                        onRescanLibrary = onRefreshLibrary,
                        isAutoFetchMetadataEnabled = isAutoFetchMetadataEnabled,
                        autoFetchProgress = autoFetchProgress,
                        onToggleAutoFetchMetadata = onToggleAutoFetchMetadata,
                        onFetchAllMetadata = onFetchAllMetadata,
                        colorTheme = colorTheme,
                        themeMode = themeMode,
                        onColorThemeSelect = onColorThemeSelect,
                        onThemeModeSelect = onThemeModeSelect,
                        parametricEqConfig = parametricEqConfig,
                        onEqualizerToggle = onEqualizerToggle,
                        onEqualizerPreAmpChange = onEqualizerPreAmpChange,
                        onEqualizerAutoPreAmp = onEqualizerAutoPreAmp,
                        onEqualizerBandUpdate = onEqualizerBandUpdate,
                        onEqualizerPresetSelect = onEqualizerPresetSelect,
                        onEqualizerReset = onEqualizerReset,
                        toneEqConfig = toneEqConfig,
                        onToneToggle = onToneToggle,
                        onVolumeChange = onVolumeChange,
                        onBassChange = onBassChange,
                        onTrebleChange = onTrebleChange,
                        onGraphicBandChange = onGraphicBandChange,
                        onGraphicPresetSelect = onGraphicPresetSelect,
                        onToneReset = onToneReset,
                        bitPerfectEnabled = bitPerfectEnabled,
                        pauseOnUnplug = pauseOnUnplug,
                        highResOffload = highResOffload,
                        onBitPerfectToggle = onBitPerfectToggle,
                        onPauseOnUnplugToggle = onPauseOnUnplugToggle,
                        onHighResOffloadToggle = onHighResOffloadToggle,
                        onCheckForUpdate = onCheckForUpdate,
                        widgetBackground = widgetBackground,
                        widgetTextStyle = widgetTextStyle,
                        onWidgetBackgroundSelect = onWidgetBackgroundSelect,
                        onWidgetTextStyleSelect = onWidgetTextStyleSelect,
                    )
                }
            }
        }

        // Full Screen Animated Now Playing Overlay
        AnimatedVisibility(
            visible = isNowPlayingExpanded,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            NowPlayingScreen(
                track = currentTrack,
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                liveStreamTitle = liveStreamTitle,
                isCurrentRadioFavorite = matchingFavoriteStation != null,
                onToggleCurrentRadioFavorite = if (currentTrack?.isRadio == true) {
                    {
                        val stationToToggle = matchingFavoriteStation
                            ?: currentRadioStation?.takeIf { it.toTrackId() == currentTrack.id || it.url == currentTrack.path }
                            ?: RadioStation(
                                stationuuid = currentTrack.id.toString(),
                                name = currentTrack.title,
                                url = currentTrack.path,
                                favicon = currentTrack.albumArtUri?.toString(),
                                tags = currentTrack.genre,
                                country = currentTrack.artist.removePrefix("Radio • ").removePrefix("Radio"),
                                codec = currentTrack.quality.format,
                                bitrate = currentTrack.quality.bitrateKbps
                            )
                        onToggleRadioFavorite(stationToToggle)
                    }
                } else null,
                currentPositionMs = currentPositionMs,
                durationMs = durationMs,
                currentRoute = currentRoute,
                parametricEqConfig = parametricEqConfig,
                onEqualizerToggle = onEqualizerToggle,
                onEqualizerPreAmpChange = onEqualizerPreAmpChange,
                onEqualizerAutoPreAmp = onEqualizerAutoPreAmp,
                onEqualizerBandUpdate = onEqualizerBandUpdate,
                onEqualizerPresetSelect = onEqualizerPresetSelect,
                onEqualizerReset = onEqualizerReset,
                toneEqConfig = toneEqConfig,
                onToneToggle = onToneToggle,
                onVolumeChange = onVolumeChange,
                onBassChange = onBassChange,
                onTrebleChange = onTrebleChange,
                onGraphicBandChange = onGraphicBandChange,
                onGraphicPresetSelect = onGraphicPresetSelect,
                onToneReset = onToneReset,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode,
                queueTracks = queueTracks,
                currentQueueIndex = currentQueueIndex,
                sleepTimerRemainingMs = sleepTimerRemainingMs,
                onSetSleepTimerMinutes = onSetSleepTimerMinutes,
                onShuffleToggle = onShuffleToggle,
                onRepeatCycle = onRepeatCycle,
                onQueueItemClick = onQueueItemClick,
                onQueueItemRemove = onQueueItemRemove,
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onPrevClick = onPrevClick,
                onSeek = onSeek,
                onClose = { isNowPlayingExpanded = false }
            )
        }

        // Full Screen Animated Audiobook Player Overlay
        AnimatedVisibility(
            visible = isAudiobookPlayerExpanded,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            AudiobookPlayerScreen(
                audiobook = activeAudiobook,
                chapters = activeAudiobookChapters,
                currentChapterIndex = activeAudiobookChapters.indexOfFirst { it.id == activeAudiobookChapter?.id }.coerceAtLeast(0),
                isPlaying = isPlaying,
                currentPositionMs = currentPositionMs,
                durationMs = durationMs,
                currentRoute = currentRoute,
                sleepTimerRemainingMs = sleepTimerRemainingMs,
                sleepAtEndOfChapter = sleepAtEndOfChapter,
                onPlayPauseClick = onPlayPauseClick,
                onNextChapterClick = onNextAudiobookChapter,
                onPrevChapterClick = onPrevAudiobookChapter,
                onSkipForward30 = onSkipAudiobookForward30,
                onSkipReplay30 = onSkipAudiobookReplay30,
                onSeekChapter = onSeekAudiobookChapter,
                onSelectChapter = { index ->
                    activeAudiobook?.let { book ->
                        onPlayAudiobookChapter(book, activeAudiobookChapters, index)
                    }
                },
                onChangeSortOrder = { order ->
                    activeAudiobook?.let { book -> onChangeChapterSortOrder(book.id, order) }
                },
                onPlaybackSpeedChange = onPlaybackSpeedChange,
                onSetSleepTimerMinutes = onSetSleepTimerMinutes,
                onSetSleepAtEndOfChapter = onSetSleepAtEndOfChapter,
                onClose = { isAudiobookPlayerExpanded = false }
            )
        }
    }
}
