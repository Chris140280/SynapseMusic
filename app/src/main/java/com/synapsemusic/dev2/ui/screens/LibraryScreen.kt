package com.synapsemusic.dev2.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import com.synapsemusic.dev2.ui.components.EditTagsDialog
import com.synapsemusic.dev2.ui.theme.SynapseSurfaceVariant
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.synapsemusic.dev2.data.network.OnlineAlbumMetadata
import com.synapsemusic.dev2.data.repository.LibraryScanState
import com.synapsemusic.dev2.model.Album
import com.synapsemusic.dev2.model.Artist
import com.synapsemusic.dev2.model.Genre
import com.synapsemusic.dev2.model.MusicFolder
import com.synapsemusic.dev2.model.QualityTier
import kotlinx.coroutines.launch
import com.synapsemusic.dev2.SynapseApp
import com.synapsemusic.dev2.model.Track
import com.synapsemusic.dev2.ui.components.HiResBadge
import com.synapsemusic.dev2.ui.components.ManageFoldersDialog
import com.synapsemusic.dev2.ui.theme.LocalSynapseThemeStyle
import com.synapsemusic.dev2.ui.theme.SynapsePrimary
import com.synapsemusic.dev2.ui.theme.SynapseSecondary
import com.synapsemusic.dev2.ui.theme.SynapseSurface
import com.synapsemusic.dev2.ui.theme.synapseGlassBorder
import com.synapsemusic.dev2.ui.theme.synapseSheetContainerColor

enum class LibraryTab(val label: String, val icon: ImageVector) {
    TRACKS("Titel", Icons.Default.Audiotrack),
    ALBUMS("Alben", Icons.Default.Album),
    ARTISTS("Interpreten", Icons.Default.Person),
    GENRES("Stil", Icons.Default.GraphicEq)
}

enum class LibraryFilter {
    ALL,
    HI_RES
}

@Composable
fun LibraryScreen(
    tracks: List<Track>,
    scanState: LibraryScanState,
    currentTrack: Track?,
    selectedFolders: List<MusicFolder> = emptyList(),
    isFilterByFolderEnabled: Boolean = false,
    onTrackClick: (Track, List<Track>?) -> Unit,
    onRefresh: () -> Unit,
    onAddFolderUri: (Uri) -> Unit = {},
    onRemoveFolder: (MusicFolder) -> Unit = {},
    onToggleFilterEnabled: (Boolean) -> Unit = {},
    onSearchAlbumMetadata: suspend (Album) -> Result<OnlineAlbumMetadata> = { Result.failure(Exception()) },
    onUpdateTrackTags: (Long, Long, String, String, String, String, Int, Uri?) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onSetCustomAlbumCover: (Long, Uri) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableStateOf(LibraryTab.TRACKS) }
    var editingTrackForTags by remember { mutableStateOf<Track?>(null) }

    val editingTrack = editingTrackForTags
    if (editingTrack != null) {
        EditTagsDialog(
            track = editingTrack,
            onDismiss = { editingTrackForTags = null },
            onSave = { title, artist, album, genre, trackNumber, coverUri ->
                onUpdateTrackTags(editingTrack.id, editingTrack.albumId, title, artist, album, genre, trackNumber, coverUri)
            }
        )
    }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(LibraryFilter.ALL) }
    var showFolderDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val repository = (context.applicationContext as SynapseApp).repository

    // Detail-Ansichten (Drilldown)
    var selectedAlbum by remember { mutableStateOf<Album?>(null) }
    var selectedArtist by remember { mutableStateOf<Artist?>(null) }
    var selectedGenre by remember { mutableStateOf<Genre?>(null) }

    // Zurück-Taste fängt geöffnete Detailansichten ab
    BackHandler(enabled = (selectedAlbum != null || selectedArtist != null || selectedGenre != null)) {
        when {
            selectedAlbum != null && selectedArtist != null -> selectedAlbum = null
            selectedAlbum != null -> selectedAlbum = null
            selectedArtist != null -> selectedArtist = null
            selectedGenre != null -> selectedGenre = null
        }
    }

    // Gruppierungen aus den Tracks berechnen
    val albums = remember(tracks) {
        tracks.asSequence().groupBy { it.albumId }.map { (albumId, albumTracks) ->
            val first = albumTracks.first()
            Album(
                id = albumId,
                title = first.album,
                artist = first.artist,
                trackCount = albumTracks.size,
                albumArtUri = first.albumArtUri,
                hasHiResTracks = albumTracks.any { it.quality.tier.name.startsWith("HI_RES") },
                genre = first.genre
            )
        }.sortedBy { it.title }
    }

    val artists = remember(tracks) {
        tracks.groupBy { it.artist }.entries.mapIndexed { index, entry ->
            val albumCount = entry.value.map { it.albumId }.distinct().size
            Artist(
                id = index.toLong(),
                name = entry.key,
                trackCount = entry.value.size,
                albumCount = albumCount,
                imageUri = repository.getCachedArtistImage(entry.key)
            )
        }.sortedBy { it.name }
    }

    val genres = remember(tracks) {
        tracks.groupBy { it.genre.ifBlank { "Unbekannt" } }.entries.map { (genreName, genreTracks) ->
            val albumCount = genreTracks.map { it.albumId }.distinct().size
            Genre(
                name = genreName,
                trackCount = genreTracks.size,
                albumCount = albumCount
            )
        }.sortedBy { it.name }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Suchfeld (nur wenn keine Detailansicht geöffnet ist, um Platz zu sparen)
        if (selectedAlbum == null && selectedArtist == null && selectedGenre == null) {
            val searchPlaceholder = when (selectedTab) {
                LibraryTab.TRACKS -> "Titel, Alben, Künstler suchen…"
                LibraryTab.ALBUMS -> "Alben suchen…"
                LibraryTab.ARTISTS -> "Interpreten suchen…"
                LibraryTab.GENRES -> "Musikstil suchen…"
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                placeholder = { Text(searchPlaceholder) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Suchen") },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Löschen")
                            }
                        } else {
                            IconButton(onClick = { showFolderDialog = true }) {
                                Icon(
                                    imageVector = if (isFilterByFolderEnabled && selectedFolders.isNotEmpty()) Icons.Default.FolderSpecial else Icons.Default.Folder,
                                    contentDescription = "Musikordner verwalten",
                                    tint = if (isFilterByFolderEnabled && selectedFolders.isNotEmpty()) SynapsePrimary else Color.Gray
                                )
                            }
                            IconButton(
                                onClick = onRefresh,
                                enabled = scanState !is LibraryScanState.Scanning
                            ) {
                                if (scanState is LibraryScanState.Scanning) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = SynapsePrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.Default.Refresh, contentDescription = "Mediathek einlesen")
                                }
                            }
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SynapsePrimary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = SynapseSurface,
                    unfocusedContainerColor = SynapseSurface
                )
            )

            // Scan-Status-Banner
            when (scanState) {
                is LibraryScanState.Scanning -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = SynapsePrimary,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "Musikbibliothek wird eingelesen…",
                            color = SynapsePrimary,
                            fontSize = 13.sp
                        )
                    }
                }
                is LibraryScanState.Done -> {
                    if (scanState.trackCount > 0) {
                        Text(
                            text = "${scanState.trackCount} Titel gefunden",
                            color = Color.Gray,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                }
                is LibraryScanState.Error -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "⚠ Fehler: ${scanState.message}",
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp
                        )
                    }
                }
                else -> {}
            }

            // Tab-Leiste: Titel | Alben | Interpreten | Stil
            TabRow(
                selectedTabIndex = selectedTab.ordinal,
                containerColor = Color.Transparent,
                contentColor = SynapsePrimary,
                divider = {},
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab.ordinal]),
                        color = SynapsePrimary
                    )
                },
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            ) {
                LibraryTab.entries.forEach { tab ->
                    val isSelected = selectedTab == tab
                    Tab(
                        selected = isSelected,
                        onClick = {
                            selectedTab = tab
                            selectedAlbum = null
                            selectedArtist = null
                            selectedGenre = null
                        },
                        text = {
                            Text(
                                text = tab.label,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 13.sp
                            )
                        },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        selectedContentColor = SynapsePrimary,
                        unselectedContentColor = Color.Gray
                    )
                }
            }
        }

        // Hauptinhalt
        when {
            // Ladeindikator beim Erst-Scan
            scanState is LibraryScanState.Scanning && tracks.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(56.dp),
                            color = SynapsePrimary,
                            strokeWidth = 3.dp
                        )
                        Text(
                            text = "Musikbibliothek wird eingelesen…",
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Alle Audiodateien auf dem Gerät werden gefunden.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 32.dp)
                        )
                    }
                }
            }

            // Keine Musik vorhanden
            tracks.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(72.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                        Text(
                            text = "Keine Musik gefunden",
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Tippe auf den Aktualisieren-Button oben rechts oder auf „Jetzt einlesen“, um deine lokale Musikbibliothek zu scannen.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 20.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { showFolderDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = SynapsePrimary),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Ordner auswählen")
                            }

                            OutlinedButton(
                                onClick = onRefresh,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Jetzt einlesen")
                            }
                        }
                    }
                }
            }

            // Detailansicht Album geöffnet
            selectedAlbum != null -> {
                selectedAlbum?.let { album ->
                    AlbumDetailView(
                        album = album,
                        allTracks = tracks,
                        currentTrack = currentTrack,
                        onBack = { selectedAlbum = null },
                        onTrackClick = { track, queue -> onTrackClick(track, queue) },
                        onSearchAlbumMetadata = onSearchAlbumMetadata,
                        onSetCustomAlbumCover = onSetCustomAlbumCover,
                        onEditTags = { editingTrackForTags = it }
                    )
                }
            }

            // Detailansicht Interpret geöffnet
            selectedArtist != null -> {
                selectedArtist?.let { artist ->
                    ArtistDetailView(
                        artist = artist,
                        allTracks = tracks,
                        allAlbums = albums,
                        currentTrack = currentTrack,
                        onBack = { selectedArtist = null },
                        onAlbumClick = { album -> selectedAlbum = album },
                        onTrackClick = { track, queue -> onTrackClick(track, queue) },
                        onEditTags = { editingTrackForTags = it }
                    )
                }
            }

            // Detailansicht Stil geöffnet
            selectedGenre != null -> {
                selectedGenre?.let { genre ->
                    GenreDetailView(
                        genre = genre,
                        allTracks = tracks,
                        currentTrack = currentTrack,
                        onBack = { selectedGenre = null },
                        onTrackClick = { track, queue -> onTrackClick(track, queue) },
                        onEditTags = { editingTrackForTags = it }
                    )
                }
            }

            // Tab-Inhalte
            else -> {
                when (selectedTab) {
                    LibraryTab.TRACKS -> {
                        TracksTabView(
                            tracks = tracks,
                            searchQuery = searchQuery,
                            activeFilter = activeFilter,
                            currentTrack = currentTrack,
                            onFilterChange = { activeFilter = it },
                            onTrackClick = { track, queue -> onTrackClick(track, queue) },
                            onEditTags = { editingTrackForTags = it }
                        )
                    }
                    LibraryTab.ALBUMS -> {
                        AlbumsTabView(
                            albums = albums,
                            searchQuery = searchQuery,
                            onAlbumClick = { selectedAlbum = it }
                        )
                    }
                    LibraryTab.ARTISTS -> {
                        ArtistsTabView(
                            artists = artists,
                            searchQuery = searchQuery,
                            onArtistClick = { selectedArtist = it }
                        )
                    }
                    LibraryTab.GENRES -> {
                        GenresTabView(
                            genres = genres,
                            searchQuery = searchQuery,
                            onGenreClick = { selectedGenre = it }
                        )
                    }
                }
            }
        }
    }

    if (showFolderDialog) {
        ManageFoldersDialog(
            selectedFolders = selectedFolders,
            isFilterEnabled = isFilterByFolderEnabled,
            onAddFolderUri = onAddFolderUri,
            onRemoveFolder = onRemoveFolder,
            onToggleFilterEnabled = onToggleFilterEnabled,
            onDismissRequest = { showFolderDialog = false }
        )
    }
}

// ==========================================
// 1. Titel (Tracks) Tab
// ==========================================
@Composable
private fun TracksTabView(
    tracks: List<Track>,
    searchQuery: String,
    activeFilter: LibraryFilter,
    currentTrack: Track?,
    onFilterChange: (LibraryFilter) -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onEditTags: (Track) -> Unit
) {
    val filteredTracks = remember(tracks, searchQuery, activeFilter) {
        tracks.filter { track ->
            val matchesSearch = track.title.contains(searchQuery, ignoreCase = true) ||
                    track.artist.contains(searchQuery, ignoreCase = true) ||
                    track.album.contains(searchQuery, ignoreCase = true) ||
                    track.genre.contains(searchQuery, ignoreCase = true)

            val matchesFilter = when (activeFilter) {
                LibraryFilter.ALL -> true
                LibraryFilter.HI_RES -> track.quality.tier == QualityTier.HI_RES ||
                        track.quality.tier == QualityTier.HI_RES_DSD
            }

            matchesSearch && matchesFilter
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Filter-Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = activeFilter == LibraryFilter.ALL,
                onClick = { onFilterChange(LibraryFilter.ALL) },
                label = { Text("Alle (${tracks.size})") }
            )
            FilterChip(
                selected = activeFilter == LibraryFilter.HI_RES,
                onClick = { onFilterChange(LibraryFilter.HI_RES) },
                label = { Text("✨ Hi-Res Audio") }
            )
        }

        if (filteredTracks.isEmpty()) {
            EmptySearchResultView("Keine Titel gefunden")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 80.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(filteredTracks, key = { it.id }) { track ->
                    val isCurrent = currentTrack?.id == track.id
                    TrackListItem(
                        track = track,
                        isCurrent = isCurrent,
                        onClick = { onTrackClick(track, filteredTracks) },
                        onEditTags = onEditTags
                    )
                }
            }
        }
    }
}

// ==========================================
// 2. Alben Tab
// ==========================================
@Composable
private fun AlbumsTabView(
    albums: List<Album>,
    searchQuery: String,
    onAlbumClick: (Album) -> Unit
) {
    val filteredAlbums = remember(albums, searchQuery) {
        if (searchQuery.isBlank()) albums
        else albums.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                    it.artist.contains(searchQuery, ignoreCase = true) ||
                    it.genre.contains(searchQuery, ignoreCase = true)
        }
    }

    if (filteredAlbums.isEmpty()) {
        EmptySearchResultView("Keine Alben gefunden")
    } else {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 80.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(filteredAlbums, key = { it.id }) { album ->
                AlbumGridCard(
                    album = album,
                    onClick = { onAlbumClick(album) }
                )
            }
        }
    }
}

@Composable
fun AlbumGridCard(
    album: Album,
    onClick: () -> Unit
) {
    val isGlass = LocalSynapseThemeStyle.current.isGlass
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() },
        color = SynapseSurfaceVariant,
        border = synapseGlassBorder(),
        tonalElevation = if (isGlass) 0.dp else 2.dp,
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SynapseSurface)
            ) {
                AsyncImage(
                    model = album.albumArtUri,
                    contentDescription = album.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (album.hasHiResTracks) {
                    Surface(
                        modifier = Modifier
                            .padding(6.dp)
                            .align(Alignment.TopEnd),
                        color = SynapsePrimary,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "HI-RES",
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = album.title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = album.artist,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "${album.trackCount} ${if (album.trackCount == 1) "Titel" else "Titel"}",
                color = SynapsePrimary.copy(alpha = 0.85f),
                fontSize = 11.sp
            )
        }
    }
}

// ==========================================
// 3. Interpreten Tab
// ==========================================
@Composable
private fun ArtistsTabView(
    artists: List<Artist>,
    searchQuery: String,
    onArtistClick: (Artist) -> Unit
) {
    val filteredArtists = remember(artists, searchQuery) {
        if (searchQuery.isBlank()) artists
        else artists.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }

    if (filteredArtists.isEmpty()) {
        EmptySearchResultView("Keine Interpreten gefunden")
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(filteredArtists, key = { it.id }) { artist ->
                ArtistListItem(
                    artist = artist,
                    onClick = { onArtistClick(artist) }
                )
            }
        }
    }
}

@Composable
fun ArtistListItem(
    artist: Artist,
    onClick: () -> Unit
) {
    val isGlass = LocalSynapseThemeStyle.current.isGlass
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() },
        color = SynapseSurfaceVariant,
        border = synapseGlassBorder(),
        tonalElevation = if (isGlass) 0.dp else 2.dp,
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Stylischer runder Avatar (Artist-Bild falls vorhanden, sonst Icon)
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(SynapsePrimary, SynapseSecondary)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (artist.imageUri != null) {
                    AsyncImage(
                        model = artist.imageUri,
                        contentDescription = artist.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = artist.name,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${artist.albumCount} ${if (artist.albumCount == 1) "Album" else "Alben"} • ${artist.trackCount} Titel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

// ==========================================
// 4. Stil (Genre) Tab
// ==========================================
@Composable
private fun GenresTabView(
    genres: List<Genre>,
    searchQuery: String,
    onGenreClick: (Genre) -> Unit
) {
    val filteredGenres = remember(genres, searchQuery) {
        if (searchQuery.isBlank()) genres
        else genres.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }

    if (filteredGenres.isEmpty()) {
        EmptySearchResultView("Keine Musikstile gefunden")
    } else {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 80.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(filteredGenres, key = { it.name }) { genre ->
                GenreGridCard(
                    genre = genre,
                    onClick = { onGenreClick(genre) }
                )
            }
        }
    }
}

@Composable
fun GenreGridCard(
    genre: Genre,
    onClick: () -> Unit
) {
    val isGlass = LocalSynapseThemeStyle.current.isGlass
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() },
        color = SynapseSurfaceVariant,
        border = synapseGlassBorder() ?: androidx.compose.foundation.BorderStroke(1.dp, SynapsePrimary.copy(alpha = 0.25f)),
        tonalElevation = if (isGlass) 0.dp else 2.dp,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(SynapsePrimary.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = SynapsePrimary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = genre.name,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "${genre.trackCount} Titel • ${genre.albumCount} ${if (genre.albumCount == 1) "Album" else "Alben"}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
        }
    }
}

// ==========================================
// Detail-Ansichten: Album
// ==========================================
@Composable
private fun AlbumDetailView(
    album: Album,
    allTracks: List<Track>,
    currentTrack: Track?,
    onBack: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onSearchAlbumMetadata: suspend (Album) -> Result<OnlineAlbumMetadata>,
    onSetCustomAlbumCover: (Long, Uri) -> Unit,
    onEditTags: (Track) -> Unit
) {
    var showMetadataDialog by remember { mutableStateOf(false) }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            onSetCustomAlbumCover(album.id, uri)
        }
    }

    val albumTracks = remember(album, allTracks) {
        allTracks.filter { it.albumId == album.id }
            .sortedWith(compareBy<Track> { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }.thenBy { it.title })
    }
    val totalDurationMs = remember(albumTracks) {
        albumTracks.sumOf { it.durationMs }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 80.dp)
    ) {
        // Navigation zurück
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Zurück",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = "Zurück zu Alben",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Album Header
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(170.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(SynapseSurfaceVariant)
                    ) {
                        AsyncImage(
                            model = album.albumArtUri,
                            contentDescription = album.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = album.title,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = album.artist,
                        color = SynapsePrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "${albumTracks.size} Titel • ${formatTotalDuration(totalDurationMs)}" +
                                if (album.genre.isNotBlank() && album.genre != "Unbekannt") " • ${album.genre}" else "",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )

                    if (album.hasHiResTracks) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            color = SynapsePrimary.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(6.dp),
                            border = borderStroke(SynapsePrimary)
                        ) {
                            Text(
                                text = "✨ Enthält Hi-Res Audio",
                                color = SynapsePrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Buttons: Abspielen & Mischen
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = {
                                if (albumTracks.isNotEmpty()) {
                                    onTrackClick(albumTracks.first(), albumTracks)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = SynapsePrimary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Abspielen")
                        }

                        OutlinedButton(
                            onClick = {
                                if (albumTracks.isNotEmpty()) {
                                    val shuffled = albumTracks.shuffled()
                                    onTrackClick(shuffled.first(), shuffled)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground)
                        ) {
                            Icon(Icons.Default.Shuffle, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Mischen")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showMetadataDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDownload,
                                contentDescription = null,
                                tint = SynapsePrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Online-Cover", fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = { coverPickerLauncher.launch("image/*") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Image,
                                contentDescription = null,
                                tint = SynapsePrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Eigenes Cover", fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }

            // Trackliste des Albums
            itemsIndexed(albumTracks, key = { _, track -> track.id }) { index, track ->
                val isCurrent = currentTrack?.id == track.id
                var showAlbumTrackMenu by remember { mutableStateOf(false) }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onTrackClick(track, albumTracks) },
                    color = if (isCurrent) SynapsePrimary.copy(alpha = 0.15f) else Color.Transparent
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = (track.trackNumber.takeIf { it > 0 } ?: (index + 1)).toString(),
                            color = if (isCurrent) SynapsePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.width(28.dp)
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = if (isCurrent) SynapsePrimary else MaterialTheme.colorScheme.onBackground,
                                fontSize = 15.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (track.artist != album.artist) {
                                    Text(
                                        text = "${track.artist} • ",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 12.sp
                                    )
                                }
                                HiResBadge(quality = track.quality)
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = formatDuration(track.durationMs),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )

                        Box {
                            IconButton(onClick = { showAlbumTrackMenu = true }) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Optionen",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = showAlbumTrackMenu,
                                onDismissRequest = { showAlbumTrackMenu = false },
                                modifier = Modifier.background(synapseSheetContainerColor())
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Tags bearbeiten", color = MaterialTheme.colorScheme.onSurface) },
                                    onClick = {
                                        showAlbumTrackMenu = false
                                        onEditTags(track)
                                    },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, tint = SynapsePrimary) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMetadataDialog) {
        AlbumMetadataDialog(
            album = album,
            onSearchMetadata = onSearchAlbumMetadata,
            onDismissRequest = { showMetadataDialog = false }
        )
    }
}

// ==========================================
// Detail-Ansichten: Interpret
// ==========================================
@Composable
private fun ArtistDetailView(
    artist: Artist,
    allTracks: List<Track>,
    allAlbums: List<Album>,
    currentTrack: Track?,
    onBack: () -> Unit,
    onAlbumClick: (Album) -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onEditTags: (Track) -> Unit
) {
    val artistTracks = remember(artist, allTracks) {
        allTracks.filter { it.artist.equals(artist.name, ignoreCase = true) }
    }
    val artistAlbums = remember(artist, allAlbums) {
        allAlbums.filter { it.artist.equals(artist.name, ignoreCase = true) }
    }

    // Artist-Bild laden, falls noch nicht gecacht (Deezer / Wikimedia Commons)
    val context = LocalContext.current
    var artistImageUri by remember(artist.name) { mutableStateOf(artist.imageUri) }
    LaunchedEffect(artist.name) {
        if (artistImageUri == null) {
            val repo = (context.applicationContext as SynapseApp).repository
            artistImageUri = repo.fetchArtistImage(artist.name)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 80.dp)
    ) {
        // Navigation zurück
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Zurück",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = "Zurück zu Interpreten",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(100.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(SynapsePrimary, SynapseSecondary)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (artistImageUri != null) {
                            AsyncImage(
                                model = artistImageUri,
                                contentDescription = artist.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(54.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = artist.name,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "${artistAlbums.size} ${if (artistAlbums.size == 1) "Album" else "Alben"} • ${artistTracks.size} Titel",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Buttons: Abspielen & Mischen
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = {
                                if (artistTracks.isNotEmpty()) {
                                    onTrackClick(artistTracks.first(), artistTracks)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = SynapsePrimary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Alle abspielen")
                        }

                        OutlinedButton(
                            onClick = {
                                if (artistTracks.isNotEmpty()) {
                                    val shuffled = artistTracks.shuffled()
                                    onTrackClick(shuffled.first(), shuffled)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground)
                        ) {
                            Icon(Icons.Default.Shuffle, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Mischen")
                        }
                    }

                    // Alben-Abschnitt (falls Alben vorhanden)
                    if (artistAlbums.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(20.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Alben (${artistAlbums.size})",
                                color = MaterialTheme.colorScheme.onBackground,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(artistAlbums, key = { it.id }) { album ->
                                Column(
                                    modifier = Modifier
                                        .width(120.dp)
                                        .clickable { onAlbumClick(album) }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(120.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(SynapseSurfaceVariant)
                                    ) {
                                        AsyncImage(
                                            model = album.albumArtUri,
                                            contentDescription = album.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = album.title,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${album.trackCount} Titel",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Titel (${artistTracks.size})",
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }

            // Trackliste des Künstlers
            items(artistTracks, key = { it.id }) { track ->
                val isCurrent = currentTrack?.id == track.id
                TrackListItem(
                    track = track,
                    isCurrent = isCurrent,
                    onClick = { onTrackClick(track, artistTracks) },
                    onEditTags = onEditTags
                )
            }
        }
    }
}

// ==========================================
// Detail-Ansichten: Stil (Genre)
// ==========================================
@Composable
private fun GenreDetailView(
    genre: Genre,
    allTracks: List<Track>,
    currentTrack: Track?,
    onBack: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onEditTags: (Track) -> Unit
) {
    val genreTracks = remember(genre, allTracks) {
        allTracks.filter { it.genre.equals(genre.name, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 80.dp)
    ) {
        // Navigation zurück
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Zurück",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = "Zurück zu Stilen",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(90.dp)
                            .clip(CircleShape)
                            .background(SynapsePrimary.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = SynapsePrimary,
                            modifier = Modifier.size(48.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = genre.name,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "${genreTracks.size} Titel • ${genre.albumCount} ${if (genre.albumCount == 1) "Album" else "Alben"}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Buttons: Abspielen & Mischen
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = {
                                if (genreTracks.isNotEmpty()) {
                                    onTrackClick(genreTracks.first(), genreTracks)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = SynapsePrimary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Alle abspielen")
                        }

                        OutlinedButton(
                            onClick = {
                                if (genreTracks.isNotEmpty()) {
                                    val shuffled = genreTracks.shuffled()
                                    onTrackClick(shuffled.first(), shuffled)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground)
                        ) {
                            Icon(Icons.Default.Shuffle, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Mischen")
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }

            // Trackliste des Musikstils
            items(genreTracks, key = { it.id }) { track ->
                val isCurrent = currentTrack?.id == track.id
                TrackListItem(
                    track = track,
                    isCurrent = isCurrent,
                    onClick = { onTrackClick(track, genreTracks) },
                    onEditTags = onEditTags
                )
            }
        }
    }
}

// ==========================================
// Wiederverwendbare UI-Elemente
// ==========================================
@Composable
fun TrackListItem(
    track: Track,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onEditTags: (Track) -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() },
        color = if (isCurrent) SynapsePrimary.copy(alpha = 0.15f) else Color.Transparent,
        border = if (isCurrent) synapseGlassBorder(isSelected = true) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = track.albumArtUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SynapseSurfaceVariant)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = track.title,
                    color = if (isCurrent) SynapsePrimary else MaterialTheme.colorScheme.onBackground,
                    fontSize = 15.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${track.artist} • ${track.album}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    HiResBadge(quality = track.quality)
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = formatDuration(track.durationMs),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )

            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Optionen",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(synapseSheetContainerColor())
                ) {
                    DropdownMenuItem(
                        text = { Text("Tags bearbeiten", color = MaterialTheme.colorScheme.onSurface) },
                        onClick = {
                            showMenu = false
                            onEditTags(track)
                        },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, tint = SynapsePrimary) }
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptySearchResultView(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Default.Audiotrack,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = message,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 16.sp
            )
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

private fun formatTotalDuration(ms: Long): String {
    val totalMinutes = ms / 1000 / 60
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "%d Std. %d Min.".format(hours, minutes) else "%d Min.".format(minutes)
}

private fun borderStroke(color: Color) = androidx.compose.foundation.BorderStroke(1.dp, color)

@Composable
fun AlbumMetadataDialog(
    album: Album,
    onSearchMetadata: suspend (Album) -> Result<OnlineAlbumMetadata>,
    onDismissRequest: () -> Unit
) {
    var isSearching by remember { mutableStateOf(true) }
    var searchResult by remember { mutableStateOf<OnlineAlbumMetadata?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val coroutineScope = rememberCoroutineScope()

    fun performSearch() {
        isSearching = true
        errorMessage = null
        coroutineScope.launch {
            val res = onSearchMetadata(album)
            isSearching = false
            res.onSuccess { meta ->
                searchResult = meta
            }.onFailure { err ->
                errorMessage = err.message ?: "Unbekannter Fehler bei der Suche."
            }
        }
    }

    LaunchedEffect(album.id) {
        performSearch()
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        containerColor = synapseSheetContainerColor(),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.CloudDownload,
                    contentDescription = null,
                    tint = SynapsePrimary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Open Source Metadata",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isSearching) {
                    Spacer(modifier = Modifier.height(16.dp))
                    CircularProgressIndicator(color = SynapsePrimary)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Suche auf MusicBrainz & Cover Art Archive…",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Freie & offene Musikdatenbanken werden abgefragt.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                } else if (searchResult != null) {
                    searchResult?.let { meta ->
                    Surface(
                        modifier = Modifier
                            .size(150.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SynapseSurface),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        AsyncImage(
                            model = meta.localCoverUri ?: meta.coverUrl,
                            contentDescription = meta.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = meta.title,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = meta.artist,
                        color = SynapsePrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    if (!meta.year.isNullOrBlank() || !meta.genre.isNullOrBlank()) {
                        Text(
                            text = listOfNotNull(
                                meta.year?.let { "Jahr: $it" },
                                meta.genre?.let { "Stil: $it" }
                            ).joinToString(" • "),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        color = SynapseSurface,
                        border = synapseGlassBorder(),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "Quelle: ${meta.source}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = errorMessage ?: "Keine Informationen auf MusicBrainz gefunden.",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        },
        confirmButton = {
            if (searchResult != null) {
                Button(
                    onClick = onDismissRequest,
                    colors = ButtonDefaults.buttonColors(containerColor = SynapsePrimary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Übernommen")
                }
            } else if (!isSearching) {
                TextButton(onClick = { performSearch() }) {
                    Text("Erneut versuchen", color = SynapsePrimary)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text("Schließen", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}
