package com.synapsemusic.dev2.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.synapsemusic.dev2.model.RadioStation
import com.synapsemusic.dev2.model.Track
import com.synapsemusic.dev2.ui.theme.LocalSynapseThemeStyle
import com.synapsemusic.dev2.ui.theme.SynapseHiResGold
import com.synapsemusic.dev2.ui.theme.SynapsePrimary
import com.synapsemusic.dev2.ui.theme.SynapseSurface
import com.synapsemusic.dev2.ui.theme.SynapseSurfaceVariant
import com.synapsemusic.dev2.ui.theme.synapseGlassBorder
import com.synapsemusic.dev2.ui.theme.synapseSheetContainerColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val GENRE_FAVORITES = "FAVORITES"
private const val GENRE_TOP = "TOP_50"

private val PRESET_GENRES = listOf(
    GENRE_FAVORITES to "★ Favoriten",
    GENRE_TOP to "🔥 Top 50",
    "Rock" to "Rock",
    "Pop" to "Pop",
    "Jazz" to "Jazz",
    "Classical" to "Klassik",
    "Metal" to "Metal",
    "80s" to "80s",
    "90s" to "90s",
    "News" to "News",
    "Electronic" to "Electronic",
    "Schlager" to "Schlager"
)

@Composable
fun RadioScreen(
    currentTrack: Track?,
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    liveStreamTitle: String? = null,
    favoriteStations: List<RadioStation>,
    onStationClick: (RadioStation, List<RadioStation>) -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
    onAddCustomStation: (String, String, String) -> Unit = { _, _, _ -> },
    onSearchApi: suspend (String, String) -> Result<List<RadioStation>>,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedGenre by remember { mutableStateOf(GENRE_TOP) }
    var stationsState by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showAddCustomDialog by remember { mutableStateOf(false) }
    var searchTrigger by remember { mutableIntStateOf(0) }

    val coroutineScope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current

    val favoriteUuids = remember(favoriteStations) {
        favoriteStations.asSequence().map { it.stationuuid }.toSet()
    }

    // Trigger remote search on genre change, explicit search submit, or debounced typing
    LaunchedEffect(selectedGenre, searchQuery, searchTrigger) {
        if (selectedGenre == GENRE_FAVORITES) {
            isLoading = false
            errorMessage = null
            return@LaunchedEffect
        }

        if ((searchQuery.isNotBlank() && searchTrigger == 0)) {
            delay(450L)
        } else if (searchQuery.isNotBlank()) {
            delay(350)
        }

        isLoading = true
        errorMessage = null

        val tagFilter = if (selectedGenre == GENRE_TOP) "" else selectedGenre
        val result = onSearchApi(searchQuery, tagFilter)

        result.onSuccess { list ->
            stationsState = list
            isLoading = false
        }.onFailure {
            errorMessage = "Fehler beim Laden der Radiosender. Bitte Internetverbindung prüfen."
            isLoading = false
        }
    }

    // Keep favorite status synced and support local search inside Favorites
    val displayedStations = remember(stationsState, favoriteUuids, selectedGenre, favoriteStations, searchQuery) {
        if (selectedGenre == GENRE_FAVORITES) {
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) {
                favoriteStations
            } else {
                favoriteStations.filter { station ->
                    station.name.lowercase().contains(q) ||
                        station.tags.lowercase().contains(q) ||
                        station.country.lowercase().contains(q)
                }
            }
        } else {
            stationsState.map { station ->
                station.copy(isFavorite = favoriteUuids.contains(station.stationuuid))
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        // Header Title
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Radio,
                contentDescription = null,
                tint = SynapsePrimary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Online Radio",
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Tausende Web-Radiosender weltweit durchsuchen",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            IconButton(
                onClick = { showAddCustomDialog = true }
            ) {
                Icon(
                    imageVector = Icons.Default.AddCircleOutline,
                    contentDescription = "Eigenen Stream hinzufügen",
                    tint = SynapsePrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Search Text Field
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = if (selectedGenre == GENRE_FAVORITES) "In Favoriten suchen..." else "Sender oder Genre suchen...",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = "Suchen", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = {
                        searchQuery = ""
                        searchTrigger++
                    }) {
                        Icon(Icons.Default.Clear, contentDescription = "Löschen", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                keyboardController?.hide()
                searchTrigger++
            }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = SynapsePrimary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedContainerColor = SynapseSurface,
                unfocusedContainerColor = SynapseSurface,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Genre & Filter Chips Row
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(PRESET_GENRES, key = { it.first }) { (key, label) ->
                val isSelected = selectedGenre == key
                val chipLabel = if (key == GENRE_FAVORITES && favoriteStations.isNotEmpty()) {
                    "$label (${favoriteStations.size})"
                } else {
                    label
                }
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        selectedGenre = key
                    },
                    label = {
                        Text(
                            text = chipLabel,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SynapsePrimary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        containerColor = SynapseSurfaceVariant,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                        selectedBorderColor = SynapsePrimary
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Status & Content Area
        Box(modifier = Modifier.weight(1f)) {
            when {
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = SynapsePrimary)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Lade Sender...", color = Color.Gray, fontSize = 14.sp)
                        }
                    }
                }

                errorMessage != null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WifiOff,
                                contentDescription = null,
                                tint = Color.Gray,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = errorMessage ?: "Fehler beim Laden",
                                color = MaterialTheme.colorScheme.onBackground,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = { searchTrigger++ },
                                colors = ButtonDefaults.buttonColors(containerColor = SynapsePrimary)
                            ) {
                                Text("Erneut versuchen", color = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }

                displayedStations.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = if (selectedGenre == GENRE_FAVORITES) Icons.Default.StarBorder else Icons.Default.Radio,
                                contentDescription = null,
                                tint = Color.DarkGray,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (selectedGenre == GENRE_FAVORITES && searchQuery.isBlank()) {
                                    "Noch keine Lieblings-Radiosender gespeichert.\nTippe auf den Stern bei einem Sender, um ihn als Favorit zu speichern!"
                                } else {
                                    "Keine Sender gefunden"
                                },
                                color = Color.Gray,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(displayedStations, key = { it.stationuuid }) { station ->
                            val isSelectedStation = currentTrack?.isRadio == true &&
                                (currentTrack.id == station.toTrackId() || currentTrack.path == station.url)

                            RadioStationCard(
                                station = station,
                                isSelectedStation = isSelectedStation,
                                isPlayingThis = isSelectedStation && isPlaying,
                                isBufferingThis = isSelectedStation && isBuffering,
                                liveTitle = if (isSelectedStation) liveStreamTitle else null,
                                onClick = {
                                    coroutineScope.launch {
                                        onStationClick(station, displayedStations)
                                    }
                                },
                                onToggleFavorite = { onToggleFavorite(station) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddCustomDialog) {
        AddCustomStationDialog(
            onDismiss = { showAddCustomDialog = false },
            onAdd = { name, url, genre ->
                onAddCustomStation(name, url, genre)
                selectedGenre = GENRE_FAVORITES
                showAddCustomDialog = false
            }
        )
    }
}

@Composable
private fun RadioStationCard(
    station: RadioStation,
    isSelectedStation: Boolean,
    isPlayingThis: Boolean,
    isBufferingThis: Boolean,
    liveTitle: String?,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    var faviconLoadFailed by remember(station.favicon) { mutableStateOf(false) }
    val isGlass = LocalSynapseThemeStyle.current.isGlass

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isSelectedStation) SynapsePrimary.copy(alpha = 0.16f) else SynapseSurfaceVariant,
        border = synapseGlassBorder(isSelected = isSelectedStation),
        tonalElevation = if (isGlass) 0.dp else 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Favicon / Logo
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SynapseSurface),
                contentAlignment = Alignment.Center
            ) {
                if (!station.favicon.isNullOrBlank() && !faviconLoadFailed) {
                    AsyncImage(
                        model = station.favicon,
                        contentDescription = station.name,
                        contentScale = ContentScale.Crop,
                        onError = { faviconLoadFailed = true },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Radio,
                        contentDescription = null,
                        tint = SynapsePrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Station Metadata
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = station.name,
                        color = if (isSelectedStation) SynapsePrimary else MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (isBufferingThis) {
                        Spacer(modifier = Modifier.width(8.dp))
                        CircularProgressIndicator(
                            color = SynapsePrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp)
                        )
                    } else if (isPlayingThis) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = "Wird abgespielt",
                            tint = SynapsePrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(3.dp))

                val subtitle = if (!liveTitle.isNullOrBlank()) {
                    "♪ $liveTitle"
                } else {
                    buildString {
                        if (station.codec.isNotBlank()) append(station.codec.uppercase())
                        if (station.bitrate > 0) append(" ${station.bitrate}k")
                        if (station.country.isNotBlank()) {
                            if (isNotEmpty()) append(" • ")
                            append(station.country)
                        }
                        if (station.tags.isNotBlank()) {
                            if (isNotEmpty()) append(" • ")
                            append(station.tags.take(30))
                        }
                    }.ifEmpty { "Live Stream" }
                }

                Text(
                    text = subtitle,
                    color = if (!liveTitle.isNullOrBlank()) SynapsePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Favorite Star Toggle Button
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (station.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = if (station.isFavorite) "Aus Favoriten entfernen" else "Zu Favoriten hinzufügen",
                    tint = if (station.isFavorite) SynapseHiResGold else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
private fun AddCustomStationDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, url: String, genre: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var streamUrl by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }

    val trimmedUrl = streamUrl.trim()
    val isValid = name.isNotBlank() &&
        (trimmedUrl.startsWith("http://", ignoreCase = true) || trimmedUrl.startsWith("https://", ignoreCase = true))

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = synapseSheetContainerColor(),
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = { Text("Eigenen Sender hinzufügen", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Sendername") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = streamUrl,
                    onValueChange = { streamUrl = it },
                    label = { Text("Stream-URL (http:// oder https://)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = genre,
                    onValueChange = { genre = it },
                    label = { Text("Genre (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(name, trimmedUrl, genre.ifBlank { "Web Radio" }) },
                enabled = isValid,
                colors = ButtonDefaults.buttonColors(containerColor = SynapsePrimary)
            ) {
                Text("Speichern", color = MaterialTheme.colorScheme.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Abbrechen", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}
