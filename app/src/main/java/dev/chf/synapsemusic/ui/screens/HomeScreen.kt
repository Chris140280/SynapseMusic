package dev.chf.synapsemusic.ui.screens

import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.chf.synapsemusic.data.repository.LibraryScanState
import dev.chf.synapsemusic.model.AudioRoute
import dev.chf.synapsemusic.model.MusicFolder
import dev.chf.synapsemusic.model.Track
import dev.chf.synapsemusic.network.ServerState
import dev.chf.synapsemusic.ui.components.MiniPlayer
import dev.chf.synapsemusic.ui.theme.SynapseBackground
import dev.chf.synapsemusic.ui.theme.SynapsePrimary
import dev.chf.synapsemusic.ui.theme.SynapseSurface

enum class ScreenTab {
    LIBRARY,
    TRANSFER,
    SETTINGS
}

@Composable
fun HomeScreen(
    tracks: List<Track>,
    scanState: LibraryScanState,
    currentTrack: Track?,
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    currentRoute: AudioRoute,
    serverState: ServerState,
    selectedFolders: List<MusicFolder> = emptyList(),
    isFilterByFolderEnabled: Boolean = false,
    equalizerEnabled: Boolean = true,
    equalizerBands: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    equalizerLabels: List<String> = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz"),
    equalizerPresets: List<String> = emptyList(),
    selectedPresetIndex: Int = -1,
    onTrackClick: (Track, List<Track>?) -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPrevClick: () -> Unit,
    onSeek: (Long) -> Unit,
    onRefreshLibrary: () -> Unit,
    onToggleServer: () -> Unit,
    onAddFolderUri: (Uri) -> Unit = {},
    onRemoveFolder: (MusicFolder) -> Unit = {},
    onToggleFolderFilter: (Boolean) -> Unit = {},
    onEqualizerToggle: (Boolean) -> Unit = {},
    onEqualizerBandChange: (Int, Float) -> Unit = { _, _ -> },
    onEqualizerPresetSelect: (Int) -> Unit = {},
    onEqualizerReset: () -> Unit = {}
) {
    var selectedTab by remember { mutableStateOf(ScreenTab.LIBRARY) }
    var isNowPlayingExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SynapseBackground)
    ) {
        Scaffold(
            containerColor = SynapseBackground,
            bottomBar = {
                Column {
                    // MiniPlayer pinned directly above the bottom bar
                    if (currentTrack != null && !isNowPlayingExpanded) {
                        MiniPlayer(
                            track = currentTrack,
                            isPlaying = isPlaying,
                            onPlayPauseClick = onPlayPauseClick,
                            onNextClick = onNextClick,
                            onClick = { isNowPlayingExpanded = true }
                        )
                    }

                    NavigationBar(
                        containerColor = SynapseSurface,
                        contentColor = Color.White,
                        tonalElevation = 8.dp
                    ) {
                        NavigationBarItem(
                            selected = selectedTab == ScreenTab.LIBRARY,
                            onClick = { selectedTab = ScreenTab.LIBRARY },
                            icon = { Icon(Icons.Default.LibraryMusic, contentDescription = "Bibliothek") },
                            label = { Text("Bibliothek") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = SynapsePrimary,
                                selectedTextColor = SynapsePrimary,
                                indicatorColor = SynapsePrimary.copy(alpha = 0.2f)
                            )
                        )
                        NavigationBarItem(
                            selected = selectedTab == ScreenTab.TRANSFER,
                            onClick = { selectedTab = ScreenTab.TRANSFER },
                            icon = { Icon(Icons.Default.Wifi, contentDescription = "Wi-Fi Import") },
                            label = { Text("Wi-Fi Import") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = SynapsePrimary,
                                selectedTextColor = SynapsePrimary,
                                indicatorColor = SynapsePrimary.copy(alpha = 0.2f)
                            )
                        )
                        NavigationBarItem(
                            selected = selectedTab == ScreenTab.SETTINGS,
                            onClick = { selectedTab = ScreenTab.SETTINGS },
                            icon = { Icon(Icons.Default.Settings, contentDescription = "Einstellungen") },
                            label = { Text("Einstellungen") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = SynapsePrimary,
                                selectedTextColor = SynapsePrimary,
                                indicatorColor = SynapsePrimary.copy(alpha = 0.2f)
                            )
                        )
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
                        onToggleFilterEnabled = onToggleFolderFilter
                    )
                    ScreenTab.TRANSFER -> TransferScreen(
                        serverState = serverState,
                        onToggleServer = onToggleServer
                    )
                    ScreenTab.SETTINGS -> SettingsScreen(
                        selectedFolders = selectedFolders,
                        isFilterByFolderEnabled = isFilterByFolderEnabled,
                        onAddFolderUri = onAddFolderUri,
                        onRemoveFolder = onRemoveFolder,
                        onToggleFilterByFolder = onToggleFolderFilter,
                        onRescanLibrary = onRefreshLibrary,
                        equalizerEnabled = equalizerEnabled,
                        equalizerBands = equalizerBands,
                        equalizerLabels = equalizerLabels,
                        equalizerPresets = equalizerPresets,
                        selectedPresetIndex = selectedPresetIndex,
                        onEqualizerToggle = onEqualizerToggle,
                        onEqualizerBandChange = onEqualizerBandChange,
                        onEqualizerPresetSelect = onEqualizerPresetSelect,
                        onEqualizerReset = onEqualizerReset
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
                currentPositionMs = currentPositionMs,
                durationMs = durationMs,
                currentRoute = currentRoute,
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
                onPrevClick = onPrevClick,
                onSeek = onSeek,
                onClose = { isNowPlayingExpanded = false }
            )
        }
    }
}
