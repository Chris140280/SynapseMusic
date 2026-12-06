package com.synapsemusic.dev2.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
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
import com.synapsemusic.dev2.model.AudioRoute
import com.synapsemusic.dev2.model.Audiobook
import com.synapsemusic.dev2.model.AudiobookChapter
import com.synapsemusic.dev2.model.ChapterSortOrder
import com.synapsemusic.dev2.model.ChapterSorter
import com.synapsemusic.dev2.ui.components.AudioRouteChip
import com.synapsemusic.dev2.ui.theme.SynapseAmbientBackground
import com.synapsemusic.dev2.ui.theme.SynapseOnBackground
import com.synapsemusic.dev2.ui.theme.SynapseOnSurface
import com.synapsemusic.dev2.ui.theme.SynapsePrimary
import com.synapsemusic.dev2.ui.theme.SynapseSurface
import com.synapsemusic.dev2.ui.theme.SynapseSurfaceVariant
import com.synapsemusic.dev2.ui.theme.synapseGlassBorder
import com.synapsemusic.dev2.ui.theme.synapseSheetContainerColor

private val PLAYBACK_SPEEDS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudiobookPlayerScreen(
    audiobook: Audiobook?,
    chapters: List<AudiobookChapter>,
    currentChapterIndex: Int,
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    currentRoute: AudioRoute,
    sleepTimerRemainingMs: Long?,
    sleepAtEndOfChapter: Boolean,
    onPlayPauseClick: () -> Unit,
    onNextChapterClick: () -> Unit,
    onPrevChapterClick: () -> Unit,
    onSkipForward30: () -> Unit,
    onSkipReplay30: () -> Unit,
    onSeekChapter: (Long) -> Unit,
    onSelectChapter: (Int) -> Unit,
    onChangeSortOrder: (ChapterSortOrder) -> Unit,
    onPlaybackSpeedChange: (Float) -> Unit,
    onSetSleepTimerMinutes: (Int?) -> Unit,
    onSetSleepAtEndOfChapter: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (audiobook == null) return

    val safeIndex = currentChapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
    val currentChapter = chapters.getOrNull(safeIndex)
    var coverFailed by remember(audiobook.coverUriString) { mutableStateOf(false) }
    var showChaptersSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showSortDropdown by remember { mutableStateOf(false) }

    val chapterDurationMs = remember(currentChapter, durationMs) {
        when {
            currentChapter != null && currentChapter.isSingleFileSlice -> currentChapter.effectiveDurationMs
            durationMs > 0L -> durationMs
            else -> currentChapter?.effectiveDurationMs ?: 0L
        }
    }

    val chapterPositionMs = remember(currentChapter, currentPositionMs, chapterDurationMs) {
        if (currentChapter != null && currentChapter.isSingleFileSlice) {
            (currentPositionMs - currentChapter.startTimeMs).coerceIn(0L, chapterDurationMs.coerceAtLeast(0L))
        } else {
            currentPositionMs.coerceIn(0L, chapterDurationMs.coerceAtLeast(0L))
        }
    }

    val (bookElapsedMs, bookTotalMs) = remember(chapters, safeIndex, currentPositionMs) {
        ChapterSorter.calculateProgress(chapters, safeIndex, currentPositionMs)
    }

    SynapseAmbientBackground(
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Schließen",
                        tint = SynapseOnBackground,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Text(
                    text = "Hörbuch-Player",
                    color = SynapseOnBackground.copy(alpha = 0.75f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showSleepSheet = true }) {
                        Icon(
                            imageVector = Icons.Default.Bedtime,
                            contentDescription = "Sleep-Timer",
                            tint = if (sleepTimerRemainingMs != null || sleepAtEndOfChapter) SynapsePrimary else SynapseOnBackground.copy(alpha = 0.65f)
                        )
                    }
                    IconButton(onClick = { showChaptersSheet = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                            contentDescription = "Kapitel",
                            tint = SynapsePrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Book Cover
            Box(
                modifier = Modifier
                    .size(230.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(SynapseSurfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (!audiobook.coverUriString.isNullOrBlank() && !coverFailed) {
                    AsyncImage(
                        model = audiobook.coverUriString,
                        contentDescription = audiobook.title,
                        contentScale = ContentScale.Crop,
                        onError = { coverFailed = true },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.MenuBook,
                        contentDescription = null,
                        tint = SynapsePrimary,
                        modifier = Modifier.size(88.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Book Title & Author
            Text(
                text = audiobook.title,
                color = SynapseOnBackground,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = audiobook.author,
                color = Color.Gray,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Current Chapter Pill
            Surface(
                onClick = { showChaptersSheet = true },
                shape = RoundedCornerShape(14.dp),
                color = SynapseSurfaceVariant,
                border = synapseGlassBorder()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Bookmark,
                        contentDescription = null,
                        tint = SynapsePrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (currentChapter != null) {
                            "Kapitel ${safeIndex + 1}/${chapters.size}: ${currentChapter.title}"
                        } else {
                            "Kein Kapitel ausgewählt"
                        },
                        color = SynapseOnSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Output Route & Sleep status
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AudioRouteChip(route = currentRoute)

                if (sleepAtEndOfChapter || sleepTimerRemainingMs != null) {
                    Surface(
                        onClick = { showSleepSheet = true },
                        shape = RoundedCornerShape(12.dp),
                        color = SynapsePrimary.copy(alpha = 0.16f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bedtime,
                                contentDescription = null,
                                tint = SynapsePrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (sleepAtEndOfChapter) {
                                    "Kapitelende"
                                } else {
                                    formatTimeHms(sleepTimerRemainingMs ?: 0L)
                                },
                                color = SynapsePrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Chapter Seekbar
            var sliderValue by remember(chapterPositionMs) { mutableFloatStateOf(chapterPositionMs.toFloat()) }
            var isSeeking by remember { mutableStateOf(false) }

            val maxRange = if (chapterDurationMs > 0L) chapterDurationMs.toFloat() else 1f
            val displayedPos = if (isSeeking) sliderValue.toLong() else chapterPositionMs

            Slider(
                value = if (isSeeking) sliderValue else chapterPositionMs.toFloat().coerceIn(0f, maxRange),
                onValueChange = {
                    isSeeking = true
                    sliderValue = it
                },
                onValueChangeFinished = {
                    isSeeking = false
                    onSeekChapter(sliderValue.toLong())
                },
                valueRange = 0f..maxRange,
                colors = SliderDefaults.colors(
                    thumbColor = SynapsePrimary,
                    activeTrackColor = SynapsePrimary,
                    inactiveTrackColor = SynapseOnBackground.copy(alpha = 0.2f)
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatTimeHms(displayedPos),
                    color = SynapseOnBackground.copy(alpha = 0.6f),
                    fontSize = 12.sp
                )
                if (bookTotalMs > 0L) {
                    val remainingBook = (bookTotalMs - bookElapsedMs).coerceAtLeast(0L)
                    Text(
                        text = "Buch restlich: ${formatTimeHms(remainingBook)}",
                        color = Color.Gray,
                        fontSize = 11.sp
                    )
                }
                Text(
                    text = "-${formatTimeHms((chapterDurationMs - displayedPos).coerceAtLeast(0L))}",
                    color = SynapseOnBackground.copy(alpha = 0.6f),
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Audiobook Controls: -30s | Prev Chapter | Play/Pause | Next Chapter | +30s
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(
                    onClick = onSkipReplay30,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Replay30,
                        contentDescription = "30 Sekunden zurück",
                        tint = SynapseOnBackground,
                        modifier = Modifier.size(30.dp)
                    )
                }

                IconButton(
                    onClick = onPrevChapterClick,
                    modifier = Modifier.size(50.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Vorheriges Kapitel",
                        tint = SynapseOnBackground,
                        modifier = Modifier.size(34.dp)
                    )
                }

                FilledIconButton(
                    onClick = onPlayPauseClick,
                    modifier = Modifier.size(72.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = SynapsePrimary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Abspielen",
                        modifier = Modifier.size(40.dp)
                    )
                }

                IconButton(
                    onClick = onNextChapterClick,
                    modifier = Modifier.size(50.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Nächstes Kapitel",
                        tint = SynapseOnBackground,
                        modifier = Modifier.size(34.dp)
                    )
                }

                IconButton(
                    onClick = onSkipForward30,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Forward30,
                        contentDescription = "30 Sekunden vor",
                        tint = SynapseOnBackground,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Quick Bottom Utility Chips: Speed | Chapters | Sleep
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showSpeedSheet = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Speed,
                        contentDescription = null,
                        tint = SynapsePrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${formatSpeed(audiobook.playbackSpeed)}x",
                        color = SynapseOnBackground,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }

                OutlinedButton(
                    onClick = { showChaptersSheet = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                        contentDescription = null,
                        tint = SynapsePrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Kapitel",
                        color = SynapseOnBackground,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }

                OutlinedButton(
                    onClick = { showSleepSheet = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Bedtime,
                        contentDescription = null,
                        tint = if (sleepTimerRemainingMs != null || sleepAtEndOfChapter) SynapsePrimary else Color.Gray,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Sleep",
                        color = SynapseOnBackground,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }

    // Chapters Bottom Sheet
    if (showChaptersSheet) {
        ModalBottomSheet(
            onDismissRequest = { showChaptersSheet = false },
            containerColor = synapseSheetContainerColor()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.7f)
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Kapitel (${chapters.size})",
                        color = SynapseOnSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Box {
                        TextButton(onClick = { showSortDropdown = true }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = null,
                                tint = SynapsePrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(audiobook.sortOrder.label, color = SynapsePrimary, fontSize = 12.sp)
                        }

                        DropdownMenu(
                            expanded = showSortDropdown,
                            onDismissRequest = { showSortDropdown = false },
                            modifier = Modifier.background(synapseSheetContainerColor())
                        ) {
                            ChapterSortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = order.label,
                                            color = if (audiobook.sortOrder == order) SynapsePrimary else SynapseOnSurface
                                        )
                                    },
                                    onClick = {
                                        showSortDropdown = false
                                        onChangeSortOrder(order)
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(chapters, key = { _, ch -> ch.id }) { idx, ch ->
                        val isCurrent = idx == safeIndex
                        Surface(
                            onClick = {
                                showChaptersSheet = false
                                onSelectChapter(idx)
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCurrent) SynapsePrimary.copy(alpha = 0.16f) else SynapseSurface,
                            border = synapseGlassBorder(isSelected = isCurrent)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "${idx + 1}.",
                                    color = if (isCurrent) SynapsePrimary else Color.Gray,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.width(28.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ch.title,
                                        color = if (isCurrent) SynapsePrimary else SynapseOnSurface,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatTimeHms(ch.effectiveDurationMs),
                                        color = Color.Gray,
                                        fontSize = 11.sp
                                    )
                                }
                                if (isCurrent) {
                                    Icon(
                                        imageVector = Icons.Default.GraphicEq,
                                        contentDescription = "Aktuell",
                                        tint = SynapsePrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Playback Speed Bottom Sheet
    if (showSpeedSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSpeedSheet = false },
            containerColor = synapseSheetContainerColor()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = "Wiedergabegeschwindigkeit",
                    color = SynapseOnSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PLAYBACK_SPEEDS.forEach { speed ->
                        val selected = kotlin.math.abs(audiobook.playbackSpeed - speed) < 0.05f
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onPlaybackSpeedChange(speed)
                                showSpeedSheet = false
                            },
                            label = {
                                Text(
                                    text = "${formatSpeed(speed)}x",
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 12.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SynapsePrimary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = SynapseSurface,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    // Sleep Timer Bottom Sheet
    if (showSleepSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSleepSheet = false },
            containerColor = synapseSheetContainerColor()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = "Sleep-Timer",
                    color = SynapseOnSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))

                listOf(15, 30, 45, 60).forEach { minutes ->
                    Surface(
                        onClick = {
                            onSetSleepTimerMinutes(minutes)
                            showSleepSheet = false
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = SynapseSurface,
                        border = synapseGlassBorder(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "$minutes Minuten",
                            color = SynapseOnSurface,
                            fontSize = 15.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                Surface(
                    onClick = {
                        onSetSleepAtEndOfChapter()
                        showSleepSheet = false
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (sleepAtEndOfChapter) SynapsePrimary.copy(alpha = 0.16f) else SynapseSurface,
                    border = synapseGlassBorder(isSelected = sleepAtEndOfChapter),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Ende des aktuellen Kapitels",
                        color = if (sleepAtEndOfChapter) SynapsePrimary else SynapseOnSurface,
                        fontSize = 15.sp,
                        fontWeight = if (sleepAtEndOfChapter) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.padding(14.dp)
                    )
                }

                if (sleepTimerRemainingMs != null || sleepAtEndOfChapter) {
                    TextButton(
                        onClick = {
                            onSetSleepTimerMinutes(null)
                            showSleepSheet = false
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Timer ausschalten", color = Color(0xFFEF4444))
                    }
                }
            }
        }
    }
}

private fun formatTimeHms(ms: Long): String {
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

private fun formatSpeed(speed: Float): String {
    return if ((speed * 100).toInt() % 100 == 0) {
        "${speed.toInt()}.0"
    } else if ((speed * 10).toInt() % 1 == 0 && (speed * 100).toInt() % 10 == 0) {
        "%.1f".format(speed)
    } else {
        "%.2f".format(speed)
    }
}
