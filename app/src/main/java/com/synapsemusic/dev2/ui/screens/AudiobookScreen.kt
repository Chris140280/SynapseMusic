package com.synapsemusic.dev2.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.synapsemusic.dev2.model.Audiobook
import com.synapsemusic.dev2.model.AudiobookChapter
import com.synapsemusic.dev2.model.ChapterSortOrder
import com.synapsemusic.dev2.model.ChapterSorter
import com.synapsemusic.dev2.ui.theme.LocalSynapseThemeStyle
import com.synapsemusic.dev2.ui.theme.SynapseOnBackground
import com.synapsemusic.dev2.ui.theme.SynapseOnSurface
import com.synapsemusic.dev2.ui.theme.SynapsePrimary
import com.synapsemusic.dev2.ui.theme.SynapseSurface
import com.synapsemusic.dev2.ui.theme.SynapseSurfaceVariant
import com.synapsemusic.dev2.ui.theme.synapseGlassBorder
import com.synapsemusic.dev2.ui.theme.synapseSheetContainerColor

private enum class AudiobookLibrarySort(val label: String) {
    RECENT("Zuletzt gehört"),
    TITLE("Titel A–Z"),
    AUTHOR("Autor A–Z")
}

@Composable
fun AudiobookScreen(
    audiobooks: List<Audiobook>,
    selectedBook: Audiobook?,
    selectedBookChapters: List<AudiobookChapter>,
    activeAudiobook: Audiobook?,
    activeChapter: AudiobookChapter?,
    isPlaying: Boolean,
    isImporting: Boolean,
    importStatusMessage: String?,
    onClearImportStatus: () -> Unit,
    onSelectBook: (Audiobook?) -> Unit,
    onImportFolder: (Uri) -> Unit,
    onImportFiles: (List<Uri>, String?, String?) -> Unit,
    onAddChaptersToBook: (Long, List<Uri>) -> Unit,
    onPlayBook: (Audiobook) -> Unit,
    onPlayChapter: (Audiobook, List<AudiobookChapter>, Int) -> Unit,
    onChangeChapterSortOrder: (Long, ChapterSortOrder) -> Unit,
    onToggleChapterCompleted: (Long, Boolean) -> Unit,
    onUpdateBookMetadata: (Long, String, String) -> Unit,
    onDeleteBook: (Long) -> Unit,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var librarySort by remember { mutableStateOf(AudiobookLibrarySort.RECENT) }
    var pendingFileUris by remember { mutableStateOf<List<Uri>?>(null) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            onImportFolder(uri)
        }
    }

    val filesPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            pendingFileUris = uris
        }
    }

    val addChaptersLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val book = selectedBook
        if (book != null && uris.isNotEmpty()) {
            onAddChaptersToBook(book.id, uris)
        }
    }

    if (selectedBook != null) {
        BackHandler {
            onSelectBook(null)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
    ) {
        if (selectedBook != null) {
            AudiobookDetailView(
                book = selectedBook,
                chapters = selectedBookChapters,
                isBookActive = activeAudiobook?.id == selectedBook.id,
                activeChapterId = if (activeAudiobook?.id == selectedBook.id) activeChapter?.id else null,
                isPlaying = isPlaying,
                onBack = { onSelectBook(null) },
                onPlayOrResume = { onPlayBook(selectedBook) },
                onOpenPlayer = onOpenPlayer,
                onChapterClick = { index ->
                    onPlayChapter(selectedBook, selectedBookChapters, index)
                },
                onChangeSortOrder = { order ->
                    onChangeChapterSortOrder(selectedBook.id, order)
                },
                onToggleChapterCompleted = onToggleChapterCompleted,
                onAddChaptersClick = {
                    addChaptersLauncher.launch(arrayOf("audio/*", "application/octet-stream"))
                },
                onUpdateBookMetadata = { title, author ->
                    onUpdateBookMetadata(selectedBook.id, title, author)
                },
                onDeleteBook = {
                    onDeleteBook(selectedBook.id)
                    onSelectBook(null)
                }
            )
        } else {
            val filteredBooks = remember(audiobooks, searchQuery, librarySort) {
                val q = searchQuery.trim().lowercase()
                val filtered = if (q.isEmpty()) {
                    audiobooks
                } else {
                    audiobooks.filter {
                        it.title.lowercase().contains(q) || it.author.lowercase().contains(q)
                    }
                }
                when (librarySort) {
                    AudiobookLibrarySort.RECENT -> filtered.sortedWith(
                        compareByDescending<Audiobook> { it.lastPlayedAt > 0L }
                            .thenByDescending { it.lastPlayedAt }
                            .thenByDescending { it.dateAdded }
                    )
                    AudiobookLibrarySort.TITLE -> filtered.sortedBy { it.title.lowercase() }
                    AudiobookLibrarySort.AUTHOR -> filtered.sortedBy { it.author.lowercase() }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(modifier = Modifier.height(12.dp))

                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MenuBook,
                        contentDescription = null,
                        tint = SynapsePrimary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hörbuch-Player",
                            color = SynapseOnBackground,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${audiobooks.size} ${if (audiobooks.size == 1) "Hörbuch" else "Hörbücher"} lokal importiert",
                            color = Color.Gray,
                            fontSize = 12.sp
                        )
                    }
                }

                // Import Actions Row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { folderPickerLauncher.launch(null) },
                        enabled = !isImporting,
                        colors = ButtonDefaults.buttonColors(containerColor = SynapsePrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CreateNewFolder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Ordner importieren",
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            filesPickerLauncher.launch(arrayOf("audio/*", "application/octet-stream"))
                        },
                        enabled = !isImporting,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AudioFile,
                            contentDescription = null,
                            tint = SynapsePrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Dateien wählen",
                            color = SynapsePrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }

                if (isImporting) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        color = SynapsePrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                    )
                }

                if (!importStatusMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SynapseSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = importStatusMessage,
                                color = SynapseOnSurface,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onClearImportStatus,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Schließen",
                                    tint = Color.Gray,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Search
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Hörbuch oder Autor suchen...", color = Color.Gray) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.Gray) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Löschen", tint = Color.Gray)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SynapsePrimary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = SynapseSurface,
                        unfocusedContainerColor = SynapseSurface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Sort Chips
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(AudiobookLibrarySort.entries) { sort ->
                        val selected = librarySort == sort
                        FilterChip(
                            selected = selected,
                            onClick = { librarySort = sort },
                            label = {
                                Text(
                                    text = sort.label,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SynapsePrimary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = SynapseSurfaceVariant,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (filteredBooks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MenuBook,
                                contentDescription = null,
                                tint = Color.DarkGray,
                                modifier = Modifier.size(64.dp)
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = if (audiobooks.isEmpty()) {
                                    "Noch keine Hörbücher vorhanden"
                                } else {
                                    "Keine passenden Hörbücher gefunden"
                                },
                                color = SynapseOnBackground,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Importiere einen Hörbuch-Ordner oder wähle einzelne Audio-/M4B-Dateien lokal aus. Kapitel werden automatisch erkannt und sortiert.",
                                color = Color.Gray,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(filteredBooks, key = { it.id }) { book ->
                            val isActiveBook = activeAudiobook?.id == book.id
                            AudiobookCard(
                                book = book,
                                isActiveBook = isActiveBook,
                                isPlaying = isActiveBook && isPlaying,
                                onClick = { onSelectBook(book) },
                                onPlayClick = { onPlayBook(book) }
                            )
                        }
                    }
                }
            }
        }
    }

    // Dialog after picking individual files so the user can customize title/author
    pendingFileUris?.let { uris ->
        ImportAudiobookFilesDialog(
            fileCount = uris.size,
            onDismiss = { pendingFileUris = null },
            onConfirm = { title, author ->
                pendingFileUris = null
                onImportFiles(uris, title, author)
            }
        )
    }
}

@Composable
private fun AudiobookCard(
    book: Audiobook,
    isActiveBook: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onPlayClick: () -> Unit
) {
    var coverFailed by remember(book.coverUriString) { mutableStateOf(false) }
    val isGlass = LocalSynapseThemeStyle.current.isGlass

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (isActiveBook) SynapsePrimary.copy(alpha = 0.16f) else SynapseSurfaceVariant,
        border = synapseGlassBorder(isSelected = isActiveBook),
        tonalElevation = if (isGlass) 0.dp else 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SynapseSurface),
                contentAlignment = Alignment.Center
            ) {
                if (!book.coverUriString.isNullOrBlank() && !coverFailed) {
                    AsyncImage(
                        model = book.coverUriString,
                        contentDescription = book.title,
                        contentScale = ContentScale.Crop,
                        onError = { coverFailed = true },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.MenuBook,
                        contentDescription = null,
                        tint = SynapsePrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    color = if (isActiveBook) SynapsePrimary else SynapseOnSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = book.author,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))

                val chapterText = if (book.chapterCount > 0) {
                    "Kapitel ${(book.currentChapterIndex + 1).coerceAtMost(book.chapterCount)}/${book.chapterCount}"
                } else {
                    "0 Kapitel"
                }
                val durationText = formatDurationLong(book.totalDurationMs)
                Text(
                    text = "$chapterText • $durationText",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            FilledIconButton(
                onClick = onPlayClick,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = SynapsePrimary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.size(42.dp)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Abspielen"
                )
            }
        }
    }
}

@Composable
private fun AudiobookDetailView(
    book: Audiobook,
    chapters: List<AudiobookChapter>,
    isBookActive: Boolean,
    activeChapterId: Long?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onPlayOrResume: () -> Unit,
    onOpenPlayer: () -> Unit,
    onChapterClick: (Int) -> Unit,
    onChangeSortOrder: (ChapterSortOrder) -> Unit,
    onToggleChapterCompleted: (Long, Boolean) -> Unit,
    onAddChaptersClick: () -> Unit,
    onUpdateBookMetadata: (String, String) -> Unit,
    onDeleteBook: () -> Unit
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var coverFailed by remember(book.coverUriString) { mutableStateOf(false) }

    val (elapsedMs, totalMs) = remember(chapters, book.currentChapterIndex, book.currentPositionMs) {
        ChapterSorter.calculateProgress(chapters, book.currentChapterIndex, book.currentPositionMs)
    }
    val progressFraction = if (totalMs > 0L) (elapsedMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        // Top Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Zurück",
                    tint = SynapseOnBackground
                )
            }
            Text(
                text = "Hörbuch-Details",
                color = SynapseOnBackground,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onAddChaptersClick) {
                Icon(
                    imageVector = Icons.Default.PlaylistAdd,
                    contentDescription = "Kapitel hinzufügen",
                    tint = SynapsePrimary
                )
            }
            IconButton(onClick = { showEditDialog = true }) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Titel/Autor bearbeiten",
                    tint = Color.Gray
                )
            }
            IconButton(onClick = { showDeleteConfirm = true }) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Hörbuch entfernen",
                    tint = Color(0xFFEF4444)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Hero Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = SynapseSurfaceVariant,
            border = synapseGlassBorder(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(SynapseSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!book.coverUriString.isNullOrBlank() && !coverFailed) {
                            AsyncImage(
                                model = book.coverUriString,
                                contentDescription = book.title,
                                contentScale = ContentScale.Crop,
                                onError = { coverFailed = true },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.MenuBook,
                                contentDescription = null,
                                tint = SynapsePrimary,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = book.title,
                            color = SynapseOnSurface,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = book.author,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${chapters.size} Kapitel • ${formatDurationLong(totalMs)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                LinearProgressIndicator(
                    progress = { progressFraction },
                    color = SynapsePrimary,
                    trackColor = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${(progressFraction * 100).toInt()}% gehört",
                        color = SynapsePrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Verbleibend: ${formatDurationLong((totalMs - elapsedMs).coerceAtLeast(0L))}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onPlayOrResume,
                        colors = ButtonDefaults.buttonColors(containerColor = SynapsePrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isBookActive && isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val label = when {
                            isBookActive && isPlaying -> "Pausieren"
                            book.lastPlayedAt > 0L -> "Fortsetzen"
                            else -> "Abspielen"
                        }
                        Text(label, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                    }

                    if (isBookActive) {
                        OutlinedButton(
                            onClick = onOpenPlayer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenInFull,
                                contentDescription = "Player öffnen",
                                tint = SynapsePrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Player", color = SynapsePrimary)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Chapter Header + Sort Dropdown
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Kapitel (${chapters.size})",
                color = SynapseOnBackground,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )

            Box {
                OutlinedButton(
                    onClick = { showSortMenu = true },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = "Kapitel sortieren",
                        tint = SynapsePrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = book.sortOrder.label,
                        color = SynapseOnBackground,
                        fontSize = 12.sp
                    )
                }

                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                    modifier = Modifier.background(SynapseSurfaceVariant)
                ) {
                    ChapterSortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = order.label,
                                    color = if (book.sortOrder == order) SynapsePrimary else SynapseOnSurface,
                                    fontWeight = if (book.sortOrder == order) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            leadingIcon = if (book.sortOrder == order) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = SynapsePrimary
                                    )
                                }
                            } else null,
                            onClick = {
                                showSortMenu = false
                                onChangeSortOrder(order)
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Chapter List
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier.weight(1f)
        ) {
            itemsIndexed(chapters, key = { _, ch -> ch.id }) { index, chapter ->
                val isCurrent = if (activeChapterId != null) {
                    chapter.id == activeChapterId
                } else {
                    book.currentChapterId == chapter.id || index == book.currentChapterIndex
                }

                Surface(
                    onClick = { onChapterClick(index) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isCurrent) SynapsePrimary.copy(alpha = 0.16f) else SynapseSurface,
                    border = synapseGlassBorder(isSelected = isCurrent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isCurrent) SynapsePrimary.copy(alpha = 0.2f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isCurrent && isBookActive && isPlaying) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = "Aktiv",
                                    tint = SynapsePrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Text(
                                    text = "${index + 1}",
                                    color = if (isCurrent) SynapsePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = chapter.title,
                                color = if (isCurrent) SynapsePrimary else SynapseOnSurface,
                                fontSize = 14.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val metaLine = buildString {
                                append(formatDurationShort(chapter.effectiveDurationMs))
                                if (!chapter.isSingleFileSlice && chapter.fileName.isNotBlank() &&
                                    !chapter.title.equals(chapter.fileName.substringBeforeLast('.'), ignoreCase = true)
                                ) {
                                    append(" • ")
                                    append(chapter.fileName)
                                }
                            }
                            Text(
                                text = metaLine,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = { onToggleChapterCompleted(chapter.id, !chapter.isCompleted) }
                        ) {
                            Icon(
                                imageVector = if (chapter.isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                contentDescription = if (chapter.isCompleted) "Kapitel als ungehört markieren" else "Kapitel als gehört markieren",
                                tint = if (chapter.isCompleted) SynapsePrimary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        EditAudiobookDialog(
            initialTitle = book.title,
            initialAuthor = book.author,
            onDismiss = { showEditDialog = false },
            onSave = { title, author ->
                showEditDialog = false
                onUpdateBookMetadata(title, author)
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = synapseSheetContainerColor(),
            title = { Text("Hörbuch entfernen?", color = SynapseOnSurface, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "\"${book.title}\" wird nur aus der Synapse-Hörbuchbibliothek entfernt. Deine lokalen Audiodateien bleiben unverändert.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteBook()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("Entfernen", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Abbrechen", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}

@Composable
private fun ImportAudiobookFilesDialog(
    fileCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (title: String?, author: String?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = synapseSheetContainerColor(),
        title = {
            Text(
                text = "$fileCount ${if (fileCount == 1) "Datei" else "Dateien"} als Hörbuch importieren",
                color = SynapseOnSurface,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Optional kannst du Buchtitel und Autor festlegen. Leer lassen übernimmt automatisch die Datei-Metadaten.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Buchtitel (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text("Autor / Sprecher (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        title.trim().takeIf { it.isNotBlank() },
                        author.trim().takeIf { it.isNotBlank() }
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = SynapsePrimary)
            ) {
                Text("Importieren", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Abbrechen", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
private fun EditAudiobookDialog(
    initialTitle: String,
    initialAuthor: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var author by remember { mutableStateOf(initialAuthor) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = synapseSheetContainerColor(),
        title = { Text("Hörbuch bearbeiten", color = SynapseOnSurface, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Titel") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text("Autor") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, author) },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = SynapsePrimary)
            ) {
                Text("Speichern", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Abbrechen", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

private fun formatDurationLong(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return when {
        hours > 0 -> "${hours} Std. ${mins} Min."
        mins > 0 -> "${mins} Min. ${secs} Sek."
        else -> "${secs} Sek."
    }
}

private fun formatDurationShort(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, mins, secs)
    } else {
        "%d:%02d".format(mins, secs)
    }
}
